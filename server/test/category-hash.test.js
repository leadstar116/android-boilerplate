const {test}=require('node:test');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const {categoryRecord,snapshotHash,sha256}=require('../src/categoryHash');
const original=JSON.parse(fs.readFileSync(path.join(__dirname,'../../category-hash-v1-vectors.json'),'utf8'));
const extended=JSON.parse(fs.readFileSync(path.join(__dirname,'../../fixtures/category-hash-v1-vectors.json'),'utf8'));
test('authoritative original record and snapshot bytes/digests',()=>{
  const byId=new Map();
  for(const r of original.records){
    const canonical=JSON.stringify([r.id,r.title,r.sortOrder]);
    assert.equal(canonical,r.canonical);
    assert.equal(sha256(canonical),r.sha256);
    assert.equal(categoryRecord(r.id,r.title,r.sortOrder).hash,r.sha256);
    byId.set(r.id,categoryRecord(r.id,r.title,r.sortOrder));
  }
  for(const s of original.snapshots){
    const rows=s.orderedRecordIds.map(id=>byId.get(id));
    assert.equal(JSON.stringify(rows.map(r=>r.hash)),s.canonical);
    assert.equal(snapshotHash(rows),s.sha256);
  }
});
test('extended escaping, Unicode, empty and bounds vectors',()=>{
  for(const s of extended.valid){
    const records=s.records.map(r=>{
      const canonical=JSON.stringify([r.id,r.title,r.sortOrder]);
      assert.equal(canonical,r.canonical);
      assert.equal(Buffer.from(canonical,'utf8').toString('hex'),r.utf8Hex);
      assert.equal(categoryRecord(r.id,r.title,r.sortOrder).hash,r.hash);
      return categoryRecord(r.id,r.title,r.sortOrder);
    });
    assert.equal(JSON.stringify(records.map(r=>r.hash)),s.canonical);
    assert.equal(snapshotHash(records),s.hash);
  }
  for(const value of [1.5,0,-1,9007199254740992,'1'])assert.throws(()=>categoryRecord(value,'x',0));
  assert.throws(()=>categoryRecord(1,'\ud800',0));
  assert.throws(()=>categoryRecord(1,'x',2147483648));
});
