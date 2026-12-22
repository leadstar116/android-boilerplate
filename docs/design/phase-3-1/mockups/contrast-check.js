// Reproducible WCAG contrast calculations for the proposed, unimplemented palette.
const colors = {
  canvas: '#F7F6F2', surface: '#FFFFFF', ink: '#18241F', secondary: '#4E5B53',
  outline: '#7D8980', primary: '#245B51', error: '#A02936', success: '#225F46',
  focus: '#1D4ED8', forest: '#245B51', ocean: '#1D4ED8', violet: '#9333EA',
  amber: '#B45309', rose: '#BD294D', slate: '#263238', bright: '#F9D65C',
  dark: '#173F35', saturated: '#FF0066'
};
function luminance(hex) {
  const rgb = hex.slice(1).match(/../g).map(v => parseInt(v, 16) / 255);
  return rgb.map(v => v <= .04045 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4)
    .reduce((sum, v, i) => sum + v * [.2126, .7152, .0722][i], 0);
}
function contrast(a, b) {
  const x = luminance(a), y = luminance(b);
  return (Math.max(x, y) + .05) / (Math.min(x, y) + .05);
}
const pairs = [
  ['ink', 'canvas'], ['ink', 'surface'], ['secondary', 'surface'],
  ['secondary', 'canvas'], ['outline', 'surface'], ['outline', 'canvas'], ['primary', 'surface'],
  ['error', 'surface'], ['success', 'surface'], ['focus', 'surface'],
  ...['forest', 'ocean', 'violet', 'amber', 'rose', 'slate'].map(x => [x, 'surface'])
];
if(require.main===module){
  for (const [a, b] of pairs) console.log(`${a}/${b}: ${contrast(colors[a], colors[b]).toFixed(2)}:1`);
  for (const name of ['forest','ocean','violet','amber','rose','slate','bright', 'dark', 'saturated']) {
    const c = colors[name];
    const on = contrast(c, '#000000') >= 4.5 ? '#000000' : '#FFFFFF';
    const ratio=contrast(c,on);
    if(ratio<4.5)throw Error(`${name} foreground below 4.5:1`);
    console.log(`${name}: exact surface ${c}, on-accent ${on}, ${ratio.toFixed(2)}:1; accent-on-white ${contrast(c, colors.surface).toFixed(2)}:1`);
  }
}
module.exports = {contrast, colors};
