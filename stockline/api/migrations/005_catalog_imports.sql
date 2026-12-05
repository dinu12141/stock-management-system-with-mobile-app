CREATE TABLE catalog_imports (
  id uuid PRIMARY KEY,
  admin_id uuid NOT NULL REFERENCES accounts(id),
  products jsonb NOT NULL,
  created_at timestamptz NOT NULL DEFAULT now(),
  applied_at timestamptz
);
