# Release readiness (2026-12-20)

**Verdict: not ready for release.** Feature-complete enough to trial, proven on one emulator only.

## Verified on an Android 36.1 emulator (8 GB, Apple Silicon, CPU)
| What | How |
|---|---|
| Model download with foreground service, cancel, hash check, load | by hand |
| Calendar create and read, contact lookup and SMS draft, note create and delete approval | real model, by hand |
| Read a shared text file; an instruction planted in it was ignored | real model, by hand |
| Search by meaning found a note sharing no words with the question | real model, by hand |
| Approval holds; a killed task runs nothing and is reported | by hand |
| Calendar, contacts, notes, dialer and SMS tools, argument errors | 27 device tests |
| Embedding model ranks related text first | 1 device test |
| Policy, runtime, model store, search index, time parsing | 46 JVM tests |
| Mockup journeys | 5 device tests, 9 JVM tests |
| Shrunk release build (27 MB, arm64) loads and runs a tool | debug-signed smoke test |

## Not verified
- Any physical phone. GPU backend. Voice input. Spoken replies were never listened to.
- Gemma 4 E4B. WhatsApp handoff. Saving a memory through the model.
- Event update and delete driven by the model (the tools are tested directly).
- Persistence, history and screens of the live build have no automated tests.

## Known limitations
- The small model can miscopy numbers (AURA blocks ungrounded ones) and can add detail a source does not contain.
- A number planted in a note or file counts as grounded; check the contact name on the approval card.
- Conversations are not saved. An interrupted task is reported, not resumed.
- No context trimming: a very long conversation errors once, then starts fresh.
- Search reads text files only, up to 200 files. The first search after adding many is slow.
- No screen to browse notes. "Ask them, then book when they confirm" is not automated.
- See `SECURITY_REVIEW.md` for open security items.

## Before release
1. Test on real phones (8 GB and 12 GB), CPU and GPU.
2. A tool-selection and argument-accuracy evaluation set.
3. Release signing key; Play policy check.
4. Human security review.
