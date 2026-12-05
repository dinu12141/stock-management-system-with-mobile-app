CREATE TABLE IF NOT EXISTS stock_categories (
  id text PRIMARY KEY,
  name text NOT NULL UNIQUE
);

INSERT INTO stock_categories (id, name)
SELECT DISTINCT
  'cat-' || substr(md5(trim(category)), 1, 10),
  trim(category)
FROM warehouse_products
WHERE category IS NOT NULL AND trim(category) <> ''
ON CONFLICT (name) DO NOTHING;

DELETE FROM field_stock_locations l
WHERE l.id LIKE 'van-%'
  AND NOT EXISTS (SELECT 1 FROM accounts a WHERE a.stock_location_id = l.id)
  AND NOT EXISTS (SELECT 1 FROM field_stock_balances b WHERE b.location_id = l.id)
  AND NOT EXISTS (SELECT 1 FROM stock_postings p WHERE p.location_id = l.id)
  AND NOT EXISTS (SELECT 1 FROM invoices i WHERE i.location_id = l.id);
