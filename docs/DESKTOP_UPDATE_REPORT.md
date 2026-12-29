# Desktop update report

2026-12-29. Branch `feat/desktop-update`, from `main` (3e3d264). Draft PR, not merged.

## Verdict
- **Part A (check for updates): built and working on macOS.** Off by default; the launch check, the 24 hour limit and the button were seen working; the real GitHub answer was read.
- **Part B (download, verify, install): built, tested with fakes, and deliberately OFF.** The compiled-in public key is empty, so the app says "Install isn't available yet: no signing key is configured" and offers only the release page. Nothing has installed a real update on any system.
- **Not verified:** the Settings screen itself was not clicked through (this Mac refuses accessibility access to scripts), and the signing workflow has not run. The second pass below drew the screen states instead.

## What was built
| Where | What |
|---|---|
| `core/.../Update.kt` | `Version` (optional `v`, pre-release suffix), `UpdateFeed.parse` (256 KB cap, draft and pre-release ignored, https `github.com` page and asset addresses only), a small strict JSON reader, plain-text notes, `UpdateSchedule` (switch on, at most once in 24 h) |
| `core/.../UpdateVerify.kt` | Ed25519 signature check over `SHA256SUMS`, then the file's SHA-256 on that list; fails closed. `UpdateKey.PUBLIC_KEY_BASE64 = ""` is the only place a key goes |
| `core/.../UpdatePlan.kt` | One `.dmg`, `.msi` or `.deb` per system, plus `SHA256SUMS` and `SHA256SUMS.sig`, with size sanity limits |
| `desktop/.../UpdateEngine.kt` | The network door (`HttpsNetwork`: one hop at a time, each checked; only a `User-Agent` sent), the check, download to a private non-executable file, verify, install through the system's own installer, per-system flags |
| `desktop/.../UpdateController.kt`, `UpdateSection.kt` | States and the Settings rows; the "Install version Y now? The app will close." sheet |
| `shared` `Settings`, `Persisted`, `AppNav`, `SettingsScreen` | `checkUpdates` (false) and `lastUpdateCheck`; a slot for the desktop rows; the footer line names the update check when it is on |
| `desktop/ci/desktop-installers.yml` | `preflight` fails the run if `DESKTOP_UPDATE_SIGNING_KEY` is missing; `sign` hashes the three installers, signs with OpenSSL, checks the signature, uploads `SHA256SUMS` and `.sig` |
| Docs | `PRIVACY.md` (new on this branch, see below), `SECURITY.md`, `docs/DESKTOP.md`, `docs/SECURITY_REVIEW.md` (review 6, items 27 to 34), `TESTING.md` |

## Decisions taken (the brief left them open)
1. **Pre-release and draft** give "No release was found", not an error.
2. **Redirects for downloads** may go to `github.com` or `*.githubusercontent.com`, https only, at most 5 hops. GitHub serves release files from its own storage hosts, so a github.com-only rule would break every download. The signature and hash, not the host, make the file trusted. The API check follows no redirect at all.
3. **Signature format:** raw 64-byte Ed25519 over the exact bytes of `SHA256SUMS`; the key is the base64 of 32 raw bytes. Verified against OpenSSL 3 (see below).
4. **Signing runs on Linux** (`ubuntu-latest`): macOS ships LibreSSL, which cannot sign Ed25519 files.
5. **The 24 hour stamp** is written on every attempt, success or failure, so a failing network is not retried at each launch.
6. **No `Accept` header and no cookies** are sent; the JDK adds its own default Accept line, which carries nothing about the user.
7. **macOS install flag is on, Windows and Linux off** (details below). No Linux AppImage path was built: the release builds `.deb`.
8. **`PRIVACY.md` does not exist on `main`**; it is in PR 21 (play-store-prep). This branch adds the file with that PR's text plus a desktop section. **Merge PR 21 first, then rebase this branch**; the conflict is the same file added twice and resolves by keeping PR 21's text plus the "Desktop app: update check" section.

