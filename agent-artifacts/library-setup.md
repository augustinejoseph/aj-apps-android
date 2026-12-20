# Native Library — implementation and acceptance

Implemented 2026-12-18. Android 0.6.0/code4 adds Library under Apps. Journal remains the initial launch destination and retains its existing preferences, database, recording files and device connection. Notes and Health remain unavailable.

## Existing backend and Google login

Library uses **https://library.ajoseph.dev**, confirmed by the user. Its existing Google/NextAuth configuration, verified-email allowlist, owner IDs, Neon database, R2 files, import workers and Groq processing remain authoritative. There is no separate Android Google identity or database on the server. No WebView is used.

The implementation follows sibling Journal's `lib/native-auth.ts`, `lib/native-page.ts`, `/native/connect`, `/native/callback` and native device exchange. Android generates state and an S256 PKCE verifier; the existing Library website signs the owner in with Google and explicitly authorizes the device. A five-minute, single-use code returns through `ajlibrary://library/native/callback`. Android validates pending state and exchanges the code plus verifier. The browser also offers the same Copy code fallback as Journal. The HTTPS callback and debug domain association are included. Callback HTML uses an explicit referrer meta policy; the callback's response also overrides Library's global same-origin header.

Opaque Library device credentials last 30 days and rotate within seven days of expiry. Only hashes are stored on the backend. Android encrypts credentials and pending PKCE state with a Library-specific Android Keystore key. Shared `NativeCredentials` retains the exact default Journal preference/key names. Library uses a different preference/key namespace and enforces audience `aj-library`. Journal cookies or device tokens do not authorize Library. Revocation/rotation, browser authorization and native requests preserve allowlist, expiry, body-size and database-backed rate checks.

`/api/library/*` still requires browser cookies and same-origin mutations. `/api/native/*` requires its Library device bearer credential and passes the existing owner ID into the **same** `lib/library-api.ts` handlers. All book ownership, validation, signed uploads, estimates, processing, version selection and reading mutation receipts remain in that handler. Native bodies are bounded to 600,000 bytes; files go directly to R2 without a bearer header.

## Backend deployment

No production deployment or database migration is performed by this implementation.

1. Back up the existing Library database and run `npm run db:migrate` against that database. Migration `0008_high_tusk.sql` adds only native authorization codes, devices and rate buckets. Existing books/cards/annotations are preserved.
2. Deploy the Library checkout with its existing environment configuration. Its existing Google callback remains `https://library.ajoseph.dev/api/auth/callback/google`; no Android-specific Google OAuth client is required. Keep `AUTH_URL` and `NEXT_PUBLIC_APP_URL` set to the real product origin. Existing mixed Python/Next routing, R2 CORS, Groq and QStash configuration still apply.
3. Verify `/native/connect`, `/api/native/exchange`, `/native/callback` and `/.well-known/assetlinks.json` are reachable. The association contains the existing **development** certificate/package only. Add the real release certificate/package when release signing exists.
4. Install the matching debug APK over AJ Apps Dev. Open Apps → Library → Sign in with Google. Approve Library in the browser and return to the app. The fallback is Having trouble signing in? → paste Library's code. That panel also permits a different HTTPS Library website for a self-hosted installation; origin validation remains enforced.

## Implemented native flows

