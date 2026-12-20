# Tasks

| Milestone | State |
|---|---|
| 1 Product, design, mockup | done (`demo` flavor) |
| 2 Android foundation | done: settings, policies, history persisted as JSON; model manager |
| 3 Local inference | done on emulator only |
| 4 Agent runtime | done except resuming after process death |
| 5 Native tools | most tested on emulator; shared-folder search and memory not; four tools not implemented |
| 6 Security and control | policy, approval, grounding, history done; no independent review |
| 7 Personal knowledge | minimal: saved facts and word search; no embeddings or document reading |
| 8 Release preparation | not done |

## Next, in order
1. Tests for file search, memory, persistence and recovery.
2. Run on a physical phone, CPU and GPU.
3. Show the contact name beside a number in approvals.
4. Foreground download service.
5. Document reading and retrieval (Milestone 7).
6. Tool-accuracy evaluation set.

Gaps and evidence: `docs/RELEASE_READINESS.md`. Worker briefs: `docs/tasks/`.
