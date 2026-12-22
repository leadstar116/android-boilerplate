/* Editable offline design source. No network requests, installed app code, or external assets. */
const A='assets/';
const products={
  headphones:{id:1,title:'Wireless Headphones',category:'Electronics',price:'$12.99',image:'concept-wireless-headphones.jpg'},
  throw:{id:2,title:'Cotton Throw',category:'Home & Living',price:'$20.30',image:'concept-cotton-throw.jpg',description:'A practical cotton throw for everyday use. Sample catalog item.'},
  tote:{id:3,title:'Canvas Tote',category:'Accessories',price:'$27.61',image:'concept-canvas-tote.jpg'},
  mug:{id:6,title:'Ceramic Mug',category:'Home & Living',price:'$49.54',image:'concept-ceramic-mug.jpg'},
  trail:{id:4,title:'Trail Bottle',category:'Outdoor',price:'$34.92',image:'current-category-4.png'}
};
const mugEditions=[products.mug,{...products.mug,id:38,title:'Ceramic Mug · Edition 2',price:'$123.46'},
  {...products.mug,id:70,title:'Ceramic Mug · Edition 3',price:'$37.38'},
  {...products.mug,id:102,title:'Ceramic Mug · Edition 4',price:'$111.30'}];
const variants={
  catalog:{results:'First results · concept photos',current:'Current API images',skeleton:'Initial loading',filtered:'Mug + Home & Living',empty:'No matches',offline:'Cached categories · offline',error:'Initial error',
    'category-loading':'Category refresh · products retained','category-error':'Category retry · products retained',
    'append-loading':'Loading next page','append-error':'Append retry',end:'Mug results · end',long:'Long title',focus:'Keyboard focus'},
  detail:{content:'Cotton Throw · concept',current:'Current API image',loading:'Loading skeleton',unavailable:'Unavailable / not found','image-error':'Image failure',long:'Long description'},
  login:{ready:'Ready','local-email':'Invalid email','local-password':'Invalid password',invalid:'Invalid credentials',submitting:'Submitting',network:'Network unavailable',rate:'Rate limited',generic:'Request error',capacity:'Pending sign-outs full'},
  register:{ready:'Ready','local-email':'Invalid email','local-password':'Invalid password',invalid:'Server validation error',duplicate:'Duplicate email',submitting:'Submitting',network:'Network unavailable',rate:'Rate limited',generic:'Request error',capacity:'Pending sign-outs full'},
  account:{checking:'Checking · no user',verified:'Verified','verified-pending':'Verified + previous pending',signedout:'Signed out',unverified:'Checking saved session','unverified-pending':'Checking + previous pending',offline:'Verification offline','offline-pending':'Offline + previous pending','offline-empty':'Offline · no local user',error:'Verification error','error-pending':'Error + previous pending','error-empty':'Request error · no user',expired:'Expired','expired-pending':'Expired + pending',
    'signing-out':'Sign-out in progress',revoking:'Retry in progress','revoking-user':'Retry with valid account',pending:'Server sign-out pending',failed:'Remote revocation failed',complete:'Server sign-out confirmed',storage:'Local storage error','storage-user':'Storage error + local user',reset:'Reset warning',capacity:'Pending sign-outs full'},
  settings:{default:'Forest selected',custom:'Unapplied bright preview',invalid:'Invalid hex',bright:'Saved bright custom',dark:'Saved dark custom',saturated:'Saved saturated custom',reset:'Reset to Forest',ocean:'Ocean swatch',violet:'Violet swatch',amber:'Amber swatch',rose:'Rose swatch',slate:'Slate swatch'},
  explore:{directory:'Current directory',loading:'Loading',refresh:'Refreshing with saved pages',cached:'Saved pages · offline',empty:'No pages',error:'Initial error',hundred:'100-page stress sample'},
  remote:{discover:'Discover page',about:'About page',loading:'Loading',refresh:'Refreshing saved page',offline:'Saved page · offline',unsupported:'Unsupported + cache',invalid:'Invalid + cache','unsupported-empty':'Unsupported · no cache','invalid-empty':'Invalid · no cache','error-empty':'Network error · no cache',missing:'Removed page',actions:'Allowed action specimen',long:'Long text'}
};
const labels={catalog:'Catalog',detail:'Product detail',login:'Login',register:'Registration',account:'Account',settings:'Settings',explore:'Explore directory',remote:'Remote page'};
const paths={back:'M15 18 9 12l6-6',next:'m9 18 6-6-6-6',search:'M21 21l-4.4-4.4 M19 11a8 8 0 1 1-16 0 8 8 0 0 1 16 0',
  close:'M18 6 6 18 M6 6l12 12',check:'M20 6 9 17l-5-5',warning:'M12 3 2 21h20L12 3z M12 9v5 M12 18h.01',
  offline:'M2 8c6-6 14-6 20 0 M5 11c4-4 10-4 14 0 M9 15c2-2 4-2 6 0 M2 22 22 2',
  progress:'M12 3a9 9 0 1 1-9 9',refresh:'M20 5v5h-5 M4 19v-5h5 M5 9a8 8 0 0 1 14-2 M19 15a8 8 0 0 1-14 2',
  clock:'M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z M12 7v5l3 2',
  shop:'M3 10 12 3l9 7v11H3V10z M9 21v-7h6v7',explore:'M3 3h7v7H3z M14 3h7v7h-7z M3 14h7v7H3z M14 14h7v7h-7z',
  account:'M12 11a4 4 0 1 0 0-8 4 4 0 0 0 0 8z M4 21a8 8 0 0 1 16 0',settings:'M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6z M4 12h2 M18 12h2 M12 4v2 M12 18v2 M6.4 6.4l1.4 1.4 M16.2 16.2l1.4 1.4 M17.6 6.4l-1.4 1.4 M7.8 16.2l-1.4 1.4'};
