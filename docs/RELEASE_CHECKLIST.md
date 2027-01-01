# Release checklist (preparation only; nothing here has been tagged or published)

Prepared on `release-prep` from `main` at `9ee38ad`. All checks below were run on commit `1b1a3e6` (main plus one new test file); the commits after it change only docs. Main contains these merges since the last tag `v2.1.0`:

| PR | Squash commit | What |
|---|---|---|
| #21 | `b2eb1da` | Play readiness: 2.1.1, listing, screenshots, readiness script |
| #22 | `f8cfbdd` | Desktop: update check (on), signed download and install (built, off until a key is set) |
| #23 | `c955ef5` | Recheck of the desktop update feature (facts, tests, gate, defaults, scope) |
| #24 | `9ee38ad` | Play readiness rerun, demo device-test stability fixes, VoiceDeviceTest moved to on-request, crash and soak reports |

## Checks run (this machine, 2027-01-01)

Env for all: `JAVA_HOME` = Android Studio JBR, `AURA_DESKTOP_JDK` = Homebrew OpenJDK, `BUNDLETOOL` = bundletool 1.18.3 jar, `ANDROID_SERIAL=emulator-5554`. Emulator: `Minimum_API_33` (API 33, arm64), started and stopped by me.

| Check | Command | Result |
|---|---|---|
| Unit tests | `./gradlew -q :core:test :app:testLiveDebugUnitTest :app:testDemoDebugUnitTest :desktop:test --no-build-cache` | pass: core 220 (216 + 4 new), live 43, demo 41, desktop 59 (5 opt-in skipped), 0 failures |
| Live device tests | `scripts/play-readiness.sh` runs `:app:connectedLiveDebugAndroidTest` | pass: 42 tests, 0 failures (`VoiceDeviceTest` is not in this run) |
| Demo device tests | same script runs `:app:connectedDemoDebugAndroidTest` | pass: 13 tests, 0 failures |
| Release bundle | same script runs `:app:bundleLiveRelease`, then `bundletool validate` | pass: builds with R8, validates, holds both web libraries. Unsigned and not uploadable. An earlier run (on `9ee38ad`) also validated a copy signed with a throwaway key outside the repo; key deleted. Not repeated on `1b1a3e6`. |
| Readiness script | `bash scripts/play-readiness.sh` | exit 2: 64 PASS, 0 FAIL, 1 BLOCKED (placeholder icon and feature graphic). Exit codes: 0 all pass, 1 any FAIL, 2 no FAIL but an owner-only BLOCKED. The script already separated the two; no check was changed. |
| Desktop workflow | `actionlint desktop/ci/desktop-installers.yml` | pass, no output. Not copied into `.github/workflows/` (the folder does not exist). |
| Signed-release dry run | openssl Ed25519 throwaway keys made outside the repo, then `./gradlew :desktop:test --tests SignedReleaseDryRunTest --tests UpdateFlowTest -PdryRunDir=<folder>` | pass: genuine file and signature Ok; one changed file byte, a signature from another key, and a changed checksum list were all refused. Keys and files deleted afterwards. |
| Install gate | `UpdateFlowTest` (9 tests) | pass: with the product key empty (`UpdateKey.PUBLIC_KEY_BASE64 = ""`, unchanged) install is unavailable and only the release page is offered. |
| Desktop version against tag | `UpdateVersusTagTest` (4 new tests), plus the existing `UpdateFeedTest` | pass, see below |

### Desktop version against the tag

`UpdateFeed.parse` compares the tag with the installed version as numbers; a leading `v` and `+build` are ignored; a pre-release tag is ignored.

| Installed | Latest tag | App shows |
|---|---|---|
| 2.0.0 | v2.1.1 | update 2.1.1 |
| 2.1.0 | 2.1.1 | update 2.1.1 |
| 2.1.1 | v2.1.1, 2.1.1, v2.1.1+build5 | up to date |
| v2.1.1 | 2.1.1 | up to date |
| 2.2.0 | v2.1.1 | up to date |

