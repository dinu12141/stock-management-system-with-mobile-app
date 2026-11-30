import { randomBytes, scrypt, timingSafeEqual } from 'node:crypto';
import { promisify } from 'node:util';

const deriveKey = promisify(scrypt);
const keyLength = 64;
const dummySalt = Buffer.alloc(16);
const dummyDigest = Buffer.alloc(keyLength);

export function normalizeUsername(value: unknown): string | undefined {
  if (typeof value !== 'string') return undefined;
  const normalized = value.trim().toLowerCase();
  return /^[a-z0-9][a-z0-9._-]{2,47}$/.test(normalized) ? normalized : undefined;
}

export function readPassword(value: unknown): string | undefined {
  return typeof value === 'string' && value.length > 0 && value.length <= 128 ? value : undefined;
}

export async function hashPassword(password: string): Promise<string> {
  const salt = randomBytes(16);
  const digest = (await deriveKey(password, salt, keyLength)) as Buffer;
  return `${salt.toString('hex')}:${digest.toString('hex')}`;
}

export async function matchesPassword(password: string, encoded?: string): Promise<boolean> {
  const [saltHex, digestHex] = encoded?.split(':') ?? [];
  const salt = saltHex ? Buffer.from(saltHex, 'hex') : dummySalt;
  const digest = digestHex ? Buffer.from(digestHex, 'hex') : dummyDigest;
  const candidate = (await deriveKey(password, salt, keyLength)) as Buffer;
  return Boolean(encoded && digest.length === keyLength && timingSafeEqual(candidate, digest));
}
