# AURA

**Your intelligence. Your device. Your rules.**

A local-first personal AI agent for Android. A Gemma 4 model runs on the phone, proposes actions, and AURA runs them only within the permissions you set. No backend, no analytics.

> **Status: developer preview.** Tested on an Android emulator only, never on a physical phone. See [release readiness](docs/RELEASE_READINESS.md).

| Approval before a change | Delete names its target | Execution history |
|---|---|---|
| <img src="docs/screenshots/live-approval.png" width="240" alt="Approval card for a new calendar event"> | <img src="docs/screenshots/live-delete-approval.png" width="240" alt="Approval card naming the note to be deleted"> | <img src="docs/screenshots/live-history.png" width="240" alt="Execution history"> |

## What it does
- **On-device model** (Gemma 4 E2B or E4B, via LiteRT-LM), downloaded in the app and hash-checked.
- **Phone tools:** calendar, contacts, notes, files in folders you share, dialer and message drafts.
- **Search by meaning** over notes, saved facts and shared text files (optional EmbeddingGemma model).
- **Saved chat and notes screen:** history survives a restart and can be cleared.
- **Control:** per-tool policy, approval cards, pause and stop, execution history.
- **Safety:** sending and deleting always need approval; retrieved text is treated as data; invented phone numbers and ids are rejected. Limits are in [SECURITY.md](SECURITY.md) and the [security review](docs/SECURITY_REVIEW.md).

The only network use is downloading models from Hugging Face. Calls and messages open in your own apps, where you press call or send.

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
| `demo` | Scripted mockup. No permissions, no network |
| `live` | Real model and real phone tools |

**Live build:** needs 8 GB RAM and 4 GB free. In the app: Models, download Gemma 4 E2B (2.6 GB; EmbeddingGemma, 0.5 GB, is optional). Then Settings, Tool permissions, "Allow calendar and contacts in Android".

## Test
```sh
./gradlew :core:test :app:testDemoDebugUnitTest
./gradlew :app:connectedDemoDebugAndroidTest   # needs a device
```
More in [TESTING.md](TESTING.md). Do not run `connectedLiveDebugAndroidTest` on a device whose live app data you want: it uninstalls the app.

## Layout
`core/` portable agent runtime, policy, tool catalogue, model store and search index. `app/src/main` UI, model adapter, native tools. `app/src/demo` and `app/src/live` wiring per variant.

## Documentation
[Product](PROJECT.md) · [Architecture](ARCHITECTURE.md) · [Design](DESIGN.md) · [Security](SECURITY.md) · [Testing](TESTING.md) · [Decisions](TECHNICAL_DECISIONS.md) · [Tasks](TASKS.md) · [Research](docs/RESEARCH.md) · [Release readiness](docs/RELEASE_READINESS.md) · [Security review](docs/SECURITY_REVIEW.md)
