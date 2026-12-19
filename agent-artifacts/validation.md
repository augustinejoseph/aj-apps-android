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

## Library home/settings refinement — 2026-12-19

- Final offline JDK 17 invocation passed: `assembleDebug testDebugUnitTest lintDebug assembleDebugAndroidTest`. **14 JVM tests passed**; lint reports **0 errors, 44 advisory warnings**. `git diff --check` passed. No production build dependency was added.
- Replacement-installed the debug APK and test APK on the authorized Samsung S24 using `adb install -r`; both returned **Success**. Existing app data/accounts were retained. The application theme is now no-action-bar; only the splash-aware launcher uses the starting theme.
- The first seven-test run passed cover decoding and all four persistence tests, but two Compose UI tests had no visible hierarchy because the phone was locked. After the user unlocked it, the unchanged suite returned **OK (7 tests)**: `LibraryHomeTest` (2), `LibraryDeviceTest` (1), `LibraryPersistenceTest` (4).
- Focused tests verify cover decoding/downsampling and invalid-image rejection, aligned filter text, equal grid-card heights, grid/column switching, Reading now filtering, Settings → Sync queue access, absence of routine readiness/success text, absence of the native action bar, actual signed-in automatic cover rendering, Room account partitions, transactional reading mutations, conflicts/reset/version behavior and credential audience isolation. The JVM addition verifies that home progress follows the latest original/active-card state and excludes archived versions.
- Visually checked column/grid views and Settings: real cached covers, consistent card heights, aligned filters/view icon and Settings cards, and removal of the duplicate app-name title bar. Temporary private screenshots were deleted from both phone and host; none are stored in artifacts. Library was left on Books. No credentials, authorization codes, credential files or logcat were read/collected.
- The phone reported a DNS resolution failure for the Library origin during final visual inspection. Cached covers remained visible. Fresh network cover downloads and full live sync/import/offline/AI/sign-out flows are **not** claimed as verified by this change. No production deployment or migration was performed.

Installed debug APK: **19,079,026 bytes**; SHA-256 `bf2bea591d2429dffae815f720c1aa8534dc6e88ca21a74211dbae7efba04c2a`; package `com.aj.apps.dev`, version **0.6.0/code4**. The prior release APK is not rebuilt for this debug-only installation request.

## Library reader refinement — 2026-12-19

- Final JDK 17 offline debug build, 14 JVM tests, debug lint and Android-test compilation passed. Lint: **0 errors, 44 advisory warnings**. `git diff --check` passed. No new production dependency or backend change.
- Replacement-installed the final debug and test APKs on the connected, unlocked S24; both returned **Success**, preserving existing data/account access. No credentials, authorization codes or logcat were collected.
- Final focused device suite returned **OK (7 tests)**: `LibraryReaderUiTest` (3), `LibraryDeviceTest` (2), `LibraryHomeTest` (2). Tests cover reader toolbar search/close and destination/actions, chapter-boundary buttons and Contents, embedded illustration decoding, actual reader replacing the home header, settings sheet visibility/dismissal, actual home cover rendering and the previous home filters/grid/reading/queue checks.
- The saved-text reader test uses an isolated synthetic account partition, confirms a native selectable-text paragraph is displayed, navigates between two chapters, checks disabled first/last arrows, opens/dismisses Reading settings and opens Contents with the current section marked. It does not submit reading changes; its fixture record/files are removed afterward. The existing real account is not replaced or signed out.
- Visually checked the real book toolbar: back, bounded title/current view, search, reading settings and book actions; the duplicate Library header/tab/action stack is absent. The selected real book had no cached source while a refresh was pending. That inspection exposed misleading unfinished-extraction copy during loading; the final app now distinguishes loading, unavailable ready-book content and unfinished extraction. This is not evidence of fresh live content downloads.
- Full live network downloads, PDF rendering/zoom, selection annotation writes, offline/reconnect conflicts, AI and sign-out lifecycle were not rerun. Existing broader acceptance gates remain open. Temporary private screenshots were deleted from phone and host; none are stored in artifacts.

Final installed debug APK: **19,107,703 bytes**, SHA-256 `7971e6940947157b67902904bab244ed636bb830053da2937ffadf57b40777e7`, package `com.aj.apps.dev`, **0.6.0/code4**. Release APK was not rebuilt for this debug update.

## Server resume, grouped Contents, fullscreen and Apps — 2026-12-19

