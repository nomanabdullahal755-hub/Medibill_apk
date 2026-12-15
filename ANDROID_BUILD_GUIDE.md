# MediBill Android Studio Project — Build & APK Guide

This folder contains the complete, offline-only Android Studio project (`com.example.medibill`) for a medicine shop in Bangladesh.

## Prerequisites
- Android Studio (current stable) with Android SDK 35 and JDK 17 (bundled with Android Studio)

## Build a Debug APK
Open this folder in Android Studio (it will generate the Gradle wrapper if not using a system `gradle` install, or run **Build → Build Bundle(s) / APK(s) → Build APK(s)**), or from a terminal inside this folder:

```bash
./gradlew assembleDebug        # Windows: gradlew.bat assembleDebug
```

Debug APK output path:
`app/build/outputs/apk/debug/app-debug.apk`

## Run Unit Tests
```bash
./gradlew testDebugUnitTest
```

Unit tests cover:
- `MoneyCalculatorTest` (paisa-only integer math, percent half-up rounding, negative clamp, due & change)
- `ReceiptNumberGeneratorTest` (`YYMMDD-001` daily resetting sequence)
- `CsvProductCodecTest` (CSV parsing, quoted commas, invalid row skip reporting)

## Build a Signed Release APK
1. Create a release keystore once and back it up safely:
   ```bash
   keytool -genkey -v -keystore medibill.jks -keyalg RSA -keysize 2048 -validity 10000 -alias medibill
   ```
2. Add your signing properties to `local.properties` (never commit `local.properties` or `.jks` files):
   ```properties
   RELEASE_STORE_FILE=../medibill.jks
   RELEASE_STORE_PASSWORD=your_store_password
   RELEASE_KEY_ALIAS=medibill
   RELEASE_KEY_PASSWORD=your_key_password
   ```
3. Build the release APK:
   ```bash
   ./gradlew assembleRelease
   ```
   Output: `app/build/outputs/apk/release/app-release.apk`
