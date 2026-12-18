const {createHash}=require('node:crypto');
const sha256=value=>createHash('sha256').update(value,'utf8').digest('hex');
function validate(id,title,sortOrder){
  if(!Number.isSafeInteger(id)||id<=0||typeof title!=='string'||!title.length||title.length>200||
    !Number.isInteger(sortOrder)||sortOrder< -2147483648||sortOrder>2147483647)
    throw new Error('Invalid category values');
  for(let i=0;i<title.length;i++){
    const code=title.charCodeAt(i);
    if(code>=0xd800&&code<=0xdbff){
      const next=title.charCodeAt(++i);
      if(!(next>=0xdc00&&next<=0xdfff))throw new Error('Unpaired surrogate');
    }else if(code>=0xdc00&&code<=0xdfff)throw new Error('Unpaired surrogate');
  }
}
function categoryRecord(id,title,sortOrder){
  validate(id,title,sortOrder);
  return {id,title,sortOrder,hash:sha256(JSON.stringify([id,title,sortOrder]))};
}
function snapshotHash(records){
  let previous=null;
  for(const record of records){
    validate(record.id,record.title,record.sortOrder);
    if(previous&&(record.sortOrder<previous.sortOrder||record.sortOrder===previous.sortOrder&&record.id<=previous.id))
      throw new Error('Categories not ordered');
    previous=record;
  }
  return sha256(JSON.stringify(records.map(record=>record.hash)));
}
module.exports={categoryRecord,snapshotHash,sha256};
