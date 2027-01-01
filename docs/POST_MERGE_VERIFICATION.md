# Post-merge verification of main (read-only)

Verdict: **PASSED ON MAIN** for every check an agent can run on this machine. No code, test, configuration or version was changed. Emulator checks only; nothing was run on a real phone.

- main: `dd20e40`, fast-forwarded from origin, clean tree.
- PR #25 is on main as squash commit `4f2f810` ("Release preparation: checklist and draft notes"). PR #26 is on main as squash commit `dd20e40` ("Default launcher icon is the memory orb (icon 15) ..."). Both were squash merges, so the branch commits `e4429c8`/`88508f2` and `25c3309` are not ancestors; the squash commits are.
- Emulator: `Minimum_API_33` (API 33, arm64), started and stopped by me. Env: `AURA_DESKTOP_JDK` set; bundletool 1.18.3.

| Check | Command | Result |
|---|---|---|
| Unit tests | `./gradlew -q :core:test :app:testLiveDebugUnitTest :app:testDemoDebugUnitTest :desktop:test --no-build-cache` | exit 0. core 220, Android live+demo 90 (live 46, demo 44), desktop 59 (5 skipped); 0 failures, 0 errors |
| DefaultIconTest | part of the app unit tests | 3 tests in live and 3 in demo, 0 failures. It asserts `DEFAULT_ICON_ID == 15`, the name "Memory orb", `.Icon15` the only enabled launcher alias, and the application icon `ic_launcher_15` |
| Store assets | `python3 docs/store-assets/check_assets.py` (and again on `play/assets/icon-512.png` and `play/assets/feature-1024x500.png`) | exit 0 both times. icon 512x512 PNG RGBA alpha 35 KB; feature graphic 1024x500 PNG RGB no alpha 28 KB |
| Release bundle | `:app:bundleLiveRelease` + `bundletool validate`, run by the readiness script | pass. Unsigned; not signed here |
| Live device tests | `:app:connectedLiveDebugAndroidTest`, run by the readiness script | 42 tests, 0 failures, 0 errors, 3 skipped |
| Demo device tests | `:app:connectedDemoDebugAndroidTest`, run by the readiness script | 13 tests, 0 failures, 0 errors, 1 skipped |
| Readiness script | `bash scripts/play-readiness.sh` | **exit 0, "RESULT: all checks passed"**, 64 PASS, 0 FAIL, 0 BLOCKED |

## Skipped tests and why

- Desktop (5, opt-in, off unless a Gradle property is given): `EngineIntegrationTest`, `SearchIntegrationTest`, `SignedReleaseDryRunTest` (needs `-PdryRunDir`), `UpdateScreenRenderTest` (needs `-PshotsDir`), `UpdateLiveCheckTest` (needs `-PliveUpdateCheck`, asks GitHub).
- Live device (3): `flightQueryRanksFlightAboveRecipe`, `flightQueryRanksFlightAboveRecipeOnCharms`, `modelProposesAToolAndUsesItsResult`: each needs a model file on the device ("no model on device"); none was installed.
- Demo device (1): `modelProposesAToolAndUsesItsResult` in `ModelToolCallTest`, shared with the live tests, same reason: "no model on device".
- `VoiceDeviceTest` is not in the default device run; it runs only with `-PvoiceNetworkTest`.

## Not covered

A real phone, a real model with the web tools, the feature graphic's design (the owner has not approved it), Windows and Linux desktop installers, a signed update, and Play Console acceptance. The owner-only steps stay as listed in `docs/RELEASE_CHECKLIST.md`.
