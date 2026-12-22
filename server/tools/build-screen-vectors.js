// Deterministic authoring helper. Tests read the committed JSON; they never regenerate it.
const fs=require('node:fs');
const path=require('node:path');
const {createHash}=require('node:crypto');
const valid=[
  ['ascii','{"schemaVersion":2,"revision":"1","pages":[{"id":"discover","title":"Discover","blocks":[{"type":"heading","text":"Hello"}]}]}'],
  ['unicode','{"schemaVersion":2,"revision":"2","pages":[{"id":"cafe","title":"Café 😀","blocks":[{"type":"text","text":"中文 café"}]}]}'],
  ['ordering','{"pages":[{"blocks":[],"title":"About","id":"about"}],"revision":"ordered","schemaVersion":2}'],
  ['safe-max-id','{"schemaVersion":2,"revision":"max","pages":[{"id":"item","title":"Item","blocks":[{"type":"button","text":"Open","action":{"type":"product","productId":9007199254740991}}]}]}'],
  ['empty','{"schemaVersion":2,"revision":"empty","pages":[]}']
];
const invalid=[
  ['duplicate-key','{"schemaVersion":2,"schemaVersion":2,"revision":"x","pages":[]}'],
  ['fractional-id','{"schemaVersion":2,"revision":"x","pages":[{"id":"x","title":"X","blocks":[{"type":"button","text":"Go","action":{"type":"product","productId":1.0}}]}]}'],
  ['unsafe-id','{"schemaVersion":2,"revision":"x","pages":[{"id":"x","title":"X","blocks":[{"type":"button","text":"Go","action":{"type":"product","productId":9007199254740992}}]}]}'],
  ['external-image','{"schemaVersion":2,"revision":"x","pages":[{"id":"x","title":"X","blocks":[{"type":"image","path":"https://example.test/p.png"}]}]}'],
  ['encoded-traversal','{"schemaVersion":2,"revision":"x","pages":[{"id":"x","title":"X","blocks":[{"type":"image","path":"/images/%2e%2e/x.png"}]}]}'],
  ['unresolved-link','{"schemaVersion":2,"revision":"x","pages":[{"id":"x","title":"X","blocks":[{"type":"button","text":"Go","action":{"type":"screen","screenId":"missing"}}]}]}'],
  ['unknown-field','{"schemaVersion":2,"revision":"x","pages":[],"execute":"no"}'],
  ['unpaired-surrogate','{"schemaVersion":2,"revision":"x","pages":[{"id":"x","title":"\\ud800","blocks":[]}]}']
];
const fixture={schema:'screen-manifest-v2-vectors.v1',valid:valid.map(([name,raw])=>({name,raw,sha256:createHash('sha256').update(Buffer.from(raw,'utf8')).digest('hex')})),
  invalid:invalid.map(([name,raw])=>({name,raw})),invalidUtf8Hex:'7bff7d',oversizeBytes:262145};
fs.writeFileSync(path.join(__dirname,'..','test','fixtures','screen-manifest-v2-vectors.json'),JSON.stringify(fixture,null,2)+'\n');
