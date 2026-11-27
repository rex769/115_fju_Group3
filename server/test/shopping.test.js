import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { startServer, sampleFood } from './helpers.js';

let t, owner, member, hid;
before(async () => {
  t = await startServer();
  owner = await t.register('mom', '女兒');
  member = await t.register('kid', '孫子');
  hid = await t.household(owner, [member]);
});
after(async () => {
  await t?.close();
});

const shop = (p = '') => `/households/${hid}/shopping${p}`;

test('create with defaults and dedupe by normalized name', async () => {
  const r1 = await t.api('POST', shop(), { token: owner.token, body: { name: '雞蛋' } });
  assert.equal(r1.status, 201);
  assert.equal(r1.body.duplicate, false);
  const item = r1.body.item;
  assert.equal(item.quantity, 1);
  assert.equal(item.unit, '個');
  assert.equal(item.note, '');
  assert.equal(item.source, 'MANUAL');
  assert.equal(item.status, 'PENDING');
  assert.equal(item.purchasedBy, null);
  assert.equal(item.purchasedAt, null);
  assert.equal(item.stockedFoodId, null);
  assert.equal(item.version, 1);
  assert.deepEqual(item.createdBy, { id: owner.user.id, displayName: '女兒' });

  const dup = await t.api('POST', shop(), { token: member.token, body: { name: ' 雞 蛋 ', quantity: 2, unit: '盒', source: 'RECIPE' } });
  assert.equal(dup.status, 200);
  assert.equal(dup.body.duplicate, true);
  assert.equal(dup.body.item.id, item.id);
  assert.equal(dup.body.item.quantity, 1);

  const a = await t.api('POST', shop(), { token: owner.token, body: { name: 'Milk' } });
  const b = await t.api('POST', shop(), { token: owner.token, body: { name: ' milk ' } });
  assert.equal(a.status, 201);
  assert.equal(b.status, 200);
  assert.equal(b.body.item.id, a.body.item.id);

  const bad = await t.api('POST', shop(), { token: owner.token, body: { name: '', source: 'OTHER' } });
  assert.equal(bad.status, 400);
  assert.ok(bad.body.fields.name && bad.body.fields.source);

  // 並行新增同名項目也只會有一筆
  const results = await Promise.all(
    Array.from({ length: 4 }, () => t.api('POST', shop(), { token: owner.token, body: { name: '高麗菜' } })),
  );
  assert.equal(results.filter((r) => r.status === 201).length, 1);
  assert.equal(new Set(results.map((r) => r.body.item.id)).size, 1);
});

test('PATCH: PURCHASED does not add stock, STOCKED rejected, version conflict', async () => {
  const item = (await t.api('POST', shop(), { token: owner.token, body: { name: '吐司', unit: '條' } })).body.item;
  const foodsBefore = (await t.query('SELECT count(*)::int AS n FROM foods WHERE household_id = $1', [hid])).rows[0].n;

  const stocked = await t.api('PATCH', shop(`/${item.id}`), { token: member.token, body: { version: 1, status: 'STOCKED' } });
  assert.equal(stocked.status, 400);
  assert.equal(stocked.body.error, 'validation_error');
  assert.ok(stocked.body.fields.status);

  const bought = await t.api('PATCH', shop(`/${item.id}`), { token: member.token, body: { version: 1, status: 'PURCHASED' } });
  assert.equal(bought.status, 200);
  assert.equal(bought.body.item.status, 'PURCHASED');
  assert.equal(bought.body.item.version, 2);
  assert.deepEqual(bought.body.item.purchasedBy, { id: member.user.id, displayName: '孫子' });
  assert.ok(bought.body.item.purchasedAt);
  const foodsAfter = (await t.query('SELECT count(*)::int AS n FROM foods WHERE household_id = $1', [hid])).rows[0].n;
  assert.equal(foodsAfter, foodsBefore);

  const stale = await t.api('PATCH', shop(`/${item.id}`), { token: owner.token, body: { version: 1, note: '要全麥' } });
  assert.equal(stale.status, 409);
  assert.equal(stale.body.error, 'version_conflict');
  assert.equal(stale.body.current.status, 'PURCHASED');

  const undo = await t.api('PATCH', shop(`/${item.id}`), { token: owner.token, body: { version: 2, status: 'PENDING', note: '要全麥' } });
  assert.equal(undo.body.item.status, 'PENDING');
  assert.equal(undo.body.item.purchasedBy, null);
  assert.equal(undo.body.item.note, '要全麥');
});

