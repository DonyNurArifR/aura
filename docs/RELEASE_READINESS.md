# Release readiness (2026-12-20)

**Verdict: not ready for release.** It is a working developer build, proven on one emulator.

## Verified
| What | How |
|---|---|
| Model download, hash check, load | live build, downloaded through the app's own screen |
| Tool call with the app (not the library) executing it | `ModelToolCallTest` |
| Create and read a calendar event | by hand; event and timestamps checked in the calendar provider |
| Contact lookup, then SMS draft (not sent) | by hand |
| Create a note | by hand; row checked in the database |
| Approval holds; a killed task runs nothing and is reported | by hand |
| No request content in the app's logcat | one request, grep of the app process |
| Native tools against real providers: calendar create, read, free slot, delete; contact search; notes create, search, delete; argument errors; dialer and SMS handoff | 19 device tests, `ToolsDeviceTest` |
| Policy, runtime, model store, time parsing | 37 JVM tests in `:core` |
| Simulated session and mockup journeys | 9 JVM + 5 device tests |

Emulator: Android 36.1, 8 GB, on an Apple Silicon Mac, CPU backend. Its speed says nothing about phones.

## Not verified
- Any physical phone. GPU backend. Voice input (code never exercised).
- `files.search` inside a shared folder (only the no-folder error is tested), `memory.save`, WhatsApp handoff: never run on a device.
- Delete, free-slot and dialer tools are tested directly, not yet driven by the model.
- Gemma 4 E4B download and use.
- No automated tests for the live build's persistence, history, model hosting or screens. No independent security review.

## Known limitations
- The model sometimes miscopies long numbers (seen: an extra zero). AURA rejects numbers and ids that no user message or tool result contains. It cannot tell whether a genuine number belongs to the right person, and the approval card shows the number, not the name.
- The model's wording can claim more than happened. AURA's own failure and handoff notes are placed first.
- Downloads have no foreground service; Android may stop them in the background. They resume on retry.
- Conversations are not saved. A task interrupted by process death is reported, not resumed.
- No context trimming: a very long conversation errors once, then starts fresh.
- Search is word matching. No embeddings, no document contents, files by name only. No screen to browse notes.
- No spoken replies. "Ask them, then book when they confirm" is not automated.
- "Show execution trace" has no effect.
- Not implemented: `calendar.update_event`, `contacts.get_details`, `notes.update`, reading a document's contents.
- Release APK is unsigned, unminified, about 111 MB.

## Before release
1. Test on real phones (8 GB and 12 GB), including GPU.
2. Device tests for file search, memory, persistence and recovery.
3. A tool-selection and argument-accuracy evaluation set.
4. Foreground service for downloads; signing, minification.
5. Independent security review; Play policy check.
