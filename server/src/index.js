const {openDb,seed}=require('./db');
const {createApp}=require('./app');
const db=openDb();
if(process.env.SEED_DEMO==='1')seed(db);
const port=Number(process.env.PORT||3000);
const server=createApp(db).listen(port,process.env.HOST||'127.0.0.1',()=>console.log('Shop API listening on port '+port));
function close(){server.close(()=>{db.close();process.exit(0);});}
process.on('SIGINT',close);
process.on('SIGTERM',close);
