import {
  BadRequestException, Body, ConflictException, Controller, ForbiddenException,
  Get, Header, Headers, NotFoundException, Param, ParseUUIDPipe, Post, Query,
} from '@nestjs/common';
import type { PoolClient } from 'pg';
import { AccountsService } from './accounts.service';
import { DatabaseService } from './database.service';
import {
  cleanText, invoiceSummaryColumns, isSafeInt, moneyLimit, parseIsoDate,
  readSaleLines, requireUuid, SalesService, stockLimit, type SaleInput,
} from './sales.service';

@Controller()
export class SalesController {
  constructor(
    private readonly accounts: AccountsService,
    private readonly database: DatabaseService,
    private readonly salesService: SalesService,
  ) {}

  @Post('products/:sku/price')
  async price(@Headers('authorization') authorization: string | undefined, @Param('sku') sku: string, @Body() body?: { priceCents?: unknown }) {
    await this.admin(authorization);
    if (!isSafeInt(body?.priceCents, 1, stockLimit)) throw new BadRequestException('Enter a valid price in cents.');
    const result = await this.database.pool.query('UPDATE warehouse_products SET price_cents = $2 WHERE sku = $1', [sku, body.priceCents]);
    if (!result.rowCount) throw new NotFoundException('Product not found.');
    return { sku, priceCents: body.priceCents };
  }

  @Post('sales')
  async sell(@Headers('authorization') authorization: string | undefined, @Body() body?: SaleInput) {
    const officer = await this.accounts.currentAccount(authorization);
    if (officer.role !== 'officer') throw new ForbiddenException('Officer access required.');
    return this.salesService.recordSale(officer, body);
  }

  @Get('sales')
  @Header('Cache-Control', 'no-store')
  async list(@Headers('authorization') authorization: string | undefined,
    @Query('q') q?: string, @Query('day') day?: string, @Query('officer') officer?: string,
    @Query('method') method?: string, @Query('area') area?: string, @Query('page') page?: string) {
    await this.admin(authorization);
    const pageNumber = Math.min(10000, Math.max(1, Math.trunc(Number(page)) || 1));
    const { rows } = await this.database.pool.query(`SELECT ${invoiceSummaryColumns}, count(*) OVER()::integer AS count
      FROM invoice_summary
      WHERE ($1 = '' OR strpos(lower(concat(COALESCE(receipt_ref, 'INV-' || lpad(number::text, greatest(5, length(number::text)), '0')), ' ', shop, ' ', route)), lower($1)) > 0)
        AND ($2 = '' OR to_char(posted_at AT TIME ZONE 'Asia/Colombo', 'YYYY-MM-DD') = $2)
        AND ($3 = '' OR officer_id::text = $3 OR recovery_officer_id::text = $3) AND ($4 = '' OR method = $4) AND ($5 = '' OR area = $5)
      ORDER BY posted_at DESC, number DESC LIMIT 25 OFFSET $6`,
    [cleanText(q), parseIsoDate(day), cleanText(officer), cleanText(method), cleanText(area), (pageNumber - 1) * 25]);
    return { invoices: rows, total: rows[0]?.count ?? 0, page: pageNumber };
  }

  @Get('reports')
  @Header('Cache-Control', 'no-store')
  async reports(@Headers('authorization') authorization: string | undefined,
    @Query('from') from?: string, @Query('to') to?: string, @Query('route') route?: string) {
    await this.admin(authorization);
    const start = parseIsoDate(from);
    const end = parseIsoDate(to);
    if (!start || !end || start > end || Date.parse(end) - Date.parse(start) > 366 * 86400000) {
      throw new BadRequestException('Select a valid reporting period up to one year.');
    }
    const values = [start, end, cleanText(route)];
    const daily = await this.database.pool.query(`
      WITH events AS (
        SELECT (i.posted_at AT TIME ZONE 'Asia/Colombo')::date AS day, i.officer_id, i.salesperson, i.route,
          1 AS invoices, i.total AS gross, 0 AS returned, 0 AS collected, i.total AS outstanding,
          CASE WHEN i.method = 'cash' THEN i.total ELSE 0 END AS cash,
          CASE WHEN i.method = 'credit' THEN i.total ELSE 0 END AS credit
        FROM invoices i
        UNION ALL
        SELECT (COALESCE(p.collected_at, p.posted_at) AT TIME ZONE 'Asia/Colombo')::date, i.officer_id, i.salesperson, i.route,
          0, 0, 0, p.amount, -p.amount, 0, 0
        FROM invoice_payments p JOIN invoices i ON i.id = p.invoice_id
        UNION ALL
        SELECT (r.posted_at AT TIME ZONE 'Asia/Colombo')::date, i.officer_id, i.salesperson, i.route,
          0, 0, r.amount, -r.refund, r.refund - r.amount, 0, 0
        FROM sale_returns r JOIN invoices i ON i.id = r.invoice_id
      )
      SELECT CASE WHEN grouping(day) = 0 THEN day::text END AS day,
        CASE WHEN grouping(officer_id) = 0 THEN officer_id END AS "officerId",
        max(salesperson) AS salesperson, max(route) AS route,
        COALESCE(sum(invoices) FILTER (WHERE day >= $1::date),0)::text AS invoices,
        COALESCE(sum(gross) FILTER (WHERE day >= $1::date),0)::text AS gross,
        COALESCE(sum(returned) FILTER (WHERE day >= $1::date),0)::text AS returned,
        COALESCE(sum(collected) FILTER (WHERE day >= $1::date),0)::text AS collected,
        COALESCE(sum(cash) FILTER (WHERE day >= $1::date),0)::text AS cash,
        COALESCE(sum(credit) FILTER (WHERE day >= $1::date),0)::text AS credit,
        COALESCE(sum(outstanding),0)::text AS outstanding
      FROM events WHERE day <= $2::date AND ($3 = '' OR route = $3)
      GROUP BY GROUPING SETS ((day),(officer_id),())
      HAVING grouping(day) = 1 OR day >= $1::date
      ORDER BY day DESC NULLS LAST`, values);
    const routes = await this.database.pool.query<{ route: string }>("SELECT DISTINCT route FROM invoices WHERE route <> '' ORDER BY route");
    return { rows: daily.rows, routes: routes.rows.map(({ route }) => route) };
  }

