import { randomUUID } from 'node:crypto';
import {
  BadRequestException, ConflictException, ForbiddenException, Injectable, NotFoundException,
} from '@nestjs/common';
import type { PoolClient } from 'pg';
import { type Account } from './accounts.service';
import { DatabaseService } from './database.service';

export const uuidRegex = /^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i;
const isoDateRegex = /^\d{4}-\d{2}-\d{2}$/;
const receiptRefRegex = /^[A-Z0-9-]{4,40}$/;
export const stockLimit = 2147483647;
export const moneyLimit = 100_000_000_000_000;

export const isSafeInt = (value: unknown, minimum: number, maximum: number): value is number =>
  typeof value === 'number' && Number.isSafeInteger(value) && value >= minimum && value <= maximum;

export const cleanText = (value: unknown, max = 100) =>
  typeof value === 'string' ? value.trim().replaceAll('\0', '').slice(0, max) : '';

export function parseIsoDate(value: unknown) {
  const text = cleanText(value, 10);
  if (!isoDateRegex.test(text)) return '';
  const parsed = new Date(text);
  return Number.isFinite(parsed.getTime()) && parsed.toISOString().slice(0, 10) === text && !text.startsWith('0000')
    ? text
    : '';
}

export function requireUuid(value: unknown) {
  if (typeof value !== 'string' || !uuidRegex.test(value)) {
    throw new BadRequestException('A valid reference ID is required.');
  }
  return value.toLowerCase();
}

export function readSaleLines(input: unknown) {
  if (!Array.isArray(input) || !input.length || input.length > 50) {
    throw new BadRequestException('Enter between 1 and 50 products.');
  }
  const lines = input.map((item: { sku?: unknown; quantity?: unknown; priceCents?: unknown; condition?: unknown } | null) => {
    const sku = cleanText(item?.sku);
    if (!sku || !isSafeInt(item?.quantity, 1, stockLimit)) {
      throw new BadRequestException('Enter a valid SKU and quantity.');
    }
    return { sku, quantity: item.quantity, priceCents: item.priceCents, condition: item.condition };
  }).sort((a, b) => (a.sku < b.sku ? -1 : a.sku === b.sku ? 0 : 1));
  if (new Set(lines.map((line) => line.sku)).size !== lines.length) {
    throw new BadRequestException('Use one line per product.');
  }
  return lines;
}

export const invoiceSummaryColumns = `id, number::text,
  COALESCE(receipt_ref, 'INV-' || lpad(number::text, greatest(5, length(number::text)), '0')) AS "receiptRef",
  officer_id AS "officerId", COALESCE(recovery_officer_id, officer_id) AS "recoveryOfficerId",
  (SELECT a.display_name FROM accounts a WHERE a.id = COALESCE(recovery_officer_id, officer_id)) AS "recoverySalesperson",
  shop, area, salesperson, route, location_id AS "locationId", method,
  total::text, received::text, down_payment::text AS "downPayment", returned::text, refunded::text,
  outstanding::text, COALESCE(occurred_at, posted_at) AS "occurredAt", posted_at AS "postedAt"`;

export type SaleInput = {
  id?: unknown;
  customerId?: unknown;
  method?: unknown;
  paidCents?: unknown;
  lines?: unknown;
  deviceId?: unknown;
  receiptRef?: unknown;
  receiptSeq?: unknown;
  occurredAt?: unknown;
};

@Injectable()
export class SalesService {
  constructor(private readonly database: DatabaseService) {}

