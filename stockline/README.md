# Stockline Web Admin and API

This repository contains the Next.js desktop-browser admin and the shared NestJS API. Open the parent folder's `Stockline.code-workspace` in VS Code to work with the standalone Android repo alongside it.

## Run locally

Use Node.js 24 LTS, npm and a PostgreSQL database. Copy `api/.env.example` to `api/.env`. Set `DATABASE_URL` and supply initial admin credentials on the first startup. The API applies pending migrations and creates the admin if the database has none. Later startups preserve the existing password.

This workstation uses a loopback-only PGlite development database with persistent data under `%LOCALAPPDATA%\StocklineLocal\db`. It exposes the PostgreSQL wire protocol on port 55432. If the database session has stopped, start it in a separate terminal before the API.

```powershell
$env:STOCKLINE_LOCAL_DATA = Join-Path $env:LOCALAPPDATA 'StocklineLocal'
$env:STOCKLINE_PGLITE_MODULES = Join-Path $env:TEMP 'stockline-transfer-verification\node_modules'
node (Join-Path $env:STOCKLINE_LOCAL_DATA 'database.cjs')
```

The local admin credentials are in `api/.env`. Use separate credentials and a regular PostgreSQL server in staging and production.

Open separate terminals for the API and Web Admin.

```powershell
cd api
npm.cmd ci
npm.cmd run dev
```

```powershell
cd web
npm.cmd ci
npm.cmd run dev
```

Open http://localhost:3000, sign in as an admin, and use **Sales officers → Create officer**. Assign a route and van, then use the generated setup link to set the officer's password. Use **Catalog & stock** to price the product and **Stock transfers** to allocate stock. The officer can then sell through the shared API and the posted invoice appears in **Sales & collections**.

Set `STOCKLINE_API_URL` in the Web Admin process to use a different API origin. Use `STOCKLINE_SECURE_COOKIES=false` for the HTTP local production preview and HTTPS cookies for hosted environments. The API listens on loopback by default and supports `HOST` and `PORT`. The health endpoint at http://127.0.0.1:4000/v1/health checks the database.

Run `npm.cmd run build` from both directories to check the production builds. Start the built applications from their respective directories with `npm.cmd run start`.

See [the mobile OpenAPI contract](api/openapi.yaml), [design](DESIGN.md), [implementation plan](IMPLEMENTATION_PLAN.md), and [decisions](DECISIONS.md).
