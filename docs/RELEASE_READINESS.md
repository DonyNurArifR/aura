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
| Chat behaviour, Markdown, runtime, model store, tools' logic | 62 core tests |
| Chat storage: restart, switching, deleting, unreadable file | 4 unit tests |
| Send, stop, new chat, reopen, delete, models, settings | 5 device tests (scripted replies) |
| Tool code kept for V2 | 29 device tests |

Release APK: 27 MB, arm64, permissions limited to network, microphone, notifications and the download service.

## Not verified
- Any physical phone. GPU. Voice input and spoken replies. Gemma 4 E4B. Copy buttons.
- A very long chat on the real model (the history limit and retry are unit tested only).

## Known limitations
- The small model can be wrong or invent facts. It has no web access.
- A reopened chat gives the model only about its last 6,000 characters.
- Links in replies are shown as text. Tables are not formatted.

## Before publishing
1. Test on real phones (8 GB and 12 GB), CPU and GPU.
2. Release signing key, licence, Play listing and policy check.
3. Human security review.
