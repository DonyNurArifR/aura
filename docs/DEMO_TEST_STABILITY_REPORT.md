# Demo device tests: stability report

2027-01-01. Branch `play-store-prep` (head of draft PR 24). Emulator `Minimum_API_33` (arm64, API 33, software GPU), started by this run and stopped at the end (adb serial `emulator-5554`). A second emulator, `Medium_Phone_API_36`, was running when I started; I did not start it and did not touch it (it was gone later). The Mac was busy throughout (load average 12 to 15).

## Verdict: FIXED
The definition of done was met: the full demo suite (13 tests) passed 5 times in a row (plus 3 more passes before them), `stopEndsAReply` and `aChatIsDeletedOnlyAfterConfirming` each passed 5 isolated runs, and the live device tests and unit tests still pass. One thing is **not explained**: see "Not explained".

## Baseline (before any change)
| Run | Result |
|---|---|
| Full demo run 1, 2, 3 | pass, pass, **fail**: `aChatIsDeletedOnlyAfterConfirming` with `NullPointerException: Cannot run onActivity since Activity has been destroyed already` at `MockupFlowTest.kt:28` (`@Before`) |
| Earlier in the session (before this run) | `stopEndsAReply` failed with `ComposeTimeoutException ... stop_button ... after 5000 ms`; `aChatIsDeletedOnlyAfterConfirming` once with `Activity never becomes requested state DESTROYED (last lifecycle transition = PAUSED)` |
| Unit tests | core 216, live 43, demo 41, desktop 59 (5 opt-in skipped), 0 failures |

## Causes and changes
1. **`@Before` read `ui.activity`** (both `MockupFlowTest` and `ConversationUiTest`). Resetting the chats needs the Application, not the activity; on a busy emulator the activity can already be recreated and the read throws. Now uses `ApplicationProvider.getApplicationContext<AuraApp>()`. (Test change.)
2. **The test helper clicked Send while the button was disabled.** `canSend = ready && input.isNotBlank()`; the chat is not "ready" for a moment after start, a click on a disabled button does nothing, and the test then waited for a reply that was never asked for. Evidence: the semantics tree at failure showed the typed text still in the input and the empty-chat screen. `send()` now waits for `send_button` to exist **and be enabled** (a condition, not a longer sleep). Measured: the button became enabled after 476, 540, 1143 and 1430 ms in the runs I logged. `MockupFlowTest.awaitChatScreen()` also waits for the chat input to exist (Compose otherwise fails at once with "No compose hierarchies found"). (Test change.)
3. **`stopEndsAReply` depended on the emulator's speed.** While the reply streamed (a 6 character chunk every 120 ms), every Compose test call waited for the main thread to go idle: in a timed run `waitUntilAtLeastOneExists(stop_button)` took 27.7 s (its own timeout is 5 s; the idle wait comes first) and the stop click took 20.3 s, against a reply that lasted 2.6 s and later 60 s. In full runs it failed 3 of 3 (the reply was over before the test acted). Changes:
   - **App (demo build only), `ScriptedChat`:** a request containing "long story" now continues after the normal scripted reply with 90 sentences, one every 2 seconds, so the screen is idle between sentences and the reply is still running when the test presses Stop. This **changes demo behaviour**; the test name always said "a long story", and the old mock never gave one. Only the demo flavour contains `ScriptedChat`.
   - **App (shared code), `Markdown.kt`:** `parseMarkdown(text)` ran again on every recomposition; it is now `remember(text)`. This is a real cost fix (a streaming reply recomposes every few characters) and changes no output. Found by the brainstorm sub-agent (below).
4. **`testOptions { animationsDisabled = true }`** in `app/build.gradle.kts`: window, transition and animator scales are 0 while device tests run (the supported Compose and Espresso setting). It changes nothing in the app.
No test was deleted, skipped, ignored or moved, and no test timeout was lengthened (the only waits added are for conditions, listed above).

## Unstick round (1 of 3 used)
Stuck because `stopEndsAReply` still failed once in 5 isolated runs and a full run failed on another test (`aChatCanBeRenamedAndFound`: `ComposeNotIdleException: Idling resource timed out`) after fixes 1 to 3. Sub-agent (read-only) proposed: (1) cache the markdown parse plus condition waits; (2) `animationsDisabled` and a less loaded host; (3) larger demo chunks (weakens the demo, it said to try last). I took 1 (the parse cache; the waits were already conditions) and 2. Option 3 was not needed. Result: the runs below.

## Confirmation runs (each number is real; "pass" = 13 of 13 or 1 of 1)
| Set | Result |
|---|---|
| Full suite after fixes 1 to 3, before the unstick round | 4 pass, then 1 fail (`aChatCanBeRenamedAndFound`, `ComposeNotIdleException`) |
| `stopEndsAReply` alone, same code | 4 of 5 pass, then 8 of 8 in another batch |
| Full suite after the unstick round (`full2`) | run 1 and 2: **test run crashed** (see below); runs 3, 4, 5: pass |
| `stopEndsAReply` alone (`iso-stop2`) | pass x5 |
| `aChatIsDeletedOnlyAfterConfirming` alone (`iso-del2`) | pass x5 |
| Full suite again (`full3`) | pass x5 (runs 1 to 5) |
| Unit tests | core 216, live 43, demo 41, desktop 59 (5 opt-in skipped); 0 failures |
| Live device tests (`:app:connectedLiveDebugAndroidTest`, `VoiceDeviceTest` excluded: it downloads models from the public internet) | 42 tests, 0 failures, 3 skipped |

## Not explained
Two full runs (`full2` runs 1 and 2, the first two after the Markdown and `animationsDisabled` change) ended with "Test run failed to complete. Instrumentation run failed due to Process crashed." I did not capture the crash (logcat was not kept for those runs), the next 8 full runs did not crash, and I cannot tell whether the cause was the new build on a freshly installed app, the emulator, or the code change. Capture now exists in the run script, and no crash appeared in `full3`. Treat it as open until a later run shows it again or not.

## Other
- The emulator I started was stopped at the end.
- Left for the owner: whether the demo "long story" behaviour is acceptable; whether `VoiceDeviceTest` should leave the default suite (it contacts the public internet); the unexplained crash above.
