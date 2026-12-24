# Security and privacy

AURA runs fully on the device. Chats, notes, saved memory and the search index are kept in the app's private storage and are **not encrypted by AURA**: they rely on Android's file encryption while the phone is locked (iOS: the default file protection), and backup is off (on iOS the data folder is excluded from backup). The search index holds vectors made from your notes, facts and documents; they are as sensitive as the text. The only network use is downloading models over HTTPS. Links in replies are not tappable.

Every tool group is off until the user turns it on: notes, calendar, clock, contacts (Android). Android asks for each permission only then. It never asks for call, SMS or storage permissions: calls and messages only open the dialer or a draft, and the user presses call or send. The clock switch uses the normal SET_ALARM permission, which only lets AURA open the clock app with values filled in. Memory (saved facts) is on by default but only saves after the user approves each fact.

## Reporting a vulnerability
Use GitHub's private vulnerability reporting on this repository (Security tab, "Report a vulnerability"). Please do not open a public issue for a security problem. The latest full review is in [docs/SECURITY_REVIEW.md](docs/SECURITY_REVIEW.md).

## Rules
- The model only proposes tool calls. AURA validates, decides and executes.
- Only tools in `ToolCatalog` exist. No shell, no code execution, no raw filesystem.
- Send and delete always need approval, whatever the stored policy says. So does saving a memory, because it goes into every later prompt.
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
`demo`: none. `live`: internet (model download only), calendar read and write, contacts read, microphone (opened only after you tap the mic, never in the background; audio is kept in memory and handled by on-device models only). Folder access is granted per folder.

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
