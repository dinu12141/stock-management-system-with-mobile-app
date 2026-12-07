import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { BadRequestException, ConflictException, HttpException, HttpStatus, Injectable, UnauthorizedException } from '@nestjs/common';
import { hashPassword, matchesPassword, normalizeUsername, readPassword } from './credentials';
import { DatabaseService } from './database.service';

export type Account = {
  id: string;
  username: string;
  displayName: string;
  role: 'admin' | 'officer';
};

type AccountInput = {
  username?: unknown;
  password?: unknown;
  displayName?: unknown;
  workEmail?: unknown;
  routeId?: unknown;
  stockLocationId?: unknown;
};

const sessionHours = 12;

function sessionDigest(authorization?: string): string {
  const match = authorization?.match(/^Bearer ([A-Za-z0-9_-]{43})$/i);
  if (!match) throw new UnauthorizedException('Sign in required.');
  return createHash('sha256').update(match[1]).digest('hex');
}

@Injectable()
export class AccountsService {
  constructor(private readonly database: DatabaseService) {}

  async signIn(input?: AccountInput, clientIp?: string) {
    const username = normalizeUsername(input?.username);
    const password = readPassword(input?.password);
    const ip = (clientIp || 'unknown').trim().slice(0, 64);
    const attemptKeys = [
      username ? `user:${username}` : null,
      `ip:${ip}:user:${username || 'blank'}`,
    ].filter((k): k is string => Boolean(k));

    // Check active lockout before verifying password
    const { rows: locks } = await this.database.pool.query<{ lockedUntil: Date }>(
      'SELECT locked_until AS "lockedUntil" FROM auth_login_attempts WHERE key = ANY($1) AND locked_until > now() ORDER BY locked_until DESC LIMIT 1',
      [attemptKeys],
    );
    if (locks.length > 0) {
      const remainingMin = Math.max(1, Math.ceil((locks[0].lockedUntil.getTime() - Date.now()) / 60000));
      throw new HttpException(
        `Too many failed login attempts. Try again in ${remainingMin} minute${remainingMin === 1 ? '' : 's'}.`,
        HttpStatus.TOO_MANY_REQUESTS,
      );
    }

    const recordFailure = async () => {
      let locked = false;
      for (const key of attemptKeys) {
        const { rows: [row] } = await this.database.pool.query<{ attempts: number; lockedUntil: Date | null }>(
          `INSERT INTO auth_login_attempts (key, attempts, window_started_at, locked_until)
           VALUES ($1, 1, now(), NULL)
           ON CONFLICT (key) DO UPDATE SET
             attempts = CASE
               WHEN auth_login_attempts.window_started_at < now() - interval '15 minutes' THEN 1
               ELSE auth_login_attempts.attempts + 1
             END,
             window_started_at = CASE
               WHEN auth_login_attempts.window_started_at < now() - interval '15 minutes' THEN now()
               ELSE auth_login_attempts.window_started_at
             END,
             locked_until = CASE
               WHEN (CASE WHEN auth_login_attempts.window_started_at < now() - interval '15 minutes' THEN 1 ELSE auth_login_attempts.attempts + 1 END) >= 5
                 THEN now() + interval '15 minutes'
               ELSE NULL
             END
           RETURNING attempts, locked_until AS "lockedUntil"`,
          [key],
        );
        if (row?.lockedUntil && row.lockedUntil.getTime() > Date.now()) {
          locked = true;
        }
      }
      if (locked) {
        throw new HttpException(
          'Too many failed login attempts. Try again in 15 minutes.',
          HttpStatus.TOO_MANY_REQUESTS,
        );
      }
    };

    if (!username || !password) {
      await recordFailure();
      throw new UnauthorizedException('Invalid login ID or password.');
    }

    const { rows: [record] } = await this.database.pool.query<Account & { passwordHash: string }>(
      'SELECT id, username, display_name AS "displayName", password_hash AS "passwordHash", role FROM accounts WHERE username = $1 AND disabled_at IS NULL',
      [username],
    );
    const passwordMatches = await matchesPassword(password, record?.passwordHash ?? undefined);
    if (!record || !passwordMatches) {
      await recordFailure();
      throw new UnauthorizedException('Invalid login ID or password.');
    }

    await this.database.pool.query('DELETE FROM auth_login_attempts WHERE key = ANY($1)', [attemptKeys]);

    const { id, displayName, role } = record;
    const token = randomBytes(32).toString('base64url');
    const expiresAt = new Date(Date.now() + sessionHours * 60 * 60 * 1000);
    await this.database.pool.query(
      'INSERT INTO account_sessions (token_hash, account_id, expires_at) VALUES ($1, $2, $3)',
      [sessionDigest(`Bearer ${token}`), id, expiresAt],
    );
    return { token, expiresAt, account: { id, username, displayName, role } };
  }

