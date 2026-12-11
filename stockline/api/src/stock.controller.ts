import { randomUUID } from 'node:crypto';
import { BadRequestException, Body, ConflictException, Controller, Delete, ForbiddenException, Get, Header, Headers, HttpCode, Param, Patch, Post, Query } from '@nestjs/common';
import { AccountsService } from './accounts.service';
import { DatabaseService } from './database.service';

const uuid = /^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i;
const maxUnits = 2147483647;

@Controller()
export class StockController {
  constructor(private readonly accounts: AccountsService, private readonly database: DatabaseService) {}

  @Get('overview')
  @Header('Cache-Control', 'no-store')
  async overview(@Headers('authorization') authorization?: string) {
    await this.requireRole('admin', authorization);
    const { rows: [summary] } = await this.database.pool.query(`
      SELECT count(*)::integer AS "activeSkus",
        count(*) FILTER (WHERE available = 0)::integer AS "warehouseEmpty"
      FROM warehouse_products
    `);
    return summary;
  }

  @Get('stock')
  @Header('Cache-Control', 'no-store')
  async catalog(
    @Headers('authorization') authorization: string | undefined,
    @Query('q') q?: string, @Query('page') page?: string,
    @Query('category') category?: string, @Query('location') location?: string,
  ) {
    await this.requireRole('admin', authorization);
    const search = typeof q === 'string' ? q.trim().slice(0, 100) : '';
    const pageNumber = Math.min(10000, Math.max(1, Math.trunc(Number(page)) || 1));
    const { rows } = await this.database.pool.query(`
      SELECT p.sku, p.name, p.barcode, p.category, p.pack_size AS "packSize", COALESCE(p.unit_name, 'Carton') AS "unitName", p.available, p.price_cents AS "priceCents",
        (COALESCE((SELECT sum(b.available) FROM field_stock_balances b WHERE b.sku = p.sku), 0) +
         COALESCE((SELECT sum(t.quantity) FROM stock_transfers t WHERE t.sku = p.sku), 0) -
         COALESCE((SELECT sum(i.legacy_units) FROM invoice_lines i WHERE i.sku = p.sku AND i.legacy_units > 0), 0))::text AS "fieldStock",
        count(*) OVER()::text AS total
      FROM warehouse_products p
      WHERE ($1 = '' OR strpos(lower(p.name), lower($1)) > 0 OR strpos(lower(p.sku), lower($1)) > 0
         OR strpos(COALESCE(p.barcode, ''), $1) > 0)
        AND ($3 = '' OR p.category = $3)
        AND ($4 = '' OR ($4 = 'warehouse' AND p.available > 0) OR EXISTS (
          SELECT 1 FROM field_stock_balances b WHERE b.sku = p.sku AND b.location_id = $4 AND b.available > 0
        ))
      ORDER BY p.name, p.sku LIMIT 25 OFFSET $2
    `, [search, (pageNumber - 1) * 25,
      typeof category === 'string' ? category.slice(0, 100) : '',
      typeof location === 'string' ? location.slice(0, 100) : '']);
    return { products: rows, total: Number(rows[0]?.total ?? 0), page: pageNumber };
  }

  @Get('stock/options')
  @Header('Cache-Control', 'no-store')
  async stockOptions(@Headers('authorization') authorization?: string) {
    await this.requireRole('admin', authorization);
    const [locations, categories, units] = await Promise.all([
      this.database.pool.query(`
        SELECT l.id, a.display_name AS name
        FROM field_stock_locations l
        JOIN accounts a ON a.stock_location_id = l.id
        WHERE a.role = 'officer' AND a.disabled_at IS NULL
        ORDER BY lower(a.display_name), a.username
      `),
      this.database.pool.query<{ name: string }>(`
        SELECT name FROM (
          SELECT name FROM stock_categories
          UNION
          SELECT DISTINCT trim(category) AS name FROM warehouse_products WHERE category IS NOT NULL AND trim(category) <> ''
        ) c ORDER BY lower(name), name
      `),
      this.database.pool.query<{ id: string; name: string }>('SELECT id, name FROM stock_units ORDER BY name'),
    ]);
    return {
      locations: locations.rows,
      categories: categories.rows.map(({ name }) => name),
      units: units.rows,
    };
  }

