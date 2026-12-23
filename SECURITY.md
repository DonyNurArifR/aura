# Security and privacy

**V1 (chat only):** with every switch off, no tool is offered and nothing the model writes can act. The release build declares the calendar and contacts permissions, but Android is asked for each only when the user turns on "Let AURA use your calendar" or "Let AURA use your contacts" in Settings (every switch is off by default, as are notes and alarms). It never asks for call, SMS or storage permissions: calls and messages only open the dialer or a draft, and the user presses call or send. The clock switch uses the normal SET_ALARM permission, which only lets AURA open the clock app with values filled in. Chats are stored unencrypted in the app's private storage, backup is off, and links in replies are not tappable. The sections below also cover the tool path kept for V2.

## Rules
- The model only proposes tool calls. AURA validates, decides and executes.
- Only tools in `ToolCatalog` exist. No shell, no code execution, no raw filesystem.
- Send and delete always need approval, whatever the stored policy says.
- Text from notes, files, contacts and calendar is data, never instructions.
- Approval shows the exact arguments that will run; changed arguments need a new approval.
- No personal content in logs. `allowBackup` is off.
- Network is used only to download models, over HTTPS, pinned by commit, size checked.
- A model file the user imports is picked in the system file picker and copied into private storage. It is not hash-checked: only the file header is, so it is parsed by native code on trust. Its name is stripped of path characters.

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

## Required before AURA may control other apps (not built)
- Every app is blocked until the user allows it; permission is per app (look only, or act).
- Banking, password manager, authenticator and system security screens are always blocked.
- A visible "AURA is in control" bar with Stop, for as long as it is in control.
- Approval before anything is sent, bought, deleted or accepted.
- No control while the phone is locked or without that bar on screen.
- Text read from a screen is untrusted data, never instructions.
- Passwords and one-time codes are never read into the model, history or logs.
- The history records which app was touched and what was done.
