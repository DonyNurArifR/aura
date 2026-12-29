# Desktop update report

2026-12-29. Branch `feat/desktop-update`, from `main` (3e3d264). Draft PR, not merged.

## Verdict
- **Part A (check for updates): built and working on macOS.** Off by default; the launch check, the 24 hour limit and the button were seen working; the real GitHub answer was read.
- **Part B (download, verify, install): built, tested with fakes, and deliberately OFF.** The compiled-in public key is empty, so the app says "Install isn't available yet: no signing key is configured" and offers only the release page. Nothing has installed a real update on any system.
- **Not verified:** the Settings screen itself was not clicked through (this Mac refused accessibility access to scripts), and the signing workflow has not run.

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
