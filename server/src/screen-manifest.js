const {createHash}=require('node:crypto');
const {TextDecoder}=require('node:util');

const MAX_SAFE=9007199254740991n;
const ID=/^[a-z][a-z0-9_-]*$/;
const IMAGE_SEGMENT=/^[A-Za-z0-9_.-]+$/;
const sha256=bytes=>createHash('sha256').update(bytes).digest('hex');
function invalid(code='screens.invalid'){throw new Error(code);}

// Keep numeric lexemes until endpoint validation, so 1.0, 1e0 and unsafe integers cannot be coerced.
class JsonNumber {constructor(raw){this.raw=raw;}}
function strictJson(text){
  let at=0,values=0;
  const white=()=>{while(at<text.length&&' \t\r\n'.includes(text[at]))at++;};
  function string(){
    if(text[at++]!=='"')invalid('screens.json');
    const start=at-1;
    while(at<text.length){
      const c=text.charCodeAt(at++);
      if(c===34){
        const value=JSON.parse(text.slice(start,at));
        for(let i=0;i<value.length;i++){
          const n=value.charCodeAt(i);
          if(n>=0xd800&&n<=0xdbff){if(++i>=value.length||value.charCodeAt(i)<0xdc00||value.charCodeAt(i)>0xdfff)invalid('screens.unicode');}
          else if(n>=0xdc00&&n<=0xdfff)invalid('screens.unicode');
        }
        return value;
      }
      if(c<32)invalid('screens.json');
      if(c===92){
        if(at>=text.length)invalid('screens.json');
        const escape=text[at++];
        if(escape==='u'){
          if(!/^[0-9a-fA-F]{4}$/.test(text.slice(at,at+4)))invalid('screens.json');
          at+=4;
        }else if(!'"\\/bfnrt'.includes(escape))invalid('screens.json');
      }
    }
    invalid('screens.json');
  }
  function value(depth){
    if(depth>8||++values>30000)invalid('screens.structure');
    white();const c=text[at];
    if(c==='"')return string();
    if(c==='{'){
      at++;white();const out=Object.create(null);
      if(text[at]==='}'){at++;return out;}
      while(true){
        if(text[at]!=='"')invalid('screens.json');
        const key=string();if(Object.hasOwn(out,key))invalid('screens.duplicate_key');
        white();if(text[at++]!==':')invalid('screens.json');
        out[key]=value(depth+1);white();
        if(text[at]==='}'){at++;return out;}
        if(text[at++]!==',')invalid('screens.json');white();
      }
    }
    if(c==='['){
      at++;white();const out=[];
      if(text[at]===']'){at++;return out;}
      while(true){out.push(value(depth+1));white();if(text[at]===']'){at++;return out;}
        if(text[at++]!==',')invalid('screens.json');white();}
    }
    for(const [word,result] of [['true',true],['false',false],['null',null]])
      if(text.startsWith(word,at)){at+=word.length;return result;}
    const match=/^-?(?:0|[1-9][0-9]*)(?:\.[0-9]+)?(?:[eE][+-]?[0-9]+)?/.exec(text.slice(at));
    if(match){at+=match[0].length;return new JsonNumber(match[0]);}
    invalid('screens.json');
  }
  const parsed=value(0);white();if(at!==text.length)invalid('screens.json');return parsed;
}
function keys(value,required,optional=[]){
  if(!value||typeof value!=='object'||Array.isArray(value)||value instanceof JsonNumber)invalid('screens.object');
  const actual=Object.keys(value);
  if(required.some(k=>!Object.hasOwn(value,k))||actual.some(k=>!required.includes(k)&&!optional.includes(k)))invalid('screens.fields');
}
function text(value,max){
  if(typeof value!=='string'||value.length<1||value.length>max||/[\u0000-\u001f\u007f]/.test(value)||
    !Array.from(value).some(c=>c.charCodeAt(0)>0x20))invalid('screens.text');
  return value;
}
function identifier(value){if(!ID.test(text(value,64)))invalid('screens.id');return value;}
function integer(value,min,max){
  if(!(value instanceof JsonNumber)||!(/^(?:0|[1-9][0-9]*)$/.test(value.raw)))invalid('screens.number');
  const n=BigInt(value.raw);if(n<min||n>max)invalid('screens.number');return Number(n);
}
function image(value){
  const path=text(value,240);
  if(!path.startsWith('/images/')||path.includes('..')||path.split('/').slice(2).some(s=>!s||s==='.'||s==='..'||!IMAGE_SEGMENT.test(s)))invalid('screens.image');
}
function validateManifest(raw,variant){
  if(!['v1','v2/core-v1'].includes(variant))invalid('screens.variant');
  const bytes=Buffer.isBuffer(raw)?raw:Buffer.from(raw,'utf8');
  if(bytes.length>(variant==='v1'?65536:262144))invalid('screens.bytes');
  if(bytes.length>=3&&bytes[0]===0xef&&bytes[1]===0xbb&&bytes[2]===0xbf)invalid('screens.bom');
  let decoded;try{decoded=new TextDecoder('utf-8',{fatal:true}).decode(bytes);}catch{invalid('screens.utf8');}
  const document=strictJson(decoded);
  keys(document,['schemaVersion','revision','pages']);
  if(integer(document.schemaVersion,1n,2n)!==(variant==='v1'?1:2))invalid('screens.schema');
  text(document.revision,64);
  const limit=variant==='v1'?30:100;
  if(!Array.isArray(document.pages)||document.pages.length>limit)invalid('screens.pages');
  const ids=new Set();let total=0;const links=[];
  for(const page of document.pages){
    keys(page,['id','title','blocks']);const id=identifier(page.id);text(page.title,80);
    if(ids.has(id))invalid('screens.duplicate_id');ids.add(id);
    if(!Array.isArray(page.blocks)||page.blocks.length>40)invalid('screens.blocks');
    total+=page.blocks.length;if(total>2000)invalid('screens.blocks');
    for(const block of page.blocks){
      keys(block,['type'],['text','path','action']);
      switch(block.type){
        case 'heading':keys(block,['type','text']);text(block.text,160);break;
        case 'text':keys(block,['type','text']);text(block.text,2000);break;
        case 'image':keys(block,['type','path']);image(block.path);break;
        case 'button':{
          keys(block,['type','text','action']);text(block.text,80);
          const a=block.action;keys(a,['type'],['screenId','categoryId','productId']);
          switch(a.type){
            case 'screen':keys(a,['type','screenId']);links.push(identifier(a.screenId));break;
            case 'catalog':keys(a,['type'],['categoryId']);if(Object.hasOwn(a,'categoryId'))integer(a.categoryId,1n,MAX_SAFE);break;
            case 'product':keys(a,['type','productId']);integer(a.productId,1n,MAX_SAFE);break;
            case 'settings':case 'account':keys(a,['type']);break;
            default:invalid('screens.action');
          }break;
        }
        default:invalid('screens.block');
      }
    }
  }
  if(links.some(id=>!ids.has(id)))invalid('screens.link');
  return {bytes,document,digest:sha256(bytes),variant};
}
module.exports={validateManifest,sha256};
