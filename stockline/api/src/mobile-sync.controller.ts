import { randomUUID } from 'node:crypto';
import {
  BadRequestException, Body, ConflictException, Controller, ForbiddenException,
  Get, Header, Headers, HttpException, Param, ParseUUIDPipe, Post,
} from '@nestjs/common';
import type { PoolClient } from 'pg';
import { AccountsService, type Account } from './accounts.service';
import { DatabaseService } from './database.service';
import { cleanText, invoiceSummaryColumns, requireUuid, SalesService, type SaleInput } from './sales.service';

type SyncCustomerInput = {
  id?: unknown;
  customerCode?: unknown;
  shopName?: unknown;
  ownerName?: unknown;
  area?: unknown;
  phone?: unknown;
  routeName?: unknown;
};

type SyncCollectionInput = {
  id?: unknown;
  invoiceId?: unknown;
  amountCents?: unknown;
  method?: unknown;
  collectedAt?: unknown;
};

type SyncRequestBody = {
  deviceId?: unknown;
  customers?: unknown;
  sales?: unknown;
  collections?: unknown;
};

@Controller('mobile')
export class MobileSyncController {
  constructor(
    private readonly accounts: AccountsService,
    private readonly database: DatabaseService,
    private readonly salesService: SalesService,
  ) {}

  @Post('bootstrap')
  @Header('Cache-Control', 'no-store')
  async bootstrap(
    @Headers('authorization') authorization: string | undefined,
    @Body() body?: { deviceId?: unknown; deviceName?: unknown },
  ) {
    const officer = await this.requireOfficer(authorization);
    const deviceId = requireUuid(body?.deviceId);
    const deviceName = cleanText(body?.deviceName, 100);

    const payload = await this.salesService.transaction(async (client) => {
      const existing = await client.query<{
        id: string;
        officer_id: string;
        device_code: string;
        next_receipt_seq: number;
        revoked_at: Date | null;
      }>('SELECT id, officer_id, device_code, next_receipt_seq, revoked_at FROM device_registrations WHERE id = $1 FOR UPDATE', [deviceId]);

      let device: { id: string; code: string; nextReceiptSeq: number };
      if (existing.rowCount) {
        const row = existing.rows[0];
        if (row.officer_id !== officer.id) {
          throw new ConflictException('This device is registered to another sales officer.');
        }
        if (row.revoked_at) {
          throw new ForbiddenException('This device has been revoked by an administrator.');
        }
        await client.query(
          'UPDATE device_registrations SET device_name = CASE WHEN $2 <> \'\' THEN $2 ELSE device_name END, last_bootstrap_at = now() WHERE id = $1',
          [deviceId, deviceName],
        );
        device = { id: row.id, code: row.device_code, nextReceiptSeq: row.next_receipt_seq };
      } else {
        const { rows: [seqRow] } = await client.query<{ seq: string }>("SELECT nextval('device_code_seq')::text AS seq");
        const code = `D${seqRow.seq.padStart(3, '0')}`;
        await client.query(
          'INSERT INTO device_registrations (id, officer_id, device_code, device_name) VALUES ($1, $2, $3, $4)',
          [deviceId, officer.id, code, deviceName],
        );
        device = { id: deviceId, code, nextReceiptSeq: 1 };
      }

      const profile = await this.officerProfile(officer, client);
      const stock = await this.loadOfficerStock(officer.id, client);
      const customers = await this.loadOfficerCustomers(officer.id, client);
      const recentInvoices = await this.loadRecentInvoices(officer.id, client);
      const conflicts = await this.loadConflicts(officer, client);
      const company = await this.loadCompanySettings(client);
      const routes = await this.loadRoutes(client);

      return {
        serverTime: new Date().toISOString(),
        officer: profile,
        company,
        routes,
        device,
        stock,
        customers,
        recentInvoices,
        conflicts,
      };
    });

    return payload;
  }

