CREATE TABLE IF NOT EXISTS stock_units (
  id text PRIMARY KEY,
  name text NOT NULL UNIQUE
);

INSERT INTO stock_units (id, name) VALUES
  ('carton', 'Carton'),
  ('piece', 'Piece'),
  ('box', 'Box'),
  ('pack', 'Pack'),
  ('kg', 'Kg'),
  ('bottle', 'Bottle')
ON CONFLICT (id) DO NOTHING;

ALTER TABLE warehouse_products
  ADD COLUMN IF NOT EXISTS unit_name text NOT NULL DEFAULT 'Carton';
