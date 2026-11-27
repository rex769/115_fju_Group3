// 建立示範家庭（可重複執行）：npm run seed:demo
// 帳號 grandma / daughter / grandson，密碼皆為 demo1234。
// 重複執行會「重設」示範家庭「家用冰箱」的食材、採買與紀錄，讓到期日永遠相對於今天。
import { closePool, migrate, withTx } from '../src/db.js';
import { hashPassword } from '../src/auth.js';

const PASSWORD = 'demo1234';
const USERS = [
  { username: 'grandma', displayName: '奶奶' },
  { username: 'daughter', displayName: '女兒' },
  { username: 'grandson', displayName: '孫子' },
];
const HOUSEHOLD_NAME = '家用冰箱';
// 以台灣日期為「今天」（資料庫時區為 UTC，早上 8 點前 CURRENT_DATE 會是前一天）
const TODAY = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Taipei' }).format(new Date());

await migrate();

const summary = await withTx(async (db) => {
  const ids = {};
  for (const u of USERS) {
    const hash = await hashPassword(PASSWORD);
    const { rows } = await db.query(
      `INSERT INTO users (username, password_hash, display_name) VALUES ($1, $2, $3)
       ON CONFLICT ((lower(username))) DO UPDATE SET password_hash = EXCLUDED.password_hash, display_name = EXCLUDED.display_name
       RETURNING id`,
      [u.username, hash, u.displayName],
    );
    ids[u.username] = rows[0].id;
  }
  const { grandma, daughter, grandson } = ids;

  // 找奶奶擁有的「家用冰箱」，沒有就建立
  let hid = (
    await db.query(
      `SELECT h.id FROM households h JOIN household_members m ON m.household_id = h.id
       WHERE h.name = $1 AND m.user_id = $2 AND m.role = 'owner' ORDER BY h.id LIMIT 1`,
      [HOUSEHOLD_NAME, grandma],
    )
  ).rows[0]?.id;
  if (!hid) hid = (await db.query('INSERT INTO households (name) VALUES ($1) RETURNING id', [HOUSEHOLD_NAME])).rows[0].id;

  for (const [uid, role] of [[grandma, 'owner'], [daughter, 'member'], [grandson, 'member']]) {
    await db.query(
      `INSERT INTO household_members (household_id, user_id, role) VALUES ($1, $2, $3)
       ON CONFLICT (household_id, user_id) DO UPDATE SET role = EXCLUDED.role`,
      [hid, uid, role],
    );
  }

  // 重設示範家庭的內容
  await db.query('DELETE FROM history_records WHERE household_id = $1', [hid]);
  await db.query('DELETE FROM shopping_items WHERE household_id = $1', [hid]);
  await db.query('DELETE FROM foods WHERE household_id = $1', [hid]);

  const foods = [
    // [名稱, 數量, 單位, 位置, 到期日距今天數(null=未知), 建立者, 備註]
    ['豆腐', 1, '盒', 'COLD', 2, grandma, ''],
    ['鮮乳', 1, '瓶', 'COLD', 4, daughter, '早餐用'],
    ['雞蛋', 10, '顆', 'COLD', 8, grandson, ''],
    ['優格', 2, '杯', 'COLD', -1, daughter, '已過期，請確認'],
    ['地瓜', 3, '條', 'ROOM', null, grandma, '期限待確認'],
    ['菠菜', 1, '把', 'COLD', 3, grandma, ''],
    ['冷凍鯛魚片', 2, '片', 'FROZEN', 30, daughter, ''],
  ];
  const foodIds = {};
  for (const [name, qty, unit, loc, days, by, note] of foods) {
    const { rows } = await db.query(
      `INSERT INTO foods (household_id, name, quantity, unit, location, purchase_date, expiry_date, note, created_by, updated_by)
       VALUES ($1, $2, $3, $4, $5, $9::date - 2,
               CASE WHEN $6::int IS NULL THEN NULL ELSE $9::date + $6::int END, $7, $8, $8)
       RETURNING id`,
      [hid, name, qty, unit, loc, days, note, by, TODAY],
    );
    foodIds[name] = rows[0].id;
  }

  // 處理紀錄：孫子吃了 2 顆蛋；奶奶丟掉一盒已全部處理的過期吐司
  await db.query(
    `UPDATE foods SET quantity = quantity - 2, version = version + 1, updated_by = $2, updated_at = now() WHERE id = $1`,
    [foodIds['雞蛋'], grandson],
  );
  await db.query(
    `INSERT INTO history_records (household_id, food_id, food_name, unit, location, action, quantity, actor_id, food_version_after, created_at)
     VALUES ($1, $2, '雞蛋', '顆', 'COLD', 'CONSUMED', 2, $3, 2, now() - interval '1 day')`,
    [hid, foodIds['雞蛋'], grandson],
  );
  const toast = await db.query(
    `INSERT INTO foods (household_id, name, quantity, unit, location, purchase_date, expiry_date, status, version, created_by, updated_by)
     VALUES ($1, '吐司', 0, '條', 'ROOM', $3::date - 10, $3::date - 3, 'CLOSED', 2, $2, $2) RETURNING id`,
    [hid, grandma, TODAY],
  );
  await db.query(
    `INSERT INTO history_records (household_id, food_id, food_name, unit, location, action, quantity, actor_id, food_version_after, created_at)
     VALUES ($1, $2, '吐司', '條', 'ROOM', 'DISCARDED', 1, $3, 2, now() - interval '2 days')`,
    [hid, toast.rows[0].id, grandma],
  );

  // 採買清單
  for (const [name, qty, unit, source, by] of [
    ['吐司', 1, '條', 'RESTOCK', grandma],
    ['蘋果', 4, '顆', 'MANUAL', daughter],
  ]) {
    await db.query(
      `INSERT INTO shopping_items (household_id, name, name_norm, quantity, unit, source, created_by)
       VALUES ($1, $2, lower($2), $3, $4, $5, $6)`,
      [hid, name, qty, unit, source, by],
    );
  }

  // 奶奶的健康設定（服用 Warfarin），並授權女兒查看
  await db.query(
    `INSERT INTO health_profiles (user_id, medications, conditions, updated_by, updated_at)
     VALUES ($1, '["Warfarin"]', '{}', $1, now())
     ON CONFLICT (user_id) DO UPDATE SET medications = EXCLUDED.medications, conditions = EXCLUDED.conditions,
       updated_by = EXCLUDED.updated_by, updated_at = now()`,
    [grandma],
  );
  await db.query('INSERT INTO health_grants (owner_id, grantee_id) VALUES ($1, $2) ON CONFLICT DO NOTHING', [grandma, daughter]);

  return { householdId: hid, users: ids };
});

console.log(`示範資料已建立：家庭「${HOUSEHOLD_NAME}」id=${summary.householdId}，使用者`, summary.users, `密碼 ${PASSWORD}`);
await closePool();
