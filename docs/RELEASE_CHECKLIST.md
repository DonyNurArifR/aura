# Release checklist (preparation only; nothing here has been tagged or published)

Prepared on `release-prep` from `main` at `9ee38ad`. Main contains these merges since the last tag `v2.1.0`:

| PR | Squash commit | What |
|---|---|---|
| #21 | `b2eb1da` | Play readiness: 2.1.1, listing, screenshots, readiness script |
| #22 | `f8cfbdd` | Desktop: update check (on), signed download and install (built, off until a key is set) |
| #23 | `c955ef5` | Recheck of the desktop update feature (facts, tests, gate, defaults, scope) |
| #24 | `9ee38ad` | Play readiness rerun, demo device-test stability fixes, VoiceDeviceTest moved to on-request, crash and soak reports |

## Checks run on main (this machine, 2027-01-01)

| Check | Command | Result |
|---|---|---|
| Unit tests | `./gradlew -q :core:test :app:testLiveDebugUnitTest :app:testDemoDebugUnitTest :desktop:test --no-build-cache` (with `AURA_DESKTOP_JDK` set) | pass: core 216, live 43, demo 41, desktop 59 (5 opt-in skipped), 0 failures |
| Live device tests | `./gradlew :app:connectedLiveDebugAndroidTest` on `Minimum_API_33` (API 33, arm64) | pass: 42 tests, 0 failures, 3 skipped; `VoiceDeviceTest` not included |
| Demo device tests | `./gradlew :app:connectedDemoDebugAndroidTest` on the same emulator | pass: 13 tests, 0 failures |
| Release bundle | `./gradlew :app:bundleLiveRelease`, then `bundletool validate` | pass: builds with R8, validates, 37.7 MB. Also validated after signing a copy with a throwaway key created outside the repo; that key and copy are deleted. The bundle is **unsigned** and not uploadable. |
| Readiness script | `scripts/play-readiness.sh` (env: `AURA_DESKTOP_JDK`, `BUNDLETOOL`, `ANDROID_SERIAL`) | exit 2: 64 PASS, 0 FAIL, 1 BLOCKED (placeholder icon and feature graphic; the logo decision is the owner's). The script's own verdict line: NOT READY. Checks were not changed. |
| Desktop workflow | `actionlint desktop/ci/desktop-installers.yml` | pass, no output. The file was not copied to `.github/workflows/` (that folder does not exist in the repo). |

Not verified by any command here: a real phone, a real model with the web tools, Windows or Linux desktop installers, a real signed update, Play Console acceptance. Emulator used: `Minimum_API_33`, started and stopped by me.

## Numbers to decide (I changed no version in the code)

| Item | In code now | Proposal | Why |
|---|---|---|---|
| Android `versionName` / `versionCode` | 2.1.1 / 17 | keep 2.1.1 / 17 | already above the last GitHub code (16) and Play (none). No bump needed. |
| Tag | last tag `v2.1.0` | `v2.1.1` | existing scheme is `vMAJOR.MINOR.PATCH`, one tag per release, release name `AURA x.y.z` |
| Desktop version | 2.0.0 (`desktop/build.gradle.kts`, `appVersion`) | decide: 2.1.1 to match the tag, or leave 2.0.0 | the update check compares the latest release tag with the installed version, so a desktop older than the tag would show "update available" at once. check how the comparison treats a mismatch before choosing. |
| iOS | 2.0.0 build 11 | leave | nothing iOS changed since |

## Steps only you can do, in order

1. Decide the version numbers above. If the desktop number changes, that is a code change for a separate PR.
2. Merge this PR if you want these docs on main, or just use them.
3. Decide whether the release carries desktop installers. The desktop workflow needs the secret `DESKTOP_UPDATE_SIGNING_KEY`, and the public key must be set in `UpdateKey.PUBLIC_KEY_BASE64`. Without both, the install button stays off. Either do that (below) or release Android only.
4. If desktop installers are included: make the Ed25519 product key yourself, store it as the GitHub secret `DESKTOP_UPDATE_SIGNING_KEY`, put the public half in `UpdateKey.PUBLIC_KEY_BASE64` through a PR, and copy `desktop/ci/desktop-installers.yml` to `.github/workflows/`. Test the installers on real Windows and Linux machines, which I could not.
5. Make the Android upload key with `scripts/make-upload-key.sh` and back up the folder it creates. The bundle is unsigned until you do.
6. Decide the logo (15 options plus a custom one), then produce the final 512 px icon and 1024x500 feature graphic to replace the placeholders. This clears the one BLOCKED item.
7. Google Play Console: developer account, trader declaration (non-trader was chosen), Data safety form, content rating, foreground-service declaration with a demo video, closed test track, upload the signed bundle.
8. Run a signed build on a real phone with a real model and try each tool, including the web tools.
9. Create the tag `v2.1.1` and the GitHub release yourself, using `docs/RELEASE_NOTES_DRAFT.md` after you check it.
10. If desktop installers are attached: run the release workflow, then check `SHA256SUMS` and `SHA256SUMS.sig` on the release.

## Verdict for this run

NOT READY to tag: the blockers are steps 3 to 8 above, all owner-owned. Nothing failed on this machine.
