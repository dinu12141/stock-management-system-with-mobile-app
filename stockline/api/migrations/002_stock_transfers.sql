CREATE TABLE warehouse_products (
  sku text PRIMARY KEY,
  name text NOT NULL,
  pack_size integer NOT NULL CHECK (pack_size > 0),
  available integer NOT NULL CHECK (available >= 0)
);

CREATE TABLE stock_transfers (
  id uuid PRIMARY KEY,
  officer_id uuid NOT NULL REFERENCES accounts(id),
  admin_id uuid NOT NULL REFERENCES accounts(id),
  sku text NOT NULL REFERENCES warehouse_products(sku),
  quantity integer NOT NULL CHECK (quantity > 0),
  note text NOT NULL,
  posted_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX stock_transfers_officer_sku ON stock_transfers(officer_id, sku);
