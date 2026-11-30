# Phase 1 development baseline and printer proof

## Delivered

- Separate local Git repositories for Web Admin/API and Android, with a shared VS Code workspace file.
- Next.js Web Admin status page and NestJS `GET /v1/health`. The page makes an actual HTTP request to the API.
- Standalone Kotlin/Compose Android project with a debug-only receipt printer test.

## Run

Follow [Web Admin and API setup](README.md) and the adjacent Android repo's [build and printer test guide](../stockline-android/README.md).

## Verification

- Next.js production build and lint passed. NestJS TypeScript build passed.
- Smoke-tested the production builds locally. The API returned the expected health payload. Web Admin showed Connected with the API running and Unavailable after the API was stopped.
- Android debug build, sample receipt unit test and release Kotlin compilation passed. Android lint completed with warnings and zero errors.
- The debug APK signature verified. Its manifest requests Bluetooth access and has no Internet permission.
- The Android debug screen uses fixed sample receipt values. It exercises the Bluetooth printer transport and has no billing or backend dependency.
- ADB detected no connected Android phone. The physical printer result, compatible transport, paper width and character rendering require the target phone and printer.

## Pending

The Phase 1 hardware gate remains open until an actual receipt prints with internet disabled. The first integrated milestone adds PostgreSQL and the officer, stock, customer and invoice flow. The cloud staging destination and production APK release remain upcoming phases.
