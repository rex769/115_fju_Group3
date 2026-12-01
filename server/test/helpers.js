// 測試共用：在同一個行程內啟動 API，連到 compose 的 db 容器上的獨立測試資料庫
import { once } from 'node:events';
import pg from 'pg';

export const TEST_DB_URL =
  process.env.TEST_DATABASE_URL ?? 'postgres://freshbutler:freshbutler_dev@127.0.0.1:5544/freshbutler_test';

async function ensureDatabase() {
  const target = new URL(TEST_DB_URL);
  const dbName = decodeURIComponent(target.pathname.slice(1));
  const admin = new URL(TEST_DB_URL);
  admin.pathname = '/postgres';
  const client = new pg.Client({ connectionString: admin.toString() });
  await client.connect();
  try {
    const { rowCount } = await client.query('SELECT 1 FROM pg_database WHERE datname = $1', [dbName]);
    if (!rowCount) await client.query(`CREATE DATABASE "${dbName.replaceAll('"', '""')}"`);
  } finally {
    await client.end();
  }
}

/** 啟動伺服器並清空使用者資料（保留藥品、規則、食譜等基本資料） */
export async function startServer() {
  process.env.NODE_ENV = 'test';
  process.env.DATABASE_URL = TEST_DB_URL;
  await ensureDatabase();
  const db = await import('../src/db.js');
  await db.migrate();
  await db.query('TRUNCATE users, households, idempotency_keys RESTART IDENTITY CASCADE');
  const { createApp } = await import('../src/app.js');
  const server = createApp().listen(0, '127.0.0.1');
  await once(server, 'listening');
  const base = `http://127.0.0.1:${server.address().port}/api`;

  async function api(method, path, { token, body, headers = {} } = {}) {
    const res = await fetch(base + path, {
      method,
      headers: {
        ...(body !== undefined ? { 'content-type': 'application/json' } : {}),
        ...(token ? { authorization: `Bearer ${token}` } : {}),
        ...headers,
      },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
    const text = await res.text();
    return { status: res.status, body: text ? JSON.parse(text) : null };
  }

  let seq = 0;
  /** 註冊一位使用者，回傳 {token, user} */
  async function register(prefix = 'user', displayName) {
    seq += 1;
    const username = `${prefix}_${seq}`;
    const r = await api('POST', '/auth/register', {
      body: { username, password: 'secret123', displayName: displayName ?? username },
    });
    if (r.status !== 201) throw new Error(`register failed: ${r.status} ${JSON.stringify(r.body)}`);
    return { token: r.body.token, user: r.body.user, username };
  }

  /** 建立家庭（owner），並讓其他人用邀請碼加入 */
  async function household(owner, others = [], name = '測試冰箱') {
    const h = await api('POST', '/households', { token: owner.token, body: { name } });
    const hid = h.body.household.id;
    if (others.length) {
      const inv = await api('POST', `/households/${hid}/invites`, { token: owner.token, body: { maxUses: 20 } });
      for (const o of others) {
        const j = await api('POST', '/households/join', { token: o.token, body: { code: inv.body.invite.code } });
        if (j.status !== 200) throw new Error(`join failed: ${j.status}`);
      }
    }
    return hid;
  }

  async function close() {
    server.closeAllConnections?.();
    await new Promise((r) => server.close(r));
    await db.closePool();
  }

  return { base, api, register, household, query: db.query, close };
}

export const sampleFood = (overrides = {}) => ({
  name: '鮮乳',
  quantity: 2,
  unit: '瓶',
  location: 'COLD',
  purchaseDate: '2026-11-20',
  expiryDate: '2026-11-29',
  ...overrides,
});
