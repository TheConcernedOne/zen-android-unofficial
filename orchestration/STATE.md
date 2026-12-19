# Orchestration state

_Owner: the lead session. Update at the end of every task. Keep this file under ~10 KB: finished work goes to `orchestration/archive/` (full pre-trim copy: `archive/STATE-history-2026-12-19.md`, grep it, do not read it whole)._

## Current goal
Personal daily driver on a public community repo. **Latest release: v0.6.1** (2026-12-19, BUG-025 fix: settings reads fall back to defaults; tag `v0.6.1` at 166224d, `BuildConfig.RELEASE_TAG = "v0.6.1"`, APK 101,062,671 B, SHA-256 `11f6fa12…20a3d12f`, debug-key signed). Roadmap: `orchestration/MVP.md`. Workflow rules: `AGENTS.md`, `docs/WORKFLOW.md`.
Repo: https://github.com/TheConcernedOne/zen-android-unofficial (public, MPL 2.0, branch `master`). The old private name `TheConcernedOne/Zen-android` redirects here; ignore any older URL.
Version source of truth: `docs/WORKFLOW.md` > "Versions".

## In flight
| Task | Lane | Files locked | Status |
|------|------|--------------|--------|
| Wave 0: workflow upgrade (`wave0-workflow`) | Sonnet 5.5 lead + Opus review subagent | `CLAUDE.md`, `AGENTS.md`, `docs/WORKFLOW.md`, `.claude/skills/`, `.github/pull_request_template.md`, `orchestration/{STATE,DECISIONS,RUNS}.md`, `orchestration/archive/` | PR pending review (see DECISIONS 2026-12-19). Later waves (README, hygiene audit, QoL research, search speed, memory, QoL build) start after it merges. |

| v0.6 foundations (brief 029, merged to master 4671713) | Claude lead + Codex | none | Merged 2026-12-19, phone-checked by the user. Kept: native libs compressed (APK 101 MB, was 207), GeckoView 162.0.20261214154921, `.github/workflows/ci.yml` (unit tests on push/PR; the first run hit a Maven Central 429, the rerun passed). Release signing DROPPED the same day (DECISIONS 2026-12-19): release builds use the local debug key again; `release.yml`, `docs/RELEASING.md`, `keystore.properties.example` removed. RELEASED 2026-12-19 as **v0.6** (user: "Publish it"): tag v0.6 force-moved 6826818 -> cba1546 (6826818 had the release-key code; no release was attached; the Release workflow had failed 3 times on the password secret). Release build 39m 48s (R8 slow: 0.4 GB free of 7.9 GB RAM, daemon swapping), signer CN=Android Debug SHA-256 a36d8565…5c205ad0, asset `zen-browser-v0.6.apk` 101062059 bytes, sha256 67edce8c…e29c0b (GitHub digest matches). Installed on the Xiaomi 2026-12-19 17:46 after the user uninstalled the release-key build (fresh install; tls-connect port changed to <port>), dexopt speed, cold start 1399 / 862 / 804 ms; one crash on the 2nd launch (BUG-025, DataStore prefs file ENOENT), app fine after. Leftovers for the user: four `ZEN_*` Actions secrets and four Actions **variables** holding the key and password in plain text (the variables were printed into the session transcript), `<user folder>\zen-release.jks`, root `keystore.properties` (now unused). The phone has a build signed with that key: uninstall once before installing a debug-signed build. Gotcha: a failed signing run leaves the Gradle daemon holding the .jks; `gradlew --stop`. |
| Wave 2: memory (`wave2-memory`, draft PR) | Sonnet 5.5 + Opus review subagent | `ui/main/ThumbnailStore.kt`, `ui/main/TrimMemory.kt`, `db/HistoryDao.kt` | Draft PR, tests not run (Gradle blocked in Claude shells); lead runs them. Handoff `orchestration/tasks/HANDOFF-wave2-memory-2026-12-20.md`. |

