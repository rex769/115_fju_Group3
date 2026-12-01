import { withTx } from './db.js';
import { HttpError, validationError } from './errors.js';

/**
 * 在單一交易中執行會新增資料的操作，並支援 Idempotency-Key。
 *
 * 1. 交易一開始 INSERT idempotency_keys ... ON CONFLICT DO NOTHING。
 *    同一個 key 的並行請求會被唯一索引擋住，等第一個交易結束。
 * 2. 已存在 → 直接回傳第一次儲存的狀態碼與內容。
 * 3. 新 key → 執行操作，並在同一個交易結束前存下回應。
 * 操作失敗（丟出錯誤）時整個交易回滾，key 也不會留下，可以安全重試。
 *
 * @param {import('express').Request} req
 * @param {(db: import('pg').PoolClient) => Promise<{status: number, body: any}>} fn
 */
export async function runIdempotent(req, fn) {
  const key = req.get('idempotency-key');
  if (key !== undefined && (key.length < 1 || key.length > 200)) {
    throw validationError({ 'Idempotency-Key': 'Idempotency-Key 長度須為 1–200 字' });
  }
  const path = req.baseUrl + req.path;

  return withTx(async (db) => {
    if (key) {
      const ins = await db.query(
        `INSERT INTO idempotency_keys (user_id, key, method, path) VALUES ($1, $2, $3, $4)
         ON CONFLICT (user_id, key) DO NOTHING`,
        [req.user.id, key, req.method, path],
      );
      if (ins.rowCount === 0) {
        const { rows } = await db.query(
          'SELECT method, path, status_code, response FROM idempotency_keys WHERE user_id = $1 AND key = $2',
          [req.user.id, key],
        );
        const saved = rows[0];
        if (saved.method !== req.method || saved.path !== path) {
          throw new HttpError(409, 'idempotency_key_reused', '這個 Idempotency-Key 已用在其他操作');
        }
        return { status: saved.status_code, body: saved.response };
      }
    }
    const result = await fn(db);
    if (key) {
      await db.query('UPDATE idempotency_keys SET status_code = $3, response = $4 WHERE user_id = $1 AND key = $2', [
        req.user.id,
        key,
        result.status,
        JSON.stringify(result.body),
      ]);
    }
    return result;
  });
}
