# Chat feature parity: Claude, ChatGPT, Gemini

Written 2026-12-23 from what the three apps are known to offer (not from screenshots of each app today, so a
newer feature may be missing). Rule: copy patterns, not branding, and never at the cost of "stays on the device".

Status: **Done** (Android and iOS unless noted), **Next** (fits, not built yet), **Skip** (does not fit a local app, reason given).

## Conversation
| Feature | Status | Note |
|---|---|---|
| Streaming replies, stop button | Done | |
| Regenerate | Done | Replaces the reply; no side-by-side variants |
| Edit a sent message and resend | Done | Drops what followed, as the others do |
| Copy, read aloud | Done | |
| Share a chat | Done | Plain text via the share sheet |
| Scroll to latest | Done | |
| Markdown, code blocks, lists | Done | Code blocks have a Copy button |
| Long chats keep working (context management) | Done | Notes written by the model replace turns that no longer fit; kept with the chat |
| Per-model context size | Skip | Replay window is a fixed 6,000 characters. The engine's real limit comes from the model file and the catalog's `contextTokens` is not tied to it, so a bigger window would be a guess. Overflow already falls back to notes |
| Cut very long tool results before they go back to the model | Done | Capped at 3,000 characters with a "cut" note; the screen keeps the full result. Android only (iOS has no tools yet) |
| Model name in the header, tap to change | Done | |
| Load and unload a model | Done | Models: Use loads, Unload frees the memory and keeps the file, Remove deletes it |
| Switch model in the middle of a chat | Done | The next message goes to the new model with the earlier exchanges (or notes) as its start. A reply still being written is kept as it was. Tested on the emulator: Gemma, Qwen 3 0.6B, Gemma in one chat |
| Reply variants (1/2/3 pager) | Skip | Costs a second full generation on a phone |
| Branching from an earlier message | Skip | Edit-and-resend covers the common case |
| Suggested follow-up questions | Skip | Extra generation per reply; drains battery for little value |
| Thinking / reasoning display | Done | Reasoning is hidden; only the answer shows |

## Chats
| Feature | Status | Note |
|---|---|---|
| Chat list on the left, search, date groups | Done | |
| Rename, pin, delete | Done | |
| Temporary chat | Done | Nothing saved |
| Auto-generated titles | Done | After the first reply the model writes a 2 to 5 word title, only when nothing else is running; a new message cancels it; a title the user typed is never replaced. Settings > "Name chats for me" turns it off. Android only. Checked on the emulator: "Give me three tips for learning to play the guitar" became "Guitar learning tips" |
| Archive | Skip | Delete and pin cover it |
| Folders / Projects with shared instructions | Skip for now | Personalize holds global instructions; per-project is Next after V2 |
| Export all chats | Done | |
| Cloud sync across devices | Skip | Breaks "stays on the device" |

## Personalization
| Feature | Status | Note |
|---|---|---|
| Name and reply style | Done | |
| Memory across chats | Done (Android) | Settings, Memory: switch, add by hand, delete, forget all. AURA saves a fact only after you tap Allow. Facts go into each new chat's prompt as data about the user. iOS has no tool runner yet, so no memory there |
| Custom instructions text | Done | "How AURA should reply" is a free-text box, 500 characters |
| Theme and text size | Done | |
| App icon choice | Done | 15 designs plus one the user designs with the model |

## Input
| Feature | Status | Note |
|---|---|---|
| Voice dictation | Done (Android) | Tap the mic: records until you stop talking (or tap again), then Moonshine or Whisper on the device writes the text into the box for you to check. Without a voice model it uses the phone's own offline recogniser. Microphone only after the tap and never in the background; audio stays in memory |
| Spoken replies | Done (Android) | Kokoro voice on the device, or the phone's own offline voice. Settings > Speak replies, and the Read aloud button under each reply |
| Desktop app (Windows, macOS, Linux) | Done (macOS checked) | Chat, models, memory and notes in a window; see docs/DESKTOP.md. Windows and Linux installers are not built yet; voice and phone tools are not on desktop |
| Voice conversation mode | Done (Android, needs both voice models) | The chat box has a Start a conversation button. One tap, then: listen to one sentence, send it, read the reply aloud, listen again. Visible "Conversation on" bar with Stop. It ends by itself on silence, when an action is waiting for approval or the model fails (you have to look), after 20 turns, or when the app leaves the front. Microphone is closed while the reply is read and never opens in the background. Logic in `core` (`Conversation`, 12 tests) and a UI test with a pretend microphone; not tried with a real voice on a device |
| Image / file attachments | Skip for now | Vision path is untested, and file text must stay untrusted data |
| Camera, screen share | Skip | V3 territory |

## Online features
| Feature | Status | Note |
|---|---|---|
| Web search, browsing, deep research | Skip | Sends the user's words off the device |
| Image generation | Skip | Not feasible on-device at useful quality |
| Accounts, sign-in, subscriptions | Skip | No server |
| Artifacts / Canvas | Skip | |
| Code execution | Skip | "No arbitrary LLM-generated code execution" is a security rule |

## Agent (what Gemini and Siri do on a phone)
| Feature | Status | Note |
|---|---|---|
| Notes | Done | |
| Calendar, alarms, timers | Done | Android; iOS has no tool runner yet |
| Contacts, calls, messages | Done | Android; hand-off only, never sends by itself |
| Third-party apps | Next (V3) | |
| Per-tool permission screen | Done (Android) | Settings > Permissions: for every tool, Allow / Ask first / Off (reads) or Ask first / Off (changes, deletes, sends). The app switches in Settings still turn a whole app on or off. "Turn every tool off" at the bottom. Changing a permission stops what is running |
