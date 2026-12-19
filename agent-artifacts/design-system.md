# AJ native design

Reference: ../work/aj-apps-design-direction.html in the parent workspace (actual file ../../work/aj-apps-design-direction.html from project root). Source inspected: semantic paper/panel/ink/muted/line/accent values and proposed shared header/floating navigation. Reference card copy is illustrative. House and the reference's permanently dark Health override are excluded: Android appearance is app-wide.

Light: paper #FAF8F3, panel #FFFEF9, ink #283329, muted #626B5F, border #737D6D, accent #526747, selected #E8EDDF. Dark: paper #20241F, panel #2A3029, ink #EEF0E9, muted #B4BCAE, border #929D89, accent #BBCEA6, selected #364532. Semantic status/chart colors live alongside theme colors. No feature owns literal colors. Serif headlines retain Journal/Library editorial character; sans labels and monospace data keep Notes/Health legible.

Shared header: AJ + current module; Apps opens native ModalBottomSheet. Journal uses a compact icon-only floating bar with accessible names; its separate circular create action sits alongside the bar. Other module integrations remain unavailable. The bar respects gesture insets. More lists extra audited sections/settings/account with explicit preview-only details. Cards are rounded, bordered and share spacing. Status includes text, not color alone. Touch targets >=48dp, icons with visible labels or content descriptions. Content scrolls; navigation can scroll horizontally at large font sizes. Editors respect IME insets.

Appearance is selected in **Your AJ apps** and persisted in DataStore. Journal opens directly; Notes, Health and Library are unavailable. Sample homes and Compose previews have been removed. Appearance loading displays a real loading state; do not hold the OS splash waiting for composition. System bars and content follow the selected System/Light/Dark mode.

## Required loading and feedback states

Follow [Journal loading guidance](../../aj-journal/agent-artifacts/loading-states.md) for all new or changed native UI. Use real account/data state, contextual progress for actions, and layout-preserving placeholders for loading text/media. Use skeletons or subtle shimmers where the expected layout is known and the wait warrants them; respect reduced motion and accessibility semantics. Keep cached content visible during background sync, preserve drafts/files on failure, distinguish loading from empty/error, offer recovery/retry, and prevent duplicate actions. Never use sample content as a placeholder or fabricate progress. Include these states when implementing a feature, not as later polish.

## Home and entry layout — 2026-12-18

`shared/AppChrome.kt` owns the common header and floating navigation. Sync is a 48dp icon action immediately beside Apps, shows actual pending progress, and is disabled without an available signed-in integration. All module headers use it; unavailable apps do not claim sync support.

Journal starts on Photos. The 56dp floating bar has icon-only Journal, Photos and More controls with 48dp touch targets and accessible names. Queue, Trash and appearance/account live in More; Calendar is hidden for now, using aligned icon/label rows. A separate circular + action sits beside the bar and opens icon/label choices for Write, Add photos, Take photo and Record. Search is an icon immediately left of Sync in the header. It smoothly replaces the entire header row with a focused search field and a trailing Close action. Close clears the query and restores the toolbar; this behavior belongs to the shared header. Omit repeated Journal/Photos/Queue section headings.

Photos is a text-free adaptive gallery with one square tile per photo, including every photo from multi-photo entries. Tap opens a full-screen swipeable viewer with the local date, status icon, tags and entry text at the bottom. Tap the image to hide all overlays and system bars for an unobstructed view; tap again to restore details and controls. Journal cards place compact rounded photo stacks on the right, with a count badge for multiple photos, beside the title/text. Full-screen entry details put edit/delete in the header and media actions in compact icon chips. Audio actions only appear for audio; deletion recovery guidance only appears in Trash.

Write and Add photos share a full-screen editor. Photo selection appends previews, supports removal, and retains title/text/tags/date while changing the selection. Show saved photos alongside new previews. Both selected URI previews and saved images apply EXIF orientation, including mirrored orientations, using the same transformation. Save remains disabled for an empty photo entry; Keep draft imports selected files into durable local storage without publishing. Busy saves prevent duplicate actions and dismissal; failures keep the editor and selected files available with an inline error. All selectable dates use a calendar picker opened from a dropdown-style control, with no manual date entry. The date is editable before upload; existing remote dates are read-only because the current server PATCH contract does not update dates.