  @Get('sales/:id')
  @Header('Cache-Control', 'no-store')
  async get(@Headers('authorization') authorization: string | undefined, @Param('id', ParseUUIDPipe) invoiceId: string) {
    return this.salesService.getReceipt(invoiceId, await this.accounts.currentAccount(authorization));
  }

  @Post('sales/:id/collections')
  async collect(@Headers('authorization') authorization: string | undefined, @Param('id', ParseUUIDPipe) invoiceId: string,
    @Body() body?: { id?: unknown; amountCents?: unknown; method?: unknown; collectedAt?: unknown }) {
    const actor = await this.accounts.currentAccount(authorization);
    return this.salesService.recordCollection(actor, invoiceId, body);
  }

  @Post('sales/:id/assign-recovery')
  async assignRecovery(@Headers('authorization') authorization: string | undefined, @Param('id', ParseUUIDPipe) invoiceId: string,
    @Body() body?: { officerId?: unknown }) {
    const admin = await this.admin(authorization);
    return this.salesService.assignRecoveryOfficer(admin, invoiceId, body?.officerId);
  }

  @Post('sales/:id/returns')
  async returnItems(@Headers('authorization') authorization: string | undefined, @Param('id', ParseUUIDPipe) invoiceId: string,
    @Body() body?: { id?: unknown; note?: unknown; lines?: unknown }) {
    const admin = await this.admin(authorization);
    const returnId = requireUuid(body?.id);
    const note = cleanText(body?.note, 250);
    const lines = readSaleLines(body?.lines).map(({ sku, quantity, condition }) => {
      if (condition !== 'sellable' && condition !== 'damaged') throw new BadRequestException('Choose a condition for every returned item.');
      return { sku, quantity, condition };
    });
    const request = JSON.stringify({ note, lines });
    await this.salesService.transaction(async (client) => {
      await this.lockInvoice(client, invoiceId);
      const replay = await client.query('SELECT invoice_id = $2 AND actor_id = $3 AND request = $4::jsonb AS same FROM sale_returns WHERE id = $1',
        [returnId, invoiceId, admin.id, request]);
      if (replay.rowCount) {
        if (!replay.rows[0].same) throw new ConflictException('This return ID has already been used.');
        return;
      }
      const { rows: [invoice] } = await client.query('SELECT outstanding, location_id FROM invoice_summary WHERE id = $1', [invoiceId]);
      const sold = await this.salesService.invoiceLines(client, invoiceId);
      let amount = 0n;
      for (const line of lines) {
        const original = sold.find((item) => item.sku === line.sku);
        if (!original || BigInt(original.quantity) - BigInt(original.returned) < BigInt(line.quantity)) {
          throw new ConflictException(`Return quantity exceeds the remaining sold quantity for ${line.sku}.`);
        }
        amount += BigInt(line.quantity) * BigInt(original.priceCents);
      }
      const refund = amount > BigInt(invoice.outstanding) ? amount - BigInt(invoice.outstanding) : 0n;
      const inserted = await client.query(`INSERT INTO sale_returns (id,invoice_id,actor_id,amount,refund,note,request)
        VALUES ($1,$2,$3,$4,$5,$6,$7) ON CONFLICT (id) DO NOTHING`,
      [returnId, invoiceId, admin.id, amount.toString(), refund.toString(), note, request]);
      if (!inserted.rowCount) throw new ConflictException('This return ID has already been used.');
      for (const line of lines) {
        await client.query('INSERT INTO sale_return_lines VALUES ($1,$2,$3,$4)', [returnId, line.sku, line.quantity, line.condition]);
        await client.query(`INSERT INTO field_stock_balances (location_id,sku,available,damaged)
          VALUES ($1,$2,$3,$4) ON CONFLICT (location_id,sku) DO UPDATE
          SET available = field_stock_balances.available + EXCLUDED.available,
              damaged = field_stock_balances.damaged + EXCLUDED.damaged`,
        [invoice.location_id, line.sku, line.condition === 'sellable' ? line.quantity : 0, line.condition === 'damaged' ? line.quantity : 0]);
      }
    });
    return this.salesService.getReceipt(invoiceId, admin);
  }

  private async lockInvoice(client: PoolClient, invoiceId: string) {
    const row = await client.query('SELECT id FROM invoices WHERE id = $1 FOR UPDATE', [invoiceId]);
    if (!row.rowCount) throw new NotFoundException('Invoice not found.');
  }

  private async admin(authorization?: string) {
    const account = await this.accounts.currentAccount(authorization);
    if (account.role !== 'admin') throw new ForbiddenException('Admin access required.');
    return account;
  }
}
