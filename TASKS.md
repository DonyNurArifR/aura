# Tasks

| Version | Goal | State |
|---|---|---|
| V1 | Local chatbot | built, tested on an emulator |
| V1 on iOS | Local chatbot, SwiftUI | builds and chats on the simulator; never run on an iPhone (no signing identity here); UI tests unproven |
| V2 | Automate built-in apps | started: **Notes** works on Android (Settings > "Let AURA use your notes", off by default). **Calendar** works on Android (Settings > "Let AURA use your calendar", off by default, asks Android for calendar access). Next: alarm, messages, calls, each with its own permission and approval. Not on iOS yet |
| V3 | Automate third-party apps | not started; safety rules in `SECURITY.md` |

## Before V1 is released
1. Physical phone run, CPU and GPU.
2. Release signing key and a licence.
3. Human security review.

Evidence and gaps: `docs/RELEASE_READINESS.md`.
