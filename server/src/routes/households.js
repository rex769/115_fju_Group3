import crypto from 'node:crypto';
import { Router } from 'express';
import { z } from 'zod';
import { query, withTx } from '../db.js';
import { HttpError, notFound } from '../errors.js';
import { parse, pathId } from '../validate.js';
import { householdOut, inviteOut, listMembers } from '../models.js';
import { requireOwner } from '../auth.js';

const householdName = z.object({ name: z.string().trim().min(1, '請輸入家庭名稱').max(30, '家庭名稱最多 30 字') });

// 邀請碼字母表：排除 0/O/1/I，共 32 個字元
const CODE_ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
function generateCode() {
  const bytes = crypto.randomBytes(8);
  let code = '';
  for (const b of bytes) code += CODE_ALPHABET[b & 31];
  return code;
}

/** 不需要成員身分的路由：建立家庭、用邀請碼加入 */
export const publicRouter = Router();

publicRouter.post('/households', async (req, res) => {
  const { name } = parse(householdName, req.body);
  const household = await withTx(async (db) => {
    const { rows } = await db.query('INSERT INTO households (name) VALUES ($1) RETURNING *', [name]);
    await db.query(`INSERT INTO household_members (household_id, user_id, role) VALUES ($1, $2, 'owner')`, [
      rows[0].id,
      req.user.id,
    ]);
    return rows[0];
  });
  res.status(201).json({ household: householdOut(household), role: 'owner' });
});

publicRouter.post('/households/join', async (req, res) => {
  const { code } = parse(z.object({ code: z.string().trim().min(1, '請輸入邀請碼').max(20) }), req.body);
  const household = await withTx(async (db) => {
    const { rows } = await db.query(
      `SELECT i.*, (i.expires_at <= now()) AS expired FROM invites i WHERE i.code = $1 FOR UPDATE`,
      [code.toUpperCase()],
    );
    const invite = rows[0];
    if (!invite) throw new HttpError(404, 'invite_invalid', '邀請碼不存在，請確認後再輸入');
    const member = await db.query('SELECT 1 FROM household_members WHERE household_id = $1 AND user_id = $2', [
      invite.household_id,
      req.user.id,
    ]);
    if (member.rowCount) throw new HttpError(409, 'already_member', '你已經是這個家庭的成員');
    if (invite.revoked) throw new HttpError(410, 'invite_revoked', '這個邀請碼已被撤銷');
    if (invite.expired) throw new HttpError(410, 'invite_expired', '這個邀請碼已過期');
    if (invite.uses >= invite.max_uses) throw new HttpError(410, 'invite_used_up', '這個邀請碼已達使用次數上限');

    await db.query(`INSERT INTO household_members (household_id, user_id, role) VALUES ($1, $2, 'member')`, [
      invite.household_id,
      req.user.id,
    ]);
    await db.query('UPDATE invites SET uses = uses + 1 WHERE id = $1', [invite.id]);
    const h = await db.query('SELECT * FROM households WHERE id = $1', [invite.household_id]);
    return h.rows[0];
  });
  res.json({ household: householdOut(household), role: 'member' });
});

/** 掛在 /households/:hid 之下（已通過 requireMember） */
export const memberRouter = Router({ mergeParams: true });

memberRouter.get('/', async (req, res) => {
  const { rows } = await query('SELECT id, name FROM households WHERE id = $1', [req.householdId]);
  res.json({ id: rows[0].id, name: rows[0].name, members: await listMembers({ query }, req.householdId) });
});

memberRouter.patch('/', requireOwner, async (req, res) => {
  const { name } = parse(householdName, req.body);
  const { rows } = await query('UPDATE households SET name = $2 WHERE id = $1 RETURNING id, name', [req.householdId, name]);
  res.json({ id: rows[0].id, name: rows[0].name });
});

const inviteInput = z.object({
  expiresInHours: z.number().int('須為整數').min(1, '有效時間為 1–168 小時').max(168, '有效時間為 1–168 小時').default(24),
  maxUses: z.number().int('須為整數').min(1, '使用次數為 1–20').max(20, '使用次數為 1–20').default(5),
});

memberRouter.post('/invites', requireOwner, async (req, res) => {
  const input = parse(inviteInput, req.body ?? {});
  for (let attempt = 0; attempt < 5; attempt++) {
    const { rows } = await query(
      `INSERT INTO invites (household_id, code, created_by, expires_at, max_uses)
       VALUES ($1, $2, $3, now() + make_interval(hours => $4), $5)
       ON CONFLICT (code) DO NOTHING RETURNING *`,
      [req.householdId, generateCode(), req.user.id, input.expiresInHours, input.maxUses],
    );
    if (rows[0]) return res.status(201).json({ invite: inviteOut(rows[0]) });
  }
  throw new Error('could not generate a unique invite code');
});

memberRouter.get('/invites', requireOwner, async (req, res) => {
  const { rows } = await query('SELECT * FROM invites WHERE household_id = $1 ORDER BY created_at DESC, id DESC', [
    req.householdId,
  ]);
  res.json({ items: rows.map(inviteOut) });
});

memberRouter.delete('/invites/:inviteId', requireOwner, async (req, res) => {
  const inviteId = pathId(req.params.inviteId);
  const { rowCount } = await query('UPDATE invites SET revoked = true WHERE id = $1 AND household_id = $2', [
    inviteId,
    req.householdId,
  ]);
  if (!rowCount) throw notFound('找不到這個邀請碼');
  res.status(204).end();
});

memberRouter.delete('/members/:userId', async (req, res) => {
  const targetId = pathId(req.params.userId);
  if (targetId === req.user.id) {
    if (req.role === 'owner') throw new HttpError(409, 'owner_cannot_leave', '家庭建立者不能退出家庭');
  } else if (req.role !== 'owner') {
    throw new HttpError(403, 'owner_only', '只有家庭建立者可以移除其他成員');
  }
  const { rowCount } = await query('DELETE FROM household_members WHERE household_id = $1 AND user_id = $2', [
    req.householdId,
    targetId,
  ]);
  if (!rowCount) throw notFound('這位使用者不是家庭成員');
  res.status(204).end();
});
