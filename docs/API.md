# 鮮管家 API 資料契約 v1

Android App ⇄ 後端（Node.js / Express / PostgreSQL，Docker Compose 部署）。
本文件是前後端共同遵守的契約；修改欄位前先改這份文件。

## 通則

- Base URL：`http://<host>:3000/api`（正式環境經反向代理走 HTTPS）。
- 格式：JSON，UTF-8。欄位名稱一律 camelCase。
- 驗證：除 `/auth/register`、`/auth/login`、`/health` 外，全部需要 `Authorization: Bearer <token>`。缺少或失效 → `401 {"error":"unauthorized"}`。
- 日期：純日期 `YYYY-MM-DD`（到期日、購買日）；時間戳記 ISO-8601 UTC（`2026-11-27T08:00:00.000Z`）。
- ID：整數。
- 錯誤格式：`{"error":"<code>","message":"<給使用者看的中文訊息>", ...額外欄位}`。
  - `400 validation_error` 會附 `fields: {欄位: 訊息}`。
  - `403 not_member`：不是該家庭成員（每個 `/households/:hid/*` 請求都在後端查成員表，不相信手機傳來的 householdId）。
  - `404 not_found`、`409 version_conflict`（附 `current`：伺服器上最新的那筆資料）。
- 樂觀鎖：可修改的資料都有 `version`（整數，每次修改 +1）。PATCH / DELETE / 處理動作都必須帶目前的 `version`，不符就回 `409 version_conflict`，不會覆蓋別人的修改。
- 冪等：會新增資料的 POST（新增食材、處理食材、新增採買、一鍵入庫）接受 `Idempotency-Key: <uuid>` 標頭。同一使用者用同一個 key 重送，後端直接回傳第一次的結果（同樣的狀態碼與內容），不會重複新增或重複扣除。
- 日誌不得寫入密碼、權杖、照片內容或健康資料。

## 共用物件

```jsonc
// User
{ "id": 1, "username": "grandma", "displayName": "奶奶" }

// Food（食材批次）
{
  "id": 10, "householdId": 1,
  "name": "鮮乳", "quantity": 1, "unit": "瓶",
  "location": "COLD",            // COLD 冷藏 | FROZEN 冷凍 | ROOM 常溫
  "purchaseDate": "2026-11-20",  // 可為 null
  "expiryDate": "2026-11-29",    // 可為 null（App 顯示「期限待確認」）
  "note": "", "barcode": null,
  "status": "IN_STOCK",          // IN_STOCK | CLOSED（已全部處理）
  "version": 3,
  "createdBy": { "id": 2, "displayName": "孫子" },
  "updatedBy": { "id": 2, "displayName": "孫子" },
  "createdAt": "...", "updatedAt": "..."
}

// HistoryRecord（處理紀錄）
{
  "id": 5, "householdId": 1, "foodId": 10,
  "foodName": "雞蛋", "unit": "顆", "location": "COLD",
  "action": "CONSUMED",          // CONSUMED 已食用 | DISCARDED 已丟棄
  "quantity": 2,
  "actor": { "id": 1, "displayName": "奶奶" },
  "createdAt": "...",
  "foodVersionAfter": 4          // 這次處理後食材的 version，復原時用來判斷之後有沒有被改過
}

// ShoppingItem（採買項目）
{
  "id": 7, "householdId": 1,
  "name": "雞蛋", "quantity": 1, "unit": "盒", "note": "",
  "source": "MANUAL",            // MANUAL | RESTOCK（吃完補貨）| RECIPE（食譜缺料）| HISTORY（紀錄再買）
  "status": "PENDING",           // PENDING 未購買 | PURCHASED 已購買未入庫 | STOCKED 已入庫
  "purchasedBy": null, "purchasedAt": null,
  "stockedFoodId": null,
  "version": 1,
  "createdBy": { "id": 2, "displayName": "女兒" },
  "createdAt": "...", "updatedAt": "..."
}

// Member
{ "userId": 1, "displayName": "奶奶", "role": "owner", "joinedAt": "..." }  // role: owner | member
```

## 1. 帳號

