const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const os=require('node:os');
const path=require('node:path');
const {spawn}=require('node:child_process');
const {openDb}=require('../src/db');
const {createScreenStore}=require('../src/screen-store');
const {validateManifest}=require('../src/screen-manifest');
const {createApp}=require('../src/app');
const {main:cli}=require('../tools/screens-cli');
const vectors=JSON.parse(fs.readFileSync(path.join(__dirname,'fixtures','screen-manifest-v2-vectors.json'),'utf8'));

const source=path.join(__dirname,'../config/screens.json');
const compact=JSON.stringify(JSON.parse(fs.readFileSync(source,'utf8')));
const modern=JSON.stringify({...JSON.parse(compact),schemaVersion:2});
function fixture(){
  const dir=fs.mkdtempSync(path.join(os.tmpdir(),'shop-screens-'));
  return {dir,file:path.join(dir,'shop.sqlite'),clean:()=>fs.rmSync(dir,{recursive:true,force:true})};
}
function change(raw,edit){const value=JSON.parse(raw);edit(value);return JSON.stringify(value);}
test('shared screen vectors pin exact SHA-256 bytes and rejections',()=>{
  assert.equal(vectors.schema,'screen-manifest-v2-vectors.v1');
  for(const vector of vectors.valid)assert.equal(validateManifest(vector.raw,'v2/core-v1').digest,vector.sha256,vector.name);
  for(const vector of vectors.invalid)assert.throws(()=>validateManifest(vector.raw,'v2/core-v1'),vector.name);
  assert.throws(()=>validateManifest(Buffer.from(vectors.invalidUtf8Hex,'hex'),'v2/core-v1'));
  assert.throws(()=>validateManifest(Buffer.from(vectors.invalidBomHex,'hex'),'v2/core-v1'),/bom/);
  assert.throws(()=>validateManifest(' '.repeat(vectors.oversizeBytes),'v2/core-v1'));
});
test('strict manifests enforce bytes, numeric lexemes, keys, links and paths',()=>{
  const good=validateManifest(modern,'v2/core-v1');assert.equal(good.document.pages.length,2);
  for(const raw of [
    modern.replace('"schemaVersion":2','"schemaVersion":2,"schemaVersion":2'),
    modern.replace('"schemaVersion":2','"schemaVersion":2.0'),
    modern.replace('"categoryId":2','"categoryId":2.0'),
    modern.replace('"categoryId":2','"categoryId":9007199254740992'),
    modern.replace('"categoryId":2','"categoryId":-1'),
    change(modern,x=>x.pages.push({...x.pages[0]})),
    change(modern,x=>x.pages[0].blocks[0].surprise='field'),
    change(modern,x=>x.pages[0].blocks[2].path='/images/%2e%2e/secret'),
    change(modern,x=>x.pages[0].blocks[2].path='/images/../secret'),
    change(modern,x=>x.pages[0].blocks[2].path='https://elsewhere/image'),
    change(modern,x=>x.pages[0].blocks[4].action.screenId='missing'),
    change(modern,x=>x.pages[0].blocks[3].action.type='script'),
    change(modern,x=>x.pages[0].blocks[3].action.productId=1),
    change(modern,x=>x.pages[0].title='a'.repeat(81)),
    change(modern,x=>x.pages=Array.from({length:101},(_,i)=>({id:'page'+i,title:'Page',blocks:[]}))),
    ' '.repeat(262145)+modern
  ])assert.throws(()=>validateManifest(raw,'v2/core-v1'));
  assert.throws(()=>validateManifest(Buffer.from([0x7b,0xff,0x7d]),'v2/core-v1'),/utf8/);
  const max=change(modern,x=>x.pages[0].blocks[3].action.categoryId=9007199254740991);
  assert.equal(validateManifest(max,'v2/core-v1').document.pages.length,2);
  assert.throws(()=>validateManifest(max,'v1'));
  const legacyBoundary=compact+' '.repeat(65536-Buffer.byteLength(compact,'utf8'));
  assert.equal(validateManifest(legacyBoundary,'v1').bytes.length,65536);
  assert.throws(()=>validateManifest(legacyBoundary+' ','v1'),/screens.bytes/);
});
test('legacy representation, explicit v2 negotiation and variant ETags',async()=>{
  const db=openDb(':memory:');const app=createApp(db);
  const server=app.listen(0,'127.0.0.1');await new Promise(r=>server.once('listening',r));
  const root=`http://127.0.0.1:${server.address().port}/api/v1/screens`;
  try{
    const old=await fetch(root),oldText=await old.text();
    assert.equal(old.status,200);assert.equal(oldText,compact);assert.equal(JSON.parse(oldText).schemaVersion,1);
    const oldTag=old.headers.get('etag');assert.equal((await fetch(root,{headers:{'If-None-Match':oldTag}})).status,304);
    assert.equal((await fetch(root+'/v2')).status,406);
    assert.equal((await fetch(root+'/v2?capabilities=unknown')).status,406);
    const next=await fetch(root+'/v2?capabilities=core-v1'),nextText=await next.text();
    assert.equal(next.status,200);assert.equal(JSON.parse(nextText).schemaVersion,2);
    assert.notEqual(next.headers.get('etag'),oldTag);
    assert.equal(next.headers.get('x-screen-sha256'),validateManifest(nextText,'v2/core-v1').digest);
    assert.equal((await fetch(root+'/v2?capabilities=core-v1',{headers:{'If-None-Match':next.headers.get('etag')}})).status,304);
    assert.equal((await fetch(root+'/v2?capabilities=core-v1',{headers:{'If-None-Match':oldTag}})).status,200);
    createScreenStore(db).publish('v2/core-v1',modern);
    const sameBody=await fetch(root+'/v2?capabilities=core-v1',{headers:{'If-None-Match':next.headers.get('etag')}});
    assert.equal(sameBody.status,304);
    assert.equal(Number(sameBody.headers.get('x-screen-generation')),2);
  }finally{await new Promise(r=>server.close(r));db.close();}
});
test('publication, failed transaction, rollback, restart and bounded retention',()=>{
  const f=fixture();let db;
  try{
    db=openDb(f.file);let store=createScreenStore(db);store.bootstrap(source);
    const baseline=store.current('v2/core-v1'),legacy=store.current('v1');
    assert.throws(()=>store.publish('v2/core-v1',change(modern,x=>{
      x.pages[0].blocks[0].type='script';
    })),/screens.block/);
    assert.deepEqual(store.current('v2/core-v1'),baseline);
    const added=change(modern,x=>x.pages.push({id:'new-page',title:'New page',blocks:[
      {type:'heading',text:'New content'},{type:'button',text:'Shop',action:{type:'catalog'}}]}));
    assert.throws(()=>store.publish('v2/core-v1',added,{fault:()=>{throw new Error('injected');}}),/injected/);
    assert.deepEqual(store.current('v2/core-v1'),baseline);
    const published=store.publish('v2/core-v1',added);
    assert.equal(published.generation,baseline.generation+1);
    assert.equal(store.current('v1').digest,legacy.digest);
    const rollback=store.rollback('v2/core-v1',baseline.revisionId,baseline.digest);
    assert.equal(rollback.generation,published.generation+1);
    assert.equal(rollback.digest,baseline.digest);
    db.close();db=openDb(f.file);store=createScreenStore(db);store.bootstrap(source);
    assert.equal(store.current('v2/core-v1').generation,rollback.generation);
    for(let i=0;i<12;i++)store.publish('v2/core-v1',change(modern,x=>x.revision='r'+i));
    assert.equal(store.list('v2/core-v1').length,10);
    assert.equal(db.prepare("SELECT COUNT(*) AS n FROM screen_publications WHERE variant='v2/core-v1'").get().n,10);
    assert.throws(()=>store.rollback('v2/core-v1',baseline.revisionId,baseline.digest),/unknown_revision/);
    assert.equal(store.current('v1').digest,legacy.digest);
  }finally{db?.close();f.clean();}
});
test('pruned revision identity is never reassigned across restart or variant',()=>{
  const f=fixture();let db;
  try{
    db=openDb(f.file);let store=createScreenStore(db);store.bootstrap(source);
    const baseline=store.current('v2/core-v1');
    const before=store.publish('v2/core-v1',change(modern,x=>x.revision='before-pruning'));
    for(let i=0;i<10;i++)store.rollback('v2/core-v1',baseline.revisionId,baseline.digest);
    assert.throws(()=>store.rollback('v2/core-v1',before.revisionId,before.digest),/unknown_revision/);
    db.close();db=openDb(f.file);store=createScreenStore(db);
    const after=store.publish('v2/core-v1',change(modern,x=>x.revision='after-pruning'));
    assert.ok(after.revisionId>before.revisionId);
    assert.throws(()=>store.rollback('v2/core-v1',after.revisionId,before.digest),/digest_mismatch/);
    assert.equal(store.current('v2/core-v1').generation,after.generation);
    const same=store.publish('v2/core-v1',change(modern,x=>x.revision='after-pruning'));
    assert.equal(same.revisionId,after.revisionId);
    const v1=store.publish('v1',change(compact,x=>x.revision='other-variant'));
    assert.ok(v1.revisionId>after.revisionId);
    assert.throws(()=>store.rollback('v2/core-v1',before.revisionId,before.digest),/unknown_revision/);
  }finally{db?.close();f.clean();}
});
test('blank legacy text and BOM reject before any publication mutation',()=>{
  const f=fixture();let db;
  try{
    db=openDb(f.file);const store=createScreenStore(db);store.bootstrap(source);
    const old=store.current('v1'),modernOld=store.current('v2/core-v1');
    const history=store.list('v1');
    for(const field of ['revision','title','heading']){
      const bad=change(compact,x=>{if(field==='revision')x.revision='   ';
        else if(field==='title')x.pages[0].title='   ';
        else x.pages[0].blocks.find(b=>b.type==='heading').text='   ';});
      assert.throws(()=>store.publish('v1',bad),/screens.text/);
    }
    const bom=Buffer.concat([Buffer.from([0xef,0xbb,0xbf]),Buffer.from(modern)]);
    assert.throws(()=>store.publish('v2/core-v1',bom),/screens.bom/);
    assert.deepEqual(store.current('v1'),old);assert.deepEqual(store.current('v2/core-v1'),modernOld);
    assert.deepEqual(store.list('v1'),history);
  }finally{db?.close();f.clean();}
});
test('CLI and seed reject BOM without creating an unusable publication',()=>{
  const f=fixture(),bad=path.join(f.dir,'bom.json');let db;
  try{
    fs.writeFileSync(bad,Buffer.concat([Buffer.from([0xef,0xbb,0xbf]),Buffer.from(modern)]));
    assert.throws(()=>cli(['validate','--file',bad]),/screens.bom/);
    db=openDb(f.file);const store=createScreenStore(db);
    assert.throws(()=>store.bootstrap(bad),/screens.bom/);
    assert.equal(store.current('v1'),null);assert.equal(store.current('v2/core-v1'),null);
    store.bootstrap(source);const baseline=store.current('v2/core-v1');
    assert.throws(()=>cli(['publish','--file',bad,'--db',f.file]),/screens.bom/);
    assert.deepEqual(store.current('v2/core-v1'),baseline);
  }finally{db?.close();f.clean();}
});
test('allocator safe-integer exhaustion refuses publish without changing pointer or history',()=>{
  const f=fixture();let db;
  try{
    db=openDb(f.file);const store=createScreenStore(db);store.bootstrap(source);
    const before=store.current('v2/core-v1'),history=store.list('v2/core-v1');
    db.prepare('UPDATE screen_revision_allocator SET high_water=? WHERE singleton=1').run(9007199254740991n);
    assert.throws(()=>store.publish('v2/core-v1',change(modern,x=>x.revision='unallocated')),/revision_id_limit/);
    assert.deepEqual(store.current('v2/core-v1'),before);
    assert.deepEqual(store.list('v2/core-v1'),history);
  }finally{db?.close();f.clean();}
});
test('preexisting incompatible current is not served or rewritten and known-good rollback recovers',async()=>{
  const db=openDb(':memory:');const store=createScreenStore(db);store.bootstrap(source);
  const baseline=store.current('v2/core-v1');
  const published=store.publish('v2/core-v1',change(modern,x=>x.revision='later'));
  const bad=Buffer.concat([Buffer.from([0xef,0xbb,0xbf]),Buffer.from(modern)]);
  db.prepare('UPDATE screen_revisions SET raw=?,digest=? WHERE id=?')
    .run(bad,require('../src/screen-manifest').sha256(bad),published.revisionId);
  const retained=store.current('v2/core-v1');
  const app=createApp(db),server=app.listen(0,'127.0.0.1');await new Promise(r=>server.once('listening',r));
  const url=`http://127.0.0.1:${server.address().port}/api/v1/screens/v2?capabilities=core-v1`;
  try{
    assert.equal((await fetch(url)).status,500);
    assert.deepEqual(store.current('v2/core-v1'),retained);
    const recovered=store.rollback('v2/core-v1',baseline.revisionId,baseline.digest);
    assert.equal(recovered.generation,published.generation+1);
    const response=await fetch(url);assert.equal(response.status,200);
    assert.equal(response.headers.get('x-screen-sha256'),baseline.digest);
  }finally{await new Promise(r=>server.close(r));db.close();}
});
test('operator validation and dry-run do not mutate database',()=>{
  const f=fixture();const candidate=path.join(f.dir,'next.json');
  try{
    fs.writeFileSync(candidate,modern);
    assert.equal(cli(['validate','--file',candidate]).valid,true);
    assert.equal(cli(['dry-run','--file',candidate]).pages,2);
    assert.equal(fs.existsSync(f.file),false);
    const published=cli(['publish','--file',candidate,'--db',f.file]);
    assert.equal(published.generation,2);
    assert.equal(cli(['current','--db',f.file]).generation,2);
    assert.equal(cli(['list','--db',f.file]).history.length,2);
    assert.equal(cli(['rollback','--db',f.file,'--revision-id',String(published.revisionId),
      '--expected-digest',published.digest]).generation,3);
  }finally{f.clean();}
});
test('concurrent SQLite reader sees a complete old or new publication snapshot',()=>{
  const f=fixture();let writer,reader;
  try{
    writer=openDb(f.file);reader=openDb(f.file);
    const publishing=createScreenStore(writer),observing=createScreenStore(reader);publishing.bootstrap(source);
    reader.exec('BEGIN');const old=observing.current('v2/core-v1');
    const next=publishing.publish('v2/core-v1',change(modern,x=>x.revision='concurrent'));
    assert.equal(observing.current('v2/core-v1').generation,old.generation);
    reader.exec('COMMIT');
    assert.equal(observing.current('v2/core-v1').generation,next.generation);
    assert.equal(validateManifest(observing.current('v2/core-v1').raw,'v2/core-v1').digest,next.digest);
  }finally{reader?.close();writer?.close();f.clean();}
});
test('concurrent local CLI publishers allocate distinct revisions and generations',async()=>{
  const f=fixture();let db;
  try{
    db=openDb(f.file);createScreenStore(db).bootstrap(source);db.close();db=null;
    const files=['one','two'].map(label=>{
      const file=path.join(f.dir,label+'.json');fs.writeFileSync(file,change(modern,x=>x.revision=label));return file;
    });
    const publish=file=>new Promise((resolve,reject)=>{
      const child=spawn(process.execPath,[path.join(__dirname,'../tools/screens-cli.js'),'publish',
        '--file',file,'--db',f.file],{stdio:['ignore','pipe','pipe']});
      let output='',error='';child.stdout.on('data',part=>output+=part);
      child.stderr.on('data',part=>error+=part);
      child.on('error',reject);child.on('close',code=>code===0?resolve(JSON.parse(output)):reject(new Error(error)));
    });
    const results=await Promise.all(files.map(publish));
    assert.equal(new Set(results.map(item=>item.revisionId)).size,2);
    assert.equal(new Set(results.map(item=>item.generation)).size,2);
    db=openDb(f.file);const store=createScreenStore(db);
    assert.equal(store.current('v2/core-v1').generation,3);
    assert.equal(db.prepare('SELECT high_water FROM screen_revision_allocator').get().high_water,4);
  }finally{db?.close();f.clean();}
});
