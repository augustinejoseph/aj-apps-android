# Decisions — 2026-12-17

- One Gradle app with shared and feature packages. No additional modules without demonstrated need.
- Use installed API36/Build Tools36, cached Gradle8.13 and JDK17 with AGP8.11.1; minimum26 unchanged. Keep API37 emulator.
- Preview has sample records only and no network permission. Do not build fake authentication, repositories or workers; Room/files/WorkManager arrive with functional data.
- One app-wide DataStore appearance. Reference's dark-only Health treatment is superseded by the explicit shared appearance requirement. No wallpaper colors. Permanent control placement deferred; selector is debug-only.
- Preserve navigation/draft state through appearance and module switches with ViewModel + SavedStateHandle. Preview drafts are not a durable editor contract.
- Native sessions require per-backend authorization extensions; no shared SSO or cookie extraction. Proposed contracts require implementation and security validation in functional milestones.
- No WebView. No backend/production data/deployments changed. No signing keys or secrets tracked.
- Transcription engine remains unselected until Samsung benchmark. Browser worker implementation is evidence of behavior, not reusable native code.

- Startup on API31+ persists application night mode; API26–30 disables the initial OS preview and waits for DataStore before releasing the first draw. No theme transition recreates the activity for uiMode changes. Physical launch/appearance verification remains pending.
- Device validation remains pending: the existing API37 emulator needs more disk/RAM than available by default and stayed offline in temporary reduced-disk attempts. Keep the installed AVD; resume validation on Samsung or a bootable emulator.

## Approved extension — 2026-12-17

- Implement milestones3–4 in Android and sibling Journal source. Default https://journal.ajoseph.dev; S24 Android17/OneUI9.0 reported by user; initially disconnected, subsequently installed/launched over authorized USB. Do not claim measured hardware results.
- Skip native transcription and dependent AI entirely. Native audio receives manual text and is not left waiting for processing; existing browser transcription is retained.
- Introduce Room2.7.2 using Java annotation processing for the small manifest/outbox schemas, avoiding another Kotlin compiler plugin. WorkManager2.10.1 uses the existing Kotlin/AGP toolchain. No new SDK/JDK/emulator/model is installed.
- Use five-second PCM WAV checkpoints for deterministic decoding/recovery and bounded-memory concatenation. Keep original proof files after attaching to Journal; account discard is explicit. The website now joins independent WAV headers correctly.
- Use verified HTTPS app links on the supplied domain with PKCE/state and an owner confirmation. Provide a code-paste fallback using the same proof. Publish only the existing debug certificate association; release association awaits actual release signing.
- Use safe repeated paged snapshots including tombstones, rather than an unsafe timestamp high-water mark. Pending local edits take precedence and conflicts retain new copies. More efficient incremental sync can follow measured need.
- Native delete preserves server tombstones and local Trash; restore creates a new entry. Sign-out exposes sync/retain/discard choices and serializes revocation with credential rotation. No production deployment or migration was run.

## Photo navigation and appearance follow-up — 2026-12-17

- User requested moving the appearance toggle to **Your AJ apps**. Replaced the debug-only home chips with a persistent System/Light/Dark segmented selector in that sheet; Settings opens the same sheet. This supersedes the original deferred-placement decision.
- Root Journal Photos/Queue destinations, Calendar/Trash links and the + action now launch the functional Journal destinations/creation menu instead of sample destinations/drafts. Photo actions remain visible with an explicit sign-in requirement while signed out; account authorization is still required for storing/syncing Journal photos. No backend authentication bypass was added.
- Android-only test dependencies now pin Espresso3.7.0 and runner1.7.0 to avoid the removed reflective InputManager API on the connected S24. Production dependencies are unchanged.


## Production Journal UI — 2026-12-17

Approved scope: finish Journal; mark Notes, Health and Library unavailable. Version 0.5.0 opens the functional Journal activity directly, removes sample content and Compose previews, and uses real startup/account/sync/photo loading and empty/error states. Google sign-in uses the existing secure browser flow with progress and a verified callback to the launcher. Appearance/sign-out live in Your AJ apps. Existing local databases/files are retained. Only Journal needs the already-authored native authorization migration; no other app backend or database is changed. Backend deployment and live/hardware acceptance remain separate pending gates.


## Library integration — 2026-12-18

The user authorized all Library work and confirmed `https://library.ajoseph.dev` as the existing backend. Reuse Journal's Google browser authorization and PKCE/device-code design, with Library-local grant/device tables and credentials; preserve the existing Library identity and domain handlers. Browser cookie/origin guards remain intact. Android uses shared chrome, appearance, sign-in and parameterized encrypted credentials. Original PDFs use Android PdfRenderer; normalized EPUB/MOBI use native text/images, preserving the no-WebView direction. The existing direct-to-R2 contract retries complete originals by hash; no new byte-range upload service or AI backend is introduced. Large content is stored as atomic private files, while Room transactions own reading mutations/outbox records. JVM-only org.json enables meaningful reducer tests without a connected Android device and adds no production dependency. No production writes/deployment or device acceptance is claimed.
