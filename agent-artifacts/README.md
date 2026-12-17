# AJ Apps Android — resume here

**Progress: milestones 1 and 2 are done. Milestone 3 is next and has not started.**

- [x] Milestone 1 — Documentation and audit
- [x] Milestone 2 — Shared native design preview
- [ ] Milestone 3 — Journal technical proof

Device/visual validation remains pending; see [validation](validation.md) for measured results and limitations.

Scope: implement milestones 1 and 2 of the supplied Native Android Build Plan. Four native modules; House excluded. Existing websites are untouched.

Read requirements, feature-inventory and architecture before implementing integrations. Read validation for actual check results. Milestone 2 is a design preview with SAMPLE content, not a functional replacement for the websites. Milestone 3 is next: Samsung recording and transcription proof.

Documents: [requirements](requirements.md), [implementation plan](implementation-plan.md), [design system](design-system.md), [architecture](architecture.md), [feature inventory](feature-inventory.md), [validation](validation.md), [decisions](decisions.md).

Open the project folder in Android Studio, select JDK 17 (not the bundled JBR 25), sync, then run app/debug. Command line: JAVA_HOME=<JDK17> ./gradlew assembleDebug testDebugUnitTest lintDebug. APK: app/build/outputs/apk/debug/app-debug.apk. Install: adb install -r app/build/outputs/apk/debug/app-debug.apk. Release ID com.aj.apps; development ID com.aj.apps.dev. No release signing keys are supplied.

Debug appearance controls are intentionally temporary. Apps opens a four-module sheet. Each module retains its selected destination and preview draft. All sample data is bundled; network permission is absent. Preview drafts are SavedStateHandle state, not durable user records. Do not enter important or sensitive content.