test('stock-in creates one food; repeating returns the same food', async () => {
  const item = (await t.api('POST', shop(), { token: owner.token, body: { name: '鮮乳', unit: '瓶', source: 'RESTOCK' } })).body.item;
  const input = sampleFood({ name: '鮮乳', quantity: 2, unit: '瓶', expiryDate: '2026-12-05' });

  const r1 = await t.api('POST', shop(`/${item.id}/stock-in`), { token: member.token, body: input });
  assert.equal(r1.status, 200);
  assert.equal(r1.body.item.status, 'STOCKED');
  assert.equal(r1.body.item.stockedFoodId, r1.body.food.id);
  assert.deepEqual(r1.body.item.purchasedBy, { id: member.user.id, displayName: '孫子' });
  assert.equal(r1.body.food.name, '鮮乳');
  assert.equal(r1.body.food.quantity, 2);
  assert.equal(r1.body.food.expiryDate, '2026-12-05');

  // 第二次（沒有 Idempotency-Key）→ 回傳既有食材
  const r2 = await t.api('POST', shop(`/${item.id}/stock-in`), { token: owner.token, body: input });
  assert.equal(r2.status, 200);
  assert.equal(r2.body.food.id, r1.body.food.id);
  const n = await t.query(`SELECT count(*)::int AS n FROM foods WHERE household_id = $1 AND name = '鮮乳'`, [hid]);
  assert.equal(n.rows[0].n, 1);

  const foods = await t.api('GET', `/households/${hid}/foods`, { token: owner.token });
  assert.ok(foods.body.items.some((f) => f.id === r1.body.food.id));

  // 已入庫的不算重複，可以再加一筆同名項目
  const again = await t.api('POST', shop(), { token: owner.token, body: { name: '鮮乳' } });
  assert.equal(again.status, 201);
  assert.notEqual(again.body.item.id, item.id);

  // 已入庫的項目不能改狀態
  const reopen = await t.api('PATCH', shop(`/${item.id}`), { token: owner.token, body: { version: r1.body.item.version, status: 'PENDING' } });
  assert.equal(reopen.status, 400);

  // STOCKED 7 天內出現在清單
  const list = await t.api('GET', shop(), { token: owner.token });
  assert.ok(list.body.items.some((i) => i.id === item.id && i.status === 'STOCKED'));
  assert.ok(list.body.serverTime);

  // 驗證錯誤
  const bad = await t.api('POST', shop(`/${again.body.item.id}/stock-in`), { token: owner.token, body: { name: '鮮乳' } });
  assert.equal(bad.status, 400);
  assert.equal((await t.api('POST', shop('/999999/stock-in'), { token: owner.token, body: input })).status, 404);
});

test('concurrent duplicate stock-in with the same Idempotency-Key → one food', async () => {
  const item = (await t.api('POST', shop(), { token: owner.token, body: { name: '豆腐' } })).body.item;
  const key = randomUUID();
  const input = sampleFood({ name: '豆腐', quantity: 1, unit: '盒' });
  const results = await Promise.all(
    Array.from({ length: 3 }, () => t.api('POST', shop(`/${item.id}/stock-in`), { token: owner.token, body: input, headers: { 'Idempotency-Key': key } })),
  );
  assert.ok(results.every((r) => r.status === 200));
  assert.equal(new Set(results.map((r) => r.body.food.id)).size, 1);
  const n = await t.query(`SELECT count(*)::int AS n FROM foods WHERE household_id = $1 AND name = '豆腐'`, [hid]);
  assert.equal(n.rows[0].n, 1);
});

test('delete shopping item', async () => {
  const item = (await t.api('POST', shop(), { token: owner.token, body: { name: '香蕉' } })).body.item;
  assert.equal((await t.api('DELETE', shop(`/${item.id}?version=9`), { token: owner.token })).status, 409);
  assert.equal((await t.api('DELETE', shop(`/${item.id}`), { token: owner.token })).status, 204);
  assert.equal((await t.api('DELETE', shop(`/${item.id}`), { token: owner.token })).status, 404);
});
