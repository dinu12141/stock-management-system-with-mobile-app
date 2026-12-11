ALTER TABLE customers ADD COLUMN IF NOT EXISTS route_name text NOT NULL DEFAULT '';
UPDATE customers SET route_name = 'Nakkala - Badalkumbura' WHERE route_name = '';
