import crypto from 'node:crypto';
import { promisify } from 'node:util';
import { query } from './db.js';
import { HttpError } from './errors.js';

const scrypt = promisify(crypto.scrypt);
const KEYLEN = 64;
const SESSION_DAYS = 30;

export async function hashPassword(password) {
  const salt = crypto.randomBytes(16);
  const hash = await scrypt(password, salt, KEYLEN);
  return `scrypt$${salt.toString('base64')}$${hash.toString('base64')}`;
}

export async function verifyPassword(password, stored) {
  const [scheme, saltB64, hashB64] = String(stored).split('$');
  if (scheme !== 'scrypt' || !saltB64 || !hashB64) return false;
  const expected = Buffer.from(hashB64, 'base64');
  const actual = await scrypt(password, Buffer.from(saltB64, 'base64'), expected.length);
  return crypto.timingSafeEqual(actual, expected);
}

// 帳號不存在時也跑一次 scrypt，避免以回應時間猜出帳號是否存在
const DUMMY_HASH = await hashPassword('dummy-password-for-timing');
export const verifyDummy = (password) => verifyPassword(password, DUMMY_HASH);

const sha256 = (s) => crypto.createHash('sha256').update(s).digest('hex');

/** 建立 30 天有效的權杖；資料庫只存 sha256 雜湊 */
export async function createSession(db, userId) {
  const token = crypto.randomBytes(32).toString('base64url');
  await db.query(
    `INSERT INTO sessions (user_id, token_hash, expires_at) VALUES ($1, $2, now() + make_interval(days => $3))`,
    [userId, sha256(token), SESSION_DAYS],
  );
  return token;
}

function bearer(req) {
  const m = /^Bearer\s+(\S+)$/i.exec(req.get('authorization') ?? '');
  return m ? m[1] : null;
}

export async function deleteSession(req) {
  const token = bearer(req);
  if (token) await query('DELETE FROM sessions WHERE token_hash = $1', [sha256(token)]);
}

/** 需要登入：缺少或失效 → 401 unauthorized */
export async function requireAuth(req, res, next) {
  const token = bearer(req);
  if (token) {
    const { rows } = await query(
      `SELECT u.id, u.username, u.display_name
       FROM sessions s JOIN users u ON u.id = s.user_id
       WHERE s.token_hash = $1 AND s.expires_at > now()`,
      [sha256(token)],
    );
    if (rows[0]) {
      req.user = rows[0];
      return next();
    }
  }
  throw new HttpError(401, 'unauthorized', '請重新登入');
}

/** /households/:hid/* 共用：每次都查成員表，不相信手機傳來的 householdId */
export async function requireMember(req, res, next) {
  const hid = Number(req.params.hid);
  if (!Number.isSafeInteger(hid) || hid <= 0) throw new HttpError(404, 'not_found', '找不到這個家庭');
  const { rows } = await query('SELECT role FROM household_members WHERE household_id = $1 AND user_id = $2', [
    hid,
    req.user.id,
  ]);
  if (!rows[0]) throw new HttpError(403, 'not_member', '你不是這個家庭的成員');
  req.householdId = hid;
  req.role = rows[0].role;
  next();
}

export function requireOwner(req, res, next) {
  if (req.role !== 'owner') throw new HttpError(403, 'owner_only', '只有家庭建立者可以執行這個動作');
  next();
}
