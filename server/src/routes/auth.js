import { Router } from 'express';
import { z } from 'zod';
import { query, withTx } from '../db.js';
import { HttpError } from '../errors.js';
import { parse } from '../validate.js';
import { userOut } from '../models.js';
import { createSession, deleteSession, hashPassword, requireAuth, verifyDummy, verifyPassword } from '../auth.js';

const router = Router();

const registerSchema = z.object({
  username: z.string().regex(/^[A-Za-z0-9_]{3,32}$/, '帳號須為 3–32 個英文字母、數字或底線'),
  password: z.string().min(6, '密碼至少 6 個字元').max(200, '密碼太長'),
  displayName: z.string().trim().min(1, '請輸入顯示名稱').max(20, '顯示名稱最多 20 字'),
});

const loginSchema = z.object({
  username: z.string().min(1, '請輸入帳號'),
  password: z.string().min(1, '請輸入密碼'),
});

router.post('/auth/register', async (req, res) => {
  const input = parse(registerSchema, req.body);
  const passwordHash = await hashPassword(input.password);
  const result = await withTx(async (db) => {
    const ins = await db.query(
      `INSERT INTO users (username, password_hash, display_name) VALUES ($1, $2, $3)
       ON CONFLICT ((lower(username))) DO NOTHING
       RETURNING id, username, display_name`,
      [input.username, passwordHash, input.displayName],
    );
    if (!ins.rows[0]) throw new HttpError(409, 'username_taken', '這個帳號已經有人使用');
    const token = await createSession(db, ins.rows[0].id);
    return { token, user: userOut(ins.rows[0]) };
  });
  res.status(201).json(result);
});

router.post('/auth/login', async (req, res) => {
  const input = parse(loginSchema, req.body);
  const { rows } = await query('SELECT id, username, display_name, password_hash FROM users WHERE lower(username) = lower($1)', [
    input.username,
  ]);
  const user = rows[0];
  const ok = user ? await verifyPassword(input.password, user.password_hash) : await verifyDummy(input.password).then(() => false);
  if (!ok) throw new HttpError(401, 'invalid_credentials', '帳號或密碼錯誤');
  const token = await createSession({ query }, user.id);
  res.json({ token, user: userOut(user) });
});

router.post('/auth/logout', requireAuth, async (req, res) => {
  await deleteSession(req);
  res.status(204).end();
});

router.get('/me', requireAuth, async (req, res) => {
  const { rows } = await query(
    `SELECT h.id, h.name, m.role FROM household_members m JOIN households h ON h.id = m.household_id
     WHERE m.user_id = $1 ORDER BY m.joined_at, h.id`,
    [req.user.id],
  );
  res.json({ user: userOut(req.user), households: rows.map((r) => ({ id: r.id, name: r.name, role: r.role })) });
});

export default router;
