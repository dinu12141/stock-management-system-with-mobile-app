import { randomUUID } from 'node:crypto';
import {
  BadRequestException, ConflictException, Controller, ForbiddenException, Header,
  Headers, NotFoundException, Param, ParseUUIDPipe, Post, UploadedFile, UseInterceptors,
} from '@nestjs/common';
import { FileInterceptor } from '@nestjs/platform-express';
import { parse } from 'csv-parse/sync';
import { readSheet } from 'read-excel-file/node';
import { AccountsService } from './accounts.service';
import { DatabaseService } from './database.service';

type ImportFile = { originalname: string; buffer: Buffer };
type ImportProduct = { sku: string; name: string; packSize: number; barcode: string | null; category: string | null; matched?: boolean };
const columns = ['sku', 'name', 'pack_size', 'barcode', 'category'];

@Controller('imports')
export class CatalogImportController {
  constructor(private readonly accounts: AccountsService, private readonly database: DatabaseService) {}

  @Post('preview')
  @Header('Cache-Control', 'no-store')
  @UseInterceptors(FileInterceptor('file', { limits: { fileSize: 5 * 1024 * 1024, files: 1, fields: 0 } }))
  async preview(@Headers('authorization') authorization: string | undefined, @UploadedFile() file?: ImportFile) {
    const admin = await this.requireAdmin(authorization);
    if (!file || !/\.(csv|xlsx)$/i.test(file.originalname)) {
      throw new BadRequestException('Choose a CSV or XLSX file.');
    }
    let rows: unknown[][];
    try {
      rows = /\.xlsx$/i.test(file.originalname)
        ? await readSheet(file.buffer)
        : parse(file.buffer, { bom: true, relax_column_count: true, max_record_size: 4096, to: 20002 });
    } catch {
      throw new BadRequestException('The file could not be read. Check the format and try again.');
    }
    const [header = [], ...data] = rows;
    const headings = header.map((cell) => typeof cell === 'string' ? cell.trim().toLowerCase() : '');
    if (new Set(headings).size !== headings.length || !columns.slice(0, 3).every((name) => headings.includes(name))) {
      throw new BadRequestException('Include unique sku, name and pack_size columns. Barcode and category are optional.');
    }
    if (data.length > 20000) throw new BadRequestException('Files can contain up to 20,000 product rows.');
    const indexes = columns.map((name) => headings.indexOf(name));
    const existing = await this.database.pool.query<ImportProduct>('SELECT sku, name, pack_size AS "packSize", barcode, category FROM warehouse_products');
    const prevSkus = new Map(existing.rows.map(product => [product.sku.toLowerCase(), product]));
    const prevBarcodes = new Map(existing.rows.map(product => [product.barcode, product.sku]));
    const skus = new Set<string>();
    const barcodes = new Set<string>();
    const products: ImportProduct[] = [];
    const errors: { row: number; identifier: string; issue: string; action: string }[] = [];
    let matched = 0;
    for (const [index, row] of data.entries()) {
      if (row.every((cell) => cell == null || cell === '')) continue;
      const [skuValue, nameValue, sizeValue, barcodeValue, categoryValue] = indexes.map((column) => row[column]);
      const text = (cell: unknown) => typeof cell === 'string' ? cell.trim() : '';
      const sku = text(skuValue);
      const name = text(nameValue);
      const barcode = text(barcodeValue);
      const category = text(categoryValue);
      const packSize = Number(sizeValue);
      const skuKey = sku.toLowerCase();
      const current = prevSkus.get(skuKey);
      const finalBarcode = barcode || current?.barcode || null;
      const problem = (issue: string, action: string) => errors.push({row:index + 2, identifier:sku || barcode, issue, action});
      if (!sku || sku.length > 100 || !name || name.length > 200 || barcode.length > 100 ||
          category.length > 100 || [sku, name, barcode, category].some((cell) => cell.includes('\0')) ||
          (barcodeValue != null && typeof barcodeValue !== 'string') ||
          (categoryValue != null && typeof categoryValue !== 'string') ||
          (typeof sizeValue !== 'number' && (typeof sizeValue !== 'string' || !/^\d+$/.test(sizeValue.trim()))) ||
          !Number.isInteger(packSize) || packSize < 1 || packSize > 2147483647) {
        problem('Invalid product fields', 'Use text for SKU and barcode, and a positive whole pack size');
      } else if (skus.has(skuKey)) {
        problem('Duplicate SKU in uploaded file', 'Keep one row per SKU');
      } else if (current && current.packSize !== packSize) {
        problem('Pack size differs from the catalog', 'Keep the current pack size for this SKU');
      } else if (finalBarcode && ((prevBarcodes.has(finalBarcode) && prevBarcodes.get(finalBarcode) !== current?.sku) || barcodes.has(finalBarcode))) {
        problem('Barcode already assigned', 'Check the product mapping');
      } else {
        skus.add(skuKey);
        if (finalBarcode) barcodes.add(finalBarcode);
        if (current) matched++;
        products.push({ sku: current?.sku ?? sku, name, packSize, barcode: barcode || null, category: category || null, matched: Boolean(current) });
      }
    }
    const id = randomUUID();
    if (products.length) {
      await this.database.pool.query('INSERT INTO catalog_imports (id, admin_id, products) VALUES ($1, $2, $3)', [id, admin.id, JSON.stringify(products)]);
    }
    return { id, newItems: products.length - matched, matched, errors };
  }

