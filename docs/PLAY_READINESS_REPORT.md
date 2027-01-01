# AURA Play readiness report

Run date 2026-12-29. Branch `play-store-prep`. Version 2.1.1, versionCode 17.
Everything below was run on one Mac and one arm64 emulator (AVD `aura_test`, Android 16 / API 36, 4 CPUs, 8 GB RAM, CPU only, display 1080x2400). No phone was used.

## Verdict: NOT READY

The build, tests, manifest, privacy text, listing text and screenshots pass their checks here. It is not ready to submit because of the blockers below, which only the owner can clear (key, account, logo, public repo, real phone), plus two risks to decide on first (the AI "report a reply" rule and the Play Console foreground service declaration).

`scripts/play-readiness.sh` result on the final commit: **no FAIL, 1 BLOCKED** (placeholder store art), exit code 2. Full output is in section 2.

### Blockers (the owner's)
1. **Upload key**: none exists here. Run `scripts/make-upload-key.sh` yourself and back up the folder it creates. The bundle in this report is unsigned and is not uploadable.
2. **Play Console account**: developer fee, identity check, trader declaration, Data safety form, content rating questionnaire, foreground service declaration with a demo video, closed test track.
3. **Logo decision** (15 options plus a custom one), then the final 512 px icon and 1024x500 feature graphic. The files in `play/assets/` are placeholders, labelled on the image and in `play/assets/PLACEHOLDER.txt`.
4. **Public repository**: `PRIVACY.md` only works as the privacy policy URL once the repo is public and the file is on `main`.
5. **Real phone**: no check here says anything about a phone. Run a signed build on one, with a model, and try each tool.
6. **Web tools with a real model on hardware**: still never done (see section 3, item 10).

