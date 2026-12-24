# Technical decisions

| # | Decision | Why |
|---|---|---|
| 1 | Native Kotlin + Compose, no cross-platform framework | full Android access; `:core` stays portable |
| 2 | Mockup is the real app shell with a scripted `AgentSession` | UI carries into production; only the implementation is swapped |
| 3 | Two Gradle modules | smallest split that enforces a platform-free core |
| 4 | Policy engine in `:core`, sends and deletes always ask | the model can never widen its own permissions |
| 5 | LiteRT-LM 0.21.0, tool execution by the app | approval must sit between tool call and execution |
| 6 | Default model Gemma 4 E2B, pinned by commit; verify on device | ungated, 2.6 GB, tool calling still unverified |
| 7 | Calls via `ACTION_DIAL`, messages via share or `wa.me` | no dangerous permission; user presses send |
| 8 | Files via Storage Access Framework | no broad storage permission |
| 9 | compileSdk 37.2, targetSdk 37, minSdk 33 | current AndroidX needs compileSdk 37. minSdk 33 (Android 13) is the minimum of Charms, the vector database; decided 2026-12-24 |
| 10 | No backend, no analytics | privacy; nothing requires one |
| 11 | Workers: Claude Haiku only | Antigravity account is not eligible on this machine, so its tiers cannot be verified or used |
| 12 | Workers ran as subagents, not Herdr panes | new panes stop at a folder-trust prompt that only the owner should answer |
| 13 | JSON file and plain SQLite instead of Room | a few small records; no annotation processor needed |
| 14 | `demo` and `live` flavors | the mockup stays runnable with zero permissions |
| 15 | Numbers and ids must be grounded in user or tool text | the model produced a wrong phone number on device |
| 16 | Runtime failure and handoff notes precede model text | the model claimed a draft that had been rejected |