  @Post(':id/apply')
  async apply(@Headers('authorization') authorization: string | undefined, @Param('id', ParseUUIDPipe) id: string) {
    const admin = await this.requireAdmin(authorization);
    const client = await this.database.pool.connect();
    try {
      await client.query('BEGIN');
      const result = await client.query<{ products: ImportProduct[]; applied_at: Date | null; fresh: boolean }>(
        "SELECT products, applied_at, created_at > now() - interval '24 hours' AS fresh FROM catalog_imports WHERE id = $1 AND admin_id = $2 FOR UPDATE",
        [id, admin.id],
      );
      const batch = result.rows[0];
      if (!batch || (!batch.applied_at && !batch.fresh)) throw new NotFoundException('Import preview expired. Upload the file again.');
      if (!batch.applied_at) {
        await client.query('LOCK TABLE warehouse_products IN SHARE ROW EXCLUSIVE MODE');
        const products = JSON.stringify(batch.products);
        const stale = await client.query(`
          SELECT 1 FROM jsonb_to_recordset($1::jsonb)
            AS p(sku text, "packSize" integer, barcode text, matched boolean)
          WHERE (p.matched AND NOT EXISTS (SELECT 1 FROM warehouse_products w WHERE w.sku = p.sku AND w.pack_size = p."packSize"))
            OR (p.barcode IS NOT NULL AND EXISTS (SELECT 1 FROM warehouse_products w WHERE w.barcode = p.barcode AND w.sku <> p.sku))
          LIMIT 1`, [products]);
        if (stale.rowCount) throw new ConflictException('The catalog changed since validation. Upload the file to validate it again.');
        const updated = await client.query(`
          UPDATE warehouse_products w
          SET name = p.name, barcode = COALESCE(p.barcode, w.barcode), category = COALESCE(p.category, w.category)
          FROM jsonb_to_recordset($1::jsonb) AS p(sku text, name text, barcode text, category text, matched boolean)
          WHERE p.matched AND w.sku = p.sku`, [products]);
        const inserted = await client.query(`
          INSERT INTO warehouse_products (sku, name, pack_size, available, barcode, category)
          SELECT p.sku, p.name, p."packSize", 0, p.barcode, p.category
          FROM jsonb_to_recordset($1::jsonb) AS p(sku text, name text, "packSize" integer, barcode text, category text, matched boolean)
          WHERE NOT COALESCE(p.matched, false)
            AND NOT EXISTS (SELECT 1 FROM warehouse_products existing WHERE lower(existing.sku) = lower(p.sku))
          ON CONFLICT DO NOTHING`, [products]);
        if ((inserted.rowCount ?? 0) + (updated.rowCount ?? 0) !== batch.products.length) {
          throw new ConflictException('The catalog changed since validation. Upload the file to validate it again.');
        }
        await client.query('UPDATE catalog_imports SET applied_at = now() WHERE id = $1', [id]);
      }
      await client.query('COMMIT');
      return { imported: batch.products.length };
    } catch (error) {
      await client.query('ROLLBACK');
      throw error;
    } finally {
      client.release();
    }
  }

  private async requireAdmin(authorization?: string) {
    const account = await this.accounts.currentAccount(authorization);
    if (account.role !== 'admin') throw new ForbiddenException('Admin access required.');
    return account;
  }
}
