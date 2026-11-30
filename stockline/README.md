# Stockline Web Admin and API

This repository contains the Next.js desktop-browser admin and the shared NestJS API. Open the parent folder's `Stockline.code-workspace` in VS Code to work with the standalone Android repo alongside it.

## Run locally

Use Node.js 24 LTS, npm and a PostgreSQL database. Copy `api/.env.example` to `api/.env`. Set `DATABASE_URL` and supply initial admin credentials on the first startup. The API applies the account migration and creates the admin if the database has none. Later startups preserve the existing password.

This workstation has a loopback-only PGlite development database with persistent data under `%LOCALAPPDATA%\StocklineToolchain\postgres\data`. It exposes the PostgreSQL wire protocol on port 55432. If the database session has stopped, start it in a separate terminal before the API.

```powershell
$stocklinePg = Join-Path $env:LOCALAPPDATA 'StocklineToolchain\postgres'
node --liftoff-only --no-wasm-tier-up --wasm-num-compilation-tasks=1 (Join-Path $stocklinePg 'node_modules/@electric-sql/pglite-socket/dist/scripts/server.js') --host=127.0.0.1 --port=55432 --max-connections=8 "--db=$stocklinePg\data"
```

The generated local admin login is in `%LOCALAPPDATA%\StocklineToolchain\postgres\local-admin.txt`. Keep that file and `api/.env` private. Use separate credentials and a regular PostgreSQL server in staging and production.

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

Open http://localhost:3000, sign in with an admin account, and use **Sales officers → Create officer**. The account appears in the list and can sign in through the shared API. Web Admin signs in administrators. The Android sign-in screen is pending.

Set `STOCKLINE_API_URL` in the Web Admin process to use a different API origin. Use `STOCKLINE_SECURE_COOKIES=false` for the HTTP local production preview and HTTPS cookies for hosted environments. The API listens on loopback by default and supports `HOST` and `PORT`. The health endpoint at http://127.0.0.1:4000/v1/health checks the database.

Run `npm.cmd run build` from both directories to check the production builds. Start the built applications from their respective directories with `npm.cmd run start`.

See [design](DESIGN.md), [implementation plan](IMPLEMENTATION_PLAN.md), and [decisions](DECISIONS.md).
