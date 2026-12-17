# Scope and acceptance

Milestone 1: inspect source and repository rules, record feature inventory, API gaps and a reproducible Journal proof protocol. Milestone 2: Kotlin/Compose app, API 26 minimum, four home previews, semantic themes, one persistent DataStore appearance preference, debug selector, shared header/sheet/navigation/action/status components and installable dev APK.

Native application content must wait for appearance restoration. System is default; explicit light/dark overrides device mode immediately without replacing the activity or clearing navigation/drafts. Permanent selector placement is deferred. No dynamic wallpaper colors, WebView, shared SSO, House, production deployment or production writes.

Later acceptance: downloaded records work offline; local captures/edits commit before upload; retries are idempotent; interrupted recording/uploads recover; authorized accounts partition records/files/jobs; concurrent web changes retain existing conflict rules; sign-out warns about pending work. Handle low storage, permission denial, auth expiry and processing errors without losing saved work. Validate signed updates and measure startup/scrolling/transcription on Samsung.

Offline target: Journal downloaded text/media, text/photo/audio capture; Notes downloaded notes/financial ledgers and supported edits; Health downloaded dashboards and tracking; Library downloaded books, progress and annotations. None of these integrations is claimed at milestone 2. Online dependencies: first sign-in, sync, remote media, server writing/translation/summary, Library import/AI and Health AI. Offline transcription is conditional on downloaded model and measured Samsung results.