  async recordSale(officer: Account, body?: SaleInput) {
    const saleId = requireUuid(body?.id);
    const customer = requireUuid(body?.customerId);
    const { method, paidCents } = body ?? {};
    if ((method !== 'cash' && method !== 'credit') || !isSafeInt(paidCents, 0, moneyLimit)) {
      throw new BadRequestException('Choose cash or credit and enter a valid amount received.');
    }
    const lines = readSaleLines(body?.lines).map(({ sku, quantity, priceCents }) => {
      if (!isSafeInt(priceCents, 1, stockLimit)) {
        throw new BadRequestException('Provide the expected price for each product.');
      }
      return { sku, quantity, priceCents };
    });

    const deviceId = body?.deviceId !== undefined && body.deviceId !== null && body.deviceId !== ''
      ? requireUuid(body.deviceId)
      : null;
    const rawReceiptRef = body?.receiptRef !== undefined && body.receiptRef !== null && body.receiptRef !== ''
      ? cleanText(body.receiptRef, 40).toUpperCase()
      : null;
    if (rawReceiptRef !== null && !receiptRefRegex.test(rawReceiptRef)) {
      throw new BadRequestException('Invalid receipt reference format.');
    }
    const receiptSeq = body?.receiptSeq !== undefined && body.receiptSeq !== null
      ? (isSafeInt(body.receiptSeq, 1, stockLimit) ? body.receiptSeq : (() => { throw new BadRequestException('Invalid receipt sequence.'); })())
      : null;
    const occurredAt = body?.occurredAt !== undefined && body.occurredAt !== null && body.occurredAt !== ''
      ? (() => {
          const text = cleanText(body.occurredAt, 40);
          const ms = Date.parse(text);
          if (!Number.isFinite(ms)) throw new BadRequestException('Invalid sale timestamp.');
          return new Date(ms).toISOString();
        })()
      : null;

    const requestPayload = rawReceiptRef || deviceId
      ? { customer, method, paidCents, lines, deviceId, receiptRef: rawReceiptRef }
      : { customer, method, paidCents, lines };
    const request = JSON.stringify(requestPayload);

    const total = lines.reduce((sum, line) => sum + BigInt(line.quantity) * BigInt(line.priceCents), 0n);
    if (total > BigInt(moneyLimit) || BigInt(paidCents) > total || (method === 'cash' && BigInt(paidCents) !== total)) {
      throw new BadRequestException('Payment does not match the sale total.');
    }

    await this.transaction(async (client) => {
      await client.query('SELECT pg_advisory_xact_lock(hashtext($1))', [saleId]);
      const replay = await client.query(
        'SELECT officer_id = $2 AND request = $3::jsonb AS same FROM invoices WHERE id = $1',
        [saleId, officer.id, request],
      );
      if (replay.rowCount) {
        if (!replay.rows[0].same) throw new ConflictException('This sale ID has already been used.');
        return;
      }

      if (rawReceiptRef) {
        const refConflict = await client.query(
          'SELECT id FROM invoices WHERE receipt_ref = $1 AND id <> $2',
          [rawReceiptRef, saleId],
        );
        if (refConflict.rowCount) {
          throw new ConflictException(`Receipt number ${rawReceiptRef} is already used by another invoice.`);
        }
      }

      if (deviceId) {
        const { rows: [device] } = await client.query<{ officer_id: string; revoked_at: Date | null }>(
          'SELECT officer_id, revoked_at FROM device_registrations WHERE id = $1 FOR UPDATE',
          [deviceId],
        );
        if (!device || device.officer_id !== officer.id) {
          throw new ConflictException('Device is not registered to this officer.');
        }
        if (device.revoked_at) {
          throw new ConflictException('Device authorization has been revoked.');
        }
      }

      const { rows: [account] } = await client.query(`
        SELECT a.stock_location_id, a.display_name, COALESCE(r.name, '') AS route
        FROM accounts a LEFT JOIN sales_routes r ON r.id = a.route_id
        WHERE a.id = $1 AND a.disabled_at IS NULL FOR UPDATE OF a`, [officer.id]);
      if (!account?.stock_location_id) {
        throw new ConflictException('Assign a stock location to the officer before billing.');
      }

      const { rows: [shop] } = await client.query(
        'SELECT shop_name, area FROM customers WHERE id = $1 AND officer_id = $2',
        [customer, officer.id],
      );
      if (!shop) throw new NotFoundException('Customer not found.');

      await client.query(`INSERT INTO invoices
        (id, officer_id, customer_id, location_id, route, shop, area, salesperson, method, total, request, receipt_ref, device_id, occurred_at)
        VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14)`,
      [
        saleId, officer.id, customer, account.stock_location_id, account.route,
        shop.shop_name, shop.area, account.display_name, method, total.toString(),
        request, rawReceiptRef, deviceId, occurredAt,
      ]);

      for (const line of lines) {
        const { rows: [product] } = await client.query(
          'SELECT name, price_cents FROM warehouse_products WHERE sku = $1 FOR UPDATE',
          [line.sku],
        );
        if (!product || product.price_cents !== line.priceCents) {
          throw new ConflictException(`Price changed or is unavailable for ${line.sku}. Refresh stock.`);
        }
        const { rows: [balance] } = await client.query(
          'SELECT available FROM field_stock_balances WHERE location_id = $1 AND sku = $2 FOR UPDATE',
          [account.stock_location_id, line.sku],
        );
        const fromVan = Number(BigInt(balance?.available ?? 0) < BigInt(line.quantity) ? BigInt(balance?.available ?? 0) : BigInt(line.quantity));
        const legacy = line.quantity - fromVan;
        if (legacy) {
          const { rows: [remaining] } = await client.query(`
            SELECT COALESCE((SELECT sum(quantity) FROM stock_transfers WHERE officer_id = $1 AND sku = $2),0) -
              COALESCE((SELECT sum(l.legacy_units) FROM invoice_lines l JOIN invoices i ON i.id = l.invoice_id
                WHERE i.officer_id = $1 AND l.sku = $2),0) AS available`, [officer.id, line.sku]);
          if (BigInt(remaining.available) < BigInt(legacy)) {
            throw new ConflictException(`Insufficient assigned stock for ${line.sku}.`);
          }
        }
        if (fromVan) {
          await client.query(
            'UPDATE field_stock_balances SET available = available - $3 WHERE location_id = $1 AND sku = $2',
            [account.stock_location_id, line.sku, fromVan],
          );
        }
        await client.query(
          'INSERT INTO invoice_lines (invoice_id, sku, name, quantity, price_cents, legacy_units) VALUES ($1, $2, $3, $4, $5, $6)',
          [saleId, line.sku, product.name, line.quantity, line.priceCents, legacy],
        );
      }

      if (paidCents) {
        await client.query(
          'INSERT INTO invoice_payments (id, invoice_id, actor_id, amount, method, initial, collected_at) VALUES ($1, $2, $3, $4, $5, true, $6)',
          [randomUUID(), saleId, officer.id, paidCents, 'cash', occurredAt],
        );
      }

      if (deviceId && receiptSeq !== null) {
        await client.query(
          'UPDATE device_registrations SET next_receipt_seq = GREATEST(next_receipt_seq, $2) WHERE id = $1',
          [deviceId, receiptSeq + 1],
        );
      }
    });

    return this.getReceipt(saleId, officer);
  }

