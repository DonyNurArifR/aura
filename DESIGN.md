# Design

## Goals
Calm and exact. The user always knows what AURA is doing, what it wants to do, and what it cannot verify.

## System
| Item | Rule |
|---|---|
| Colour | One accent (mint/teal). Warning amber for approvals, error red for failures. Ink dark theme, warm paper light theme. Values in `ui/theme/Theme.kt` |
| Type | Material 3 scale, semibold titles |
| Spacing | 4, 8, 12, 16, 24 dp (`Space`) |
| Shape | 10, 16, 24 dp corners |
| Components | `AuraScreen`, `AuraCard`, `SectionHeader`, `StatusChip`, `SimulatedBadge`, `EmptyState` |
| Icons | Material outlined |
| Navigation | Bottom bar: Assistant, History, Memory, Models, Settings. Execution opens from a task card; Permissions from Settings |

## Interaction patterns
- Approval card shows tool, every argument, side effect, Approve and Deny. Nothing is pre-selected.
- Status is words plus icon, never colour alone.
- Handoffs read "Handed off, not verified".
- Destructive UI actions ask for confirmation.
- Loading: progress bar with a percentage where known. Errors say what failed and what to do. Empty states say what goes there.
- Simulated work carries a `SIMULATED` chip.

## Screens
Assistant, Execution, Models, Permissions, Memory, History, Settings. Screenshots in `docs/screenshots/`.
