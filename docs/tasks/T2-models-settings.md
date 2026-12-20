# T2: Models, Settings, Permissions screens
Read docs/tasks/_common.md first.
Create in app/src/main/kotlin/com/aura/app/ui/screens/:
- ModelsScreen.kt: `@Composable fun ModelsScreen(store: MockStore)`
- SettingsScreen.kt: `@Composable fun SettingsScreen(store: MockStore, onOpenPermissions: () -> Unit)`
- PermissionsScreen.kt: `@Composable fun PermissionsScreen(store: MockStore, onBack: () -> Unit)`

Models: sections "Installed" and "Available". Card: name, size in GB, min RAM, capability chips, install state.
Actions by InstallState: NotInstalled -> "Download" (store.install); Downloading -> progress bar + percent + "Cancel"
(store.cancelInstall); Verifying -> indeterminate bar "Verifying"; Installed -> "Use" (store.select) or an "Active" chip,
and "Remove" with a confirm dialog (store.remove); Failed -> reason + "Retry". Tapping a card expands details: description,
licence, context window, a runtime configuration block for the active model (temperature slider, max tool steps, GPU switch,
via store.updateSettings). Warn on models without Capability.TOOL_CALLING: "Cannot run tools". SimulatedBadge at top:
downloads are simulated.

Settings: groups. "Agent behaviour" (show trace switch, confirm every write switch, max tool steps), "Privacy"
(memory enabled switch; static text "Nothing leaves this device in this build"), "Permissions" row that calls onOpenPermissions,
"Data" (Clear memory with confirm dialog -> store.clearMemories), "About" (version 0.1.0-mockup, "Mockup: all actions are simulated").

Permissions: for every ToolCatalog.all, grouped by the name prefix before the dot: tool name, description, side-effect chip,
current policy (store.policyEngine().policyFor(spec), recompose from store state) with a picker of Policy values labelled
"Denied", "Read only", "Ask first", "Autonomous". Offer "Read only" only for READ tools and write tools; do NOT offer
"Autonomous" for COMMUNICATE or DELETE tools and say "Always asks before running" for them. Show platform permission ids
when non-empty. A "Revoke all" button with confirm dialog (store.revokeAll(ToolCatalog.all)).