function icon(name){return `<svg class="icon" viewBox="0 0 24 24" aria-hidden="true" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="${paths[name]||paths.warning}"/></svg>`;}
function button(text,kind='primary'){return `<div class="${kind}-btn control">${text}</div>`;}
function status(kind,title,copy,action=''){const shape=kind==='error'?'warning':kind==='offline'?'offline':kind==='success'?'check':kind==='pending'?'clock':'progress';return `<div class="status-panel ${kind}"><div class="status-icon" aria-hidden="true">${icon(shape)}</div><div><h2>${title}</h2><p>${copy}</p>${action?`<div class="status-action">${button(action,'secondary')}</div>`:''}</div></div>`;}
function empty(shape,title,copy,action,secondary=false){return `<div class="empty-state"><div class="empty-symbol" aria-hidden="true">${icon(shape)}</div><h2>${title}</h2><p>${copy}</p>${button(action,secondary?'secondary':'primary')}</div>`;}
function appbar(screen){
  if(screen==='catalog')return `<div class="appbar"><div class="wordmark">Everyday Shop</div></div>`;
  const names={detail:'Product details',login:'Account',register:'Account',account:'Account',settings:'Settings',explore:'Explore',remote:'Explore'};
  const back=['detail','remote'].includes(screen)?`<div class="icon-button back" aria-label="Back">${icon('back')}</div>`:'';
  return `<div class="appbar">${back}<div class="app-title">${names[screen]}</div>${screen==='explore'||screen==='remote'?`<div class="icon-button" aria-label="Refresh">${icon('refresh')}</div>`:''}</div>`;
}
function nav(active){const tabs=[['catalog','shop','Shop'],['explore','explore','Explore'],['account','account','Account'],['settings','settings','Settings']];
  return `<div class="bottom-nav" aria-label="Main destinations">${tabs.map(([id,shape,name])=>`<div class="tab ${active===id?'active':''}"><span class="tab-icon" aria-hidden="true">${icon(shape)}</span>${name}</div>`).join('')}</div>`;
}
function row(p,current=false){const image=current?`current-category-${p.category==='Electronics'?1:p.category==='Home & Living'?2:p.category==='Accessories'?3:4}.png`:p.image;
  return `<div class="product-row"><img src="${A+image}" alt="${current?'Current category illustration':'Concept photograph'} for ${p.title}"><div class="product-info"><div class="category">${p.category}</div><div class="name">${p.title}</div><div class="price">${p.price}</div></div><div class="arrow" aria-hidden="true">${icon('next')}</div></div>`;}
