import { BadRequestException, Body, ConflictException, Controller, ForbiddenException, Get, Header, Headers, Post, Query } from '@nestjs/common';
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
    @Query('q') query?: string, @Query('area') requestedArea?: string,
    @Query('officer') requestedOfficer?: string, @Query('page') requestedPage?: string,
  ) {
    const account = await this.accounts.currentAccount(authorization);
    const q = this.text(query);
    const area = this.text(requestedArea);
    const officer = account.role === 'officer' ? account.id : this.text(requestedOfficer);
    const page = Math.min(10000, Math.max(1, Math.trunc(Number(requestedPage)) || 1));
    const result = await this.database.pool.query(`
      SELECT c.id, c.shop_name AS "shopName", c.owner_name AS "ownerName", c.area, c.phone,
        a.display_name AS "addedBy", c.created_at AS "createdAt", count(*) OVER()::text AS total
      FROM customers c JOIN accounts a ON a.id = c.officer_id
      WHERE ($1 = '' OR strpos(lower(c.shop_name),lower($1)) > 0 OR strpos(lower(c.owner_name),lower($1)) > 0
        OR ($2 <> '' AND strpos(regexp_replace(c.phone, '[^0-9]', '', 'g'), $2) > 0))
      AND ($3 = '' OR c.area = $3) AND ($4 = '' OR c.officer_id::text = $4)
      ORDER BY c.created_at DESC, c.id LIMIT 25 OFFSET $5
    `, [q, /^[+0-9(). -]+$/.test(q) ? q.replace(/\D/g, '') : '', area, officer, (page - 1) * 25]);
    return { customers: result.rows, page, total: Number(result.rows[0]?.total ?? 0) };
  }

  @Get('options')
  @Header('Cache-Control', 'no-store')
  async options(@Headers('authorization') authorization?: string) {
    const account = await this.accounts.currentAccount(authorization);
    if (account.role !== 'admin') throw new ForbiddenException('Admin access required.');
    const [areas, officers] = await Promise.all([
      this.database.pool.query<{ area: string }>("SELECT DISTINCT area FROM customers WHERE area <> '' ORDER BY area"),
      this.database.pool.query(`SELECT DISTINCT a.id, a.display_name AS name FROM accounts a
        JOIN customers c ON c.officer_id = a.id ORDER BY name`),
    ]);
    return { areas: areas.rows.map(({ area }) => area), officers: officers.rows };
  }

  @Post()
  async register(
    @Headers('authorization') authorization: string | undefined,
    @Body() body?: { id?: unknown; shopName?: unknown; ownerName?: unknown; area?: unknown; phone?: unknown },
  ) {
    const officer = await this.accounts.currentAccount(authorization);
    if (officer.role !== 'officer') throw new ForbiddenException('Officer access required.');
    const id = body?.id;
    const [shopName, ownerName, area, phone] = [body?.shopName, body?.ownerName ?? '', body?.area ?? '', body?.phone]
      .map((value) => typeof value === 'string' ? value.trim() : null);
    if (typeof id !== 'string' || !uuid.test(id) || !shopName || !phone ||
        [shopName, ownerName, area, phone].some((value) => value === null || value.length > 100 || value.includes('\0')) ||
        !/^\+?[0-9() .-]+$/.test(phone) || !/^\d{7,15}$/.test(phone.replace(/\D/g, ''))) {
      throw new BadRequestException('Enter a valid shop name and phone number.');
    }
    const inserted = await this.database.pool.query(`
      INSERT INTO customers (id, officer_id, shop_name, owner_name, area, phone)
      VALUES ($1, $2, $3, $4, $5, $6) ON CONFLICT (id) DO NOTHING RETURNING id
    `, [id, officer.id, shopName, ownerName, area, phone]);
    if (!inserted.rowCount) {
      const replay = await this.database.pool.query(`
        SELECT id FROM customers WHERE id = $1 AND officer_id = $2 AND
          shop_name = $3 AND owner_name = $4 AND area = $5 AND phone = $6
      `, [id, officer.id, shopName, ownerName, area, phone]);
      if (!replay.rowCount) throw new ConflictException('This customer reference has already been used.');
    }
    return { id };
  }

  private text(value: unknown) {
    return typeof value === 'string' ? value.trim().slice(0, 100).replaceAll('\0', '') : '';
  }
}
