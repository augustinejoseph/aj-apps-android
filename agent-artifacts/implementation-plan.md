# Milestones

1. **DONE — Documentation/audit:** source-backed inventory, authorization/conflict review, API gaps and Journal proof protocol. Completed audit recorded here; hardware proof belongs to milestone 3.
2. **DONE — Shared native design preview:** single app module, pinned tools, DataStore appearance, shared components, four sample homes, eight light/dark previews, debug APK and validation. See validation.md for exact execution results.
3. **SOURCE IMPLEMENTED — DEVICE GATE PENDING:** microphone foreground service, five-second WAV checkpoints, Room manifest, recovery and playback. Samsung S24 installation and launch passed; the user confirms the app works. Recording/recovery and performance measurements remain pending. Transcription removed by user request.
4. **SOURCE IMPLEMENTED — LIVE GATE PENDING:** native Journal sessions, Room/outbox, private media, WorkManager, text/photo/audio CRUD, search/tags/date/photo views, offline downloads, conflict copies, delete/restore and native server adapters. Deployment, live contracts and S24 validation remain pending. No transcription or dependent AI.
5. Notes: rich editor, folders/images/versions/summaries, expenses and loans; reuse server financial invariants and conflict copies.
6. Health: integrate production sync contracts and audited tracking flows; per-feature offline tests.
7. Library: downloads, reader formats, versioned progress, annotations, import/AI workflows.
8. Release: parity ledger, recovery/auth/account tests, Samsung performance, signed upgrade preservation and installation docs.

Do not add Room tables, service permissions, transcription models or empty workers to the design preview. Add their implementations with the first real integration. Check each milestone against requirements and update validation/decisions before continuing.
