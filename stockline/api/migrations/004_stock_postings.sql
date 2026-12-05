ALTER TABLE warehouse_products
  ADD COLUMN barcode text UNIQUE,
  ADD COLUMN category text;

CREATE TABLE field_stock_balances (
  location_id text NOT NULL REFERENCES field_stock_locations(id),
  sku text NOT NULL REFERENCES warehouse_products(sku),
  available bigint NOT NULL CHECK (available >= 0),
  PRIMARY KEY (location_id, sku)
);

CREATE TABLE stock_postings (
  id uuid PRIMARY KEY,
  admin_id uuid NOT NULL REFERENCES accounts(id),
  location_id text REFERENCES field_stock_locations(id),
  officer_id uuid REFERENCES accounts(id),
  kind text NOT NULL CHECK (kind IN ('opening', 'addition', 'transfer')),
  note text NOT NULL,
  request jsonb NOT NULL,
  posted_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE stock_posting_lines (
  posting_id uuid NOT NULL REFERENCES stock_postings(id),
  sku text NOT NULL REFERENCES warehouse_products(sku),
  units integer NOT NULL CHECK (units > 0),
  PRIMARY KEY (posting_id, sku)
);
