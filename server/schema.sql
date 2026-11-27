-- 鮮管家 資料庫結構（啟動時自動套用，可重複執行）

CREATE TABLE IF NOT EXISTS users (
  id            SERIAL PRIMARY KEY,
  username      TEXT NOT NULL,
  password_hash TEXT NOT NULL,
  display_name  TEXT NOT NULL,
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX IF NOT EXISTS users_username_lower_idx ON users (lower(username));

CREATE TABLE IF NOT EXISTS sessions (
  id          SERIAL PRIMARY KEY,
  user_id     INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  token_hash  TEXT NOT NULL UNIQUE,          -- sha256(token)，不存明文
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  expires_at  TIMESTAMPTZ NOT NULL
);
CREATE INDEX IF NOT EXISTS sessions_user_idx ON sessions (user_id);

CREATE TABLE IF NOT EXISTS households (
  id          SERIAL PRIMARY KEY,
  name        TEXT NOT NULL,
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS household_members (
  household_id INTEGER NOT NULL REFERENCES households(id) ON DELETE CASCADE,
  user_id      INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  role         TEXT NOT NULL CHECK (role IN ('owner', 'member')),
  joined_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (household_id, user_id)
);
CREATE INDEX IF NOT EXISTS household_members_user_idx ON household_members (user_id);

CREATE TABLE IF NOT EXISTS invites (
  id           SERIAL PRIMARY KEY,
  household_id INTEGER NOT NULL REFERENCES households(id) ON DELETE CASCADE,
  code         TEXT NOT NULL UNIQUE,
  created_by   INTEGER REFERENCES users(id) ON DELETE SET NULL,
  expires_at   TIMESTAMPTZ NOT NULL,
  max_uses     INTEGER NOT NULL CHECK (max_uses BETWEEN 1 AND 20),
  uses         INTEGER NOT NULL DEFAULT 0,
  revoked      BOOLEAN NOT NULL DEFAULT false,
  created_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS invites_household_idx ON invites (household_id);

-- 食材批次：同一商品不同到期日 = 不同列
CREATE TABLE IF NOT EXISTS foods (
  id            SERIAL PRIMARY KEY,
  household_id  INTEGER NOT NULL REFERENCES households(id) ON DELETE CASCADE,
  name          TEXT NOT NULL,
  quantity      NUMERIC NOT NULL CHECK (quantity >= 0),
  unit          TEXT NOT NULL,
  location      TEXT NOT NULL CHECK (location IN ('COLD', 'FROZEN', 'ROOM')),
  purchase_date DATE,
  expiry_date   DATE,
  note          TEXT NOT NULL DEFAULT '',
  barcode       TEXT,
  status        TEXT NOT NULL DEFAULT 'IN_STOCK' CHECK (status IN ('IN_STOCK', 'CLOSED')),
  version       INTEGER NOT NULL DEFAULT 1,
  created_by    INTEGER REFERENCES users(id) ON DELETE SET NULL,
  updated_by    INTEGER REFERENCES users(id) ON DELETE SET NULL,
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS foods_household_status_idx ON foods (household_id, status);

CREATE TABLE IF NOT EXISTS history_records (
  id                 SERIAL PRIMARY KEY,
  household_id       INTEGER NOT NULL REFERENCES households(id) ON DELETE CASCADE,
  food_id            INTEGER REFERENCES foods(id) ON DELETE SET NULL,
  food_name          TEXT NOT NULL,
  unit               TEXT NOT NULL,
  location           TEXT NOT NULL,
  action             TEXT NOT NULL CHECK (action IN ('CONSUMED', 'DISCARDED')),
  quantity           NUMERIC NOT NULL CHECK (quantity > 0),
  actor_id           INTEGER REFERENCES users(id) ON DELETE SET NULL,
  food_version_after INTEGER NOT NULL,
  created_at         TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS history_household_idx ON history_records (household_id, created_at DESC);

CREATE TABLE IF NOT EXISTS shopping_items (
  id              SERIAL PRIMARY KEY,
  household_id    INTEGER NOT NULL REFERENCES households(id) ON DELETE CASCADE,
  name            TEXT NOT NULL,
  name_norm       TEXT NOT NULL,             -- 去空白、轉小寫，用來判斷重複
  quantity        NUMERIC NOT NULL CHECK (quantity > 0),
  unit            TEXT NOT NULL,
  note            TEXT NOT NULL DEFAULT '',
  source          TEXT NOT NULL CHECK (source IN ('MANUAL', 'RESTOCK', 'RECIPE', 'HISTORY')),
  status          TEXT NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'PURCHASED', 'STOCKED')),
  purchased_by    INTEGER REFERENCES users(id) ON DELETE SET NULL,
  purchased_at    TIMESTAMPTZ,
  stocked_food_id INTEGER REFERENCES foods(id) ON DELETE SET NULL,
  version         INTEGER NOT NULL DEFAULT 1,
  created_by      INTEGER REFERENCES users(id) ON DELETE SET NULL,
  created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS shopping_household_idx ON shopping_items (household_id, status, name_norm);

CREATE TABLE IF NOT EXISTS recipes (
  id          SERIAL PRIMARY KEY,
  slug        TEXT NOT NULL UNIQUE,
  title       TEXT NOT NULL,
  description TEXT NOT NULL,
  category    TEXT NOT NULL,
  minutes     INTEGER NOT NULL,
  ingredients JSONB NOT NULL,
  steps       JSONB NOT NULL,
  tags        JSONB NOT NULL DEFAULT '[]'
);

-- 健康資料：預設只有本人可讀
CREATE TABLE IF NOT EXISTS health_profiles (
  user_id     INTEGER PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
  medications JSONB NOT NULL DEFAULT '[]',   -- 使用者輸入的藥名（字串陣列），讀取時再對照藥品表
  conditions  TEXT[] NOT NULL DEFAULT '{}',
  updated_by  INTEGER REFERENCES users(id) ON DELETE SET NULL,
  updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS health_grants (
  owner_id   INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,  -- 健康資料的主人
  grantee_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,  -- 被授權的照護者
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (owner_id, grantee_id),
  CHECK (owner_id <> grantee_id)
);
CREATE INDEX IF NOT EXISTS health_grants_grantee_idx ON health_grants (grantee_id);

CREATE TABLE IF NOT EXISTS drugs (
  name       TEXT PRIMARY KEY,
  ingredient TEXT NOT NULL,
  aliases    TEXT[] NOT NULL DEFAULT '{}'
);

CREATE TABLE IF NOT EXISTS conditions (
  code  TEXT PRIMARY KEY,
  label TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS food_groups (
  code     TEXT PRIMARY KEY,
  label    TEXT NOT NULL,
  keywords TEXT[] NOT NULL
);

CREATE TABLE IF NOT EXISTS safety_rules (
  id              TEXT PRIMARY KEY,
  drug_ingredient TEXT,
  condition_code  TEXT REFERENCES conditions(code),
  food_group      TEXT NOT NULL REFERENCES food_groups(code),
  level           TEXT NOT NULL CHECK (level IN ('INTERACTION', 'CONSULT', 'DISEASE')),
  title           TEXT NOT NULL,
  description     TEXT NOT NULL,
  advice          TEXT NOT NULL,
  applies_to      TEXT NOT NULL,
  source          TEXT NOT NULL,
  source_url      TEXT NOT NULL,
  version         TEXT NOT NULL,
  updated_at      DATE NOT NULL,
  demo            BOOLEAN NOT NULL DEFAULT true,
  CHECK (drug_ingredient IS NOT NULL OR condition_code IS NOT NULL)
);

-- 冪等：同一使用者同一個 key 只會執行一次
CREATE TABLE IF NOT EXISTS idempotency_keys (
  user_id     INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  key         TEXT NOT NULL,
  method      TEXT NOT NULL,
  path        TEXT NOT NULL,
  status_code INTEGER,
  response    JSON,                -- 保留第一次回應的原始內容
  created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
  PRIMARY KEY (user_id, key)
);