| 方法 | 路徑 | 內容 | 回應 |
|---|---|---|---|
| GET | `/health` | — | `{"ok":true}`（不需登入，App 用來測試伺服器位址） |
| POST | `/auth/register` | `{username, password, displayName}` | `201 {token, user}`；`409 username_taken` |
| POST | `/auth/login` | `{username, password}` | `200 {token, user}`；`401 invalid_credentials` |
| POST | `/auth/logout` | — | `204`（權杖作廢） |
| GET | `/me` | — | `{user, households:[{id, name, role}]}` |

- username：3–32 字元 `[A-Za-z0-9_]`；password ≥ 6；displayName 1–20 字。
- 權杖 30 天到期，資料庫只存雜湊。

## 2. 家庭與邀請碼

| 方法 | 路徑 | 內容 | 回應 |
|---|---|---|---|
| POST | `/households` | `{name}` | `201 {household:{id,name,createdAt}, role:"owner"}` |
| GET | `/households/:hid` | — | `{id, name, members:[Member]}` |
| PATCH | `/households/:hid` | `{name}` | `{id, name}`（限 owner） |
| POST | `/households/:hid/invites` | `{expiresInHours?:1–168 預設24, maxUses?:1–20 預設5}` | `201 {invite}`（限 owner） |
| GET | `/households/:hid/invites` | — | `{items:[invite]}`（限 owner） |
| DELETE | `/households/:hid/invites/:inviteId` | — | `204` 撤銷（限 owner） |
| POST | `/households/join` | `{code}` | `200 {household, role:"member"}` |
| DELETE | `/households/:hid/members/:userId` | — | `204` |

- invite：`{id, code, expiresAt, maxUses, uses, revoked}`；code 為 8 碼大寫英數（排除 0/O/1/I）。
- 加入錯誤：`404 invite_invalid`、`410 invite_expired`、`410 invite_revoked`、`410 invite_used_up`、`409 already_member`。
- 移除成員：owner 可移除他人；任何成員可移除自己（退出）；owner 不可移除自己（`409 owner_cannot_leave`）。被移除後該使用者對這個家庭的任何請求都回 `403 not_member`。
- 非 owner 呼叫限 owner 的 API → `403 owner_only`。

## 3. 同步

`GET /households/:hid/sync` →

```jsonc
{
  "household": {"id":1, "name":"家用冰箱"},
  "members": [Member],
  "foods": [Food],              // 只含 IN_STOCK
  "shopping": [ShoppingItem],   // PENDING + PURCHASED，加上 7 天內 STOCKED 的
  "history": [HistoryRecord],   // 新到舊，最多 200 筆
  "serverTime": "..."
}
```

App 啟動、下拉重新整理與背景排程都呼叫這支，整份覆蓋本機 Room 快取。

## 4. 食材

| 方法 | 路徑 | 內容 | 回應 |
|---|---|---|---|
| GET | `/households/:hid/foods` | — | `{items:[Food], serverTime}`（IN_STOCK） |
| POST | `/households/:hid/foods` | FoodInput（可帶 Idempotency-Key） | `201 {item}` |
| PATCH | `/households/:hid/foods/:id` | `{version, ...FoodInput 部分欄位}` | `{item}`；`409 version_conflict` |
| DELETE | `/households/:hid/foods/:id?version=N` | — | `204`；`409 version_conflict` |
| POST | `/households/:hid/foods/:id/dispose` | `{action, quantity, version}`（可帶 Idempotency-Key） | `{item, record}` |

- FoodInput：`{name, quantity, unit, location, purchaseDate?, expiryDate?, note?, barcode?}`
  - name 1–50 字；quantity > 0 且 ≤ 99999（可小數）；unit 1–10 字；location 為列舉；日期須為合法 `YYYY-MM-DD`；note ≤ 200 字。
- DELETE 是「直接刪除尚未處理的資料」（例如輸入錯誤），不產生處理紀錄、不算進浪費率。
- dispose：
  - `action`：`CONSUMED` | `DISCARDED`；`quantity` > 0 且 ≤ 目前數量，否則 `400 validation_error`。
  - 部分處理：扣除數量，食材留在庫存；數量歸零則 `status` 變 `CLOSED`。
  - 每次都產生一筆 HistoryRecord（記錄操作者、數量、時間）。
  - 食材已 CLOSED → `409 already_closed`。

## 5. 處理紀錄與浪費統計

