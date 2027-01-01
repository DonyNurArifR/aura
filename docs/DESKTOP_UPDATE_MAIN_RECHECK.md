# Desktop update on main: recheck

Facts only. No code was changed, nothing was reverted, merged, tagged or deleted by this recheck.

## 1. The merge of PR 22
| Field | Value |
|---|---|
| merged | true |
| merged_by | DonyNurArifR |
| merged_at | 2027-01-01T06:00:07Z |
| merge_commit_sha | f8cfbddcd979fe647549298c04391bf9f4847f5c (one parent, b2eb1da: a squash merge) |
| draft before the merge | yes. Timeline: `ready_for_review` by DonyNurArifR at 05:59:58Z, then `merged` and `closed` by DonyNurArifR at 06:00:07Z (9 seconds later) |
| other timeline events | 7 commits by "Abstract" (2026-12-29), one `head_ref_force_pushed` by DonyNurArifR (2026-12-29T16:37:50Z, the rebase after PR 21) |

Context from the conversation (not from the timeline): the assistant was asked "then merge it", could not, because the PR was a draft and it cannot take a PR out of draft here; the user then said "then wont merged", and later wrote "merged". The timeline shows the repository owner's account took both actions.

## 2. main
`git log --oneline -10 main` after `git pull --ff-only`:
```
f8cfbdd Desktop: update check (on), signed download and install (built, off until a key is set) (#22)
b2eb1da Play readiness: 2.1.1, listing, screenshots, readiness script (NOT READY, see report) (#21)
3e3d264 Merge pull request #20 from DonyNurArifR/feat/web-tools-marauders
2dc9f0a Version 2.1.0
b106456 Web tools: documentation, licence notices and integration report
80df17e Web tools: wire them in, Settings switch and search address, permissions group, tests
44915b7 Web tools: native bridge over libmarauders_ffi, build and test scripts, arm64 library
ce6e2e0 Web tools: search and read page, off by default, always ask, addresses grounded in search results
fa4007c Add marauders-scrape as a submodule at 62c8383
307720e Merge pull request #19 from DonyNurArifR/ignore-maintainer-docs
```
The merge commit is present.

## 3. Tests on main
Command: `./gradlew -q :core:test :desktop:test --no-build-cache` (quiet output, no failure text). Counts from the result files:
- core: 216 tests, 0 skipped, 0 failures, 0 errors
- desktop: 59 tests, 5 skipped, 0 failures, 0 errors (the 5 skipped only run when asked: live check, signed-release dry run, screen drawing)

## 4. Install gate: PASS
- `core/src/main/kotlin/com/aura/core/UpdateVerify.kt:94`: `const val PUBLIC_KEY_BASE64 = ""`
- `desktop/src/main/kotlin/com/aura/desktop/UpdateEngine.kt:166-170` (`installGate`): an empty key gives "Install isn't available yet: no signing key is configured." and the install and download paths stop there (lines 195 and 247).
- Precision: this message is the only one the UI can produce **while the key is empty**. The same function has a second message, "Install isn't available on this system yet. Open the release page to get the installer.", which appears only after a key is set, on a system whose flag is off (Windows, Linux). So "the only message the UI can produce" is true for the current state of main, not for every future state.

## 5. Check default: PASS
- `shared/src/main/kotlin/com/aura/app/data/AppStore.kt:45`: `val checkUpdates: Boolean = false`.
- No network call with the switch off: existing test `UpdateEngineTest.withTheSwitchOffNoCallIsEverMadeAtLaunch` (counts calls on a fake network: zero); code path `UpdateController.checkAtLaunch` (UpdateController.kt:49-52) calls `checkNow` only when `UpdateSchedule.dueAtLaunch(s.checkUpdates, ...)` is true. The button, `theButtonAsksEvenWithTheSwitchOff`, is a deliberate user action.

## 6. Files changed by the merge (`git diff --stat f8cfbdd^1 f8cfbdd`: 34 files, +2124 -6)
In scope (desktop/, core/, docs/, PRIVACY.md, SECURITY.md, TESTING.md, workflow file): `PRIVACY.md`, `SECURITY.md`, `TESTING.md`, all `core/` Update files and tests, `desktop/build.gradle.kts`, `desktop/ci/desktop-installers.yml`, all `desktop/src` Update files and tests, `docs/DESKTOP.md`, `docs/DESKTOP_UPDATE_REPORT.md`, `docs/SECURITY_REVIEW.md`, 7 files in `docs/screenshots/desktop-updates/`.

**Outside the listed scope (reported, not changed):**
- `shared/src/main/kotlin/com/aura/app/data/AppStore.kt` (+6): the two new `Settings` fields.
- `app/src/live/kotlin/com/aura/app/live/Persisted.kt` (+2): save and load of those fields.
- `app/src/main/kotlin/com/aura/app/ui/AppNav.kt` (+4/-): a `HostExtras.updates` slot.
- `app/src/main/kotlin/com/aura/app/ui/screens/SettingsScreen.kt` (+10/-): calls that slot; footer text mentions the update check when it is on.

These four are the settings plumbing the feature needs (the desktop screens are copied from the app module), and are described in the PR body. The slot defaults to nothing, so the Android app shows no update controls; the two settings fields are stored on Android too but never read there. Reported here because the brief lists them as out of scope.

## Needs the owner's decision
- Whether the four files above are acceptable as they are.
- Whether the Android store files should carry the two unused settings fields.
- Everything listed in the PR 22 report (product key, secret, workflow copy, release tag, Windows and Linux tests, a real click-through of Settings).
