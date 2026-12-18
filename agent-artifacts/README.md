# AJ Apps Android — resume here

Milestones 1 and 2 are done. **Milestone 3 recording/recovery and milestone 4 functional Journal source are implemented; S24 installation/launch are verified and the user reports the app working; recording/recovery and live server acceptance remain pending.** Do not equate source/build completion with a hardware proof.

- [x] Milestone 1 — Documentation and audit
- [x] Milestone 2 — Shared native design preview
- [ ] Milestone 3 — Recording implementation built; physical-device gate pending
- [ ] Milestone 4 — Native Journal + server adapters built; deployment/live integration gate pending

User scope update on 2026-12-17: implement milestones 3 and 4, allow changes to sibling `aj-journal`, target Samsung S24 (user reports Android 17 / One UI 9.0; subsequently connected over USB and installed successfully), default server `https://journal.ajoseph.dev`. Skip native transcription entirely, including dependent AI writing/translation. No model or engine was added. Production websites, migrations and data were not deployed or changed.

Read [Journal setup](journal-setup.md), [validation](validation.md), [requirements](requirements.md), [implementation plan](implementation-plan.md), [design system](design-system.md), [architecture](architecture.md), [feature inventory](feature-inventory.md), and [decisions](decisions.md). Backend contracts/migration are in `../../aj-journal/agent-artifacts/native-android.md`.

Current UI: version 0.5.0/code3 opens real Journal directly. Signed-out users see **Sign in with Google** with a loading state; authorization uses the existing Journal browser Google flow and verified callback. Account/startup/sync/photo loading, actionable empty/error states and real local drafts replace the sample shell. Appearance and sign-out are in **Your AJ apps**. Notes, Health and Library are explicitly unavailable, as requested; their backends and databases are unchanged.

No production migration or server deployment was performed. Journal’s device/session tables are confined to its existing database. The remaining gates are real backend authentication/media/sync acceptance and S24 recording/recovery checks. See validation for current build/device results.

Version 0.5.0/code3 is installed on the S24 with existing data retained. Debug/release builds, nine JVM tests and lint (0 errors) pass; all five UI/local-persistence instrumentation checks have passed on the S24. Signed-out Journal was visually verified. These checks do not close the live backend or microphone/recovery gates.

UI implementation must follow [design-system loading requirements](design-system.md) and the linked Journal loading guidance: loaders, placeholders/skeletons/shimmers when appropriate, real empty/error states, accessibility and reduced motion. Browser Google/authorization/return loading is implemented in the Journal backend; deploy that source separately from Android.
