-- GAME CHARGE PRO - PostgreSQL schema
-- Run: psql "$DATABASE_URL" -f schema.sql

CREATE TABLE IF NOT EXISTS users (
  id            SERIAL PRIMARY KEY,
  name          TEXT NOT NULL,
  email         TEXT NOT NULL UNIQUE,
  phone         TEXT,
  password_hash TEXT NOT NULL,
  role          TEXT NOT NULL DEFAULT 'user' CHECK (role IN ('user','super_admin')),
  is_banned     BOOLEAN NOT NULL DEFAULT FALSE,
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS games (
  id            SERIAL PRIMARY KEY,
  name          TEXT NOT NULL,
  slug          TEXT NOT NULL UNIQUE,
  currency_name TEXT NOT NULL,            -- Diamonds, UC, Robux ...
  image_url     TEXT,
  id_label      TEXT NOT NULL DEFAULT 'Player ID',
  is_active     BOOLEAN NOT NULL DEFAULT TRUE,
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS packages (
  id            SERIAL PRIMARY KEY,
  game_id       INT NOT NULL REFERENCES games(id) ON DELETE CASCADE,
  title         TEXT NOT NULL,
  amount        INT NOT NULL CHECK (amount > 0),
  price_dzd     NUMERIC(12,2) NOT NULL CHECK (price_dzd >= 0),   -- selling price
  cost_dzd      NUMERIC(12,2) NOT NULL CHECK (cost_dzd >= 0),    -- supplier cost
  old_price_dzd NUMERIC(12,2),                                   -- for discounts
  is_offer      BOOLEAN NOT NULL DEFAULT FALSE,
  is_active     BOOLEAN NOT NULL DEFAULT TRUE,
  created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS payment_methods (
  id         SERIAL PRIMARY KEY,
  type       TEXT NOT NULL,               -- baridimob | ccp | card | other
  name       TEXT NOT NULL,
  details    TEXT NOT NULL,               -- account number / RIP / instructions
  is_active  BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS orders (
  id                SERIAL PRIMARY KEY,
  order_no          TEXT NOT NULL UNIQUE,
  user_id           INT NOT NULL REFERENCES users(id),
  game_id           INT NOT NULL REFERENCES games(id),
  package_id        INT NOT NULL REFERENCES packages(id),
  player_id         TEXT NOT NULL,
  -- snapshots so later price edits never change past orders
  game_name         TEXT NOT NULL,
  package_title     TEXT NOT NULL,
  price_dzd         NUMERIC(12,2) NOT NULL,
  cost_dzd          NUMERIC(12,2) NOT NULL,
  payment_method_id INT REFERENCES payment_methods(id),
  status            TEXT NOT NULL DEFAULT 'pending_payment' CHECK (status IN
                    ('pending_payment','payment_review','paid','processing','completed','rejected','cancelled')),
  admin_note        TEXT,
  created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX IF NOT EXISTS orders_user_idx   ON orders(user_id);
CREATE INDEX IF NOT EXISTS orders_status_idx ON orders(status);

CREATE TABLE IF NOT EXISTS payment_proofs (
  id          SERIAL PRIMARY KEY,
  order_id    INT NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
  file_name   TEXT NOT NULL,
  uploaded_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS notifications (
  id         SERIAL PRIMARY KEY,
  user_id    INT REFERENCES users(id) ON DELETE CASCADE,  -- NULL = broadcast to all
  title      TEXT NOT NULL,
  body       TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS support_messages (
  id         SERIAL PRIMARY KEY,
  user_id    INT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
  message    TEXT NOT NULL,
  reply      TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  replied_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS settings (
  key   TEXT PRIMARY KEY,
  value TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS audit_log (
  id         SERIAL PRIMARY KEY,
  admin_id   INT NOT NULL REFERENCES users(id),
  action     TEXT NOT NULL,
  entity     TEXT,
  entity_id  TEXT,
  details    JSONB,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