function skeletonRow(){return `<div class="product-row skeleton-row"><div class="product-image skeleton-photo"></div><div class="product-info"><div class="skeleton-line mid"></div><div class="skeleton-line short"></div><div class="skeleton-line mid"></div></div></div>`;}
function catalog(variant){
  const filtered=['filtered','end'].includes(variant),search=filtered?'mug':'Search title or category';
  const chips=`<div class="chip-strip">${[['All',0],['Electronics',1],['Home & Living',2],['Accessories',3],['Outdoor',4]].map(([name,id])=>`<div class="chip control ${filtered?id===2?'selected':'':id===0?'selected':''}">${filtered&&id===2||!filtered&&id===0?icon('check'):''}${name}</div>`).join('')}</div>`;
  let inside=`<div class="search-field ${variant==='focus'?'focus-example':''}">${icon('search')}<strong>${search}</strong>${filtered?`<span class="clear control" aria-label="Clear query, keep Home & Living">${icon('close')}</span>`:''}</div>${chips}`;
  if(filtered)inside+=`<div class="filter-summary">Home & Living · “mug” <span class="filter-clear control" aria-label="Clear all filters">${icon('close')} Clear all</span></div>`;
  if(variant==='offline')inside+=status('offline','Categories available offline','Product results need a connection. Your category choices are saved.','Retry products');
  else if(variant==='error')inside+=empty('warning','Products could not load','Check your connection and retry.','Retry products');
  else if(variant==='empty')inside+=empty('search','No matching products','Try another title or category.','Clear all filters');
  else{
    if(variant==='category-loading')inside+=status('progress','Checking categories','Products remain available while categories refresh.');
    if(variant==='category-error')inside+=status('error','Categories could not refresh','Products remain available. Retry categories separately.','Retry categories');
    inside+=`<div class="label-row"><h2>${filtered?'Mug results':'Products'}</h2>${filtered?'<span>4 matches</span>':''}</div><div class="product-list">`;
    if(variant==='skeleton')inside+=Array.from({length:3},skeletonRow).join('');
    else if(filtered)inside+=mugEditions.map(p=>row(p)).join('');
    else if(variant==='long')inside+=row({...products.headphones,title:'Wireless Headphones with an unusually long descriptive product title for a small phone'})+row(products.throw)+row(products.tote);
    else inside+=[products.headphones,products.throw,products.tote].map(p=>row(p,variant==='current')).join('');
    inside+='</div>';
    if(variant==='append-loading')inside+='<div class="footer-status">Loading more products…<div class="skeleton-line mid"></div></div>';
    if(variant==='append-error')inside+=`<div class="footer-status">Could not load the next page.${button('Retry next page','secondary')}</div>`;
    if(variant==='end')inside+='<div class="footer-status">End of results · 4 matching mugs</div>';
  }
  return `<div class="page-pad catalog-pad">${inside}</div>`;
}
function detail(variant){
  if(variant==='unavailable')return `<div class="page-pad">${empty('warning','Product unavailable','This item could not be found.','Back to products')}${button('Retry product','secondary')}</div>`;
  const image=variant==='loading'?'<div class="hero-media skeleton-photo"></div>':variant==='image-error'?`<div class="hero-media image-failure" role="img" aria-label="Product image unavailable">${icon('warning')}<span>Image unavailable</span></div>`:
    `<img class="hero-media hero-photo" src="${A+(variant==='current'?'current-category-2.png':products.throw.image)}" alt="${variant==='current'?'Current Home and Living category illustration':'Concept photograph of Cotton Throw'}">`;
  if(variant==='loading')return `<div class="landscape-content">${image}<div class="detail-copy"><div class="skeleton-line short"></div><div class="skeleton-line mid skeleton-title"></div><div class="skeleton-line short"></div><div class="hairline"></div><div class="skeleton-line mid"></div><div class="skeleton-line"></div></div></div>`;
  const desc=variant==='long'?`${products.throw.description} A longer description can wrap over several lines while the image, title, price and back control remain in their own positions. This is sample layout text.`:products.throw.description;
  return `<div class="landscape-content">${image}<div class="detail-copy"><div class="detail-category">${products.throw.category}</div><h1>${products.throw.title}</h1><p class="detail-price">${products.throw.price}</p><div class="hairline"></div><h2>About this item</h2><p>${desc}</p></div></div>`;
}
function form(screen,variant){
  const register=screen==='register',emailError=['local-email','duplicate'].includes(variant),passwordError=variant==='local-password',submitting=variant==='submitting',capacity=variant==='capacity';
  const title=register?'Create an account':'Sign in';
  let feedback='';
  if(variant==='invalid')feedback=status('error','Credentials not accepted','Check your email and password, then retry.');
  if(variant==='network')feedback=status('offline','Connection unavailable','Your account was not confirmed. Reconnect and retry.','Retry');
  if(variant==='rate')feedback=status('error','Too many attempts','Please wait before trying again.');
  if(variant==='generic')feedback=status('error','Account request failed','Please try again.','Retry');
  if(capacity)feedback=status('error','Pending sign-outs need attention','Another login cannot finish until pending server sign-outs clear.','Retry pending sign-outs');
  if(submitting)feedback=status('progress',register?'Creating account':'Signing in','Please wait for a response.');
  return `<div class="form-hero"><h1>${title}</h1></div>
    <div class="form"><div class="field"><label>Email address</label><div class="input-look ${emailError?'error':'placeholder'}">${emailError?'name@example.com':'you@example.com'}</div>${variant==='local-email'?'<span class="field-help error">Enter a valid email address.</span>':variant==='duplicate'?'<span class="field-help error">This email is registered. Sign in instead.</span>':''}</div>
    <div class="field"><label>Password</label><div class="input-look ${passwordError?'error':''}"><span>••••••••••</span><span class="eye control">Show</span></div><span class="field-help ${passwordError?'error':''}">${passwordError?'Use 8–128 characters.':'8–128 characters'}</span></div>
    ${feedback}<div class="${submitting||capacity?'primary-btn disabled':'primary-btn'} control">${submitting?'Please wait…':register?'Create account':'Sign in'}</div><div class="${submitting?'secondary-btn disabled':'secondary-btn'} control">${register?'Already registered? Sign in':'New here? Create account'}</div></div>`;
}
function account(variant){
  const top='<div class="page-pad account-pad">';
  const sample='<div class="account-identity"><div class="avatar">M</div><div class="email">member@example.com</div></div>';
  let body='';
  switch(variant){
    case 'checking':body=status('progress','Checking account','Reading saved account state.');break;
    case 'verified':body=sample+status('success','Session verified','Signed in on this device.')+button('Sign out');break;
    case 'verified-pending':body=sample+status('success','Session verified','Signed in on this device.')+status('pending','Earlier sign-out pending','Retry server sign-out for the previous session.','Retry pending sign-out')+button('Sign out');break;
    case 'signedout':body=empty('account','Signed out','Sign in to check your account.','Sign in');break;
    case 'unverified':body=sample+status('progress','Checking saved session','Local details are not yet verified by the server.')+button('Sign out locally','secondary');break;
    case 'unverified-pending':body=sample+status('progress','Checking saved session','Current local session is unverified.')+status('pending','Earlier sign-out pending','Retry this previous sign-out after verification finishes.')+button('Sign out locally','secondary');break;
    case 'offline':body=sample+status('offline','Session not verified offline','Reconnect to confirm server status.','Retry verification')+button('Sign out locally','secondary');break;
    case 'offline-pending':body=sample+status('offline','Session not verified offline','Reconnect to confirm server status.','Retry verification')+status('pending','Earlier sign-out pending','Retry server revocation when connected.','Retry pending sign-out')+button('Sign out locally','secondary');break;
    case 'offline-empty':body=status('offline','Account request offline','Reconnect and retry. No session has been verified.','Retry')+button('Sign in','secondary');break;
    case 'error':body=sample+status('error','Could not verify session','Server status is unknown.','Retry verification')+button('Sign out locally','secondary');break;
    case 'error-pending':body=sample+status('error','Could not verify session','Current status is unknown.','Retry verification')+status('pending','Earlier sign-out pending','Previous revocation is unresolved.','Retry pending sign-out')+button('Sign out locally','secondary');break;
    case 'error-empty':body=status('error','Account request failed','Please try again.','Retry')+button('Sign in','secondary');break;
    case 'expired':body=empty('warning','Session expired','Sign in again to access your account.','Sign in');break;
    case 'expired-pending':body=status('pending','Session expired','A previous server sign-out is still pending.','Retry pending sign-out')+button('Sign in','secondary');break;
    case 'signing-out':body=sample+status('progress','Signing out','Please wait for local and server status.');break;
    case 'revoking':body=status('progress','Retrying server sign-out','Waiting for revocation result.');break;
    case 'revoking-user':body=sample+status('progress','Retrying earlier sign-out','Current account remains available while the previous session is checked.');break;
    case 'pending':body=status('pending','Signed out on this device','Server sign-out is pending. The remote session may remain active.','Retry pending sign-out')+button('Sign in again','secondary');break;
    case 'failed':body=status('error','Server sign-out not confirmed','This device is signed out. Retry the remote sign-out.','Retry pending sign-out')+button('Sign in again','secondary');break;
    case 'complete':body=status('success','Server sign-out confirmed','No pending server sign-out remains.')+button('Sign in','secondary');break;
    case 'storage':body=status('error','Saved session unavailable','Retry reading local state.','Retry local state')+button('Sign in','secondary')+button('Reset local account state','secondary');break;
    case 'storage-user':body=sample+status('error','Local session storage error','Account state is not confirmed. Retry or sign out locally.','Retry local state')+button('Sign out locally','secondary')+button('Reset local account state','secondary');break;
    case 'reset':body=status('error','Reset local account state?','This removes the local session and pending sign-outs. Remote sessions may remain usable until their seven-day expiry.')+button('Cancel','secondary')+button('Reset local state');break;
    case 'capacity':body=status('error','Pending sign-outs need attention','Another login cannot complete until pending revocations clear.','Retry pending sign-outs')+button('Back to sign in','secondary');break;
  }
  return top+body+'</div>';
}
function settings(variant){
  const colors=[['Forest','#245B51'],['Ocean','#1D4ED8'],['Violet','#9333EA'],['Amber','#B45309'],['Rose','#BD294D'],['Slate','#263238']];
  const customSaved={bright:'#F9D65C',dark:'#173F35',saturated:'#FF0066'};
  const selected=colors.some(x=>x[0].toLowerCase()===variant)?variant.charAt(0).toUpperCase()+variant.slice(1):customSaved[variant]?null:'Forest';
  const saved=customSaved[variant]||colors.find(x=>x[0]===selected)[1];
  const preview=variant==='custom'?'#F9D65C':saved;
  const on=contrastColor(preview);
  const swatches=colors.map(([name,hex])=>`<div class="swatch control ${name===selected?'selected':''}"><span class="dot" style="background:${hex}">${name===selected?icon('check'):''}</span><span>${name}${name===selected?'<span class="sel">Selected</span>':''}</span></div>`).join('');
  const value=variant==='invalid'?'#GG3344':variant==='custom'?'#F9D65C':saved;
  const chosen=customSaved[variant]?`<div class="custom-selected"><span class="custom-dot" style="background:${saved};color:${contrastColor(saved)}">${icon('check')}</span> Custom ${saved} · Selected</div>`:'';
  const feedback=variant==='reset'?status('success','Forest restored','Default main color is saved.'):'';
  return `<div class="page-pad settings-pad"><h1 class="hero-title">Main color</h1><div class="setting-preview" style="--accent:${preview};--on-accent:${on}"><strong>${variant==='custom'?'Unapplied preview':'Current color'}</strong><span class="sample-btn">Primary action</span></div>
    ${feedback}<div class="label-row"><h2>Color choices</h2><span>Apply now</span></div><div class="swatches">${swatches}</div>${chosen}
    <div class="field custom-field"><label>Custom hex color</label><div class="input-look ${variant==='invalid'?'error':''}">${value}</div>${variant==='invalid'?'<span class="field-help error">Enter # and six hexadecimal digits. Saved color is unchanged.</span>':'<span class="field-help">Preview changes while editing; Apply saves the exact hex.</span>'}</div>
    ${button('Apply custom color')}${button('Reset to Forest','secondary')}</div>`;
}
function contrastColor(hex){const c=hex.slice(1).match(/../g).map(x=>parseInt(x,16)/255).map(x=>x<=.04045?x/12.92:((x+.055)/1.055)**2.4);const l=.2126*c[0]+.7152*c[1]+.0722*c[2];return (l+.05)/.05>=4.5?'#000000':'#FFFFFF';}
function directoryRow(n,name){return `<div class="directory-row control"><span class="number">${n}</span><span class="name">${name}</span><span class="chevron" aria-hidden="true">${icon('next')}</span></div>`;}
function explore(variant){
  let body='<div class="page-pad explore-pad"><h1 class="hero-title">Explore pages</h1>';
  if(variant==='loading')body+=`<div class="label-row"><h2>Pages</h2></div>${skeletonRow()}${skeletonRow()}`;
  else if(variant==='empty')body+=empty('explore','No pages available','The directory is empty. Shop products remain available.','Back to Shop');
  else if(variant==='error')body+=empty('warning','Pages could not load','Check your connection and try again.','Retry pages');
  else{
    if(variant==='cached')body+=status('offline','Showing saved pages','The latest update could not be checked. Your last valid directory is still available.','Retry update');
    if(variant==='refresh')body+=status('progress','Checking for updates','Saved pages remain available.');
    body+=`<div class="label-row"><h2>Pages</h2><span>${variant==='hundred'?'100 available':'2 available'}</span></div>`;
    body+=variant==='hundred'?Array.from({length:8},(_,i)=>directoryRow(String(i+1).padStart(2,'0'),`Page ${String(i+1).padStart(3,'0')}`)).join(''):
      directoryRow('01','Discover')+directoryRow('02','About');
  }
  return body+'</div>';
}
function remote(variant){
  let body='<div class="page-pad tight">';
  if(variant==='loading')return body+`<div class="skeleton-line mid"></div><div class="skeleton-line"></div><div class="remote-image skeleton-photo"></div></div>`;
  if(variant==='missing')return body+empty('warning','Page no longer available','This page was removed from the current directory.','Back to Explore')+'</div>';
  if(variant==='unsupported-empty')return body+empty('warning','Update needs a newer app','No saved page is available. Try again after updating the APK.','Back to Explore')+'</div>';
  if(variant==='invalid-empty')return body+empty('warning','Page update unavailable','No saved page passed validation. Retry when the publisher corrects it.','Retry update')+'</div>';
  if(variant==='error-empty')return body+empty('offline','Pages could not load','No saved page is available offline.','Retry pages')+'</div>';
  if(variant==='about')return body+`<h1 class="remote-heading">A better everyday shop</h1><p class="remote-copy">This page is delivered by the API and can be changed without reinstalling the app.</p><div class="remote-actions">${button('Browse everything')}</div></div>`;
  if(variant==='actions')return body+`<h1 class="remote-heading">Find your way</h1><div class="remote-actions">${button('Another page')}${button('Shop products','secondary')}${button('View product','secondary')}${button('Settings','secondary')}${button('Account','secondary')}</div></div>`;
  if(variant==='refresh')body+=status('progress','Checking for updates','Saved page remains available.');
  if(variant==='offline')body+=status('offline','Showing saved page','The latest update could not be checked. This last valid page remains available.','Retry update');
  if(variant==='unsupported')body+=status('error','Update needs a newer app','Saved page remains available.');
  if(variant==='invalid')body+=status('error','Update could not be verified','The last valid content remains available. Retry when the publisher corrects the update.','Retry update');
  const copy=variant==='long'?'Browse our curated categories and find something useful. Find a home essential that fits a quiet afternoon or a practical gift for a friend.':'Browse our curated categories and find something useful.';
  return body+`<h1 class="remote-heading">Find your everyday favorites</h1><p class="remote-copy">${copy}</p><img class="remote-image" src="${A}current-category-2.png" alt="Actual Home and Living category illustration"><div class="remote-actions">${button('Shop home & living')}${button('About this shop','secondary')}</div></div>`;
}
function render(board){
  const screen=board.dataset.screen,variant=board.dataset.variant;
  const label=board.dataset.label||labels[screen],options=Object.entries(variants[screen]).map(([id,name])=>`<option value="${id}" ${id===variant?'selected':''}>${name}</option>`).join('');
  const body={catalog,detail,login:form,register:form,account,settings,explore,remote};
  const content=screen==='login'||screen==='register'?form(screen,variant):body[screen](variant);
  const ime=board.dataset.ime==='true';
  const bottom=['catalog','login','register','account','settings','explore'].includes(screen)&&!ime?nav(['login','register'].includes(screen)?'account':screen):'';
  const saved=screen==='settings'?{bright:'#F9D65C',dark:'#173F35',saturated:'#FF0066',ocean:'#1D4ED8',violet:'#9333EA',amber:'#B45309',rose:'#BD294D',slate:'#263238'}[variant]:null;
  const accent=saved?`--accent:${saved};--on-accent:${contrastColor(saved)};--accent-ink:${['bright','saturated'].includes(variant)?'#245B51':saved};`:'';
  const measure=board.classList.contains('narrow')?'320 × 844':board.classList.contains('wide')?'470 × 844':board.classList.contains('landscape')?'640 × 390':'390 × 844';
  const note=screen==='catalog'||screen==='detail'?`Product titles/prices are seeded. ${['current'].includes(variant)?'Current API category images.':'Concept product photos are unapproved design assets.'}${variant==='results'?' First three of 120 results are shown; more pages follow.':''}`:
    screen==='remote'?(variant==='actions'?'Action specimen, not current manifest.':variant==='long'?'Illustrative long copy; current manifest is shorter.':'Current manifest content where present; no native behavior is claimed.'):
    screen==='explore'&&variant==='hundred'?'Synthetic 100-page directory: eight visible row specimens, not 100 DOM rows.':screen==='account'?'Email is sample review data, not a stored user.':'Offline visual proposal; controls do not call the backend.';
  board.querySelector('.mount').innerHTML=`<div class="board-top"><div><h3>${label}</h3><div class="measure">${measure} inner design dp${board.dataset.scale?' · '+Math.round(Number(board.dataset.scale)*100)+'% type':''}${ime?' · IME open':''}</div></div><select aria-label="${label} state">${options}</select></div>
  <div class="device" style="--font-scale:${board.dataset.scale||1};${accent}"><div class="status-bar"><span>9:41</span><span class="status-icons" aria-label="Cell signal, Wi-Fi and battery"><i></i><i></i><i></i></span></div>${appbar(screen)}<div class="viewport">${content}</div>${bottom}${ime?'<div class="ime-panel"><div class="ime-grip"></div><div class="ime-keys"><span>Q W E R T Y U I O P</span><span>A S D F G H J K L</span><span>Z X C V B N M</span><span>English (US) · Enter</span></div></div>':''}<div class="system-bar"><i></i></div></div>
  <p class="board-note">${note}</p>`;
  board.querySelector('select').addEventListener('change',event=>{board.dataset.variant=event.target.value;render(board);});
}
document.querySelectorAll('.board').forEach(render);