| 方法 | 路徑 | 內容 | 回應 |
|---|---|---|---|
| GET | `/households/:hid/history` | — | `{items:[HistoryRecord]}` 新到舊 |
| POST | `/households/:hid/history/:rid/restore` | `{confirm?: boolean}` | `{item: Food}` |
| DELETE | `/households/:hid/history/:rid` | — | `204` 永久刪除 |
| GET | `/households/:hid/stats/waste` | — | `{consumed, discarded, total, wasteRate, basis:"count"}` |

- 復原：把紀錄的數量加回原食材、狀態改回 IN_STOCK、version +1，並刪除該筆紀錄（統計自動重算）。若食材目前的 version ≠ `foodVersionAfter`（處理之後又被改過）且沒帶 `confirm:true` → `409 restore_needs_confirm`（附 `current`），App 讓使用者確認後帶 `confirm:true` 重送。
- 浪費率 = 已丟棄筆數 ÷ 全部處理紀錄筆數（筆數口徑，不把瓶、顆、公斤相加）。`total` 為 0 時 `wasteRate` 為 `null`，App 顯示「尚無處理紀錄」。

## 6. 採買清單

| 方法 | 路徑 | 內容 | 回應 |
|---|---|---|---|
| GET | `/households/:hid/shopping` | — | `{items:[ShoppingItem], serverTime}` |
| POST | `/households/:hid/shopping` | `{name, quantity?=1, unit?="個", note?, source?="MANUAL"}`（可帶 Idempotency-Key） | 新增 `201 {item, duplicate:false}`；重複 `200 {item:既有項目, duplicate:true}` |
| PATCH | `/households/:hid/shopping/:id` | `{version, name?, quantity?, unit?, note?, status?: "PENDING"\|"PURCHASED"}` | `{item}`；`409 version_conflict` |
| DELETE | `/households/:hid/shopping/:id` | — | `204` |
| POST | `/households/:hid/shopping/:id/stock-in` | FoodInput（可帶 Idempotency-Key） | `{item: ShoppingItem(STOCKED), food: Food}` |

- 重複判斷：同家庭中狀態為 PENDING 或 PURCHASED、名稱正規化後（去空白、轉小寫）相同的項目。
- 勾選已購買（PATCH status=PURCHASED）只改採買狀態，不會新增庫存。
- 一鍵入庫：在同一個交易裡新增食材並把採買項目改為 STOCKED、記錄 `stockedFoodId`。項目已是 STOCKED 時，直接回傳既有的連結食材，不會再新增一份（即使沒帶 Idempotency-Key）。
- PATCH 不能把狀態設成 STOCKED（`400 validation_error`）。

## 7. 食譜

`GET /recipes` → `{items:[Recipe]}`

```jsonc
{
  "id": 1, "title": "鮮奶滑嫩蒸蛋", "description": "...", "category": "蛋類料理",
  "minutes": 20,
  "ingredients": [{"name":"雞蛋", "amount":"2顆", "keywords":["雞蛋","蛋"], "optional": false}],
  "steps": ["..."],
  "tags": [{"label":"軟質易咀嚼", "basis":"蛋液加鮮乳蒸製，質地軟嫩，不需用力咀嚼"}]
}
```

- `tags` 只在有對應食材或營養依據時才列出，`basis` 必填；描述食譜特性，不代表適合每位慢性病患者。
- 推薦排序在 App 端計算（離線也能用）：排除已過期食材 → 依可消耗的紅燈/黃燈食材數、缺少材料數排序。

## 8. 個人健康設定（預設僅本人可見）

| 方法 | 路徑 | 內容 | 回應 |
|---|---|---|---|
| GET | `/health/catalog` | — | `{drugs:[{name, ingredient, aliases}], conditions:[{code, label}], rulesVersion}` |
| GET | `/me/health` | — | HealthProfile |
| PUT | `/me/health` | `{medications:[string], conditions:[code]}` | HealthProfile |
| GET | `/users/:uid/health` | — | HealthProfile；本人或已獲授權者才可讀，否則 `403 health_not_authorized` |
| PUT | `/users/:uid/health` | 同 `/me/health` | 已獲授權的照護者可代為建檔 |
| GET | `/me/health/grants` | — | `{granted:[{userId, displayName}], receivedFrom:[{userId, displayName}]}` |
| POST | `/me/health/grants` | `{userId}` | `201`；對方須與我同在某個家庭，否則 `403 not_same_household` |
| DELETE | `/me/health/grants/:userId` | — | `204` 撤銷授權 |

