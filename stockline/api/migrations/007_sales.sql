ALTER TABLE warehouse_products ADD COLUMN price_cents integer CHECK (price_cents > 0);
ALTER TABLE field_stock_balances ADD COLUMN damaged bigint NOT NULL DEFAULT 0 CHECK (damaged >= 0);

CREATE TABLE invoices (
  id uuid PRIMARY KEY,
  number bigint GENERATED ALWAYS AS IDENTITY UNIQUE,
  officer_id uuid NOT NULL REFERENCES accounts(id),
  customer_id uuid NOT NULL REFERENCES customers(id),
  location_id text NOT NULL REFERENCES field_stock_locations(id),
  route text NOT NULL,
  shop text NOT NULL,
  area text NOT NULL,
  salesperson text NOT NULL,
  method text NOT NULL CHECK (method IN ('cash','credit')),
  total bigint NOT NULL CHECK (total > 0),
  request jsonb NOT NULL,
  posted_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE invoice_lines (
  invoice_id uuid NOT NULL REFERENCES invoices(id),
  sku text NOT NULL REFERENCES warehouse_products(sku),
  name text NOT NULL,
  quantity integer NOT NULL CHECK (quantity > 0),
  legacy_units integer NOT NULL DEFAULT 0 CHECK (legacy_units BETWEEN 0 AND quantity),
  price_cents integer NOT NULL CHECK (price_cents > 0),
  PRIMARY KEY (invoice_id, sku)
);

CREATE TABLE invoice_payments (
  id uuid PRIMARY KEY,
  invoice_id uuid NOT NULL REFERENCES invoices(id),
  actor_id uuid NOT NULL REFERENCES accounts(id),
  amount bigint NOT NULL CHECK (amount > 0),
  method text NOT NULL CHECK (method IN ('cash','bank')),
  initial boolean NOT NULL,
  posted_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE sale_returns (
  id uuid PRIMARY KEY,
  invoice_id uuid NOT NULL REFERENCES invoices(id),
  actor_id uuid NOT NULL REFERENCES accounts(id),
  amount bigint NOT NULL CHECK (amount > 0),
  refund bigint NOT NULL CHECK (refund >= 0 AND refund <= amount),
  note text NOT NULL,
  request jsonb NOT NULL,
  posted_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE sale_return_lines (
  return_id uuid NOT NULL REFERENCES sale_returns(id),
  sku text NOT NULL REFERENCES warehouse_products(sku),
  quantity integer NOT NULL CHECK (quantity > 0),
  condition text NOT NULL CHECK (condition IN ('sellable','damaged')),
  PRIMARY KEY (return_id, sku)
);

CREATE INDEX invoices_posted ON invoices(posted_at);
CREATE INDEX invoices_officer ON invoices(officer_id);
CREATE INDEX payments_invoice ON invoice_payments(invoice_id);
CREATE INDEX returns_invoice ON sale_returns(invoice_id);

CREATE VIEW invoice_summary AS
SELECT i.*,
  COALESCE(p.received, 0)::bigint AS received,
  COALESCE(p.initial, 0)::bigint AS down_payment,
  COALESCE(r.returned, 0)::bigint AS returned,
  COALESCE(r.refunded, 0)::bigint AS refunded,
  (i.total - COALESCE(p.received, 0) - COALESCE(r.returned, 0) + COALESCE(r.refunded, 0))::bigint AS outstanding
FROM invoices i
LEFT JOIN LATERAL (
  SELECT sum(amount) AS received, sum(amount) FILTER (WHERE initial) AS initial
  FROM invoice_payments WHERE invoice_id = i.id
) p ON true
LEFT JOIN LATERAL (
  SELECT sum(amount) AS returned, sum(refund) AS refunded FROM sale_returns WHERE invoice_id = i.id
) r ON true;
