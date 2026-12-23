const {test,before,after}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const os=require('node:os');
const path=require('node:path');
const {openDb,seed}=require('../src/db');
const {createApp}=require('../src/app');
const {createScreenStore}=require('../src/screen-store');
let db,server,base,screenFile,tmp;
before(async()=>{
  db=openDb(':memory:');seed(db);
  tmp=fs.mkdtempSync(path.join(os.tmpdir(),'shop-test-'));
  screenFile=path.join(tmp,'screens.json');
  fs.copyFileSync(path.join(__dirname,'../config/screens.json'),screenFile);
  server=createApp(db,{screenFile,authRateLimit:100}).listen(0,'127.0.0.1');
  await new Promise((resolve,reject)=>{server.once('listening',resolve);server.once('error',reject);});
  base='http://127.0.0.1:'+server.address().port+'/api/v1';
});
after(async()=>{
  if(server)await new Promise(resolve=>server.close(resolve));
  if(db)db.close();if(tmp)fs.rmSync(tmp,{recursive:true,force:true});
});
async function request(endpoint,options){
  const r=await fetch(base+endpoint,options);return {status:r.status,headers:r.headers,body:[204,304].includes(r.status)?null:await r.json()};
}
function post(body,token){return {method:'POST',headers:{'content-type':'application/json',...(token?{authorization:'Bearer '+token}:{})},body:JSON.stringify(body)};}
test('health and seeded idempotent catalog',async()=>{
  assert.equal((await request('/health')).body.status,'ok');
  seed(db);assert.equal(db.prepare('SELECT COUNT(*) n FROM products').get().n,120);
});
test('category snapshot hash, record hashes and changed record',async()=>{
  const first=(await request('/categories')).body;
  assert.equal(first.categories.length,4);assert.match(first.hash,/^[a-f0-9]{64}$/);
  const stable=(await request('/categories?hash='+first.hash)).body;
  assert.deepEqual(stable,{hash:first.hash,unchanged:true});
  db.prepare('UPDATE categories SET title=? WHERE id=1').run('Tech');
  const changed=(await request('/categories?hash='+first.hash)).body;
  assert.notEqual(first.hash,changed.hash);
  assert.notEqual(first.categories[0].hash,changed.categories[0].hash);
  assert.equal(first.categories[1].hash,changed.categories[1].hash);
  db.prepare('UPDATE categories SET title=? WHERE id=1').run('Electronics');
});
test('category insertion and removal updates snapshot',async()=>{
  const first=(await request('/categories')).body;
  db.prepare('INSERT INTO categories(id,title,sort_order) VALUES(5,?,4)').run('Demo');
  const added=(await request('/categories?hash='+first.hash)).body;
  assert.equal(added.categories.length,5);
  db.prepare('DELETE FROM categories WHERE id=5').run();
  const removed=(await request('/categories?hash='+added.hash)).body;
  assert.equal(removed.categories.length,4);assert.equal(removed.hash,first.hash);
});
test('cursor pagination returns all products without duplicates',async()=>{
  const ids=[];let cursor=null;
  do{
    const r=await request('/products?limit=17'+(cursor?'&cursor='+cursor:''));
    assert.equal(r.status,200);ids.push(...r.body.items.map(p=>p.id));cursor=r.body.nextCursor;
  }while(cursor);
  assert.equal(ids.length,120);assert.equal(new Set(ids).size,120);
});
test('title, category name and category ID search',async()=>{
  const title=await request('/products?q=headphones');assert.ok(title.body.items.length>0);
  assert.ok(title.body.items.every(p=>/headphones/i.test(p.title)));
  const cat=await request('/products?q=Home%20%26%20Living&categoryId=2');
  assert.ok(cat.body.items.length>0);assert.ok(cat.body.items.every(p=>p.categoryId===2));
  const none=await request('/products?q=nonexistent');assert.equal(none.body.items.length,0);
  assert.equal((await request('/products?q=%25')).body.items.length,0);
  assert.equal((await request('/products?q='+encodeURIComponent("' OR 1=1 --"))).body.items.length,0);
});
test('approved native catalog examples use the real seeded IDs and server category order',async()=>{
  const first=await request('/products');
  assert.deepEqual(first.body.items.slice(0,3).map(p=>p.id),[1,2,3]);
  const categories=await request('/categories');
  assert.deepEqual(categories.body.categories.map(c=>[c.id,c.title]),[
    [1,'Electronics'],[2,'Home & Living'],[3,'Accessories'],[4,'Outdoor']]);
  const mugs=await request('/products?q=mug&categoryId=2');
  assert.deepEqual(mugs.body.items.map(p=>p.id),[6,38,70,102]);
  assert.equal(mugs.body.nextCursor,null);
});
test('invalid filters and product detail',async()=>{
  for(const q of ['limit=0','limit=51','limit=1.2','cursor=-1','categoryId=abc','q[]=test'])assert.equal((await request('/products?'+q)).status,400);
  const p=await request('/products/1');assert.equal(p.status,200);assert.equal(p.body.id,1);assert.equal(typeof p.body.priceCents,'number');
  assert.equal((await request('/products/9999')).status,404);
});
test('register, duplicate, credential validation, login and revocation',async()=>{
  const bad=await request('/auth/register',post({email:'x',password:'short'}));assert.equal(bad.status,400);
  const input={email:'demo@example.com',password:'example-password-123'};
  const created=await request('/auth/register',post(input));assert.equal(created.status,201);
  assert.equal(created.body.user.email,input.email);assert.ok(created.body.token);
  assert.notEqual(db.prepare('SELECT password_hash FROM users').get().password_hash,input.password);
  assert.notEqual(db.prepare('SELECT token_hash FROM sessions').get().token_hash,created.body.token);
  assert.equal((await request('/auth/register',post(input))).status,409);
  assert.equal((await request('/auth/login',post({...input,password:'incorrectpassword'}))).status,401);
  const logged=await request('/auth/login',post(input));assert.equal(logged.status,200);
  const token=logged.body.token;
  const profile=await request('/auth/me',{headers:{authorization:'Bearer '+token}});assert.equal(profile.status,200);
  assert.equal((await request('/auth/logout',post({},token))).status,204);
  assert.equal((await request('/auth/me',{headers:{authorization:'Bearer '+token}})).status,401);
  db.prepare('UPDATE sessions SET expires_at=0').run();
  assert.equal((await request('/auth/me',{headers:{authorization:'Bearer '+created.body.token}})).status,401);
});
test('remote screen publication changes without restarting API and honors ETag',async()=>{
  const first=await request('/screens');const etag=first.headers.get('etag');
  assert.equal(first.body.schemaVersion,1);assert.ok(etag);
  assert.equal((await request('/screens',{headers:{'If-None-Match':etag}})).status,304);
  const updated=structuredClone(first.body);updated.revision='2.0';
  updated.pages.push({id:'new-page',title:'New page',blocks:[{type:'text',text:'Server delivered'}]});
  fs.writeFileSync(screenFile,JSON.stringify(updated));
  assert.equal((await request('/screens',{headers:{'If-None-Match':etag}})).status,304);
  createScreenStore(db).publish('v1',Buffer.from(JSON.stringify(updated)));
  const result=await request('/screens',{headers:{'If-None-Match':etag}});
  assert.equal(result.status,200);assert.notEqual(result.headers.get('etag'),etag);assert.equal(result.body.pages.at(-1).id,'new-page');
});
test('catalog and category response contracts retain required fields',async()=>{
  const categories=await request('/categories');
  assert.equal(categories.status,200);
  for(const field of ['id','title','sortOrder','hash'])assert.ok(Object.hasOwn(categories.body.categories[0],field));
  const page=await request('/products?limit=1');
  assert.equal(page.status,200);assert.equal(page.body.items.length,1);
  assert.equal(typeof page.body.nextCursor,'string');
  for(const field of ['id','categoryId','category','title','priceCents','imagePath'])
    assert.ok(Object.hasOwn(page.body.items[0],field));
  const detail=await request('/products/'+page.body.items[0].id);
  assert.equal(detail.status,200);assert.equal(typeof detail.body.description,'string');
});
