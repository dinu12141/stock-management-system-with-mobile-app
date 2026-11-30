# Stockline Android

This standalone Gradle project contains a debug printer proof and an Android Field Sales application shell. Build with JDK 17, Android SDK Platform 36, Build Tools 35.0.0 and Platform Tools. Set `ANDROID_HOME` or open the project in Android Studio to configure the SDK.

On this Windows workstation, open a new terminal after installing Java. If the Android SDK path is missing in the shell, set it with `$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"`.

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Install it using `adb install -r app/build/outputs/apk/debug/app-debug.apk` or transfer it to the test phone. It uses the separate `com.stockline.fieldsales.dev` application ID.

## Physical receipt check

1. Pair the actual receipt printer in Android Bluetooth settings.
2. Turn off mobile data and Wi-Fi. Keep Bluetooth enabled.
3. Open **Stockline Printer Test**, load paired devices, grant Nearby devices permission if requested, select the printer and tap **Print sample receipt**.
4. Inspect the physical output. Repeat after disconnecting and reconnecting the printer. Record phone, printer model, paper width and the physical result in the phase report.

The printer proof sends an ASCII sample over Bluetooth Classic RFCOMM using ESC/POS. The sample contains fixed test values and creates no invoice or stock movement. Confirm the actual printer transport and language support on hardware. Production APK signing and the release workflow are planned for the release phase.
