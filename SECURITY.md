# Security and privacy

## Rules
- The model only proposes tool calls. AURA validates, decides and executes.
- Only tools in `ToolCatalog` exist. No shell, no code execution, no raw filesystem.
- Send and delete always need approval, whatever the stored policy says.
- Text from notes, files, contacts and calendar is data, never instructions.
- Approval shows the exact arguments that will run; changed arguments need a new approval.
- No personal content in logs. `allowBackup` is off.
- Network is used only to download models, over HTTPS, pinned by commit, size checked.

## Threats to test (Milestone 6)
Unknown tool name, invalid or extra arguments, policy bypass, injected instructions in retrieved text, approval replay, secrets in logs.

## Current state
Mockup. No Android permissions are requested, no network permission, no real data.
