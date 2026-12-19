# AJ Apps Android — resume here

## Milestone status — reviewed 2026-12-19

- [x] Milestone 1 — Documentation and source audit.
- [x] Milestone 2 — Shared native UI, theme/appearance and installation baseline.
- [ ] Milestone 3 — Recording/recovery source is built; physical recording/interruption/recovery and performance acceptance remain open.
- [ ] Milestone 4 — Journal implementation and UI are complete; remaining live upload/offline/conflict/deletion and recovery acceptance keeps this milestone open.

**The requested Journal home/gallery/editor refinement is DONE**, including installation on the connected Samsung S24 and the applicable UI/EXIF/date/search/viewer checks. This completes that UI work, not the outstanding gates for milestones 3 and 4. Notes and Health remain unavailable. Library source integration is implemented; see the Library update below for verification and remaining live/device gates.

## Current implementation

AJ Apps Dev 0.6.0/code4 opens Journal, with existing account/local data retained across replacement installs. Shared components and appearance live in `shared/`; Journal persistence, credentials, network, capture and presentation live in `journal/`. No WebView, native transcription or dependent AI was added. Sign-in uses the existing Journal browser Google flow.

Completed UI: Sync beside Apps; animated full-header search with Close; slim icon-only Journal/Photos/More bar with separate +; Queue/Trash/account in More and Calendar hidden; automatic account-private photo caching; text-free gallery; swipeable full-screen viewer with tap-to-toggle immersive details; right-side stacked Journal thumbnails/counts; status icons; shared write/photo editor with previews, add/remove, text, local drafts and calendar date pickers. Selected and cached images share EXIF orientation handling, including mirrored images.

## Verified evidence

- Debug build, nine JVM tests, lint (zero errors) and instrumentation compilation passed. The current UI update has 23 lint advisory warnings.
- S24 replacement installation and real signed-in entry/photo access were observed. Automatic photo rendering and gallery navigation work; account details and credentials are not stored in artifacts or logs.
- Phone checks cover icon navigation, shared search replacement/close, gallery flattening, composer preview add/remove/text retention, empty-save protection, picker-only dates, all eight EXIF orientations, viewer detail toggling, Calendar hidden from More, module switching/appearance/recreation and local database partition/pending mutation persistence. Signed-out tests are guarded to avoid altering an existing signed-in account.

## Remaining acceptance gates

Milestone 3: microphone permission denial; locked/background recording; call/audio-focus/privacy interruption; notification stop; process-death/segment recovery; low storage; Samsung performance/battery/thermal evidence.

Milestone 4: end-to-end creation/upload/retry for text/photos/audio; offline edits and restart/reconnect; real cross-device conflicts; deletion/restore; sign-out retention/discard and account isolation; background WorkManager and expired credential/rotation acceptance. Test doubles and database checks do not close these live gates. Signed-in reads/photo downloads are now evidenced; the full write/recovery contract is not.

No production deployment or migration was performed by this agent. Signed-in data access on the device establishes a working backend for the tested reads, but the deployed revision/migration state was not audited. The latest browser **Copy code** change requires separate backend deployment; an Android reinstall cannot publish it.

Read [validation](validation.md), [implementation plan](implementation-plan.md), [Journal setup](journal-setup.md), [design system](design-system.md), [architecture](architecture.md), [feature inventory](feature-inventory.md), [requirements](requirements.md), and [decisions](decisions.md). Server authorization/contracts are in [Journal native Android](../../aj-journal/agent-artifacts/native-android.md). Follow the linked loading/feedback guidance for future UI work.

## Library integration — 2026-12-18

Android 0.6.0/code4 implements Library under Apps using the existing Library backend and Journal-style Google device authorization. Shared theme, credentials, sign-in, header, navigation and Apps/account presentation are reused. Library has native PDF/normalized EPUB/MOBI reading, cards/summaries, progress/annotations/dictionaries, account-private downloads, Room/outbox/WorkManager, import/retry/cancel and explicit AI estimate/version controls.

Milestone 7 is **SOURCE IMPLEMENTED — LIVE/DEVICE GATE PENDING**. The backend’s additive migration and routes require normal deployment. No Android device was connected for Library acceptance. See [Library setup](library-setup.md) and the current Library validation entry. Earlier statements about Library being unavailable describe the previous Journal-only release.

Library 0.6.0/code4 was subsequently replacement-installed on the connected S24 at the user's request; installation and direct Library activity launch succeeded. See validation. Functional Library device/live acceptance is still pending.

## Library home refinement — 2026-12-19

The Library home/settings cleanup is implemented and replacement-installed on the connected S24 (0.6.0/code4). Filters align in one row with a grid/column toggle; cards have uniform heights; the duplicate Android title bar and routine readiness/success copy are removed. Bottom navigation is Books / Reading now / Settings; Sync queue remains in Settings. Cover decoding fixes an uninitialized sample size, renders cached thumbnails without waiting for sync, and supports retries.

Final debug build, **14 JVM tests**, lint (**0 errors, 44 warnings**) and test-APK compilation passed. After unlocking the phone, **seven focused device tests passed**, including actual signed-in automatic cover rendering, navigation, filter alignment, equal grid-card height, cover downsampling/corrupt-image handling and existing Library persistence/audience checks. See [validation](validation.md). Earlier Library device-pending notes are historical; full import/offline/conflict/AI/live-account lifecycle acceptance remains open.

## Library reader refinement — 2026-12-19

Reader cleanup is implemented and installed on the S24. Open books use one compact title/section toolbar with search, reading settings and book actions; the home header and horizontal tab chips no longer stack above the text. Text size/spacing and dictionary/PDF controls live in a sheet. Section navigation stays at the bottom. Illustration decoding also fixes the uninitialized sample-size failure.

Debug build, 14 JVM tests, lint (0 errors, 44 advisory warnings), test-APK compilation and seven focused phone checks passed. Checks cover actual reader chrome/settings, toolbar search/menu/navigation actions, saved-text chapter navigation/Contents, embedded illustrations and Library-home regressions. Full live import/offline/AI/account lifecycle acceptance remains separate; see [validation](validation.md).

## Resume, immersive reader and Apps account row — 2026-12-19

Reading now now opens the latest server reading location directly, carrying its original/card version and position into the reader. Contents groups repeated chapter titles from continuation pages without removing any source pages. Read supports left/right swipes, a fullscreen button beside Next, and animated centre-tap chrome/system-bar toggling; Back exits fullscreen first. Vertical scrolling, text selection and zoomed-PDF panning are preserved.

Shared headers use plain module names, including Library; the sheet title is Your apps. Sign-out is a right-aligned icon beside the email and retains the existing confirmation/retention flow. Final local checks: debug build, **16 JVM tests**, lint (**0 errors, 44 advisory warnings**), test-APK compilation and **12 focused S24 tests passed**. See [validation](validation.md) for scope and live acceptance limits.

Live final resume acceptance: Reading now opened the real server-selected book at section 58 / 61 on the S24. The final twelve-test suite passed again after making the read-only server snapshot independent of the full-sync lock. Temporary screenshots were removed.

Reader continuity update (2026-12-19): background server-resume caching, quiet page turns, chapter-boundary headings, and automatic dictionary/highlight tools are implemented. See validation.md for installed APK/check evidence and remaining extractor deployment limits.
