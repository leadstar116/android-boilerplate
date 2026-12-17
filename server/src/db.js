const Database = require('better-sqlite3');
const { createHash } = require('node:crypto');
const path = require('node:path');

const sha256 = value => createHash('sha256').update(value).digest('hex');
function categoryRecord(id, title, sortOrder) {
  return { id, title, sortOrder, hash: sha256(JSON.stringify([id,title,sortOrder])) };
}
function openDb(filename = process.env.DB_PATH || path.join(__dirname, '..', 'shop.sqlite')) {
  const db = new Database(filename);
  db.pragma('foreign_keys = ON');
  db.pragma('journal_mode = WAL');
  db.pragma('busy_timeout = 5000');
  db.exec(`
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
  `);
  return db;
}
function seed(db) {
  db.transaction(() => {
    if (db.prepare("SELECT value FROM metadata WHERE key='seeded'").get()) return;
    const categories = ['Electronics','Home & Living','Accessories','Outdoor'];
    const c = db.prepare('INSERT OR IGNORE INTO categories(id,title,sort_order) VALUES (?,?,?)');
    categories.forEach((title,i) => c.run(i+1,title,i));
    const titles = [
      ['Wireless Headphones','Portable Speaker','Desk Charger','USB-C Hub','Reading Light','Digital Clock','Travel Adapter','Bluetooth Keyboard'],
      ['Cotton Throw','Ceramic Mug','Desk Organizer','Linen Cushion','Glass Bottle','Storage Basket','Bamboo Tray','Table Lamp'],
      ['Canvas Tote','Everyday Backpack','Travel Pouch','Classic Wallet','Laptop Sleeve','Key Organizer','Sunglasses Case','Card Holder'],
      ['Trail Bottle','Camp Lantern','Picnic Blanket','Travel Towel','Insulated Flask','Outdoor Stool','Dry Bag','Hiking Cap']
    ];
    const p = db.prepare('INSERT OR IGNORE INTO products(id,category_id,title,description,price_cents,image_path) VALUES(?,?,?,?,?,?)');
    for(let n=0;n<120;n++) {
      const cat=n%4, title=titles[cat][Math.floor(n/4)%8], edition=Math.floor(n/32)+1;
      p.run(n+1,cat+1,title+(edition===1?'':' · Edition '+edition),`A practical ${title.toLowerCase()} for everyday use. Sample catalog item.`,1299+(n*731)%16000,`/images/category-${cat+1}.png`);
    }
    db.prepare("INSERT INTO metadata(key,value) VALUES('seeded','1')").run();
  })();
}
module.exports = { openDb, seed, categoryRecord, sha256 };