- Shared Apps/appearance, loading/empty/error states, header/search/sync and floating navigation; serif Library titles and cached private covers. Account sign-out is module-specific.
- Books, title/author/category search, category and reading filters, downloaded filter, metadata edits, suggested categories and permanent deletion confirmation.
- PDF originals rendered by Android `PdfRenderer`, bounded bitmap sizes, zoom and source-bound highlights. Extracted selectable text remains available for PDF passage tools. EPUB/MOBI use the backend's safe normalized text/images, with section navigation and contents. Raw publisher HTML/scripts never enter a WebView. MOBI's converted EPUB can be downloaded/exported.
- Reader size/line spacing and English/Malayalam dictionary preferences. Native text selection offers Highlight, Note and Define. Dictionaries download from the existing website and remain available offline. Source search spans sections. Progress resumes by source section; card versions retain independent completion and location. Finished/reset operations use the server's existing epochs and merge rules.
- Cards include arguments/examples/caveats, source links, book/chapter summaries, coverage gaps, completion, notes/bookmarks and previews of unfinished versions. Annotation editing/deletion retains stale edits as conflict copies. Source coverage and original warnings remain visible.
- Durable account-partitioned Room records/outbox and private atomic asset files. Large source/card/run payloads bypass SQLite CursorWindow limits. Notes and progress commit with their mutation before reporting a local save. Receipt IDs survive retry; a returned server state is rebased with newer pending mutations. Full owner book snapshots reconcile deletions. A rejected action remains in Queue with its error; explicit retry clears the block. Non-reading queued actions can be cancelled with confirmation.
- Android document picker stages and hashes PDF/EPUB/MOBI originals before queuing upload. Upload retries reuse the server's existing hash deduplication and signed finalization. Original bytes stay private. Interrupted PUTs retry the original file; the server does not expose byte-range resumable uploads. This preserves the existing upload contract.
- Save offline downloads the original, source, selected cards and MOBI derivative. Originals verify declared size and SHA-256. Readiness is marked only after the saved source/card identities are recorded; changing either identity invalidates the downloaded filter. Cached source and archived cards remain accessible without a connection. Original and converted files export through Android's document picker.
- Import status, cancel/retry, model selection, signed estimate review and explicit AI confirmation; run preview/select/cancel/retry, quota resume times, token totals and per-task usage. Server AI is advanced while the book screen is active, respecting quota resume times. Background imports continue independently when the existing backend queue is configured. No claim of background AI generation is added.
- WorkManager account-specific network-constrained work and backoff. Mutation receipts, upload hashes and run UUIDs make retries safe under the existing contracts. Invalid operations block rather than retry indefinitely. Sign-out cancels work, coordinates credential rotation/revocation under the same lock and offers sync first, retention or explicit local discard. Signing in to another origin/account does not expose retained data.

## Device/live acceptance still required

No device was connected during this implementation (`adb devices -l` returned an empty list). Instrumentation compilation is not physical-device acceptance.

1. Replace-install on the S24; verify Journal data/login and appearance remain intact. Switch Journal/Library/Notes/Health and recreate the activities. Check large fonts, TalkBack, keyboard and light/dark/system.
2. Complete real Google sign-in, intent return, verified HTTPS return and code fallback. Reject mismatched/reused/expired codes, non-owner Google accounts, Journal bearer tokens and signed-out native calls. Verify rotation/expiry/revocation.
3. Import actual selectable-text PDF, EPUB and legacy MOBI fixtures; interrupt/retry upload and extraction, duplicate the same bytes, cancel/retry and inspect R2 integrity. Check unsupported/scanned/DRM/malformed/oversized errors. Measure real large-book memory/rendering and low-storage behavior.
4. Save offline, restart in airplane mode, read originals/flow text/cards/images, search saved sections and use both downloaded dictionaries. Create/edit notes, bookmarks/highlights, progress and reset; reconnect. Verify explicit saved-offline status before disconnecting.
5. Concurrently edit a note on web/Android, change card versions, reset on another device and retry a lost response. Preserve both note edits, independent version progress, current epochs and newer queued work. Delete a book on web and verify a complete sync removes its cached assets, while unresolved local reading work remains visible until intentionally deleted.
6. Review/confirm a real estimate, exercise quota pause/resume, preview unfinished cards, cancel/retry, select a completed version and compare token/task/cost records with the website. Verify old notes/progress survive version changes.
7. Exercise sign-out with pending work (sync/retain/discard), reconnect the same account and switch to another authorized origin. Verify private files/queues cannot cross accounts. Test background WorkManager and signed upgrades using the eventual release certificate.

