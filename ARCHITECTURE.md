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
- `ModelEngine` (Milestone 3): load, unload, generate as a stream, emit tool calls without executing them.

## One turn
```
user request
 -> runtime builds context (history, memory, tool specs not denied)
 -> model emits text or a tool call
 -> validate arguments against ToolSpec
 -> PolicyEngine: DENY | ASK (suspend for approval) | ALLOW
 -> tool runs, returns ToolResult
 -> result persisted and fed back to the model as data
 -> repeat up to the step limit, then final answer
```
The library's automatic tool execution stays off: AURA runs every tool itself.

## Persistence (Milestone 2)
Room. Tasks, steps, approvals and trace events are written before and after each tool call. A step left ACTIVE after process death is shown as "outcome unknown" and is never re-run automatically if it has side effects.
