ALTER TABLE invoices
  ADD COLUMN recovery_officer_id uuid REFERENCES accounts(id);

CREATE INDEX invoices_recovery_officer ON invoices(recovery_officer_id) WHERE recovery_officer_id IS NOT NULL;

ALTER TABLE invoice_payments
  ADD COLUMN collected_at timestamptz;

ALTER TABLE mobile_sync_conflicts
  DROP CONSTRAINT IF EXISTS mobile_sync_conflicts_entity_type_check;

ALTER TABLE mobile_sync_conflicts
  ADD CONSTRAINT mobile_sync_conflicts_entity_type_check CHECK (entity_type IN ('customer', 'sale', 'collection'));

DROP VIEW invoice_summary;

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