  @Post('sync')
  @Header('Cache-Control', 'no-store')
  async sync(
    @Headers('authorization') authorization: string | undefined,
    @Body() body?: SyncRequestBody,
  ) {
    const officer = await this.requireOfficer(authorization);
    const deviceId = requireUuid(body?.deviceId);
    await this.assertDeviceActive(officer.id, deviceId);

    const customerInputs = Array.isArray(body?.customers) ? body.customers.slice(0, 200) : [];
    const saleInputs = Array.isArray(body?.sales) ? body.sales.slice(0, 200) : [];
    const collectionInputs = Array.isArray(body?.collections) ? body.collections.slice(0, 200) : [];

    const customerResults: { id: string; status: 'synced' | 'conflict'; reason?: string }[] = [];
    for (const raw of customerInputs) {
      const item = (raw ?? {}) as SyncCustomerInput;
      const rawId = typeof item.id === 'string' ? item.id.toLowerCase() : '';
      try {
        const syncedId = await this.syncCustomer(officer.id, item);
        customerResults.push({ id: syncedId, status: 'synced' });
      } catch (error) {
        const reason = this.errorReason(error);
        if (rawId) {
          await this.recordConflict(officer.id, deviceId, 'customer', rawId, null, reason, item);
          customerResults.push({ id: rawId, status: 'conflict', reason });
        }
      }
    }

    const sortedSales = [...saleInputs].sort((a, b) => {
      const left = (a as SaleInput)?.receiptSeq;
      const right = (b as SaleInput)?.receiptSeq;
      const ln = typeof left === 'number' ? left : Number.MAX_SAFE_INTEGER;
      const rn = typeof right === 'number' ? right : Number.MAX_SAFE_INTEGER;
      return ln - rn;
    });

    const saleResults: { id: string; status: 'synced' | 'conflict'; reason?: string; invoice?: unknown }[] = [];
    for (const raw of sortedSales) {
      const item = (raw ?? {}) as SaleInput;
      const rawId = typeof item.id === 'string' ? item.id.toLowerCase() : '';
      const receiptRef = typeof item.receiptRef === 'string' ? cleanText(item.receiptRef, 40).toUpperCase() : null;
      try {
        const invoice = await this.salesService.recordSale(officer, { ...item, deviceId });
        if (rawId) {
          await this.database.pool.query(
            "UPDATE mobile_sync_conflicts SET resolved_at = now() WHERE entity_type = 'sale' AND entity_id = $1 AND resolved_at IS NULL",
            [rawId],
          );
        }
        saleResults.push({ id: rawId, status: 'synced', invoice });
      } catch (error) {
        const reason = this.errorReason(error);
        if (rawId) {
          await this.recordConflict(officer.id, deviceId, 'sale', rawId, receiptRef, reason, item);
          saleResults.push({ id: rawId, status: 'conflict', reason });
        }
      }
    }

    const collectionResults: { id: string; status: 'synced' | 'conflict'; reason?: string; invoice?: unknown }[] = [];
    for (const raw of collectionInputs) {
      const item = (raw ?? {}) as SyncCollectionInput;
      const rawId = typeof item.id === 'string' ? item.id.toLowerCase() : '';
      const rawInvoiceId = typeof item.invoiceId === 'string' ? item.invoiceId.toLowerCase() : '';
      try {
        const invoiceId = requireUuid(rawInvoiceId);
        const invoice = await this.salesService.recordCollection(officer, invoiceId, item);
        if (rawId) {
          await this.database.pool.query(
            "UPDATE mobile_sync_conflicts SET resolved_at = now() WHERE entity_type = 'collection' AND entity_id = $1 AND resolved_at IS NULL",
            [rawId],
          );
        }
        collectionResults.push({ id: rawId, status: 'synced', invoice });
      } catch (error) {
        const reason = this.errorReason(error);
        if (rawId) {
          await this.recordConflict(officer.id, deviceId, 'collection', rawId, null, reason, item);
          collectionResults.push({ id: rawId, status: 'conflict', reason });
        }
      }
    }

    await this.database.pool.query('UPDATE device_registrations SET last_sync_at = now() WHERE id = $1', [deviceId]);
    const { rows: [deviceRow] } = await this.database.pool.query<{ next_receipt_seq: number }>(
      'SELECT next_receipt_seq FROM device_registrations WHERE id = $1',
      [deviceId],
    );

    const [profile, company, routes, stock, customers, recentInvoices, conflicts] = await Promise.all([
      this.officerProfile(officer),
      this.loadCompanySettings(),
      this.loadRoutes(),
      this.loadOfficerStock(officer.id),
      this.loadOfficerCustomers(officer.id),
      this.loadRecentInvoices(officer.id),
      this.loadConflicts(officer),
    ]);

    return {
      serverTime: new Date().toISOString(),
      nextReceiptSeq: deviceRow?.next_receipt_seq ?? 1,
      officer: profile,
      company,
      routes,
      customerResults,
      saleResults,
      collectionResults,
      stock,
      customers,
      recentInvoices,
      conflicts,
    };
  }

