import pg from 'pg';
import { readFile } from 'node:fs/promises';

// 純日期以字串回傳（避免時區位移）；numeric / bigint 轉成 JS number
pg.types.setTypeParser(1082, (v) => v);
pg.types.setTypeParser(1700, (v) => parseFloat(v));
pg.types.setTypeParser(20, (v) => parseInt(v, 10));

let pool;

export function getPool() {
  if (!pool) {
    if (!process.env.DATABASE_URL) throw new Error('DATABASE_URL is not set');
    pool = new pg.Pool({ connectionString: process.env.DATABASE_URL, max: 10 });
    pool.on('error', (err) => console.error('pg pool error:', err.message));
  }
  return pool;
}

export function query(text, params) {
  return getPool().query(text, params);
}

export async function withTx(fn) {
  const client = await getPool().connect();
  try {
    await client.query('BEGIN');
    const result = await fn(client);
    await client.query('COMMIT');
    return result;
  } catch (err) {
    await client.query('ROLLBACK').catch(() => {});
    throw err;
  } finally {
    client.release();
  }
}

const SCHEMA_URL = new URL('../schema.sql', import.meta.url);
const SEED_URL = new URL('../seed.sql', import.meta.url);

/** 套用 schema.sql 與 seed.sql（皆可重複執行）。用 advisory lock 避免多個實例同時套用。 */
export async function migrate() {
  const [schema, seed] = await Promise.all([readFile(SCHEMA_URL, 'utf8'), readFile(SEED_URL, 'utf8')]);
  const client = await getPool().connect();
  try {
    await client.query('SELECT pg_advisory_lock(727001)');
    await client.query(schema);
    await client.query(seed);
  } finally {
    await client.query('SELECT pg_advisory_unlock(727001)').catch(() => {});
    client.release();
  }
}

export async function closePool() {
  if (pool) {
    const p = pool;
    pool = undefined;
    await p.end();
  }
}
