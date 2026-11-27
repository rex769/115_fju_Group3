import { Router } from 'express';
import { query, withTx } from '../db.js';
import { notFound, validationError, versionConflict } from '../errors.js';
import { parse, pathId, foodInput, shoppingInput, shoppingPatch } from '../validate.js';
import { foodOut, loadFood, loadShopping, normalizeName, shoppingOut, shoppingSelect } from '../models.js';
import { runIdempotent } from '../idempotency.js';
import { insertFood } from './foods.js';

const router = Router({ mergeParams: true });

/** 清單內容：PENDING + PURCHASED，加上 7 天內 STOCKED 的 */
export async function listShopping(db, householdId) {
  const { rows } = await db.query(
    `${shoppingSelect()}
     WHERE s.household_id = $1
       AND (s.status IN ('PENDING', 'PURCHASED') OR (s.status = 'STOCKED' AND s.updated_at > now() - interval '7 days'))
     ORDER BY CASE s.status WHEN 'PENDING' THEN 0 WHEN 'PURCHASED' THEN 1 ELSE 2 END, s.created_at, s.id`,
    [householdId],
  );
  return rows.map(shoppingOut);
}

router.get('/', async (req, res) => {
  res.json({ items: await listShopping({ query }, req.householdId), serverTime: new Date() });
});

router.post('/', async (req, res) => {
  const input = parse(shoppingInput, req.body);
  const nameNorm = normalizeName(input.name);
  const result = await runIdempotent(req, async (db) => {
    // 同一家庭的新增依序執行，避免並行請求各自新增出重複項目
    await db.query(`SELECT pg_advisory_xact_lock(hashtext('shopping'), $1)`, [req.householdId]);
    const existing = await db.query(
      `${shoppingSelect()} WHERE s.household_id = $1 AND s.name_norm = $2 AND s.status IN ('PENDING', 'PURCHASED')
       ORDER BY s.id LIMIT 1`,
      [req.householdId, nameNorm],
    );
    if (existing.rows[0]) return { status: 200, body: { item: shoppingOut(existing.rows[0]), duplicate: true } };

    const ins = await db.query(
      `WITH s AS (
         INSERT INTO shopping_items (household_id, name, name_norm, quantity, unit, note, source, created_by)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8) RETURNING *
       ) ${shoppingSelect('s')}`,
      [req.householdId, input.name, nameNorm, input.quantity, input.unit, input.note ?? '', input.source, req.user.id],
    );
    return { status: 201, body: { item: shoppingOut(ins.rows[0]), duplicate: false } };
  });
  res.status(result.status).json(result.body);
});

router.patch('/:id', async (req, res) => {
  const itemId = pathId(req.params.id);
  const input = parse(shoppingPatch, req.body);
  const item = await withTx(async (db) => {
    const current = await loadShopping(db, req.householdId, itemId, { forUpdate: true });
    if (!current) throw notFound('找不到這個採買項目');
    if (current.version !== input.version) throw versionConflict(shoppingOut(current));
    if (input.status && current.status === 'STOCKED') {
      throw validationError({ status: '已入庫的項目不能再變更狀態' });
    }

    const sets = [];
    const params = [itemId, req.householdId];
    const set = (column, value) => {
      params.push(value);
      sets.push(`${column} = $${params.length}`);
    };
    if (input.name !== undefined) {
      set('name', input.name);
      set('name_norm', normalizeName(input.name));
    }
    if (input.quantity !== undefined) set('quantity', input.quantity);
    if (input.unit !== undefined) set('unit', input.unit);
    if (input.note !== undefined) set('note', input.note ?? '');
    if (input.status === 'PURCHASED' && current.status !== 'PURCHASED') {
      set('status', 'PURCHASED');
      set('purchased_by', req.user.id);
      sets.push('purchased_at = now()');
    } else if (input.status === 'PENDING' && current.status !== 'PENDING') {
      set('status', 'PENDING');
      sets.push('purchased_by = NULL', 'purchased_at = NULL');
    }

    const { rows } = await db.query(
      `WITH s AS (
         UPDATE shopping_items SET ${[...sets, 'version = version + 1', 'updated_at = now()'].join(', ')}
         WHERE id = $1 AND household_id = $2 RETURNING *
       ) ${shoppingSelect('s')}`,
      params,
    );
    return rows[0];
  });
  res.json({ item: shoppingOut(item) });
});

router.delete('/:id', async (req, res) => {
  const itemId = pathId(req.params.id);
  // 契約未要求 version；有帶 ?version= 時才做版本檢查
  const hasVersion = req.query.version !== undefined;
  const version = Number(req.query.version);
  if (hasVersion && (!/^\d+$/.test(String(req.query.version)) || version < 1)) {
    throw validationError({ version: 'version 須為正整數' });
  }
  await withTx(async (db) => {
    const { rowCount } = await db.query(
      `DELETE FROM shopping_items WHERE id = $1 AND household_id = $2${hasVersion ? ' AND version = $3' : ''}`,
      hasVersion ? [itemId, req.householdId, version] : [itemId, req.householdId],
    );
    if (rowCount) return;
    const current = await loadShopping(db, req.householdId, itemId);
    if (!current) throw notFound('找不到這個採買項目');
    throw versionConflict(shoppingOut(current));
  });
  res.status(204).end();
});

// 一鍵入庫：同一個交易裡新增食材並把項目改為 STOCKED
router.post('/:id/stock-in', async (req, res) => {
  const itemId = pathId(req.params.id);
  const input = parse(foodInput, req.body);
  const result = await runIdempotent(req, async (db) => {
    const item = await loadShopping(db, req.householdId, itemId, { forUpdate: true });
    if (!item) throw notFound('找不到這個採買項目');

    if (item.status === 'STOCKED') {
      // 已入庫：回傳既有的連結食材，不再新增
      const food = item.stocked_food_id ? await loadFood(db, req.householdId, item.stocked_food_id) : null;
      return { status: 200, body: { item: shoppingOut(item), food: food ? foodOut(food) : null } };
    }

    const food = await insertFood(db, req.householdId, req.user.id, input);
    const { rows } = await db.query(
      `WITH s AS (
         UPDATE shopping_items
         SET status = 'STOCKED', stocked_food_id = $3,
             purchased_by = COALESCE(purchased_by, $4), purchased_at = COALESCE(purchased_at, now()),
             version = version + 1, updated_at = now()
         WHERE id = $1 AND household_id = $2 RETURNING *
       ) ${shoppingSelect('s')}`,
      [itemId, req.householdId, food.id, req.user.id],
    );
    return { status: 200, body: { item: shoppingOut(rows[0]), food: foodOut(food) } };
  });
  res.status(result.status).json(result.body);
});

export default router;