  @Get('conflicts')
  @Header('Cache-Control', 'no-store')
  async listConflicts(@Headers('authorization') authorization?: string) {
    const account = await this.accounts.currentAccount(authorization);
    return { conflicts: await this.loadConflicts(account) };
  }

  @Post('conflicts/:id/resolve')
  async resolveConflict(
    @Headers('authorization') authorization: string | undefined,
    @Param('id', ParseUUIDPipe) conflictId: string,
  ) {
    const account = await this.accounts.currentAccount(authorization);
    await this.database.pool.query(
      "UPDATE mobile_sync_conflicts SET resolved_at = now() WHERE id = $1 AND ($2 = 'admin' OR officer_id = $3)",
      [conflictId, account.role, account.id],
    );
    return { id: conflictId, resolved: true };
  }

  private async syncCustomer(officerId: string, body: SyncCustomerInput): Promise<string> {
    const id = requireUuid(body.id);
    const [shopName, ownerName, area, phone] = [body.shopName, body.ownerName ?? '', body.area ?? '', body.phone]
      .map((value) => (typeof value === 'string' ? value.trim() : null));
    if (!shopName || !phone ||
        [shopName, ownerName, area, phone].some((value) => value === null || value.length > 100 || value.includes('\0')) ||
        !/^\+?[0-9() .-]+$/.test(phone) || !/^\d{7,15}$/.test(phone.replace(/\D/g, ''))) {
      throw new BadRequestException('Enter a valid shop name and phone number.');
    }
    const customerCode = cleanText(body.customerCode, 40);
    const routeName = cleanText(body.routeName, 100);
    const inserted = await this.database.pool.query(
      `INSERT INTO customers (id, officer_id, customer_code, route_name, shop_name, owner_name, area, phone)
       VALUES ($1, $2, $3, $4, $5, $6, $7, $8) ON CONFLICT (id) DO NOTHING RETURNING id`,
      [id, officerId, customerCode, routeName, shopName, ownerName, area, phone],
    );
    if (!inserted.rowCount) {
      const replay = await this.database.pool.query(
        `SELECT id FROM customers WHERE id = $1 AND officer_id = $2 AND
           shop_name = $3 AND owner_name = $4 AND area = $5 AND phone = $6`,
        [id, officerId, shopName, ownerName, area, phone],
      );
      if (!replay.rowCount) {
        throw new ConflictException('This customer reference has already been used.');
      }
    }
    return id;
  }

  private async assertDeviceActive(officerId: string, deviceId: string) {
    const { rows: [device] } = await this.database.pool.query<{ officer_id: string; revoked_at: Date | null }>(
      'SELECT officer_id, revoked_at FROM device_registrations WHERE id = $1',
      [deviceId],
    );
    if (!device || device.officer_id !== officerId) {
      throw new ConflictException('Device is not registered to this officer. Refresh device setup.');
    }
    if (device.revoked_at) {
      throw new ForbiddenException('This device has been revoked by an administrator.');
    }
  }

  private async officerProfile(officer: Account, db: Pick<PoolClient, 'query'> = this.database.pool) {
    const { rows: [row] } = await db.query<{
      route: string;
      locationId: string | null;
      locationName: string;
    }>(`
      SELECT COALESCE(r.name, '') AS route, a.stock_location_id AS "locationId", COALESCE(l.name, '') AS "locationName"
      FROM accounts a
      LEFT JOIN sales_routes r ON r.id = a.route_id
      LEFT JOIN field_stock_locations l ON l.id = a.stock_location_id
      WHERE a.id = $1`, [officer.id]);
    return {
      id: officer.id,
      username: officer.username,
      displayName: officer.displayName,
      route: row?.route ?? '',
      locationId: row?.locationId ?? null,
      locationName: row?.locationName ?? '',
    };
  }

