// 資料列 → API 物件（camelCase），以及共用的查詢片段

const ref = (id, displayName) => (id == null ? null : { id, displayName });

// ---- Food ----
/** source 可以是資料表名稱或 CTE 名稱；一律以別名 f 取用 */
export const foodSelect = (source = 'foods') => `
  SELECT f.*, cu.display_name AS created_by_name, uu.display_name AS updated_by_name
  FROM ${source} f
  LEFT JOIN users cu ON cu.id = f.created_by
  LEFT JOIN users uu ON uu.id = f.updated_by`;

export const foodOut = (r) => ({
  id: r.id,
  householdId: r.household_id,
  name: r.name,
  quantity: r.quantity,
  unit: r.unit,
  location: r.location,
  purchaseDate: r.purchase_date,
  expiryDate: r.expiry_date,
  note: r.note,
  barcode: r.barcode,
  status: r.status,
  version: r.version,
  createdBy: ref(r.created_by, r.created_by_name),
  updatedBy: ref(r.updated_by, r.updated_by_name),
  createdAt: r.created_at,
  updatedAt: r.updated_at,
});

export async function loadFood(db, householdId, foodId, { forUpdate = false } = {}) {
  const { rows } = await db.query(
    `${foodSelect()} WHERE f.id = $1 AND f.household_id = $2${forUpdate ? ' FOR UPDATE OF f' : ''}`,
    [foodId, householdId],
  );
  return rows[0] ?? null;
}

// ---- HistoryRecord ----
export const historySelect = (source = 'history_records') => `
  SELECT h.*, a.display_name AS actor_name
  FROM ${source} h
  LEFT JOIN users a ON a.id = h.actor_id`;

export const historyOut = (r) => ({
  id: r.id,
  householdId: r.household_id,
  foodId: r.food_id,
  foodName: r.food_name,
  unit: r.unit,
  location: r.location,
  action: r.action,
  quantity: r.quantity,
  actor: ref(r.actor_id, r.actor_name),
  createdAt: r.created_at,
  foodVersionAfter: r.food_version_after,
});

// ---- ShoppingItem ----
export const shoppingSelect = (source = 'shopping_items') => `
  SELECT s.*, cu.display_name AS created_by_name, pu.display_name AS purchased_by_name
  FROM ${source} s
  LEFT JOIN users cu ON cu.id = s.created_by
  LEFT JOIN users pu ON pu.id = s.purchased_by`;

export const shoppingOut = (r) => ({
  id: r.id,
  householdId: r.household_id,
  name: r.name,
  quantity: r.quantity,
  unit: r.unit,
  note: r.note,
  source: r.source,
  status: r.status,
  purchasedBy: ref(r.purchased_by, r.purchased_by_name),
  purchasedAt: r.purchased_at,
  stockedFoodId: r.stocked_food_id,
  version: r.version,
  createdBy: ref(r.created_by, r.created_by_name),
  createdAt: r.created_at,
  updatedAt: r.updated_at,
});

export async function loadShopping(db, householdId, itemId, { forUpdate = false } = {}) {
  const { rows } = await db.query(
    `${shoppingSelect()} WHERE s.id = $1 AND s.household_id = $2${forUpdate ? ' FOR UPDATE OF s' : ''}`,
    [itemId, householdId],
  );
  return rows[0] ?? null;
}

/** 名稱正規化：去除所有空白、轉小寫（NFKC 讓全形英數與半形視為相同） */
export const normalizeName = (name) => name.normalize('NFKC').replace(/\s+/gu, '').toLowerCase();

// ---- Member / User ----
export const userOut = (r) => ({ id: r.id, username: r.username, displayName: r.display_name });

export async function listMembers(db, householdId) {
  const { rows } = await db.query(
    `SELECT m.user_id, u.display_name, m.role, m.joined_at
     FROM household_members m JOIN users u ON u.id = m.user_id
     WHERE m.household_id = $1
     ORDER BY (m.role = 'owner') DESC, m.joined_at, m.user_id`,
    [householdId],
  );
  return rows.map((r) => ({ userId: r.user_id, displayName: r.display_name, role: r.role, joinedAt: r.joined_at }));
}

export const householdOut = (r) => ({ id: r.id, name: r.name, createdAt: r.created_at });

export const inviteOut = (r) => ({
  id: r.id,
  code: r.code,
  expiresAt: r.expires_at,
  maxUses: r.max_uses,
  uses: r.uses,
  revoked: r.revoked,
});