  async recordCollection(
    actor: Account,
    invoiceId: string,
    body?: { id?: unknown; amountCents?: unknown; method?: unknown; collectedAt?: unknown },
  ) {
    const paymentId = requireUuid(body?.id);
    const { amountCents, method } = body ?? {};
    if (!isSafeInt(amountCents, 1, moneyLimit) || (method !== 'cash' && method !== 'bank')) {
      throw new BadRequestException('Enter a valid amount and payment method.');
    }
    const collectedAt = body?.collectedAt !== undefined && body.collectedAt !== null && body.collectedAt !== ''
      ? (() => {
          const text = cleanText(body.collectedAt, 40);
          const ms = Date.parse(text);
          if (!Number.isFinite(ms)) throw new BadRequestException('Invalid collection timestamp.');
          return new Date(ms).toISOString();
        })()
      : new Date().toISOString();

    await this.transaction(async (client) => {
      const { rows: [locked] } = await client.query<{ officer_id: string; recovery_officer_id: string | null }>(
        'SELECT officer_id, recovery_officer_id FROM invoices WHERE id = $1 FOR UPDATE',
        [invoiceId],
      );
      if (!locked) throw new NotFoundException('Invoice not found.');
      if (actor.role !== 'admin') {
        const assignedOfficerId = locked.recovery_officer_id ?? locked.officer_id;
        if (assignedOfficerId !== actor.id) {
          throw new ForbiddenException('This credit invoice is not assigned to you for recovery.');
        }
      }

      const replay = await client.query(`
        SELECT invoice_id = $2 AND actor_id = $3 AND amount = $4 AND method = $5 AND NOT initial AS same
        FROM invoice_payments WHERE id = $1`, [paymentId, invoiceId, actor.id, amountCents, method]);
      if (replay.rowCount) {
        if (!replay.rows[0].same) throw new ConflictException('This collection ID has already been used.');
        return;
      }

      const { rows: [current] } = await client.query(
        'SELECT method, outstanding FROM invoice_summary WHERE id = $1',
        [invoiceId],
      );
      if (current.method !== 'credit' || BigInt(current.outstanding) < BigInt(amountCents)) {
        throw new ConflictException('Collection exceeds the outstanding credit balance.');
      }
      const inserted = await client.query(
        `INSERT INTO invoice_payments (id, invoice_id, actor_id, amount, method, initial, collected_at)
         VALUES ($1, $2, $3, $4, $5, false, $6) ON CONFLICT (id) DO NOTHING`,
        [paymentId, invoiceId, actor.id, amountCents, method, collectedAt],
      );
      if (!inserted.rowCount) throw new ConflictException('This collection ID has already been used.');
    });

    return this.getReceipt(invoiceId, actor);
  }

