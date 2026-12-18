# AJ native design

Reference: ../work/aj-apps-design-direction.html in the parent workspace (actual file ../../work/aj-apps-design-direction.html from project root). Source inspected: semantic paper/panel/ink/muted/line/accent values and proposed shared header/floating navigation. Reference card copy is illustrative. House and the reference's permanently dark Health override are excluded: Android appearance is app-wide.

Light: paper #FAF8F3, panel #FFFEF9, ink #283329, muted #626B5F, border #737D6D, accent #526747, selected #E8EDDF. Dark: paper #20241F, panel #2A3029, ink #EEF0E9, muted #B4BCAE, border #929D89, accent #BBCEA6, selected #364532. Semantic status/chart colors live alongside theme colors. No feature owns literal colors. Serif headlines retain Journal/Library editorial character; sans labels and monospace data keep Notes/Health legible.

Shared header: AJ + current module; Apps opens native ModalBottomSheet. Four destinations per module, matching icon/label treatment. Floating rounded bar respects gesture insets; create action sits above it. More lists extra audited sections/settings/account with explicit preview-only details. Cards are rounded, bordered and share spacing. Status includes text, not color alone. Touch targets >=48dp, icons with visible labels or content descriptions. Content scrolls; navigation can scroll horizontally at large font sizes. Editors respect IME insets.

Appearance is selected in **Your AJ apps** and persisted in DataStore. Journal opens directly; Notes, Health and Library are unavailable. Sample homes and Compose previews have been removed. Appearance loading displays a real loading state; do not hold the OS splash waiting for composition. System bars and content follow the selected System/Light/Dark mode.

## Required loading and feedback states

Follow [Journal loading guidance](../../aj-journal/agent-artifacts/loading-states.md) for all new or changed native UI. Use real account/data state, contextual progress for actions, and layout-preserving placeholders for loading text/media. Use skeletons or subtle shimmers where the expected layout is known and the wait warrants them; respect reduced motion and accessibility semantics. Keep cached content visible during background sync, preserve drafts/files on failure, distinguish loading from empty/error, offer recovery/retry, and prevent duplicate actions. Never use sample content as a placeholder or fabricate progress. Include these states when implementing a feature, not as later polish.
