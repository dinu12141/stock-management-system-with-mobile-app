import { randomUUID } from 'node:crypto';
import { existsSync } from 'node:fs';
import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { Injectable, Logger, OnApplicationShutdown } from '@nestjs/common';
import { Pool } from 'pg';
import { hashPassword, normalizeUsername, readPassword } from './credentials';

@Injectable()
export class DatabaseService implements OnApplicationShutdown {
  readonly pool: Pool;
  private initPromise?: Promise<void>;

  constructor() {
    const connectionString = process.env.DATABASE_URL;
    if (!connectionString) throw new Error('DATABASE_URL is required.');
    const isLocal = /localhost|127\.0\.0\.1|\[::1\]/i.test(connectionString);
    this.pool = new Pool({
      connectionString,
      connectionTimeoutMillis: 10000,
      idleTimeoutMillis: 30000,
      keepAlive: true,
      keepAliveInitialDelayMillis: 10000,
      max: process.env.VERCEL ? 5 : 10,
      ssl: isLocal ? undefined : { rejectUnauthorized: false },
    });
    const logger = new Logger(DatabaseService.name);
    this.pool.on('error', (error) => logger.error('Idle PostgreSQL connection failed.', error.stack));
  }

  initialize(): Promise<void> {
    if (!this.initPromise) {
      this.initPromise = this.runInitialize().catch((error) => {
        this.initPromise = undefined;
        throw error;
      });
    }
    return this.initPromise;
  }

  private async runInitialize() {
    const migrations = ['001_accounts', '002_stock_transfers', '003_officer_setup', '004_stock_postings', '005_catalog_imports', '006_customers', '007_sales', '008_mobile_offline_sync', '009_credit_recovery', '010_units_and_product_management', '011_categories_and_officer_locations', '012_login_rate_limiting', '013_company_settings', '014_stock_return_to_warehouse', '015_customer_code_and_edit', '016_customer_route'];
    try {
      const [{ rows: appliedRows }, { rowCount: adminCount }] = await Promise.all([
        this.pool.query<{ version: string }>('SELECT version FROM stockline_migrations'),
        this.pool.query("SELECT 1 FROM accounts WHERE role = 'admin' LIMIT 1"),
      ]);
      const applied = new Set(appliedRows.map((row) => row.version));
      if (migrations.every((version) => applied.has(version)) && (adminCount ?? 0) > 0) {
        return;
      }
    } catch {
      // Fresh database: fall through to locked initialization.
    }

    const client = await this.pool.connect();
    try {
      await client.query('BEGIN');
      await client.query('SELECT pg_advisory_xact_lock(20261130, 1)');
      await client.query('CREATE TABLE IF NOT EXISTS stockline_migrations (version text PRIMARY KEY)');
      const { rows: appliedRows } = await client.query<{ version: string }>('SELECT version FROM stockline_migrations');
      const applied = new Set(appliedRows.map((row) => row.version));
      for (const migration of migrations) {
        if (!applied.has(migration)) {
          const fromDist = join(__dirname, '..', 'migrations', `${migration}.sql`);
          const fromCwd = join(process.cwd(), 'migrations', `${migration}.sql`);
          const migrationPath = existsSync(fromDist) ? fromDist : fromCwd;
          const sql = await readFile(migrationPath, 'utf8');
          await client.query(sql);
          await client.query('INSERT INTO stockline_migrations (version) VALUES ($1)', [migration]);
        }
      }

      const admin = await client.query("SELECT 1 FROM accounts WHERE role = 'admin' LIMIT 1");
      if (admin.rowCount === 0) {
        const username = normalizeUsername(process.env.STOCKLINE_ADMIN_USERNAME);
        const password = readPassword(process.env.STOCKLINE_ADMIN_PASSWORD);
        if (!username || !password || password.length < 12) {
          throw new Error('Set a valid STOCKLINE_ADMIN_USERNAME and STOCKLINE_ADMIN_PASSWORD for the first admin.');
        }
        await client.query(
          "INSERT INTO accounts (id, username, display_name, password_hash, role) VALUES ($1, $2, $3, $4, 'admin')",
          [randomUUID(), username, 'Stockline Administrator', await hashPassword(password)],
        );
      }
      await client.query('COMMIT');
    } catch (error) {
      await client.query('ROLLBACK');
      throw error;
    } finally {
      client.release();
    }
  }

  async onApplicationShutdown() {
    await this.pool.end();
  }
}
