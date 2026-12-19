# Decisions (append new entries at the bottom as `## YYYY-MM-DD: Title`; the older bullets above run oldest to newest)

- **2026-12-12: System Back closes overlays first** (user; brief 007). The order is glance → tab menu → expanded sidebar → page history → leave the app. MVP F1's wording was changed from "page history first".
- **2026-12-12: Act, don't recommend** (user rule). The orchestrator installs builds and applies in-scope fixes directly. It stops only for the user's help (phone checks, on-device prompts) or verdict (approvals, scope and design decisions).

- **2026-12-12: Java/JVM target 1.8 → 17 in 0.6b** (user approved). This reverses brief 004's D3. Compose BOM 2026.12.00 (Compose 1.13) is built for JVM 11, so a 1.8 target fails with `INLINE_FROM_HIGHER_PLATFORM`. 17 was chosen over 11 because it also clears JDK 21's "obsolete" warning.

- **2026-12-12: Brief 004 (roadmap 0.6) approved, with three scope decisions** (user). Claude does it, since the Codex quota is still low.
  - The Compose BOM is deferred to 0.6b: BOM 2026.12.00's ui/foundation 1.13.1 need compileSdk 37.1, which isn't installed, and it would bring material3 1.5 source breaks into the SDK/engine bump.
  - `android.enableJetifier` is removed in 0.6.
  - The Java 8 source/target stays for now.

- **2026-12-12: Kotlin 2.4.21 instead of 2.5.0 for roadmap 0.5** (user approved). Hilt 2.61, the latest, can't read Kotlin 2.5 metadata (BUG-005). The rest of the brief 003 version set is unchanged. Brief 003 is being done by Claude rather than Codex, because the user's Codex quota is at 3%.

- **2026-12-12: Codex doesn't run Gradle by default; the orchestrator builds and tests** (user chose BUG-003 option a).
  - The sandbox can't write to `GRADLE_USER_HOME=D:\.gradle`, so any Gradle run there starts cold. That includes compile-only runs: the read-only dep cache doesn't cover the wrapper distribution, transforms or new plugin versions.
  - In `workspace-write` briefs, Codex edits code and does NOT run Gradle unless the brief explicitly allows one named compile-only task.
  - The orchestrator runs `verify-build.ps1` (assemble and unit tests) and feeds failures back via `-Resume <thread_id>`.
  - The 3.85 GB sandbox Gradle home from run `20261212-123033` was deleted.

- **2026-12-12: KSP folded into roadmap 0.5** (user decision). Task 0.1 showed KAPT and assemble already green (BUG-001 was stale), so the KSP migration is tech debt, not a blocker. It goes with the AGP 9 / Gradle 9 upgrade, which touches the same build files.
- **2026-12-12: First orchestration commit approved** (user). Commit the untracked orchestration setup (`orchestration/`, `AGENTS.md`, `CLAUDE.md`, `.claude/skills/`) together with the 0.1 results.

- **2026-12-12: MVP direction settled** (user interview; full detail in `MVP.md`).
  - **Audience:** a personal daily driver for the user only, sideloaded, with no public release in v0.1.
  - **Scope:** a solid basic browser plus **Workspaces with containers**:
    - search (DuckDuckGo default, selectable), back navigation
    - downloads
    - history (bookmarks come in v0.2)
    - private tabs and clear data
    - stubs hidden behind a dev flag
    - Material 3 with dynamic color

    Out of scope: split view, glance, mods, boosts, routing, live folders, extension install, sync, CI.
  - **Engine:** GeckoView release channel. Stay on 161 for Phase 0a, bump to the latest release in Phase 0b, then about monthly.
  - **Build:** first re-run KAPT to confirm the real error. Then migrate Room and Hilt to KSP on AGP 8.7.2 / SDK 36. After that, upgrade to AGP 9.x, Gradle 9.x and compileSdk 37 and re-enable the AAR checks. Version and plugin changes are approved for these Phase 0 steps only.
  - **Quality:** per task, local assemble and unit tests must be green, with unit tests for new logic. Per phase, a manual smoke checklist of at most 10 steps on one Android 13+ phone. No CI or remote in v0.1.
  - **Performance:** cold start ≤2 s; 30 tabs without OOM.
  - **Hygiene:** delete the untracked dumps, and archive the reports and the side projects. The user's `.bak`, `.diff` and `_fixed.kt` files are deleted only once the user approves the list.
  - **Git:** the orchestrator commits locally once per verified task. Codex never commits.
  - **Time:** under 5 h/week, no deadline.

