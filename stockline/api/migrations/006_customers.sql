CREATE TABLE customers (
  id uuid PRIMARY KEY,
  officer_id uuid NOT NULL REFERENCES accounts(id),
  shop_name text NOT NULL,
  owner_name text NOT NULL,
  area text NOT NULL,
  phone text NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX customers_officer_id ON customers(officer_id);