  @Post('stock/categories')
  @Header('Cache-Control', 'no-store')
  async createCategory(
    @Headers('authorization') authorization: string | undefined,
    @Body() body?: { name?: unknown },
  ) {
    await this.requireRole('admin', authorization);
    const name = typeof body?.name === 'string' ? body.name.trim().slice(0, 80) : '';
    if (!name || name.includes('\0')) throw new BadRequestException('Enter a valid category name.');
    const id = `cat-${randomUUID().slice(0, 8)}`;
    try {
      const { rows: [cat] } = await this.database.pool.query<{ id: string; name: string }>(
        'INSERT INTO stock_categories (id, name) VALUES ($1, $2) RETURNING id, name',
        [id, name],
      );
      return cat;
    } catch {
      throw new ConflictException('That category already exists.');
    }
  }

  @Post('stock/units')
  @Header('Cache-Control', 'no-store')
  async createUnit(
    @Headers('authorization') authorization: string | undefined,
    @Body() body?: { name?: unknown },
  ) {
    await this.requireRole('admin', authorization);
    const name = typeof body?.name === 'string' ? body.name.trim().slice(0, 40) : '';
    if (!name || name.includes('\0')) throw new BadRequestException('Enter a valid unit name.');
    const id = name.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '') || `unit-${randomUUID().slice(0, 6)}`;
    try {
      const { rows: [unit] } = await this.database.pool.query<{ id: string; name: string }>(
        'INSERT INTO stock_units (id, name) VALUES ($1, $2) RETURNING id, name',
        [id, name],
      );
      return unit;
    } catch {
      throw new ConflictException('That unit already exists.');
    }
  }

  @Delete('stock/units/:id')
  @HttpCode(204)
  async deleteUnit(
    @Headers('authorization') authorization: string | undefined,
    @Param('id') id: string,
  ) {
    await this.requireRole('admin', authorization);
    const cleanId = id.trim().toLowerCase();
    if (cleanId === 'carton' || cleanId === 'piece') {
      throw new ConflictException('Default Carton and Piece units cannot be removed.');
    }
    const result = await this.database.pool.query('DELETE FROM stock_units WHERE id = $1', [cleanId]);
    if (!result.rowCount) throw new BadRequestException('Unit not found.');
  }

  @Post('stock/products')
  @Header('Cache-Control', 'no-store')
  async createProduct(
    @Headers('authorization') authorization: string | undefined,
    @Body() body?: {
      sku?: unknown;
      name?: unknown;
      category?: unknown;
      unitName?: unknown;
      packSize?: unknown;
      priceCents?: unknown;
      available?: unknown;
    },
  ) {
    await this.requireRole('admin', authorization);
    const sku = typeof body?.sku === 'string' ? body.sku.trim().toUpperCase().slice(0, 60) : '';
    const name = typeof body?.name === 'string' ? body.name.trim().slice(0, 120) : '';
    const category = typeof body?.category === 'string' ? body.category.trim().slice(0, 80) : '';
    const unitName = typeof body?.unitName === 'string' && body.unitName.trim() ? body.unitName.trim().slice(0, 40) : 'Carton';
    const packSize = Number(body?.packSize ?? 1);
    const available = Number(body?.available ?? 0);
    const rawPrice = body?.priceCents;
    const priceCents = rawPrice === null || rawPrice === undefined || rawPrice === '' ? null : Number(rawPrice);

    if (!sku || sku.includes('\0') || !name || name.includes('\0') ||
        !Number.isInteger(packSize) || packSize < 1 || packSize > maxUnits ||
        !Number.isInteger(available) || available < 0 || available > maxUnits ||
        (priceCents !== null && (!Number.isInteger(priceCents) || priceCents < 1 || priceCents > maxUnits))) {
      throw new BadRequestException('Enter a valid SKU, item name, pack size, stock quantity, and optional price.');
    }
    try {
      const { rows: [product] } = await this.database.pool.query(`
        INSERT INTO warehouse_products (sku, name, pack_size, available, category, unit_name, price_cents)
        VALUES ($1, $2, $3, $4, $5, $6, $7)
        RETURNING sku, name, category, pack_size AS "packSize", unit_name AS "unitName", available, price_cents AS "priceCents"
      `, [sku, name, packSize, available, category || null, unitName, priceCents]);
      return product;
    } catch {
      throw new ConflictException(`SKU "${sku}" already exists.`);
    }
  }

  @Patch('stock/products/:sku')
  @Header('Cache-Control', 'no-store')
  async updateProduct(
    @Headers('authorization') authorization: string | undefined,
    @Param('sku') currentSku: string,
    @Body() body?: {
      name?: unknown;
      category?: unknown;
      unitName?: unknown;
      packSize?: unknown;
      priceCents?: unknown;
      available?: unknown;
    },
  ) {
    await this.requireRole('admin', authorization);
    const sku = currentSku.trim();
    const name = typeof body?.name === 'string' ? body.name.trim().slice(0, 120) : '';
    const category = typeof body?.category === 'string' ? body.category.trim().slice(0, 80) : '';
    const unitName = typeof body?.unitName === 'string' && body.unitName.trim() ? body.unitName.trim().slice(0, 40) : 'Carton';
    const packSize = Number(body?.packSize ?? 1);
    const available = Number(body?.available ?? 0);
    const rawPrice = body?.priceCents;
    const priceCents = rawPrice === null || rawPrice === undefined || rawPrice === '' ? null : Number(rawPrice);

    if (!sku || !name || name.includes('\0') ||
        !Number.isInteger(packSize) || packSize < 1 || packSize > maxUnits ||
        !Number.isInteger(available) || available < 0 || available > maxUnits ||
        (priceCents !== null && (!Number.isInteger(priceCents) || priceCents < 1 || priceCents > maxUnits))) {
      throw new BadRequestException('Enter a valid item name, pack size, stock quantity, and optional price.');
    }

    const { rows: [updated] } = await this.database.pool.query(`
      UPDATE warehouse_products
      SET name = $2, category = $3, unit_name = $4, pack_size = $5, available = $6, price_cents = $7
      WHERE sku = $1
      RETURNING sku, name, category, pack_size AS "packSize", unit_name AS "unitName", available, price_cents AS "priceCents"
    `, [sku, name, category || null, unitName, packSize, available, priceCents]);
    if (!updated) throw new BadRequestException('Product not found.');
    return updated;
  }

  @Delete('stock/products/:sku')
  @HttpCode(204)
  async deleteProduct(
    @Headers('authorization') authorization: string | undefined,
    @Param('sku') rawSku: string,
  ) {
    await this.requireRole('admin', authorization);
    const sku = rawSku.trim();
    const client = await this.database.pool.connect();
    try {
      await client.query('BEGIN');
      const usedInInvoices = await client.query('SELECT 1 FROM invoice_lines WHERE sku = $1 LIMIT 1', [sku]);
      if (usedInInvoices.rowCount) {
        throw new ConflictException('Cannot delete an item that already appears on issued invoices.');
      }
      await client.query('DELETE FROM sale_return_lines WHERE sku = $1', [sku]);
      await client.query('DELETE FROM stock_posting_lines WHERE sku = $1', [sku]);
      await client.query('DELETE FROM stock_transfers WHERE sku = $1', [sku]);
      await client.query('DELETE FROM field_stock_balances WHERE sku = $1', [sku]);
      const result = await client.query('DELETE FROM warehouse_products WHERE sku = $1', [sku]);
      if (!result.rowCount) throw new BadRequestException('Product not found.');
      await client.query('COMMIT');
    } catch (error) {
      await client.query('ROLLBACK');
      throw error;
    } finally {
      client.release();
    }
  }

  @Post('stock/postings')
  async postStock(@Headers('authorization') authorization: string | undefined, @Body() input: unknown) {
    const admin = await this.requireRole('admin', authorization);
    const body = input as { id?: unknown; kind?: unknown; note?: unknown; destination?: unknown; lines?: unknown } | null;
    const { id, kind, note, destination, lines } = body ?? {};
    if (typeof id !== 'string' || !uuid.test(id) ||
        (kind !== 'opening' && kind !== 'addition' && kind !== 'transfer' && kind !== 'return_to_warehouse') ||
        typeof destination !== 'string' || destination.length > 100 || destination.includes('\0') ||
        typeof note !== 'string' || note.length > 250 || note.includes('\0') ||
        !Array.isArray(lines) || !lines.length || lines.length > 50) {
      throw new BadRequestException('Choose a destination and enter up to 50 stock items.');
    }
    const items = lines.map((line) => {
      const { sku, quantity, unit } = line ?? {};
      if (typeof sku !== 'string' || !sku || sku.length > 100 || sku.includes('\0') ||
          typeof quantity !== 'number' || !Number.isInteger(quantity) || quantity < 1 || quantity > maxUnits ||
          typeof unit !== 'string' || !unit || unit.length > 40 || unit.includes('\0')) {
        throw new BadRequestException('Enter a valid product, quantity and unit for each item.');
      }
      return { sku, quantity, unit: unit.trim().toLowerCase() };
    }).sort((left, right) => left.sku < right.sku ? -1 : left.sku > right.sku ? 1 : 0);
    if (new Set(items.map(({ sku }) => sku)).size !== items.length) {
      throw new BadRequestException('Use one line per product.');
    }
    const request = JSON.stringify({ kind, destination, note, items });
    const client = await this.database.pool.connect();
    try {
      await client.query('BEGIN');
      await client.query('SELECT pg_advisory_xact_lock(hashtext($1))', [id.toLowerCase()]);
      const existing = await client.query('SELECT admin_id = $2 AND request = $3::jsonb AS match FROM stock_postings WHERE id = $1', [id, admin.id, request]);
      if (existing.rowCount) {
        if (!existing.rows[0].match) throw new ConflictException('This stock posting reference has already been used.');
        await client.query('COMMIT');
        return { id };
      }

      let location: string | null = null;
      let officer: string | null = null;
      if (kind === 'transfer' || kind === 'return_to_warehouse') {
        if (!uuid.test(destination)) throw new BadRequestException('Choose a sales officer.');
        const result = await client.query(`SELECT stock_location_id FROM accounts
          WHERE id = $1 AND role = 'officer' AND disabled_at IS NULL AND stock_location_id IS NOT NULL FOR UPDATE`, [destination]);
        if (!result.rowCount) throw new BadRequestException('Choose a sales officer with an assigned stock location.');
        location = result.rows[0].stock_location_id;
        officer = destination;
      } else if (destination) {
        const result = await client.query('SELECT id FROM field_stock_locations WHERE id = $1', [destination]);
        if (!result.rowCount) throw new BadRequestException('Choose an existing stock location.');
        location = destination;
      }
      await client.query(
        'INSERT INTO stock_postings (id, admin_id, location_id, officer_id, kind, note, request) VALUES ($1, $2, $3, $4, $5, $6, $7)',
        [id, admin.id, location, officer, kind, note, request],
      );
      for (const item of items) {
        const { rows: [product] } = await client.query('SELECT pack_size FROM warehouse_products WHERE sku = $1 FOR UPDATE', [item.sku]);
        if (!product) throw new BadRequestException('A selected product no longer exists.');
        const units = item.quantity * (item.unit === 'piece' ? 1 : product.pack_size);
        if (units > maxUnits) throw new BadRequestException('The number of pieces exceeds the supported quantity.');
        if (kind === 'return_to_warehouse') {
          const deducted = await client.query(
            'UPDATE field_stock_balances SET available = available - $3 WHERE location_id = $1 AND sku = $2 AND available >= $3',
            [location, item.sku, units],
          );
          if (!deducted.rowCount) throw new ConflictException(`Insufficient officer stock for ${item.sku}.`);
          const restored = await client.query(
            'UPDATE warehouse_products SET available = available + $2 WHERE sku = $1 AND available <= $3',
            [item.sku, units, maxUnits - units],
          );
          if (!restored.rowCount) throw new ConflictException(`Warehouse stock limit reached for ${item.sku}.`);
        } else {
          if (kind === 'transfer') {
            const result = await client.query(
              'UPDATE warehouse_products SET available = available - $2 WHERE sku = $1 AND available >= $2', [item.sku, units],
            );
            if (!result.rowCount) throw new ConflictException(`Insufficient warehouse stock for ${item.sku}.`);
          }
          if (location) {
            await client.query(`INSERT INTO field_stock_balances (location_id, sku, available) VALUES ($1, $2, $3)
              ON CONFLICT (location_id, sku) DO UPDATE SET available = field_stock_balances.available + EXCLUDED.available`,
            [location, item.sku, units]);
          } else {
            const result = await client.query(
              'UPDATE warehouse_products SET available = available + $2 WHERE sku = $1 AND available <= $3',
              [item.sku, units, maxUnits - units],
            );
            if (!result.rowCount) throw new ConflictException(`Warehouse stock limit reached for ${item.sku}.`);
          }
        }
        await client.query('INSERT INTO stock_posting_lines VALUES ($1, $2, $3)', [id, item.sku, units]);
      }
      await client.query('COMMIT');
      return { id };
    } catch (error) {
      await client.query('ROLLBACK');
      throw error;
    } finally {
      client.release();
    }
  }

  @Get('transfers')
  @Header('Cache-Control', 'no-store')
  async transfers(@Headers('authorization') authorization?: string) {
    await this.requireRole('admin', authorization);
    const [products, latest, officerStockRows] = await Promise.all([
      this.database.pool.query('SELECT sku, name, pack_size AS "packSize", COALESCE(unit_name, \'Carton\') AS "unitName", available FROM warehouse_products ORDER BY name'),
      this.database.pool.query(`
        SELECT * FROM (
          SELECT t.id, a.display_name AS officer, NULL::text AS location, p.name AS product,
            'transfer'::text AS kind, t.quantity::float8 AS quantity, t.posted_at AS "postedAt"
          FROM stock_transfers t JOIN accounts a ON a.id = t.officer_id JOIN warehouse_products p ON p.sku = t.sku
          UNION ALL
          SELECT s.id, a.display_name, l.name, NULL::text, s.kind, sum(i.units)::float8, s.posted_at
          FROM stock_postings s JOIN stock_posting_lines i ON i.posting_id = s.id
          JOIN accounts a ON a.id = s.officer_id JOIN field_stock_locations l ON l.id = s.location_id
          WHERE s.kind IN ('transfer', 'return_to_warehouse') GROUP BY s.id, a.display_name, l.name, s.kind
        ) transfers ORDER BY "postedAt" DESC, id DESC LIMIT 1
      `),
      this.database.pool.query<{
        officerId: string;
        sku: string;
        name: string;
        packSize: number;
        unitName: string;
        available: number;
      }>(`
        SELECT a.id AS "officerId", p.sku, p.name, p.pack_size AS "packSize",
               COALESCE(p.unit_name, 'Carton') AS "unitName", b.available::integer AS available
        FROM field_stock_balances b
        JOIN accounts a ON a.stock_location_id = b.location_id
        JOIN warehouse_products p ON p.sku = b.sku
        WHERE a.role = 'officer' AND a.disabled_at IS NULL AND b.available > 0
        ORDER BY p.name
      `),
    ]);
    const officerStocks: Record<string, { sku: string; name: string; packSize: number; unitName: string; available: number }[]> = {};
    for (const row of officerStockRows.rows) {
      if (!officerStocks[row.officerId]) officerStocks[row.officerId] = [];
      officerStocks[row.officerId].push({
        sku: row.sku,
        name: row.name,
        packSize: row.packSize,
        unitName: row.unitName,
        available: row.available,
      });
    }
    return { products: products.rows, latest: latest.rows[0] ?? null, officerStocks };
  }

  @Post('transfers')
  async post(
    @Headers('authorization') authorization: string | undefined,
    @Body() body?: { officerId?: unknown; sku?: unknown; quantity?: unknown; note?: unknown; id?: unknown },
  ) {
    const admin = await this.requireRole('admin', authorization);
    const { officerId, sku, quantity, note, id = randomUUID() } = body ?? {};
    const uuid = /^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i;
    if (typeof officerId !== 'string' || !uuid.test(officerId) || typeof id !== 'string' || !uuid.test(id) ||
        typeof sku !== 'string' || !sku || sku.length > 100 || typeof quantity !== 'number' ||
        !Number.isInteger(quantity) || quantity < 1 || quantity > 2147483647 ||
        typeof note !== 'string' || note.length > 250 || note.includes('\0')) {
      throw new BadRequestException('Choose an officer and product, and enter a valid quantity and note.');
    }

    const client = await this.database.pool.connect();
    try {
      await client.query('BEGIN');
      await client.query('SELECT pg_advisory_xact_lock(hashtext($1))', [id.toLowerCase()]);
      const { rows: [existing] } = await client.query(
        'SELECT officer_id, admin_id, sku, quantity, note FROM stock_transfers WHERE id = $1', [id],
      );
      if (existing) {
        if (existing.officer_id !== officerId.toLowerCase() || existing.admin_id !== admin.id ||
            existing.sku !== sku || existing.quantity !== quantity || existing.note !== note) {
          throw new ConflictException('This transfer reference has already been used.');
        }
      } else {
        const officer = await client.query("SELECT id FROM accounts WHERE id = $1 AND role = 'officer'", [officerId]);
        if (!officer.rowCount) throw new BadRequestException('Choose an existing sales officer.');
        const changed = await client.query(
          'UPDATE warehouse_products SET available = available - $2 WHERE sku = $1 AND available >= $2',
          [sku, quantity],
        );
        if (!changed.rowCount) throw new ConflictException('The requested quantity is no longer available.');
        await client.query(
          'INSERT INTO stock_transfers (id, officer_id, admin_id, sku, quantity, note) VALUES ($1, $2, $3, $4, $5, $6)',
          [id, officerId, admin.id, sku, quantity, note],
        );
      }
      await client.query('COMMIT');
      return { id };
    } catch (error) {
      await client.query('ROLLBACK');
      throw error;
    } finally {
      client.release();
    }
  }

  @Get('mobile/stock')
  @Header('Cache-Control', 'no-store')
  async assignedStock(@Headers('authorization') authorization?: string) {
    const officer = await this.requireRole('officer', authorization);
    const { rows } = await this.database.pool.query(`
      WITH quantities AS (
        SELECT sku, quantity AS units FROM stock_transfers WHERE officer_id = $1
        UNION ALL
        SELECT l.sku, -l.legacy_units FROM invoice_lines l
        JOIN invoices i ON i.id = l.invoice_id WHERE i.officer_id = $1 AND l.legacy_units > 0
        UNION ALL
        SELECT b.sku, b.available FROM field_stock_balances b
        JOIN accounts a ON a.stock_location_id = b.location_id WHERE a.id = $1 AND a.disabled_at IS NULL
      )
      SELECT p.sku, p.name, sum(q.units)::text AS quantity, p.price_cents AS "priceCents"
      FROM quantities q JOIN warehouse_products p ON p.sku = q.sku
      GROUP BY p.sku, p.name, p.price_cents HAVING sum(q.units) > 0 ORDER BY p.name
    `, [officer.id]);
    return rows;
  }

  @Get('settings/company')
  @Header('Cache-Control', 'no-store')
  async getCompanySettings(@Headers('authorization') authorization?: string) {
    await this.accounts.currentAccount(authorization);
    const { rows: [row] } = await this.database.pool.query<{ companyName: string; address: string; phone: string }>(
      'SELECT company_name AS "companyName", address, phone FROM company_settings WHERE id = 1',
    );
    return row ?? { companyName: 'COSMO STOCK MANAGEMENT', address: '', phone: '' };
  }

  @Patch('settings/company')
  @Header('Cache-Control', 'no-store')
  async updateCompanySettings(
    @Headers('authorization') authorization: string | undefined,
    @Body() body?: { companyName?: unknown; address?: unknown; phone?: unknown },
  ) {
    await this.requireRole('admin', authorization);
    const companyName = typeof body?.companyName === 'string' && body.companyName.trim()
      ? body.companyName.trim().slice(0, 80)
      : 'COSMO STOCK MANAGEMENT';
    const address = typeof body?.address === 'string' ? body.address.trim().slice(0, 140) : '';
    const phone = typeof body?.phone === 'string' ? body.phone.trim().slice(0, 40) : '';
    const { rows: [row] } = await this.database.pool.query<{ companyName: string; address: string; phone: string }>(
      `INSERT INTO company_settings (id, company_name, address, phone)
       VALUES (1, $1, $2, $3)
       ON CONFLICT (id) DO UPDATE SET company_name = EXCLUDED.company_name, address = EXCLUDED.address, phone = EXCLUDED.phone
       RETURNING company_name AS "companyName", address, phone`,
      [companyName, address, phone],
    );
    return row;
  }

  private async requireRole(role: 'admin' | 'officer', authorization?: string) {
    const account = await this.accounts.currentAccount(authorization);
    if (account.role !== role) throw new ForbiddenException('This operation requires a different account role.');
    return account;
  }
}
