const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const os=require('node:os');
const path=require('node:path');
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
    const rollback=store.rollback('v2/core-v1',baseline.revisionId);
    assert.equal(rollback.generation,published.generation+1);
    assert.equal(rollback.digest,baseline.digest);
    db.close();db=openDb(f.file);store=createScreenStore(db);store.bootstrap(source);
    assert.equal(store.current('v2/core-v1').generation,rollback.generation);
    for(let i=0;i<12;i++)store.publish('v2/core-v1',change(modern,x=>x.revision='r'+i));
    assert.equal(store.list('v2/core-v1').length,10);
    assert.equal(db.prepare("SELECT COUNT(*) AS n FROM screen_publications WHERE variant='v2/core-v1'").get().n,10);
    assert.throws(()=>store.rollback('v2/core-v1',baseline.revisionId),/unknown_revision/);
    assert.equal(store.current('v1').digest,legacy.digest);
  }finally{db?.close();f.clean();}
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
    assert.equal(cli(['rollback','--db',f.file,'--revision-id',String(published.revisionId)]).generation,3);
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