### Risks to decide before submitting
- **AI-generated content policy** asks for in-app reporting or flagging ([policy](https://support.google.com/googleplay/android-developer/answer/14094294)). AURA has no server, so the flag opens the Android share sheet with a note that holds that one reply and sends nothing itself. Whether Google accepts that is **check**: I could not confirm it from the policy text, and it may count as leaving the app. If it does not, the options are a different report path (for example a pre-filled GitHub issue the user submits) or an explanation in the review notes.
- **Foreground service** `dataSync` for model downloads: Play lists "Network transfer: upload or download" as a valid use ([source](https://support.google.com/googleplay/android-developer/answer/13392821)) but needs a description and a video of the user starting a download. The page also steers explicit user downloads to user-initiated data transfer jobs. Not done; follow-up.

## 1. What changed on this branch (on top of 4a35104)

| Commit | Change |
|---|---|
| f11ca14 | versionName 2.1.0 to 2.1.1, versionCode 16 to 17 |
| 4db20cf | Lint: removed a dead `SDK_INT >= TIRAMISU` check (minSdk is 33), `mutableIntStateOf` in `IconScreen` |
| ad5a4f6 | `PRIVACY.md`: model downloads may be redirected by Hugging Face to its own file servers; an "Accounts" section (none). `PROJECT.md`: the risk row said `specialUse`, the service is `dataSync` |
| d3f2083 | `play/listing/en-US/` text, `play/assets/phone/` five real screenshots, placeholder icon and feature graphic |
| 1e33fb8, d29d94f | `scripts/play-readiness.sh` (replaces an untracked draft of the same name from an earlier session) |

No behaviour that protects privacy was changed. Web tools are still off by default, approval is still required for web calls, URL grounding, robots.txt and the SSRF guard are untouched.

A lint suggestion to rename `mipmap-anydpi-v26` to `mipmap-anydpi` was tried and **reverted**: `processLiveReleaseResources` fails with "resource mipmap/ic_launcher_01 not found".

## 2. READY list, with command and real result

Script command (JDK 21, bundletool 1.18.3 jar downloaded from its GitHub release, sha256 `a099cfa1…8e29`):
`BUNDLETOOL=<jar> ./scripts/play-readiness.sh --no-build` after `--reproducible` and the unit and device runs below.

| # | Item | Result | Evidence |
|---|---|---|---|
| 1 | Release AAB, R8, bundletool validate, debug or test key only | **PASS** | `./gradlew :app:bundleLiveRelease` gives `app-live-release.aab`, 37,731,597 bytes. `bundletool validate` exit 0. Contains `libaura_web.so` and `libmarauders_ffi.so`. Unsigned (no key exists here). Two clean builds of the same commit have identical contents for every entry (`--reproducible`); the whole file is not byte-identical because it stamps the git revision. |
| 2 | targetSdk and compileSdk meet Play | **PASS** | targetSdk 37, compileSdk 37, minSdk 33. Play requires API 36 or higher for new apps and updates from 2026-08-31 ([source](https://support.google.com/googleplay/android-developer/answer/11926878), read 2026-12-29). That page also mentions an extension to 2026-11-01, already past; confirm in Play Console. |
| 3 | versionCode above the last published | **PASS** | 17 is above 16 (v2.1.0 on GitHub). Nothing has been published to Play. Not tagged or released. |
| 4 | Unit tests: core, live, demo, desktop | **PASS** | core 180, live 43, demo 41, desktop 17, 0 failures (`:core:test :app:testLiveDebugUnitTest :app:testDemoDebugUnitTest :desktop:test`). |
| 4 | Instrumented tests, live and demo, arm64 emulator | **PASS with caveats** | Final runs: demo 13 tests 0 failures; live 42 tests 0 failures, 3 skipped (two embedding tests and the real-model test, which need files pushed). Caveats below. |
| 5 | Manifest and data consistency | **PASS** | Each of the 9 permissions is used in code and explained in `PRIVACY.md` (script). No SMS, call log, accessibility, location, camera, all-files or overlay permission. `allowBackup="false"`, extraction rules exclude every domain for backup and device transfer, no cleartext traffic, no `http://` addresses in code. Exported components: the 15 launcher aliases and the AndroidX profile receiver. Service is `dataSync`, handles `onTimeout`; nothing uses `specialUse`. |
| 5 | Permissions requested only when the feature is on | **PASS (emulator)** | Calendar and contacts showed the Android permission dialog only when their switch was turned on (section 3, item 10). Microphone: asked on tapping the mic (code at `MainActivity.kt`). Notifications: asked before a download (code). `SET_ALARM` is a normal permission granted at install, used only after the alarm switch is on (stated in the manifest comment). |
| 6 | Privacy policy matches code | **PASS (script + read)** | Names the only download host in the catalogs (huggingface.co), the user-set search address and the pages the user approves, no accounts, report action; README links it. |
| 7 | Listing text within limits | **PASS** | title 4 of 30, short description 57 of 80 (was 58 in the old draft), full description 1,424 of 4,000. Counted in the files. The 4,000 figure is from the brief; the Play help page I read does not state it. |
| 8 | Store assets | **PASS for screenshots, BLOCKED for icon and graphic** | 5 PNG screenshots, 1080x2160 RGB, ratio 2.00. Icon 512x512 RGBA, feature graphic 1024x500 RGB, both placeholders. |
| 9 | Lint: 0 errors | **PASS** | `:app:lintLiveRelease`: 0 errors, 15 warnings. Left alone: UseKtx 7 (style), UsableSpace 3 (storage API advice), NewerVersionAvailable 2 (dependency bumps), ChromeOsAbiSupport 2 (arm64 only on purpose), ObsoleteSdkInt 1 (the folder rename that breaks the build). |
| 10 | Smoke test on the emulator | **PASS, partly** | See section 3. |
| 11 | Performance, emulator | **recorded** | Section 4. |
| 12 | Policy self-check | **recorded** | Section 5. |

### Caveats on the instrumented tests (not hidden)
- **The demo UI suite is flaky on this emulator.** `MockupFlowTest` tests time out waiting for the scripted reply. Over 12 full demo runs in this session, 6 passed and 6 failed; a different test failed each time (`stopEndsAReply`, `aChatIsDeletedOnlyAfterConfirming`, `aChatCanBeRenamedAndFound`). `stopEndsAReply` passed 4 of 4 times when run alone. I did not find the cause and did not change the tests. The final run, the one the script reads, passed 13 of 13.
- **`VoiceDeviceTest` was excluded from the final live runs** (`-Pandroid.testInstrumentationRunnerArguments.notClass=com.aura.app.VoiceDeviceTest`). It downloads three voice models from huggingface.co, which the brief forbids in tests. I only found that out after it had already run in three earlier live runs, so those runs did contact the public internet. In one of them `speakThenListenAgain` failed with "bytes sent while speaking and listening expected 0 but was 40". That test measures traffic for the app's user id after the downloads end; 40 stray bytes right after a download is probably a socket closing, but I have not shown that. This test should not be in the default suite.
- Live results: the full live suite (44 tests including voice) ran three times: passed twice, failed once (the 40-byte case). Without the voice test it passed 42 of 42 in all three runs.

## 3. Smoke test on the emulator (item 10)

Build: `assembleLiveRelease`, aligned with `zipalign -P 16`, signed with the Android debug key for this test only, installed over adb, uninstalled afterwards. Version reported by the device: versionCode 17, versionName 2.1.1.

- Launch: no crash. `logcat` has 0 matches for `FATAL EXCEPTION` or `UnsatisfiedLink`. First screen: "Pick a model first".
- Settings switches after a fresh install: calendar, contacts, alarms and timers, notes, web search, "Speak replies" and "Use GPU" all **off**. **"Name chats for me" is on by default** (it asks the on-device model for a short chat title; no network). This differs from "every switch off"; it is existing behaviour and I did not change it. Decide whether it should default to off.
- Each tool group (notes, alarms, calendar, contacts, web) turned on and then off once; state read back with uiautomator each time. Calendar and contacts showed the Android permission dialog on the way on; I tapped Allow. Everything ended off.
- **Web tools use only the configured endpoint: not verified by fixture.** The brief asked for a fixture server at 10.0.2.2. That cannot work by design: addresses must be https, and the native guard refuses private addresses such as 10.0.2.2. What was checked instead: `WebNativeDeviceTest` (4 tests, in the live suite above) runs the real native library on the emulator and shows it refuses 10.0.0.1, 192.168.1.1, 172.16.0.1, 169.254.169.254 and 0.0.0.0; `WebToolsTest` (22) and `MaraudersWebSourceTest` (10) cover the configured-address and grounding rules in unit tests. No web request was made to the public internet.
- Real model, live debug build of the same code, Gemma 4 E2B pushed into the app's private folder, removed afterwards: a chat reply, then with the notes switch on the model proposed "Create a note, Title: Groceries, Text: milk and eggs", the approval card appeared, I tapped Allow, and the app showed "Note saved as id=1". Nothing ran before the approval. The note and app were removed with the uninstall.
- Logcat from that session (23,125 lines) contains none of the typed text, the reply text or the note text (0 matches for "Groceries", "milk and eggs", "Running an assistant"). App-process lines are library tensor metadata and warnings only.

## 4. Performance (emulator, CPU only, not a phone)

| Measure | Result | How |
|---|---|---|
| Cold start, release build | 1.1, 1.3, 0.9, 1.6, 1.1, 1.4 s (steady runs); first launches after idle: 4.9, 1.5, 1.1, 3.6, then 23.7 and 5.3 s; one launch never reported a time | `am start -W` TotalTime after `force-stop` |
| Model load, Gemma 4 E2B | 12.7 s | `ModelToolCallTest`, `load ms` |
| First turn until the model returned a tool call | 11.2 s | same test, `first turn ms`. This is time to a finished tool call, not time to first token. |
| Answer after the tool result | about 6.3 s | log timestamps |
| Time to first token | **not measured** | no probe for it |
| Whole first reply in the app (load plus a one-sentence answer) | about 22 s | polling the screen |

These say nothing about any phone. The first-token goal (under 3 s) is unmeasured.

## 5. Play policy self-check

| Question | Answer | Source / basis |
|---|---|---|
| No accessibility-service use | **yes** | No `AccessibilityService` in manifest or code (script). Policy: autonomous use is prohibited and assistants are not accessibility tools: [answer 10964491](https://support.google.com/googleplay/android-developer/answer/10964491) |
| No SMS or call-log permissions | **yes** | Not in the merged manifest (script). [answer 9047303](https://support.google.com/googleplay/android-developer/answer/9047303) |
| No sensitive data sent without disclosure | **yes in code, check in the form** | Chats, notes, contacts and calendar data are not sent anywhere. Data only processed on the device does not need to be declared, and even then a privacy policy link is required ([answer 10787469](https://support.google.com/googleplay/android-developer/answer/10787469)). **Check:** how to answer for the Hugging Face download (IP address visible to a third party) and the optional user-set search address. Drafts are in the maintainer's ignored notes. |
| No misleading claims | **yes, check by owner** | The listing says what the app does and that it can be wrong; it does not say it replaces Gemini or Siri, and does not say "fully offline". Final wording is the owner's call. |
| Account deletion path | **not applicable** | AURA has no accounts or sign-in ([answer 13327111](https://support.google.com/googleplay/android-developer/answer/13327111) applies to apps that let users create an account). `PRIVACY.md` says so. |
| Content rating inputs | **check** | The questionnaire page does not mention AI chat ([answer 9859655](https://support.google.com/googleplay/android-developer/answer/9859655)); the AI policy does ([14094294](https://support.google.com/googleplay/android-developer/answer/14094294)). Inputs for the owner: generative text chatbot, no user-to-user content, no ads, no purchases, no location, no children. |
| AI-generated content: in-app reporting | **check, likely gap** | See Risks above. |
| Graphic limits | **yes** | [answer 9866151](https://support.google.com/googleplay/answer/9866151): icon 32-bit PNG 512x512 up to 1,024 KB; feature graphic 1024x500 no alpha; 2 to 8 phone screenshots, each side 320 to 3,840 px, up to 8 MB, longest side at most 2.3 times the shortest. Ours are exactly 2:1. |

## 6. Gaps and follow-ups
- The demo UI test flake and `VoiceDeviceTest` (network, 40-byte measurement) need fixing or moving out of the default suite.
- Decide the default for "Name chats for me".
- Consider user-initiated data transfer jobs for model downloads, and prepare the dataSync video.
- A different in-app report route if Google does not accept the share-sheet note.
- Time to first token on an emulator and, later, on a phone. The 3 s goal is untested.
- The listing screenshots come from the live flavor's debug build (same code as release; the release build cannot be given a model without a debuggable app). Replace them with phone screenshots when a phone is available.
- Remove nothing from this branch without the owner; `main` is untouched and nothing was tagged, released or uploaded.

## 7. Housekeeping
Emulator stopped, test app and test package uninstalled, the 2.6 GB model removed from the device (it stays in the owner's local cache), the debug-signed release APK was only in a scratch folder and never committed. No key, password or token was created, printed or committed. `~/.aura-signing` was not touched.

---

# Rerun on current main (2027-01-01)

**Verdict: still NOT READY.** Blockers are unchanged (placeholder icon and feature graphic, no upload key, Play Console items, public repository, real-phone test) plus one open test problem: the demo UI suite on the emulator still fails intermittently. Branch `play-store-prep`, draft PR into `main`, not merged.

## Rebase
`play-store-prep` held 8 commits. All of them were already on `main` (PR 21 was a squash merge, b2eb1da), and the branch's files were identical to b2eb1da apart from what PR 22 added afterwards. Rebasing replayed commits whose changes were already there and conflicted in `PRIVACY.md`, `SECURITY.md`, `TESTING.md`; I kept `main`'s text (it is the same content plus the desktop update text) and skipped the already-applied commits. The branch therefore equals `main` (f8cfbdd) plus this run's commits. **The remote `play-store-prep` is rewritten (force-with-lease), as the brief allows after a rebase.** Nothing else was force-pushed.

## Goal 1: remove unused update settings fields from Android: NEEDS USER DECISION, nothing changed
The two fields (`checkUpdates`, `lastUpdateCheck`) are read or written in exactly these places: `shared/.../AppStore.kt` (the fields), `app/src/live/.../Persisted.kt` (load and save), `app/src/main/.../SettingsScreen.kt` (footer text) and `AppNav.kt` (the `updates` slot). `desktop/build.gradle.kts` copies `Persisted.kt` (line 35) and the phone screens (line 18) into the desktop app, so these are **the same files the desktop uses**, not Android-only code. Taking the fields out of `Persisted.kt` would stop the desktop from saving the "Check for updates" switch; taking them out of the screens would break the desktop Settings. There is no Android-only read or write to remove. Options for the owner: (a) leave as is (two unused values saved in the Android settings file, about 40 bytes), (b) split `Persisted.kt` into a shared part and an Android part so Android never writes them. (b) is a refactor and I did not start it.

## Baseline and checks (this run)
| Check | Command | Result |
|---|---|---|
| Unit tests | `./gradlew -q :core:test :app:testLiveDebugUnitTest :app:testDemoDebugUnitTest :desktop:test --no-build-cache` | core 216, live 43, demo 41, desktop 59 (5 opt-in skipped); 0 failures |
| Device, live | `:app:connectedLiveDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.notClass=com.aura.app.VoiceDeviceTest` on `Minimum_API_33` (arm64, API 33) | 42 tests, 0 failures, 3 skipped (model-dependent tests) |
| Device, demo | `:app:connectedDemoDebugAndroidTest`, 3 full runs in this session | **13 tests, 1 to 2 failures each run, different tests**: `stopEndsAReply` (no `stop_button` within 5 s), `aChatIsDeletedOnlyAfterConfirming` (ActivityScenario never reached DESTROYED at teardown). `stopEndsAReply` alone: 2 of 3 runs passed. Not fixed: no timeout or assertion was changed to make it pass; likely cause for the first is a race against the canned reply finishing, for the second emulator lifecycle timing. **FAIL, open** |
| Readiness script | `BUNDLETOOL=<bundletool-all-1.18.3.jar> AURA_DESKTOP_JDK=<JDK 25> ./scripts/play-readiness.sh` | every line PASS except: `device demo` FAIL (above) and the placeholder art BLOCKED. Exit 1 |
| Release bundle | script | `bundleLiveRelease` builds with R8, `bundletool validate` passes, unsigned here, no key files tracked |
| SDK levels | script, plus Google's page | targetSdk 37, compileSdk 37, minSdk 33. Google Play requires new apps and updates to target API 36 or higher since 2026-08-31 and API 37 from August 2027: https://support.google.com/googleplay/android-developer/answer/11926878 (searched 2027-01-01) |
| Version | script | versionCode 17 (2.1.1) is above Play's 0 and GitHub's 16. Not bumped again: nothing was published since |
| Manifest and data | script | all 9 permissions used and explained; no SMS, call log, accessibility, location, camera, overlay; `allowBackup=false`; extraction rules; no cleartext; only launcher aliases and the AndroidX profile receiver exported |
| Privacy policy | script | passes after the change below |
| Listing text | script | title 4 of 30, short 57 of 80, full 1424 of 4000 characters |
| Assets | script | 5 phone screenshots (1080x2160), 512 icon, 1024x500 graphic pass format rules; icon and graphic are labelled placeholders: **BLOCKED** (logo decision) |
| Lint | script | 0 errors, 15 warnings (not touched) |
| Smoke, release build | `bundletool build-apks --mode=universal` signed with a throwaway key (deleted), installed on the emulator | installed as versionCode 17, versionName 2.1.1, targetSdk 37; five launches, 0 lines matching `FATAL EXCEPTION` or `UnsatisfiedLink`; uninstalled. **Not re-checked this run:** the Settings switch walk and the cold-start numbers (the launch-time probe returned nothing), so those rest on the earlier run above |
| Performance | not re-measured | earlier numbers above still stand, all "emulator, CPU only" |
| Policy self-check | not repeated | section 5 above stands; the AI-generated-content in-app report question is still **check** |

## Script changes (causes fixed, not checks weakened)
1. `scripts/play-readiness.sh` reported "unit desktop: 5 failures" when run without `AURA_DESKTOP_JDK`: the desktop tests then fail with `UnsupportedClassVersionError` (JDK 21 against class version 69). Cause: the script did not say it needs that variable. The header now names it. With it set, the desktop tests pass 59/0.
2. "PRIVACY.md makes no absolute offline claim" failed on the desktop sentence "A user who leaves 'Check for updates' off ... sees no network call from it". That sentence names its condition, and it is true (tested). The script now judges line by line and exempts a line that states its condition ("off by default", "except", "only if", "unless"). The check still flags a bare "no network" or "100% offline" line.

## Also seen
A second emulator (`Medium_Phone_API_36`) was running that I did not start. I did not touch it and pinned my adb commands to `emulator-5554`. I started `Minimum_API_33` and stopped it at the end.

## Needs the owner
Goal 1 option (a) or (b); the flaky demo UI tests (fix the two tests' timing or move them out of the default suite); the logo and art; the upload key (`scripts/make-upload-key.sh`); Play Console account, declarations and the closed test; a public repository; any real-phone and real-model web test; merging and the release tag.

