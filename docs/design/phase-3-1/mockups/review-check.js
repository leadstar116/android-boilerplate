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
if (boards !== 19) throw Error(`Expected 19 visible boards, found ${boards}`);
for (const asset of ['styles.css', 'mockups.js',
  ...Array.from(fs.readFileSync(path.join(root, 'mockups.js'), 'utf8')
    .matchAll(/(?:concept|current)-[a-z0-9-]+\.(?:jpg|png)/g),
    match => 'assets/' + match[0])]) {
  if (!fs.existsSync(path.join(root, asset))) throw Error(`Missing local asset: ${asset}`);
}
console.log(`${boards} visible boards, ${result} selectable screen states, all local assets present`);
