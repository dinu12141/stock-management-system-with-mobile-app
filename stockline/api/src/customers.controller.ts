import { BadRequestException, Body, ConflictException, Controller, Delete, ForbiddenException, Get, Header, Headers, Param, Patch, Post, Query } from '@nestjs/common';
import { AccountsService } from './accounts.service';
import { DatabaseService } from './database.service';

const uuid = /^[a-f0-9]{8}-(?:[a-f0-9]{4}-){3}[a-f0-9]{12}$/i;

@Controller('customers')
export class CustomersController {
  constructor(private readonly accounts: AccountsService, private readonly database: DatabaseService) {}

  @Get()
  @Header('Cache-Control', 'no-store')
  async list(
    @Headers('authorization') authorization: string | undefined,
    @Query('q') query?: string, @Query('area') requestedArea?: string, @Query('route') requestedRoute?: string,
    @Query('officer') requestedOfficer?: string, @Query('page') requestedPage?: string,
  ) {
    const account = await this.accounts.currentAccount(authorization);
    const q = this.text(query);
    const area = this.text(requestedArea);
    const route = this.text(requestedRoute);
    const officer = account.role === 'officer' ? account.id : this.text(requestedOfficer);
    const page = Math.min(10000, Math.max(1, Math.trunc(Number(requestedPage)) || 1));
    const result = await this.database.pool.query(`
      SELECT c.id, COALESCE(c.customer_code, '') AS "customerCode", c.shop_name AS "shopName", c.owner_name AS "ownerName",
        COALESCE(c.route_name, '') AS "routeName", c.area, c.phone,
        a.display_name AS "addedBy", c.created_at AS "createdAt", count(*) OVER()::text AS total
      FROM customers c JOIN accounts a ON a.id = c.officer_id
      WHERE ($1 = '' OR strpos(lower(c.shop_name),lower($1)) > 0 OR strpos(lower(c.owner_name),lower($1)) > 0
        OR strpos(lower(COALESCE(c.customer_code, '')), lower($1)) > 0
        OR strpos(lower(COALESCE(c.route_name, '')), lower($1)) > 0
        OR ($2 <> '' AND strpos(regexp_replace(c.phone, '[^0-9]', '', 'g'), $2) > 0))
      AND ($3 = '' OR c.area = $3) AND ($4 = '' OR c.officer_id::text = $4)
      AND ($6 = '' OR lower(COALESCE(c.route_name, '')) = lower($6))
      ORDER BY
        CASE WHEN COALESCE(trim(c.customer_code), '') <> '' THEN 0 ELSE 1 END,
        CASE WHEN regexp_replace(COALESCE(c.customer_code, ''), '[^0-9]', '', 'g') ~ '^[0-9]{1,15}$'
          THEN regexp_replace(COALESCE(c.customer_code, ''), '[^0-9]', '', 'g')::bigint
          ELSE 9223372036854775807
        END ASC,
        lower(COALESCE(c.customer_code, '')) ASC,
        lower(c.shop_name) ASC,
        c.created_at ASC,
        c.id
      LIMIT 25 OFFSET $5
    `, [q, /^[+0-9(). -]+$/.test(q) ? q.replace(/\D/g, '') : '', area, officer, (page - 1) * 25, route]);
    return { customers: result.rows, page, total: Number(result.rows[0]?.total ?? 0) };
  }

  @Get('options')
  @Header('Cache-Control', 'no-store')
  async options(@Headers('authorization') authorization?: string) {
    const account = await this.accounts.currentAccount(authorization);
    if (account.role !== 'admin') throw new ForbiddenException('Admin access required.');
    const [areas, officers, routes] = await Promise.all([
      this.database.pool.query<{ area: string }>("SELECT DISTINCT area FROM customers WHERE area <> '' ORDER BY area"),
      this.database.pool.query(`SELECT DISTINCT a.id, a.display_name AS name FROM accounts a
        JOIN customers c ON c.officer_id = a.id ORDER BY name`),
      this.database.pool.query<{ name: string }>('SELECT name FROM sales_routes ORDER BY lower(name), name'),
    ]);
    return { areas: areas.rows.map(({ area }) => area), officers: officers.rows, routes: routes.rows.map((r) => r.name) };
  }

