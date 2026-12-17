const { scrypt, randomBytes, timingSafeEqual } = require('node:crypto');
const { promisify } = require('node:util');
const { sha256 } = require('./db');
const derive = promisify(scrypt);
const TTL = 7 * 24 * 60 * 60 * 1000;
async function hashPassword(password) {
  const salt = randomBytes(16).toString('hex');
  const hash = await derive(password, salt, 64);
  return salt + ':' + hash.toString('hex');
}
async function verifyPassword(password, encoded) {
  const [salt, hex] = encoded.split(':');
  const hash = await derive(password, salt, 64);
  const stored=Buffer.from(hex,'hex');
  return stored.length===hash.length && timingSafeEqual(stored,hash);
}
function newSession(db, user) {
  const token = randomBytes(32).toString('base64url');
  const expiresAt = Date.now()+TTL;
  db.prepare('DELETE FROM sessions WHERE expires_at<=?').run(Date.now());
  db.prepare('INSERT INTO sessions(token_hash,user_id,expires_at) VALUES(?,?,?)').run(sha256(token),user.id,expiresAt);
  return { token, expiresAt, user: {id:user.id,email:user.email} };
}
function authenticate(db) {
  return (req,res,next) => {
    const auth=req.get('Authorization')||'';
    if(!/^Bearer [A-Za-z0-9_-]{43}$/.test(auth)) return res.status(401).json({error:'Authentication required'});
    const hash=sha256(auth.slice(7));
    const user=db.prepare('SELECT u.id,u.email FROM sessions s JOIN users u ON u.id=s.user_id WHERE s.token_hash=? AND s.expires_at>?').get(hash,Date.now());
    if(!user) return res.status(401).json({error:'Session expired or invalid'});
    req.user=user;req.sessionHash=hash;next();
  };
}
module.exports={hashPassword,verifyPassword,newSession,authenticate};
