# AURA

**Your intelligence. Your device. Your rules.**

A local-first personal AI agent for Android. Two builds:

| Flavor | What it is |
|---|---|
| `demo` | The mockup. Scripted, no permissions, no network |
| `live` | Real on-device model (Gemma 4) and real phone tools. Developer build, see `docs/RELEASE_READINESS.md` |

## Run it
Needs Android Studio (for its JDK) and the Android SDK with platform 37.2.

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
./gradlew :app:installDemoDebug     # or :app:installLiveDebug
```
Or open the folder in Android Studio, pick the build variant and press Run.

**Live build:** needs a device or emulator with 8 GB RAM and 4 GB free. In the app: Models, Download Gemma 4 E2B (2.6 GB; EmbeddingGemma, 0.5 GB, is optional and adds search by meaning). Then Settings, Tool permissions, "Allow calendar and contacts in Android".

## Test
```sh
./gradlew :core:test :app:testDemoDebugUnitTest
./gradlew :app:connectedDemoDebugAndroidTest   # needs a device
```
The real-model test is skipped unless a model is on the device:
`adb push gemma-4-E2B-it.litertlm /data/local/tmp/aura/model.litertlm`

Do not run `connectedLiveDebugAndroidTest` on a device whose live app data you want: it uninstalls the app.

## Try (demo)
"Check my calendar tomorrow", "Schedule a meeting Friday at 3 PM" (approve or deny), "Ask Steven if he's free and book it", "Call my manager", "Find the report I downloaded" (failure path).

## Layout
`core/` portable runtime, policy, tool catalogue, model store. `app/src/main` UI, model adapter, native tools. `app/src/demo`, `app/src/live` wiring per flavor. Docs: `PROJECT.md`, `ARCHITECTURE.md`, `DESIGN.md`, `SECURITY.md`, `TESTING.md`, `TASKS.md`, `TECHNICAL_DECISIONS.md`, `docs/`.
