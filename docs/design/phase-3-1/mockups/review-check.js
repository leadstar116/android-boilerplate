// Offline design-source smoke check; does not run Android code.
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const root = __dirname;
const context = { document: {querySelectorAll: () => []} };
vm.createContext(context);
vm.runInContext(fs.readFileSync(path.join(root, 'mockups.js'), 'utf8'), context);
const result = vm.runInContext(`(() => {
  let count = 0;
  for (const [screen, states] of Object.entries(variants)) {
    for (const variant of Object.keys(states)) {
      const html = (screen === 'login' || screen === 'register' ? form(screen, variant) :
        ({catalog, detail, account, settings, explore, remote})[screen](variant));
      if (typeof html !== 'string' || html.length < 50) throw Error(screen + '/' + variant);
      count++;
    }
  }
  return count;
})()`, context);
const index = fs.readFileSync(path.join(root, 'index.html'), 'utf8');
const boards = [...index.matchAll(/data-screen="[a-z]+" data-variant="[a-z-]+"/g)].length;
if (boards !== 32) throw Error(`Expected 32 visible boards, found ${boards}`);
const coverage = {
  catalog:['results','current','filtered','offline','category-loading','category-error','append-error','end'],
  detail:['content','current','loading','image-error','unavailable'],
  login:['local-email','local-password','invalid','submitting','rate','generic','capacity'],
  register:['local-email','local-password','invalid','duplicate','rate','generic','capacity'],
  account:['checking','unverified','verified','verified-pending','offline','offline-pending','error','expired-pending','signedout','signing-out','revoking','pending','failed','storage','reset','capacity'],
  settings:['default','custom','invalid','bright','dark','saturated','reset','ocean','violet','amber','rose','slate'],
  explore:['loading','refresh','cached','empty','error','hundred'],
  remote:['loading','refresh','offline','unsupported','invalid','unsupported-empty','invalid-empty','error-empty','missing','actions']
};
for(const [screen,states] of Object.entries(coverage))for(const state of states){
  if(!vm.runInContext(`Object.hasOwn(variants.${screen},${JSON.stringify(state)})`,context))throw Error(`Missing ${screen}/${state}`);
}
const css=fs.readFileSync(path.join(root,'styles.css'),'utf8');
if(css.includes('#AEBDB0')||!css.includes('--control-outline:#7D8980'))throw Error('Control outline token not applied');
if(!css.includes('.hero-media')||!css.includes('.board[data-scale="2"]'))throw Error('Missing shared media/type geometry');
const repo=path.resolve(root,'../../../..');
const authJava=fs.readFileSync(path.join(repo,'android-boilerplate/app/src/main/java/com/example/shop/presentation/AuthState.java'),'utf8');
const states=authJava.match(/enum Kind\s*\{([^}]+)\}/)[1].match(/[A-Z][A-Z_]+/g);
const spec=fs.readFileSync(path.join(root,'../SCREEN_SPECIFICATIONS.md'),'utf8');
for(const state of states)if(!spec.includes('`'+state+'`'))throw Error(`AuthState.Kind missing from spec: ${state}`);
if(states.length!==14)throw Error(`Unexpected AuthState.Kind count: ${states.length}`);
if(fs.readFileSync(path.join(root,'../DESIGN_SYSTEM.md'),'utf8').includes('#E00059'))throw Error('Obsolete custom-color remapping remains');
for (const asset of ['styles.css', 'mockups.js',
  ...Array.from(fs.readFileSync(path.join(root, 'mockups.js'), 'utf8')
    .matchAll(/(?:concept|current)-[a-z0-9-]+\.(?:jpg|png)/g),
    match => 'assets/' + match[0])]) {
  if (!fs.existsSync(path.join(root, asset))) throw Error(`Missing local asset: ${asset}`);
}
console.log(`${boards} visible boards, ${result} selectable screen states, required variants and all local assets present`);