  private async loadCompanySettings(db: Pick<PoolClient, 'query'> = this.database.pool) {
    const { rows: [row] } = await db.query<{ companyName: string; address: string; phone: string }>(
      'SELECT company_name AS "companyName", address, phone FROM company_settings WHERE id = 1',
    );
    return row ?? { companyName: 'COSMO STOCK MANAGEMENT', address: '', phone: '' };
  }

  private async loadOfficerStock(officerId: string, db: Pick<PoolClient, 'query'> = this.database.pool) {
    const { rows } = await db.query(`
      WITH quantities AS (
        SELECT sku, quantity AS units FROM stock_transfers WHERE officer_id = $1
        UNION ALL
        SELECT l.sku, -l.legacy_units FROM invoice_lines l
        JOIN invoices i ON i.id = l.invoice_id WHERE i.officer_id = $1 AND l.legacy_units > 0
        UNION ALL
        SELECT b.sku, b.available FROM field_stock_balances b
        JOIN accounts a ON a.stock_location_id = b.location_id WHERE a.id = $1 AND a.disabled_at IS NULL
      )
      SELECT p.sku, p.name, p.barcode, p.category, p.pack_size AS "packSize",
        sum(q.units)::text AS quantity, p.price_cents AS "priceCents"
      FROM quantities q JOIN warehouse_products p ON p.sku = q.sku
      GROUP BY p.sku, p.name, p.barcode, p.category, p.pack_size, p.price_cents
      HAVING sum(q.units) > 0
      ORDER BY p.name
    `, [officerId]);
    return rows;
  }

  private async loadRoutes(db: Pick<PoolClient, 'query'> = this.database.pool): Promise<string[]> {
    const { rows } = await db.query<{ name: string }>('SELECT name FROM sales_routes ORDER BY lower(name), name');
    return rows.map((r) => r.name);
  }

  private async loadOfficerCustomers(officerId: string, db: Pick<PoolClient, 'query'> = this.database.pool) {
    const { rows } = await db.query(`
      SELECT c.id, COALESCE(c.customer_code, '') AS "customerCode", c.shop_name AS "shopName",
        c.owner_name AS "ownerName", c.area, c.phone,
        COALESCE(NULLIF(c.route_name, ''), r.name, '') AS "routeName",
        a.display_name AS "addedBy", c.created_at AS "createdAt"
      FROM customers c
      JOIN accounts a ON a.id = c.officer_id
      LEFT JOIN sales_routes r ON r.id = a.route_id
      ORDER BY
        CASE WHEN COALESCE(trim(c.customer_code), '') <> '' THEN 0 ELSE 1 END,
        CASE WHEN regexp_replace(COALESCE(c.customer_code, ''), '[^0-9]', '', 'g') ~ '^[0-9]{1,15}$'
          THEN regexp_replace(COALESCE(c.customer_code, ''), '[^0-9]', '', 'g')::bigint
          ELSE 9223372036854775807
        END ASC,
        lower(COALESCE(c.customer_code, '')) ASC,
        lower(c.shop_name) ASC,
        c.created_at ASC
      LIMIT 5000
    `, [officerId]);
    return rows;
  }

