import { Router } from 'express';
import { z } from 'zod';
import { query, withTx } from '../db.js';
import { HttpError, validationError } from '../errors.js';
import { parse, pathId, healthInput } from '../validate.js';
import { RULES_VERSION, canAccessHealth, getHealthProfile, shareHousehold } from '../health-data.js';

const router = Router();

router.get('/health/catalog', async (req, res) => {
  const [drugs, conditions] = await Promise.all([
    query('SELECT name, ingredient, aliases FROM drugs ORDER BY name'),
    query('SELECT code, label FROM conditions ORDER BY code'),
  ]);
  res.json({ drugs: drugs.rows, conditions: conditions.rows, rulesVersion: RULES_VERSION });
});

async function saveProfile(req, ownerId) {
  const input = parse(healthInput, req.body);
  const medications = [...new Set(input.medications)];
  const conditions = [...new Set(input.conditions)];
  const known = await query('SELECT code FROM conditions WHERE code = ANY($1)', [conditions]);
  if (known.rowCount !== conditions.length) {
    const ok = new Set(known.rows.map((r) => r.code));
    throw validationError({ conditions: `不認得的疾病代碼：${conditions.filter((c) => !ok.has(c)).join('、')}` });
  }
  await query(
    `INSERT INTO health_profiles (user_id, medications, conditions, updated_by, updated_at)
     VALUES ($1, $2, $3, $4, now())
     ON CONFLICT (user_id) DO UPDATE SET medications = EXCLUDED.medications, conditions = EXCLUDED.conditions,
       updated_by = EXCLUDED.updated_by, updated_at = now()`,
    [ownerId, JSON.stringify(medications), conditions, req.user.id],
  );
  return getHealthProfile({ query }, ownerId);
}

async function requireHealthAccess(req) {
  const ownerId = pathId(req.params.uid);
  if (!(await canAccessHealth({ query }, req.user.id, ownerId))) {
    throw new HttpError(403, 'health_not_authorized', '健康資料僅本人與已授權的照護者可以查看');
  }
  return ownerId;
}

router.get('/me/health', async (req, res) => {
  res.json(await getHealthProfile({ query }, req.user.id));
});

router.put('/me/health', async (req, res) => {
  res.json(await saveProfile(req, req.user.id));
});

router.get('/users/:uid/health', async (req, res) => {
  const ownerId = await requireHealthAccess(req);
  res.json(await getHealthProfile({ query }, ownerId));
});

router.put('/users/:uid/health', async (req, res) => {
  const ownerId = await requireHealthAccess(req);
  res.json(await saveProfile(req, ownerId));
});

router.get('/me/health/grants', async (req, res) => {
  const [granted, received] = await Promise.all([
    query(
      `SELECT u.id, u.display_name FROM health_grants g JOIN users u ON u.id = g.grantee_id
       WHERE g.owner_id = $1 ORDER BY g.created_at, u.id`,
      [req.user.id],
    ),
    query(
      `SELECT u.id, u.display_name FROM health_grants g JOIN users u ON u.id = g.owner_id
       WHERE g.grantee_id = $1 ORDER BY g.created_at, u.id`,
      [req.user.id],
    ),
  ]);
  const out = (r) => ({ userId: r.id, displayName: r.display_name });
  res.json({ granted: granted.rows.map(out), receivedFrom: received.rows.map(out) });
});

router.post('/me/health/grants', async (req, res) => {
  const { userId } = parse(z.object({ userId: z.number('請指定使用者').int().positive() }), req.body);
  if (userId === req.user.id) throw validationError({ userId: '不需要授權給自己' });
  const result = await withTx(async (db) => {
    if (!(await shareHousehold(db, req.user.id, userId))) {
      throw new HttpError(403, 'not_same_household', '只能授權給同一個家庭的成員');
    }
    await db.query('INSERT INTO health_grants (owner_id, grantee_id) VALUES ($1, $2) ON CONFLICT DO NOTHING', [
      req.user.id,
      userId,
    ]);
    const { rows } = await db.query('SELECT id, display_name FROM users WHERE id = $1', [userId]);
    return { userId: rows[0].id, displayName: rows[0].display_name };
  });
  res.status(201).json(result);
});

router.delete('/me/health/grants/:userId', async (req, res) => {
  const userId = pathId(req.params.userId);
  await query('DELETE FROM health_grants WHERE owner_id = $1 AND grantee_id = $2', [req.user.id, userId]);
  res.status(204).end();
});

export default router;
