#!/usr/bin/env node
// Local operator tool. No HTTP publication endpoint is installed.
const fs=require('node:fs');
const {openDb}=require('../src/db');
const {createScreenStore,DEFAULT_FILE}=require('../src/screen-store');
const {validateManifest}=require('../src/screen-manifest');

function options(argv){
  const [command,...rest]=argv;
  if(!['validate','dry-run','publish','list','current','rollback'].includes(command))throw new Error('screens.command');
  const out={command};
  for(let i=0;i<rest.length;i+=2){
    const name=rest[i];if(!['--variant','--file','--db','--revision-id','--expected-digest'].includes(name)||!rest[i+1]||out[name])throw new Error('screens.option');
    out[name]=rest[i+1];
  }
  out.variant=out['--variant']??'v2/core-v1';
  if(!['v1','v2/core-v1'].includes(out.variant))throw new Error('screens.variant');
  return out;
}
function main(argv){
  const o=options(argv);
  if(['validate','dry-run','publish'].includes(o.command)&&!o['--file'])throw new Error('screens.file_required');
  const checked=o['--file']?validateManifest(fs.readFileSync(o['--file']),o.variant):null;
  if(o.command==='validate'||o.command==='dry-run')return {
    valid:true,variant:o.variant,digest:checked.digest,bytes:checked.bytes.length,pages:checked.document.pages.length};
  const db=openDb(o['--db']);
  try{
    const store=createScreenStore(db);store.bootstrap(DEFAULT_FILE);
    if(o.command==='publish'){
      const result=store.publish(o.variant,checked.bytes);
      return {variant:o.variant,generation:result.generation,revisionId:result.revisionId,digest:result.digest};
    }
    if(o.command==='rollback'){
      const id=Number(o['--revision-id']);
      const result=store.rollback(o.variant,id,o['--expected-digest']);
      return {variant:o.variant,generation:result.generation,revisionId:result.revisionId,digest:result.digest};
    }
    if(o.command==='list')return {variant:o.variant,history:store.list(o.variant)};
    const item=store.current(o.variant);
    return {variant:o.variant,generation:item?.generation??null,revisionId:item?.revisionId??null,digest:item?.digest??null};
  }finally{db.close();}
}
if(require.main===module){
  try{console.log(JSON.stringify(main(process.argv.slice(2))));}
  catch(error){console.error(error.message);process.exitCode=1;}
}
module.exports={main};
