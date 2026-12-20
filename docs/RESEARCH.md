# AURA Research Notes

Date of research: 2026-12-20. Scope: model catalog, LiteRT-LM Kotlin API, Android platform constraints.
Legend: **V** = verified against a fetched source in this session. **UNVERIFIED** = not confirmed; do not rely on it without checking.

## 0. Sources

| ID | Source | What it gave |
|---|---|---|
| S1 | https://github.com/google-ai-edge/gallery/tree/main/model_allowlists | Allowlist versions; latest numbered file is `1_0_25.json` (listing via GitHub API) |
| S2 | https://raw.githubusercontent.com/google-ai-edge/gallery/main/model_allowlists/1_0_25.json | Model entries (file has trailing commas; not strict JSON) |
| S3 | https://huggingface.co/api/models/{repo}?blobs=true | Gated flag, license tag, file list with sizes, LFS sha256 (V) |
| S4 | https://huggingface.co/{repo}/resolve/{commit}/{file} (HEAD) | `x-linked-size` and `x-repo-commit` for pinned commits (V) |
| S5 | https://raw.githubusercontent.com/google-ai-edge/LiteRT-LM/main/docs/api/kotlin/getting_started.md | Kotlin API, tool calling, GPU/NPU, manifest (V, via summarizer; see caveat §2) |
| S6 | https://dl.google.com/dl/android/maven2/com/google/ai/edge/litertlm/litertlm-android/maven-metadata.xml | Maven versions (V) |
| S7 | https://developer.android.com/identity/providers/calendar-provider | Calendar permissions, INSERT/EDIT intents (V) |
| S8 | https://developer.android.com/identity/providers/contacts-provider/retrieve-names | READ_CONTACTS, ContactsContract usage (V) |
| S9 | https://developer.android.com/training/package-visibility/use-cases | `<queries>` rules (V) |
| S10 | https://developer.android.com/develop/background-work/services/fgs/service-types | FGS types, permissions, timeouts (V) |
| S11 | https://developer.android.com/guide/topics/providers/document-provider | SAF intents and roles (V) |
| S12 | https://developer.android.com/reference/android/content/Intent#ACTION_DIAL | Reference page truncated before permission text (partial) |
| S13 | https://faq.whatsapp.com/5913398998672934 | wa.me click-to-chat format (V) |
| S14 | https://developers.facebook.com/documentation/business-messaging/whatsapp/about-the-platform | Cloud API scope: business accounts (V, indirect) |

## 1. Google AI Edge Gallery model catalog

Source of truth: S2 (`model_allowlists/1_0_25.json`, highest-numbered allowlist on `main`, S1). Sizes and commits for Gemma 4 were checked against pinned HF commits (S4). Unauthenticated HF returns 401 for gated repos, so their pinned sizes are UNVERIFIED (allowlist value only).

### 1a. LiteRT-LM LLM models

