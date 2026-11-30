import { randomUUID } from 'node:crypto';
import { readFile } from 'node:fs/promises';
import { join } from 'node:path';
import { Injectable, Logger, OnApplicationShutdown } from '@nestjs/common';
import { Pool } from 'pg';
import { hashPassword, normalizeUsername, readPassword } from './credentials';

@Injectable()
export class DatabaseService implements OnApplicationShutdown {
  readonly pool: Pool;

  constructor() {
    const connectionString = process.env.DATABASE_URL;
    if (!connectionString) throw new Error('DATABASE_URL is required.');
    this.pool = new Pool({ connectionString, connectionTimeoutMillis: 5000 });
    const logger = new Logger(DatabaseService.name);
    this.pool.on('error', (error) => logger.error('Idle PostgreSQL connection failed.', error.stack));
  }

  async initialize() {
    const client = await this.pool.connect();
    try {
      await client.query('BEGIN');
      await client.query('SELECT pg_advisory_xact_lock(20261130, 1)');
      await client.query('CREATE TABLE IF NOT EXISTS stockline_migrations (version text PRIMARY KEY)');
      const migration = '001_accounts';
      const applied = await client.query('SELECT 1 FROM stockline_migrations WHERE version = $1', [migration]);
      if (applied.rowCount === 0) {
        const sql = await readFile(join(__dirname, '..', 'migrations', `${migration}.sql`), 'utf8');
        await client.query(sql);
        await client.query('INSERT INTO stockline_migrations (version) VALUES ($1)', [migration]);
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
