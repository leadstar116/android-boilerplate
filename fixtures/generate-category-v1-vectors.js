// Reference vectors use Node's JSON.stringify, independent of the Android canonicalizer.
const fs=require('node:fs');
const path=require('node:path');
const {createHash}=require('node:crypto');
const sha=value=>createHash('sha256').update(Buffer.from(value,'utf8')).digest('hex');
const record=(id,title,sortOrder)=>{
  const canonical=JSON.stringify([id,title,sortOrder]);
  return {id,title,sortOrder,hash:sha(canonical),canonical,utf8Hex:Buffer.from(canonical,'utf8').toString('hex')};
};
const snapshot=(name,tuples)=>{
  const records=tuples.map(t=>record(...t));
  const canonical=JSON.stringify(records.map(r=>r.hash));
  return {name,records,canonical,utf8Hex:Buffer.from(canonical,'utf8').toString('hex'),hash:sha(canonical)};
};
const valid=[
  snapshot('empty',[]),
  snapshot('tied-order',[[1,'Electronics',0],[2,'Home & Living',0],[3,'Accessories',4]]),
  snapshot('unicode-escaping',[[7,'Café / 雪 🛍️',-3],[8,'Quote " slash / backslash \\ newline\n tab\t ctrl\u0001 U+2028\u2028 U+2029\u2029',4]]),
  snapshot('safe-id-bounds',[[1,' leading and trailing ', -2147483648],[9007199254740991,'MAX',2147483647]])
];
const base=valid[1],unchanged={hash:base.hash,unchanged:true};
const body=records=>({hash:sha(JSON.stringify(records.map(r=>r.hash))),unchanged:false,categories:records.map(({id,title,sortOrder,hash})=>({id,title,sortOrder,hash}))});
const badRecord={...base.records[0],hash:'0'.repeat(64)};
const invalid=[
  {name:'duplicate-id',response:body([base.records[0],record(1,base.records[1].title,base.records[1].sortOrder)])},
  {name:'out-of-order',response:body([base.records[1],base.records[0]])},
  {name:'bad-id-type',response:body([{...base.records[0],id:'1'}])},
  {name:'fraction-id',response:body([{...base.records[0],id:1.5}])},
  {name:'unsafe-id',response:body([{...base.records[0],id:9007199254740992}])},
  {name:'bad-order-type',response:body([{...base.records[0],sortOrder:'0'}])},
  {name:'fraction-order',response:body([{...base.records[0],sortOrder:0.5}])},
  {name:'overflow-order',response:body([{...base.records[0],sortOrder:2147483648}])},
  {name:'unpaired-surrogate',response:body([{...base.records[0],title:'\ud800'}])},
  {name:'corrupt-record-hash',response:body([badRecord])},
  {name:'corrupt-snapshot-hash',response:{...body(base.records),hash:'0'.repeat(64)}},
  {name:'missing-categories',response:{hash:base.hash,unchanged:false}},
  {name:'extra-response-field',response:{...body(base.records),trusted:true}},
  {name:'extra-record-field',response:{...body([base.records[0]]),categories:[{id:base.records[0].id,title:base.records[0].title,sortOrder:base.records[0].sortOrder,hash:base.records[0].hash,admin:true}]}},
  {name:'unchanged-with-categories',response:{...unchanged,categories:[]}},
  {name:'empty-with-wrong-hash',response:{hash:base.hash,unchanged:false,categories:[]}}
];
const output={contract:'category-hash-v1',valid,invalid};
fs.writeFileSync(path.join(__dirname,'category-hash-v1-vectors.json'),JSON.stringify(output,null,2)+'\n');
