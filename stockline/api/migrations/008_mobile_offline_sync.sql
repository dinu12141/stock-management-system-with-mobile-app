CREATE SEQUENCE IF NOT EXISTS device_code_seq START 1;

CREATE TABLE device_registrations (
  id uuid PRIMARY KEY,
  officer_id uuid NOT NULL REFERENCES accounts(id),
  device_code text NOT NULL UNIQUE,
  device_name text NOT NULL DEFAULT '',
  next_receipt_seq integer NOT NULL DEFAULT 1 CHECK (next_receipt_seq >= 1),
  last_bootstrap_at timestamptz NOT NULL DEFAULT now(),
  last_sync_at timestamptz,
  revoked_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX device_registrations_officer ON device_registrations(officer_id);

ALTER TABLE invoices
  ADD COLUMN receipt_ref text,
  ADD COLUMN device_id uuid REFERENCES device_registrations(id),
  ADD COLUMN occurred_at timestamptz;

CREATE UNIQUE INDEX invoices_receipt_ref_unique ON invoices(receipt_ref) WHERE receipt_ref IS NOT NULL;

CREATE TABLE mobile_sync_conflicts (
  id uuid PRIMARY KEY,
  officer_id uuid NOT NULL REFERENCES accounts(id),
  device_id uuid REFERENCES device_registrations(id),
  entity_type text NOT NULL CHECK (entity_type IN ('customer', 'sale')),
  entity_id uuid NOT NULL,
  receipt_ref text,
  reason text NOT NULL,
  payload jsonb NOT NULL,
  resolved_at timestamptz,
  created_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (entity_type, entity_id)
);

CREATE INDEX mobile_sync_conflicts_officer ON mobile_sync_conflicts(officer_id, created_at DESC);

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