- Final offline JDK 17 debug build, **16 JVM tests**, debug lint and Android-test compilation passed. Lint: **0 errors, 44 advisory warnings**. Diff whitespace check passed; no new production dependency.
- Two new JVM checks verify choosing the latest nonempty server position across books/versions (regardless of import order) and deduplicating normalized chapter titles while preserving all source entries/untitled sections.
- Focused S24 suite returned **OK (12 tests)** and passed again against the final installed APK after the resume-lock change: `LibraryReaderUiTest` (4), `LibraryDeviceTest` (3), `LibraryHomeTest` (2), `NavigationTest` (3). The first run had one test-selector failure: its title count included the chapter heading behind the Contents popup. Restricting the matcher to clickable popup entries resolved it; no source content was deleted to satisfy the test.
- Isolated account fixtures verify explicit original resume over an older cache, restoring a non-active server card version/card, left-swipe over native selectable text, right-swipe, vertical-scroll preservation, fullscreen button, centre taps on native text and empty reader space, Back exit, long-press native text selection, settings/Contents and a single current entry for a repeated chapter. Fixture navigation does not submit real reading mutations, and fixture records/files are removed.
- Real signed-in device checks verify plain Library header/no duplicate title bar, automatic covers, reader/settings access, Your apps, and sign-out icon → confirmation → Cancel preserving the real account. Shared header search/navigation/date tests and existing home filters/grid/queue checks pass.
- A live resume attempt exposed that its read-only request waited behind the worker's entire sync lock. The final implementation reads the current credential snapshot and requests server books independently of that full-sync/download lock. Resume does not write/replace local state or discard pending operations. Authentication/account ownership remain enforced by the existing native endpoint.
- Final live Reading now tap successfully opened a real book at section **58 / 61** while its cached text remained available during background refresh. This verifies the server-target navigation path on the connected phone; it is not an independent production database audit or evidence of freshly downloaded source bytes. Temporary private screenshots were deleted from phone and host; none are stored in artifacts.
- Replacement-installation preserves existing accounts/data. No credentials, authorization codes, credential files or logcat were collected; no sign-out, deletion or production deployment/migration was performed. Zoomed-PDF panning is retained by disabling navigation swipes while zoomed; a real PDF rendering/panning acceptance run and broader offline/conflict/AI lifecycle remain open.

Final debug APK: **19,128,688 bytes**, SHA-256 `2217c3af0fc9f007bcf95e779181ad81c4e13b761e605b25ab39a232ea94d2a4`; `com.aj.apps.dev`, **0.6.0/code4**. Release APK was not rebuilt.

## Smooth reader, cached server resume and automatic selection tools — 2026-12-19

- Final JDK 17 offline debug build, **18 JVM tests**, debug lint and Android-test compilation passed. Lint: **0 errors, 44 advisory warnings**. Both repository diff whitespace checks passed. No new production dependency or schema migration.
- Replacement-installed the final debug and test APKs on the connected S24, preserving the existing account/data. Final focused suite: **OK (13 tests)** — LibraryReaderUiTest (5), LibraryDeviceTest (3), LibraryHomeTest (2), NavigationTest (3).
- Synthetic account fixtures verify quiet swipe progress callbacks, continuation-page heading suppression, automatic preferred Malayalam lookup after long press, full-paragraph no-meaning tools with Highlight submission callback, fullscreen/centre taps, Contents, settings and original/card-version resume. Annotation test callbacks do not execute real mutations; synthetic account files/records are removed and the prior dictionary-language preference is restored. A persisted server-target test verifies account partitioning and clearing an empty server snapshot.
- The real signed-in reader check now taps Reading now after its server target is cached and confirms reader controls within **2 seconds** of the tap. It opens no extra page, writes no reading position and verifies reader/settings navigation without changing the real account. The 60-second foreground loop and source/card warming path are implemented; this check does not establish a production polling latency guarantee.
- Dictionaries use the same public `.json` endpoints, normalization, preferred-language/fallback behavior and annotation range contract as the web app. Device dictionary checks use isolated cached fixtures; fresh production dictionary downloads, production highlight writes, offline/conflict reconciliation and PDF panning were not rerun. No credentials, authorization codes or logcat were collected.
- Related aj-library extractor changes pass Python discovery: **26 discovered, 17 executed, 9 database-dependent skips**; Black and whitespace checks pass. Reflowed outline URIs resolve globally; exact top-of-continuation chapter headers are omitted while original passage IDs and body text remain stable. The extractor has **not been deployed** and existing books have **not been re-extracted**. Android suppresses cached duplicate headings immediately; existing incorrect source chapter metadata needs deployment/re-extraction.

Final installed debug APK: **19,144,517 bytes**, SHA-256 `f7b8b6d6e112a9c3db4cea02b145e24e2761307f602a6f66def45148bf2ef313`; package `com.aj.apps.dev`, **0.6.0/code4**. Release APK was not rebuilt.

## Reader typography and dictionary settings — 2026-12-19

- Added persistent reading font, paragraph spacing (0.4–1.2 em) and letter spacing (0–0.05 em), alongside the existing size/line controls. Native selectable text updates immediately. Original PDF pages retain their layout.
- Bundled the seven TTF families already shipped by aj-library, with their OFL licenses, plus Android system serif/sans. Web-only OpenDyslexic WOFF2 and platform-dependent Georgia/Palatino were not added. Font assets add about 8.1 MiB before APK compression.
- Moved dictionary language to Library Settings, retaining the existing library-reader language preference and lookup fallback behavior.
- Offline JDK 17 assembleDebug, testDebugUnitTest (18 passed), lintDebug and assembleDebugAndroidTest passed. Added UI coverage for native typography updates, absence of dictionary language in the reader sheet, and its presence in app settings. Instrumentation compiled only; no device tests, installation or visual acceptance performed in this change.
- Extraction pipeline unchanged: EPUB/MOBI reading uses extracted sections; original PDF rendering still depends on section navigation.