  async currentAccount(authorization?: string): Promise<Account> {
    const { rows: [account] } = await this.database.pool.query<Account>(
      `SELECT a.id, a.username, a.display_name AS "displayName", a.role
       FROM account_sessions s JOIN accounts a ON a.id = s.account_id
       WHERE s.token_hash = $1 AND s.expires_at > now() AND a.disabled_at IS NULL`,
      [sessionDigest(authorization)],
    );
    if (!account) throw new UnauthorizedException('Sign in required.');
    return account;
  }

  async signOut(authorization?: string) {
    await this.database.pool.query('DELETE FROM account_sessions WHERE token_hash = $1', [sessionDigest(authorization)]);
  }

  async listOfficers() {
    const { rows } = await this.database.pool.query<Account & { createdAt: Date; routeId: string | null }>(
      `SELECT a.id, a.username, a.display_name AS "displayName", a.role, a.created_at AS "createdAt",
              a.route_id AS "routeId", r.name AS route, l.name AS "stockLocation",
              CASE WHEN a.disabled_at IS NOT NULL THEN 'disabled'
                   WHEN a.password_hash IS NULL THEN 'pending' ELSE 'active' END AS status
       FROM accounts a LEFT JOIN sales_routes r ON r.id = a.route_id
       LEFT JOIN field_stock_locations l ON l.id = a.stock_location_id
       WHERE a.role = 'officer' ORDER BY lower(a.display_name), a.username`,
    );
    return rows;
  }

  async setupOptions() {
    const [routes, locations] = await Promise.all([
      this.database.pool.query('SELECT id, name FROM sales_routes ORDER BY name'),
      this.database.pool.query(`SELECT l.id, l.name FROM field_stock_locations l
        WHERE NOT EXISTS (SELECT 1 FROM accounts a WHERE a.stock_location_id = l.id)
        ORDER BY l.name`),
    ]);
    return { routes: routes.rows, locations: locations.rows };
  }

  async inviteOfficer(input?: AccountInput) {
    const username = normalizeUsername(input?.username);
    const displayName = typeof input?.displayName === 'string' ? input.displayName.trim() : '';
    const workEmail = typeof input?.workEmail === 'string' ? input.workEmail.trim() : '';
    const { routeId } = input ?? {};
    let stockLocationId = typeof input?.stockLocationId === 'string' ? input.stockLocationId.trim() : '';
    if (!username || !displayName || displayName.length > 100 ||
        workEmail.length > 254 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(workEmail) ||
        typeof routeId !== 'string' || !routeId) {
      throw new BadRequestException('Enter a name, work email, valid login ID, and route.');
    }

    const officerId = randomUUID();
    if (!stockLocationId) {
      const autoLocId = `loc-${officerId.slice(0, 8)}`;
      const baseName = displayName.slice(0, 60);
      const dupName = await this.database.pool.query(
        'SELECT 1 FROM field_stock_locations WHERE lower(name) = lower($1) LIMIT 1',
        [baseName],
      );
      const autoLocName = dupName.rowCount ? `${baseName} (${username})` : baseName;
      await this.database.pool.query(
        'INSERT INTO field_stock_locations (id, name) VALUES ($1, $2) ON CONFLICT DO NOTHING',
        [autoLocId, autoLocName],
      );
      stockLocationId = autoLocId;
    }

    const token = randomBytes(32).toString('base64url');
    const { rows: [officer] } = await this.database.pool.query(`
      WITH created AS (
        INSERT INTO accounts (id, username, display_name, work_email, role, route_id, stock_location_id)
        SELECT $1, $2, $3, $4, 'officer', r.id, l.id
        FROM sales_routes r CROSS JOIN field_stock_locations l WHERE r.id = $5 AND l.id = $6
        ON CONFLICT DO NOTHING
        RETURNING id, username, display_name, route_id, stock_location_id
      ), setup AS (
        INSERT INTO officer_password_setup (token_hash, officer_id, expires_at)
        SELECT $7, id, now() + interval '24 hours' FROM created RETURNING officer_id
      )
      SELECT c.id, c.username, c.display_name AS "displayName", r.name AS route, l.name AS "stockLocation"
      FROM created c JOIN setup s ON s.officer_id = c.id
      JOIN sales_routes r ON r.id = c.route_id JOIN field_stock_locations l ON l.id = c.stock_location_id
    `, [officerId, username, displayName, workEmail, routeId, stockLocationId, sessionDigest(`Bearer ${token}`)]);
    if (!officer) throw new ConflictException('Login ID already in use or route unavailable.');
    return { officer, token };
  }

