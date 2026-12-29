# AURA

**Your intelligence. Your device. Your rules.**

A personal AI agent that runs fully on your mobile device. The model, your chats, your notes and the search over them all stay on the phone: no account, no backend, no analytics. Built for Android and iOS, with a desktop app for Windows, macOS and Linux.

This is a local alternative to cloud assistants. V1 is a local chatbot, V2 automates the built-in apps (notes, calendar, clock, contacts, calls, messages) and V3 will reach third-party apps (see [PROJECT.md](PROJECT.md)). The end goal is an assistant that needs no cloud at all.

> **Status: developer preview.** Android (13 or newer) is tested mainly on an emulator; recent builds were not re-checked on a physical phone. iOS (17 or newer) is a SwiftUI port, tested on a simulator, with chat and models only (no tools yet). Not signed for release. See [release readiness](docs/RELEASE_READINESS.md).

| Chat | Dark theme | Saved chats |
|---|---|---|
| <img src="docs/screenshots/chat-light.png" width="240" alt="A reply formatted as a list"> | <img src="docs/screenshots/chat-dark.png" width="240" alt="The same chat in the dark theme"> | <img src="docs/screenshots/chats-dark.png" width="240" alt="List of saved chats"> |

## What it does
- **Fully local.** Models run on the device through LiteRT-LM: Gemma 4 E2B and E4B, Qwen (2.5 1.5B, 3 0.6B, 3.5 2B), DeepSeek R1 1.5B, Phi-4 mini, SmolLM (2 360M, 3 3B), Granite 4.0 1B. Downloaded in the app and hash-checked; after that chat works offline.
- **Your models, your memory budget.** Download as many as you like, load one at a time, unload to free memory, switch in the middle of a chat. Or import your own `.litertlm` file (not verified or tested).
- **Chats:** several, saved on the device, searchable. Long chats keep working: the model writes short notes about the part that no longer fits.
- **Replies:** streamed, with headings, lists and code blocks. Stop, copy, regenerate, edit and resend, read aloud, share.
- **Voice (Android):** speech to text (Moonshine, Whisper) and text to speech (Kokoro) run on the device through sherpa-onnx, built from source with telemetry removed. Models are downloaded once from Models > Voice and checked against pinned hashes. Without them AURA uses the phone's own offline recogniser and voice. With both installed, a conversation button lets you talk hands-free: listen, answer, speak, listen again, with a visible Stop and automatic end on silence. See `docs/VOICE_SECURITY_AUDIT.md`.
- **Memory:** facts you ask AURA to keep, saved only after you approve them, with a screen to review and delete (Android).
- **Search by meaning (Android and desktop):** an optional on-device embedding model and [Charms](https://github.com/DonyNurArifR/charms), an embedded vector database (a plain file on the desktop), search your notes and saved facts without leaving the device. See [docs/VECTOR_STORE.md](docs/VECTOR_STORE.md).
- **Tools with approval (Android):** notes, calendar, alarms and timers, contacts, calls and messages. Each group is off until you turn it on in Settings, and Settings > Permissions sets what each tool may do. Reading is allowed; changing or deleting asks first ("AURA wants to ...", Allow / Don't allow); calls and messages are handed to the phone app and never sent silently. Notes are kept on the device and listed under Menu > Notes (shown once notes are on or exist), where you can delete them yourself.
- **Desktop (Windows, macOS, Linux):** the same chat, models, memory and notes in a window, all on the computer. Chat, models, memory and notes first; phone apps and voice are not in it yet. See [docs/DESKTOP.md](docs/DESKTOP.md).
- **Light and dark** themes that follow the device.

The only network use is downloading models from Hugging Face. Nothing about your chats, notes or searches leaves the device.

## Run it
Needs Android Studio (for its JDK) and Android SDK platform 37.2. Android 13 or newer.

```sh
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties
./gradlew :app:installDemoDebug     # or :app:installLiveDebug
```
Or open the folder in Android Studio, pick the build variant and press Run.

| Variant | What it is |
|---|---|
| `demo` | Scripted replies. No permissions, no network |
| `live` | Real model |

**Live build:** needs 8 GB RAM and about 6 GB free (a model plus the engine's cache of similar size). In the app: Choose a model, then Get (Gemma 4 E2B, 2.6 GB).

## Test
```sh
./gradlew :core:test :app:testDemoDebugUnitTest
./gradlew :app:connectedDemoDebugAndroidTest   # needs a device
```
More in [TESTING.md](TESTING.md). Do not run `connectedLiveDebugAndroidTest` on a device whose chats or models you want: it uninstalls the app.

## Screen sizes
Phones, foldables (folded and unfolded), tablets, iPad, landscape and resized windows: content stays in a centred column up to 720 dp wide. Android handles rotation, folding and window resizing without restarting the activity.

## iOS
A SwiftUI app lives in `ios/`: chat, models, saved chats, compaction and unload, as on Android. It has no tool runner yet, so no notes, calendar or memory tools. See [ios/README.md](ios/README.md) for what was and was not verified.

## Layout
`core/` chat and agent runtime, Markdown, model store, tool catalogue, search index (pure Kotlin). `app/` the Android app: `src/main` UI, chat storage, model adapter, tool code; `src/demo` and `src/live` wiring per variant. `ios/` the iOS app and its Swift package.

## Documentation
[Product](PROJECT.md) · [Architecture](ARCHITECTURE.md) · [Design](DESIGN.md) · [Security](SECURITY.md) · [Privacy](PRIVACY.md) · [Testing](TESTING.md) · [Decisions](TECHNICAL_DECISIONS.md) · [Tasks](TASKS.md) · [Research](docs/RESEARCH.md) · [Release readiness](docs/RELEASE_READINESS.md) · [Security review](docs/SECURITY_REVIEW.md)
