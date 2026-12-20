# AURA

**Your intelligence. Your device. Your rules.**

A local-first personal AI agent for Android. Current state: **runnable mockup**. Every model, tool and device operation is simulated; the app requests no permissions and no network.

## Run it
Needs Android Studio (for its JDK) and the Android SDK with platform 37.2.

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
# start an emulator (or plug in a phone), then:
./gradlew :app:installDebug
~/Library/Android/sdk/platform-tools/adb shell am start -n com.aura.app/.MainActivity
```
Or open the folder in Android Studio and press Run.

## Test
```sh
./gradlew :core:test :app:testDebugUnitTest      # JVM
./gradlew :app:connectedDebugAndroidTest         # needs a device; uninstalls the app afterwards
```

## Try
"Check my calendar tomorrow", "Schedule a meeting Friday at 3 PM" (approve or deny), "Ask Steven if he's free and book it", "Call my manager", "Find the report I downloaded" (failure path). Change a tool's policy in Settings, then ask again.

## Layout
`core/` portable agent contracts and policy. `app/` Android UI and the simulation (`app/.../mock`). Docs: `PROJECT.md`, `ARCHITECTURE.md`, `DESIGN.md`, `SECURITY.md`, `TESTING.md`, `TASKS.md`, `TECHNICAL_DECISIONS.md`, `docs/RESEARCH.md`. Screenshots: `docs/screenshots/`.