  private async loadRecentInvoices(officerId: string, db: Pick<PoolClient, 'query'> = this.database.pool) {
    const { rows: invoices } = await db.query(`
      SELECT ${invoiceSummaryColumns}, (SELECT l.name FROM field_stock_locations l WHERE l.id = location_id) AS location
      FROM invoice_summary
      WHERE officer_id = $1 OR recovery_officer_id = $1
      ORDER BY (outstanding > 0) DESC, posted_at DESC, number DESC
      LIMIT 200
    `, [officerId]);
    if (!invoices.length) return [];
    const ids = invoices.map((inv) => inv.id as string);
    const { rows: lines } = await db.query<{
      invoiceId: string;
      sku: string;
      name: string;
      quantity: number;
      priceCents: number;
      returned: string;
    }>(`
      SELECT l.invoice_id AS "invoiceId", l.sku, l.name, l.quantity, l.price_cents AS "priceCents",
        COALESCE((SELECT sum(rl.quantity) FROM sale_return_lines rl JOIN sale_returns r
          ON r.id = rl.return_id WHERE r.invoice_id = l.invoice_id AND rl.sku = l.sku),0)::text AS returned
      FROM invoice_lines l WHERE l.invoice_id = ANY($1::uuid[]) ORDER BY l.sku
    `, [ids]);

    const byInvoice = new Map<string, typeof lines>();
    for (const line of lines) {
      const list = byInvoice.get(line.invoiceId) ?? [];
      list.push(line);
      byInvoice.set(line.invoiceId, list);
    }

    const { rows: payments } = await db.query<{
      invoiceId: string;
      id: string;
      amount: string;
      method: string;
      initial: boolean;
      collectedBy: string;
      collectedAt: string;
    }>(`
      SELECT p.invoice_id AS "invoiceId", p.id, p.amount::text, p.method, p.initial,
        COALESCE(a.display_name, '') AS "collectedBy",
        COALESCE(p.collected_at, p.posted_at) AS "collectedAt"
      FROM invoice_payments p
      LEFT JOIN accounts a ON a.id = p.actor_id
      WHERE p.invoice_id = ANY($1::uuid[])
      ORDER BY COALESCE(p.collected_at, p.posted_at) ASC, p.id ASC
    `, [ids]);

    const paymentsByInvoice = new Map<string, typeof payments>();
    for (const payment of payments) {
      const list = paymentsByInvoice.get(payment.invoiceId) ?? [];
      list.push(payment);
      paymentsByInvoice.set(payment.invoiceId, list);
    }

    return invoices.map((inv) => ({
      ...inv,
      lines: (byInvoice.get(inv.id as string) ?? []).map(({ sku, name, quantity, priceCents, returned }) => ({
        sku, name, quantity, priceCents, returned,
      })),
      payments: (paymentsByInvoice.get(inv.id as string) ?? []).map(({ id, amount, method, initial, collectedBy, collectedAt }) => ({
        id, amount, method, initial, collectedBy, collectedAt,
      })),
    }));
  }

  private async loadConflicts(account: Account, db: Pick<PoolClient, 'query'> = this.database.pool) {
    const { rows } = await db.query(`
      SELECT id, entity_type AS "entityType", entity_id AS "entityId", receipt_ref AS "receiptRef",
        reason, created_at AS "createdAt"
      FROM mobile_sync_conflicts
      WHERE resolved_at IS NULL AND ($1 = 'admin' OR officer_id = $2)
      ORDER BY created_at DESC
      LIMIT 100
    `, [account.role, account.id]);
    return rows;
  }

  private async recordConflict(
    officerId: string,
    deviceId: string,
    entityType: 'customer' | 'sale' | 'collection',
    entityId: string,
    receiptRef: string | null,
    reason: string,
    payload: unknown,
  ) {
    const uuidRegex = /^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i;
    if (!uuidRegex.test(entityId)) return;
    await this.database.pool.query(`
      INSERT INTO mobile_sync_conflicts (id, officer_id, device_id, entity_type, entity_id, receipt_ref, reason, payload)
      VALUES ($1, $2, $3, $4, $5, $6, $7, $8::jsonb)
      ON CONFLICT (entity_type, entity_id) DO UPDATE
      SET reason = EXCLUDED.reason, receipt_ref = COALESCE(EXCLUDED.receipt_ref, mobile_sync_conflicts.receipt_ref),
          payload = EXCLUDED.payload, resolved_at = NULL, created_at = now()
    `, [randomUUID(), officerId, deviceId, entityType, entityId, receiptRef, reason.slice(0, 250), JSON.stringify(payload ?? {})]);
  }

  private errorReason(error: unknown) {
    if (error instanceof HttpException) {
      const res = error.getResponse();
      if (typeof res === 'string') return res;
      if (typeof res === 'object' && res !== null && 'message' in res) {
        const msg = (res as { message: unknown }).message;
        return Array.isArray(msg) ? msg.join(', ') : String(msg);
      }
    }
    return error instanceof Error ? error.message : 'Sync failed.';
  }

  private async requireOfficer(authorization?: string) {
    const account = await this.accounts.currentAccount(authorization);
    if (account.role !== 'officer') throw new ForbiddenException('Officer access required.');
    return account;
  }
}
