# Release readiness, V1 (2026-12-20)

**Verdict: not ready to publish.** V1 is feature-complete and works on one emulator. It has never run on a physical phone and is not signed for release.

## Verified on an Android 36.1 emulator (8 GB, Apple Silicon, CPU)
| What | How |
|---|---|
| First run: model downloaded inside the release build, then switched on | by hand |
| Chat in airplane mode, formatted list reply, both themes | real model, release build |
| The model recalls earlier turns, including after an app restart | real model, debug build |
| Long reply streams; Stop keeps it; the next message works | real model, debug build |
| Leaving a chat mid-reply keeps the partial reply, no crash | real model, release build |
| Chat list, delete with confirmation | by hand |
| Qwen 2.5 1.5B, DeepSeek R1 1.5B and Phi-4 mini load, answer and recall a name | files copied in by hand, debug build |
| DeepSeek reasoning is hidden; a model that crashed while loading is switched off with a message | by hand |
| Chat behaviour, Markdown, hidden reasoning, runtime, model store, tools' logic | 64 core tests |
| Chat storage: restart, switching, deleting, unreadable file | 4 unit tests |
| Send, stop, new chat, reopen, delete, models, settings | 5 device tests (scripted replies) |
| Tool code kept for V2 | 29 device tests |

Release APK: 27 MB, arm64, permissions limited to network, microphone, notifications and the download service.

## Not verified
- Any physical phone. GPU. Voice input and spoken replies. Gemma 4 E4B (never run). Copy buttons.
- Downloading Qwen, DeepSeek or Phi from inside the app (same URLs and hashes, fetched outside it).
- The free-storage refusals.
- A very long chat on the real model (the history limit and retry are unit tested only).

## Known limitations
- The small models can be wrong or invent facts. They have no web access.
- Loading a model needs about twice its size free; running out used to crash the app, now checked first.
- Gallery's Gemma 3n and Gemma 3 1B are not offered: Hugging Face requires a login and licence acceptance.
- A reopened chat gives the model only about its last 6,000 characters.
- Links in replies are shown as text. Tables are not formatted.

## Before publishing
1. Test on real phones (8 GB and 12 GB), CPU and GPU.
2. Release signing key, licence, Play listing and policy check.
3. Human security review.