  async completeSetup(input?: { token?: unknown; password?: unknown }) {
    const password = readPassword(input?.password);
    if (!password || password.length < 12) throw new BadRequestException('Use a password of 12–128 characters.');
    if (typeof input?.token !== 'string') throw new UnauthorizedException('Setup link is invalid or expired.');
    const digest = sessionDigest(`Bearer ${input.token}`);
    const passwordHash = await hashPassword(password);
    const result = await this.database.pool.query(`
      WITH redeemed AS (
        DELETE FROM officer_password_setup WHERE token_hash = $1 AND expires_at > now()
        RETURNING officer_id
      )
      UPDATE accounts SET password_hash = $2
      FROM redeemed WHERE accounts.id = redeemed.officer_id
        AND password_hash IS NULL AND disabled_at IS NULL AND role = 'officer'
    `, [digest, passwordHash]);
    if (!result.rowCount) throw new UnauthorizedException('Setup link is invalid or expired.');
  }

  async createOfficer(input?: AccountInput) {
    const username = normalizeUsername(input?.username);
    const password = readPassword(input?.password);
    const displayName = typeof input?.displayName === 'string' ? input.displayName.trim() : '';
    if (!username) throw new BadRequestException('Enter a login ID with 3–48 letters, numbers, periods, underscores or hyphens.');
    if (!displayName || displayName.length > 100) throw new BadRequestException('Enter an officer name of up to 100 characters.');
    if (!password || password.length < 12) throw new BadRequestException('Enter an initial password with 12–128 characters.');

    const { rows: [officer] } = await this.database.pool.query<Account & { createdAt: Date }>(
      `INSERT INTO accounts (id, username, display_name, password_hash, role)
       VALUES ($1, $2, $3, $4, 'officer')
       ON CONFLICT (username) DO NOTHING
       RETURNING id, username, display_name AS "displayName", role, created_at AS "createdAt"`,
      [randomUUID(), username, displayName, await hashPassword(password)],
    );
    if (!officer) throw new ConflictException('That login ID is already in use.');
    return officer;
  }

  async changePassword(authorization: string | undefined, input?: { currentPassword?: unknown; newPassword?: unknown }) {
    const account = await this.currentAccount(authorization);
    const currentPassword = readPassword(input?.currentPassword);
    const newPassword = readPassword(input?.newPassword);
    if (!currentPassword || !newPassword || newPassword.length < 6) {
      throw new BadRequestException('Enter your current password and a new password of at least 6 characters.');
    }
    const { rows: [record] } = await this.database.pool.query<{ passwordHash: string | null }>(
      'SELECT password_hash AS "passwordHash" FROM accounts WHERE id = $1 AND disabled_at IS NULL',
      [account.id],
    );
    const valid = await matchesPassword(currentPassword, record?.passwordHash ?? undefined);
    if (!valid) {
      throw new UnauthorizedException('Current password is incorrect.');
    }
    await this.database.pool.query(
      'UPDATE accounts SET password_hash = $2 WHERE id = $1',
      [account.id, await hashPassword(newPassword)],
    );
  }