Read `validation.md` for actual local check results and the unrelated pre-existing web browser selector failures.

## Home/settings refinement and device checks — 2026-12-19

Replaced the S24 debug installation in place, preserving existing data and account access. Library now has aligned category/reading filters, grid/column switching, consistent card heights and Books / Reading now / Settings navigation. Sync queue/retry/cancellation remain in Settings. Settings groups account, sync, AI model, recorded usage and reader guidance in aligned cards. Routine format/readiness and successful-sync text are removed. The application defaults to the no-action-bar theme, with the starting theme restricted to the splash-aware launcher; secondary activities no longer display a system app-name header.

Cover decoding now explicitly initializes `inSampleSize = 1` before division/downsampling. The previous default zero caused an arithmetic exception that the loader silently caught, leaving placeholders even when cover files had downloaded. Cached images decode outside the sync lock, use a bounded bitmap and fit their frame. Missing/invalid covers are downloaded again; transient failure gets one automatic retry plus revision/manual retries.

Seven focused phone checks passed after the locked screen was unlocked: two home/decoder checks, one real signed-in cover/chrome/navigation check and four existing Library persistence/audience checks. No account credentials or logcat were collected. These checks supersede the earlier statement that Library had not been functionally tested on a device, while the broader import/offline/AI/sign-out acceptance list above remains open.

## Reader presentation — 2026-12-19

Open books now use one compact toolbar instead of the app header plus an action row and horizontal tab chips. Tap the title/current section to switch Read, Cards, Notes, Highlights, Processing or Details. Search and Reading settings have dedicated icons; the overflow contains Contents, bookmark/note, save offline, refresh and reading completion/reset actions. Existing reset confirmation remains in place.

Text size/spacing, dictionary language and original PDF layout move into a scrollable settings sheet. Read keeps section navigation at the bottom and Contents identifies the current section. Text selection's Highlight/Note/Define actions remain intact. Embedded illustrations also fix the default-zero image sample-size failure. This is Android presentation work; the backend and reading persistence contract are unchanged.

Reader verification: final debug build, 14 JVM tests, lint (0 errors) and seven focused S24 checks passed. The isolated saved-text fixture verifies chapter navigation/Contents and settings without changing real reading progress. Actual signed-in reader chrome/settings were also checked. Fresh network source/PDF and annotation-write acceptance are not inferred; see the reader entry in validation.md.

## Server resume and fullscreen follow-up — 2026-12-19

Reading now now requests the current server books snapshot on each tap and resumes its latest saved original/card location, including the saved version when it differs from the active cards. Local pending changes are not discarded and resume itself does not submit a progress mutation. No saved location/network failure is reported while retaining Books; no silently stale local fallback is presented as a server resume.

Contents groups repeated chapter headings from extracted continuation pages, preserving all underlying sections and source identities. Read supports horizontal page/section swipes, an explicit fullscreen button after Next, and animated centre-tap chrome toggling; Back exits fullscreen before leaving. Native text selection and vertical scrolling remain available. Zoomed PDFs preserve panning.

UI headers use Library and Your apps. Apps places the sign-out icon beside the email; module confirmation and existing retention/discard controls remain intact.

## Reader cache and dictionary update — 2026-12-19

Resume snapshots are persisted in the existing account partition. The foreground refresh loop runs at startup/resume and every 60 seconds while STARTED; it uses the existing account connection lock, replays pending state mutations and warms only the current server target. Navigation itself reads the cached target synchronously. Source/card refresh failures leave usable caches in place.

Dictionary files use the web app's public `.json` URLs, a separate dictionary lock and an in-memory account-scoped cache. A corrupt file is deleted and downloaded again. Selection tools prefer the saved language and keep highlighting available without a definition. No migration or new dependency is required.

## Books folder and original-file reader

