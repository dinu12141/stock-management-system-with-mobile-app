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
- Physical receipt checks, offline confirmation and production release are upcoming work.

## Officer stock transfer slice

The Web Admin **Catalog & stock** page at `/catalog` links to **Add stock** at `/catalog/stock/add` and **Stock transfers** at `/transfers`. The stock entry and transfer forms accept multiple products in cartons or pieces. The API resolves carton sizes from the catalog and posts stock balances, the posting header, and its movement lines in one PostgreSQL transaction. An exact retry with the same posting ID returns the original result.

`POST /v1/stock/postings` requires an admin session. The body includes a UUID `id`, `kind` (`opening`, `addition`, or `transfer`), `destination`, `note`, and `lines` containing `sku`, integer `quantity`, and `unit` (`carton` or `piece`). For stock entry, `destination` is an empty string for Main Warehouse or a stock location ID. For transfers, it is the officer ID and the server resolves their assigned van. The existing `GET /v1/mobile/stock` response is unchanged. It combines balances from the authenticated officer’s assigned van with any legacy transfers posted directly to that officer.

For a local demo with an empty warehouse, insert a sample product using the same database configured for the API. Use a development database.

```sql
INSERT INTO warehouse_products (sku, name, pack_size, available)
VALUES ('DEMO-TEA', 'Ceylon Black Tea 100 g', 24, 3840)
ON CONFLICT (sku) DO NOTHING;
```

Create an officer in Web Admin, post a transfer, then sign in on Android and open **My stock**. If Android was already signed in, tap **Refresh stock**. See the [Android connection guide](../stockline-android/README.md#connect-to-the-shared-api).

The NestJS HTTP smoke test against an in-memory PGlite database verified the warehouse decrement, exact retry, conflicting replay, insufficient stock, role restrictions and per-officer visibility. Native PostgreSQL and the Android APK flow still need verification.

The multi-item flow was tested in Playwright against an isolated PGlite database. The browser found a barcode with leading zeroes, posted 264 pieces through Add stock, and transferred 72 pieces across two SKUs. API checks verified exact retries, changed payload rejection, full rollback when one item exceeded availability, direct field stock additions, and isolation between officers. The rendered catalog and posting screens were compared with the supplied PNGs.

## Catalog import and customer directory

Use `/catalog/import` to validate a CSV or the first sheet of an XLSX workbook. Required headers are `sku`, `name`, and `pack_size`. Optional headers are `barcode` and `category`. SKU and barcode should be text fields in Excel. Preview and apply are admin-only. Preview accepts up to 20,000 product rows and 5 MB. Applying the same preview twice returns the same imported count. Imports start products with zero stock, and Add stock records the opening balance separately. Matching SKUs can update the name and any nonblank barcode or category. They retain their existing price, stock and pack size.

`POST /v1/customers` accepts an officer-provided UUID `id`, `shopName`, `phone`, optional `ownerName`, and optional `area`. The API derives the officer from the bearer token. An exact retry returns the same ID. `GET /v1/customers` accepts `q`, `area`, `officer`, and `page`. Officers see their own records, and the admin can filter across officers in `/customers`. Distinct customer IDs remain separate records. Cross-officer visibility and deduplication rules require agreement.

The isolated PGlite and Playwright checks covered CSV upload, row errors and download, valid-row apply, catalog category filtering, and customer phone search and profile rendering. API checks covered XLSX with a leading-zero barcode, a 20,000-row CSV, idempotent batch apply, customer registration replay, and officer isolation. The rendered import and customer screens were compared with the supplied PNGs.

## Officer invitations

The admin creates the account at `/officers/new`. Active routes and unassigned stock locations are read from `GET /v1/officers/setup-options`. Environments must configure names in `sales_routes` and `field_stock_locations` before onboarding. The local demo uses sample Kandy and Matale routes and Van 01 through Van 08.

`POST /v1/officers/invitations` requires an admin session and accepts `displayName`, `workEmail`, `username`, `routeId`, and `stockLocationId`. The API creates a pending officer and returns an officer summary alongside a token once. The confirmation holds it in the current page state. Refreshing the confirmation returns to the create form. The copied setup page carries the token in its URL fragment. `POST /v1/auth/officer-setup` accepts `token` and `password`, consumes the token on successful setup, and returns HTTP 204. The token expires after 24 hours. Android uses the existing `POST /v1/auth/sign-in` afterward.

The setup link uses the Web Admin origin. A loopback link works on the same computer. Use an HTTPS Web Admin origin reachable by the recipient to share a link with a separate device. Existing credentials continue to work.

Local Playwright verification covered protected page access, admin sign-in, officer creation, copying the setup link, list search and status filtering, and password setup. HTTP checks verified pending-account sign-in rejection, one-time token replay rejection, duplicate-account rejection, and successful officer sign-in with access restricted to the officer stock endpoint. Desktop screenshots were compared with the supplied PNGs for the officer list, create form, and confirmation.

## Overview

Successful admin sign-in opens `/overview`. The active SKU and empty warehouse counts come from the admin-only `GET /v1/overview` endpoint. The chart, invoice mix and outstanding balance use the same posted records as the sales reports. Dates use the Asia/Colombo business timezone.

Local Playwright verification covered rejected credentials, a valid sign-in redirect, the active sidebar item, the live catalog card, navigation to Customers, and protected access after sign-out. The desktop render was compared against the supplied Overview PNG.

## Online billing and sales reporting

Set each product's LKR selling price through **Catalog & stock**. One price applies per SKU, per piece. The officer requests assigned stock from `/v1/mobile/stock`, registers or looks up a shop, and posts a cash or credit sale through `/v1/sales`. Cash sales require full payment. A credit sale can record a down payment. The server validates price and available stock and persists the original receipt lines, payment, and inventory changes in one transaction. The client-generated sale ID makes an exact retry safe. Receipt lookup uses `GET /v1/sales/{id}`.

Admins record later cash or bank collections at `/sales` and submit returns at `/returns`. Returned sellable pieces go back to the original van and damaged pieces are quarantined. A return first reduces the invoice balance. Any excess is recorded as a refund. Monthly, daily and salesperson reports use posted event dates in Asia/Colombo. Net sales are gross invoice totals less returns, and collections are receipts less recorded refunds.

An isolated Playwright and PGlite run confirmed a LKR 600 credit invoice, LKR 190 received, a LKR 175 return and LKR 235 outstanding. It checked receipt scope, changed-price rejection, full rollback on insufficient stock, sellable and damaged routing, and CSV export. A second API run checked simultaneous exact sale retries, cash refunds, refund replay and the cumulative return limit. The five sales, return and report screens were compared with the supplied PNGs.