| Name (allowlist) | HF repo | File | Pinned commit | Size bytes | Min RAM GB | Vision | Audio | Tool calling | Accelerators (default) | Context | License | HF gated |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| Gemma-4-E2B-it | litert-community/gemma-4-E2B-it-litert-lm | gemma-4-E2B-it.litertlm | 6e5c4f1e395deb959c494953478fa5cec4b8008f | 2588147712 (V S4) | 8 | yes | yes | UNVERIFIED | gpu,cpu (vision: gpu) | 32000 (allowlist maxContextLength) | apache-2.0 (V S3) | no (V S3) |
| Gemma-4-E4B-it | litert-community/gemma-4-E4B-it-litert-lm | gemma-4-E4B-it.litertlm | 28299f30ee4d43294517a4ac93abd6163412f07f | 3659530240 (V S4) | 12 | yes | yes | UNVERIFIED | gpu,cpu (vision: gpu) | 32000 | apache-2.0 (V S3) | no (V S3) |
| Gemma-3n-E2B-it | google/gemma-3n-E2B-it-litert-lm | gemma-3n-E2B-it-int4.litertlm | ba9ca88da013b537b6ed38108be609b8db1c3a16 | 3655827456 (allowlist; HEAD file size matches, V S3) | 8 | yes | yes | UNVERIFIED | cpu,gpu | 32K total input (HF page) | gemma (V S3) | **yes, manual accept** (401 unauth, V) |
| Gemma-3n-E4B-it | google/gemma-3n-E4B-it-litert-lm | gemma-3n-E4B-it-int4.litertlm | 297ed75955702dec3503e00c2c2ecbbf475300bc | 4919541760 (allowlist; HEAD matches, V S3) | 12 | yes | yes | UNVERIFIED | cpu,gpu | 32K (HF page) | gemma | **yes, manual accept** |
| Gemma3-1B-IT | litert-community/Gemma3-1B-IT | gemma3-1b-it-int4.litertlm | 42d538a932e8d5b12e6b3b455f5572560bd60b2c | 584417280 (allowlist; HEAD matches, V S3) | 6 | no | no | no | gpu,cpu | UNVERIFIED | gemma | **auto** (401 unauth, V) |
| TinyGarden-270M (FunctionGemma FT) | litert-community/functiongemma-270m-ft-tiny-garden | tiny_garden_q8_ekv1024.litertlm | c205853ff82da86141a1105faa2344a8b176dfe7 | 288964608 (allowlist; HEAD matches, V S3) | 6 | no | no | yes (function-calling model; V S5) | cpu | 1024 (filename ekv1024) | gemma | **auto** (401) |
| MobileActions-270M (FunctionGemma FT) | litert-community/functiongemma-270m-ft-mobile-actions | mobile_actions_q8_ekv1024.litertlm | 38942192c9b723af836d489074823ff33d4a3e7a | 288964608 (allowlist; HEAD matches, V S3) | 6 | no | no | yes (function-calling; V S5) | cpu | 1024 | gemma | **auto** (401) |
| EmbeddingGemma-2 (embedding) | litert-community/embeddinggemma-2-740m-litert-lm | embeddinggemma-2-740m.litertlm | 86b903a293f96d042bb92e1b7af333d94114458f | 484622336 (V S4) | not set | n/a | n/a | n/a | gpu,cpu | n/a | apache-2.0 | no |

Notes:
- Gemma 4 allowlist entries have `updatableModelFiles`: E2B `7fa1d78…` = 2583085056 bytes (V S4); E4B `9695417f…` = 3654467584 bytes (V S4). Current HF `main` E2B file = 2481831936 (V S3), so the allowlist pins an older commit. **Decision: pin the commit hash, not `main`.**
- Gemma 4 allowlist lists capabilities `llm_thinking`, `speculative_decoding`; tool calling is not flagged. HF page (S3-era summary) names tool calling generically. Treat Gemma 4 tool calling as UNVERIFIED until tested.
- Only FunctionGemma models are explicitly documented as tool-calling examples in S5.

### 1b. Non-LLM models in the same allowlist (for voice / embeddings; not MVP LLM)

| Name | HF repo | File | Commit | Size bytes | Min RAM GB | License | Gated |
|---|---|---|---|---|---|---|---|
| Kokoro 82M (TTS) | litert-community/Kokoro-82M | kokoro_int8_gpu_fp16.litertlm | 81e43a025bccabcbbd487f08bc3ebd65b5fc7295 | 294750530 (V) | 4 | apache-2.0 | no |
| PocketTTS 100M (TTS) | litert-community/pocket-tts | pocket_tts_int8.litertlm | bca93d6756489f9403f94d66826cfa65f80023a1 | 760061960 (V) | 4 | cc-by-4.0 | no |
| Phonon 31M (TTS) | litert-community/phonon-31m-en | phonon_int8.litertlm | 5831f6fe488a37eae179c2a22bb297f9bc175a5c | 87205888 (V) | 4 | apache-2.0 | no |
| Parakeet TDT 0.6B (ASR) | litert-community/parakeet-tdt-0.6b-v3 | parakeet_tdt_0.6b_v3_5s_i8_stateful.litertlm | 3ce205aa928f443f423214195cfe83ebe4802826 | 614588752 (V) | 4 | cc-by-4.0 | no |
| ML Kit TTS / ASR | system-managed | system-managed | — | 0 | — | — | — |

