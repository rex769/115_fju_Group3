import { Router } from 'express';
import { query, withTx } from '../db.js';
import { HttpError, notFound, validationError, versionConflict } from '../errors.js';
import { parse, pathId, foodInput, foodPatch, disposeInput } from '../validate.js';
import { foodOut, foodSelect, historyOut, historySelect, loadFood } from '../models.js';
import { runIdempotent } from '../idempotency.js';

const router = Router({ mergeParams: true });

const COLUMNS = {
  name: 'name',
  quantity: 'quantity',
  unit: 'unit',
  location: 'location',
  purchaseDate: 'purchase_date',
  expiryDate: 'expiry_date',
  note: 'note',
  barcode: 'barcode',
};

/** 新增食材（也供一鍵入庫使用） */
export async function insertFood(db, householdId, userId, input) {
  const { rows } = await db.query(
    `WITH f AS (
       INSERT INTO foods (household_id, name, quantity, unit, location, purchase_date, expiry_date, note, barcode, created_by, updated_by)
       VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $10) RETURNING *
     ) ${foodSelect('f')}`,
    [
      householdId,
      input.name,
      input.quantity,
      input.unit,
      input.location,
      input.purchaseDate ?? null,
      input.expiryDate ?? null,
      input.note ?? '',
      input.barcode || null,
      userId,
    ],
  );
  return rows[0];
}

/** rowCount 0 時：查不到 → 404；查得到 → 409 version_conflict 附 current */
async function conflictOrNotFound(db, householdId, foodId) {
  const current = await loadFood(db, householdId, foodId);
  if (!current) return notFound('找不到這項食材');
  return versionConflict(foodOut(current));
}

router.get('/', async (req, res) => {
  const { rows } = await query(
    `${foodSelect()} WHERE f.household_id = $1 AND f.status = 'IN_STOCK'
     ORDER BY f.expiry_date ASC NULLS LAST, f.id`,
    [req.householdId],
  );
  res.json({ items: rows.map(foodOut), serverTime: new Date() });
});

router.post('/', async (req, res) => {
  const input = parse(foodInput, req.body);
  const result = await runIdempotent(req, async (db) => {
    const row = await insertFood(db, req.householdId, req.user.id, input);
    return { status: 201, body: { item: foodOut(row) } };
  });
  res.status(result.status).json(result.body);
});

router.patch('/:id', async (req, res) => {
  const foodId = pathId(req.params.id);
  const input = parse(foodPatch, req.body);
  const sets = [];
  const params = [foodId, req.householdId, input.version, req.user.id];
  for (const [key, column] of Object.entries(COLUMNS)) {
    if (input[key] === undefined) continue;
    let value = input[key];
    if (key === 'note' && value === null) value = '';
    if (key === 'barcode' && value === '') value = null;
    params.push(value);
    sets.push(`${column} = $${params.length}`);
  }
  const result = await withTx(async (db) => {
    const { rows, rowCount } = await db.query(
      `WITH f AS (
         UPDATE foods SET ${sets.join(', ')}, version = version + 1, updated_by = $4, updated_at = now()
         WHERE id = $1 AND household_id = $2 AND version = $3 AND status = 'IN_STOCK'
         RETURNING *
       ) ${foodSelect('f')}`,
      params,
    );
    if (rowCount) return rows[0];
    const current = await loadFood(db, req.householdId, foodId);
    if (!current) throw notFound('找不到這項食材');
    if (current.status === 'CLOSED') throw new HttpError(409, 'already_closed', '這項食材已全部處理完畢');
    throw versionConflict(foodOut(current));
  });
  res.json({ item: foodOut(result) });
});

router.delete('/:id', async (req, res) => {
  const foodId = pathId(req.params.id);
  const version = Number(req.query.version);
  if (!/^\d+$/.test(String(req.query.version ?? '')) || version < 1) {
    throw validationError({ version: '請在網址帶入目前的 version，例如 ?version=3' });
  }
  await withTx(async (db) => {
    const { rowCount } = await db.query('DELETE FROM foods WHERE id = $1 AND household_id = $2 AND version = $3', [
      foodId,
      req.householdId,
      version,
    ]);
    if (!rowCount) throw await conflictOrNotFound(db, req.householdId, foodId);
  });
  res.status(204).end();
});

router.post('/:id/dispose', async (req, res) => {
  const foodId = pathId(req.params.id);
  const input = parse(disposeInput, req.body);
  const result = await runIdempotent(req, async (db) => {
    const food = await loadFood(db, req.householdId, foodId, { forUpdate: true });
    if (!food) throw notFound('找不到這項食材');
    if (food.status === 'CLOSED') throw new HttpError(409, 'already_closed', '這項食材已全部處理完畢');
    if (food.version !== input.version) throw versionConflict(foodOut(food));
    if (input.quantity > food.quantity) {
      throw validationError({ quantity: `處理數量不可超過目前數量（${food.quantity}${food.unit}）` });
    }

    const upd = await db.query(
      `WITH f AS (
         UPDATE foods
         SET quantity = quantity - $4,
             status = CASE WHEN quantity - $4 <= 0 THEN 'CLOSED' ELSE 'IN_STOCK' END,
             version = version + 1, updated_by = $5, updated_at = now()
         WHERE id = $1 AND household_id = $2 AND version = $3
         RETURNING *
       ) ${foodSelect('f')}`,
      [foodId, req.householdId, input.version, input.quantity, req.user.id],
    );
    if (!upd.rowCount) throw await conflictOrNotFound(db, req.householdId, foodId);
    const updated = upd.rows[0];

    const rec = await db.query(
      `WITH h AS (
         INSERT INTO history_records (household_id, food_id, food_name, unit, location, action, quantity, actor_id, food_version_after)
         VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9) RETURNING *
       ) ${historySelect('h')}`,
      [req.householdId, foodId, updated.name, updated.unit, updated.location, input.action, input.quantity, req.user.id, updated.version],
    );
    return { status: 200, body: { item: foodOut(updated), record: historyOut(rec.rows[0]) } };
  });
  res.status(result.status).json(result.body);
});

export default router;