```jsonc
// HealthProfile
{
  "userId": 1,
  "medications": [
    {"name": "Warfarin", "ingredient": "warfarin", "recognized": true},
    {"name": "某某藥", "ingredient": null, "recognized": false}
  ],
  "conditions": ["CKD"],
  "updatedAt": "..."          // 從未建檔時 GET 回傳 medications:[]、conditions:[]、updatedAt:null
}
```

- 加入家庭不會取得其他成員的健康資料；照護者必須由本人授權。
- 藥名比對採「具體藥名 → 有效成分」，不接受「降血壓藥」這類類別名稱（會被標成 recognized:false）。

## 9. 藥食安全檢查

`POST /households/:hid/safety/check`

```jsonc
// Request
{ "foods": ["菠菜", "雞蛋"], "dinerIds": [1, 3] }   // dinerIds 預設為 [自己]；每位都必須是該家庭成員

// Response
{
  "rulesVersion": "2026.11-demo",
  "checkedAt": "...",
  "notice": "未命中規則僅代表本資料庫未發現，不代表完全沒有風險。本資料為示範規則，不能取代醫師或藥師判斷。",
  "diners": [
    {
      "userId": 1, "displayName": "奶奶",
      "authorized": true,                  // 本人或已獲授權才看得到細節
      "profileStatus": "OK",               // OK | MISSING（未建檔）| HAS_UNRECOGNIZED（有無法辨識的藥）
      "restrictedCount": 0,                // 未授權時，命中但不能顯示細節的數量
      "warnings": [{
        "ruleId": "warfarin-vitk",
        "level": "INTERACTION",            // INTERACTION 經確認交互作用 | CONSULT 需諮詢藥師 | DISEASE 疾病飲食限制
        "title": "Warfarin 與維生素 K",
        "food": "菠菜",
        "trigger": "Warfarin",             // 觸發的藥名或疾病名稱
        "description": "...", "advice": "...", "appliesTo": "...",
        "source": "NHS – Warfarin", "sourceUrl": "https://www.nhs.uk/medicines/warfarin/",
        "version": "1", "updatedAt": "2026-11-20"
      }]
    }
  ]
}
```

- `profileStatus` 不是 OK 時，App 顯示「資料不足，請洽詢醫師或藥師」；任何情況都不得顯示「保證安全」。
- 未授權的用餐者：`warnings` 為空陣列，`restrictedCount` 為命中數，App 顯示「此用餐者的健康設定需留意，細節僅本人與授權照護者可見」，並把該食譜排到後面。

## 10. 條碼與 AI 拍照辨識

| 方法 | 路徑 | 內容 | 回應 |
|---|---|---|---|
| GET | `/barcode/:code` | code 為 8–14 位數字 | `200 {found:true, name, spec, brand, source, category?, image?}` 或 `404 {found:false}`；上游失敗 `502 barcode_upstream_error` |
| POST | `/vision/recognize` | `{imageBase64, mediaType:"image/jpeg"\|"image/png"}`，解碼後 ≤ 5 MB | `{candidates:[{name, quantity, unit, expiryText, confidence}], uncertain, note}` |

- 條碼優先呼叫組員撰寫的全聯小時達 barcode search API（環境變數 `PXGO_BARCODE_URL`，`{code}` 為條碼位置）；未設定、查無資料或呼叫失敗時改查 Open Food Facts。所有來源都失敗才回 502；所有來源都查無才回 404。一般條碼不含批次到期日，App 一律要求使用者確認包裝日期。
- `source`：`pxgo` | `openfoodfacts`。`spec`、`brand` 可能為 null。選填欄位 `category`（商品分類）、`image`（商品圖片網址）目前只有 `pxgo` 來源會提供，其他來源為 null。
- 拍照辨識由後端代理呼叫 Anthropic Messages 相容的 AI gateway（`AI_BASE_URL`，預設 `https://ai.whl.tw/antigravity/v1`；模型 `AI_MODELS`，預設 `gemini-3-flash,gemini-2.5-flash`，可用逗號列多個依序嘗試）。金鑰只放伺服器環境變數 `AI_API_KEY`，不寫進 APK。未設定金鑰 → `503 vision_unavailable`；所有模型都失敗 → `502 vision_upstream_error`。圖片不落地保存、不寫入日誌。`confidence` 為 `high|medium|low`；`uncertain:true` 時 App 必須讓使用者手動確認，不得自動入庫。
