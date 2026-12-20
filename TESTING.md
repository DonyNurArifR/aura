# Testing

**V1:** `./gradlew :core:test :app:testDemoDebugUnitTest` then `:app:connectedDemoDebugAndroidTest :app:connectedLiveDebugAndroidTest`. Results and gaps: `docs/RELEASE_READINESS.md`. Sections below about the mockup's scripted scenarios are historical.

| Layer | Where | Count (2026-12-20) |
|---|---|---|
| Policy, runtime, model store, time parsing | `core/src/test` | 53 pass |
| Simulated session | `app/src/test` | 9 pass |
| Mockup journeys | `app/src/androidTestDemo` | 5 pass on an Android 36.1 emulator |
| Real model tool call | `app/src/androidTest` | 1 pass with Gemma 4 E2B |
| Native tools | `app/src/androidTestLive` | 28 pass, including the embedding test when `/data/local/tmp/aura/embed.litertlm` exists (uninstalls the live app and its data afterwards) |

Live-build manual checks: `docs/RELEASE_READINESS.md`.

## Mockup review (2026-12-20)
Checked from screenshots: navigation, approval, execution view, models, history, memory, settings, permissions. Found and fixed: title under the status bar, clipped policy chips, oversized status icon, stuck streaming message after Stop, sample answers not matching the request.

## Not covered in the mockup
- Dark theme and large font sizes not reviewed.
- "Show execution trace", "Memory enabled", temperature, step limit and GPU settings change stored values only.
- Journey 4 ends at the draft; it does not wait for Steven and then book.
- The mockup has no real model, tool, permission dialog or persistence.
