import { Router } from 'express';
import { withTx } from '../db.js';
import { foodOut, foodSelect, historyOut, historySelect, listMembers } from '../models.js';
import { listShopping } from './shopping.js';

const router = Router({ mergeParams: true });

// 整份快照：App 用來覆蓋本機 Room 快取。用 REPEATABLE READ 讓各部分來自同一個時間點。
router.get('/sync', async (req, res) => {
  const hid = req.householdId;
  const body = await withTx(async (db) => {
    await db.query('SET TRANSACTION ISOLATION LEVEL REPEATABLE READ READ ONLY');
    const household = await db.query('SELECT id, name, now() AS server_time FROM households WHERE id = $1', [hid]);
    const members = await listMembers(db, hid);
    const foods = await db.query(
      `${foodSelect()} WHERE f.household_id = $1 AND f.status = 'IN_STOCK' ORDER BY f.expiry_date ASC NULLS LAST, f.id`,
      [hid],
    );
    const shopping = await listShopping(db, hid);
    const history = await db.query(
      `${historySelect()} WHERE h.household_id = $1 ORDER BY h.created_at DESC, h.id DESC LIMIT 200`,
      [hid],
    );
    const h = household.rows[0];
    return {
      household: { id: h.id, name: h.name },
      members,
      foods: foods.rows.map(foodOut),
      shopping,
      history: history.rows.map(historyOut),
      serverTime: h.server_time,
    };
  });
  res.json(body);
});

export default router;
