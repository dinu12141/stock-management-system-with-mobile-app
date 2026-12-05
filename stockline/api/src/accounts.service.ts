import { createHash, randomBytes, randomUUID } from 'node:crypto';
import { BadRequestException, ConflictException, Injectable, UnauthorizedException } from '@nestjs/common';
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

  async signIn(input?: AccountInput) {
    const username = normalizeUsername(input?.username);
    const password = readPassword(input?.password);
    if (!username || !password) throw new UnauthorizedException('Invalid login ID or password.');

    const { rows: [record] } = await this.database.pool.query<Account & { passwordHash: string }>(
      'SELECT id, username, display_name AS "displayName", password_hash AS "passwordHash", role FROM accounts WHERE username = $1 AND disabled_at IS NULL',
      [username],
    );
    const passwordMatches = await matchesPassword(password, record?.passwordHash ?? undefined);
    if (!record || !passwordMatches) throw new UnauthorizedException('Invalid login ID or password.');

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
    const { rows } = await this.database.pool.query<Account & { createdAt: Date }>(
      `SELECT a.id, a.username, a.display_name AS "displayName", a.role, a.created_at AS "createdAt",
              r.name AS route, l.name AS "stockLocation",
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
    const { routeId, stockLocationId } = input ?? {};
    if (!username || !displayName || displayName.length > 100 ||
        workEmail.length > 254 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(workEmail) ||
        typeof routeId !== 'string' || !routeId || typeof stockLocationId !== 'string' || !stockLocationId) {
      throw new BadRequestException('Enter a name, work email, valid login ID, route and stock location.');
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
    `, [randomUUID(), username, displayName, workEmail, routeId, stockLocationId, sessionDigest(`Bearer ${token}`)]);
    if (!officer) throw new ConflictException('Login ID already in use or route or stock location unavailable.');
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
}
