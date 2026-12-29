# AURA: product specification

**Your intelligence. Your device. Your rules.**

## Intent
A personal agent that runs fully on the user's mobile device (Android and iOS), model included, reads the user's own data with permission, and performs real actions with the user in control. Not a chatbot.

## Users
One owner per device who wants help with calendar, notes, contacts, files and communication without sending that data to a service.

## MVP (V1, Android first; iOS follows)
In:
- Chat, plus voice input through the Android speech recogniser.
- Local model: catalogue, download, verify, load, switch, remove.
- Agent runtime: multi-step tool calling, approval interrupts, pause, resume, cancel, recovery after process death.
- Tools: calendar (read, free slot, create), contacts (search), notes (AURA's own), files (folders the user shares), dialer handoff, message draft handoff.
- Web (Android, V2, off by default): `web.search` (words go to a search address the user sets) and `web.read_page` (a page that search returned). Every call asks and shows the words or address. Pages are read on the phone by the marauders-scrape library, with robots.txt and the private-address guard on. No JavaScript pages, no logins.
- Per-tool permission policy, approval UI, execution history.
- Local memory and search over notes and shared text documents.

Out (V1): cloud models, reading other apps' data, sending messages without the user, purchases, always-on wake word, vision and audio input.

## Key journeys
| # | Request | Flow | Ends with |
|---|---|---|---|
| 1 | "Check my calendar tomorrow" | read events | answer from tool result |
| 2 | "Schedule a meeting Friday 3 PM" | read, approve, create | verified event |
| 3 | "Call my manager" | find contact, approve, open dialer | handoff, not claimed as called |
| 4 | "Ask Steven if he's free, then book" | free slot, contact, draft | handoff; task waits for the user to confirm his reply, then books with approval |
| 5 | "Find my architecture note" | notes search | cited note |
| 6 | "Find the report I downloaded" | files search | result, or how to share the folder |

AURA cannot read WhatsApp, so journey 4 resumes only when the user says Steven agreed.

## Non-functional requirements
- Works with no network after model download.
- Never reports success without a successful tool result.
- UI stays responsive during inference (no inference on the main thread).
- Task state survives process death.
- No personal data in logcat.
- Targets (to be measured, not yet measured): first token under 3 s, model load under 15 s, on an 8 GB phone.

## Constraints
Android 13+ (minSdk 33, the minimum of Charms, the vector database). Models need 6 to 12 GB RAM. No public API for reading WhatsApp. Calls go through `ACTION_DIAL`. Files go through the Storage Access Framework. See `docs/RESEARCH.md`.

## Risk register
| Risk | Impact | Response |
|---|---|---|
| Gemma 4 tool calling unverified in LiteRT-LM | agent cannot act | device test early in Milestone 3; fall back to constrained JSON output parsed by AURA |
| Small models pick wrong tools or arguments | wrong actions | schema validation, approval for every write, evaluation set |
| Prompt injection from notes, files, contacts | unwanted actions | retrieved text marked as data; policy engine outside model control |
| Model too large for device | crash | RAM check before download and load |
| Emulator cannot prove performance | false confidence | real-device test needed before release |
| Play policy on the model-download foreground service | rejected listing | The service is `dataSync` (Play lists "Network transfer: upload or download" as a use case), not `specialUse`. It is started only after the user taps Get, shows a notification, stops itself on the Android 15 `onTimeout`, and Play Console needs a short video of a download. Check: Google also suggests user-initiated data transfer jobs for explicit downloads; moving to one is a follow-up. |

## Status
See `TASKS.md` and `docs/RELEASE_READINESS.md`. Parts of the MVP above are still missing.

## End goal
A replacement for Gemini or Siri that runs a local model only: any user can automate anything on their phone. V1 is the first step.

Versions (set by the user 2026-12-20):
- V1: local chatbot.
- V2: automate built-in apps: notes, calendar, alarm, messages, calls and any other built-in app.
- V3: automate third-party apps: WhatsApp, Instagram, YouTube and any installed app.

Not yet assigned to a version: default assistant and voice, automations that run on triggers.

Constraints:
- Google Play's policy bars using the AccessibilityService API for autonomous agents (checked 2026-12-20, verify before relying on it). V3 (and any built-in app without an official API) therefore implies distribution outside Play, or Android's AppFunctions where apps and permissions allow.
- The current small model makes argument mistakes; V2 and V3 need a measured accuracy bar first.