## Folder inbox and original-file reader — 2026-12-19

- Added an account-scoped SAF folder inbox, launch/manual/hourly discovery, bounded recursive scanning, persistent receipts, content-hash deduplication, changed-edition review, non-destructive source-file removal and Wi-Fi/unmetered upload preference. Progress/annotation sync is not restricted to Wi-Fi. Originals are staged before upload and remain readable locally; successful uploads retain the original and remap queued reading changes to the server ID. No Room schema migration or production dependency was added.
- Added local PDF page navigation and sandboxed EPUB spine rendering with original images/styles, existing typography preferences, in-book selection tools, separate file-reader progress/annotations and access to the extracted/AI reader. Existing extracted positions remain the default for previously read books until explicitly switched. MOBI retains the existing server conversion and converted-EPUB download path.
- EPUB publisher scripts, external resources, file/content access and frames are blocked; only bounded ZIP resources and approved bundled fonts are served. No native JavaScript bridge is exposed. New imports still respect the 100 MiB limit.
- Testing uses com.aj.apps.librarytest plus synthetic account partitions and test-only documents. It has separate storage/keystore from com.aj.apps.dev. LibraryDeviceTest (real signed-in activity checks) was excluded. No production credentials, source books, annotation writes, uploads or AI generation were used in these tests.
- Successful emulator feature run: **OK (5 tests)** covering recursive provider scans, duplicate/renamed files, changed editions, file removal without deletion, upload-identity remapping, invalid input/path rejection, original EPUB content/images and script/external-resource blocking, chapter navigation/settings, and original PDF navigation without extracted source. The feature run also exposed/fixed WebView release timing and a test navigation wait.
- A broader earlier API 37 emulator run completed **17/20**, with EPUB navigation (subsequently passed), an activity teardown failure (subsequently passed in isolation), and an existing fullscreen Back assertion. The fullscreen Back assertion remained failing in isolation; the broader suite is not claimed passing.
- Final review fixed a UI-thread Room lookup in the original/extracted reader route and added a sixth test for switching readers without overwriting legacy progress. That test compiles. Two attempts to execute the clean-emulator six-case suite terminated before test output while Android system services reported ANRs; that final suite is **not** reported passed.
- The connected S24 accepted an initial isolated test-app installation, then disconnected before its instrumentation APK could install. Subsequent checks found no physical device and no paired wireless ADB service. Final normal debug installation and removal of the temporary com.aj.apps.librarytest package require phone reconnection. The original signed-in app was not replaced or exercised by the tests in this change.
- Web compatibility changes label file-version annotations as original-file passages. Typecheck and all **3 focused reader-preference tests** passed, including independent original/file progress. No web deployment or backend migration was performed.
- Real folder-picker permission acceptance, live server uploads/retries, background scheduling under device power restrictions, MOBI conversion and AI generation remain acceptance checks on the phone/server.

Final normal debug checks: fresh-process offline JDK 17 assembleDebug, testDebugUnitTest (**18 tests, 0 failures/errors**), lintDebug (**0 errors, 55 warnings**) and assembleDebugAndroidTest passed. Both repository whitespace checks passed. Final APK is **24,008,099 bytes**, SHA-256 `013b316b5e9b05630983fc7068d79cdfc5a21687ea234243dc9762c9978e2caa`, package **com.aj.apps.dev**, **0.6.0/code4**, at `app/build/outputs/apk/debug/app-debug.apk`. Final ADB device list was empty; **this normal APK has not been installed on the S24 in this change**.

### Reconnected S24 completion — 2026-12-19

- Reconnected SM-S921B completed the isolated instrumentation suite: **OK (21 tests)** in 22.669 seconds. All six folder/direct-reader tests passed, including legacy-progress preservation; reader typography, fullscreen Back, home/settings, persistence and navigation checks also passed. The earlier emulator-only fullscreen Back failure did not reproduce on the phone.
- These tests ran only in `com.aj.apps.librarytest`, using synthetic account partitions and documents. They did not exercise the signed-in production account or perform live library uploads/AI generation.
- Installed the verified normal `com.aj.apps.dev` **0.6.0/code4** APK with `adb install -r`: **Success**; package metadata confirms the update. Account/local storage was retained. Installed SHA-256: `013b316b5e9b05630983fc7068d79cdfc5a21687ea234243dc9762c9978e2caa` (24,008,099 bytes).
- Removed both temporary isolated app/test packages successfully. The normal app was not opened by these tests. Real SAF folder permission acceptance, live uploads, power-restricted periodic work, MOBI conversion and AI generation remain untested against the live account.
