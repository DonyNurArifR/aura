# AURA for iOS (V1: local chatbot)

SwiftUI app with the same V1 behaviour as Android: chat with a model that runs on the phone, saved chats, a model list (10 models), import of your own `.litertlm` file, stop/regenerate/copy, on-device voice input and spoken replies. No account, no server, no analytics.

## Status — read this first
- **Simulator only.** This machine has no Apple signing identity, so nothing was built for or run on a real iPhone. Memory use, speed, the `increased-memory-limit` entitlement and background behaviour are unverified on hardware.
- Verified on the iOS 18.5 simulator: the app builds; the scripted demo mode launches and renders; the real engine loads Gemma 4 E2B and answers ("The capital of France is Paris."). The 15 `AuraCore` unit tests pass.
- Not verified: the XCUITest suite (`AuraUITests`). The test runner hung before connecting on both simulators tried (iOS 18.5 and 26.3), before any app code ran, so it is written but unproven. The Menu, Chats, Models and Settings screens render correctly in light and dark mode (screenshots via the Debug-only `-screen` launch option). Taps, file import, model removal while replying and voice were not exercised on iOS.
- Downloads use a foreground `URLSession`: they pause when the app is suspended and resume (HTTP Range) when you return. A background session is a later improvement.

## Screen sizes
iPhone and iPad (all orientations, Split View and Slide Over allowed). Content is centred in a column up to 720 pt wide. Checked on the iPad Air 13-inch simulator in portrait only; landscape and multitasking widths could not be driven from the command line and are unverified.

## Layout
| Path | What |
|---|---|
| `AuraCore/` | Swift package, no UI: catalogue, model store (size + SHA-256 check), import, Markdown parser, chat session, chat storage. Tested with `swift test`. |
| `Aura/` | SwiftUI app: views, `AppModel`, LiteRT-LM engine adapter (`Engine.swift`), downloader, voice. |
| `AuraUITests/` | Scripted-flow UI tests; a live-model test that only runs with `TEST_RUNNER_AURA_LIVE=1`. |
| `Aura.xcodeproj` | Hand-written project. Engine: Google's `LiteRT-LM` Swift package, pinned to 0.21.0 (same as Android). |

The model catalogue is generated from the Android one; a test fails if they differ.

## Build and run
Needs Xcode 26 and about 4 GB of disk for the package checkout (the LiteRT-LM repository is large; the first resolve is slow).

```sh
cd ios
(cd AuraCore && swift test)
GIT_LFS_SKIP_SMUDGE=1 xcodebuild -project Aura.xcodeproj -scheme Aura \
  -derivedDataPath build -destination 'platform=iOS Simulator,name=iPhone 16' build
```
Launch arguments: `-scripted` (canned replies, separate storage), `-reset` (wipe that storage), and in Debug builds `-ask "text"` (send one message 25 s after launch) and `-screen menu|chats|models|settings` (open that screen).

To run on a phone: open `Aura.xcodeproj`, choose your team under Signing, press Run.

## What V2 and V3 mean on iOS
iOS does not let one app drive another or read the screen. So: V2 can cover Calendar and Reminders (EventKit) and Contacts with permission prompts; alarms need AlarmKit (iOS 26); sending messages or calling needs the user to confirm in the system sheet. V3 (third-party apps) is realistically limited to App Intents and Shortcuts that other apps expose. The Android "control the screen" plan has no iOS equivalent.
