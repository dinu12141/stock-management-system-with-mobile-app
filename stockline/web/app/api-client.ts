import "server-only";
import { cookies } from "next/headers";
import { redirect } from "next/navigation";
import { cache } from "react";

export type Account = {
  id: string;
  username: string;
  displayName: string;
  role: "admin" | "officer";
};

export type Officer = Account & {
  createdAt: string;
  routeId?: string | null;
  route: string | null;
  stockLocation: string | null;
  status: "active" | "pending" | "disabled";
};

export type OfficerSetupOptions = {
  routes: { id: string; name: string }[];
  locations: { id: string; name: string }[];
};

export type Session = {
  token: string;
  expiresAt: string;
  account: Account;
};

export const sessionCookie = "stockline_admin_session";

export class ApiError extends Error {
  constructor(readonly status: number, message: string) {
    super(message);
  }
}

export async function apiRequest<T>(
  path: string,
  { method = "GET", body, token, timeout = 6000 }: { method?: string; body?: unknown; token?: string; timeout?: number } = {},
): Promise<T> {
  const baseUrl = process.env.STOCKLINE_API_URL ?? "http://127.0.0.1:4000";
  let response: Response;
  const fileBody = body instanceof FormData;
  try {
    response = await fetch(new URL(`/v1/${path}`, baseUrl), {
      method,
      cache: "no-store",
      signal: AbortSignal.timeout(timeout),
      headers: {
        ...(token ? { Authorization: `Bearer ${token}` } : {}),
        ...(body && !fileBody ? { "Content-Type": "application/json" } : {}),
      },
      body: fileBody ? body : body ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError(503, "Could not connect to Stockline. Try again shortly.");
  }

  if (!response.ok) {
    const error = await response.json().catch(() => undefined);
    const message = response.status < 500 && typeof error?.message === "string"
      ? error.message
      : "Stockline could not complete your request. Try again shortly.";
    throw new ApiError(response.status, message);
  }
  return response.status === 204 ? (undefined as T) : response.json();
}

export const getAdminSession = cache(async () => {
  const token = (await cookies()).get(sessionCookie)?.value;
  if (!token) return null;
  try {
    const account = await apiRequest<Account>("auth/me", { token });
    return account.role === "admin" ? { token, account } : null;
  } catch (error) {
    if (error instanceof ApiError && (error.status === 401 || error.status === 403)) return null;
    throw error;
  }
});

export async function readSessionToken(): Promise<string> {
  const token = (await cookies()).get(sessionCookie)?.value;
  if (!token) redirect("/");
  return token;
}

export async function requireAdminSession() {
  const session = await getAdminSession();
  if (!session) redirect("/");
  return session;
}
