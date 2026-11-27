import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { startServer, sampleFood } from './helpers.js';

let t, owner, member, hid;
before(async () => {
  t = await startServer();
  owner = await t.register('grandma', '奶奶');
  member = await t.register('grandson', '孫子');
  hid = await t.household(owner, [member]);
});
after(async () => {
  await t?.close();
});

const foods = (path = '') => `/households/${hid}/foods${path}`;
const create = async (overrides, token = owner.token, headers) =>
  (await t.api('POST', foods(), { token, body: sampleFood(overrides), headers })).body.item;

test('food validation errors', async () => {
  const cases = [
    [{ name: '' }, 'name'],
    [{ name: 'x'.repeat(51) }, 'name'],
    [{ quantity: 0 }, 'quantity'],
    [{ quantity: -1 }, 'quantity'],
    [{ quantity: 100000 }, 'quantity'],
    [{ quantity: '2' }, 'quantity'],
    [{ unit: '' }, 'unit'],
    [{ unit: '12345678901' }, 'unit'],
    [{ location: 'FRIDGE' }, 'location'],
    [{ expiryDate: '2026-02-30' }, 'expiryDate'],
    [{ purchaseDate: '2026/11/20' }, 'purchaseDate'],
    [{ note: 'x'.repeat(201) }, 'note'],
  ];
  for (const [override, field] of cases) {
    const r = await t.api('POST', foods(), { token: owner.token, body: sampleFood(override) });
    assert.equal(r.status, 400, JSON.stringify(override));
    assert.equal(r.body.error, 'validation_error');
    assert.ok(r.body.fields[field], `expected field ${field} for ${JSON.stringify(override)}: ${JSON.stringify(r.body.fields)}`);
  }
  const missing = await t.api('POST', foods(), { token: owner.token, body: {} });
  assert.deepEqual(Object.keys(missing.body.fields).sort(), ['location', 'name', 'quantity', 'unit']);
});

test('create food: shape, nulls, decimals, listing', async () => {
  const r = await t.api('POST', foods(), {
    token: member.token,
    body: { name: ' 雞蛋 ', quantity: 1.5, unit: '盒', location: 'COLD', expiryDate: null },
  });
  assert.equal(r.status, 201);
  const item = r.body.item;
  assert.equal(item.name, '雞蛋');
  assert.equal(item.quantity, 1.5);
  assert.equal(item.expiryDate, null);
  assert.equal(item.purchaseDate, null);
  assert.equal(item.note, '');
  assert.equal(item.barcode, null);
  assert.equal(item.status, 'IN_STOCK');
  assert.equal(item.version, 1);
  assert.equal(item.householdId, hid);
  assert.deepEqual(item.createdBy, { id: member.user.id, displayName: '孫子' });
  assert.deepEqual(item.updatedBy, { id: member.user.id, displayName: '孫子' });
  assert.match(item.createdAt, /^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{3}Z$/);

  const withDate = await create({ name: '日期測試', expiryDate: '2026-12-31', purchaseDate: '2026-11-01' });
  assert.equal(withDate.expiryDate, '2026-12-31');
  assert.equal(withDate.purchaseDate, '2026-11-01');

  const list = await t.api('GET', foods(), { token: owner.token });
  assert.equal(list.status, 200);
  assert.ok(list.body.serverTime);
  assert.ok(list.body.items.some((f) => f.id === item.id));
});

