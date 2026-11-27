// 健康資料共用邏輯：藥名對照、讀取權限、個人設定
import { query } from './db.js';

export const RULES_VERSION = '2026.11-demo';

const norm = (s) => String(s).trim().toLowerCase();

/** 讀取藥品表，回傳 lookup(name) → {name, ingredient} | null（比對藥名或別名，不分大小寫、去頭尾空白） */
export async function loadDrugLookup(db = { query }) {
  const { rows } = await db.query('SELECT name, ingredient, aliases FROM drugs');
  const map = new Map();
  for (const d of rows) {
    for (const n of [d.name, ...d.aliases]) map.set(norm(n), { name: d.name, ingredient: d.ingredient });
  }
  return (name) => map.get(norm(name)) ?? null;
}

/** 兩人是否同在某個家庭 */
export async function shareHousehold(db, a, b) {
  const { rowCount } = await db.query(
    `SELECT 1 FROM household_members x JOIN household_members y ON x.household_id = y.household_id
     WHERE x.user_id = $1 AND y.user_id = $2 LIMIT 1`,
    [a, b],
  );
  return rowCount > 0;
}

/** viewer 是否可讀寫 owner 的健康資料：本人，或 owner 已授權且兩人目前仍同在某個家庭 */
export async function canAccessHealth(db, viewerId, ownerId) {
  if (viewerId === ownerId) return true;
  const { rowCount } = await db.query('SELECT 1 FROM health_grants WHERE owner_id = $1 AND grantee_id = $2', [
    ownerId,
    viewerId,
  ]);
  return rowCount > 0 && (await shareHousehold(db, viewerId, ownerId));
}

/** 回傳 {userId, medications:[{name, ingredient, recognized}], conditions, updatedAt}；從未建檔 → updatedAt null */
export async function getHealthProfile(db, userId, lookup) {
  const { rows } = await db.query('SELECT medications, conditions, updated_at FROM health_profiles WHERE user_id = $1', [
    userId,
  ]);
  const row = rows[0];
  if (!row) return { userId, medications: [], conditions: [], updatedAt: null };
  lookup ??= await loadDrugLookup(db);
  return {
    userId,
    medications: row.medications.map((name) => {
      const hit = lookup(name);
      return { name, ingredient: hit?.ingredient ?? null, recognized: Boolean(hit) };
    }),
    conditions: row.conditions,
    updatedAt: row.updated_at,
  };
}
