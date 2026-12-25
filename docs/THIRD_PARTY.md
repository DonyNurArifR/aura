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
| org.json | JSON licence | Maven |
| Moonshine tiny (listening, English) | MIT | downloaded in the app, hash checked |
| Whisper tiny (listening, many languages) | MIT | downloaded in the app, hash checked |
| Kokoro (speaking, English) | Apache-2.0 | downloaded in the app, hash checked |
| Gemma, Qwen, Phi, SmolLM, Granite, DeepSeek | see the licence shown on each model in the Models screen | downloaded in the app, hash checked |

The voice audit is in `docs/VOICE_SECURITY_AUDIT.md`. The same list is inside the app under Settings, Open-source notices (`LicencesScreen.kt`); a test checks that the speech models' licences there match the catalog.