Journal-specific sign-in and entry presentation belong under `journal/`; shared app selection, feedback, appearance, theme and chrome belong under `shared/`. Future module screens belong in their own module package, reusing this chrome rather than copying it.

Photo tiles reserve their square footprint while loading. Visible photos automatically download into the account-private cache with authorized URLs, size checks and atomic finalization. Cached photos bypass the sync connection lock and remain usable offline; retries are explicit icon actions after a failure. Never show Download photo as the normal photo content. The full-entry Offline action still downloads all media, including audio. Theme containers, navigation indicators and borders use semantic paper/green colors.

Routine synchronization and local-draft states use semantic icons with accessible descriptions rather than repeated visible status text. Keep error recovery, save controls and recording feedback actionable.

## Library home and settings — 2026-12-19

Library filters share one row: equal-width category and reading dropdowns, then a 48dp icon to switch between grid and column views. Column cards have a uniform 152dp height; grid cards have a uniform 292dp height, bounded titles/authors and reserved cover space. Grid adapts to available width. Routine format/readiness and successful-sync copy are omitted; reading progress, offline availability and actionable import errors remain visible.

Bottom destinations are Books, Reading now and Settings, with a separate import action. Reading now uses the latest reading state of the original or selected cards and sorts ongoing books by last reading time. Sync queue, retries and cancellation remain available through Settings. Settings uses aligned Account, Sync, AI model, Recorded usage and Reader cards.

All activities default to the no-action-bar theme. Only the launcher uses the starting theme and installs its splash before switching to the app theme; do not apply the starting theme to secondary activities. The system-generated app-name title bar must never sit above Compose chrome.

Cover decoding starts with sample size 1, downsampling to at most 400 × 600. Private cached covers render without waiting for the sync lock. Missing covers fetch automatically, retry once after transient failure, retry on revision changes, and offer an accessible retry button. Cover loading preserves layout; images fit their reserved frame without cropping.

## Library reader refinement — 2026-12-19

An open book replaces the Library home header with one compact toolbar: back to Books, a bounded book title/current-section selector, search, reading settings and an overflow menu. The title selector exposes Read, Cards, Notes, Highlights, Processing and Details. Search replaces the toolbar controls and clears on close. Source-result jumps clear the query so the full passage is visible.

Keep the text-size, line-spacing, dictionary and PDF-layout controls in the Reading settings sheet rather than above each chapter. Contents, bookmark/note, download, refresh and finished/reset actions remain available in menus. Read uses a fixed bottom Previous / section count + Contents / Next row; navigation disables at the section boundaries and while saving. Paragraphs use consistent margins and omit Android TextView's extra font padding. PDF zoom uses labeled accessible icon buttons and a percentage.

Cached reading remains visible during refresh. A failed refresh with saved source shows a concise saved-content notice with retry. Embedded illustration decoding initializes its bitmap sample size before division, matching the cover fix.

## Server resume, Contents and immersive reading — 2026-12-19

The second Library navigation item, Reading now, is a resume action: fetch the current account's books from the server and open the most recent nonempty reading location across originals/card versions. Carry its version and location into the reader; do not let an older cached position or the active card version override this explicit target. A missing saved position or failed request leaves Books visible with feedback.

Contents lists each normalized nonempty chapter title once, linking to its first source section. Continuation pages retain their original IDs, text, order, progress and previous/next navigation. The current chapter is marked even when the reader is on a later continuation page. Untitled sections remain individually accessible.

Read adds a fullscreen icon immediately to the right of Next. A quick centre-column tap toggles the top/bottom chrome with fade/size animation and hides/restores system bars. Back first exits fullscreen; leaving the reader restores system bars. Left/right horizontal swipes navigate bounded source sections. Vertical scrolling and long-press text selection remain available; zoomed PDFs keep horizontal panning rather than turning that drag into navigation.

Shared headers show plain module names; the apps sheet is titled Your apps. The signed-in email and a 48dp sign-out icon share a row, with the icon aligned right. Its existing module-specific confirmation, pending-work and retention/discard flow remain mandatory before account changes.

## Reader selection and page stability — 2026-12-19

Quiet page-progress saves do not display or insert a top loading bar. Each source page has an independent initial scroll position, and saved typography is read before layout. Extra chapter headings are shown only at chapter boundaries and omitted when the body already contains the heading. Settled text selection uses a bottom sheet with bounded selected text, English/Malayalam language chips, meaning or an actionable empty state, Highlight, and Close.
