import { test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import { startServer, sampleFood } from './helpers.js';

let t;
before(async () => {
  t = await startServer();
});
after(async () => {
  await t?.close();
});

test('health endpoint is public', async () => {
  const r = await t.api('GET', '/health');
  assert.equal(r.status, 200);
  assert.deepEqual(r.body, { ok: true });
});

test('register / login / logout / 401', async () => {
  const reg = await t.api('POST', '/auth/register', {
    body: { username: 'Grandma_A', password: 'secret123', displayName: '奶奶' },
  });
  assert.equal(reg.status, 201);
  assert.ok(reg.body.token);
  assert.deepEqual(Object.keys(reg.body.user).sort(), ['displayName', 'id', 'username']);

  const dup = await t.api('POST', '/auth/register', {
    body: { username: 'grandma_a', password: 'secret123', displayName: '別人' },
  });
  assert.equal(dup.status, 409);
  assert.equal(dup.body.error, 'username_taken');

  const bad = await t.api('POST', '/auth/register', { body: { username: 'a!', password: '123', displayName: '' } });
  assert.equal(bad.status, 400);
  assert.equal(bad.body.error, 'validation_error');
  assert.ok(bad.body.fields.username && bad.body.fields.password && bad.body.fields.displayName);
  assert.equal(typeof bad.body.message, 'string');

  const wrong = await t.api('POST', '/auth/login', { body: { username: 'Grandma_A', password: 'nope-nope' } });
  assert.equal(wrong.status, 401);
  assert.equal(wrong.body.error, 'invalid_credentials');
  const noUser = await t.api('POST', '/auth/login', { body: { username: 'nobody_here', password: 'secret123' } });
  assert.equal(noUser.status, 401);
  assert.equal(noUser.body.error, 'invalid_credentials');

  const login = await t.api('POST', '/auth/login', { body: { username: 'GRANDMA_A', password: 'secret123' } });
  assert.equal(login.status, 200);
  const token = login.body.token;

  assert.equal((await t.api('GET', '/me')).status, 401);
  const badTok = await t.api('GET', '/me', { token: 'not-a-real-token' });
  assert.equal(badTok.status, 401);
  assert.equal(badTok.body.error, 'unauthorized');

  const me = await t.api('GET', '/me', { token });
  assert.equal(me.status, 200);
  assert.equal(me.body.user.displayName, '奶奶');
  assert.deepEqual(me.body.households, []);

  // 權杖只存雜湊
  const { rows } = await t.query('SELECT token_hash FROM sessions');
  assert.ok(rows.every((r) => r.token_hash !== token && r.token_hash.length === 64));

  assert.equal((await t.api('POST', '/auth/logout', { token })).status, 204);
  assert.equal((await t.api('GET', '/me', { token })).status, 401);
  // 另一個裝置的權杖不受影響
  assert.equal((await t.api('GET', '/me', { token: reg.body.token })).status, 200);
});

test('expired session → 401', async () => {
  const u = await t.register('exp');
  await t.query(`UPDATE sessions SET expires_at = now() - interval '1 second' WHERE user_id = $1`, [u.user.id]);
  assert.equal((await t.api('GET', '/me', { token: u.token })).status, 401);
});

test('household create, invite, join, revoke, expiry, used-up', async () => {
  const owner = await t.register('owner', '奶奶');
  const b = await t.register('b', '女兒');
  const c = await t.register('c', '孫子');
  const d = await t.register('d');

  const h = await t.api('POST', '/households', { token: owner.token, body: { name: '家用冰箱' } });
  assert.equal(h.status, 201);
  assert.equal(h.body.role, 'owner');
  assert.equal(h.body.household.name, '家用冰箱');
  const hid = h.body.household.id;

  const inv = await t.api('POST', `/households/${hid}/invites`, { token: owner.token, body: {} });
  assert.equal(inv.status, 201);
  const invite = inv.body.invite;
  assert.match(invite.code, /^[A-HJ-NP-Z2-9]{8}$/);
  assert.equal(invite.maxUses, 5);
  assert.equal(invite.uses, 0);
  assert.equal(invite.revoked, false);
  const hours = (new Date(invite.expiresAt) - Date.now()) / 3600e3;
  assert.ok(hours > 23.9 && hours <= 24);

  const badInv = await t.api('POST', `/households/${hid}/invites`, { token: owner.token, body: { maxUses: 21, expiresInHours: 0 } });
  assert.equal(badInv.status, 400);
  assert.ok(badInv.body.fields.maxUses && badInv.body.fields.expiresInHours);

  // 非成員不能建立邀請碼；成員但非 owner → owner_only
  assert.equal((await t.api('POST', `/households/${hid}/invites`, { token: b.token, body: {} })).body.error, 'not_member');

  const join = await t.api('POST', '/households/join', { token: b.token, body: { code: invite.code.toLowerCase() } });
  assert.equal(join.status, 200);
  assert.equal(join.body.role, 'member');
  assert.equal(join.body.household.id, hid);
  assert.equal((await t.api('POST', '/households/join', { token: b.token, body: { code: invite.code } })).body.error, 'already_member');

  const notOwner = await t.api('POST', `/households/${hid}/invites`, { token: b.token, body: {} });
  assert.equal(notOwner.status, 403);
  assert.equal(notOwner.body.error, 'owner_only');
  assert.equal((await t.api('GET', `/households/${hid}/invites`, { token: b.token })).body.error, 'owner_only');
  assert.equal((await t.api('PATCH', `/households/${hid}`, { token: b.token, body: { name: 'x' } })).body.error, 'owner_only');

  const renamed = await t.api('PATCH', `/households/${hid}`, { token: owner.token, body: { name: '奶奶家' } });
  assert.deepEqual(renamed.body, { id: hid, name: '奶奶家' });

  const detail = await t.api('GET', `/households/${hid}`, { token: b.token });
  assert.equal(detail.status, 200);
  assert.deepEqual(
    detail.body.members.map((m) => [m.displayName, m.role]),
    [['奶奶', 'owner'], ['女兒', 'member']],
  );

  // 撤銷 → 加入失敗
  assert.equal((await t.api('DELETE', `/households/${hid}/invites/${invite.id}`, { token: owner.token })).status, 204);
  const revoked = await t.api('POST', '/households/join', { token: c.token, body: { code: invite.code } });
  assert.equal(revoked.status, 410);
  assert.equal(revoked.body.error, 'invite_revoked');
  const list = await t.api('GET', `/households/${hid}/invites`, { token: owner.token });
  assert.equal(list.body.items[0].revoked, true);
  assert.equal(list.body.items[0].uses, 1);

  // 過期
  const inv2 = (await t.api('POST', `/households/${hid}/invites`, { token: owner.token, body: { expiresInHours: 1 } })).body.invite;
  await t.query(`UPDATE invites SET expires_at = now() - interval '1 minute' WHERE id = $1`, [inv2.id]);
  const expired = await t.api('POST', '/households/join', { token: c.token, body: { code: inv2.code } });
  assert.equal(expired.status, 410);
  assert.equal(expired.body.error, 'invite_expired');

  // 用完
  const inv3 = (await t.api('POST', `/households/${hid}/invites`, { token: owner.token, body: { maxUses: 1 } })).body.invite;
  assert.equal((await t.api('POST', '/households/join', { token: c.token, body: { code: inv3.code } })).status, 200);
  const usedUp = await t.api('POST', '/households/join', { token: d.token, body: { code: inv3.code } });
  assert.equal(usedUp.status, 410);
  assert.equal(usedUp.body.error, 'invite_used_up');

  const invalid = await t.api('POST', '/households/join', { token: d.token, body: { code: 'ZZZZZZZZ' } });
  assert.equal(invalid.status, 404);
  assert.equal(invalid.body.error, 'invite_invalid');

  const me = await t.api('GET', '/me', { token: c.token });
  assert.deepEqual(me.body.households, [{ id: hid, name: '奶奶家', role: 'member' }]);
});

test('member removal: removed member gets 403 immediately; leave rules', async () => {
  const owner = await t.register('own');
  const b = await t.register('mem');
  const c = await t.register('mem');
  const hid = await t.household(owner, [b, c]);

  const f = await t.api('POST', `/households/${hid}/foods`, { token: b.token, body: sampleFood() });
  assert.equal(f.status, 201);

  // 非 owner 不能移除別人
  const notOwner = await t.api('DELETE', `/households/${hid}/members/${c.user.id}`, { token: b.token });
  assert.equal(notOwner.status, 403);
  assert.equal(notOwner.body.error, 'owner_only');

  // owner 不能退出
  const ownerLeave = await t.api('DELETE', `/households/${hid}/members/${owner.user.id}`, { token: owner.token });
  assert.equal(ownerLeave.status, 409);
  assert.equal(ownerLeave.body.error, 'owner_cannot_leave');

  // owner 移除 b → b 立刻失去存取權
  assert.equal((await t.api('DELETE', `/households/${hid}/members/${b.user.id}`, { token: owner.token })).status, 204);
  for (const [method, path] of [
    ['GET', `/households/${hid}/foods`],
    ['GET', `/households/${hid}/sync`],
    ['GET', `/households/${hid}`],
    ['PATCH', `/households/${hid}/foods/${f.body.item.id}`],
  ]) {
    const r = await t.api(method, path, { token: b.token, body: method === 'PATCH' ? { version: 1, name: 'x' } : undefined });
    assert.equal(r.status, 403, `${method} ${path}`);
    assert.equal(r.body.error, 'not_member');
  }
  assert.deepEqual((await t.api('GET', '/me', { token: b.token })).body.households, []);

  // c 自己退出
  assert.equal((await t.api('DELETE', `/households/${hid}/members/${c.user.id}`, { token: c.token })).status, 204);
  assert.equal((await t.api('GET', `/households/${hid}/foods`, { token: c.token })).status, 403);
  assert.equal((await t.api('DELETE', `/households/${hid}/members/${c.user.id}`, { token: owner.token })).status, 404);
});

test('cross-household access is forbidden', async () => {
  const a = await t.register('ha');
  const b = await t.register('hb');
  const hidA = await t.household(a);
  const hidB = await t.household(b);
  const foodB = (await t.api('POST', `/households/${hidB}/foods`, { token: b.token, body: sampleFood({ name: 'B的豆腐' }) })).body.item;

  const r = await t.api('GET', `/households/${hidB}/foods`, { token: a.token });
  assert.equal(r.status, 403);
  assert.equal(r.body.error, 'not_member');
  const w = await t.api('POST', `/households/${hidB}/foods`, { token: a.token, body: sampleFood() });
  assert.equal(w.status, 403);

  // 從自己的家庭路徑去碰別人家的食材 → 找不到
  const viaOwn = await t.api('PATCH', `/households/${hidA}/foods/${foodB.id}`, { token: a.token, body: { version: 1, name: '偷改' } });
  assert.equal(viaOwn.status, 404);
  const dispose = await t.api('POST', `/households/${hidA}/foods/${foodB.id}/dispose`, {
    token: a.token,
    body: { action: 'CONSUMED', quantity: 1, version: 1 },
  });
  assert.equal(dispose.status, 404);

  // body 裡帶 householdId 也不會被採用
  const sneaky = await t.api('POST', `/households/${hidA}/foods`, { token: a.token, body: sampleFood({ householdId: hidB }) });
  assert.equal(sneaky.status, 201);
  assert.equal(sneaky.body.item.householdId, hidA);
  const still = await t.query('SELECT name, version FROM foods WHERE id = $1', [foodB.id]);
  assert.deepEqual(still.rows[0], { name: 'B的豆腐', version: 1 });
});

test('unknown route → 404 error shape', async () => {
  const u = await t.register('nf');
  const r = await t.api('GET', '/does-not-exist', { token: u.token });
  assert.equal(r.status, 404);
  assert.equal(r.body.error, 'not_found');
  const malformed = await fetch(`${t.base}/auth/login`, { method: 'POST', headers: { 'content-type': 'application/json' }, body: '{bad' });
  assert.equal(malformed.status, 400);
  assert.equal((await malformed.json()).error, 'validation_error');
});
