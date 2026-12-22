/* Editable offline design source. No network requests, installed app code, or external assets. */
const A='assets/';
const products={
  headphones:{id:1,title:'Wireless Headphones',category:'Electronics',price:'$12.99',image:'concept-wireless-headphones.jpg'},
  throw:{id:2,title:'Cotton Throw',category:'Home & Living',price:'$20.30',image:'concept-cotton-throw.jpg',description:'A practical cotton throw for everyday use. Sample catalog item.'},
  tote:{id:3,title:'Canvas Tote',category:'Accessories',price:'$27.61',image:'concept-canvas-tote.jpg'},
  mug:{id:6,title:'Ceramic Mug',category:'Home & Living',price:'$49.54',image:'concept-ceramic-mug.jpg'}
};
const variants={
  catalog:{results:'Results',skeleton:'Initial loading',filtered:'Search + category',empty:'No matches',offline:'Cached categories · offline',error:'Initial error',
    'append-loading':'Loading next page','append-error':'Append retry',end:'End of results',long:'Long title / 200% risk'},
  detail:{content:'Cotton Throw',loading:'Loading skeleton',unavailable:'Unavailable / not found','image-error':'Image failure',long:'Long description'},
  login:{ready:'Ready',invalid:'Invalid credentials',submitting:'Submitting',network:'Network unavailable',rate:'Rate limited'},
  register:{ready:'Ready',duplicate:'Duplicate email',submitting:'Submitting',network:'Network unavailable'},
  account:{verified:'Verified',signedout:'Signed out',unverified:'Checking saved session',offline:'Verification offline',expired:'Expired',
    pending:'Server sign-out pending',failed:'Remote revocation failed',complete:'Local sign-out complete',storage:'Local storage error',reset:'Reset warning'},
  settings:{default:'Forest selected',custom:'Custom hex preview',invalid:'Invalid hex',bright:'Bright accent',dark:'Dark accent'},
  explore:{directory:'Current directory',loading:'Loading',cached:'Saved pages · offline',empty:'No pages',error:'Initial error',hundred:'100-page stress sample'},
  remote:{discover:'Discover page',about:'About page',loading:'Loading',offline:'Saved page · offline',unsupported:'Unsupported update',invalid:'Invalid update',missing:'Removed page',actions:'Allowed action specimen'}
};
const labels={catalog:'Catalog',detail:'Product detail',login:'Login',register:'Registration',account:'Account',settings:'Settings',explore:'Explore directory',remote:'Remote page'};
function button(text,kind='primary'){return `<div class="${kind}-btn">${text}</div>`;}
function status(kind,title,copy,action=''){return `<div class="status-panel ${kind}"><div class="status-icon" aria-hidden="true">${kind==='error'?'!':kind==='offline'?'↗':'✓'}</div><h2>${title}</h2><p>${copy}</p>${action?`<div class="status-action">${button(action,'secondary')}</div>`:''}</div>`;}
function empty(icon,title,copy,action,secondary=false){return `<div class="empty-state"><div class="empty-symbol" aria-hidden="true">${icon}</div><h2>${title}</h2><p>${copy}</p>${button(action,secondary?'secondary':'primary')}</div>`;}
function appbar(screen){
  if(screen==='catalog')return `<div class="appbar"><div class="wordmark">Everyday Shop<span class="under">The useful edit</span></div></div>`;
  const names={detail:'Product details',login:'Account',register:'Account',account:'Your account',settings:'Appearance',explore:'Explore',remote:'Explore'};
  return `<div class="appbar"><div class="icon-button back" aria-label="Back">‹</div><div class="app-title">${names[screen]}</div>${screen==='explore'||screen==='remote'?'<div class="icon-button" aria-label="Refresh">↻</div>':''}</div>`;
}
function nav(active){const tabs=[['catalog','⌂','Shop'],['explore','▦','Explore'],['account','◯','Account'],['settings','⚙','Settings']];
  return `<div class="bottom-nav" aria-label="Main destinations">${tabs.map(([id,icon,name])=>`<div class="tab ${active===id?'active':''}"><span class="tab-icon" aria-hidden="true">${icon}</span>${name}</div>`).join('')}</div>`;
}
function row(p){return `<div class="product-row"><img src="${A+p.image}" alt="Concept photo of ${p.title}"><div class="product-info"><div class="category">${p.category}</div><div class="name">${p.title}</div><div class="price">${p.price}</div></div><div class="arrow" aria-hidden="true">›</div></div>`;}
function skeletonRow(){return `<div class="product-row skeleton-row"><div class="product-image skeleton-photo"></div><div class="product-info"><div class="skeleton-line mid"></div><div class="skeleton-line short"></div><div class="skeleton-line mid"></div></div></div>`;}
function catalog(variant){
  const filtered=variant==='filtered',search=filtered?'mug':'Search title or category';
  const heading=filtered?'Home & Living':'Find good things for every day';
  const chips=`<div class="chip-strip"><div class="chip ${filtered?'':'selected'}">All</div><div class="chip ${filtered?'selected':''}">Home & Living</div><div class="chip">Electronics</div><div class="chip">Accessories</div><div class="chip">Outdoor</div></div>`;
  let inside=`<p class="section-kicker">THE EVERYDAY EDIT</p><h1 class="hero-title">${heading}</h1><p class="subtle">Thoughtful essentials, ready to explore.</p><div class="search-field"><span class="mag" aria-hidden="true">⌕</span><strong>${search}</strong>${filtered?'<span class="clear" aria-label="Clear search">×</span>':''}</div>${chips}`;
  if(filtered)inside+=`<div class="filter-summary">Search: mug · Home & Living <span aria-hidden="true">×</span></div>`;
  if(variant==='offline')inside+=status('offline','Categories saved on this device','Product results need a connection. Your category selection is still available.','Retry products');
  else if(variant==='error')inside+=empty('↻','Products could not load','Check your connection and try again. Categories may still be available.','Retry products');
  else if(variant==='empty')inside+=empty('⌕','No matching products','Try a different title or category. Your search can be cleared in one tap.','Clear search and category');
  else{
    inside+=`<div class="label-row"><h2>${filtered?'Search results':'Browse products'}</h2><span>${variant==='skeleton'?'Loading…':variant==='end'?'All loaded':'List view'}</span></div><div class="product-list">`;
    if(variant==='skeleton')inside+=Array.from({length:4},skeletonRow).join('');
    else if(filtered)inside+=row(products.mug);
    else if(variant==='long')inside+=row({...products.headphones,title:'Wireless Headphones with an unusually long descriptive product title for a small phone'})+row(products.throw);
    else inside+=row(products.headphones)+row(products.throw)+row(products.tote)+row(products.mug);
    inside+='</div>';
    if(variant==='append-loading')inside+='<div class="footer-status">Loading more products…<div class="skeleton-line mid"></div></div>';
    if(variant==='append-error')inside+=`<div class="footer-status">Could not load the next page.${button('Retry next page','secondary')}</div>`;
    if(variant==='end'||filtered)inside+='<div class="footer-status">End of results</div>';
    if(variant!=='skeleton')inside+='<p class="photo-disclosure">Concept product photos. The current API supplies category illustrations.</p>';
  }
  return `<div class="page-pad">${inside}</div>`;
}
function detail(variant){
  if(variant==='loading')return `<div class="page-pad"><div class="placeholder-photo skeleton-photo"></div><div class="skeleton-line short" style="margin-top:23px"></div><div class="skeleton-line mid" style="height:28px"></div><div class="skeleton-line short" style="height:22px"></div><div class="hairline"></div><div class="skeleton-line mid"></div><div class="skeleton-line"></div></div>`;
  if(variant==='unavailable')return `<div class="page-pad">${empty('⌁','Product unavailable','This item could not be found. Return to the catalog or retry if your connection dropped.','Back to products')}${button('Retry product','secondary')}</div>`;
  const image=variant==='image-error'?'<div class="placeholder-photo" role="img" aria-label="Product image unavailable">Image unavailable<br>Product details remain below</div>':`<div class="hero-wrap"><img class="hero-photo" src="${A+products.throw.image}" alt="Concept photo of Cotton Throw"><span class="photo-tag">CONCEPT PHOTO · NOT CURRENT API ART</span></div>`;
  const desc=variant==='long'?`${products.throw.description} This longer specimen checks that body copy wraps without hiding the price or back navigation when text is enlarged. No purchase controls are shown because the current app has none.`:products.throw.description;
  return `<div class="landscape-content">${image}<div class="detail-copy"><div class="detail-category">${products.throw.category}</div><h1>${products.throw.title}</h1><p class="detail-price">${products.throw.price}</p><div class="hairline"></div><h2>About this item</h2><p>${desc}</p><div class="note-card">Browse-only product detail. The existing API has no cart, availability or checkout fields.</div></div></div>`;
}
function form(screen,variant){
  const register=screen==='register',error=variant==='invalid'||variant==='duplicate';
  const title=register?'Create an account':'Welcome back',subtitle=register?'A simple place to keep your account.':'Sign in to check your saved account.';
  let feedback='';
  if(variant==='invalid')feedback='<div class="inline-error">Email or password was not accepted. Check both fields and try again.</div>';
  if(variant==='duplicate')feedback='<div class="inline-error">This email is already registered. Sign in instead.</div>';
  if(variant==='network')feedback=status('offline','Connection unavailable','Your details were not confirmed. Reconnect and retry.','Retry');
  if(variant==='rate')feedback=status('error','Too many attempts','Please wait before trying again. Your password is not shown here.');
  if(variant==='submitting')feedback=status('neutral',register?'Creating account…':'Signing in…','Please wait while we complete this request.');
  return `<div class="form-hero"><div class="monogram">ES</div><p class="section-kicker">EVERYDAY SHOP ACCOUNT</p><h1>${title}</h1><p>${subtitle}</p></div>
    <div class="form"><div class="field"><label>Email address</label><div class="input-look ${error?'error':'placeholder'}">${error?'name@example.com':'you@example.com'}</div>${variant==='duplicate'?'<span class="field-help error">Use another email, or sign in.</span>':''}</div>
    <div class="field"><label>Password</label><div class="input-look ${error&&variant==='invalid'?'error':''}"><span>••••••••••</span><span class="eye">Show</span></div><span class="field-help">8–128 characters · Password is hidden by default</span></div>
    ${feedback}${button(variant==='submitting'?'Please wait…':register?'Create account':'Sign in')}${button(register?'Already registered? Sign in':'New here? Create account','secondary')}
    <p class="form-note">Account status is confirmed only after a valid response. No payment details are collected.</p></div>`;
}
function account(variant){
  const top='<div class="page-pad"><p class="section-kicker">YOUR ACCOUNT</p><h1 class="hero-title">Account, clearly.</h1>';
  const sample='<div class="account-identity"><div class="avatar">M</div><div class="email">member@example.com</div><div class="caption">Sample address for design review only</div></div>';
  let body='';
  switch(variant){
    case 'verified':body=sample+status('','Session verified','You are signed in on this device. A previous sign-out can remain pending separately.')+button('Sign out');break;
    case 'signedout':body=empty('◯','You are signed out','Sign in to check your account. Browsing remains available.','Sign in');break;
    case 'unverified':body=sample+status('neutral','Checking saved session','We have a local session, but have not confirmed it with the server yet.');break;
    case 'offline':body=sample+status('offline','Session not verified offline','Your saved details remain on this device. We cannot confirm server status until you reconnect.','Retry verification');break;
    case 'expired':body=empty('⌁','Session expired','Sign in again to access your account.','Sign in');break;
    case 'pending':body=status('offline','Signed out on this device','Server sign-out is pending. The remote session may remain active until revocation is confirmed or it expires.','Retry pending sign-out')+button('Sign in again','secondary');break;
    case 'failed':body=status('error','Server sign-out not confirmed','This device is signed out. The last remote revocation attempt failed; retry when connected.','Retry pending sign-out');break;
    case 'complete':body=status('','Local sign-out complete','No server sign-out is pending for this account.')+button('Sign in','secondary');break;
    case 'storage':body=status('error','Saved session unavailable','Retry reading local account state. Reset is a separate destructive choice.','Retry local state')+button('Reset local account state','secondary');break;
    case 'reset':body=`<div class="status-panel error"><div class="status-icon">!</div><h2>Reset local account state?</h2><p>This removes the local session and pending sign-outs. Remote sessions may remain usable until their seven-day expiry.</p></div>${button('Cancel','secondary')}${button('Reset local state')}`;break;
  }
  return top+body+'</div>';
}
function settings(variant){
  const colors=[['Forest','#245B51'],['Ocean','#1D4ED8'],['Violet','#9333EA'],['Amber','#B45309'],['Rose','#BD294D'],['Slate','#263238']];
  const selected=variant==='bright'?'Amber':variant==='dark'?'Slate':'Forest';
  const swatches=colors.map(([name,hex])=>`<div class="swatch ${name===selected?'selected':''}"><span class="dot" style="background:${hex}">${name===selected?'✓':''}</span><span>${name}${name===selected?'<span class="sel">Selected</span>':''}</span></div>`).join('');
  const value=variant==='invalid'?'#GG3344':variant==='custom'?'#F9D65C':colors.find(x=>x[0]===selected)[1];
  const preview=variant==='custom'?'#F9D65C':colors.find(x=>x[0]===selected)[1];
  const on=variant==='custom'?'#18241F':'#FFFFFF';
  return `<div class="page-pad"><p class="section-kicker">PERSONALIZE</p><h1 class="hero-title">Make it yours.</h1><p class="subtle">Choose a main color. Content and contrast stay clear.</p>
    <div class="setting-preview" style="--accent:${preview};--on-accent:${on}"><strong>Live preview</strong><div class="sample-line"></div><div class="sample-line short"></div><span class="sample-btn">Primary action</span></div>
    <div class="label-row"><h2>Color choices</h2><span>Tap to apply</span></div><div class="swatches">${swatches}</div>
    <div class="field" style="margin-top:22px"><label>Custom hex color</label><div class="input-look ${variant==='invalid'?'error':''}">${value}</div>${variant==='invalid'?'<span class="field-help error">Enter six hexadecimal digits, for example #245B51.</span>':'<span class="field-help">Preview is temporary until you apply.</span>'}</div>
    ${button('Apply custom color')}${button('Reset to Forest','secondary')}<p class="form-note">Swatches and Reset apply immediately. Custom hex applies only after validation and tapping Apply.</p></div>`;
}
function directoryRow(n,name){return `<div class="directory-row"><span class="number">${n}</span><span class="name">${name}</span><span class="chevron" aria-hidden="true">›</span></div>`;}
function explore(variant){
  let body='<div class="page-pad"><div class="directory-lead"><p class="section-kicker">EXPLORE</p><h1>More ways to find what matters.</h1><p>Pages delivered as safe content using built-in native components.</p></div>';
  if(variant==='loading')body+=`<div class="label-row"><h2>Pages</h2><span>Checking updates</span></div>${skeletonRow()}${skeletonRow()}`;
  else if(variant==='empty')body+=empty('▦','No pages available','The directory is empty. Shop products remain available.','Back to Shop');
  else if(variant==='error')body+=empty('↻','Pages could not load','Check your connection and try again.','Retry pages');
  else{
    if(variant==='cached')body+=status('offline','Showing saved pages','The latest update could not be checked. Your last valid directory is still available.','Retry update');
    if(variant==='hundred')body+=`<div class="filter-summary">Synthetic 100-page stress case · only visible rows shown</div>`;
    body+=`<div class="label-row"><h2>${variant==='hundred'?'Pages 001–100':'Current pages'}</h2><span>${variant==='hundred'?'scroll to reveal':'2 available'}</span></div>`;
    body+=variant==='hundred'?Array.from({length:8},(_,i)=>directoryRow(String(i+1).padStart(2,'0'),`Page ${String(i+1).padStart(3,'0')}`)).join(''):
      directoryRow('01','Discover')+directoryRow('02','About');
    if(variant==='hundred')body+='<p class="photo-disclosure">RecyclerView concept: rows are rebound as they enter view; this HTML shows only eight specimens.</p>';
  }
  return body+'</div>';
}
function remote(variant){
  let body='<div class="page-pad tight">';
  if(variant==='loading')return body+`<div class="skeleton-line mid"></div><div class="skeleton-line"></div><div class="placeholder-photo skeleton-photo"></div></div>`;
  if(variant==='missing')return body+empty('↩','Page no longer available','This page was removed from the current directory.','Back to Explore')+'</div>';
  if(variant==='about')return body+`<p class="section-kicker">REMOTE PAGE · ABOUT</p><h1 class="remote-heading">A better everyday shop</h1><p class="remote-copy">This page is delivered by the API and can be changed without reinstalling the app.</p><div class="remote-actions">${button('Browse everything')}</div></div>`;
  if(variant==='actions')return body+`<div class="filter-summary">Capability specimen · not the current manifest</div><h1 class="remote-heading">Registered actions only</h1><p class="remote-copy">These five destinations are the entire installed action allowlist.</p><div class="remote-actions">${button('Another page · screen')}${button('Catalog · catalog','secondary')}${button('Product detail · product','secondary')}${button('Appearance · settings','secondary')}${button('Your account · account','secondary')}</div></div>`;
  if(variant==='offline')body+=status('offline','Showing saved page','The latest update could not be checked. This last valid page remains available.','Retry update');
  if(variant==='unsupported')body+=status('error','Update needs a newer app','The saved page remains available. New native capabilities require an APK update.');
  if(variant==='invalid')body+=status('error','Update could not be verified','The last valid content remains available. Retry when the publisher corrects the update.','Retry update');
  return body+`<p class="section-kicker">REMOTE PAGE · DISCOVER</p><h1 class="remote-heading">Find your everyday favorites</h1><p class="remote-copy">Browse our curated categories and find something useful.</p><img class="remote-image" src="${A}current-category-2.png" alt="Actual Home and Living category illustration"><p class="photo-disclosure">Actual current API category illustration</p><div class="remote-actions">${button('Shop home & living')}${button('About this shop','secondary')}</div></div>`;
}
function render(board){
  const screen=board.dataset.screen,variant=board.dataset.variant;
  const label=board.dataset.label||labels[screen],options=Object.entries(variants[screen]).map(([id,name])=>`<option value="${id}" ${id===variant?'selected':''}>${name}</option>`).join('');
  const body={catalog,detail,login:form,register:form,account,settings,explore,remote};
  const content=screen==='login'||screen==='register'?form(screen,variant):body[screen](variant);
  const bottom=['catalog','account','settings','explore'].includes(screen)?nav(screen):'';
  let accent='';if(screen==='settings'&&variant==='bright')accent='style="--accent:#B45309;--on-accent:#FFFFFF"';
  if(screen==='settings'&&variant==='dark')accent='style="--accent:#263238;--on-accent:#FFFFFF"';
  board.querySelector('.mount').innerHTML=`<div class="board-top"><div><h3>${label}</h3><div class="measure">${board.classList.contains('narrow')?'320 × 844':board.classList.contains('landscape')?'640 × 390':'390 × 844'} design dp</div></div><select aria-label="${label} state">${options}</select></div>
  <div class="device" ${accent}><div class="status-bar"><span>9:41</span><span class="status-icons" aria-label="Cell signal, Wi-Fi and battery">▮▮ ◉ ▰</span></div>${appbar(screen)}<div class="viewport">${content}</div>${bottom}<div class="system-bar"><i></i></div></div>
  <p class="board-note">${screen==='catalog'||screen==='detail'?'Seeded titles and prices; product photography is concept-only.':screen==='remote'?'Current manifest content unless marked capability specimen.':screen==='account'?'Account email is sample data, not a stored user.':'Visual proposal; no backend call is made.'}</p>`;
  board.querySelector('select').addEventListener('change',event=>{board.dataset.variant=event.target.value;render(board);});
}
document.querySelectorAll('.board').forEach(render);