The comparison has no bug, so I changed no code. The real risk is a build risk: a desktop installer built as `2.0.0` and attached to release `v2.1.1` will keep offering that same release. The desktop version (`appVersion` in `desktop/build.gradle.kts`, 2.0.0 now) must equal the tag number for any release that carries desktop installers. I did not change it.

Not run here, and why: real phone, real model with the web tools (no phone, no model on this machine); Windows and Linux installers (no such machines); a real signed update end to end (no product key, by design); Play Console acceptance (needs your account).

## Store icon and feature graphic (2027-01-02): built on branch `icon-15-default`, not pushed

You chose icon 15 as the default. The work is on the local branch `icon-15-default` (from main), not on this branch, because it changes code. It is not pushed or in a PR yet.

- **Default icon:** `AppIcons.kt` has `DEFAULT_ICON_ID = 15`; the manifest `android:icon` is `ic_launcher_15`, `.Icon15` is the only enabled launcher alias and `.Icon01` is off. A new unit test (`DefaultIconTest`, 3 tests) checks all of this. iOS is unchanged: its default is still icon 01 (`ios/Aura/AppIconList.swift`), a decision for you.
- **Store icon:** `play/assets/icon-512.png`, 512x512, 32-bit PNG with alpha, 35 KB, from `design/icons/15-memory-orb.svg`. Rendered with macOS Quick Look (`qlmanage`), reduced with Pillow 11.3.0. Pass.
- **Feature graphic:** `play/assets/feature-1024x500.png` (also `docs/store-assets/feature-graphic-draft.png`), 1024x500, 24-bit PNG, no alpha, 28 KB: the orb, 400 px tall, centred on `#0E0E0E` (the icon tile colour, `BACKGROUND` in `tools/icons/marks.py`). **Draft, awaiting owner approval.** You said "approve" before the draft existed, so please look at it before using it.
- **Spec check:** `python3 docs/store-assets/check_assets.py` prints dimensions, mode, alpha and size for both: both pass.
- **Emulator evidence** (`Minimum_API_33`, API 33; demo debug build, not the release build): `docs/store-assets/evidence/launcher-light.png` and `launcher-dark.png` show the orb in the app drawer in light and dark system mode. The only launcher entry is `com.aura.app.demo/com.aura.app.Icon15`. This is an emulator check only.
- **Readiness script** on the branch: exit 0, "RESULT: all checks passed", 64 PASS, 0 FAIL, 0 BLOCKED (unit core 216, live 46, demo 44, desktop 59; device live 42, demo 13). The placeholder note `play/assets/PLACEHOLDER.txt` was removed (replaced by `play/assets/README.md`), which is what cleared the BLOCKED item.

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
4. If desktop installers are included: set the desktop version equal to the tag number (its own PR); make the Ed25519 product key yourself, store it as the GitHub secret `DESKTOP_UPDATE_SIGNING_KEY`, put the public half in `UpdateKey.PUBLIC_KEY_BASE64` through a PR, and copy `desktop/ci/desktop-installers.yml` to `.github/workflows/`. Test the installers on real Windows and Linux machines, which I could not.
5. Make the Android upload key with `scripts/make-upload-key.sh` and back up the folder it creates. The bundle is unsigned until you do.
6. Done: logo = icon 15. Left for you: look at the feature graphic draft and approve or replace it.
7. Google Play Console: developer account, trader declaration (non-trader was chosen), Data safety form, content rating, foreground-service declaration with a demo video, closed test track, upload the signed bundle.
8. Run a signed build on a real phone with a real model and try each tool, including the web tools.
9. Create the tag `v2.1.1` and the GitHub release yourself, using `docs/RELEASE_NOTES_DRAFT.md` after you check it.
10. If desktop installers are attached: run the release workflow, then check `SHA256SUMS` and `SHA256SUMS.sig` on the release.

## Verdict for this run

Ready except owner-only steps: every check an agent can run here passes on `1b1a3e6`; the one BLOCKED item is the logo decision. Not ready to tag until steps 3 to 8 are done by you. Nothing here was verified on a real device.
