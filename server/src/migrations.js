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
function signature(db){
  return db.prepare("SELECT type,name,tbl_name,sql FROM sqlite_master WHERE name NOT GLOB 'sqlite_*' ORDER BY type,name")
    .all().map(row=>[row.type,row.name,row.tbl_name,row.sql?.replace(/\s+/g,' ').trim().toLowerCase()]);
}
function expected(withLedger){
  const db=new Database(':memory:');
  try{db.exec(LEGACY_SQL);if(withLedger)db.exec(V1_SQL);return JSON.stringify(signature(db));}
  finally{db.close();}
}
const LEGACY_SIGNATURE=expected(false),V1_SIGNATURE=expected(true);
function verifySchema(db,withLedger){
  if(JSON.stringify(signature(db))!==(withLedger?V1_SIGNATURE:LEGACY_SIGNATURE))
    throw new Error('Unknown or drifted SQLite schema');
  if(db.pragma('foreign_key_check').length)throw new Error('Foreign key violations');
  const check=db.pragma('integrity_check');
  if(check.length!==1||check[0].integrity_check!=='ok')throw new Error('SQLite integrity check failed');
}
function migrate(db,{afterLedger}={}){
  const version=db.pragma('user_version',{simple:true});
  if(version>1||version<0)throw new Error('Unsupported SQLite schema version '+version);
  if(version===1){
    verifySchema(db,true);
    const rows=db.prepare('SELECT version,checksum FROM schema_migrations').all();
    if(rows.length!==1||rows[0].version!==1||rows[0].checksum!==CHECKSUM)throw new Error('SQLite migration ledger mismatch');
    return;
  }
  const objects=db.prepare("SELECT COUNT(*) AS n FROM sqlite_master WHERE name NOT GLOB 'sqlite_*'").get().n;
  if(objects)verifySchema(db,false);
  db.transaction(()=>{
    if(!objects)db.exec(LEGACY_SQL);
    db.exec(V1_SQL);
    db.prepare('INSERT INTO schema_migrations(version,checksum,applied_at) VALUES(1,?,?)').run(CHECKSUM,Date.now());
    if(afterLedger)afterLedger(); // test fault injection; transaction must roll back entirely.
    db.pragma('user_version = 1');
    verifySchema(db,true);
  })();
}
module.exports={migrate,LEGACY_SQL,CHECKSUM,signature};
