import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { startServer } from './helpers.js';

const NOTICE = '未命中規則僅代表本資料庫未發現，不代表完全沒有風險。本資料為示範規則，不能取代醫師或藥師判斷。';

let t, grandma, daughter, grandson, outsider, hid;
before(async () => {
  t = await startServer();
  grandma = await t.register('grandma', '奶奶');
  daughter = await t.register('daughter', '女兒');
  grandson = await t.register('grandson', '孫子');
  outsider = await t.register('outsider', '鄰居');
  hid = await t.household(grandma, [daughter, grandson]);
  await t.household(outsider);
});
after(async () => {
  await t?.close();
});

const setProfile = (user, medications, conditions = []) =>
  t.api('PUT', '/me/health', { token: user.token, body: { medications, conditions } });

/** 以 user 身分檢查 foods（預設用餐者為自己），回傳第一位用餐者 */
async function check(user, foods, dinerIds) {
  const r = await t.api('POST', `/households/${hid}/safety/check`, { token: user.token, body: { foods, dinerIds } });
  assert.equal(r.status, 200, JSON.stringify(r.body));
  assert.equal(r.body.notice, NOTICE);
  assert.equal(r.body.rulesVersion, '2026.11-demo');
  assert.ok(!JSON.stringify(r.body).includes('保證安全'));
  return r.body.diners;
}

test('catalog lists drugs, conditions and rules version', async () => {
  const r = await t.api('GET', '/health/catalog', { token: grandson.token });
  assert.equal(r.status, 200);
  const warfarin = r.body.drugs.find((d) => d.name === 'Warfarin');
  assert.equal(warfarin.ingredient, 'warfarin');
  assert.ok(warfarin.aliases.includes('華法林') && warfarin.aliases.includes('可化凝'));
  assert.deepEqual(r.body.conditions.map((c) => c.code).sort(), ['CKD', 'DIABETES', 'HYPERTENSION']);
  assert.equal(r.body.rulesVersion, '2026.11-demo');
  assert.equal((await t.api('GET', '/health/catalog')).status, 401);
});

test('health profile: empty, save, drug recognition', async () => {
  const empty = await t.api('GET', '/me/health', { token: grandma.token });
  assert.deepEqual(empty.body, { userId: grandma.user.id, medications: [], conditions: [], updatedAt: null });

  const saved = await setProfile(grandma, [' 華法林 ', 'ZOCOR', '降血壓藥', '降血脂藥'], ['CKD']);
  assert.equal(saved.status, 200);
  assert.deepEqual(saved.body.medications, [
    { name: '華法林', ingredient: 'warfarin', recognized: true },
    { name: 'ZOCOR', ingredient: 'simvastatin', recognized: true },
    { name: '降血壓藥', ingredient: null, recognized: false },
    { name: '降血脂藥', ingredient: null, recognized: false },
  ]);
  assert.deepEqual(saved.body.conditions, ['CKD']);
  assert.ok(saved.body.updatedAt);

  const badCond = await setProfile(grandma, [], ['CANCER']);
  assert.equal(badCond.status, 400);
  assert.ok(badCond.body.fields.conditions);
  const badShape = await t.api('PUT', '/me/health', { token: grandma.token, body: { medications: 'Warfarin' } });
  assert.equal(badShape.status, 400);
});

test('health privacy: other member 403 until granted; grant requires shared household', async () => {
  await setProfile(grandma, ['Warfarin'], []);
  const path = `/users/${grandma.user.id}/health`;

  const denied = await t.api('GET', path, { token: daughter.token });
  assert.equal(denied.status, 403);
  assert.equal(denied.body.error, 'health_not_authorized');
  assert.equal((await t.api('PUT', path, { token: daughter.token, body: { medications: [], conditions: [] } })).status, 403);

  const notSame = await t.api('POST', '/me/health/grants', { token: grandma.token, body: { userId: outsider.user.id } });
  assert.equal(notSame.status, 403);
  assert.equal(notSame.body.error, 'not_same_household');
  assert.equal((await t.api('POST', '/me/health/grants', { token: grandma.token, body: { userId: grandma.user.id } })).status, 400);

  const grant = await t.api('POST', '/me/health/grants', { token: grandma.token, body: { userId: daughter.user.id } });
  assert.equal(grant.status, 201);

  const allowed = await t.api('GET', path, { token: daughter.token });
  assert.equal(allowed.status, 200);
  assert.equal(allowed.body.medications[0].ingredient, 'warfarin');
  // 照護者代為建檔
  const put = await t.api('PUT', path, { token: daughter.token, body: { medications: ['Warfarin', 'Amlodipine'], conditions: ['HYPERTENSION'] } });
  assert.equal(put.status, 200);
  assert.equal(put.body.userId, grandma.user.id);
  assert.equal((await t.api('GET', '/me/health', { token: grandma.token })).body.medications.length, 2);

  // 其他成員仍然不行
  assert.equal((await t.api('GET', path, { token: grandson.token })).status, 403);
  assert.equal((await t.api('GET', path, { token: outsider.token })).status, 403);

  const gm = await t.api('GET', '/me/health/grants', { token: grandma.token });
  assert.deepEqual(gm.body, { granted: [{ userId: daughter.user.id, displayName: '女兒' }], receivedFrom: [] });
  const dg = await t.api('GET', '/me/health/grants', { token: daughter.token });
  assert.deepEqual(dg.body, { granted: [], receivedFrom: [{ userId: grandma.user.id, displayName: '奶奶' }] });

  // 撤銷
  assert.equal((await t.api('DELETE', `/me/health/grants/${daughter.user.id}`, { token: grandma.token })).status, 204);
  assert.equal((await t.api('GET', path, { token: daughter.token })).status, 403);
  // 恢復授權，供之後的測試使用
  await t.api('POST', '/me/health/grants', { token: grandma.token, body: { userId: daughter.user.id } });
});

