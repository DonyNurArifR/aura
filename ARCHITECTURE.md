# Architecture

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
- `Embedder` / `SemanticIndex` (`core/SemanticIndex.kt`): on-device search by meaning; the cache holds hashes and vectors, no text.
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
