# Stockline

Stockline is a stock management and field sales platform with a browser-based Web Admin, a shared API, and a standalone Android app. The planned field workflow lets sales officers bill and print Bluetooth receipts when there is no signal, then sync their transactions when connectivity returns.

## Current development state

| Area | Available now |
| --- | --- |
| Web Admin | Admin sign-in, overview, officer onboarding, catalog imports, stock postings and transfers, customers, sales, collections, returns, and sales reports |
| Shared API | PostgreSQL-backed sessions, assigned stock, customer registration, atomic invoicing, payments, returns, and reporting |
| Android | Kotlin and Jetpack Compose officer sign-in, assigned stock, online field sales, and Bluetooth Classic ESC/POS receipts |

Offline sale confirmation and synchronization, production releases and verification with the target phone and printer are upcoming.

## Repository layout

| Path | Contents |
| --- | --- |
| [stockline/web](stockline/web/) | Next.js Web Admin |
| [stockline/api](stockline/api/) | NestJS API, PostgreSQL integration, and migrations |
| [stockline-android](stockline-android/) | Standalone Android Gradle project and receipt printer proof |
| [Stockline.code-workspace](Stockline.code-workspace) | Multi-root VS Code workspace for both projects |

## Run locally

Use Node.js 24, npm, and a PostgreSQL database for the Web Admin and API. The commands below use PowerShell.

1. From the repository root, copy the API configuration example and set the connection URL and initial admin credentials in `stockline/api/.env`.

   ```powershell
   Copy-Item stockline/api/.env.example stockline/api/.env
   ```

2. Start the API in one terminal. Startup applies migrations and creates the initial admin for a new database. The API listens on port 4000.

   ```powershell
   cd stockline/api
   npm.cmd ci
   npm.cmd run dev
   ```

3. Start the Web Admin in a second terminal.

   ```powershell
   cd stockline/web
   npm.cmd ci
   npm.cmd run dev
   ```

Open [Web Admin](http://localhost:3000/), sign in as an administrator, and use **Sales officers → Create officer**. See the [Web Admin and API guide](stockline/README.md) for configuration and build commands.

## Build the Android app

Use JDK 17, Android SDK Platform 36, and Build Tools 35.0.0. Set `ANDROID_HOME` or open the Android project in Android Studio.

```powershell
cd stockline-android
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is generated at `stockline-android/app/build/outputs/apk/debug/app-debug.apk`. See the [Android guide](stockline-android/README.md) for installation and printer testing, and the [OpenAPI contract](stockline/api/openapi.yaml) for the shared mobile endpoints.

## Project documentation

- [System design](stockline/DESIGN.md)
- [Implementation plan](stockline/IMPLEMENTATION_PLAN.md)
- [Decision log](stockline/DECISIONS.md)
- [Phase 1 printer proof](stockline/PHASE_1.md)
- [Phase 2 account slice](stockline/PHASE_2.md)
