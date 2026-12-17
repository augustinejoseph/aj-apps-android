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