Caveat: for gated repos (Gemma 3n, Gemma3-1B, FunctionGemma) the pinned-commit size could not be checked (401). Allowlist sizes for those match HEAD sizes where HEAD was readable, so they are likely correct but UNVERIFIED.

### 1c. Gating implications for AURA

- Gemma 4 (E2B/E4B) and all TTS/ASR/embedding entries: **no auth token needed** (V S3).
- Gemma 3n, Gemma3-1B, FunctionGemma: **HF account + license acceptance required**. App needs a user-supplied HF token or must link out. Do not ship a token in the app.
- Downloads must verify size (and ideally LFS sha256 from S3) before install.

## 2. LiteRT-LM Android Kotlin API

### 2a. Dependency

| Item | Value | Source |
|---|---|---|
| Artifact | `com.google.ai.edge.litertlm:litertlm-android` | S5 (V) |
| Latest release | **0.21.0** (`<release>`, lastUpdated 2026-12-17) | S6 (V) |
| Docs suggestion | `latest.release` (not reproducible) | S5 |
| Kotlin requirement | 0.17.0–0.18.1 need Kotlin ≥ 2.3; 0.16.1 needs Kotlin ≥ 2.2 | S5 (V) |
| minSdk | not stated in docs | **UNVERIFIED** (check AAR manifest) |

Decision: pin `0.21.0` in `libs.versions.toml`. Re-check Kotlin requirement for 0.21.0 (not in S5; UNVERIFIED).

Gradle (from S5): `implementation("com.google.ai.edge.litertlm:litertlm-android:<version>")`

### 2b. Engine and Conversation

Snippets as returned from S5 (summarizer output; compare with the source before committing code):

```kotlin
val engineConfig = EngineConfig(
    modelPath = "/path/to/your/model.litertlm", // Replace with your model path
    backend = Backend.CPU(), // Or Backend.GPU() and Backend.NPU("...")
```
```kotlin
val engine = Engine(engineConfig)
engine.initialize()
```
```kotlin
val conversation = engine.createConversation(conversationConfig)
// or: engine.createConversation()
```

- `engine.initialize()` can take ~10 s: call off the UI thread (S5).
- Snippet truncated in fetch; `EngineConfig` extra params (visionBackend, audioBackend) are named in S5 but full signature UNVERIFIED.

### 2c. Streaming

```kotlin
conversation.sendMessageStream("What is the capital of France?")
    .catch { ... } // Error during streaming
    .collect { print(it.toString()) }
```

`sendMessageAsync` is deprecated in favor of `sendMessageStream` (S5, V).

### 2d. Tool calling

- Define tools by implementing `ToolSet` and annotating with `@Tool` / `@ToolParam`; supported param types: `String`, `Int`, `Boolean`, `Float`, `Double`, `List` of these (S5, V).
- Alternative: implement `OpenApiTool` (`getToolDescriptionJsonString()`, `execute(paramsJsonString)`).
- Register via `ConversationConfig(tools = listOf(tool(SampleToolSet())))` (S5).
- **Default: automatic.** LiteRT-LM executes tool calls and feeds results back (S5, V).
- **Manual mode** (app runs the tool): set `automaticToolCalling = false` in `ConversationConfig`. Then:
  1. read `responseMessage.toolCalls`
  2. execute each tool in app code
  3. build `Content.ToolResponse(toolCall.name, toolResponseJson)` list
  4. `Message.tool(Contents.of(toolResponses))` and `conversation.sendMessage(...)` (S5, V)
- **AURA implication:** use manual mode. Permission engine + approval workflow must sit between step 1 and step 2. Automatic mode would run native actions without approval.
- Tool-capable models: docs cite FunctionGemma as the example (S5). Gemma 4 tool support UNVERIFIED.

### 2e. Multimodal input