In Library → Settings → Books folder, choose a dedicated device folder (for example Documents/AJ Books). Copy books there yourself or populate it using your preferred file-sync tool. The app does not configure a computer/cloud sync service. Android grants persistent read access to the selected directory; its files are never rewritten or deleted by Library.

Folder discovery runs on opening Library, with Scan folder now, and approximately hourly through WorkManager. Android may delay background scans. Uploads default to unmetered networks; progress/annotation sync can still use mobile data. Disconnect stops discovery, keeping originals, upload work already queued and existing Library books.

PDF and EPUB files are validated and copied into account-specific app storage before upload, and can be read locally without server extraction. Identical content is deduplicated by SHA-256. A changed file is held for explicit Import changed files as new editions; the old book and its annotations remain. MOBI uses the existing online conversion, after which Read original file downloads the converted EPUB. The existing 100 MiB import limit remains.

Direct-reader positions/highlights/notes use the separate file state version and follow the server book ID after upload. Existing extracted positions/annotations are kept; a saved extracted position resumes in that reader until Read original file is chosen. EPUB location uses spine chapter plus scroll fraction. PDF uses page number. Original-file saved passages and extracted passages are separate; the web library labels file annotations and directs readers back to Android rather than treating them as AI cards. Web compatibility changes require normal web deployment.

For isolated testing, build with -PisolatedLibraryTests. It produces com.aj.apps.librarytest and its instrumentation APK, with separate application data and keystore access from com.aj.apps.dev. Do not run LibraryDeviceTest against a real signed-in account when zero account-side effects are required: it opens LibraryActivity, whose normal sync/processing can run.

### Original reader and offline dictionaries

Opening a book now uses its original EPUB/PDF automatically. Missing originals download on opening, with byte/percentage progress and retry; an existing private copy opens offline. The separate “Read original file” button is removed. Extracted text and AI cards remain an explicit destination. Legacy extracted positions stay separate from original-file positions. MOBI still needs online conversion to EPUB.

English and Malayalam dictionaries are bundled with their licenses as APK-compressed assets, so first-use lookup works without a connection. The dictionary language remains in Library Settings. The selected Books folder is an optional import inbox, not the app's download directory: discovery makes private copies and queues uploads, while deleting a source does not delete the Library copy. Downloaded originals and reading data remain in app-private, account-scoped storage.

Pending progress for a book/version is replaced by the newest position while preserving the completion set, furthest point and reset epoch. Edits to the same annotation retain the original server base revision; distinct annotations/versions/accounts remain independent. An action already being sent is retained until acknowledged, and its newer replacement follows it. Repeated metadata PATCH actions merge fields; repeated queued downloads collapse. The sync queue identifies books/actions and its Back control is in the app header.

### Paged reading and startup recovery

The original reader keeps Extracted text, AI cards and Saved passages in the Read dropdown. Swipe left/right or use the bottom arrows to turn EPUB pages; chapter boundaries continue into the next/previous chapter. The contents menu selects chapters. A tap toggles fullscreen, including the bottom controls; tap again or press Back to restore the controls. Reading position is retained as a fraction within the chapter when typography or viewport height changes.

EPUBs use a phone-width viewport and horizontal CSS columns, with small edge insets and publisher container side margins/width constraints removed. Long-press text and release to open the offline dictionary/highlight sheet. The popup waits until release so it does not interrupt selection. PDF originals fit the available screen, with sideways page swipes and tap-to-fullscreen; their fixed page layout is preserved. PDF rendering remains image-based and does not add text extraction/OCR or native PDF selection.

Startup restores credentials separately from cached-book loading and background setup. A cache/scheduler failure keeps the saved sign-in and reports the failed operation; cancellation does not become a sign-in error. An actual credential-read failure still asks the user to reopen Library to retry.

EPUB pagination sizes its dedicated content container from measured WebView CSS-pixel dimensions, rather than `vh`/`vw`. Resizing/fullscreen recalculates that area before restoring the fractional reading position. This prevents the one-line/blank-pages regression without changing original files, annotations or stored positions.
