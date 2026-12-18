const Database = require('better-sqlite3');
const path = require('node:path');
const {migrate}=require('./migrations');
const {categoryRecord,sha256}=require('./categoryHash');

function openDb(filename = process.env.DB_PATH || path.join(__dirname, '..', 'shop.sqlite'),options={}) {
  const db = new Database(filename);
  try{
    db.pragma('foreign_keys = ON');
    db.pragma('busy_timeout = 5000');
    migrate(db,options);
    db.pragma('journal_mode = WAL');
    return db;
  }catch(error){db.close();throw error;}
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
