# Milestones

1. **DONE — Documentation/audit:** source-backed inventory, authorization/conflict review, API gaps and Journal proof protocol. Completed audit recorded here; hardware proof belongs to milestone 3.
2. **DONE — Shared native design preview:** single app module, pinned tools, DataStore appearance, shared components, four sample homes, eight light/dark previews, debug APK and validation. See validation.md for exact execution results.
3. Journal proof: implement microphone foreground service and checkpointed capture; measure on Samsung before selecting a transcription engine.
4. Functional Journal: native sessions + Room + app-private media + WorkManager; complete capture to server result and audited feature parity.
5. Notes: rich editor, folders/images/versions/summaries, expenses and loans; reuse server financial invariants and conflict copies.
6. Health: integrate production sync contracts and audited tracking flows; per-feature offline tests.
7. Library: downloads, reader formats, versioned progress, annotations, import/AI workflows.
8. Release: parity ledger, recovery/auth/account tests, Samsung performance, signed upgrade preservation and installation docs.

Do not add Room tables, service permissions, transcription models or empty workers to the design preview. Add their implementations with the first real integration. Check each milestone against requirements and update validation/decisions before continuing.
