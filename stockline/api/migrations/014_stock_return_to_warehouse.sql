ALTER TABLE stock_postings DROP CONSTRAINT IF EXISTS stock_postings_kind_check;
ALTER TABLE stock_postings ADD CONSTRAINT stock_postings_kind_check
  CHECK (kind IN ('opening', 'addition', 'transfer', 'return_to_warehouse'));
