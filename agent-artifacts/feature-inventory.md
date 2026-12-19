# Source-backed parity ledger

The milestone-2 sample UI has been removed. Journal opens directly with real data/loading states; live/device acceptance remains pending. Other apps are unavailable until their integrations are built. Paths are relative to the parent workspace. Audit date: 2026-12-17. Repository rules: Journal, Notes and Library AGENTS.md contain Next.js-specific instructions; no web code was edited. Health production source is aj-health/aj-health-app, not the surrounding prototype.

| App / source evidence | Existing behavior to preserve | Native milestone / status |
| --- | --- | --- |
| Journal components/diary.tsx, entry-composer.tsx, entry-reader.tsx, journal-feed.tsx | Text/photo/audio entries, search/feed, edit/read, tags, playback, retry/recovery, delete/restore | 4 / source implemented; live/device gate pending |
| Journal components/calendar.tsx, photo-gallery.tsx, photo-viewer.tsx, photo-selection.tsx | Calendar, photo browsing/selection, entry links | 4 / source implemented; live/device gate pending |
| Journal lib/local.ts, media-cache.ts, offline.ts, components/diary.tsx | Local recording sessions + ordered chunks saved before upload, offline caches, interrupted session recovery | 3/4 / source implemented; S24 gate pending |
| Journal worker/transcribe.ts, lib/transcription.ts, processing.ts, ai.ts | Browser Whisper Small, server writing/translation/generation, processing retries | Native transcription + dependent AI excluded by user; existing web behavior retained |
| Notes components/workspace.tsx, editor.tsx, lib/model.ts/local.ts | Rich documents, folders, locks, images, trash/recovery, versions, summaries, local mutations | 5 / deferred |
| Notes lib/server.ts | Owner lock + receipts, revision conflict copies, image authorization, immutable saved versions | 5 / deferred |
| Notes components/expenses.tsx, lib/expenses.ts | People/expenses/repayment/close/reopen and correction history; linked ordered events, reject excess repayment | 5 / deferred |
| Notes components/loans.tsx, loan-charts.tsx, lib/loans.ts | Loans, EMI/schedules, interest/rate changes/payments and correction/void events; integer money rounding and balance checks | 5 / deferred |
| Health src/app/(app)/home, food, weight, alcohol | Dashboard, meals/food catalog/alternate units, weight/body fat, drinks/alcohol tracking | 6 / deferred |
| Health src/app/(app)/workout and src/data | Templates/splits, active workout draft, exercises/sets, guides/muscles, calendar/history/insights | 6 / deferred |
| Health src/app/(app)/analytics, ai, settings, account, onboarding | Goals/profile, trends, AI summaries/plans/progress, Google identity, exports/preferences | 6 / deferred |
| Health src/lib/sync/pull.ts, mutations.ts, queue.ts | Optimistic local data + durable queue, authoritative confirmed rows, tombstones, checkpointed cursor pulls | 6 / deferred |
| Library lib/model.ts, reader-preferences.ts, components and lib/routes.ts | Source reader, cards, notes/highlights/bookmarks, preferences, search, categories and reading-state filters | 7 / source implemented; live/device gate pending |
| Library lib/model.ts applyMutation | Version/epoch progress, union completion, max furthest, latest location, explicit resets and annotation conflict copies | 7 / source implemented; live/device gate pending |
| Library lib/upload.ts, import-queue.ts, processing.ts, jobs.ts, generation.ts | Import/format validation, extraction, source versions, recoverable processing, AI quotes/costs/retries | 7 / source implemented; live/device gate pending |
| Launcher packages/app-launcher/index.tsx, registry.js, public/apps.json | Registry validation, external web navigation and statuses | Native four-app sheet implemented; existing launcher scope untouched |

Confirmed upload formats in lib/model.ts are PDF, EPUB and MOBI (100 MiB default limit). components/book-view.tsx uses PDF.js and has MOBI conversion/download behavior; reader-canvas.tsx supplies paginated navigation/focus controls, while offline.ts stores assets, source versions and ordered reading mutations. Dictionary and language preferences also need native parity. Library now renders original PDFs using Android PdfRenderer and normalized EPUB/MOBI source using native text/images; real fixture/device acceptance remains pending. Reader format support is a separate acceptance gate: audit mimeTypes in Library model and extraction/rendering behavior against actual fixture documents before selecting native renderers. Complex rich editing and document reading are not replaced by a WebView without a recorded design decision.

