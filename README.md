# AJ Apps Android

Native Compose app for Journal, Notes, Health and Library. **Journal opens directly. Library is implemented under Apps with its own existing account connection, native readers, offline books, annotations, import and AI controls. Notes and Health remain unavailable.** No transcription or dependent AI is included in native Journal, as requested.

Read [agent-artifacts/README.md](agent-artifacts/README.md) for progress and [Journal setup](agent-artifacts/journal-setup.md) for server/device acceptance steps. Journal defaults to `https://journal.ajoseph.dev`; its new server migration and endpoints must be deployed before sign-in/sync works. No production deployment or migration was performed here.

Open in Android Studio with **JDK 17**, sync, then run debug. API 26+, compile/target 36. Version 0.6.0 (code 4) preserves existing appearance preferences and local Journal data.

```sh
export JAVA_HOME="<path-to-jdk-17>"
./gradlew assembleDebug testDebugUnitTest lintDebug assembleDebugAndroidTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug app is **AJ Apps Dev** (`com.aj.apps.dev`); unsigned release is **AJ Apps** (`com.aj.apps`). Development and release can coexist. No release signing keys were generated.

Launch opens Journal. When signed out, **Sign in with Google** starts the existing Journal backend’s secure browser flow, with a disabled loading button while starting/returning. The verified callback returns to the same activity; a single-use code fallback is under **Having trouble signing in?**. No separate Android Google account database is introduced.

After sign-in, **Write**, **Add photos**, **Take photo**, **Record**, editing, search/tags, Queue/retry, media playback and offline downloads use real account data. Startup, sync, actions and photo decoding have loading states; empty/error states offer relevant actions. No sample entries, metrics, demo drafts or preview screens remain. **Keep draft** retains work locally. Visible photos load automatically into the private offline cache. The Photos gallery opens a full-screen swipe viewer. New photo entries support previews, removal and text before saving. Queue is in More; Calendar is hidden for now. Header search expands within the toolbar with an animated close action. Dates use calendar pickers. Journal cards show stacked photo thumbnails on the right, and photo-viewer taps toggle immersive viewing/details. Routine sync/draft states use icons.

Deletion queues permanent server deletion but keeps a local Trash copy. **Restore as new entry** creates new identities and requires media to be on this device. Sign-out offers sync first, retention or explicit local discard and revokes the device connection online. Signing back into the same server/account reveals retained local work; another account cannot read its records, files or queue.

System/Light/Dark appearance and Journal sign-out live in **Your AJ apps**. Notes and Health display unavailable states without fake content. Their backends/databases are unchanged; Journal’s device authorization tables belong only to the existing Journal .edatabase. Future app integrations must use each backend’s own authorization contract.

## Library

Open **Apps → Library**. Library uses https://library.ajoseph.dev and Journal’s browser Google/PKCE/code exchange design, with an independent Library device connection. Deploy Library’s native endpoints and additive migration before signing in. Read [Library setup and acceptance](agent-artifacts/library-setup.md) for the implemented flows and the remaining device/live checks. No production deployment/migration or physical Library acceptance is claimed.
