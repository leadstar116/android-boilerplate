const fs=require('node:fs');
const path=require('node:path');
const {validateManifest}=require('./screen-manifest');
const DEFAULT_FILE=path.join(__dirname,'..','config','screens.json');

function createScreenStore(db){
  function current(variant){
    if(!['v1','v2/core-v1'].includes(variant))throw new Error('screens.variant');
    const row=db.prepare(`SELECT p.variant,p.generation,p.revision_id AS revisionId,
      r.digest,r.raw,r.editor_revision AS revision
      FROM screen_current c JOIN screen_publications p
        ON p.variant=c.variant AND p.generation=c.generation
      JOIN screen_revisions r ON r.id=p.revision_id AND r.variant=p.variant WHERE c.variant=?`).get(variant);
    return row||null;
  }
  function list(variant){
    if(!['v1','v2/core-v1'].includes(variant))throw new Error('screens.variant');
    return db.prepare(`SELECT p.generation,p.revision_id AS revisionId,r.digest,r.editor_revision AS revision,
      p.published_at AS publishedAt FROM screen_publications p JOIN screen_revisions r
      ON r.id=p.revision_id AND r.variant=p.variant WHERE p.variant=? ORDER BY p.generation DESC LIMIT 10`).all(variant);
  }
  const publishTx=db.transaction((variant,validated,revisionId,expectedDigest,fault)=>{
    let id=revisionId;
    if(id==null){
      const found=db.prepare('SELECT id FROM screen_revisions WHERE variant=? AND digest=?').get(variant,validated.digest);
      if(found)id=found.id;
      else {
        const allocator=db.prepare('SELECT high_water FROM screen_revision_allocator WHERE singleton=1').safeIntegers().get();
        if(!allocator||allocator.high_water>=9007199254740991n)throw new Error('screens.revision_id_limit');
        id=Number(allocator.high_water+1n);
        db.prepare('UPDATE screen_revision_allocator SET high_water=? WHERE singleton=1').run(BigInt(id));
        db.prepare(`INSERT INTO screen_revisions(id,variant,digest,raw,editor_revision,created_at)
          VALUES(?,?,?,?,?,?)`).run(id,variant,validated.digest,validated.bytes,validated.document.revision,Date.now());
      }
    }else{
      const row=db.prepare('SELECT id,raw FROM screen_revisions WHERE variant=? AND id=?').get(variant,id);
      if(!row)throw new Error('screens.unknown_revision');
      const checked=validateManifest(row.raw,variant); // retained revisions are revalidated before rollback
      const digest=db.prepare('SELECT digest FROM screen_revisions WHERE id=?').get(id).digest;
      if(checked.digest!==digest)throw new Error('screens.revision_corrupt');
      if(digest!==expectedDigest)throw new Error('screens.revision_digest_mismatch');
    }
    const prior=current(variant),generation=(prior?.generation??0)+1;
    if(!Number.isSafeInteger(generation)||!Number.isSafeInteger(id))throw new Error('screens.generation_limit');
    db.prepare('INSERT INTO screen_publications(variant,generation,revision_id,published_at) VALUES(?,?,?,?)')
      .run(variant,generation,id,Date.now());
    db.prepare(`INSERT INTO screen_current(variant,generation) VALUES(?,?)
      ON CONFLICT(variant) DO UPDATE SET generation=excluded.generation`).run(variant,generation);
    if(fault)fault();
    db.prepare('DELETE FROM screen_publications WHERE variant=? AND generation<?').run(variant,generation-9);
    db.prepare(`DELETE FROM screen_revisions WHERE variant=? AND id NOT IN
      (SELECT revision_id FROM screen_publications WHERE variant=?)`).run(variant,variant);
    return current(variant);
  });
  return {
    current,list,
    publish(variant,raw,{fault}={}){const checked=validateManifest(raw,variant);return publishTx.immediate(variant,checked,null,null,fault);},
    rollback(variant,revisionId,expectedDigest,{fault}={}){
      if(!Number.isSafeInteger(revisionId)||revisionId<1)throw new Error('screens.revision_id');
      if(typeof expectedDigest!=='string'||!(/^[0-9a-f]{64}$/.test(expectedDigest)))throw new Error('screens.expected_digest');
      return publishTx.immediate(variant,null,revisionId,expectedDigest,fault);
    },
    bootstrap(screenFile=DEFAULT_FILE){
      if(current('v1')&&current('v2/core-v1'))return;
      const bytes=fs.readFileSync(screenFile);
      validateManifest(bytes,'v1');
      const parsed=JSON.parse(bytes.toString('utf8'));
      const legacy=validateManifest(Buffer.from(JSON.stringify(parsed),'utf8'),'v1');
      const modern=Buffer.from(JSON.stringify({...parsed,schemaVersion:2}),'utf8');
      validateManifest(modern,'v2/core-v1');
      db.transaction(()=>{
        if(!current('v1'))publishTx('v1',legacy,null,null);
        if(!current('v2/core-v1'))publishTx('v2/core-v1',validateManifest(modern,'v2/core-v1'),null,null);
      }).immediate();
    }
  };
}
module.exports={createScreenStore,DEFAULT_FILE};
