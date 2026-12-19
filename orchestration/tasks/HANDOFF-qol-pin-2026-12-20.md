# Handoff: qol-pin (2026-12-20)
Budget: lead Sonnet 5.5, 1 Haiku Explore digest, 1 Opus review subagent; actual: as planned, no Gradle runs (CI only).
## Done
- PR #19 (TheConcernedOne/zen-android-unofficial, branch `qol-pin`): pin tabs, direction B "Pinned in place" per `origin/qol-pin-mock` SPEC.
- New `ui/main/PinnedTabs.kt` (pure helpers) + `PinnedTabsTest` (11 cases); `InactiveTabsTest` updated (pinned exempt).
- `MainViewModel`: pinned-first `tabs` flow, `setPinned` (leaves group, Undo restores order/group), `unpinTabs`, close filters, groups refuse pinned.
- `TabTray`/`TabStrip`/`ZenChrome`/`MainActivity`/`strings.xml`: pin button, row break, swipe guard + nudge, selection Unpin, "Close all unpinned tabs", page-menu row, strip pin + divider, TalkBack labels.
- Settings: "Open tabs (pinned tabs close too)" in the Delete browsing data dialog (one line, `SettingsViewModel.kt`).
## Verified
- CI `test` on PR #19: pass (2m1s) after fixing one existing test that asserted the old inactive rule.
## Not done / not verified
- Nothing run on a device (nudge, snackbar timing, TalkBack, 200% font, tablet strip).
- SPEC deviations: no snackbar outline/shadow; no TalkBack focus move to the new card after unpin; no crossed-pin icon; state read as "Calendar, Pinned".
- Known risk: order writes use `tabs.value` without `tabWrites` lock (same as `moveTab`); fast double taps can leave pinned-section order off.
## Next
- Owner phone check from the PR checklist; then merge (owner). Follow-ups if wanted: snackbar outline, focus move, lock the order write.
## Open decisions for the owner
- None open (delete-data and no-cap decided).
## Lessons
- A new rule that changes an old one (pinned vs inactive) needs the old test updated: grep tests for the field name before pushing.