  async createRoute(input?: { name?: unknown }) {
    const name = typeof input?.name === 'string' ? input.name.trim().slice(0, 80) : '';
    if (!name || name.includes('\0')) {
      throw new BadRequestException('Enter a valid route name.');
    }
    const slug = name.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '') || `route-${randomUUID().slice(0, 8)}`;
    const id = `${slug.slice(0, 40)}-${randomUUID().slice(0, 4)}`;
    try {
      const { rows: [route] } = await this.database.pool.query<{ id: string; name: string }>(
        'INSERT INTO sales_routes (id, name) VALUES ($1, $2) RETURNING id, name',
        [id, name],
      );
      return route;
    } catch {
      throw new ConflictException('A route with this name already exists.');
    }
  }

  async deleteRoute(routeId: string) {
    const cleanId = routeId.trim();
    if (!cleanId) throw new BadRequestException('Route ID is required.');
    const inUse = await this.database.pool.query('SELECT 1 FROM accounts WHERE route_id = $1 LIMIT 1', [cleanId]);
    if (inUse.rowCount) {
      throw new ConflictException('Cannot remove a route currently assigned to an officer.');
    }
    const result = await this.database.pool.query('DELETE FROM sales_routes WHERE id = $1', [cleanId]);
    if (!result.rowCount) {
      throw new BadRequestException('Route not found.');
    }
  }

  async updateOfficerRoute(officerId: string, input?: { routeId?: unknown }) {
    const routeId = typeof input?.routeId === 'string' ? input.routeId.trim() : '';
    if (!routeId) throw new BadRequestException('Choose a route.');
    const routeCheck = await this.database.pool.query<{ id: string; name: string }>(
      'SELECT id, name FROM sales_routes WHERE id = $1',
      [routeId],
    );
    if (!routeCheck.rowCount) throw new BadRequestException('Selected route does not exist.');
    const result = await this.database.pool.query(
      "UPDATE accounts SET route_id = $2 WHERE id = $1 AND role = 'officer'",
      [officerId, routeId],
    );
    if (!result.rowCount) throw new BadRequestException('Sales officer not found.');
    return routeCheck.rows[0];
  }

  async deleteOfficer(officerId: string) {
    const client = await this.database.pool.connect();
    try {
      await client.query('BEGIN');
      const { rows: [officer] } = await client.query<{ id: string; stock_location_id: string | null }>(
        "SELECT id, stock_location_id FROM accounts WHERE id = $1 AND role = 'officer' FOR UPDATE",
        [officerId],
      );
      if (!officer) throw new BadRequestException('Sales officer not found.');

      const hasHistory = await client.query(
        `SELECT 1 FROM invoices WHERE officer_id = $1
         UNION ALL SELECT 1 FROM customers WHERE officer_id = $1
         UNION ALL SELECT 1 FROM stock_transfers WHERE officer_id = $1
         UNION ALL SELECT 1 FROM stock_postings WHERE officer_id = $1
         LIMIT 1`,
        [officerId],
      );
      if (hasHistory.rowCount) {
        throw new ConflictException('Cannot delete an officer who already has recorded invoices, customers, or stock transfers.');
      }

      await client.query('DELETE FROM account_sessions WHERE account_id = $1', [officerId]);
      await client.query('DELETE FROM officer_password_setup WHERE officer_id = $1', [officerId]);
      await client.query('DELETE FROM mobile_sync_conflicts WHERE officer_id = $1', [officerId]);
      await client.query('DELETE FROM device_registrations WHERE officer_id = $1', [officerId]);
      await client.query('DELETE FROM accounts WHERE id = $1', [officerId]);

      if (officer.stock_location_id && officer.stock_location_id.startsWith('loc-')) {
        await client.query('DELETE FROM field_stock_balances WHERE location_id = $1 AND available = 0 AND damaged = 0', [officer.stock_location_id]);
        await client.query(
          'DELETE FROM field_stock_locations l WHERE l.id = $1 AND NOT EXISTS (SELECT 1 FROM field_stock_balances b WHERE b.location_id = l.id)',
          [officer.stock_location_id],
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
}
