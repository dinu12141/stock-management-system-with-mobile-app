CREATE TABLE IF NOT EXISTS company_settings (
  id integer PRIMARY KEY CHECK (id = 1),
  company_name text NOT NULL DEFAULT 'COSMO STOCK MANAGEMENT',
  address text NOT NULL DEFAULT '',
  phone text NOT NULL DEFAULT ''
);

INSERT INTO company_settings (id, company_name, address, phone)
VALUES (1, 'COSMO STOCK MANAGEMENT', '', '')
ON CONFLICT (id) DO NOTHING;
