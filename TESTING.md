# Testing

**V1:** `./gradlew :core:test :app:testDemoDebugUnitTest` then `:app:connectedDemoDebugAndroidTest :app:connectedLiveDebugAndroidTest`. Results and gaps: `docs/RELEASE_READINESS.md`. `VoiceDeviceTest` is not in that run: it downloads voice models from the public internet. Run it on request with `./gradlew :app:connectedLiveDebugAndroidTest -PvoiceNetworkTest` (that class only). Sections below about the mockup's scripted scenarios are historical.

| Layer | Where | Count (2026-12-20) |
|---|---|---|
| Policy, runtime, model store, time parsing | `core/src/test` | 53 pass |
| Simulated session | `app/src/test` | 9 pass |
| Mockup journeys | `app/src/androidTestDemo` | 5 pass on an Android 36.1 emulator |
| Real model tool call | `app/src/androidTest` | 1 pass with Gemma 4 E2B |
| Reply report note | `core/src/test/.../ReplyReportTest.kt` | 3 pass |
| Desktop update: rules, verification, plan | `core/src/test/.../UpdateFeedTest.kt`, `UpdateVerifyTest.kt` | 21 and 15 pass |
| Desktop update: engine, controller, network | `desktop/src/test/.../UpdateEngineTest.kt`, `HttpsNetworkTest.kt` | 24 and 6 pass (local server only) |
| Web tools, core | `core/src/test/.../WebToolsTest.kt` | 22 pass |
| Web tools, Android side | `app/src/test/.../MaraudersWebSourceTest.kt`, `RuntimePolicyTest.kt` | 10 and 9 pass |
| Web tools, native bridge | `scripts/test-web-bridge.sh` (builds the real library for this computer), `app/src/androidTestLive/.../WebNativeDeviceTest.kt` | host: passes; emulator: 4 pass |
| Native tools | `app/src/androidTestLive` | 28 pass, including the embedding test when `/data/local/tmp/aura/embed.litertlm` exists (uninstalls the live app and its data afterwards) |

Live-build manual checks: `docs/RELEASE_READINESS.md`.

## Mockup review (2026-12-20)
Checked from screenshots: navigation, approval, execution view, models, history, memory, settings, permissions. Found and fixed: title under the status bar, clipped policy chips, oversized status icon, stuck streaming message after Stop, sample answers not matching the request.

## Not covered in the mockup
- Dark theme and large font sizes not reviewed.
- "Show execution trace", "Memory enabled", temperature, step limit and GPU settings change stored values only.
- Journey 4 ends at the draft; it does not wait for Steven and then book.
- The mockup has no real model, tool, permission dialog or persistence.

The web tests send nothing to the public internet: addresses are refused by the library before a connection is made, and page text is a fixture. Nothing has fetched a real page or used a real search address.