test('version conflict on PATCH from two devices', async () => {
  const food = await create({ name: '豆腐', quantity: 1, unit: '盒' });
  const deviceA = owner.token;
  const deviceB = (await t.api('POST', '/auth/login', { body: { username: member.username, password: 'secret123' } })).body.token;

  const a = await t.api('PATCH', foods(`/${food.id}`), { token: deviceA, body: { version: 1, note: '奶奶改的' } });
  assert.equal(a.status, 200);
  assert.equal(a.body.item.version, 2);
  assert.equal(a.body.item.note, '奶奶改的');

  const b = await t.api('PATCH', foods(`/${food.id}`), { token: deviceB, body: { version: 1, quantity: 3 } });
  assert.equal(b.status, 409);
  assert.equal(b.body.error, 'version_conflict');
  assert.equal(b.body.current.version, 2);
  assert.equal(b.body.current.note, '奶奶改的');
  assert.equal(b.body.current.quantity, 1);

  const b2 = await t.api('PATCH', foods(`/${food.id}`), { token: deviceB, body: { version: 2, quantity: 3, expiryDate: null } });
  assert.equal(b2.status, 200);
  assert.equal(b2.body.item.version, 3);
  assert.equal(b2.body.item.quantity, 3);
  assert.equal(b2.body.item.note, '奶奶改的');
  assert.equal(b2.body.item.expiryDate, null);
  assert.deepEqual(b2.body.item.updatedBy, { id: member.user.id, displayName: '孫子' });

  const noVersion = await t.api('PATCH', foods(`/${food.id}`), { token: deviceA, body: { note: 'x' } });
  assert.equal(noVersion.status, 400);
  assert.ok(noVersion.body.fields.version);
  const badField = await t.api('PATCH', foods(`/${food.id}`), { token: deviceA, body: { version: 3, quantity: 0 } });
  assert.equal(badField.status, 400);
  assert.ok(badField.body.fields.quantity);
  assert.equal((await t.api('PATCH', foods('/999999'), { token: deviceA, body: { version: 1, note: 'x' } })).status, 404);
});

test('DELETE requires matching version', async () => {
  const food = await create({ name: '輸入錯誤' });
  assert.equal((await t.api('DELETE', foods(`/${food.id}`), { token: owner.token })).status, 400);
  const stale = await t.api('DELETE', foods(`/${food.id}?version=7`), { token: owner.token });
  assert.equal(stale.status, 409);
  assert.equal(stale.body.current.id, food.id);
  assert.equal((await t.api('DELETE', foods(`/${food.id}?version=1`), { token: owner.token })).status, 204);
  assert.equal((await t.api('DELETE', foods(`/${food.id}?version=1`), { token: owner.token })).status, 404);
  const hist = await t.query('SELECT count(*)::int AS n FROM history_records WHERE food_id = $1', [food.id]);
  assert.equal(hist.rows[0].n, 0);
});

test('waste stats with no records → wasteRate null', async () => {
  const solo = await t.register('solo');
  const soloHid = await t.household(solo);
  const r = await t.api('GET', `/households/${soloHid}/stats/waste`, { token: solo.token });
  assert.equal(r.status, 200);
  assert.deepEqual(r.body, { consumed: 0, discarded: 0, total: 0, wasteRate: null, basis: 'count' });
});

