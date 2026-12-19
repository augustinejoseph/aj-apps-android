# Milestones

1. **DONE — Documentation/audit:** source-backed inventory, authorization/conflict review, API gaps and Journal proof protocol. Completed audit recorded here; hardware proof belongs to milestone 3.
2. **DONE — Shared native design preview:** single app module, pinned tools, DataStore appearance, shared components, four sample homes, eight light/dark previews, debug APK and validation. See validation.md for exact execution results.
3. **SOURCE IMPLEMENTED — DEVICE GATE PENDING:** microphone foreground service, five-second WAV checkpoints, Room manifest, recovery and playback. Samsung S24 installation and launch passed; the user confirms the app works. Recording/recovery and performance measurements remain pending. Transcription removed by user request.
4. **SOURCE IMPLEMENTED — LIVE GATE PENDING:** native Journal sessions, Room/outbox, private media, WorkManager, text/photo/audio CRUD, search/tags/date/photo views, offline downloads, conflict copies, delete/restore and native server adapters. Journal UI and physical-device UI acceptance are DONE (2026-12-18), including signed-in reads and automatic photos. Live uploads/retries/offline edits/conflicts/deletion and recovery acceptance remain pending; deployed revision/migration status was not audited. No transcription or dependent AI.
5. Notes: rich editor, folders/images/versions/summaries, expenses and loans; reuse server financial invariants and conflict copies.
6. Health: integrate production sync contracts and audited tracking flows; per-feature offline tests.
7. **SOURCE IMPLEMENTED — LIVE/DEVICE GATE PENDING:** Library authentication, native readers, downloads, versioned progress, annotations/dictionaries, import/AI controls and durable synchronization. See [Library setup](library-setup.md); backend deployment and physical acceptance remain open.
8. Release: parity ledger, recovery/auth/account tests, Samsung performance, signed upgrade preservation and installation docs.

Do not add Room tables, service permissions, transcription models or empty workers to the design preview. Add their implementations with the first real integration. Check each milestone against requirements and update validation/decisions before continuing.

## Completed Journal UI work — 2026-12-18

- [x] Shared header/search, theme/appearance and compact floating navigation.
- [x] Gallery/immersive viewer, stacked feed photos, automatic photo cache and status icons.
- [x] Write/photo editor, durable draft import, add/remove previews, EXIF orientation and date pickers.
- [x] Install on S24 with retained data; build/unit/lint and applicable phone UI/EXIF/picker/search/viewer checks.
- [x] Browser fallback Copy code implementation (sibling Journal source); validation is recorded there. Backend deployment is separate.

The above UI work is done. Milestones 3 and 4 stay open until the remaining device/live gates listed in the handoff and Journal setup pass; do not use UI completion as recording/recovery or full synchronization acceptance.
