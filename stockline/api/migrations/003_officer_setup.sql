CREATE TABLE sales_routes (
  id text PRIMARY KEY,
  name text NOT NULL UNIQUE
);

CREATE TABLE field_stock_locations (
  id text PRIMARY KEY,
  name text NOT NULL UNIQUE
);

ALTER TABLE accounts
  ALTER COLUMN password_hash DROP NOT NULL,
  ADD COLUMN work_email text,
  ADD COLUMN route_id text REFERENCES sales_routes(id),
  ADD COLUMN stock_location_id text UNIQUE REFERENCES field_stock_locations(id),
  ADD COLUMN disabled_at timestamptz;

CREATE TABLE officer_password_setup (
  token_hash text PRIMARY KEY,
  officer_id uuid UNIQUE NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
  expires_at timestamptz NOT NULL
);
