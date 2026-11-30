# Phase 2 account slice

The first integrated milestone is in progress. This slice delivers administrator sign-in, sales officer account creation and officer authentication through the shared API.

## Delivered

- Web Admin screens for sign-in, officer search, officer creation and sign-out.
- PostgreSQL account and session tables, an idempotent migration and an initial admin bootstrap.
- Passwords stored as salted hashes. Sessions expire after 12 hours, use opaque bearer tokens, and can be revoked. The Web Admin uses an HTTP-only cookie.
- The API restricts officer management to administrators. Officer accounts can authenticate through the shared API.

## Run

Follow the [local setup](README.md). On this workstation, the local Web Admin uses the persistent PostgreSQL-compatible PGlite database on loopback. The API uses its regular PostgreSQL client. The generated local administrator credentials are stored outside the repositories.

## Verification

- Next.js production build and lint passed. The NestJS TypeScript build passed. The API health check returned success with the database running.
- An HTTP smoke test submitted the actual Web Admin forms for wrong-password sign-in, correct admin sign-in, officer creation and sign-out. It confirmed the new account appeared in search and that an unauthenticated request redirects to sign-in.
- The new officer successfully signed in through the API. The API rejected officer access to admin endpoints, rejected a case-insensitive duplicate login ID, and rejected the admin session after sign-out. The temporary verification account was removed.

## Pending

- Use staging PostgreSQL for native server verification before cloud rollout. Confirm account provisioning and deploy sign-in rate limiting before exposing the auth endpoints publicly.
- The Figma account screens informed the layout. Verify the sign-in and account-list visuals against screenshots when available.
- The Android login screen, warehouse stock transfer, customer and sale posting, and physical receipt checks are upcoming work.
