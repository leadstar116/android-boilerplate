const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const os=require('node:os');
const path=require('node:path');
const Database=require('better-sqlite3');
const {openDb}=require('../src/db');
const {signature,LEGACY_SQL,CHECKSUM,V2_SQL,V2_CHECKSUM}=require('../src/migrations');
const legacy=fs.readFileSync(path.join(__dirname,'fixtures','legacy-v0.sql'),'utf8');
function fixture(){
  const dir=fs.mkdtempSync(path.join(os.tmpdir(),'shop-migrate-'));
  return {filename:path.join(dir,'shop.sqlite'),cleanup:()=>fs.rmSync(dir,{recursive:true,force:true})};
}
function populate(db){
  db.exec(legacy);
  db.prepare('INSERT INTO categories VALUES(?,?,?)').run(7,'Café / Home',2);
  db.prepare('INSERT INTO products(id,category_id,title,description,price_cents,image_path,active) VALUES(?,?,?,?,?,?,?)')
    .run(50,7,'Existing product','Description',12345,'/images/category-1.png',1);
  db.prepare('INSERT INTO users(id,email,password_hash,created_at) VALUES(?,?,?,?)').run(90,'old@example.com','salt:hash',123);
  db.prepare('INSERT INTO sessions(token_hash,user_id,expires_at) VALUES(?,?,?)').run('existing-token-hash',90,9999999999999);
  db.prepare('INSERT INTO metadata(key,value) VALUES(?,?)').run('seeded','1');
  db.prepare('INSERT INTO metadata(key,value) VALUES(?,?)').run('custom','retain-me');
}
function rows(db){
  const result={};for(const table of ['categories','products','users','sessions','metadata'])
    result[table]=db.prepare('SELECT * FROM '+table+' ORDER BY 1').all();
  return result;
}
test('fresh and populated legacy databases converge; repeat open preserves all rows',()=>{
  const fresh=fixture(),old=fixture();
  try{
    const baseline=new Database(old.filename);populate(baseline);const before=rows(baseline);baseline.close();
    const upgraded=openDb(old.filename),newDb=openDb(fresh.filename);
    assert.deepEqual(rows(upgraded),before);
    assert.deepEqual(signature(upgraded),signature(newDb));
    assert.equal(upgraded.pragma('user_version',{simple:true}),3);
    assert.deepEqual(upgraded.pragma('foreign_key_check'),[]);
    assert.equal(upgraded.pragma('integrity_check')[0].integrity_check,'ok');
    upgraded.close();newDb.close();
    const reopened=openDb(old.filename);assert.deepEqual(rows(reopened),before);reopened.close();
  }finally{fresh.cleanup();old.cleanup();}
});
test('failure after ledger creation rolls back version and user data',()=>{
  const file=fixture();
  try{
    const old=new Database(file.filename);populate(old);const before=rows(old);old.close();
    assert.throws(()=>openDb(file.filename,{afterLedger:()=>{throw new Error('injected');}}),/injected/);
    const check=new Database(file.filename);
    assert.equal(check.pragma('user_version',{simple:true}),0);
    assert.equal(check.prepare("SELECT COUNT(*) n FROM sqlite_master WHERE name='schema_migrations'").get().n,0);
    assert.deepEqual(rows(check),before);check.close();
    const recovered=openDb(file.filename);assert.deepEqual(rows(recovered),before);recovered.close();
  }finally{file.cleanup();}
});
test('future, malformed and drifted schemas fail without modification',()=>{
  for(const kind of ['future','unknown-v0','ledger-drift']){
    const file=fixture();
    try{
      if(kind==='ledger-drift'){
        const db=openDb(file.filename);db.prepare('UPDATE schema_migrations SET checksum=?').run('bad');db.close();
      }else{
        const db=new Database(file.filename);populate(db);
        if(kind==='future')db.pragma('user_version = 9');
        else db.exec('CREATE TABLE surprise(id INTEGER)');
        db.close();
      }
      assert.throws(()=>openDb(file.filename),/schema|ledger/i);
    }finally{file.cleanup();}
  }
});

