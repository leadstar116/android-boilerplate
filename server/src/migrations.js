const Database=require('better-sqlite3');
const {createHash}=require('node:crypto');

// Exact objects created by the pre-versioned db.js. Keep this immutable: it is the v0 fingerprint.
const LEGACY_SQL=`
    CREATE TABLE IF NOT EXISTS categories (id INTEGER PRIMARY KEY, title TEXT NOT NULL, sort_order INTEGER NOT NULL);
    CREATE TABLE IF NOT EXISTS products (
      id INTEGER PRIMARY KEY, category_id INTEGER NOT NULL REFERENCES categories(id),
      title TEXT NOT NULL, description TEXT NOT NULL, price_cents INTEGER NOT NULL CHECK(price_cents >= 0),
      image_path TEXT NOT NULL DEFAULT '', active INTEGER NOT NULL DEFAULT 1
    );
    CREATE INDEX IF NOT EXISTS products_active_id ON products(active,id);
    CREATE INDEX IF NOT EXISTS products_category_active_id ON products(category_id,active,id);
    CREATE TABLE IF NOT EXISTS users (
      id INTEGER PRIMARY KEY, email TEXT NOT NULL UNIQUE COLLATE NOCASE, password_hash TEXT NOT NULL,
      created_at INTEGER NOT NULL
    );
    CREATE TABLE IF NOT EXISTS sessions (
      token_hash TEXT PRIMARY KEY, user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
      expires_at INTEGER NOT NULL
    );
    CREATE INDEX IF NOT EXISTS session_expiry ON sessions(expires_at);
    CREATE TABLE IF NOT EXISTS metadata (key TEXT PRIMARY KEY, value TEXT NOT NULL);
`;
const V1_SQL='CREATE TABLE schema_migrations(version INTEGER PRIMARY KEY, checksum TEXT NOT NULL, applied_at INTEGER NOT NULL)';
const CHECKSUM=createHash('sha256').update(LEGACY_SQL+'\n'+V1_SQL).digest('hex');
const V2_SQL=`
CREATE TABLE screen_revisions (
  id INTEGER PRIMARY KEY, variant TEXT NOT NULL CHECK(variant IN ('v1','v2/core-v1')),
  digest TEXT NOT NULL CHECK(length(digest)=64), raw BLOB NOT NULL,
  editor_revision TEXT NOT NULL, created_at INTEGER NOT NULL,
  UNIQUE(variant,digest), UNIQUE(variant,id)
);
CREATE TABLE screen_publications (
  variant TEXT NOT NULL CHECK(variant IN ('v1','v2/core-v1')),
  generation INTEGER NOT NULL CHECK(generation>0), revision_id INTEGER NOT NULL,
  published_at INTEGER NOT NULL, PRIMARY KEY(variant,generation),
  FOREIGN KEY(variant,revision_id) REFERENCES screen_revisions(variant,id)
);
CREATE TABLE screen_current (
  variant TEXT PRIMARY KEY CHECK(variant IN ('v1','v2/core-v1')),
  generation INTEGER NOT NULL,
  FOREIGN KEY(variant,generation) REFERENCES screen_publications(variant,generation)
);
CREATE INDEX screen_publication_revision ON screen_publications(variant,revision_id);
`;
const V2_CHECKSUM=createHash('sha256').update(V2_SQL).digest('hex');
const V3_SQL=`CREATE TABLE screen_revision_allocator (
  singleton INTEGER PRIMARY KEY CHECK(singleton=1),
  high_water INTEGER NOT NULL CHECK(high_water>=0 AND high_water<=9007199254740991)
);`;
const V3_CHECKSUM=createHash('sha256').update(V3_SQL).digest('hex');
function signature(db){
  return db.prepare("SELECT type,name,tbl_name,sql FROM sqlite_master WHERE name NOT GLOB 'sqlite_*' ORDER BY type,name")
    .all().map(row=>[row.type,row.name,row.tbl_name,row.sql?.replace(/\s+/g,' ').trim().toLowerCase()]);
}
function expected(version){
  const db=new Database(':memory:');
  try{db.exec(LEGACY_SQL);if(version>=1)db.exec(V1_SQL);if(version>=2)db.exec(V2_SQL);if(version>=3)db.exec(V3_SQL);return JSON.stringify(signature(db));}
  finally{db.close();}
}
const LEGACY_SIGNATURE=expected(0),V1_SIGNATURE=expected(1),V2_SIGNATURE=expected(2),V3_SIGNATURE=expected(3);
function verifySchema(db,version){
  if(JSON.stringify(signature(db))!==[LEGACY_SIGNATURE,V1_SIGNATURE,V2_SIGNATURE,V3_SIGNATURE][version])
    throw new Error('Unknown or drifted SQLite schema');
  if(db.pragma('foreign_key_check').length)throw new Error('Foreign key violations');
  const check=db.pragma('integrity_check');
  if(check.length!==1||check[0].integrity_check!=='ok')throw new Error('SQLite integrity check failed');
}
function migrate(db,{afterLedger,afterScreens,afterAllocator}={}){
  const version=db.pragma('user_version',{simple:true});
  if(version>3||version<0)throw new Error('Unsupported SQLite schema version '+version);
  if(version===0){
    const objects=db.prepare("SELECT COUNT(*) AS n FROM sqlite_master WHERE name NOT GLOB 'sqlite_*'").get().n;
    if(objects)verifySchema(db,0);
    db.transaction(()=>{
      if(!objects)db.exec(LEGACY_SQL);
      db.exec(V1_SQL);
      db.prepare('INSERT INTO schema_migrations(version,checksum,applied_at) VALUES(1,?,?)').run(CHECKSUM,Date.now());
      if(afterLedger)afterLedger();
      db.pragma('user_version = 1');verifySchema(db,1);
    })();
  }else{
    verifySchema(db,version);
    const rows=db.prepare('SELECT version,checksum FROM schema_migrations ORDER BY version').all();
    if(rows.length!==version||rows[0]?.version!==1||rows[0]?.checksum!==CHECKSUM||
        (version>=2&&(rows[1]?.version!==2||rows[1]?.checksum!==V2_CHECKSUM))||
        (version===3&&(rows[2]?.version!==3||rows[2]?.checksum!==V3_CHECKSUM)))
      throw new Error('SQLite migration ledger mismatch');
  }
  if(db.pragma('user_version',{simple:true})===1)db.transaction(()=>{
    db.exec(V2_SQL);
    db.prepare('INSERT INTO schema_migrations(version,checksum,applied_at) VALUES(2,?,?)').run(V2_CHECKSUM,Date.now());
    if(afterScreens)afterScreens();
    db.pragma('user_version = 2');verifySchema(db,2);
  })();
  if(db.pragma('user_version',{simple:true})===2)db.transaction(()=>{
    db.exec(V3_SQL);
    const ids=db.prepare('SELECT id FROM screen_revisions').safeIntegers().all();
    const currents=db.prepare('SELECT generation FROM screen_current').safeIntegers().all();
    if(ids.some(row=>row.id<1n||row.id>9007199254740991n)||
       currents.some(row=>row.generation<1n||row.generation>9007199254740991n))
      throw new Error('Invalid historical screen revision identity');
    const sum=currents.reduce((total,row)=>total+row.generation,0n);
    const maxId=ids.reduce((max,row)=>row.id>max?row.id:max,0n);
    const highWater=sum>maxId?sum:maxId;
    if(highWater>9007199254740991n)throw new Error('Screen revision allocator exceeds safe integer range');
    db.prepare('INSERT INTO screen_revision_allocator(singleton,high_water) VALUES(1,?)').run(highWater);
    db.prepare('INSERT INTO schema_migrations(version,checksum,applied_at) VALUES(3,?,?)').run(V3_CHECKSUM,Date.now());
    if(afterAllocator)afterAllocator();
    db.pragma('user_version = 3');verifySchema(db,3);
  })();
  if(db.pragma('user_version',{simple:true})===3){
    const row=db.prepare('SELECT high_water FROM screen_revision_allocator WHERE singleton=1').safeIntegers().get();
    const max=db.prepare('SELECT MAX(id) AS id FROM screen_revisions').safeIntegers().get().id??0n;
    if(!row||row.high_water<max||row.high_water>9007199254740991n)throw new Error('Screen revision allocator mismatch');
  }
}
module.exports={migrate,LEGACY_SQL,CHECKSUM,V2_SQL,V2_CHECKSUM,V3_SQL,V3_CHECKSUM,signature};