## Baseline audit source revisions

- `aj-journal`: `63e11fd393a580ce523c81e9eadb3556fe1da0a1`; working tree clean.
- `aj-notes`: `a016d9de4a28f2edefbd4c8ea3877070b135db68`; working tree clean.
- `aj-library`: `30d72262907352a11fb16cfa72cbd25683290b7c`; working tree clean.
- `aj-health`: `4c497e8a920d4bf0ca1399a64979b442b505c3ab`; working tree has local changes (audit includes current files).
- `aj-app-launcher`: `2bc7e6b385fcae3b4a72614b4a191b51944a6d9c`; working tree clean.


## Production Journal UI — 2026-12-17

Approved scope: finish Journal; mark Notes, Health and Library unavailable. Version 0.5.0 opens the functional Journal activity directly, removes sample content and Compose previews, and uses real startup/account/sync/photo loading and empty/error states. Google sign-in uses the existing secure browser flow with progress and a verified callback to the launcher. Appearance/sign-out live in Your AJ apps. Existing local databases/files are retained. Only Journal needs the already-authored native authorization migration; no other app backend or database is changed. Backend deployment and live/hardware acceptance remain separate pending gates.

## Library UI refinement — 2026-12-19

- Single-row category/reading filters and grid/column icon toggle; consistent-height cards with bounded title/author text and automatically loaded covers.
- Books / Reading now / Settings navigation. Reading now follows the latest original or active-card reading progress; sync queue/retry/cancel remain under Settings.
- Removed routine EPUB/ready and successful-sync labels. Account, Sync, AI model, usage and Reader settings use aligned cards.
- Secondary activities use the app-wide no-action-bar theme, removing the duplicate system app-name header. Cached cover decoding fixes the zero sample-size division and adds automatic/manual recovery.

## Library reader refinement — 2026-12-19

- One reader toolbar with bounded book title, section menu, in-book search, reading settings and overflow actions; the Library home header is hidden while a book is open.
- Reading settings sheet for font size, line spacing, dictionary language and original PDF layout. Chapter navigation/Contents stays anchored below the text.
- Existing bookmark/note/download/refresh/finished/reset actions remain accessible. Highlight/Note/Define text selection is retained. PDF zoom uses accessible icons and a percentage.
- Consistent paragraph margins, concise saved-content refresh notice and embedded illustration sample-size fix. Seven focused reader/home phone checks pass; no new production dependency or backend change.

## Resume and immersive reader follow-up — 2026-12-19

- Reading now fetches the latest server snapshot and directly restores the latest original/card reading target, instead of opening a filtered list. Explicit server targets override stale cached positions/active card versions; pending changes remain intact.
- Grouped Contents removes duplicate normalized chapter labels while retaining all source sections, navigation, content and source identities.
- Horizontal swipes navigate sections; the fullscreen icon sits after Next. Centre taps animate toolbar/footer hiding/restoration and toggle system bars. Back first leaves fullscreen; vertical scrolling, long-press selection and zoomed-PDF panning remain available.
- Plain module names and Your apps; right-aligned sign-out icon beside the email with existing confirmation/retention behavior. Twelve focused phone checks and 16 JVM tests pass.

## Reader continuity and selection — 2026-12-19

- Reading now uses a persisted, account-scoped server target with no network request on tap. Foreground startup/resume and 60-second intervals fetch the latest server target and warm its source/card cache; ordinary sync also updates the target. Offline opens use the last successful snapshot. An initial uncached target still requires connectivity.
- Page navigation saves progress quietly, starts each page at its own scroll position, keeps cached source objects stable, and applies saved typography before first layout. Chapter labels appear at chapter boundaries; an existing body heading suppresses the extra label. Exact running headers at the top of continuation pages are filtered without renumbering source passages.
- Settled native text selection automatically opens dictionary/highlight tools. The settings language is preferred, with the other language as a fallback; panel language switches do not change the preference. Public `/dictionaries/en.json` and `/dictionaries/ml.json` downloads are validated and cached. Paragraphs and unavailable definitions retain Highlight; annotations use the same start/end/text range JSON as the web reader. Native Dictionary, Highlight and Note menu actions remain accessible.