test('safety: simvastatin + 葡萄柚 → warning; + 文旦 → none', async () => {
  await setProfile(grandson, ['Simvastatin']);
  const [d] = await check(grandson, ['葡萄柚']);
  assert.equal(d.profileStatus, 'OK');
  assert.equal(d.authorized, true);
  assert.equal(d.restrictedCount, 0);
  assert.equal(d.warnings.length, 1);
  const w = d.warnings[0];
  assert.equal(w.ruleId, 'grapefruit-simvastatin');
  assert.equal(w.level, 'INTERACTION');
  assert.equal(w.food, '葡萄柚');
  assert.equal(w.trigger, 'Simvastatin');
  assert.equal(w.sourceUrl, 'https://www.fda.gov/consumers/consumer-updates/grapefruit-juice-and-some-drugs-dont-mix');
  for (const k of ['title', 'description', 'advice', 'appliesTo', 'source', 'version', 'updatedAt']) assert.ok(w[k], k);

  for (const pomelo of ['文旦', '柚子', '白柚']) {
    const [p] = await check(grandson, [pomelo]);
    assert.deepEqual(p.warnings, [], pomelo);
  }
});

test('safety: pravastatin + 葡萄柚 → none (but 紅麴 → CONSULT)', async () => {
  await setProfile(grandson, ['Pravastatin']);
  assert.deepEqual((await check(grandson, ['葡萄柚']))[0].warnings, []);
  const [d] = await check(grandson, ['紅麴蒸雞腿肉']);
  assert.equal(d.warnings[0].ruleId, 'redyeast-statin-pravastatin');
  assert.equal(d.warnings[0].level, 'CONSULT');
});

test('safety: warfarin + 菠菜 → INTERACTION; + 蘋果 → none', async () => {
  await setProfile(grandson, ['可化凝']);
  const [d] = await check(grandson, ['菠菜', '蘋果', '雞蛋']);
  assert.equal(d.warnings.length, 1);
  assert.equal(d.warnings[0].ruleId, 'warfarin-vitk');
  assert.equal(d.warnings[0].level, 'INTERACTION');
  assert.equal(d.warnings[0].food, '菠菜');
  assert.equal(d.warnings[0].trigger, '可化凝');
  // 訊息重點是「保持穩定」，不是禁吃蔬菜
  assert.match(d.warnings[0].advice, /穩定/);
  assert.match(d.warnings[0].advice, /不需要禁吃蔬菜/);
  assert.deepEqual((await check(grandson, ['蘋果']))[0].warnings, []);
});

test('safety: CKD + 楊桃 → DISEASE', async () => {
  await setProfile(grandson, [], ['CKD']);
  const [d] = await check(grandson, ['楊桃']);
  assert.equal(d.warnings.length, 1);
  assert.equal(d.warnings[0].ruleId, 'ckd-starfruit');
  assert.equal(d.warnings[0].level, 'DISEASE');
  assert.equal(d.warnings[0].trigger, '慢性腎臟病');
});

test('safety: no profile → MISSING; category word → HAS_UNRECOGNIZED', async () => {
  const fresh = await t.register('fresh');
  const fhid = await t.household(fresh);
  const r = await t.api('POST', `/households/${fhid}/safety/check`, { token: fresh.token, body: { foods: ['菠菜'] } });
  assert.equal(r.body.diners[0].profileStatus, 'MISSING');
  assert.deepEqual(r.body.diners[0].warnings, []);

  await setProfile(grandson, ['降血壓藥']);
  const [d] = await check(grandson, ['葡萄柚']);
  assert.equal(d.profileStatus, 'HAS_UNRECOGNIZED');
  assert.deepEqual(d.warnings, []);
});

test('safety: unauthorized diner → empty warnings + restrictedCount; granted caregiver sees details', async () => {
  await setProfile(grandma, ['Warfarin', 'Simvastatin']);
  // 孫子沒有被授權
  const diners = await check(grandson, ['菠菜', '葡萄柚', '雞蛋'], [grandma.user.id, grandson.user.id]);
  assert.equal(diners.length, 2);
  const g = diners[0];
  assert.equal(g.userId, grandma.user.id);
  assert.equal(g.displayName, '奶奶');
  assert.equal(g.authorized, false);
  assert.deepEqual(g.warnings, []);
  assert.equal(g.restrictedCount, 2);
  assert.equal(diners[1].authorized, true);

  // 女兒已獲授權
  const [gd] = await check(daughter, ['菠菜', '葡萄柚'], [grandma.user.id]);
  assert.equal(gd.authorized, true);
  assert.equal(gd.restrictedCount, 0);
  assert.deepEqual(gd.warnings.map((w) => w.ruleId).sort(), ['grapefruit-simvastatin', 'warfarin-vitk']);

  // 用餐者必須是家庭成員
  const bad = await t.api('POST', `/households/${hid}/safety/check`, {
    token: daughter.token,
    body: { foods: ['菠菜'], dinerIds: [outsider.user.id] },
  });
  assert.equal(bad.status, 400);
  assert.ok(bad.body.fields.dinerIds);
  // 非成員不能呼叫
  const nm = await t.api('POST', `/households/${hid}/safety/check`, { token: outsider.token, body: { foods: ['菠菜'] } });
  assert.equal(nm.status, 403);
});
