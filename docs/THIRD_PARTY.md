# Third-party code and models

AURA ships or downloads the following. Licence texts are in each project; the voice models are listed with the exact files in
`core/src/main/kotlin/com/aura/core/VoiceCatalog.kt`.

| What | Licence | How it gets into AURA |
|---|---|---|
| sherpa-onnx (speech engine, Kotlin wrappers vendored in `app/src/live/kotlin/com/k2fsa/sherpa/onnx`) | Apache-2.0 | built from source at a pinned commit |
| ONNX Runtime | MIT | built from source, telemetry off |
| Charms (vector database) | Apache-2.0 | vendored AAR with a recorded SHA-256 |
| LiteRT-LM (chat models runtime; the desktop build ships native libraries for Windows, macOS and Linux) | Apache-2.0 | Maven |
| Compose Multiplatform (desktop window and screens) | Apache-2.0 | Maven |
| marauders-scrape (web search and page reading, Android; Rust core through its C ABI plus a small JNI bridge) | MIT OR Apache-2.0; bundled Public Suffix List MPL-2.0; its Rust crates are listed in `docs/third-party/marauders-scrape-THIRD-PARTY-NOTICES.txt` | git submodule `third_party/marauders-scrape` at a pinned commit, built from source by `scripts/build-web-lib.sh` |
| org.json | JSON licence | Maven |
| Moonshine tiny (listening, English) | MIT | downloaded in the app, hash checked |
| Whisper tiny (listening, many languages) | MIT | downloaded in the app, hash checked |
| Kokoro (speaking, English) | Apache-2.0 | downloaded in the app, hash checked |
| Gemma, Qwen, Phi, SmolLM, Granite, DeepSeek | see the licence shown on each model in the Models screen | downloaded in the app, hash checked |

The voice audit is in `docs/VOICE_SECURITY_AUDIT.md`. The same list is inside the app under Settings, Open-source notices (`LicencesScreen.kt`); a test checks that the speech models' licences there match the catalog.

## marauders-scrape (web tools)

- Source: https://github.com/DonyNurArifR/marauders-scrape, git submodule `third_party/marauders-scrape`.
- Pinned commit: `62c83834b9aeb869cdb5b031fa00572d7b645e17` (the latest on `main` when it was added, 2026-12-27).
- Built: `scripts/build-web-lib.sh` runs `cargo ndk` with the toolchain in the submodule's `rust-toolchain.toml` and `--locked` against its `Cargo.lock`, strips the result, and copies `libmarauders_ffi.so` to `app/src/live/jniLibs/arm64-v8a/`. SHA-256 of the committed library at the time of writing: see `docs/WEB_INTEGRATION_REPORT.md` (it changes with the build machine's paths, so it is not a reproducible-build claim).
- Licence texts copied here: `docs/third-party/marauders-scrape-LICENSE-MIT`, `-LICENSE-APACHE`, `-PSL-NOTICE.txt` (Public Suffix List, MPL-2.0) and `-THIRD-PARTY-NOTICES.txt` (every Rust crate linked into its builds, with licence texts). The notices file lists the crates of the Python wheels, a superset of what the Android library links.
- Two more additions for it: the tool `cargo-ndk` (build only) and the JNI bridge `app/src/main/cpp` (AURA's own code).
