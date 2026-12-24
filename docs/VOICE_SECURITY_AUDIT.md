# Voice (speech to text, text to speech): source and model audit

Date: 2026-12-24. Nothing from this page is in the app yet. This is the check made before any voice code is written.

Scope: sherpa-onnx (runtime), ONNX Runtime, Whisper, Moonshine, Kokoro. Method: read the source of sherpa-onnx at commit
`9992167630b02e43effa8f925330d575740372f9`, download three real model bundles, and inspect every file in them.

**Result: no backdoor, telemetry or network code found in what ships to a phone. That is not proof that none exists.**
Native machine code (the compiled libraries) was not disassembled or run under a network monitor. See "Not verified".

## Runtime: sherpa-onnx (Apache-2.0, confirmed from its LICENSE file)

- Network code (sockets, asio, websocketpp) exists only in the separate command-line websocket server and client programs.
  The library that goes into an Android app (`libsherpa-onnx-jni.so`) does not contain it.
- `system()` calls are only in command-line tools and tests. `dlopen` is only in the Qualcomm NPU backend, which is off by default.
- No custom-operator loading, no telemetry, analytics or "phone home" words anywhere in the core, JNI, C API or Kotlin code.
- The Android library manifest is empty: no INTERNET permission, no services, no receivers.
- Every third-party source dependency in its CMake files is pinned with a hash.
- Weak point: the ONNX Runtime binaries it downloads come from a personal GitHub account (`csukuangfj/onnxruntime-libs`), not
  from Microsoft. The build scripts accept an override (`SHERPA_ONNXRUNTIME_LIB_DIR`, `SHERPA_ONNXRUNTIME_INCLUDE_DIR`), and the
  project documents reproducible builds (`android/fdroid-reproducible-builds.md`).

## ONNX Runtime (MIT)

OSV lists no advisories for the `onnxruntime` PyPI package or the Maven Android package at the time of the check. A malformed
model file could still hit a parser bug, which is why the rules below never load a model that was not pinned by hash.

## Models (from the sherpa-onnx release pages)

| Bundle | Size | SHA-256 | Matches GitHub's published hash |
|---|---|---|---|
| kokoro-int8-multi-lang-v1_1 | 147,052,523 | 259c9c8bc906d6078e4e0570421885dabb68b539c2f970fcbb890a58eeaf3e9c | yes |
| sherpa-onnx-moonshine-tiny-en-quantized-2026-02-27 | 29,858,559 | 9ec31b342d8fa3240c3b81b8f82e1cf7e3ac467c93ca5a999b741d5887164f8d | yes |
| sherpa-onnx-whisper-tiny | 116,204,861 | c46116994e539aa165266d96b325252728429c12535eb9d8b6a2b10f129e66b1 | GitHub publishes none: this is my own download hash |

Inspection of all three:
- No absolute paths, `..`, symlinks, hard links or device files in any archive.
- No ELF, Mach-O or pickle files, and no `.so`, `.dll`, `.sh`, `.pkl`, `.pt` or `.pth` files. One helper script,
  `dict/generate_user_dict.py`, is inside the Kokoro bundle. It is never run and would not be shipped.
- ONNX graphs (Kokoro, Whisper) parsed with the `onnx` library: only standard operators, plus one Microsoft operator that is built
  into ONNX Runtime (`DynamicQuantizeLSTM`). No custom operator domains, no external-data tensors, no functions. ONNX has no
  network operators.
- The only URL inside a model file is a credit string in Kokoro's metadata.
- Moonshine ships as `.ort` files (ONNX Runtime's own format). No URLs or library names in them. Their operators were not
  parsed.

## Licences (checked in the projects' own files)

- Whisper code: MIT. Kokoro code and weights: Apache-2.0 (GitHub and the Hugging Face card).
- Moonshine: its LICENSE says the code and every model are MIT by default, including all streaming and all English models.
  Only a short list of old non-streaming non-English models (for example Arabic and Japanese, base and tiny) is under a
  non-commercial licence. Use only the models named as MIT.
- The Kokoro bundle includes an `espeak-ng-data` folder. espeak-ng is GPL-3.0. Current sherpa-onnx says in its source that
  espeak-ng is no longer used. Before shipping, confirm which files the model really needs and leave out the rest.
- Kokoro's official download also has `kokoro-v1_0.pth`, a PyTorch pickle that can run code when loaded. AURA must only
  ever use the ONNX files.

## Rules for the build (decided now, enforced when the code is written)

1. Build the Android library from sherpa-onnx source at a pinned commit, with ONNX Runtime built from Microsoft's tagged source,
   then vendor the AAR with its SHA-256, as was done for Charms. Compare with the project's release file where possible.
2. The model catalog lists exact URLs, sizes and SHA-256. A file is checked after download and before first load. No other
   model can be loaded: no imports for voice models.
3. No INTERNET permission is added for voice. Downloads go through the existing model downloader.
4. The microphone is opened only after a visible tap, never in the background, and the audio is never written to disk or logs.
5. Text that comes from speech is untrusted input, like any other user text, and passes through the same tool checks.
6. Never load `.pth`, `.pt`, `.pkl` or any other pickle. Reject archives with unsafe paths when unpacking.
7. Record the licence file of each shipped model in an in-app licence list.

## Not verified

- Compiled native code: no disassembly, no run under a network monitor. Planned: after the first build, run the library on the
  emulator with all traffic captured and confirm zero connections.
- Whether the converted ONNX weights are identical to the upstream weights (the conversions were made by the sherpa-onnx
  authors). They could be rebuilt from OpenAI's and Hexgrad's published weights to compare.
- The prebuilt ONNX Runtime from the personal account, until we build our own.
- Whisper larger sizes, Moonshine base, and other Kokoro bundles: only the three above were opened.
