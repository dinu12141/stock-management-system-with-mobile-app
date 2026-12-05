# Stockline Android

This standalone Gradle project contains the Android officer sign-in flow and a debug printer proof. Build with JDK 17, Android SDK Platform 36, Build Tools 35.0.0 and Platform Tools. Set `ANDROID_HOME` or open the project in Android Studio to configure the SDK.

On this Windows workstation, open a new terminal after installing Java. If the Android SDK path is missing in the shell, set it with `$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"`.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it using `adb install -r app/build/outputs/apk/debug/app-debug.apk` or transfer it to the test phone. It uses the separate `com.stockline.fieldsales.dev` application ID.

## Connect to the shared API

1. Start the API and Web Admin by following the [workspace setup](../README.md#run-locally).
2. Create a sales officer in Web Admin.
3. With the phone or emulator connected through ADB, run `adb reverse tcp:4000 tcp:4000`.
4. Open the Android app, enter the new officer's credentials and confirm the app shows their display name. Use **Sign out** to revoke the session.

The default debug API URL is `http://localhost:4000/v1` through ADB reverse. To target a hosted API, pass `-PstocklineApiUrl=https://api.example.com/v1` when building the APK and point Web Admin at the same API. Release builds require an HTTPS endpoint for sign-in. The session is held in memory for this slice.

## Online field sales

Assign a van, transfer stock and set a selling price in Web Admin. In the Android app, open **Field sales**, find or register a shop, then enter quantities and choose cash or credit. Credit can include an initial down payment. The app saves the exact request before posting it and keeps it if the API response is uncertain. Sign back in as the same officer and use **Retry pending sale** to recover it. A confirmed receipt can be opened once more with **Show last receipt**, and printed over Bluetooth Classic ESC/POS.

Online confirmation requires a reachable API. True offline confirmation, numbering and stock reservation are pending. Bluetooth printer output on the target device requires a hardware acceptance test.

The debug APK build, unit test and lint passed with JDK 17, Android Platform 36 and Build Tools 35.0.0. No Android device was attached during verification. The local emulator did not establish an ADB connection, so Android runtime and printer acceptance remain pending.

## Physical receipt check

1. Pair the actual receipt printer in Android Bluetooth settings.
2. Turn off mobile data and Wi-Fi. Keep Bluetooth enabled.
3. Open the debug app, tap **Receipt printer test**, load paired devices, grant Nearby devices permission if requested, select the printer and tap **Print sample receipt**.
4. Inspect the physical output. Repeat after disconnecting and reconnecting the printer. Record phone, printer model, paper width and the physical result in the phase report.

The printer proof sends an ASCII sample over Bluetooth Classic RFCOMM using ESC/POS. The sample contains fixed test values and creates no invoice or stock movement. Confirm the actual printer transport and language support on hardware. Production APK signing and the release workflow are planned for the release phase.