- `Content.ImageFile(path)`, `Content.ImageBytes`, `Content.AudioFile`, `Content.AudioBytes` exist (S5, V).
- Enable with `visionBackend` / `audioBackend` in `EngineConfig` (S5, V). Exact types UNVERIFIED.

### 2f. Accelerators and manifest

- GPU: `backend = Backend.GPU()`. NPU: `Backend.NPU(nativeLibraryDir = context.applicationInfo.nativeLibraryDir)` when vendor libs are bundled (S5, V).
- Default backend on Android is CPU when `backend` is omitted (S5, V).
- GPU manifest entries inside `<application>` (S5, V):

```xml
<uses-native-library android:name="libvndksupport.so" android:required="false"/>
<uses-native-library android:name="libOpenCL.so" android:required="false"/>
```

- Engine init and inference are CPU/GPU heavy: run on a background dispatcher, never the main thread.

## 3. Android platform constraints

### 3a. Calendar (S7, V)

| Need | Mechanism | Permission |
|---|---|---|
| Read events | `CalendarContract.Instances` query with begin/end range in URI | `READ_CALENDAR` |
| Insert / update / delete | `ContentResolver` on `Events.CONTENT_URI` | `WRITE_CALENDAR` |
| Create event, user confirms | `Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)` with `EXTRA_EVENT_BEGIN_TIME` / `EXTRA_EVENT_END_TIME` | none |
| Edit existing event | `Intent.ACTION_EDIT` with event URI | none |

Docs recommend the INSERT/EDIT intent over direct writes for non-calendar apps (S7).

Manifest: `<uses-permission android:name="android.permission.READ_CALENDAR" />` (+ WRITE_CALENDAR if writing).

### 3b. Contacts (S8, V; intents S7/S12 partial)

- Read: `READ_CONTACTS`. Query `ContactsContract.Contacts.CONTENT_URI` or `Contacts.CONTENT_FILTER_URI` with `Uri.encode(search)` (S8, V).
- Add contact: `ACTION_INSERT` on contacts (no permission needed) (S8 mentions `ACTION_INSERT` for insert; exact extras UNVERIFIED).
- Use `CursorLoader` or background coroutine; never on main thread (S8).

### 3c. Placing calls

| Intent | Permission | Behavior | Source |
|---|---|---|---|
| `ACTION_DIAL` with `tel:` URI | none | opens dialer, user taps call | S12 summary; secondary sources (Stack Overflow thread) — **partially verified** |
| `ACTION_CALL` with `tel:` URI | `CALL_PHONE` (runtime) | places call directly; cannot be used for emergency numbers | S12 summary (V for emergency restriction); CALL_PHONE link is secondary-source |

**Decision: use `ACTION_DIAL`.** No runtime permission, user confirms. Only use `ACTION_CALL` if a later requirement needs hands-free calling, and gate it behind an approval.

### 3d. WhatsApp

| Capability | Method | Source |
|---|---|---|
| Open chat with a number, optional prefilled text | `https://wa.me/<number-with-country-code>?text=<urlencoded>` (digits only, no `+`, spaces, parentheses) | S13 (V) |
| Share text/file into WhatsApp | `ACTION_SEND` intent, optionally `setPackage("com.whatsapp")` | Android intent docs (not re-fetched; package name UNVERIFIED here) |
| Read incoming messages | **Not supported**: no public API for personal accounts. Cloud API is for business accounts (S14, V indirect) | inference from S14 |

- Package visibility: `startActivity` needs no `<queries>` entry; `resolveActivity` / `queryIntentActivities` need it (S9, V).
- Decision: AURA may only **send** via WhatsApp with user confirmation. Do not attempt notification scraping or accessibility-based reading; flag as a policy risk in the spec.

### 3e. Files (SAF) (S11, V)

| Need | Intent | Notes |
|---|---|---|
| Pick a file, persistent access | `ACTION_OPEN_DOCUMENT` | use when app edits/keeps document access |
| Import a copy | `ACTION_GET_CONTENT` | app gets copy, no persistent access |
| Pick a folder | `ACTION_OPEN_DOCUMENT_TREE` (API 21+) | for folder-scoped tools |
| Keep access across reboots | `takePersistableUriPermission(uri, FLAG_GRANT_READ_URI_PERMISSION)` | call name from memory; UNVERIFIED here |