test('partial dispose, full dispose → CLOSED, restore recomputes stats', async () => {
  const solo = await t.register('disp', '奶奶');
  const h = await t.household(solo);
  const path = (p) => `/households/${h}${p}`;
  const food = (await t.api('POST', path('/foods'), { token: solo.token, body: sampleFood({ name: '雞蛋', quantity: 10, unit: '顆' }) })).body.item;

  const p1 = await t.api('POST', path(`/foods/${food.id}/dispose`), {
    token: solo.token,
    body: { action: 'CONSUMED', quantity: 3, version: 1 },
  });
  assert.equal(p1.status, 200);
  assert.equal(p1.body.item.quantity, 7);
  assert.equal(p1.body.item.status, 'IN_STOCK');
  assert.equal(p1.body.item.version, 2);
  const rec1 = p1.body.record;
  assert.equal(rec1.action, 'CONSUMED');
  assert.equal(rec1.quantity, 3);
  assert.equal(rec1.foodId, food.id);
  assert.equal(rec1.foodName, '雞蛋');
  assert.equal(rec1.unit, '顆');
  assert.equal(rec1.location, 'COLD');
  assert.equal(rec1.foodVersionAfter, 2);
  assert.deepEqual(rec1.actor, { id: solo.user.id, displayName: '奶奶' });

  const tooMuch = await t.api('POST', path(`/foods/${food.id}/dispose`), {
    token: solo.token,
    body: { action: 'DISCARDED', quantity: 8, version: 2 },
  });
  assert.equal(tooMuch.status, 400);
  assert.ok(tooMuch.body.fields.quantity);
  const stale = await t.api('POST', path(`/foods/${food.id}/dispose`), {
    token: solo.token,
    body: { action: 'DISCARDED', quantity: 1, version: 1 },
  });
  assert.equal(stale.status, 409);
  assert.equal(stale.body.error, 'version_conflict');
  const badAction = await t.api('POST', path(`/foods/${food.id}/dispose`), {
    token: solo.token,
    body: { action: 'EATEN', quantity: 1, version: 2 },
  });
  assert.equal(badAction.status, 400);

  const p2 = await t.api('POST', path(`/foods/${food.id}/dispose`), {
    token: solo.token,
    body: { action: 'DISCARDED', quantity: 7, version: 2 },
  });
  assert.equal(p2.status, 200);
  assert.equal(p2.body.item.quantity, 0);
  assert.equal(p2.body.item.status, 'CLOSED');
  assert.equal(p2.body.record.foodVersionAfter, 3);

  const again = await t.api('POST', path(`/foods/${food.id}/dispose`), {
    token: solo.token,
    body: { action: 'CONSUMED', quantity: 1, version: 3 },
  });
  assert.equal(again.status, 409);
  assert.equal(again.body.error, 'already_closed');

  const list = await t.api('GET', path('/foods'), { token: solo.token });
  assert.ok(!list.body.items.some((f) => f.id === food.id));

  const hist = await t.api('GET', path('/history'), { token: solo.token });
  assert.deepEqual(hist.body.items.map((r) => r.action), ['DISCARDED', 'CONSUMED']);

  let stats = (await t.api('GET', path('/stats/waste'), { token: solo.token })).body;
  assert.deepEqual(stats, { consumed: 1, discarded: 1, total: 2, wasteRate: 0.5, basis: 'count' });

  // 復原丟棄紀錄 → 數量加回、重新入庫、統計重算
  const restored = await t.api('POST', path(`/history/${p2.body.record.id}/restore`), { token: solo.token, body: {} });
  assert.equal(restored.status, 200);
  assert.equal(restored.body.item.quantity, 7);
  assert.equal(restored.body.item.status, 'IN_STOCK');
  assert.equal(restored.body.item.version, 4);
  stats = (await t.api('GET', path('/stats/waste'), { token: solo.token })).body;
  assert.deepEqual(stats, { consumed: 1, discarded: 0, total: 1, wasteRate: 0, basis: 'count' });
  assert.equal((await t.api('GET', path('/history'), { token: solo.token })).body.items.length, 1);
  assert.equal((await t.api('POST', path(`/history/${p2.body.record.id}/restore`), { token: solo.token, body: {} })).status, 404);

  // 永久刪除紀錄
  assert.equal((await t.api('DELETE', path(`/history/${rec1.id}`), { token: solo.token })).status, 204);
  stats = (await t.api('GET', path('/stats/waste'), { token: solo.token })).body;
  assert.equal(stats.total, 0);
  assert.equal(stats.wasteRate, null);
});

test('restore after a later edit needs confirm', async () => {
  const food = await create({ name: '鮮乳', quantity: 5, unit: '瓶' });
  const d = await t.api('POST', foods(`/${food.id}/dispose`), {
    token: owner.token,
    body: { action: 'CONSUMED', quantity: 1, version: 1 },
  });
  const edited = await t.api('PATCH', foods(`/${food.id}`), { token: member.token, body: { version: 2, note: '孫子改了備註' } });
  assert.equal(edited.body.item.version, 3);

  const r1 = await t.api('POST', `/households/${hid}/history/${d.body.record.id}/restore`, { token: owner.token, body: {} });
  assert.equal(r1.status, 409);
  assert.equal(r1.body.error, 'restore_needs_confirm');
  assert.equal(r1.body.current.version, 3);
  assert.equal(r1.body.current.quantity, 4);

  const r2 = await t.api('POST', `/households/${hid}/history/${d.body.record.id}/restore`, {
    token: owner.token,
    body: { confirm: true },
  });
  assert.equal(r2.status, 200);
  assert.equal(r2.body.item.quantity, 5);
  assert.equal(r2.body.item.version, 4);
  assert.equal(r2.body.item.note, '孫子改了備註');
});

