// Optional offline Chromium/CDP review. Node 24+ supplies the built-in WebSocket.
// Usage: node browser-review.js "C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe"
const fs=require('fs'),os=require('os'),path=require('path'),{spawn}=require('child_process');
const {contrast}=require('./contrast-check');
const chrome=process.argv[2];
if(!chrome||!fs.existsSync(chrome)||typeof WebSocket!=='function')throw Error('Pass a Chromium executable; Node 24+ is required');
const profile=fs.mkdtempSync(path.join(os.tmpdir(),'shop-phase31-browser-'));
const child=spawn(chrome,['--headless=new','--disable-gpu','--no-first-run','--no-default-browser-check','--remote-debugging-port=0',`--user-data-dir=${profile}`,'about:blank'],{stdio:'ignore',windowsHide:true});
const sleep=ms=>new Promise(resolve=>setTimeout(resolve,ms));
async function main(){
  let port;
  for(let i=0;i<100;i++){const file=path.join(profile,'DevToolsActivePort');if(fs.existsSync(file)){port=Number(fs.readFileSync(file,'utf8').split('\n')[0]);break;}await sleep(100);}
  if(!port)throw Error('Chromium DevTools did not start');
  const targets=await (await fetch(`http://127.0.0.1:${port}/json/list`)).json();
  const ws=new WebSocket(targets.find(x=>x.type==='page').webSocketDebuggerUrl);
  await new Promise((resolve,reject)=>{ws.addEventListener('open',resolve,{once:true});ws.addEventListener('error',reject,{once:true});});
  let serial=0;const pending=new Map(),errors=[],failed=[],external=[];
  ws.addEventListener('message',event=>{const value=JSON.parse(event.data);if(value.id){const p=pending.get(value.id);pending.delete(value.id);value.error?p.reject(Error(value.error.message)):p.resolve(value.result);}else if(value.method==='Runtime.exceptionThrown')errors.push(value.params.exceptionDetails.text);else if(value.method==='Network.loadingFailed')failed.push(value.params.errorText);else if(value.method==='Network.requestWillBeSent'&&/^https?:/.test(value.params.request.url))external.push(value.params.request.url);});
  const send=(method,params={})=>new Promise((resolve,reject)=>{const id=++serial;pending.set(id,{resolve,reject});ws.send(JSON.stringify({id,method,params}));});
  const evalJs=async expression=>{const result=await send('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true});if(result.exceptionDetails)throw Error(result.exceptionDetails.text);return result.result.value;};
  await send('Runtime.enable');await send('Network.enable');await send('Page.enable');
  await send('Emulation.setDeviceMetricsOverride',{width:1510,height:1200,deviceScaleFactor:1,mobile:false});
  await send('Page.navigate',{url:'file:///'+path.join(__dirname,'index.html').replace(/\\/g,'/')});await sleep(700);
  const initial=await evalJs(`({boards:document.querySelectorAll('.board').length,ready:document.querySelectorAll('.device').length})`);
  if(initial.boards!==32||initial.ready!==32)throw Error(`Board render failed: ${JSON.stringify(initial)}`);
  let states=0,overflow=[];
  for(const screen of ['catalog','detail','login','register','account','settings','explore','remote']){
    const values=await evalJs(`Array.from(document.querySelectorAll('#${screen} select option'),o=>o.value)`);
    for(const value of values){
      await evalJs(`(()=>{const s=document.querySelector('#${screen} select');s.value=${JSON.stringify(value)};s.dispatchEvent(new Event('change',{bubbles:true}))})()`);
      await sleep(30);
      const info=await evalJs(`(()=>{const d=document.querySelector('#${screen} .device'),v=d.querySelector('.viewport');return {w:v.clientWidth,scroll:v.scrollWidth,images:Array.from(d.querySelectorAll('img'),i=>({ok:i.complete&&i.naturalWidth>0,src:i.getAttribute('src')}))}})()`);states++;
      if(info.scroll>info.w+1)overflow.push(`${screen}/${value}: ${info.scroll}>${info.w}`);
      if(info.images.some(i=>!i.ok))throw Error(`Image failed: ${screen}/${value} ${JSON.stringify(info.images)}`);
    }
  }
  // Return primary frames to defaults before geometry checks.
  for(const [screen,value] of Object.entries({catalog:'results',detail:'content',login:'ready',register:'ready',account:'verified',settings:'default',explore:'directory',remote:'discover'}))
    await evalJs(`(()=>{let s=document.querySelector('#${screen} select');s.value='${value}';s.dispatchEvent(new Event('change',{bubbles:true}))})()`);
  const geometry=await evalJs(`(()=>{const q=s=>document.querySelector(s),size=e=>{let r=e.getBoundingClientRect();return {w:r.width,h:r.height}},g={};for(let [name,selector] of Object.entries({standard:'#catalog .device',narrow:'.board.narrow .device',wide:'.board.wide .device',landscape:'.board.landscape .device',search:'#catalog .search-field',chip:'#catalog .chip',field:'#login .input-look',reveal:'#login .eye',swatch:'#settings .swatch',image:'#detail .hero-media',row:'#catalog .product-row'})){g[name]=size(q(selector));}g.inner=Object.fromEntries(['standard','narrow','wide','landscape'].map((n,i)=>[n,q(['#catalog .device','.board.narrow .device','.board.wide .device','.board.landscape .device'][i]).clientWidth]));g.thirdRowBottom=q('#catalog .product-row:nth-child(3)').getBoundingClientRect().bottom;g.navTop=q('#catalog .bottom-nav').getBoundingClientRect().top;g.outlines=Object.fromEntries(['#catalog .search-field','#catalog .chip:not(.selected)','#login .input-look','#settings .swatch:not(.selected)','#explore .icon-button','#remote .remote-image'].map(s=>[s,getComputedStyle(q(s)).borderTopColor]));return g})()`);
  for(const [name,w,h] of [['standard',406,860],['narrow',336,860],['wide',486,860],['landscape',656,406]])if(Math.abs(geometry[name].w-w)>1||Math.abs(geometry[name].h-h)>1)throw Error(`Viewport ${name}: ${JSON.stringify(geometry[name])}`);
  for(const [name,w] of [['standard',390],['narrow',320],['wide',470],['landscape',640]])if(geometry.inner[name]!==w)throw Error(`Inner viewport ${name}: ${geometry.inner[name]}`);
  if(geometry.thirdRowBottom>geometry.navTop)throw Error('Three complete catalog rows do not fit');
  for(const name of ['search','chip','field','reveal','swatch'])if(geometry[name].w<48||geometry[name].h<48)throw Error(`Small target ${name}: ${JSON.stringify(geometry[name])}`);
  for(const value of Object.values(geometry.outlines))if(value!=='rgb(125, 137, 128)')throw Error(`Wrong outline ${value}`);
  const detailImages=await evalJs(`(()=>{const b=document.querySelector('#detail'),s=b.querySelector('select');return ['content','loading','image-error'].map(v=>{s.value=v;s.dispatchEvent(new Event('change',{bubbles:true}));let r=b.querySelector('.hero-media').getBoundingClientRect();return [v,r.width,r.height]})})()`);
  if(detailImages.some(x=>Math.abs(x[1]-detailImages[0][1])>1||Math.abs(x[2]-detailImages[0][2])>1))throw Error(`Detail hero jumps: ${JSON.stringify(detailImages)}`);
  const media=await evalJs(`(()=>{let b=document.querySelector('#catalog'),s=b.querySelector('select');return ['results','skeleton'].map(v=>{s.value=v;s.dispatchEvent(new Event('change',{bubbles:true}));let r=b.querySelector('.product-row').getBoundingClientRect(),i=b.querySelector('.product-row img,.product-row .product-image').getBoundingClientRect();return [v,r.width,r.height,i.width,i.height]})})()`);
  if(media[0].slice(1).some((x,i)=>Math.abs(x-media[1][i+1])>1))throw Error(`Catalog skeleton jumps: ${JSON.stringify(media)}`);
  const clear=await evalJs(`(()=>{let b=document.querySelector('#catalog'),s=b.querySelector('select');s.value='filtered';s.dispatchEvent(new Event('change',{bubbles:true}));return [b.querySelector('.clear'),b.querySelector('.filter-clear')].map(e=>{let r=e.getBoundingClientRect();return [r.width,r.height]})})()`);
  if(clear.some(x=>x[0]<48||x[1]<48))throw Error(`Small clear target: ${JSON.stringify(clear)}`);
  const theme=await evalJs(`(()=>{let b=document.querySelector('#settings'),s=b.querySelector('select'),out={};for(let v of ['default','ocean','violet','amber','rose','slate','bright','dark','saturated','custom']){s.value=v;s.dispatchEvent(new Event('change',{bubbles:true}));let p=b.querySelector('.primary-btn'),sp=b.querySelector('.sample-btn'),link=b.querySelector('.secondary-btn');out[v]={surface:getComputedStyle(p).backgroundColor,on:getComputedStyle(p).color,preview:getComputedStyle(sp).backgroundColor,previewOn:getComputedStyle(sp).color,link:getComputedStyle(link).color};}return out})()`);
  const rgb=string=>'#'+string.match(/\d+/g).slice(0,3).map(x=>Number(x).toString(16).padStart(2,'0')).join('').toUpperCase();
  const expected={default:'#245B51',ocean:'#1D4ED8',violet:'#9333EA',amber:'#B45309',rose:'#BD294D',slate:'#263238',bright:'#F9D65C',dark:'#173F35',saturated:'#FF0066'};
  for(const [name,colors] of Object.entries(theme)){
    if(name!=='custom'&&rgb(colors.surface)!==expected[name])throw Error(`Changed visible ${name} accent: ${colors.surface}`);
    if(contrast(rgb(colors.surface),rgb(colors.on))<4.5||contrast(rgb(colors.preview),rgb(colors.previewOn))<4.5||contrast(rgb(colors.link),'#FFFFFF')<4.5)throw Error(`Theme contrast ${name}: ${JSON.stringify(colors)}`);
  }
  const risks=await evalJs(`Array.from(document.querySelectorAll('#responsive~.boards .board'),b=>{const d=b.querySelector('.device'),v=d.querySelector('.viewport'),n=d.querySelector('.bottom-nav'),r=d.getBoundingClientRect();return {label:b.dataset.label,w:r.width,h:r.height,scroll:v.scrollHeight,view:v.clientHeight,over:v.scrollWidth>v.clientWidth+1,navOver:n&&n.scrollWidth>n.clientWidth+1}})`);
  if(risks.some(x=>x.over||x.navOver))throw Error(`Responsive overflow: ${JSON.stringify(risks)}`);
  if(errors.length||failed.length||external.length||overflow.length)throw Error(JSON.stringify({errors,failed,external,overflow}));
  if(process.argv.includes('--capture')){
    const output=path.join(__dirname,'review');fs.mkdirSync(output,{recursive:true});
    await evalJs(`document.querySelector('.review-nav').style.display='none'`);
    const shots=[['catalog','results'],['detail','content'],['login','ready'],['register','ready'],['account','verified'],['settings','default'],['explore','directory'],['remote','discover'],
      ['catalog','current'],['catalog','category-error'],['account','capacity'],['account','pending'],['account','failed'],['account','verified-pending'],
      ['remote','unsupported-empty'],['remote','invalid-empty'],['settings','saturated']];
    for(const [screen,variant] of shots){
      const box=await evalJs(`(()=>{const b=document.querySelector('#${screen}');const s=b.querySelector('select');s.value='${variant}';s.dispatchEvent(new Event('change',{bubbles:true}));b.scrollIntoView({block:'center'});const r=b.getBoundingClientRect();return {x:r.x+window.scrollX,y:r.y+window.scrollY,width:r.width,height:r.height}})()`);
      await sleep(70);
      const capture=await send('Page.captureScreenshot',{format:'png',captureBeyondViewport:true,clip:{...box,scale:1}});
      fs.writeFileSync(path.join(output,`${screen}-${variant}.png`),Buffer.from(capture.data,'base64'));
    }
    const riskCount=await evalJs(`document.querySelectorAll('#responsive~.boards .board').length`);
    for(let i=0;i<riskCount;i++){
      const box=await evalJs(`(()=>{const b=document.querySelectorAll('#responsive~.boards .board')[${i}];b.scrollIntoView({block:'center'});const r=b.getBoundingClientRect();return {x:r.x+window.scrollX,y:r.y+window.scrollY,width:r.width,height:r.height}})()`);
      await sleep(70);
      const capture=await send('Page.captureScreenshot',{format:'png',captureBeyondViewport:true,clip:{...box,scale:1}});
      fs.writeFileSync(path.join(output,`responsive-${String(i+1).padStart(2,'0')}.png`),Buffer.from(capture.data,'base64'));
    }
  }
  console.log(JSON.stringify({boards:initial.boards,states,geometry,detailImages,catalogMedia:media,clearTargets:clear,theme,risks,pageErrors:errors,failedRequests:failed,externalRequests:external},null,2));
  ws.close();
}
main().catch(error=>{console.error(error);process.exitCode=1;}).finally(()=>{child.kill();if(path.basename(profile).startsWith('shop-phase31-browser-')&&path.dirname(profile)===os.tmpdir())try{fs.rmSync(profile,{recursive:true,force:true});}catch(_ignored){}});
