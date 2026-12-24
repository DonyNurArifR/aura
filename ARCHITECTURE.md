# Architecture

**V1 (chat only):** `AgentRuntime` runs with an empty tool list. `ChatRepository` (app) keeps every chat in `chats.json` and loads one into the runtime at a time; `AgentRuntime.history()` seeds the model conversation with the chat's recent exchanges. `Markdown.kt` (core) parses replies. The sections below also describe the tool path, which is built and tested but not switched on.

## Modules
| Module | Contains | Depends on |
|---|---|---|
| `:core` (pure Kotlin) | contracts, tool catalogue, policy engine, agent runtime | coroutines only |
| `:app` (Android) | Compose UI, model engine adapter, native tools, persistence | `:core` |

Two modules only. Split `:app` further when a boundary starts to hurt. `:core` has no Android imports, which keeps it movable to Kotlin Multiplatform for iOS later.

## Interfaces
- `AgentSession` (`core/Session.kt`): everything the UI needs. Mockup: `ScenarioSession`. Production: `AgentRuntime`.
- `ToolSpec` / `ToolCall` / `ToolResult` (`core/Tools.kt`): platform-neutral tool contract. Implementations live in `:app`.
- `PolicyEngine` (`core/PolicyEngine.kt`): `decide(spec)` returns ALLOW, ASK or DENY.
- `ModelEngine` / `ModelChat` (`core/Engine.kt`): load, stream, emit tool calls without executing them. Implemented by `LiteRtEngine`.
- `ModelStore` (`core/ModelStore.kt`): verified, resumable download of pinned `ModelCatalog` files.
- `Embedder` / `SemanticIndex` (`core/SemanticIndex.kt`): on-device search by meaning. Vectors live behind the `VectorStore` interface (`core/VectorStore.kt`); `CharmsVectorStore` on Android 13+ in the live build, `FileVectorStore` (brute force) elsewhere. The store holds hashes and vectors, no text. See `docs/VECTOR_STORE.md`.
- `AppStore` (`app/data`): what screens read and change. `MockStore` or `LiveStore`.

## One turn
```
user request
 -> runtime builds context (history, memory, tool specs not denied)
 -> model emits text or a tool call
 -> validate arguments against ToolSpec; numbers and ids must be grounded
 -> PolicyEngine: DENY | ASK (suspend for approval) | ALLOW
 -> tool runs, returns ToolResult
 -> result persisted and fed back to the model as data
 -> repeat up to the step limit, then final answer
```
The library's automatic tool execution stays off: AURA runs every tool itself.

## Persistence
`state.json` (atomic replace) for settings, policies, facts and history; `aura.db` for notes. `journal.json` exists while a task has steps; if found at start-up the task is reported as interrupted and nothing is re-run.
