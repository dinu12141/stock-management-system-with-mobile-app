-- Run this ONCE in Supabase SQL Editor AFTER the API has booted once and applied migrations 001–009.

-- 1. Seed initial sales routes (edit or add your real routes)
INSERT INTO sales_routes (id, name) VALUES
  ('kandy-central', 'Kandy · Central'),
  ('kandy-east', 'Kandy · East'),
  ('matale-north', 'Matale · North')
ON CONFLICT (id) DO NOTHING;

-- 2. Seed initial vans / field stock locations (edit or add your real vans)
INSERT INTO field_stock_locations (id, name) VALUES
  ('van-01', 'Van 01'),
  ('van-02', 'Van 02'),
  ('van-03', 'Van 03'),
  ('van-04', 'Van 04'),
  ('van-05', 'Van 05')
ON CONFLICT (id) DO NOTHING;

-- 3. Lock down Supabase Data API (PostgREST) so only the NestJS API accesses tables via postgres role
REVOKE ALL ON SCHEMA public FROM anon, authenticated;
REVOKE ALL ON ALL TABLES IN SCHEMA public FROM anon, authenticated;
REVOKE ALL ON ALL SEQUENCES IN SCHEMA public FROM anon, authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON TABLES FROM anon, authenticated;
ALTER DEFAULT PRIVILEGES IN SCHEMA public REVOKE ALL ON SEQUENCES FROM anon, authenticated;