## Commands and real results
| Command | Result |
|---|---|
| `./gradlew -q :core:test :app:testLiveDebugUnitTest :app:testDemoDebugUnitTest :desktop:test :app:compileLiveDebugKotlin --no-build-cache` | quiet (pass). core 213 (21 feed, 15 verify, new), live 43, demo 41, desktop 47 (24 engine and controller, 6 network, 1 live-check test skipped by default), 0 failures |
| Baseline on `main` | Not run separately before the changes. By arithmetic from this branch's counts: core 177, desktop 17 |
| `actionlint desktop/ci/desktop-installers.yml` | clean (after fixing two shellcheck findings it reported) |
| Signing interop: a throwaway Ed25519 key made with OpenSSL 3.6.2 in a scratch folder, `openssl pkeyutl -sign -rawin`, then verified with the JDK using the same code path as the app | signature 64 bytes; "java verifies openssl signature: true". The key and files were deleted. No key is in the repository or the product |
| `./gradlew :desktop:test --tests ...UpdateLiveCheckTest -PliveUpdateCheck` (real code, real address, one GET) | `Available(version 2.1.0, tag v2.1.0, page https://github.com/DonyNurArifR/aura/releases/tag/v2.1.0 ...)` while running 2.0.0; install gate: "Install isn't available yet: no signing key is configured." |
| `./gradlew :desktop:run -PauraData=<empty folder>`, switch off (the default) | window opened; no settings file written; `lsof -i` for the app showed no network connection |
| Same, with the switch on and no earlier check | after launch the settings file held `updateChecked` = the launch time |
| Same, relaunched about 4 minutes later | `updateChecked` unchanged: no second check within a day |
| `hdiutil create` a tiny test disk image; `/usr/bin/open` on it (the macOS command the app would use) | exit 0, volume mounted, then detached and deleted. This is **not** an AURA installer |

