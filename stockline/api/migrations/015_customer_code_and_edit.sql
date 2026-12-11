ALTER TABLE customers
  ADD COLUMN IF NOT EXISTS customer_code text NOT NULL DEFAULT '';