| Tab swipe (`qol-tabswipe`, draft PR) | Sonnet 5.5 + Opus review subagent | `ui/main/{TabSwipe,TabSwipeUi,ZenChrome}.kt`, `MainActivity.kt`, `MainViewModel.kt`, Settings rows, `prefs/PrefKeys.kt` | Draft PR; CI is the test run; phone check pending. Handoff `orchestration/tasks/HANDOFF-qol-tabswipe-2026-12-20.md`. |
| Pin tabs (`qol-pin`, PR #19) | Sonnet 5.5 + Opus review subagent | `ui/main/{PinnedTabs,TabTray,TabStrip,ZenChrome,InactiveTabs,TabGroups}.kt`, `MainViewModel.kt`, `MainActivity.kt`, `strings.xml` | CI green; phone check pending. Handoff `orchestration/tasks/HANDOFF-qol-pin-2026-12-20.md`. |

Add one row per live session (max 3 live sessions). Remove the row when the PR merges; put one line in "Recently released/merged".

## Recently released / merged (one line each)
- **v0.6.1** 2026-12-19: BUG-025 fix, settings reads fall back to defaults instead of crashing on launch (fix 9267396, tag at 166224d). On the Xiaomi (fresh install, speed-compiled): cold starts 1424/840/693 ms, no FATAL/ANR.
- **v0.5.2** 2026-12-18: full-screen browsing, swipe up to show the address bar (394cc5a, merge aae1558).
- **v0.5.1** 2026-12-18: Import from Firefox (brief 025), built-in reader view (`assets/extensions/reader/`; about:reader is not registered in GeckoView 162), AMO extensions, Site settings, update notice. Firefox Sync dropped for now: it needs a Mozilla-registered FxA client ID with Sync scope; the draft request was never merged and its branch no longer exists.
- **v0.5** 2026-12-18: settings in backup/restore, uBlock popup from the menu, media + PiP, saved passwords (DB v4, MIGRATION_3_4; `fallbackToDestructiveMigration` removed).
- **Search speed** 2026-12-17 (BUG-023): slow searches came from an uncompiled debug install, not app code. Use `orchestration/bin/install-phone.ps1`. Fission off (DECISIONS 2026-12-17).
- **uBlock Origin / WebExtensions** (brief 021) merged 2026-12-17.
- **v0.4.2** welcome-flash fix; **v0.4.1** private-tabs passcode; **v0.4** UX batches 2-4; **v0.3** high UX fixes; **v0.2** page prompts; **v0.1** 2026-12-15: all in the archive file with phone evidence.
- Public release prep 2026-12-16: MPL 2.0, rename to zen-android (unofficial), history rewritten (old commit hashes in older notes are stale), CI workflow removed on purpose (no CI); re-added for v0.6 on 2026-12-19, see In flight.

## Phone and build procedure (release build, Xiaomi)
- Build: `.\orchestration\bin\verify-build.ps1` (debug assemble); release: `-Tasks ':app:assembleGeckoviewRelease' -Fast` (10-25 min, R8). Logs in `orchestration/runs/` (gitignored).
- Install: `.\orchestration\bin\install-phone.ps1` (does `adb install -r` then `cmd package compile -m speed -f`; an uncompiled build makes new-tab searches ~4 s). The Xiaomi shows an "Install via USB" prompt: tap it, retry once on `INSTALL_FAILED_USER_RESTRICTED`. A fresh install wipes app data (BUG-013); back up first.
- DB backup/restore on a release build: export with `am broadcast -n app.zen.browser/.backup.DbBackupReceiver -a app.zen.browser.action.EXPORT_DB`, `adb pull` from `/sdcard/Android/data/app.zen.browser/files/backup/`; restore = `sqlite3 <copy> "pragma wal_checkpoint(TRUNCATE)"`, push the .db to `.../files/restore/`, force-stop, start. Wireless adb: `adb connect` to the tls-connect port from `adb mdns services`.
- Cold start reference (release, compiled): 585-780 ms; first launch after install ~1-2 s.

## Open items
- DB backup/restore does not include preferences (DataStore): a reinstall loses the private-tabs passcode and settings (note 2026-12-16).
- Not device-checked: tablet tab strip (`ui/main/TabStrip.kt`; needs `wm density 190`, user OK each time), TalkBack custom actions on tab groups/tabs, light theme in places, Welcome-back flight, Always/Never app links, inactive-tab closing on real old tabs.
- L4 "default view for new tabs" from the UX audit (`docs/ux-audit-2026-12-15/REPORT.md`) is not done; containers (F4) deferred.
- Known deprecation warnings: value-based `BasicTextField` (`ZenChrome.kt`), `Slider` (`SettingsActivity.kt`).
- History search field is still outlined (cosmetic).
- Bugs seen, not fixed: after a download, a link opened in a new tab leaves an empty tab behind; select-all on focus is racy and the address field once focused itself on a cold launch; the "vertical tabs" pref only hides the rail; downloads list with real files (open/share/delete) never phone-checked. Details in the archive (grep `empty tab`, `racy`).
- Handoff files: `orchestration/tasks/HANDOFF-*.md` (older phases); new sessions write theirs with the `handoff` skill.

## Notes
- Releases: tag a commit on master with an annotated `vX.Y.Z`, bump `RELEASE_TAG` in `app/build.gradle.kts` first, attach `zen-browser-vX.Y.Z.apk` (release build signed with the debug key), record size and sha256 in the release notes.
- Wave 0 research summary: `docs/WORKFLOW.md` sections 1 and 9.
- 2026-12-12: orchestration set up (baseline `bbfecf9`); MVP direction in `MVP.md` and `DECISIONS.md`.
