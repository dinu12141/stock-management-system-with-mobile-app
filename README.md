# Stockline

Stockline is a stock management and field sales platform with a browser-based Web Admin, a shared API, and a standalone Android app. The planned field workflow lets sales officers bill and print Bluetooth receipts when there is no signal, then sync their transactions when connectivity returns.

## Current development state

| Area | Available now |
| --- | --- |
| Web Admin | Admin sign-in and sign-out, sales officer account creation, and officer search |
| Shared API | PostgreSQL-backed accounts and sessions, role checks, and a database health endpoint |
| Android | Kotlin and Jetpack Compose project with a debug APK that sends a sample receipt to a paired Bluetooth Classic ESC/POS printer |

Warehouse stock transfers, Android officer sign-in, invoicing, offline sale sync, and production releases are upcoming. The sample receipt build and unit test passed. Verification with the target phone and printer is pending.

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

2. Start the API in one terminal. The first startup applies the account migration and creates the initial admin. The API listens on port 4000.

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

## Build the Android printer test

Use JDK 17, Android SDK Platform 36, and Build Tools 35.0.0. Set `ANDROID_HOME` or open the Android project in Android Studio.

```powershell
cd stockline-android
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

The debug APK is generated at `stockline-android/app/build/outputs/apk/debug/app-debug.apk`. See the [Android guide](stockline-android/README.md) for installation and offline printer testing.

## Project documentation

- [System design](stockline/DESIGN.md)
- [Implementation plan](stockline/IMPLEMENTATION_PLAN.md)
- [Decision log](stockline/DECISIONS.md)
- [Phase 1 printer proof](stockline/PHASE_1.md)
- [Phase 2 account slice](stockline/PHASE_2.md)
