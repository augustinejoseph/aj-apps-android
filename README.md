# AJ Apps Android

Native Compose design preview for Journal, Notes, Health and Library. **Sample content only; no account, recording, or backend connection.**

Read [agent-artifacts/README.md](agent-artifacts/README.md) for scope, audit evidence, validation and next milestones.

Open this directory in Android Studio, choose **JDK 17** as the Gradle JDK, sync, and run the debug app. API 26+; compile SDK 36.

```sh
export JAVA_HOME="<path-to-jdk-17>"
./gradlew assembleDebug testDebugUnitTest lintDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The debug app is **AJ Apps Dev** (`com.aj.apps.dev`); release is **AJ Apps** (`com.aj.apps`). Development and release can coexist. Configure the SDK using Android Studio or an untracked `local.properties` file.

Use **Apps** to switch modules. Each retains its destination and preview draft. Use the **+** action to type a disposable preview draft. The temporary debug appearance chips apply to all modules and persist between launches. Eight light/dark Compose previews are in `AJApp.kt`. The permanent appearance control is deferred.

No production websites were changed. The existing emulator is retained. No signing keys or AI models are included.
