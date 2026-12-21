# AURA

**Your intelligence. Your device. Your rules.**

A private chatbot for Android. An open model runs on the phone. No account, no backend, no analytics.

This is V1 of a local alternative to cloud assistants: V2 will automate built-in apps and V3 third-party apps (see [PROJECT.md](PROJECT.md)).

> **Status: V1, developer preview.** Tested on an Android emulator only, never on a physical phone, and not signed for release. See [release readiness](docs/RELEASE_READINESS.md).

| Chat | Dark theme | Saved chats |
|---|---|---|
| <img src="docs/screenshots/chat-light.png" width="240" alt="A reply formatted as a list"> | <img src="docs/screenshots/chat-dark.png" width="240" alt="The same chat in the dark theme"> | <img src="docs/screenshots/chats-dark.png" width="240" alt="List of saved chats"> |

## What it does
- **On-device models** via LiteRT-LM: Gemma 4 E2B and E4B, Qwen (2.5 1.5B, 3 0.6B, 3.5 2B), DeepSeek R1 1.5B, Phi-4 mini, SmolLM (2 360M, 3 3B), Granite 4.0 1B. Downloaded in the app and hash-checked; chat works offline afterwards.
- **Your own model:** import any `.litertlm` file from the phone. It is not verified or tested.
- **Chats:** several, saved on the phone. A reopened chat keeps its recent context.
- **Replies:** streamed, with headings, lists and code blocks. Stop, copy and regenerate.
- **Voice:** on-device speech input and offline spoken replies, where the phone has them.
- **Light and dark** themes that follow the phone.

The only network use is downloading models from Hugging Face. V1 asks for no access to your calendar, contacts or files. The code for phone tools is in the repository and is not switched on.

## Run it
Needs Android Studio (for its JDK) and Android SDK platform 37.2. Android 12 or newer.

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

## V2 so far (Android)
Turn on Settings > "Let AURA use your notes" and AURA can search, create, change and delete your notes with a tool call. Searching is automatic; creating, changing and deleting each show an approval card ("AURA wants to ...", Allow / Don't allow). Notes are kept on the phone and listed under Menu > Notes, where you can delete them yourself. Everything else stays chat-only.

## Screen sizes
Phones, foldables (folded and unfolded), tablets, iPad, landscape and resized windows: content stays in a centred column up to 720 dp wide. Android handles rotation, folding and window resizing without restarting the activity.

## iOS
A SwiftUI port of V1 lives in `ios/` (simulator-tested only; see [ios/README.md](ios/README.md)).

## Layout
`core/` chat and agent runtime, Markdown, model store, tool catalogue. `app/src/main` UI, chat storage, model adapter, tool code. `app/src/demo` and `app/src/live` wiring per variant.

## Documentation
[Product](PROJECT.md) · [Architecture](ARCHITECTURE.md) · [Design](DESIGN.md) · [Security](SECURITY.md) · [Testing](TESTING.md) · [Decisions](TECHNICAL_DECISIONS.md) · [Tasks](TASKS.md) · [Research](docs/RESEARCH.md) · [Release readiness](docs/RELEASE_READINESS.md) · [Security review](docs/SECURITY_REVIEW.md)
