# 鮮管家 智慧冰箱 — 後端 API

Node.js 24（Express 5、ESM）＋ PostgreSQL 17，以 Docker Compose 部署。
API 規格以 [`../docs/API.md`](../docs/API.md) 為準（Base URL：`http://<host>:3000/api`）。

## 快速啟動

```bash
cd server
cp .env.example .env        # 視需要修改（第一次啟動前改好資料庫密碼）
docker compose up -d --build
curl http://localhost:3000/api/health      # → {"ok":true}
```

啟動時會自動套用 `schema.sql`（建立資料表）與 `seed.sql`（藥品、疾病、食物群組、藥食規則、食譜），兩者都可以重複執行。

### 服務

| 服務 | 說明 | 對外埠號 |
|---|---|---|
| `db` | PostgreSQL 17（資料存在具名 volume `dbdata`） | 只綁定 `127.0.0.1:5544`，不對外開放 |
| `api` | 本專案的 Express API | `3000`（`API_BIND` 可改綁定位址） |
| `barcode` | 組員撰寫的全聯小時達條碼服務（`barcode/server.mjs`，原封不動） | 不開放，只在 compose 內部網路（`http://barcode:8790`） |
| `caddy` | 選用的 TLS 反向代理（profile `tls`） | `80`、`443` |

## 示範資料

```bash
docker compose exec api npm run seed:demo
```

建立示範家庭「家用冰箱」：帳號 `grandma`（奶奶，owner）、`daughter`（女兒）、`grandson`（孫子），密碼都是 `demo1234`。
內容包含：2 天後到期的豆腐（紅燈）、4 天後到期的鮮乳（黃燈）、8 天後到期的雞蛋（綠燈）、已過期的優格、沒有到期日的地瓜、菠菜、冷凍魚片、兩項採買清單、兩筆處理紀錄；奶奶的健康設定（Warfarin），並授權女兒查看。

可以重複執行；**重複執行會重設「家用冰箱」的食材、採買與紀錄**，讓到期日永遠相對於今天（台灣日期）。

## 環境變數

| 變數 | 說明 |
|---|---|
| `POSTGRES_USER` / `POSTGRES_PASSWORD` / `POSTGRES_DB` | 資料庫帳密（預設 `freshbutler` / `freshbutler_dev` / `freshbutler`）。密碼只在 volume 第一次建立時生效，之後要改需同步修改資料庫內的密碼。 |
| `DATABASE_URL` | API 連線字串；compose 會自動組好，自行執行 `npm start` 時才需要設定。 |
| `AI_API_KEY` | 拍照辨識用的 AI gateway 金鑰，只放在伺服器（`.env`）。未設定時 `POST /api/vision/recognize` 回 `503 vision_unavailable`。 |
| `AI_BASE_URL` | Anthropic Messages 相容的 gateway 位址（呼叫 `{AI_BASE_URL}/messages`），預設 `https://ai.whl.tw/antigravity/v1`。 |
| `AI_MODELS` | 依序嘗試的模型，逗號分隔，預設 `gemini-3-flash,gemini-2.5-flash`。每個模型只試一次，全部失敗回 `502 vision_upstream_error`。 |
| `PXGO_BARCODE_URL` | 條碼查詢來源，`{code}` 會換成條碼。預設 `http://barcode:8790/barcode/{code}`（compose 內部的條碼服務）。設成空字串則只查 Open Food Facts。 |
| `SHOP_NO` | 全聯門市代號，給 `barcode` 服務使用（預設 `025700`）。 |
| `API_BIND` | API 埠號綁定位址，預設 `0.0.0.0`（模擬器與區網手機可連）。正式環境搭配 caddy 時可改 `127.0.0.1`。 |
| `DOMAIN` | 選用：caddy 反向代理的網域。 |
| `TEST_DATABASE_URL` | 測試資料庫，預設 `postgres://freshbutler:freshbutler_dev@127.0.0.1:5544/freshbutler_test`。 |

## 條碼查詢

`GET /api/barcode/:code` 依序查詢：

1. **組員撰寫的全聯小時達條碼服務**（`barcode/server.mjs`，作者原始程式碼未修改）。compose 預設會啟動它，API 透過內部網路呼叫，不對主機開放埠號。
   - 公開網域 `https://pxmart-api.whl.tw` 目前 DNS 尚未生效；生效後可在 `.env` 改成
     `PXGO_BARCODE_URL=https://pxmart-api.whl.tw/barcode/{code}`，然後 `docker compose up -d`。
   - 自我檢查：`cd barcode && node server.mjs test`
2. **Open Food Facts**（`world.openfoodfacts.org`）。

全聯服務查無資料、逾時（5 秒）或出錯時都會改查 Open Food Facts；所有來源都出錯才回 `502 barcode_upstream_error`，所有來源都查無才回 `404 {found:false}`。一般條碼不含到期日，App 一律要求使用者確認。

## 從 Android 連線

| 情境 | Base URL |
|---|---|
| Android 模擬器（同一台電腦） | `http://10.0.2.2:3000/api` |
| 實體手機（與電腦同一個 Wi-Fi） | `http://<電腦的區網 IP>:3000/api`，例如 `http://192.168.1.23:3000/api` |
| 正式環境（caddy TLS） | `https://<DOMAIN>/api` |

- 查電腦 IP：Windows `ipconfig`、macOS `ipconfig getifaddr en0`、Linux `ip addr`。
- 手機連不到時，檢查電腦防火牆是否允許 3000 埠。
- 開發階段使用 HTTP，App 需允許明文流量（`network_security_config` 或 `usesCleartextTraffic`）；正式環境請走 HTTPS。
- App 可先呼叫 `GET /api/health`（不需登入）測試伺服器位址。

## 測試

測試使用 `node:test`，在同一個行程內啟動 API，連到 compose 的 `db` 容器上的獨立資料庫 `freshbutler_test`（不存在會自動建立，每個測試檔開始前清空使用者資料）。測試不會呼叫真正的 AI gateway 或外部條碼服務（都用本機假上游）。

```bash
cd server
npm install
docker compose up -d db
npm test
```

## 正式環境（TLS）

```bash
# .env 設定 DOMAIN=fridge.example.com、API_BIND=127.0.0.1
docker compose --profile tls up -d --build
```

Caddy 會自動申請並續期憑證，把 `https://<DOMAIN>` 轉給 `api:3000`。資料庫只綁定本機，不直接開放外網。

## 安全與隱私

- 密碼以 `crypto.scrypt`＋隨機 salt 雜湊；登入權杖為 32 bytes 亂數，資料庫只存 SHA-256 雜湊，30 天到期。
- 每個 `/households/:hid/*` 請求都在資料庫查成員表，被移除的成員立即失去存取權。
- 健康資料預設僅本人可讀；照護者需本人授權，且雙方必須同在某個家庭。
- 日誌只記錄方法、路徑、狀態碼與耗時，不記錄請求內容、權杖、照片或健康資料；照片不落地保存。
- 藥食規則為**示範資料**（rulesVersion `2026.11-demo`），不能取代醫師或藥師判斷。

## 專案結構

```
server/
├── docker-compose.yml   Dockerfile   Caddyfile   .env.example
├── schema.sql           資料表（CREATE TABLE IF NOT EXISTS）
├── seed.sql             藥品、疾病、食物群組、藥食規則、食譜（可重複執行的 upsert）
├── barcode/server.mjs   組員撰寫的全聯小時達條碼服務（原封不動）
├── scripts/seed-demo.js 示範家庭
├── src/                 API 原始碼（app.js 路由組裝、routes/ 各功能）
└── test/                node:test 測試
```
