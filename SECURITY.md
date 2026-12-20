# Security and privacy

## Rules
- The model only proposes tool calls. AURA validates, decides and executes.
- Only tools in `ToolCatalog` exist. No shell, no code execution, no raw filesystem.
- Send and delete always need approval, whatever the stored policy says.
- Text from notes, files, contacts and calendar is data, never instructions.
- Approval shows the exact arguments that will run; changed arguments need a new approval.
- No personal content in logs. `allowBackup` is off.
- Network is used only to download models, over HTTPS, pinned by commit, size checked.

- Phone numbers and ids must be copied from the user or a tool result (`grounded` in `ToolCatalog`).

## Threats tested
| Threat | Covered by |
|---|---|
| Unknown tool, missing or extra arguments | `AgentRuntimeTest` |
| Denied tool, send or delete set to autonomous | `PolicyEngineTest`, `AgentRuntimeTest` |
| Instructions inside retrieved text | `AgentRuntimeTest` |
| Double approval, changed arguments | `AgentRuntimeTest` |
| Invented phone number or id | `AgentRuntimeTest`, seen live |
| Content in logs | one manual logcat check |
| Wrong target approved | approval card names the event, note or contact |
| Policy revoked during approval | `AgentRuntimeTest` |

Findings and open items: `docs/SECURITY_REVIEW.md`.

## Permissions
`demo`: none. `live`: internet (model download only), calendar read and write, contacts read, microphone (on-device recogniser only). Folder access is granted per folder.

## Stored data
App-private, backup off, not encrypted beyond Android's file encryption: notes (SQLite), policies, settings, saved facts and history (JSON), models. History keeps the request text and tool names, not arguments or results.
