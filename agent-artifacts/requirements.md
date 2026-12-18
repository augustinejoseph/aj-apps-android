# Scope and acceptance

Milestone 1: inspect source and repository rules, record feature inventory, API gaps and a reproducible Journal proof protocol. Milestone 2: Kotlin/Compose app, API 26 minimum, four home previews, semantic themes, one persistent DataStore appearance preference, debug selector, shared header/sheet/navigation/action/status components and installable dev APK.

Native application content must wait for appearance restoration. System is default; explicit light/dark overrides device mode immediately without replacing the activity or clearing navigation/drafts. Appearance controls now live in the Your AJ apps popup, as requested by the user. No dynamic wallpaper colors, WebView, shared SSO, House, production deployment or production writes.

Later acceptance: downloaded records work offline; local captures/edits commit before upload; retries are idempotent; interrupted recording/uploads recover; authorized accounts partition records/files/jobs; concurrent web changes retain existing conflict rules; sign-out warns about pending work. Handle low storage, permission denial, auth expiry and processing errors without losing saved work. Validate signed updates and measure startup/scrolling/transcription on Samsung.

Offline target: Journal downloaded text/media, text/photo/audio capture; Notes downloaded notes/financial ledgers and supported edits; Health downloaded dashboards and tracking; Library downloaded books, progress and annotations. None of these integrations is claimed at milestone 2. Online dependencies: first sign-in, sync, remote media, server writing/translation/summary, Library import/AI and Health AI. Offline transcription is conditional on downloaded model and measured Samsung results.

## Approved milestone 3/4 scope update — 2026-12-17

User requested milestone 4 alongside 3 and authorized sibling aj-journal server changes. Default server is https://journal.ajoseph.dev. Target is S24, reported Android17/OneUI9.0; initially disconnected, subsequently installed/launched over authorized USB. Native transcription and dependent AI writing/translation are explicitly excluded; audio retains manual titles/body/tags. Existing website AI remains intact. Native content waits for restored appearance. Source may be built and checked without deployment, but device/live acceptance must remain marked pending.


## Production Journal UI — 2026-12-17

Approved scope: finish Journal; mark Notes, Health and Library unavailable. Version 0.5.0 opens the functional Journal activity directly, removes sample content and Compose previews, and uses real startup/account/sync/photo loading and empty/error states. Google sign-in uses the existing secure browser flow with progress and a verified callback to the launcher. Appearance/sign-out live in Your AJ apps. Existing local databases/files are retained. Only Journal needs the already-authored native authorization migration; no other app backend or database is changed. Backend deployment and live/hardware acceptance remain separate pending gates.