  async assignRecoveryOfficer(admin: Account, invoiceId: string, rawOfficerId: unknown) {
    const officerId = requireUuid(rawOfficerId);
    await this.transaction(async (client) => {
      const { rows: [invoice] } = await client.query<{ method: string }>(
        'SELECT method FROM invoices WHERE id = $1 FOR UPDATE',
        [invoiceId],
      );
      if (!invoice) throw new NotFoundException('Invoice not found.');
      if (invoice.method !== 'credit') {
        throw new BadRequestException('Only credit invoices can be transferred for recovery.');
      }
      const { rows: [officer] } = await client.query<{ id: string }>(
        "SELECT id FROM accounts WHERE id = $1 AND role = 'officer' AND disabled_at IS NULL",
        [officerId],
      );
      if (!officer) throw new BadRequestException('Choose an active sales officer.');
      await client.query(
        'UPDATE invoices SET recovery_officer_id = $2 WHERE id = $1',
        [invoiceId, officerId],
      );
    });
    return this.getReceipt(invoiceId, admin);
  }

  async getReceipt(invoiceId: string, account: Account) {
    const { rows: [invoice] } = await this.database.pool.query(`
      SELECT ${invoiceSummaryColumns}, (SELECT l.name FROM field_stock_locations l WHERE l.id = location_id) AS location
      FROM invoice_summary WHERE id = $1 AND ($2 = 'admin' OR officer_id = $3 OR recovery_officer_id = $3)`,
    [invoiceId, account.role, account.id]);
    if (!invoice) throw new NotFoundException('Invoice not found.');
    const lines = await this.invoiceLines(this.database.pool, invoiceId);
    const payments = await this.invoicePayments(this.database.pool, invoiceId);
    return { ...invoice, lines, payments };
  }

  async invoicePayments(client: Pick<PoolClient, 'query'>, invoiceId: string) {
    const result = await client.query<{
      id: string;
      amount: string;
      method: string;
      initial: boolean;
      collectedBy: string;
      collectedAt: string;
      postedAt: string;
    }>(`
      SELECT p.id, p.amount::text, p.method, p.initial,
        COALESCE(a.display_name, '') AS "collectedBy",
        COALESCE(p.collected_at, p.posted_at) AS "collectedAt",
        p.posted_at AS "postedAt"
      FROM invoice_payments p
      LEFT JOIN accounts a ON a.id = p.actor_id
      WHERE p.invoice_id = $1
      ORDER BY COALESCE(p.collected_at, p.posted_at) ASC, p.id ASC
    `, [invoiceId]);
    return result.rows;
  }

  async invoiceLines(client: Pick<PoolClient, 'query'>, invoiceId: string) {
    const result = await client.query<{ sku: string; name: string; quantity: number; priceCents: number; returned: string }>(`
      SELECT l.sku, l.name, l.quantity, l.price_cents AS "priceCents",
        COALESCE((SELECT sum(rl.quantity) FROM sale_return_lines rl JOIN sale_returns r
          ON r.id = rl.return_id WHERE r.invoice_id = l.invoice_id AND rl.sku = l.sku),0)::text AS returned
      FROM invoice_lines l WHERE l.invoice_id = $1 ORDER BY l.sku`, [invoiceId]);
    return result.rows;
  }

  async transaction<T>(work: (client: PoolClient) => Promise<T>) {
    const client = await this.database.pool.connect();
    try {
      await client.query('BEGIN');
      const value = await work(client);
      await client.query('COMMIT');
      return value;
    } catch (error) {
      await client.query('ROLLBACK');
      throw error;
    } finally {
      client.release();
    }
  }
}
