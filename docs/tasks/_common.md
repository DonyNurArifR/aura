# Common rules for AURA workers (phase 1: runnable mockup)

Context: AURA is a local-first Android personal agent. Tagline "Your intelligence. Your device. Your rules."
This phase is an interactive Compose mockup with fake data. No real inference, no real device access.
It must feel like a premium personal agent app, not a generic chatbot: calm, clear, trustworthy.

Read first:
- core/src/main/kotlin/com/aura/core/*.kt            (contracts)
- app/src/main/kotlin/com/aura/app/mock/MockStore.kt (state + actions)
- app/src/main/kotlin/com/aura/app/ui/AppNav.kt      (the exact composable signatures to implement)
- app/src/main/kotlin/com/aura/app/ui/theme/Theme.kt, ui/components/Components.kt

Rules:
- Create ONLY the files your task lists. Never edit any other file. You have no shell; do not try to build.
- Use AuraScreen, AuraCard, SectionHeader, StatusChip, SimulatedBadge, EmptyState, Space, LocalStatusColors.
  Colours only from MaterialTheme.colorScheme / LocalStatusColors. No hard-coded colours.
- Collect state with `val s by flow.collectAsStateWithLifecycle()`.
- Every screen: scrollable (LazyColumn), handles the empty case, touch targets >= 48dp, content descriptions on icon buttons.
- Anything faked shows SimulatedBadge() where a user could mistake it for real.
- No new dependencies (compose material3, material-icons-extended, navigation, lifecycle-runtime-compose only).
- Plain, short UI copy. No emoji. Kotlin 2.5, latest Compose Material3.
- Keep it small: no view models, no abstractions beyond what the screen needs.
