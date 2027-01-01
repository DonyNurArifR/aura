# Demo "Process crashed" hunt and VoiceDeviceTest scope (PR #24)

Verdict: **PARTIAL.** `VoiceDeviceTest` is out of the default suite. The two "Process crashed" results could **not** be reproduced or explained, so I am not calling the crash fixed.

## Crash hunt

Emulator: `Minimum_API_33` (arm64, API 33), started by me, stopped by me at the end. Run script keeps, on every run, the full logcat, the crash buffer and the Gradle tail.

| Set | Conditions | Result |
|---|---|---|
| Baseline | fresh emulator boot | 1 run, 13/13 pass |
| Hunt | normal host load | 10 runs, 13/13 pass each, crash buffer empty every run |
| Load | 8 busy CPU loops, host load average 15–25 (like the earlier crashes) | 3 runs, 13/13 pass each, crash buffer empty |

- Checked every saved logcat for `FATAL EXCEPTION`, `Fatal signal`, `am_crash`, and "Process … has died". The only hits were unrelated system processes (`com.google.android.apps.maps`, `com.android.localtransport`). No AURA process died.
- The original two crashes happened in the first two full runs after the Markdown `remember` / `animationsDisabled` change, and their logs were not kept. 14 later runs with full capture did not crash.
- Cause: **unknown.** Most likely an emulator or instrumentation-process death during the install of a changed build under heavy host load, but I did not show that, so it stays a hypothesis.
- No code change was made for the crash. Nothing was caught or hidden.
- Unstick rounds used: 0 of 3 (the crash did not recur, so there was nothing to hand to a brainstorm agent). Hypothesis tried: host load. Not reproduced.
- Still open: if it returns, the script now keeps the evidence (`full-logcat`, `crash-buf`, `gradle-tail` per run).

## VoiceDeviceTest

- `app/build.gradle.kts` (`defaultConfig`): the default sets the instrumentation argument `notClass=com.aura.app.VoiceDeviceTest`. With `-PvoiceNetworkTest` it sets `class=com.aura.app.VoiceDeviceTest` instead.
- The test file and its logic are unchanged. Nothing was deleted, skipped, `@Ignore`d, or given a longer timeout.
- Default: `./gradlew :app:connectedLiveDebugAndroidTest` → 42 tests, 0 failures, 3 skipped, and `VoiceDeviceTest` is absent from the result file.
- On request: `./gradlew :app:connectedLiveDebugAndroidTest -PvoiceNetworkTest` → 2 tests (`speakThenListenAgain`, `nothingIsHeardInSilenceOrEmptyInput`), 0 failures. This downloads three models from huggingface.co. The test removes them afterwards.
- Documented in `TESTING.md`.

## Regression (after the change)

| Suite | Result |
|---|---|
| Unit: core | 216, 0 failures |
| Unit: app live / demo | 43 / 41, 0 failures |
| Unit: desktop | 59, 0 failures, 5 opt-in skipped |
| Demo device | 13/13, 14 consecutive runs |
| Live device (default) | 42, 0 failures, 3 skipped |
