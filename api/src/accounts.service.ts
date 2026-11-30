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
      'SELECT id, username, display_name AS "displayName", password_hash AS "passwordHash", role FROM accounts WHERE username = $1',
      [username],
    );
    const passwordMatches = await matchesPassword(password, record?.passwordHash);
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
       WHERE s.token_hash = $1 AND s.expires_at > now()`,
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
      `SELECT id, username, display_name AS "displayName", role, created_at AS "createdAt"
       FROM accounts WHERE role = 'officer' ORDER BY lower(display_name), username`,
    );
    return rows;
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
