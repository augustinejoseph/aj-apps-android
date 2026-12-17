# Validation

Environment audit: SDK platforms android-35/android-36; Build Tools 35.0.0/35.0.1/36.0.0; platform-tools 37.0.3; cached Gradle 8.13; cached Temurin 17.0.15; Android Studio bundled JBR25 is unsuitable for this pinned Gradle. About 11 GiB free at start. Existing API37 emulator is retained. No transcription models or redundant SDKs downloaded.

Hardware recording/transcription, real authentication, server synchronization, offline real records and signed upgrades are outside milestone 2 and untested.

## Checks performed — 2026-12-17

- `assembleDebug`, `assembleRelease`: successful. Development APK is debug-signed; release APK is deliberately unsigned.
- `testDebugUnitTest`: 3 tests, 0 failures, covering explicit/system mode resolution, persisted preference parsing/defaults, and four-app/four-destination scope.
- `assembleDebugAndroidTest`: successful. The compiled UI test covers appearance/module switches, destination and draft retention, plus activity recreation. It has **not run**.
- `lintDebug`: no errors. Dependency update notices are expected because compatible stable versions are deliberately pinned. Clean offline lint produced two warnings: DataExtractionRules asks for explicit fullBackupContent on API26–30 even though allowBackup=false; modern cloud/device-transfer exclusions are supplied. The other warning suggests using the KTX toDrawable extension instead of the explicit ColorDrawable constructor. Online lint also reports newer dependency versions.
- `aapt dump badging`: verified com.aj.apps.dev, AJ Apps Dev, minimum26, target36, version0.2.0. No INTERNET or microphone/camera permission in the preview.
- `apksigner verify --print-certs`: development APK signature verified. No release signing key generated.

## Device limitation

`adb devices` found no Samsung. Default API37 emulator startup failed: it required a 12 GiB partition while approximately10 GiB was free. Retried the same AVD with `/tmp/aj-apps-emulator-data.img`, 2 GiB partition, no snapshots and requested1536MiB RAM; the image enforces4096MiB and suggests16GiB host RAM (host has8GiB). It remained offline using both software and host graphics. Both temporary processes were stopped. The existing Medium_Phone_API_37.0 AVD, installed SDK and emulator were retained; no user data or emulator configuration was deleted.

Consequently installation, eight-screen visual review, UI-test execution, large-font/keyboard/TalkBack behavior, cold-launch flash and live system-theme changes are **unverified on a device**. Do not mistake source previews or compiled tests for measured device results. Run `./gradlew connectedDebugAndroidTest` once a device is online, then exercise System/Light/Dark across every module and reopen each preview draft.

The only milestone2 storage is device-local appearance and restorable preview state. Airplane-mode sample rendering follows from bundled data/no network permission; downloaded real-record scenarios, durable user drafts, recording/upload recovery, account boundaries and signed upgrades await functional milestones.

## Final build artifact

Final cached build completed successfully in20s. Development APK: `app/build/outputs/apk/debug/app-debug.apk` (18,367,179 bytes). SHA256: `0b0d96036394747cd18149f6f3826ce3c94df982795c1abd66a146776dced7e2`. Final signature verification passed. Release-ID unsigned APK: `app/build/outputs/apk/release/app-release-unsigned.apk`. UI test APK: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`.
