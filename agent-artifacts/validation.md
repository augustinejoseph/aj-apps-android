# Validation

Environment audit: SDK platforms android-35/android-36; Build Tools 35.0.0/35.0.1/36.0.0; platform-tools 37.0.3; cached Gradle 8.13; cached Temurin 17.0.15; Android Studio bundled JBR25 is unsuitable for this pinned Gradle. About 11 GiB free at start. Existing API37 emulator is retained. No transcription models or redundant SDKs downloaded.

Hardware recording/transcription, real authentication, server synchronization, offline real records and signed upgrades are outside milestone 2 and untested.

## Milestone 2 checks — historical baseline, 2026-12-17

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

## Milestone 2 build artifact (superseded below)

Final cached build completed successfully in20s. Development APK: `app/build/outputs/apk/debug/app-debug.apk` (18,367,179 bytes). SHA256: `0b0d96036394747cd18149f6f3826ce3c94df982795c1abd66a146776dced7e2`. Final signature verification passed. Release-ID unsigned APK: `app/build/outputs/apk/release/app-release-unsigned.apk`. UI test APK: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`.


## Milestone 3/4 source validation — 2026-12-17 (current)

Scope: recording and functional native Journal plus sibling server adapters. Native transcription and dependent AI were removed by user request. S24 Android17/OneUI9.0 was reported by the user. It was disconnected during the build checks below; subsequent USB installation and launch are recorded in the device update below.

- Final `assembleDebug`, `assembleRelease`, `testDebugUnitTest`, `lintDebug` and `assembleDebugAndroidTest` all succeeded. Final build completed in41s using the installed SDK/JDK. Release remains unsigned.
- JVM tests: **9 passed**, no failures/errors. Existing appearance/module checks plus ordered PCM/WAV concatenation, malformed/truncated audio rejection, HTTPS-origin validation, finalized-orphan recovery, partial-file retention, missing/corrupt segment detection and browser-container byte preservation.
- Instrumentation tests compile: the existing appearance/navigation recreation test, Room persistence/account partition/newer-mutation acknowledgment test, and camera EXIF-orientation test. **None executed**; no physical device was connected during those build checks. Subsequent connection/installation did not run the instrumentation suite.
- Lint: **0 errors, 31 warnings**. Categories include pinned dependency/update notices, synchronous credential persistence, application-context singleton hints, storage-allocation suggestions, KTX suggestions and platform ExifInterface guidance. No missing-permission or wake-lock diagnostic remains. Synchronous credential commits deliberately finish before presenting successful sign-in; context singletons retain application context only.
- Sibling `aj-journal`: lint, typecheck, **140 tests across18 files**, and production webpack build passed. New coverage checks PKCE, owner isolation, cookie/bearer separation, code consumption, stale edits, lost-response retries, rate limits, bounded request bodies, paged tombstones/media and WAV interoperability. Existing browser tests still pass.
- Fresh, isolated PostgreSQL17 instance: migrations0000–0003 plus `tests/native-migration.sql` passed. Verified content-version trigger, stale update rejection, one-use code deletion and rotation compare-and-swap. Temporary server/data were removed. Drizzle generate reports **no schema changes** against the checked-in snapshot. This was not a production migration or a test against real Google/R2 services.
- Debug APK signature verified against the existing development certificate; its public fingerprint matches the prepared domain association. No release key/model/engine was generated or downloaded.

Current debug APK: `app/build/outputs/apk/debug/app-debug.apk`, version0.4.0/code2, **19,079,916 bytes**. SHA256: `894421299d9f1663fc203e98919b8710aca0160f1e61c07fec33f35d76111b3c`. Unsigned release: `app/build/outputs/apk/release/app-release-unsigned.apk`. Device tests: `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`.

Still unverified: physical microphone/locked-screen capture, calls/focus/privacy interruption, process-death recovery on Android, actual full-storage failures, camera/photo-picker permissions/orientation, codec decoding on S24, foreground notification behavior, background WorkManager scheduling, Keystore operations, live Google authorization/app-link verification, live R2 upload/retry/download, real cross-device conflicts, signed upgrade preservation, large fonts/TalkBack/keyboard, and Samsung battery/thermal/performance measurements. See [Journal setup](journal-setup.md) for the reproducible acceptance protocol. Production deployment and migration were intentionally not performed; milestones3–4 remain open at those acceptance gates.


## S24 installation and user confirmation — 2026-12-17

- The user connected and authorized USB debugging. ADB identified the physical Samsung as **SM-S921B** (S24); the existing emulator was also present, so installation explicitly targeted the physical phone.
- `adb -s <S24-serial> install -r app/build/outputs/apk/debug/app-debug.apk` returned **Success**. Installed artifact: **AJ Apps Dev0.4.0/code2**, package `com.aj.apps.dev`, the current debug APK/hash recorded above. Replacement installation preserved any existing app data.
- `adb -s <S24-serial> shell am start -W -n com.aj.apps.dev/com.aj.apps.MainActivity` returned **Status: ok**, **LaunchState: COLD**, TotalTime658ms / WaitTime674ms. These are one ADB launch observation, not a repeated startup benchmark.
- The user subsequently confirmed **“working.”** This records successful installation/launch and general user confirmation; no specific recording, synchronization or recovery scenario was reported as tested.
- Android17 / OneUI9.0 remain user-reported; no OS/build-number inspection was performed. Instrumentation tests, the recording/recovery protocol, live server authentication/media/sync, accessibility and performance checks remain pending. No production migration/deployment was performed as part of installation.


## Appearance popup and photo-navigation update — 2026-12-17

- Moved persisted System/Light/Dark controls into **Your AJ apps**, removed home debug chips, and made Settings open that sheet. Root Journal Photos/Queue, Calendar/Trash and + now open functional destinations/creation actions. Signed-out photo actions are visible with an explicit sign-in requirement. Backend deployment/authentication requirements are unchanged.
- Debug build, nine JVM tests, lint (no errors) and test APK compilation passed. Updated debug APK was installed on the physical S24 with replacement installation, preserving app data.
- **Two focused instrumentation tests passed on the S24**: appearance changes from the apps popup preserve the Notes preview draft/destination through module switches and recreation; root Photos opens the functional Journal destination and exposes Add photos / Take photo rather than a preview placeholder. The tests restore the prior appearance preference.
- Initial execution exposed an obsolete Espresso reflective InputManager call. Test-only Espresso3.7.0 and runner1.7.0 fixed that compatibility issue. The final rerun returned **OK (2 tests)**. Production dependencies were unchanged.
- Current installed debug APK: **19,079,916 bytes**, SHA256 `18c6f971bd88758985dc60400ca163e460076f655296ebe1e095930eb24301d7`. Version remains0.4.0/code2. Earlier artifact hashes above are historical. The existing unsigned release APK was not rebuilt in this follow-up.
- These checks did not perform photo uploads, camera capture, recording, authentication or live sync. Room persistence/EXIF instrumentation tests remain unexecuted. Their acceptance gates remain pending.


## Journal production UI update — 2026-12-17

- Version 0.5.0/code3 removes the sample launcher, disposable preview state and Compose preview tooling. Journal is the launcher itself; Notes, Health and Library explicitly show unavailable states. Appearance and sign-out are in Your AJ apps. No other backend/database was changed.
- Signed-out UI has Sign in with Google with disabled progress state; account restoration, sync, actions and photo decoding have loading UI. Real empty/error states replace all fake entries/metrics. Existing local database names, audio paths and account partitions are retained. The callback targets the existing single-task launcher.
- `assembleDebug assembleRelease testDebugUnitTest lintDebug assembleDebugAndroidTest`: passed after removing a splash/composition startup dependency. Nine JVM tests passed; lint reports 0 errors and 28 warnings. Release APK is unsigned.
- First device UI run found no Compose hierarchy; removed the splash hold condition to avoid waiting on composition. Subsequent device inspection confirmed the phone lock screen also prevented UI access. Failed runs are not counted as acceptance.
- Current debug APK: 17,874,627 bytes, SHA256 `368af67045af848f93311420dc7e1bdaa73f8623f4ac0c62331a66de38ea9984`. Earlier hashes/versions are historical.
- Replacement installation of 0.5.0/code3 succeeded on the S24, preserving app data. All five instrumentation checks passed across two runs: Room account isolation/reopen/conditional acknowledgement and camera EXIF decoding (2 tests), then signed-out Google UI, unavailable apps/appearance/recreation, and sign-in progress/duplicate prevention (3 tests). The UI rerun was performed after the user unlocked the phone and returned `OK (3 tests)`. Tests restore the previous appearance and do not sign in, record or upload user content.
- Final physical-phone cold launch returned Status: ok, TotalTime 557ms / WaitTime 583ms (single observation). Visually confirmed actual signed-out Journal screen with Google button and no sample content; left Journal open.
- Live Google authorization/callback, server media uploads/sync, recording/recovery under interruptions, accessibility and release signing remain unvalidated. Backend migration/endpoints/asset association still require normal production deployment.

## Journal home refinement — 2026-12-18

- Built final source with installed Homebrew JDK 17 and cached dependencies: `assembleDebug`, `testDebugUnitTest`, `lintDebug`, `assembleDebugAndroidTest` passed. Nine JVM tests passed; lint reports 0 errors and 18 warnings. `git diff --check` passed.
- Updated AJ Apps Dev on the USB-connected Samsung S24 using `adb install -r`; existing account and local data retained. No credential files, auth codes, tokens or logcat output were read/logged.
- Focused physical-device instrumentation returned `OK (4 tests)`: NavigationTest (Sync/Apps actions, selected Photos and all four destination callbacks), AppUiTest (module switching/recreation/appearance, with signed-out checks guarded to preserve an existing account), SignInLoadingTest. Repeated against the final installed APK after photo-layout polish.
- Visually checked the signed-in home: Sync beside Apps, two-column photo cards, floating Journal/Photos/Queue/More navigation and separate circular create button. Confirmed compact square download placeholders and New Journal entry choices on the final installation. Private screenshots were used only temporarily, not added to artifacts.
- No entries were created/deleted, no media downloaded for acceptance, no sign-out or credential changes performed. Live upload/download, microphone/recovery, and broader backend acceptance were not rerun for this UI change. Calendar retains its existing date-filter behavior.

## Follow-up gallery/editor refinement — 2026-12-18

- Final JDK 17 offline build: assembleDebug, testDebugUnitTest, lintDebug and assembleDebugAndroidTest passed. Nine JVM tests passed; lint has 0 errors and 22 warnings (including optional KTX/style/storage guidance). Diff whitespace check passed.
- Updated AJ Apps Dev on the connected S24 with `install -r`, retaining the existing account/data. No credentials, tokens, authorization codes or logcat collected. Temporary private screen captures are excluded from artifacts.
- Focused phone suite covers icon-only navigation/search, hidden Queue, gallery flattening (all photos, excluding audio/deleted entries), composer empty-save protection, photo preview add/remove with text preservation, app switching/recreation/appearance, sign-in loading, database partitions/pending mutations, and camera EXIF decoding. The runner reports eight tests; the signed-out account test is assumption-guarded and skips when an existing signed-in account is present.
- Visually verified real automatic photo rendering in Journal details and the text-free three-column gallery, slim floating controls/separate +, and search immediately left of Sync. Full-screen viewer and aligned menu/editor actions use real data/components, with no sample homes.
- No deliberate entry creation/deletion/sign-out or live upload test was performed. Existing recording/recovery and end-to-end upload gates remain. Date changes are supported for not-yet-uploaded entries; remote dates are read-only under the existing server PATCH contract.
- Final read-only signed-in acceptance test also passed separately (`OK (1 test)`): opens a real gallery photo in the full-screen viewer, closes it, opens More → Queue, opens + → Add photos, verifies Save is disabled with no selection, closes the empty composer without creating a draft, and returns to Photos. The eight-test focused suite had already passed against the final app APK. Test APK compilation and lint passed again after adding this acceptance test.

## Preview, cards, header and viewer refinement — 2026-12-18

- Debug build, nine JVM tests, lint and Android-test compilation passed. Lint: 0 errors, 23 advisory warnings. `git diff --check` passed. Installed the debug update on the S24 with `install -r`; no credential/logcat collection or data clearing.
- Phone checks passed for all eight EXIF orientations in selected-photo URI previews, including mirrored cases: decoded dimensions and corner colors are asserted. Cached media and previews now share the orientation transform.
- Shared search open/type/close test passed, including toolbar replacement and restoration. Signed-in gallery flow passed with image taps hiding/showing viewer overlays and with Calendar absent from More. Existing gallery/composer/account partition/EXIF/loading checks passed; signed-out checks remain assumption-guarded to preserve the account.
- Calendar selection passed separately after correcting the test locator to Material's full-date day text: picked 20 December 2026 and received `2026-12-20`, with no editable text field exposed. Earlier failures were test-locator mismatches, not date-picker failures; the calendar test was rerun alone after correction.
- Journal cards now use the supplied reference structure: text on the left, rounded thumbnail stack/count badge on the right. Routine state labels are icons with accessible descriptions. Picker-style dates were visually checked in the photo editor. Temporary screen captures were removed and are not stored in artifacts.
- No upload, recording/recovery, deletion or sign-out acceptance was performed for this presentation change. No private entries were deliberately saved as part of these checks.

## Milestone handoff review and browser copy — 2026-12-18

The handoff and implementation plan now mark the requested Journal UI refinement DONE, using the build/device evidence above. Milestones 3 (recording/recovery) and 4 (full live Journal integration) remain open only at their listed unverified gates. Real signed-in reads and automatic photo downloads are now recorded instead of the earlier blanket live-access-pending statement; no production deployment/revision audit is inferred.

Sibling Journal now includes a browser fallback Copy code control. Its focused native/copy tests (22), typecheck and lint passed. Success, denied/missing clipboard handling, exact CSP hashes and privacy headers are covered with synthetic codes. This web change still requires backend deployment; Android was not rebuilt because only handoff documents changed here.


## Library integration — 2026-12-18

Android version **0.6.0/code4** implements Library under Apps, using the existing Library backend and the same Google/browser/PKCE/one-time-code design as Journal. Existing Journal preferences, credentials, recording paths and databases are preserved while theme/sign-in/credential components move to `shared/`. Library uses independent account storage and an additive backend migration. See [Library setup](library-setup.md).

Executed local checks:

- Android debug and unsigned release builds, JVM tests, debug lint and instrumentation compilation passed. **13 JVM tests passed**: nine existing tests plus four Library reducer tests covering stale progress after reset, independent versions, note conflicts/bookmark deduplication, replayed conflict receipts and server-compatible timestamps.
- Android instrumentation covers Library Room account partitioning/transactional outbox, encrypted credential audience isolation and reading-model behavior. **Compiled only; not executed.** Journal UI tests were updated for the shared component imports and Library availability.
- Library backend typecheck and production webpack build passed. Normal unit run: **91 passed, 17 database tests skipped**. A fresh, isolated PostgreSQL 17 database at `127.0.0.1:55438` applied all migrations including `0008_high_tusk.sql`; the complete run returned **108 passed, none skipped**. Additional SQL checks verified wrong-verifier rejection, single-use consumption/replay rejection and old-token removal on rotation. That temporary database was stopped and removed. No production database was touched.
- **Seven focused Chrome browser checks passed**: Library intent/copy-code callback, malformed callback rejection, cookie rejection on the native API/debug domain association and four existing PWA checks. The browser callback test found Library's global Referrer-Policy overriding the callback header; the callback route override and HTML meta policy now pass the real production-server check.
- The broader existing web browser suite was attempted. Four tests passed, two failed and the next test was interrupted before the remaining 64 ran. Failures were selectors in unchanged web UI/tests: `.document-details dl` now matches both token usage and author details; the offline/source-linked test waits for a `Book view` control while the reader is immersive. The interrupted mobile test similarly waited for hidden `Expand sidebar`. The unrelated web reader/tests were not changed to address these failures; the full browser suite is not reported as passing.
- `adb devices -l` returned **no connected devices**. Library was not installed or exercised on a physical phone. Real Google sign-in, backend deployment/migration, actual R2/Groq/QStash flows, offline/reconnect conflicts and device performance/accessibility remain open acceptance gates.
- Debug APK signature matches the existing development certificate SHA-256 `42:A8:95:64:13:B8:D6:3D:F7:1D:8A:C9:18:D4:FD:1A:BD:38:57:EC:83:60:24:6E:F7:E4:7F:8A:AF:62:BB:2F`; Library's debug asset association uses that fingerprint. AAPT confirms `com.aj.apps.dev`, version `0.6.0`/`4`, minimum 26 and target 36. Release remains unsigned.

Current artifacts: `app/build/outputs/apk/debug/app-debug.apk`, `app/build/outputs/apk/release/app-release-unsigned.apk`, and `app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk`. Build output is local; no release key or production deployment was created.

Final Library debug APK: **19,058,967 bytes**, SHA-256 `10d809fcd4daf39afa733d8a51f48d2079a545eec0f83a5d3a8c04942512c1d5`. Final lint: **0 errors, 43 warnings**. Final debug/release/unit/lint/instrumentation-compilation invocation succeeded.


## Library installation on S24 — 2026-12-18

User requested installation on the connected phone. ADB identified an authorized Samsung SM-S921B (S24). Replacement installation (`adb install -r`) of the final AJ Apps Dev 0.6.0/code4 APK returned **Success**, without uninstalling or clearing app data. Launching `com.aj.apps.dev/com.aj.apps.library.LibraryActivity` returned **Status: ok**, cold launch TotalTime 671 ms / WaitTime 720 ms (one observation). Library was left open. This establishes installation and activity launch only; real Google login, backend deployment/migration, reading/sync acceptance and instrumentation execution remain unverified.
