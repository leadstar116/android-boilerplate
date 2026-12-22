const {test,before,after}=require('node:test');
const assert=require('node:assert/strict');
const http=require('node:http');
const {sha256}=require('../src/db');
const {openDb}=require('../src/db');
const {createApp}=require('../src/app');

let db,server,base,deleteCount=0,wireLogouts=0,failDeletes=false,dropNextLogout=false;
before(async()=>{
  db=openDb(':memory:');
  const store={transaction:db.transaction.bind(db),prepare(sql){
    if(sql==='DELETE FROM sessions WHERE token_hash=?'){
      deleteCount++;
      if(failDeletes)throw new Error('simulated database failure');
    }
    return db.prepare(sql);
  }};
  const app=createApp(store,{authRateLimit:100});
  server=http.createServer((req,res)=>{
    if(req.url==='/api/v1/auth/logout'){
      wireLogouts++;
      if(dropNextLogout){
        dropNextLogout=false;
        res.end=function(){this.destroy();return this;};
      }
    }
    app(req,res);
  });
  server.listen(0,'127.0.0.1');
  await new Promise(resolve=>server.once('listening',resolve));
  base='http://127.0.0.1:'+server.address().port+'/api/v1';
});
after(async()=>{
  if(server)await new Promise(resolve=>server.close(resolve));
  if(db)db.close();
});
async function call(path,{method='GET',token,body,authorization}={}){
  const headers={};
  if(body!==undefined)headers['Content-Type']='application/json';
  if(token)headers.Authorization='Bearer '+token;
  if(authorization!==undefined)headers.Authorization=authorization;
  const response=await fetch(base+path,{method,headers,body:body===undefined?undefined:JSON.stringify(body)});
  return {status:response.status,headers:response.headers,body:response.status===204?null:await response.json()};
}
async function create(email){
  const input={email,password:'example-password-123'};
  const response=await call('/auth/register',{method:'POST',body:input});
  assert.equal(response.status,201);
  return {input,token:response.body.token};
}
test('idempotent logout handles repeated, unknown, expired and invalid bearer without leaking existence',async()=>{
  const account=await create('logout-one@example.com');
  const beforeDeletes=deleteCount,beforeWire=wireLogouts;
  const first=await call('/auth/logout',{method:'POST',token:account.token});
  const repeat=await call('/auth/logout',{method:'POST',token:account.token});
  const unknown=await call('/auth/logout',{method:'POST',token:'A'.repeat(43)});
  assert.deepEqual([first.status,repeat.status,unknown.status],[204,204,204]);
  assert.equal(first.body,null);assert.equal(first.headers.get('cache-control'),'no-store');
  assert.equal(deleteCount-beforeDeletes,3);assert.equal(wireLogouts-beforeWire,3);
  assert.equal((await call('/auth/me',{token:account.token})).status,401);
  for(const authorization of [undefined,'Bearer short','Basic '+account.token,'Bearer '+account.token+'!']){
    const response=await call('/auth/logout',{method:'POST',authorization});
    assert.equal(response.status,401);
    assert.equal(response.headers.get('cache-control'),'no-store');
  }
  assert.equal(deleteCount-beforeDeletes,3);
  const expired=await create('logout-expired@example.com');
  db.prepare('UPDATE sessions SET expires_at=0 WHERE token_hash=?').run(sha256(expired.token));
  assert.equal((await call('/auth/logout',{method:'POST',token:expired.token})).status,204);
  assert.equal((await call('/auth/me',{token:expired.token})).status,401);
});
test('logout removes only one exact session while other sessions and users remain valid',async()=>{
  const first=await create('logout-a@example.com'),second=await create('logout-b@example.com');
  const again=await call('/auth/login',{method:'POST',body:first.input});
  assert.equal(again.status,200);
  const beforeDeletes=deleteCount;
  assert.equal((await call('/auth/logout',{method:'POST',token:first.token})).status,204);
  assert.equal(deleteCount-beforeDeletes,1);
  assert.equal((await call('/auth/me',{token:first.token})).status,401);
  assert.equal((await call('/auth/me',{token:again.body.token})).status,200);
  assert.equal((await call('/auth/me',{token:second.token})).status,200);
});
test('lost committed logout response permits one explicit retry and database failure never claims success',async()=>{
  const account=await create('logout-fault@example.com');
  failDeletes=true;
  const failed=await call('/auth/logout',{method:'POST',token:account.token});
  assert.equal(failed.status,500);
  assert.equal((await call('/auth/me',{token:account.token})).status,200);
  failDeletes=false;
  const start=wireLogouts,deleted=deleteCount;
  dropNextLogout=true;
  await assert.rejects(call('/auth/logout',{method:'POST',token:account.token}));
  assert.equal(wireLogouts-start,1);assert.equal(deleteCount-deleted,1);
  assert.equal((await call('/auth/me',{token:account.token})).status,401);
  assert.equal((await call('/auth/logout',{method:'POST',token:account.token})).status,204);
  assert.equal(wireLogouts-start,2);assert.equal(deleteCount-deleted,2);
});
