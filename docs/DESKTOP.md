# AURA for desktop (Windows, macOS, Linux)

The same chat, models, memory and notes as the phone, in a window. Everything runs on the computer: the model, your chats and
your notes. The only network use is downloading models from Hugging Face, checked against pinned hashes (the same code as the phone).

## What is the same, what is not

| | Desktop |
|---|---|
| Chat, saved chats, search, titles, regenerate, edit, copy | Same screens as the phone (they are compiled from the phone app's source, so there is one copy of each) |
| Models: download, import a `.litertlm` file, switch, unload | Same list and the same hash checks. The engine is LiteRT-LM's desktop library; the processor is used unless you turn on "Use GPU" |
| Memory and Personalize | Same |
| Notes tools with approval, and Settings > Permissions | Same notes tools; Permissions lists only the tools this build has (notes and memory) |
| Calendar, alarms, contacts, calls, messages | Not on desktop: they are phone apps |
| Voice (listening and speaking) | Not yet. It needs the sherpa-onnx and ONNX Runtime libraries built for each desktop system and audited like the phone's |
| Search by meaning (embedding model) | Yes, for notes and saved facts (not shared documents). Same EmbeddingGemma 2 model and score cut-off as the phone, run by the same engine. Vectors are kept in `index.txt` in the data folder: Charms has no JVM library yet, so the exact file store is used. Checked on macOS with the real model, also with the network blocked |
| Intel Macs | Not supported: the model engine ships no Intel Mac library |

## Where your data is
| System | Folder |
|---|---|
| macOS | `~/Library/Application Support/AURA` |
| Windows | `%APPDATA%\AURA` |
| Linux | `$XDG_DATA_HOME/aura`, or `~/.local/share/aura` |

It holds `state.json` (settings, permissions, memory), `chats.json`, `notes.json`, `models/` and `cache/`. Deleting the folder removes everything.
Only one copy of AURA can run at a time (a lock file stops a second one from writing the same files).

## Build it
The model engine's desktop library is built for **Java 25 or newer**, so AURA runs on it. Use a JDK of 25+ (Temurin is fine).

```sh
export AURA_DESKTOP_JDK=/path/to/jdk-25      # or just run Gradle on a JDK 25+
./gradlew :desktop:run                        # run it
./gradlew :desktop:test                       # unit tests
./gradlew :desktop:packageDmg                 # macOS, on a Mac
./gradlew :desktop:packageMsi                 # Windows, on Windows (needs WiX 3)
./gradlew :desktop:packageDeb                 # Linux, on Linux
./gradlew :desktop:run -PauraData=/some/folder      # use another data folder
./gradlew :desktop:test -Pintegration=/some/folder  # also downloads SmolLM2 360M there and chats with it
```
`-PdesktopOnly` leaves out the Android app, so no Android SDK is needed. An installer can only be built on its own system.
`desktop/ci/desktop-installers.yml` builds all three on GitHub and attaches them to a release; copy it to `.github/workflows/` to turn it on.

## What was checked
- macOS (Apple silicon): unit tests; a real model (SmolLM2 360M) downloaded, hash-checked, loaded and answered through the app's own runtime; the window opened with the chat list and a saved chat; the packaged `.dmg` app started.
- Windows and Linux: the code is the same and the engine library includes both, but **no installer has been built or run yet**.
- Engine library audit (macOS arm64 only, 2026-12-25): `liblitertlm_jni.so` from `litertlm-jvm` 0.21.0 (sha256 `bfe15092…f092`) links only Apple system frameworks (Metal, CoreFoundation, Foundation, IOKit, IOSurface, CoreVideo, QuartzCore, Swift runtime). It carries no web address except bug-tracker and WebGPU specification links in comments, and no analytics or telemetry endpoint. It does import socket calls (`socket`, `connect`, `getaddrinfo`, `send`, `recv`) as part of its GPU and runtime code. The check that matters was run: the integration test loaded a model and answered ("Hello.") with all outbound network blocked by a macOS sandbox (curl was blocked in the same sandbox as a control), and the sandbox logged no denied attempt from the app. The Windows and Linux libraries (same release) were not run.
- The installers are not signed or notarised, so macOS and Windows will warn on first open.

## Updates
Settings has an **Updates** section (desktop only). It never runs on its own unless the user turned on the switch.

| Control | What it does |
|---|---|
| Check for updates (switch, off by default) | With it on, AURA asks GitHub once at start, at most once in 24 hours. The exact address is shown next to the switch. |
| Check now | Asks once, whatever the switch says. |
| Open release page | Opens the release's GitHub page in your browser. |
| Download and install | Only offered when install is available (below). |

States you can see: *Checking*, *You're on the latest version (X)*, *No release was found*, *Version Y is available* (with the notes as plain text), *Downloading*, *Verified, waiting for your answer*, *Starting the installer*, and failures with a short reason (no network, rate limit, bad answer, a refused download). A failure changes nothing else.

**Install is off until a signing key is built in.** With no key the UI says "Install isn't available yet: no signing key is configured" and offers only the release page. With a key: the app downloads the installer and the signed checksum list from the release, checks the signature with the built-in public key and the file's SHA-256 against that list, then asks "Install version Y now? The app will close." and shows the version, file, size and source. Yes starts the system's own installer and quits AURA; no deletes the file. Any failed check refuses and deletes it.

| System | Release file | State |
|---|---|---|
| macOS | `.dmg` opened with the system | on, gated by the key; only the open command was run, on a test disk image |
| Windows | `.msi` with `msiexec /i … /passive /norestart` | written and compiled, off |
| Linux | `.deb` opened with the system package installer | written and compiled, off |

**For the owner, to turn install on:** make an Ed25519 keypair outside this repository (for example `openssl genpkey -algorithm ED25519 -out key.pem`), add the private key as the GitHub secret `DESKTOP_UPDATE_SIGNING_KEY`, put the base64 of the 32 raw public key bytes (`openssl pkey -in key.pem -pubout -outform DER | tail -c 32 | base64`) into `UpdateKey.PUBLIC_KEY_BASE64`, copy `desktop/ci/desktop-installers.yml` to `.github/workflows/`, and cut a release. Keep a backup of the private key: see the key rotation item in `docs/SECURITY_REVIEW.md`.