test('idempotent POST food: same key twice → one row (also concurrently)', async () => {
  const key = randomUUID();
  const body = sampleFood({ name: '冪等蘋果' });
  const r1 = await t.api('POST', foods(), { token: owner.token, body, headers: { 'Idempotency-Key': key } });
  const r2 = await t.api('POST', foods(), { token: owner.token, body, headers: { 'Idempotency-Key': key } });
  assert.equal(r1.status, 201);
  assert.equal(r2.status, 201);
  assert.deepEqual(r2.body, r1.body);
  const count = await t.query(`SELECT count(*)::int AS n FROM foods WHERE name = '冪等蘋果'`);
  assert.equal(count.rows[0].n, 1);

  // 同一個 key 的並行請求
  const key2 = randomUUID();
  const body2 = sampleFood({ name: '並行香蕉' });
  const results = await Promise.all(
    Array.from({ length: 5 }, () => t.api('POST', foods(), { token: owner.token, body: body2, headers: { 'Idempotency-Key': key2 } })),
  );
  assert.ok(results.every((r) => r.status === 201));
  assert.equal(new Set(results.map((r) => r.body.item.id)).size, 1);
  const count2 = await t.query(`SELECT count(*)::int AS n FROM foods WHERE name = '並行香蕉'`);
  assert.equal(count2.rows[0].n, 1);

  // 不同使用者用同一個 key 互不影響
  const r3 = await t.api('POST', foods(), { token: member.token, body, headers: { 'Idempotency-Key': key } });
  assert.notEqual(r3.body.item.id, r1.body.item.id);

  // 同一個 key 用在別的操作 → 拒絕
  const reuse = await t.api('POST', `/households/${hid}/shopping`, { token: owner.token, body: { name: '牛奶' }, headers: { 'Idempotency-Key': key } });
  assert.equal(reuse.status, 409);
});

test('idempotent dispose does not double-deduct', async () => {
  const food = await create({ name: '優格', quantity: 4, unit: '杯' });
  const key = randomUUID();
  const body = { action: 'CONSUMED', quantity: 1, version: 1 };
  const r1 = await t.api('POST', foods(`/${food.id}/dispose`), { token: owner.token, body, headers: { 'Idempotency-Key': key } });
  const r2 = await t.api('POST', foods(`/${food.id}/dispose`), { token: owner.token, body, headers: { 'Idempotency-Key': key } });
  assert.equal(r1.status, 200);
  assert.equal(r2.status, 200);
  assert.deepEqual(r2.body, r1.body);
  const row = await t.query('SELECT quantity, version FROM foods WHERE id = $1', [food.id]);
  assert.deepEqual(row.rows[0], { quantity: 3, version: 2 });
  const recs = await t.query('SELECT count(*)::int AS n FROM history_records WHERE food_id = $1', [food.id]);
  assert.equal(recs.rows[0].n, 1);
});

test('sync returns the full snapshot', async () => {
  const s = await t.api('GET', `/households/${hid}/sync`, { token: member.token });
  assert.equal(s.status, 200);
  assert.deepEqual(Object.keys(s.body).sort(), ['foods', 'history', 'household', 'members', 'serverTime', 'shopping']);
  assert.equal(s.body.household.id, hid);
  assert.equal(s.body.members.length, 2);
  assert.ok(s.body.foods.every((f) => f.status === 'IN_STOCK'));
  assert.ok(s.body.history.length >= 1);
  const times = s.body.history.map((h) => h.createdAt);
  assert.deepEqual(times, [...times].sort().reverse());
});
