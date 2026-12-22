// Run with pinned Node 20: node --expose-gc tools/screen-bench.js
const {validateManifest}=require('../src/screen-manifest');
const pages=Array.from({length:100},(_,i)=>({id:'page'+i,title:'Page '+i,
  blocks:Array.from({length:20},(_,j)=>({type:j%2?'text':'heading',text:`Block ${i}/${j} for bounded rendering`}))}));
const raw=Buffer.from(JSON.stringify({schemaVersion:2,revision:'bench-100',pages}),'utf8');
const runs=100;const values=[];
if(global.gc)global.gc();const before=process.memoryUsage();
for(let n=0;n<runs;n++){
  const started=process.hrtime.bigint();
  const manifest=validateManifest(raw,'v2/core-v1');
  if(!manifest.document.pages.find(page=>page.id==='page99'))throw new Error('screens.selection');
  values.push(Number(process.hrtime.bigint()-started)/1e6);
}
const after=process.memoryUsage();values.sort((a,b)=>a-b);
console.log(JSON.stringify({runtime:process.version,bytes:raw.length,pages:100,blocks:2000,runs,
  parseValidateSelectMedianMs:values[49],parseValidateSelectP95Ms:values[94],
  memoryMethod:'process.memoryUsage heapUsed/RSS before and after 100 parses with optional pre-run global.gc',
  before:{heapUsed:before.heapUsed,rss:before.rss},after:{heapUsed:after.heapUsed,rss:after.rss},
  gcExposed:typeof global.gc==='function'},null,2));