- **2026-12-12: Codex for implementation only.** Claude subagents handle exploration, research, investigation and review; Codex handles code changes and their builds and tests (user decision).
- **2026-12-12: Bug log instead of OpenWolf.** `orchestration/BUGLOG.md` replaces OpenWolf's buglog. OpenWolf was rejected: it auto-updates by default, its memory injection has an open Windows bug (#150), and it duplicates the orchestration state files.

- **2026-12-12 — Delegation via `codex exec`.** Use the app-managed Codex CLI, resolved dynamically from `%LOCALAPPDATA%\OpenAI\Codex\bin\*`, with ChatGPT auth only. No MCP server, no API keys. Results come back in a strict JSON schema.
- **2026-12-12 — Local git.** Ran `git init` with a baseline commit, `core.autocrlf=false` and a repo-local identity. It enables diff review, the read-only integrity check and worktrees. There is no remote.
- **2026-12-12 — Skills.** Added one project skill (`codex-delegate`, Claude only). No third-party skills. Global Codex skills were left untouched; the audit found heavy redundancy (report only).

- **2026-12-13 — V1 overhaul decisions (Claude, under the user's overhaul brief).**
  - Debug builds ship only `arm64-v8a` (`app/build.gradle.kts`): the APK went from 732,783,621 to 229,695,902 bytes; the daily-driver phone is arm64.
  - Bottom toolbar is the default; the top layout is a setting. Vertical tabs stay: a drawer on compact screens, a persistent sidebar at ≥840dp width.
  - Tab icons are initial-letter avatars with a host-derived colour. No favicon fetching (no extra network requests to sites, no OkHttp path outside Gecko's privacy settings).
  - Cookie default stays "block all third-party" (what the app shipped with); "isolate" (total cookie protection) is offered. Tracking protection default stays Strict.
  - Site permissions: all requests are declined, stated plainly in Settings. Prompting is a later milestone.
  - Removed split view, glance, folders UI and the stub Settings entry points (mods, extensions, sync, import). Their activities and DAOs stay in the tree, unreachable, for a later decision.
  - Removed unused CAMERA, RECORD_AUDIO and storage permissions and the `mailto:`/`zen:` intent filters (no code handled them).

- **2026-12-13 — Git workflow and tabs direction (user).** Work goes in batches, each on its own local branch with short Conventional Commit titles, merged into master with `--no-ff` (no remote, so the PR is a brief, non-technical summary in chat). The sidebar/drawer is replaced by a Firefox-style tab tray (grid default, list in settings), workspaces become Firefox-style tab groups (existing workspaces converted, no data loss), and tablets get a tab strip above the address bar.

- **2026-12-14 — Tab groups without a schema change (Claude, batch 3).** A group is a `tab_folders` row (title, colour stored as the colour name, e.g. `BLUE`) and a tab joins it through `Tab.parentId`; both already exist in schema v1, so no Room migration and no risk from the destructive fallback. Workspaces are converted once at start (`planGroupConversion`, `ui/main/TabGroups.kt`): default-workspace tabs stay ungrouped, every other workspace becomes a group with its name and the next colour, its tabs appended after the existing ones, then the workspace row is deleted. Delete group closes its tabs with the usual Undo and keeps the group row until the next start (empty groups are hidden, then purged), so Undo brings the group back too. The workspace UI (`WorkspaceSwitcher.kt`) is removed; the `workspaces` table stays with only the default row.

- **2026-12-14 — Downloads (1.5).**
  - **Ask first (user):** a "Download file?" prompt with the name and size (when the server sends one) comes before anything is saved, like Firefox. No different behaviour on mobile data (user); the size in the prompt is the warning.
  - **Stream, don't re-fetch (Claude):** the `WebResponse.body` Gecko hands over is copied by `DownloadService`, so cookies, POST results and `blob:`/`data:` downloads work. The old DownloadManager re-request code is gone.
  - **Destination (Claude):** Android 10+: `MediaStore.Downloads` with `IS_PENDING` while writing, no storage permission, and MediaStore de-duplicates names (`a (1).pdf`). Android 8–9 (minSdk 26, below the Android 13 device floor): the app's own `getExternalFilesDir(DIRECTORY_DOWNLOADS)`, opened through the existing FileProvider. No storage permission on any version; on 8–9 the files are not in the shared Downloads folder.
  - **Notifications (Claude):** `POST_NOTIFICATIONS` is requested when the user taps Download and it isn't granted (Android itself stops asking after two refusals). The file is saved either way; the in-app "Saved to Downloads · Open" snackbar covers the refused case.

- **2026-12-14 — Tablet tab strip (Claude, batch 4).** Shown when the smallest screen width is ≥ 600dp (`showsTabStrip`), always across the top of the screen, whichever end the address bar is at (Firefox puts it at the top). Tabs share the strip between 140 and 240dp wide and scroll past that; the selected tab is raised and kept in view; every tab has a close button; New tab sits at the end. Grouped tabs show a 3dp line in the group colour instead of being collapsed, so the strip stays one tab per item. The tab counter and the full tab manager stay on tablets.

- **2026-12-14 — Gecko prefs through a config file; pdf.js draws on the CPU (Claude, BUG-014).** GeckoView has no setter for arbitrary Gecko prefs, so the app writes them to `noBackupFilesDir/geckoview-config.yaml` at runtime start (`gecko/GeckoPrefs.kt`) and passes its path to `GeckoRuntimeSettings.Builder.configFilePath`, which GeckoView honours in release builds. First pref: `pdfjs.enableHWA: false`, because GPU-drawn PDF pages turn black for good after the app has been in the background. Cost: PDF pages render on the CPU (slower on very large PDFs); web pages are unaffected. Side effect: setting a path replaces GeckoView's debug-build default (`/data/local/tmp/app.zen.browser-geckoview-config.yaml`), so add debug prefs to `GeckoPrefs` instead.

- **2026-12-14 — Containers dropped for v0.1 (user).** F4 (a separate Gecko `contextId` per workspace) lost its anchor when workspaces became tab groups, and Firefox for Android has no containers. Not built for v0.1; clear data (3.2) is global only. Next: Phase 3, starting with history (3.3 + 3.4).

- **2026-12-14 — History design (Claude, 3.3/3.4).** One row per URL (title, last visit, visit count), like Firefox's places list rather than a visit log; ordered by last visit. Only top-level http(s) visits, not redirect sources or error pages; private tabs record nothing. Pages GeckoView does not report (Cross-Origin-Opener-Policy, BUG-015) are recorded when they finish loading. Tapping an entry opens it in the current tab. Clearing all history belongs to 3.2.

- **2026-12-14 — Private tabs in memory only (Claude, 3.1).** Private tabs are never written to Room, DataStore or files; they are gone when the process dies, like Firefox private browsing. They get their own Tabs/Private section and a purple toolbar instead of mixing with normal tabs. No groups, pinning or thumbnails for private tabs. Closing the last private tab ends all private sessions so Gecko drops the private cookies.

- **2026-12-15 — Delete browsing data (Claude, 3.2).** One Firefox-style checklist instead of separate buttons. Defaults: history, cookies/site data and cache checked; open tabs and site permissions unchecked, so the default delete never closes tabs. Deleting open tabs has no Undo (like Firefox) and never touches private tabs. History screen gets Firefox's three time ranges. Downloads are not listed: Zen saves files through its own `service/DownloadService.kt` and keeps no download list (no Room entity for downloads), so there is nothing to delete.

- **2026-12-15 — v0.1 ships the optimised release build; adb DB backup without run-as (user + Claude, 4.2).** Cold start of the debug APK was 2.6-3.7 s: it is debuggable and ran from the APK uncompiled (`dexopt status=run-from-apk`, `createAppContext` 1.2 s for ~90 MB of unshrunk dex). Precompiled it was 1.2-1.7 s, but debuggable apps only get `verify`, not AOT. The user chose a fully optimised build that can still be backed up. So: the existing `release` build type (R8 minify + resource shrinking) is signed with the local debug key, which lets it install over the debug build and keep its data, and is arm64-only; it is non-debuggable, so it is AOT-compiled (`cmd package compile -m speed -f` after each adb install; Compose's bundled profile installer also applies library profiles). `run-as` stops working, so `backup/DbBackupReceiver` (exported, guarded by `android.permission.DUMP`, which only the adb shell and system hold) copies the DB to `Android/data/app.zen.browser/files/backup/`, and `DbBackup.restorePendingOnStart` moves a DB pushed to `.../files/restore/` into place at main-process start before Room opens it. Not for public distribution (debug key).
- **2026-12-15 — Private GitHub repo (user).** The user asked for a private repo for v0.1. Created https://github.com/TheConcernedOne/Zen-android (private) with gh CLI, remote `origin`; pushed `master` and tag `v0.1`. Feature branches stay local. Supersedes "no remote" in the 2026-12-12 and 2026-12-13 entries; merges into master are now pushed.

- **2026-12-15 — Zen-desktop-style UI, "Zen rings" (user + Claude, impeccable).** Supersedes MVP.md's "not a copy of Zen desktop's look" and F8's dynamic colour. The user asked for a noticeable nod to Zen desktop, a mobile take rather than a clone, for the whole app; layout may change lightly, every flow stays; fixed Zen palette, wallpaper colours removed (the Settings "Colours" option is gone; the `zen.appearance.palette` pref is ignored); no hidden gestures. Chosen on impeccable's decision page from three options (Zen rings / Zen sidebar / the usual Material browser): the page floats as a 16dp rounded card inset 6dp on a tinted gradient "ground" (graphite at night, warm stone by day, plum in private), controls are translucent layers on that ground, one peach accent (#F4B48A dark / #9A4F28 light) for live or pressable things, and the tab button is a ring mark whose outer ring shows page-load progress (replaces the 2dp progress line). GeckoView's SurfaceView can't be clipped, so `PageCard` masks the corners by repainting the ground outside the rounded rect. Product truth in `PRODUCT.md`, direction contract in `.impeccable/surfaces/`.

- **2026-12-16 — Site permissions: deny by default, "Allow once" per tab (Claude, audit H3).** No per-site prompt or saved permissions yet. Location, notifications, XR, DRM, camera and microphone requests are still denied, but the current tab shows "Blocked <thing> for <host>" with "Allow once" (at most once per host+permission per page load). Allow once asks Android for the runtime permission if needed, remembers host+permission in memory for that tab only, and reloads. Nothing is persisted, so private tabs leave no trace. The manifest now declares ACCESS_COARSE/FINE_LOCATION, CAMERA and RECORD_AUDIO (supersedes the manifest note that kept camera/mic undeclared). Address suggestions are local only (open tabs + history); no network search suggestions.

- **2026-12-16 — Bookmarks and quick wins (Claude + Codex, audit H5/M1/M2/M8/M9/L1).** Bookmarks are a flat list (`bookmarks` table, url primary key, DB v3 via `MIGRATION_2_3`; no folders). Private tabs may bookmark, since it is an explicit action. Suggestions rank open tabs, then bookmarks, then history, one row per URL. The tab ring counts at least 1 because the new-tab page is a tab. Recently closed keeps the last 10 normal tabs for the life of the process only (private tabs never). A tab whose only navigation became a download closes after the offer and returns to the tab it was opened from. Back hides when unavailable, like Forward.

- **2026-12-16 — Menu sheet and hide-on-scroll toolbar (Claude + Codex, audit M3-M6).** The overflow menu is a bottom sheet: an icon row (Forward, Bookmark, Share, Find) and a list; Reload and Site information live only in the address pill. The toolbar hides on scroll using GeckoView's dynamic toolbar (`setDynamicToolbarMaxHeight` + negative `setVerticalClipping`, following Mozilla's GeckoView example), driven by session scroll deltas; any upward scroll shows it again. Setting "Hide toolbar while scrolling", default on. Pull to refresh is always on and only starts on a gesture the page didn't consume, at the top of the page. The Downloads screen lists only Zen's own MediaStore files (no storage permission). Tab manager: title on top, Tabs/Private switch in the bottom bar, live tab search.

- **2026-12-16 — Settings tidy, app links, inactive tabs, dead code (Claude + Codex, audit M7, L2-L4).** Advanced is gone; remote debugging lives under About > For developers. "Open links in apps" (Ask default / Always / Never; Never uses `browser_fallback_url` or an https data URL, else says "No web page for this link"; all three still need a user tap). "Close inactive tabs" (Never default / 1 day / 1 week / 1 month by `lastAccessed`), applied at startup and on change, never the selected or private tabs, with Undo and Recently closed. Selection "Search" sits right after Copy (Gecko orders items by `getAllActions()` index); it is offered in editable fields but never for passwords. Removed the unreachable mod marketplace, extension store, sync sign-in, profile import and live-folder code (12 files); their Room tables stay, so no schema change. Old live-folder work is cancelled by its class-name tag at startup. "Default view for new tabs" (L4) skipped: no defined behaviour.

## 2026-12-16: Private tabs hidden behind a passcode
- User chose "Fully hidden" over "Visible but locked": no visible private-tab entry points while locked; unlock only by typing the passcode in the address bar. Only a salted SHA-256 is stored. Relock on whole-app background (not when opening Settings/History/Bookmarks) and on closing the tray with a normal tab selected. Brief 017.

## 2026-12-16: Going public as "zen-android (unofficial)", MPL 2.0
- User asked to prepare the repo for going public: add MPL 2.0, rename to "zen-android unofficial", say it is a community project. Branch `chore/public-release`.
- Done: `LICENSE` (MPL 2.0 text from the GitHub licenses API), MPL header on all 107 `.kt`/`.java` files under `app/src` (additions only), `NOTICE.md` (GeckoView + library licences, trademark statement), rewritten `README.md` (disclaimer first, real feature list, real build steps), `CONTRIBUTING.md`, `SECURITY.md`. Launcher label `Zen Android` (was `Zen Browser`), Settings > About says "Zen Android (unofficial)" with a community-project note, `rootProject.name = "zen-android-unofficial"`. Package id `app.zen.browser` is unchanged on purpose (changing it would install as a different app and lose the phone's data).
- Removed `.github/workflows/build.yml`: stale scaffold (API 34, branches main/dev, signing secrets) that could not build this project. No CI yet.
- Scrubbed the Windows user name and the Claude config path from tracked docs/scripts. Ignored files (`local.properties`, `orchestration/runs/`) stay out of git.
- Open for the user: author email in all 95 commits, whether `orchestration/` + agent files stay public, the two tracked `app/build.gradle.kts.bak/.backup`, GitHub repo rename/description, release APKs signed with the debug key.

## 2026-12-17: Welcome back detection after a reinstall
- Android 11+ orphans a reinstalled app's earlier shared-storage files, so a local file alone can't be found automatically without "All files access".
- User chose "Backup + file picker": marker in `filesDir/zen_identity.json` (key/value backup, restored on reinstall when Android backup is on) plus a local copy in `Documents/Zen/zen-identity.json`; the Welcome screen's "I've used Zen before" opens the system picker for that file. No storage permission added. Brief 018.

## 2026-12-17: Fission (site isolation) off for search speed
- User: "let's do fission off", after seeing the numbers (BUG-023). `GeckoPrefs.CONFIG_YAML` adds `fission.autostart: false`.
- Effect on the Xiaomi (debug, compiled, new-tab search): Fission on 0.94-1.06 s with two content-process starts; off 0.60-0.99 s with at most one, 0.3 s when a content process is already alive. Fewer processes also means less memory on the 3.6 GB phone.
- Trade-off accepted: pages from different sites can share a content process, so a compromised content process can reach other sites' data in it. Revert by removing the line (GeckoPrefsTest `writesConfigThatTurnsOffFission` pins it).

## 2026-12-19: Workflow tuned for Claude Pro limits (Wave 0)
- Owner goal: use the 5-hour window fully, cheaply, with the same quality. Rules in `CLAUDE.md` / `AGENTS.md`, playbook in `docs/WORKFLOW.md`, skills `handoff`, `review-gate`, `token-budget`, PR template in `.github/`.
- Lanes: Sonnet 5.5 implements, Haiku explores (digests), an Opus subagent reviews the full diff before every PR, Codex only for small pieces in its own worktree reviewed by a different agent. NIM off. Max 3 live sessions. Lean gates (research, implement, Opus review, PR); the full four-gate flow only for real releases. Each session runs its area's tests; the lead runs one serialized assemble per wave. Replaces "Codex handles implementation" as the default.
- `STATE.md` trimmed from 54 KB to about 10 KB; full copy in `orchestration/archive/STATE-history-2026-12-19.md`. Version source of truth written down (`docs/WORKFLOW.md` section 8): git tag = `RELEASE_TAG`; `versionName`/`versionCode` stay placeholders (superseded 2026-12-20: one version source).
- Not adopted: `.wolf/` (bookkeeping cost exceeds benefit for one module), CI (removed 2026-12-16), an RSI proposal (none exists in a private repo of the owner's; searched all branches).

## 2026-12-19: Release signing dropped, debug key stays
User: "let's ditch the signing just use the debug key now". A real release key (brief 029) worked locally, but the GitHub release workflow kept failing with "keystore password was incorrect" from the secrets, and the user's first two keys were replaced (forgotten password; real name in the public cert DN). Releases go back to the local debug key (`~/.android/debug.keystore` on the user's PC), built and uploaded from this PC as before v0.6. Side effect: v0.6 updates v0.5.x installs in place. `release.yml`, `docs/RELEASING.md` and `keystore.properties.example` removed; `ci.yml` (unit tests) and the compressed native libs stay. The debug key must not be lost or regenerated, or every user must uninstall to update. Revisit before any store listing.

## 2026-12-20: Toolbar tab swipe (mock direction A)
Built as approved (`docs/design/tabswipe-mock`, not merged). Deviations: the first-use hint flag is a DataStore boolean (`MarkerStore` is the identity file, not a key-value store); no page crossfade (instant swap) so `ThumbnailStore` stays untouched; commit and cap distances count from where the drag engages (after touch slop). The gesture reads in the Initial pass so a long URL's own text scroll cannot take the drag.

## 2026-12-20: One version source, v1.0.0 (supersedes "versionName/versionCode stay placeholders", 2026-12-19)
- Owner: the first public release is `v1.0.0`. `app/build.gradle.kts` holds one `releaseTag = "v1.0.0"`; `versionName` (`1.0.0`), `versionCode` (`major*10000 + minor*100 + patch` = 10000) and `BuildConfig.RELEASE_TAG` are derived from it. Settings > About shows `BuildConfig.VERSION_NAME`; the update check compares `RELEASE_TAG`.
- Why: three hand-edited sources had drifted (About "1.0.0-alpha", update check "v0.6.1", `versionCode` never above 1; audit B3). The new `versionCode` is above the old 1, so installs update in place, and it rises with every release as long as minor and patch stay below 100 (the build fails otherwise).
- Release step: bump `releaseTag`, README chip and install filename together in the release commit, then tag (`docs/WORKFLOW.md` section 8). This change is not that commit, so the README still says v0.6.1 until the lead releases v1.0.0.

## 2026-12-20: Pin tabs, direction B
Built as approved (`origin/qol-pin-mock`, not merged). Owner: Delete browsing data closes pinned tabs and its dialog says so; no pin cap. Deviations: no snackbar outline, no TalkBack focus move after unpin, filled pin = Unpin and outlined = Pin (no crossed-pin icon), "Pinned tabs stay put" Unpin unpins all pinned tabs of the attempt.