  @Post()
  async register(
    @Headers('authorization') authorization: string | undefined,
    @Body() body?: { id?: unknown; customerCode?: unknown; routeName?: unknown; shopName?: unknown; ownerName?: unknown; area?: unknown; phone?: unknown },
  ) {
    const officer = await this.accounts.currentAccount(authorization);
    if (officer.role !== 'officer') throw new ForbiddenException('Officer access required.');
    const id = body?.id;
    const customerCode = typeof body?.customerCode === 'string' ? body.customerCode.trim().slice(0, 40) : '';
    const routeName = typeof body?.routeName === 'string' ? body.routeName.trim().slice(0, 100) : '';
    const [shopName, ownerName, area, phone] = [body?.shopName, body?.ownerName ?? '', body?.area ?? '', body?.phone]
      .map((value) => typeof value === 'string' ? value.trim() : null);
    if (typeof id !== 'string' || !uuid.test(id) || !shopName || !phone ||
        customerCode.includes('\0') || routeName.includes('\0') ||
        [shopName, ownerName, area, phone].some((value) => value === null || value.length > 100 || value.includes('\0')) ||
        !/^\+?[0-9() .-]+$/.test(phone) || !/^\d{7,15}$/.test(phone.replace(/\D/g, ''))) {
      throw new BadRequestException('Enter a valid shop name and phone number.');
    }
    const inserted = await this.database.pool.query(`
      INSERT INTO customers (id, officer_id, customer_code, route_name, shop_name, owner_name, area, phone)
      VALUES ($1, $2, $3, $4, $5, $6, $7, $8) ON CONFLICT (id) DO NOTHING RETURNING id
    `, [id, officer.id, customerCode, routeName, shopName, ownerName, area, phone]);
    if (!inserted.rowCount) {
      const replay = await this.database.pool.query(`
        SELECT id FROM customers WHERE id = $1 AND officer_id = $2 AND
          shop_name = $3 AND owner_name = $4 AND area = $5 AND phone = $6
      `, [id, officer.id, shopName, ownerName, area, phone]);
      if (!replay.rowCount) throw new ConflictException('This customer reference has already been used.');
    }
    return { id };
  }

  @Patch(':id')
  @Header('Cache-Control', 'no-store')
  async update(
    @Headers('authorization') authorization: string | undefined,
    @Param('id') id: string,
    @Body() body?: { customerCode?: unknown; routeName?: unknown; shopName?: unknown; ownerName?: unknown; area?: unknown; phone?: unknown },
  ) {
    const account = await this.accounts.currentAccount(authorization);
    if (account.role !== 'admin') throw new ForbiddenException('Admin access required.');
    if (!uuid.test(id)) throw new BadRequestException('Invalid customer ID.');
    const customerCode = typeof body?.customerCode === 'string' ? body.customerCode.trim().slice(0, 40) : '';
    const routeName = typeof body?.routeName === 'string' ? body.routeName.trim().slice(0, 100) : '';
    const [shopName, ownerName, area, phone] = [body?.shopName, body?.ownerName ?? '', body?.area ?? '', body?.phone]
      .map((value) => typeof value === 'string' ? value.trim() : null);
    if (!shopName || !phone || customerCode.includes('\0') || routeName.includes('\0') ||
        [shopName, ownerName, area, phone].some((value) => value === null || value.length > 100 || value.includes('\0')) ||
        !/^\+?[0-9() .-]+$/.test(phone) || !/^\d{7,15}$/.test(phone.replace(/\D/g, ''))) {
      throw new BadRequestException('Enter a valid shop name and phone number.');
    }
    const { rows: [updated] } = await this.database.pool.query(`
      UPDATE customers
      SET customer_code = $2, route_name = $3, shop_name = $4, owner_name = $5, area = $6, phone = $7
      WHERE id = $1
      RETURNING id, COALESCE(customer_code, '') AS "customerCode", COALESCE(route_name, '') AS "routeName", shop_name AS "shopName", owner_name AS "ownerName", area, phone
    `, [id, customerCode, routeName, shopName, ownerName, area, phone]);
    if (!updated) throw new BadRequestException('Customer not found.');
    return updated;
  }

  @Delete(':id')
  @Header('Cache-Control', 'no-store')
  async remove(
    @Headers('authorization') authorization: string | undefined,
    @Param('id') id: string,
  ) {
    const account = await this.accounts.currentAccount(authorization);
    if (account.role !== 'admin') throw new ForbiddenException('Admin access required.');
    if (!uuid.test(id)) throw new BadRequestException('Invalid customer ID.');
    const { rows: [invoiceRef] } = await this.database.pool.query<{ count: string }>(
      'SELECT COUNT(*)::text AS count FROM invoices WHERE customer_id = $1',
      [id],
    );
    if (Number(invoiceRef?.count ?? 0) > 0) {
      throw new ConflictException('Cannot delete a customer with existing invoices.');
    }
    const deleted = await this.database.pool.query('DELETE FROM customers WHERE id = $1 RETURNING id', [id]);
    if (!deleted.rowCount) throw new BadRequestException('Customer not found.');
    return { id };
  }

  private text(value: unknown) {
    return typeof value === 'string' ? value.trim().slice(0, 100).replaceAll('\0', '') : '';
  }
}
