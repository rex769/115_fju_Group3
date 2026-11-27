import { Router } from 'express';
import { z } from 'zod';
import { query, withTx } from '../db.js';
import { HttpError, notFound } from '../errors.js';
import { parse, pathId } from '../validate.js';
import { foodOut, foodSelect, historyOut, historySelect, loadFood } from '../models.js';

const router = Router({ mergeParams: true });

router.get('/history', async (req, res) => {
  const { rows } = await query(
    `${historySelect()} WHERE h.household_id = $1 ORDER BY h.created_at DESC, h.id DESC`,
    [req.householdId],
  );
  res.json({ items: rows.map(historyOut) });
});

router.post('/history/:rid/restore', async (req, res) => {
  const recordId = pathId(req.params.rid);
  const { confirm } = parse(z.object({ confirm: z.boolean('confirm 須為 true 或 false').optional() }), req.body ?? {});
  const food = await withTx(async (db) => {
    const recRes = await db.query('SELECT * FROM history_records WHERE id = $1 AND household_id = $2 FOR UPDATE', [
      recordId,
      req.householdId,
    ]);
    const record = recRes.rows[0];
    if (!record) throw notFound('找不到這筆處理紀錄');
    const current = record.food_id ? await loadFood(db, req.householdId, record.food_id, { forUpdate: true }) : null;
    if (!current) throw notFound('原本的食材已被刪除，無法復原');

    // 處理之後食材又被改過：先請使用者確認
    if (current.version !== record.food_version_after && confirm !== true) {
      throw new HttpError(409, 'restore_needs_confirm', '這項食材在處理之後又被修改過，確定要復原嗎？', {
        current: foodOut(current),
      });
    }

    const { rows } = await db.query(
      `WITH f AS (
         UPDATE foods SET quantity = quantity + $3, status = 'IN_STOCK', version = version + 1,
                          updated_by = $4, updated_at = now()
         WHERE id = $1 AND household_id = $2 RETURNING *
       ) ${foodSelect('f')}`,
      [current.id, req.householdId, record.quantity, req.user.id],
    );
    await db.query('DELETE FROM history_records WHERE id = $1', [record.id]);
    return rows[0];
  });
  res.json({ item: foodOut(food) });
});

router.delete('/history/:rid', async (req, res) => {
  const recordId = pathId(req.params.rid);
  const { rowCount } = await query('DELETE FROM history_records WHERE id = $1 AND household_id = $2', [
    recordId,
    req.householdId,
  ]);
  if (!rowCount) throw notFound('找不到這筆處理紀錄');
  res.status(204).end();
});

// 浪費率 = 已丟棄筆數 ÷ 全部處理紀錄筆數（筆數口徑）
router.get('/stats/waste', async (req, res) => {
  const { rows } = await query(
    `SELECT count(*) FILTER (WHERE action = 'CONSUMED') AS consumed,
            count(*) FILTER (WHERE action = 'DISCARDED') AS discarded,
            count(*) AS total
     FROM history_records WHERE household_id = $1`,
    [req.householdId],
  );
  const { consumed, discarded, total } = rows[0];
  res.json({ consumed, discarded, total, wasteRate: total === 0 ? null : discarded / total, basis: 'count' });
});

export default router;
