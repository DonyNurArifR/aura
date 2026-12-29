# Tasks

| Version | Goal | State |
|---|---|---|
| V1 | Local chatbot | built, tested on an emulator |
| V1 on iOS | Local chatbot, SwiftUI | builds and chats on the simulator; never run on an iPhone (no signing identity here); UI tests unproven |
| V2 | Automate built-in apps | started: **Notes** works on Android (Settings > "Let AURA use your notes", off by default). **Calendar** works on Android (Settings > "Let AURA use your calendar", off by default, asks Android for calendar access). **Alarms and timers** (opens the clock app) and **contacts, calls and messages** (opens the dialer or a draft) work on Android behind their own switches. **Web search and page reading** (branch `feat/web-tools-marauders`): on Android behind "Let AURA search the web", off by default, every call asks; built and unit tested, native part tested on a host and on an emulator, never run against a real search address or a real phone. Next: iOS versions, each with its own permission and approval. Not on iOS yet |
| V3 | Automate third-party apps | not started; safety rules in `SECURITY.md` |

## Before V1 is released
1. Physical phone run, CPU and GPU.
2. Release signing key (made by the owner with `scripts/make-upload-key.sh`; the release bundle builds unsigned without it) and a licence.
3. Human security review.

Evidence and gaps: `docs/RELEASE_READINESS.md`.
