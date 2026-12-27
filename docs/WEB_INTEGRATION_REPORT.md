# Web tools: marauders-scrape in AURA (report, 2026-12-27)

Branch `feat/web-tools-marauders`. Android only. Off by default. Not merged.

## What was built

- **Two tools**, `web.search(query)` and `web.read_page(url)`, in `ToolCatalog` (now 21 tools). Both are `SideEffect.READ` with a new `network` flag. `PolicyEngine` turns any stored policy except "denied" into **ask** for a network tool, so "allow" and "read only" cannot make a request silent. The approval card shows the exact words and the host the search goes to, or the exact address and its host.
- **Grounding.** `url` is in the `grounded` set. `AgentRuntime` keeps the addresses that `web.search` results printed as `url: ` lines in this conversation (`toolUrls`) and rejects any other `url` before it reaches the user. A result's title and snippet are cut to one line, so they cannot forge a `url: ` line. Text from a page never adds to the set.
- **Core (no Android, no native code):** `WebSource` interface, `WebSearchTool`, `WebReadPageTool`, `WebText` (cleaning and size caps), `WebSearchAddress` (the user's template must be `https://` with `{query}` once, no password).
- **Native:** the pinned submodule `third_party/marauders-scrape` is built to `libmarauders_ffi.so` by `scripts/build-web-lib.sh` (cargo-ndk, `--locked`, stripped, 16 KB alignment and SONAME checked, copied to `app/src/live/jniLibs/arm64-v8a/`). A small C++ bridge in `app/src/main/cpp` (CMake, live flavor only) calls `mm_config_*`, `mm_fetch`, `mm_extract_json` and the result getters, and frees every handle. Strings cross JNI as UTF-8 bytes. `WebTools.kt` holds the Kotlin side (`MaraudersWebSource`).
- **Settings:** "Let AURA search the web" (off by default, saved as `web` in `state.json`), a "Search address" screen, a "Web" group in Permissions, and a Settings footer that names the network use when the switch is on. The system prompt changes only when the web tools are offered; with the switch off it is byte for byte what it was (`SystemPromptTest`).
- **Docs:** `SECURITY.md`, `PROJECT.md`, `TASKS.md`, `TESTING.md`, `docs/THIRD_PARTY.md` (pinned commit, build, licence files copied to `docs/third-party/`), `docs/SECURITY_REVIEW.md` (review 5, items 20 to 26), the in-app notices list.

## Decisions (each was open in the brief; the default was taken)

| Decision | Why |
|---|---|
| Page text comes from a CSS schema (`title`, and `h1, h2, h3, p` as a list) through `mm_extract_json` | The C ABI has no `main_content` (it exists in the Rust core and in Python only). Not changed: the submodule is pinned and untouched. Cost: list items are left out (menus are `li`, so this also keeps them out), and a page with no `p` tags reads as empty. Upstream follow-up: export `mm_main_content`. |
| Network tools always ask, even when the user stored "allow" | "No silent external data transfer." |
| Search address must be `https://` | The words must not travel in the clear. |
| The guards apply to the search address too | The brief keeps SSRF on without exceptions, so a private self-hosted SearXNG is refused (open item 23). |
| Only addresses from `web.search` ground `url`, not addresses the user typed | The brief says so. A user-typed address is a natural extension; it is not added. |
| `cookies=false`, no proxy key ever set, `retries=1`, 20 s total timeout, redirects 5, body 64 KiB to 2 MiB | The brief forbids cookie use and proxies. The library's default has cookies on; AURA turns them off. |
| Own user agent `AURA/2.0 (+https://github.com/DonyNurArifR/aura)` | Sites can see who is asking. |
| Requests run one at a time, at least 1 s apart per host, in Kotlin as well as in the library | The library may keep spacing per call only; this keeps the promise either way. |
| The tool caps a page at 6000 characters; the runtime still sends the model at most 3000 of any result | `MAX_RESULT_CHARS` protects small models' context. Raising it for one tool was not decided here. |
| Prebuilt library committed, as the voice libraries are | Same practice as `docs/VOICE_SECURITY_AUDIT.md`. The Gradle build does not run cargo. |
| `abiFilters arm64-v8a` for every live build, not only release | The prebuilt libraries are arm64 only. An x86 emulator cannot run the live build. |

## Commands and results

| Command | Result |
|---|---|
| `./gradlew -q :core:test` before any change | passed |
| `cargo test -p marauders-ffi` in the submodule before any change | 3 + 17 + 1 + 1 passed |
| `./gradlew -q :core:test :app:testLiveDebugUnitTest :app:testDemoDebugUnitTest :desktop:test --no-build-cache` after the change | core 177, live 43, demo 41, desktop 17 (2 skipped, as before); 0 failures, 0 errors |
| of which new: `WebToolsTest` | 22 pass |
| of which new: `MaraudersWebSourceTest` | 10 pass (live and demo) |
| of which new: `RuntimePolicyTest` web cases | 3 added, 9 in the file pass |
| `cargo test -p marauders-ffi` after the change | same 22 passed |
| `cargo ndk -t arm64-v8a -P 33 build --release --locked -p marauders-ffi` (cross-compile) | succeeded, 23.8 s |
| `scripts/build-web-lib.sh` | succeeded; 8,531,000 bytes; LOAD alignment 0x4000; SONAME `libmarauders_ffi.so`; needs only libc, libm, libdl |
| `scripts/test-web-bridge.sh` (real library built for this Mac, C++ bridge) | passed: 9 private or local addresses refused as `ssrf_blocked`, non-http schemes are errors, extraction drops scripts and menus |
| `./gradlew :app:assembleLiveDebug :app:assembleDemoDebug` | succeeded; live APK has `libaura_web.so` (16 KB aligned, needs `libmarauders_ffi.so` by name) and `libmarauders_ffi.so`; demo APK has neither |
| `connectedLiveDebugAndroidTest ... WebNativeDeviceTest` on an arm64 Android 16 emulator | 4 pass, 0 failures |

SHA-256 of the committed library: `682ad596e14b00602f94886b8196d5d720a42f44dfa350085d528599c25c55ba` (built from submodule commit `62c83834b9aeb869cdb5b031fa00572d7b645e17`). A rebuild on another machine will differ.

## Read against the constraints

1. On device only: yes. No proxy, no cloud extraction, no LLM extraction, no Python on the phone.
2. Off by default, offline unchanged: `Settings.useWeb=false`; with it off every `web.*` tool is denied and not offered; the demo build contains no native web code. `RuntimePolicyTest` and `SystemPromptTest` cover it.
3. PolicyEngine decides, ask by default: yes, and a stored "allow" is still an ask.
4. Grounded `url`: yes (`WebToolsTest`: invented address, address planted in a page, address forged in a title).
5. Web text is data: cleaned, capped, labelled; the model's reply is not trusted to behave (open item 20).
6. Refusals: no CAPTCHA, evasion, spoofing, login, cookies, proxy or form. A stop comes back as the tool result and is not retried (`WebToolsTest`, `MaraudersWebSourceTest`).
7. Success only on a found result: a `Failure` for every stop, error, empty page or bad status.
8. Model download code and offline paths: not touched.
9. No network on the main thread; no `Log` calls in the new code.

## What was not verified

- **No real search address, website or phone.** Nothing fetched a real page. TLS to a real site, DNS, redirects, robots.txt handling and page text from real sites were never run on this build.
- **No model run with the new prompt and tools.** I did not load a model, so I do not know whether a small model asks for a search sensibly or copies an address exactly.
- **SSRF:** only the nine address forms in the table above. Not run: names that resolve to private addresses, redirects to private addresses, IPv4-mapped IPv6, decimal or octal forms.
- **The native test on the emulator** covers loading, the JNI bridge and the guard; not the network path.
- **iOS and desktop:** out of scope. Desktop never offers the web tools (its tool list is an allow-list). iOS has no tools yet.
- **Release build:** R8 and the JNI methods were not run in a release build.
- Whether Google Play accepts a network-capable agent tool: not checked.

## Follow-ups

- Export `mm_main_content` from the marauders C ABI and use it instead of the CSS schema.
- A per-host consent for a private self-hosted search address.
- Measure with a real model: does it ask sensibly, is it steerable by page text.
- Cancel an in-flight request (needs a cancel entry point in the library).
- iOS version (the library has C ABI and Swift can call it; needs an iOS build of the Rust core).
- Decide whether the runtime's 3000-character model cap should be higher for `web.read_page`.
- Allow an address the user typed in the request to ground a read.
