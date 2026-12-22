const express=require('express');
const helmet=require('helmet');
const { rateLimit }=require('express-rate-limit');
const path=require('node:path');
const { categoryRecord,sha256 }=require('./db');
const {snapshotHash}=require('./categoryHash');
const { hashPassword,verifyPassword,newSession,authenticate }=require('./auth');
const {createScreenStore}=require('./screen-store');
const {validateManifest}=require('./screen-manifest');
const validId=v=>typeof v==='string'&&/^\d+$/.test(v)&&Number.isSafeInteger(Number(v))&&Number(v)>0;
const run=fn=>(req,res,next)=>Promise.resolve().then(()=>fn(req,res,next)).catch(next);
const dummyHash='00000000000000000000000000000000:'+ '0'.repeat(128);
function credentials(body) {
  const email=typeof body?.email==='string'?body.email.trim().toLowerCase():'';
  const password=body?.password;
  return email.length<=254&&/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)&&typeof password==='string'&&password.length>=8&&password.length<=128?{email,password}:null;
}
function createApp(db,{screenFile=path.join(__dirname,'..','config','screens.json'),authRateLimit=20}={}) {
  const screens=createScreenStore(db);screens.bootstrap(screenFile);
  const app=express();app.disable('x-powered-by');
  app.set('etag',false);
  app.use(helmet());
  app.use(express.json({limit:'16kb'}));
  app.use('/images',express.static(path.join(__dirname,'..','public','images'),{maxAge:'1d',immutable:false}));
  app.get('/api/v1/health',(req,res)=>res.json({status:'ok',apiVersion:1}));
  app.get('/api/v1/categories',(req,res)=>{
    const categories=db.prepare('SELECT id,title,sort_order FROM categories ORDER BY sort_order,id').all().map(r=>categoryRecord(r.id,r.title,r.sort_order));
    const hash=snapshotHash(categories);
    if(req.query.hash===hash) return res.json({hash,unchanged:true});
    res.json({hash,unchanged:false,categories});
  });
  const fields="p.id,p.category_id AS categoryId,c.title AS category,p.title,p.price_cents AS priceCents,p.image_path AS imagePath";
  const from=" FROM products p JOIN categories c ON c.id=p.category_id";
  const select="SELECT "+fields+from;
  app.get('/api/v1/products',(req,res)=>{
    const {q='',categoryId,cursor,limit='20'}=req.query;
    if(typeof q!=='string'||q.length>100||!validId(limit)||Number(limit)>50
      ||(categoryId!==undefined&&!validId(categoryId))||(cursor!==undefined&&!validId(cursor))) return res.status(400).json({error:'Invalid catalog filters'});
    const conditions=['p.active=1'],params=[];
    if(cursor){conditions.push('p.id>?');params.push(Number(cursor));}
    if(categoryId){conditions.push('p.category_id=?');params.push(Number(categoryId));}
    if(q.trim()){
      const term='%'+q.trim().replace(/[\\%_]/g,m=>'\\'+m)+'%';
      conditions.push("(p.title LIKE ? ESCAPE '\\' COLLATE NOCASE OR c.title LIKE ? ESCAPE '\\' COLLATE NOCASE)");
      params.push(term,term);
    }
    const rows=db.prepare(select+' WHERE '+conditions.join(' AND ')+' ORDER BY p.id LIMIT ?').all(...params,Number(limit)+1);
    const hasMore=rows.length>Number(limit); if(hasMore) rows.pop();
    res.json({items:rows,nextCursor:hasMore?String(rows[rows.length-1].id):null});
  });
  app.get('/api/v1/products/:id',(req,res)=>{
    if(!validId(req.params.id))return res.status(400).json({error:'Invalid product id'});
    const product=db.prepare('SELECT '+fields+',p.description'+from+' WHERE p.active=1 AND p.id=?').get(Number(req.params.id));
    if(!product)return res.status(404).json({error:'Product not found'});
    res.json(product);
  });
  function serveScreen(req,res,variant){
    const item=screens.current(variant);
    if(!item)return res.status(503).json({error:'screens_unavailable'});
    if(validateManifest(item.raw,variant).digest!==item.digest)throw new Error('screens.current_corrupt');
    const etag='"'+item.digest+'"';
    res.set({'ETag':etag,'Cache-Control':'no-cache'});
    res.set({'X-Screen-SHA256':item.digest,
      'X-Screen-Revision-Id':String(item.revisionId),'X-Screen-Generation':String(item.generation)});
    if(req.get('If-None-Match')===etag)return res.status(304).end();
    return res.status(200).set('Content-Type','application/json; charset=utf-8').send(item.raw);
  }
  app.get('/api/v1/screens',(req,res)=>serveScreen(req,res,'v1'));
  app.get('/api/v1/screens/v2',(req,res)=>{
    if(Object.keys(req.query).length!==1||req.query.capabilities!=='core-v1')
      return res.status(406).json({error:'unsupported_screen_capabilities'});
    return serveScreen(req,res,'v2/core-v1');
  });
  app.use('/api/v1/auth',(req,res,next)=>{res.set('Cache-Control','no-store');next();});
  const limiter=rateLimit({windowMs:15*60*1000,limit:authRateLimit,standardHeaders:'draft-7',legacyHeaders:false,message:{error:'Too many authentication attempts. Try again later.'}});
  app.post('/api/v1/auth/register',limiter,run(async(req,res)=>{
    const input=credentials(req.body);if(!input)return res.status(400).json({error:'Valid email and password (8–128 characters) required'});
    const passwordHash=await hashPassword(input.password);
    try {
      const result=db.prepare('INSERT INTO users(email,password_hash,created_at) VALUES(?,?,?)').run(input.email,passwordHash,Date.now());
      res.status(201).json(newSession(db,{id:Number(result.lastInsertRowid),email:input.email}));
    } catch(e){if(e.code==='SQLITE_CONSTRAINT_UNIQUE')return res.status(409).json({error:'Email already registered'});throw e;}
  }));
  app.post('/api/v1/auth/login',limiter,run(async(req,res)=>{
    const input=credentials(req.body);if(!input)return res.status(400).json({error:'Invalid email or password'});
    const user=db.prepare('SELECT id,email,password_hash FROM users WHERE email=?').get(input.email);
    const valid=await verifyPassword(input.password,user?user.password_hash:dummyHash);
    if(!user||!valid)return res.status(401).json({error:'Invalid email or password'});
    res.json(newSession(db,user));
  }));
  app.get('/api/v1/auth/me',authenticate(db),(req,res)=>res.json({user:req.user}));
  app.post('/api/v1/auth/logout',run((req,res)=>{
    const auth=req.get('Authorization')||'';
    if(!/^Bearer [A-Za-z0-9_-]{43}$/.test(auth))return res.status(401).json({error:'Authentication required'});
    db.prepare('DELETE FROM sessions WHERE token_hash=?').run(sha256(auth.slice(7)));
    res.status(204).end();
  }));
  app.use((req,res)=>res.status(404).json({error:'Route not found'}));
  app.use((err,req,res,next)=>{
    if(res.headersSent)return next(err);
    if(err.type==='entity.parse.failed')return res.status(400).json({error:'Invalid JSON'});
    if(err.type==='entity.too.large')return res.status(413).json({error:'Request too large'});
    console.error('Request failed:',err.message);
    res.status(500).json({error:'Server error'});
  });
  return app;
}
module.exports={createApp};
