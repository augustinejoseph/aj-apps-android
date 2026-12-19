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
