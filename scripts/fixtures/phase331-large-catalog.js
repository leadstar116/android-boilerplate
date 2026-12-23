#!/usr/bin/env node
// Test fixture only: always creates a new database under the OS temporary directory.
const fs=require('node:fs');
const os=require('node:os');
const path=require('node:path');
const {openDb,seed}=require('../../server/src/db');

const directory=fs.mkdtempSync(path.join(os.tmpdir(),'shop-phase331-stress-'));
const filename=path.join(directory,'shop.sqlite');
const db=openDb(filename);
try{
  seed(db);
  const insert=db.prepare('INSERT INTO products(id,category_id,title,description,price_cents,image_path) VALUES(?,?,?,?,?,?)');
  db.transaction(()=>{
    for(let id=121;id<=10120;id++){
      const category=(id-1)%4+1;
      insert.run(id,category,`Catalog fixture item ${id}`,
        `Deterministic paging fixture item ${id}.`,1000+id%15000,`/images/category-${category}.png`);
    }
  })();
  const count=db.prepare('SELECT COUNT(*) AS count FROM products').get().count;
  if(count!==10120)throw new Error('Fixture count mismatch');
  console.log(JSON.stringify({database:filename,products:count}));
}finally{db.close();}