Doc IDs are persistent across reboots (S11, V). Sharing a content URI to another app needs `FLAG_GRANT_READ_URI_PERMISSION` on Android 11+ (S9, V).

Do not request `MANAGE_EXTERNAL_STORAGE`; SAF covers file tool needs.

### 3f. Package visibility (S9, V)

- Targets API 30+: any `resolveActivity` / `queryIntentActivities` check for another app needs a `<queries>` entry.
- Example from S9 (V):

```xml
<queries>
  <intent>
    <action android:name="android.intent.action.VIEW" />
    <category android:name="android.intent.category.BROWSABLE" />
    <data android:scheme="https" />
  </intent>
</queries>
```

- AURA needs `<queries>` for each target app it checks (WhatsApp, Calendar, Dialer if checked). Keep the list minimal (privacy/policy).

### 3g. Background execution and long inference (S10, V)

| Type (manifest value) | Permission | Prereq | Fit for AURA |
|---|---|---|---|
| `dataSync` | `FOREGROUND_SERVICE_DATA_SYNC` | none | model download; import/export; file processing. Not allowed to start from `BOOT_COMPLETED` on Android 15+ |
| `specialUse` | `FOREGROUND_SERVICE_SPECIAL_USE` + `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE">` | none | on-device LLM inference (no standard type fits); Play review required |
| `shortService` | `FOREGROUND_SERVICE` only | ~3 min limit | short jobs only, not inference |
| `mediaProcessing` | `FOREGROUND_SERVICE_MEDIA_PROCESSING` | time-shared limit (6 h of each 24 h per S10) | not a fit |

- Android 14+ (API 34): every FGS must declare a type (S10, V).
- Play Console must declare FGS types for targets on Android 14+ (S10, V).
- Long inference must run in a foreground service with a notification to survive backgrounding; UNVERIFIED whether `dataSync` has a fixed timeout on Android 15+ (not in fetched text).

Decision: download = `dataSync`; inference = `specialUse` with subtype property; both show an ongoing notification. Confirm with Play policy before release.

## 4. Key decisions affected

| # | Decision | Basis |
|---|---|---|
| D1 | Default model: Gemma-4-E2B-it pinned to `6e5c4f1e…`; E4B optional for ≥12 GB devices | §1a |
| D2 | Pin every HF download to commit hash; verify size (and LFS sha256 where available) | §1a, S3/S4 |
| D3 | Gated models (Gemma 3n, Gemma3-1B, FunctionGemma) need user HF login; not bundled | §1c |
| D4 | Pin `litertlm-android:0.21.0`; do not use `latest.release` | §2a, S6 |
| D5 | Tool calls run in manual mode (`automaticToolCalling = false`); the app's permission engine gates every tool | §2d |
| D6 | Tool-calling model choice needs a device test; FunctionGemma is the documented example | §2d, §1a |
| D7 | Calls via `ACTION_DIAL`; `CALL_PHONE` avoided | §3c |
| D8 | WhatsApp: send-only via `wa.me` / share intent; no message reading | §3d, S13/S14 |
| D9 | Files via SAF only | §3e |
| D10 | Foreground service types: `dataSync` (download), `specialUse` (inference) | §3g |

## 5. Unverified items (do not build on these without checking)

- LiteRT-LM `minSdk` and 0.21.0 Kotlin version requirement.
- Gemma 4 tool-calling support.
- Exact `EngineConfig` / `ConversationConfig` field names beyond those quoted.
- Context length for Gemma3-1B and FunctionGemma (only file-name hints).
- Pinned-commit sizes for gated repos (401 unauthenticated).
- Exact `ACTION_DIAL` / `ACTION_CALL` permission text (primary page truncated; secondary sources agree).
- `com.whatsapp` package name for targeted share.
- Android 15+ `dataSync` timeout.