function rawState(db){
  const records={};
  for(const table of ['categories','products','users','sessions','metadata','sqliteXcustom']){
    records[table]=db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name=?").get(table)
      ?db.prepare('SELECT * FROM '+table+' ORDER BY 1').all():null;
  }
  return {
    schema:db.prepare("SELECT type,name,tbl_name,sql FROM sqlite_master ORDER BY type,name").all(),
    version:db.pragma('user_version',{simple:true}),
    ledger:db.prepare("SELECT name FROM sqlite_master WHERE name='schema_migrations'").get()
      ?db.prepare('SELECT version,checksum,applied_at FROM schema_migrations').all():null,
    records
  };
}
test('SQLite-looking user objects reject fresh, legacy and versioned files without changes',()=>{
  for(const kind of ['fresh','legacy','versioned']){
    const file=fixture();
    let db;
    try{
      if(kind==='versioned')openDb(file.filename).close();
      db=new Database(file.filename);
      if(kind==='legacy')populate(db);
      db.exec('CREATE TABLE sqliteXcustom(id INTEGER PRIMARY KEY, value TEXT)');
      db.prepare('INSERT INTO sqliteXcustom VALUES(?,?)').run(5,'keep');
      const before=rawState(db);
      let failure;
      try{openDb(file.filename).close();}catch(error){failure=error;}
      assert.match(String(failure),/schema/i,kind);
      const after=rawState(db);
      assert.deepEqual(after,before,kind);
      assert.equal(db.prepare("SELECT COUNT(*) n FROM sqlite_master WHERE name LIKE 'sqlite_autoindex%'").get().n>0,kind!=='fresh');
    }finally{if(db)db.close();file.cleanup();}
  }
});
test('v1-to-v2 migration is additive and failed screen DDL rolls back to valid v1',()=>{
  const file=fixture();let db;
  try{
    db=new Database(file.filename);db.exec(LEGACY_SQL);
    db.exec('CREATE TABLE schema_migrations(version INTEGER PRIMARY KEY, checksum TEXT NOT NULL, applied_at INTEGER NOT NULL)');
    db.prepare('INSERT INTO schema_migrations VALUES(1,?,123)').run(CHECKSUM);
    db.pragma('user_version = 1');
    db.prepare('INSERT INTO metadata VALUES(?,?)').run('custom','retain-me');db.close();db=null;
    assert.throws(()=>openDb(file.filename,{afterScreens:()=>{throw new Error('screen-injected');}}),/screen-injected/);
    db=new Database(file.filename);
    assert.equal(db.pragma('user_version',{simple:true}),1);
    assert.equal(db.prepare("SELECT COUNT(*) AS n FROM sqlite_master WHERE name='screen_revisions'").get().n,0);
    assert.equal(db.prepare('SELECT COUNT(*) AS n FROM schema_migrations').get().n,1);
    assert.equal(db.prepare("SELECT value FROM metadata WHERE key='custom'").get().value,'retain-me');
    db.close();db=openDb(file.filename);
    assert.equal(db.pragma('user_version',{simple:true}),3);
    assert.equal(db.prepare('SELECT COUNT(*) AS n FROM schema_migrations').get().n,3);
    assert.equal(db.prepare("SELECT value FROM metadata WHERE key='custom'").get().value,'retain-me');
  }finally{db?.close();file.cleanup();}
});
test('populated real v2 allocation migration bounds historical IDs and rolls back failure',()=>{
  const file=fixture();let db;
  try{
    db=new Database(file.filename);db.exec(LEGACY_SQL);db.exec('CREATE TABLE schema_migrations(version INTEGER PRIMARY KEY, checksum TEXT NOT NULL, applied_at INTEGER NOT NULL)');
    db.exec(V2_SQL);db.prepare('INSERT INTO schema_migrations VALUES(1,?,1)').run(CHECKSUM);
    db.prepare('INSERT INTO schema_migrations VALUES(2,?,2)').run(V2_CHECKSUM);
    db.pragma('user_version = 2');db.pragma('foreign_keys = ON');
    db.prepare('INSERT INTO metadata VALUES(?,?)').run('custom','retain-me');
    const raw=Buffer.from('{"schemaVersion":2,"revision":"old","pages":[]}');
    const digest=require('../src/screen-manifest').sha256(raw);
    db.prepare('INSERT INTO screen_revisions VALUES(?,?,?,?,?,?)').run(5,'v2/core-v1',digest,raw,'old',1);
    db.prepare('INSERT INTO screen_publications VALUES(?,?,?,?)').run('v2/core-v1',17,5,2);
    db.prepare('INSERT INTO screen_current VALUES(?,?)').run('v2/core-v1',17);
    db.close();db=null;
    assert.throws(()=>openDb(file.filename,{afterAllocator:()=>{throw new Error('allocator-injected');}}),/allocator-injected/);
    db=new Database(file.filename);assert.equal(db.pragma('user_version',{simple:true}),2);
    assert.equal(db.prepare("SELECT COUNT(*) n FROM sqlite_master WHERE name='screen_revision_allocator'").get().n,0);
    assert.equal(db.prepare('SELECT COUNT(*) n FROM schema_migrations').get().n,2);db.close();db=null;
    db=openDb(file.filename);assert.equal(db.pragma('user_version',{simple:true}),3);
    assert.equal(db.prepare('SELECT high_water FROM screen_revision_allocator').get().high_water,17);
    assert.equal(db.prepare("SELECT value FROM metadata WHERE key='custom'").get().value,'retain-me');
    assert.equal(db.prepare('SELECT revision_id FROM screen_current c JOIN screen_publications p USING(variant,generation)').get().revision_id,5);
    db.close();db=openDb(file.filename);assert.equal(db.prepare('SELECT high_water FROM screen_revision_allocator').get().high_water,17);
  }finally{db?.close();file.cleanup();}
});