Each test above also named what it covers: version cases (v prefix, pre-release, same, older, newer, malformed, non-HTTPS page, draft, oversized body), verification (valid passes; tampered file, tampered list, wrong key, missing or short signature, hash mismatch, name missing or listed twice, oversized list all refuse), downloads (non-https or foreign address never fetched, oversized, short, absurd size, file deleted on every refusal, private file permissions), the controller (switch off: zero calls at launch; on: one call, none within a day, one after; button works with switch off; nothing runs until the user's yes; no is deleted), and the real network class against a local server (only a `User-Agent`, redirect to a foreign host refused, loop stops, announced and unannounced oversize refused).

## Per-system status
| System | Check | Download and verify | Install |
|---|---|---|---|
| macOS (this Mac, arm64) | **tested**: unit tests, live address, app run with switch off and on | **unit tested with fakes** (no real release has signed files) | command **tested only** on a test disk image; the full flow with a real signed AURA installer has **not** been run; flag on, but gated by the empty key |
| Windows | compiled and unit tested (shared code) | untested | command written (`msiexec /i ... /passive /norestart`), **compiled only**, flag off |
| Linux | compiled and unit tested (shared code) | untested | command written (`xdg-open file.deb`), **compiled only**, flag off |

Not done: clicking through the Settings screen (no accessibility access for scripts on this Mac), building the `.dmg` here, running the signing workflow.

## Blockers that need the owner
1. **Make the Ed25519 keypair** outside the repository, keep and back up the private key, add the secret `DESKTOP_UPDATE_SIGNING_KEY`, and paste the public half into `UpdateKey.PUBLIC_KEY_BASE64` (steps in `docs/DESKTOP.md`). Until then install stays off.
2. **Copy the workflow** to `.github/workflows/` (needs the `workflow` permission) and cut the first signed release. The first run is the first real test of the signing job.
3. **Apple and Windows signing certificates**, if the installers should open without warnings.
4. **Try the Windows and Linux paths** on real machines, then turn their flags on.
5. **Choose the release tag**: the desktop app is 2.0.0 and Android is later; see item 34 in the security review.
6. **Merge order:** PR 21 first.

---

# Second pass: verification run (2026-12-29)

Preflight: PR #21 was merged (it was still open on the first attempt of this run, so that attempt stopped without changing anything). The branch was rebased onto `main` (b2eb1da). `PRIVACY.md`, `SECURITY.md` and `TESTING.md` conflicted and were resolved by keeping every line that matches the code: `main`'s text, the "Report this reply" line, and this branch's desktop update text. Unit tests after the rebase and after the new tests: core 216, live 43, demo 41, desktop 59 (5 skipped by default: the live check, the signed-release dry run and the screen drawing only run when asked), 0 failures.

| # | Step | Status | Evidence |
|---|---|---|---|
| 1 | Install gate with the product's empty key | **verified** | `UpdateKey.PUBLIC_KEY_BASE64` is still `""`. `UpdateFlowTest.withTheProductKeyInstallIsUnavailableAndOnlyTheReleasePageIsOffered`: the note is "Install isn't available yet: no signing key is configured.", "Download and install" does nothing, only the release-answer address is fetched, nothing is written to disk. The screen shows the install button only when that note is empty (see the drawn states below) |
| 2 | Whole flow with a test key, fake HTTP | **verified** | `UpdateFlowTest` (9 tests): check finds a newer version, download verified, the approval state holds with nothing run, install runs only after the approve call. Failures each end as "Not installed: ..." with nothing run, the download folder empty, and no setting changed except the check time: tampered installer, wrong signing key, wrong public key, signature missing from the release, signature listed but not served, hash not on the signed list, download larger than the release says. A cancelled approval deletes the file and runs nothing. The key pair is made in memory by the test and never written anywhere |
| 2 | Part B cannot run in the product | **verified** | Same gate test, using the product's own empty key |
| 3 | Signed-release dry run | **verified** | In a scratch folder outside the repo: a 200 KB dummy `AURA-9.9.9.dmg`, `SHA256SUMS` from `shasum`, signed with OpenSSL 3.6.2 exactly as the workflow does (`pkeyutl -sign -rawin`, 64-byte output, `openssl pkeyutl -verify`: "Signature Verified Successfully"). Fed through the app's own `UpdateVerify` (`SignedReleaseDryRunTest -PdryRunDir`): genuine file and signature: **Ok**; one byte of the file changed: **Failed** ("does not match its signed checksum"); signature by another key: **Failed**; one character of `SHA256SUMS` changed: **Failed**. Both throwaway keys and the folder were deleted; nothing key-like is in the working tree |
| 3 | `actionlint` on the workflow | **verified** | `actionlint desktop/ci/desktop-installers.yml`: no output (clean). The release job was not run; the workflow was not copied to `.github/workflows/` |
| 4 | Click through Settings > Updates in the running app | **blocked** | macOS refuses this process accessibility access: `osascript: System Events got an error: osascript is not allowed assistive access. (-1719)`, checked again at the start of this pass. No permission was changed, prompted or bypassed. The project has no Compose UI test dependency (no `uiTest` artifact in `desktop/build.gradle.kts`), so the brief's fallback does not apply |
| 4 | What was done instead | **verified, but not a click-through** | `UpdateScreenRenderTest -PshotsDir` draws the real `UpdateSection` composable, once per controller state, to a picture, without a window (Compose `ImageComposeScene`). Files in `docs/screenshots/desktop-updates/` (each under 50 KB): `switch-off.png` (switch off, the address and "AURA-Desktop/2.0.0" shown beside it, "Check now"), `switch-on.png`, `check-result-install-gated.png` ("Version 2.1.0 is available.", the notes as plain text, "Install isn't available yet: no signing key is configured.", only "Open release page"), `install-offered-with-a-key.png` (a test string stands in for a key, only to show the extra "Download and install" button), `up-to-date.png`, `no-release.png`, `check-failed-offline.png`. These are drawings of the rows in a plain dark theme, not screenshots of the app window. Not seen on screen: the ask-to-install sheet, and a real press of any button |
| 5 | Live check, read only | **verified** | `UpdateLiveCheckTest -PliveUpdateCheck` (real code, real address, one GET): `Available(version=2.1.0, tag=v2.1.0, page=https://github.com/DonyNurArifR/aura/releases/tag/v2.1.0 ...)` while running 2.0.0; gate: "Install isn't available yet: no signing key is configured." |
| 5 | Switch off: no network call | **verified** | Launched the real app (`:desktop:run -PauraData=<empty folder>`): `lsof -i` for its process listed 0 sockets, and no settings file was written. Also `UpdateFlowTest`/`UpdateEngineTest` count calls to a fake network: 0 at launch with the switch off |
| 5 | Switch on: one check at launch; relaunch does not repeat | **verified** | With the switch on and no earlier check, the settings file held `updateChecked` = 1798562139888 (the launch time); relaunching later left it unchanged |

Changed in this pass: `UpdateSection` takes the switch value and a callback instead of the whole store, so the rows can be drawn and tested alone; test-only additions (`UpdateFlowTest`, `SignedReleaseDryRunTest`, `UpdateScreenRenderTest`, two opt-in Gradle properties). No verification rule, address rule or default was changed.

## Status by system (unchanged by this pass)
macOS: check verified in the running app and by tests; download, verify and install **unit tested with fakes only**; the `open` command was run once on a test disk image. Windows and Linux: **compiled only**, flags off, never run. Nothing here has installed a real update.

## Still the owner's
Make the product key and the secret `DESKTOP_UPDATE_SIGNING_KEY`, paste the public key into `UpdateKey.PUBLIC_KEY_BASE64`, copy the workflow to `.github/workflows/` and cut the first signed release (its first run is the first real test of the signing job), merge PRs 21 (done) and 22, choose the release tag, try Windows and Linux on real machines, and click through the Settings screen once on a Mac that allows it.
