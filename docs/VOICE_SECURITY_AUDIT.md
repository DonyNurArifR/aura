# Voice (speech to text, text to speech): source and model audit

Date: 2026-12-24. Nothing from this page is in the app yet. This is the check made before any voice code is written.

Scope: sherpa-onnx (runtime), ONNX Runtime, Whisper, Moonshine, Kokoro. Method: read the source of sherpa-onnx at commit
`9992167630b02e43effa8f925330d575740372f9`, download three real model bundles, and inspect every file in them.

**Update 2026-12-25: integrated; see "Integration results" at the end.**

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

## Integration results (2026-12-25)

**The prebuilt ONNX Runtime binaries contain telemetry.** Both Microsoft's official `onnxruntime-android` 1.32.0 package and the
build sherpa-onnx downloads (from a personal GitHub account) contain Microsoft's 1DS telemetry client: HTTP client, offline
storage, flush code and an `ORT_DISABLE_TELEMETRY` switch. The official package's manifest also declares the INTERNET permission
and a `TelemetryInitializer` component, which would have been merged into AURA. Neither file is used.

What AURA uses instead (`scripts/build-voice-libs.sh`, pinned commits):
- ONNX Runtime v1.32.0 (commit `fab30a46491a40f5e4c968b80e8a59acbbb91b53`) built from Microsoft's source with
  `onnxruntime_USE_TELEMETRY=OFF`. The build script turns it on by default, so the flag is passed explicitly and the result is
  checked: no `TelemetrySystem`, `Microsoft12Applications` or `ORT_DISABLE_TELEMETRY` strings in the binary.
- SVE and KleidiAI kernels are turned off. The default build crashed with an illegal instruction on a CPU that advertises SME2
  (the Android emulator on Apple silicon), and phones with similar features could hit the same.
- sherpa-onnx at commit `9992167630b02e43effa8f925330d575740372f9`, linked against that ONNX Runtime.
- The script fails if either library imports `socket`, `connect`, `getaddrinfo`, `gethostbyname`, `sendto`, `recvfrom`, `dlopen`,
  `execve`, `system`, `popen`, `fork` or `posix_spawn`, contains telemetry code, or is not 16 KB aligned.

Libraries as shipped in `app/src/live/jniLibs/arm64-v8a/` (SHA-256, arm64-v8a, NDK 28.2.13676358, API 33):
- `libonnxruntime.so` e4c604cab199e61034d9a0f56def4e300eb190ba368b29534701ac7018335c6c
- `libsherpa-onnx-jni.so` b482a2815b4745d8593d41dd01f81b61419a4cefaa52d26086c1e1248254ace3

The sherpa-onnx library came out byte-identical across two builds (same commit, same ONNX Runtime headers). ONNX Runtime was not
rebuilt a second time to compare. The libraries need only `libandroid`, `liblog`, `libm`, `libdl`, `libc` and each other.

Device test on an Android 16 emulator (`VoiceDeviceTest`): all files downloaded through the verified path; Kokoro spoke "Hello.
Please set an alarm for seven in the morning."; Moonshine and Whisper both transcribed it as "Hello, please set an alarm for 7 in
the morning." The app's own network counters (`TrafficStats`) read 0 bytes sent and 0 received across speaking and listening.
Microphone log: recording began at the tap, used the voice-recognition source, and stopped by itself on silence.

Still not done: running the libraries under a packet capture (the app does hold the INTERNET permission for model downloads, so
the zero-byte reading and the symbol check are the evidence, not an operating-system block); a real phone.

## Reproducible build (checked 2026-12-26)

`scripts/build-voice-libs.sh` was run again from scratch on the same Mac, pinned to the same ONNX Runtime and sherpa-onnx commits
and the same NDK, in the same absolute work directory as the original build.

| Library | Committed | Rebuilt | Result |
|---|---|---|---|
| `libonnxruntime.so` | `e4c604ca...335c6c` | `e4c604ca...335c6c` | byte for byte identical |
| `libsherpa-onnx-jni.so` | `b482a281...54ace3` | `b482a281...54ace3` | byte for byte identical (sherpa-onnx in a directory named `src`, which is what the script now uses) |

Two limits. The result holds for the same absolute work directory: build in a different directory and the libraries have the same
size, the same strings apart from the paths, and the same behaviour checks, but different bytes (about 1.2 MB of `libonnxruntime.so`
differed, in `.rodata` and `.text`), because source paths are embedded and change the layout. So anyone repeating the check has to
use the original directory, `/private/tmp/claude-501/s/919531060612/scratchpad/voice`. Making the build independent of the
directory (`-ffile-prefix-map`) would change both hashes and means a new device check, so it is not done. And the repeat ran on the
same machine and toolchain as the first build; a different machine was not tried.

## Conversation mode (added 2026-12-26)

A hands-free loop on top of the same listening and speaking code (nothing new in the native libraries). What keeps the microphone from being open without a reason:

- It starts only from a tap on Start a conversation, and only when both on-device voice models are installed (the phone's own recogniser and voice are not used for it).
- A bar shows "Conversation on: Listening / Thinking / Speaking" with a Stop button, for as long as it runs.
- One listen per turn, ending on silence as before. Nothing heard ends the whole conversation, so the microphone is not reopened after a silence.
- The microphone is closed while the reply is read aloud and while the model works.
- It ends when an action is waiting for approval or the model fails (the person has to look at the screen), after 20 turns, when the app leaves the front, or when the screen is left.
- Audio stays in memory; nothing new is written or sent.

Checked: the rules in `core` (`ConversationTest`, 12 tests, including cancel, silence, approval, no model, turn limit) and the real chat screen with a pretend microphone and voice (`ConversationUiTest`, emulator). Not checked: a real voice through a real microphone and speaker (the emulator has no audio here), and whether the speaker's sound reaches the microphone on a real phone, because listening starts only after the reply has finished playing.
