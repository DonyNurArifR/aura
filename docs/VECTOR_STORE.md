# Vector store: Charms behind a `VectorStore` interface

Status: **Charms v1.6.2 is the vector store of the Android live build (minimum Android 13).** If Charms cannot start, the file store is used. iOS has no search yet.

Charms is the user's own embedded vector database (Apache-2.0): https://github.com/DonyNurArifR/charms (see its `docs/ANDROID.md`).

## Parts

| Part | File | Job |
|---|---|---|
| `SemanticIndex` | `core/.../SemanticIndex.kt` | Chooses which passages need a vector (new or edited), asks the `Embedder` for them, queries the store, maps hits back to passages |
| `VectorStore` | `core/.../VectorStore.kt` | Keeps vectors and finds the nearest ones. The one place a database plugs in |
| `FileVectorStore` | same file | Brute force, saved to `index.txt`. The fallback and the reference |
| `CharmsVectorStore` | `app/src/live/.../CharmsVectorStore.kt` | The same interface on Charms, in `files/charms` |
| `VectorStoreChecks` | `core/src/contract/kotlin` | Checks every store must pass. Plain Kotlin, so it runs in a JVM test (`FileVectorStoreTest`) and on a device (`CharmsVectorStoreTest`) |
| `LiveStore.vectorStore()` | `app/src/live/.../LiveStore.kt` | Opens Charms, or the file store if it fails to start; logs which one as `AuraSearch` |

`Embedder.modelId` names the embedding model. Vectors from different models cannot be compared, so when it changes the index empties itself and is rebuilt on the next search.

## What the app does with Charms

- Charms stores an id, a vector and a text per record. AURA stores **no text**: the text is empty. The id is 60 bits of a hash of the passage id, and the passage id hash and the text hash are kept as metadata `k` and `h`. Deleting a note or fact therefore leaves nothing readable behind, and the next search removes its vector. The vectors themselves keep the meaning of the text and some methods can recover part of it, so the index is as sensitive as the notes (see `docs/SECURITY_REVIEW.md`, review 2, #14).
- Charms has no "list all ids" call. The store lists everything with a search for `topK = count`, which Charms returns in full.
- `bitWidth = 4` (best recall). The quantiser is not calibrated yet; Charms says calibrating on at least 256 vectors improves recall. Follow-up.
- Scores are Charms' quantised inner products: close to cosine for unit vectors (the embedder normalises), not exact.
- `put` replaces an entry by deleting and adding it again (two steps). A crash between them loses that one vector; the next sync embeds it again.
- `durable = true`: each write is synced before it returns.

## Android 13 is the minimum

Charms is built for API 33, so AURA's `minSdk` is 33 (Android 13 and newer; decided 2026-12-24). The earlier plan to keep Android 12 with a fallback was dropped. The file store is still the fallback if Charms fails to start on a phone (library fails to load, folder locked, data unreadable).

## Where the library comes from

`app/libs/charms-android-1.6.2.aar` is the file from the Charms v1.6.2 release. Its SHA-256 is `371e3c93cdd8a438029874f98fa51463de6245de1ab3b1cdfa5bbc24da3d8d89`, equal to the release's `SHA256SUMS.txt`. Charms reaches its native code through JNA (`net.java.dev.jna:jna:5.16.0`, Apache-2.0 or LGPL-2.1). Both are in the live flavor only; the demo build has no search. The release build keeps `uniffi.charms_mobile.**` and `com.sun.jna.**` from R8 (`proguard-rules.pro`). arm64 only, as the rest of the app (the .so adds about 2.2 MB).

## How it was checked

- `core`: the six `VectorStoreChecks` on `FileVectorStore`, plus index tests (re-embedding, model change, any store).
- Emulator, Android 16, real Charms: the six checks, a `SemanticIndex` run (flight beats rent, removed passages never return, no passage text in the folder, model change rebuilds), and the real EmbeddingGemma 2 model ranking flight, recipe and rent passages correctly.
- Emulator, signed **release** build (R8 on, not debuggable): a note was saved through the app, then `knowledge.search` found it from "when do I fly" and the log said `Vector store: Charms`.
- Not checked: a real phone, a large index (thousands of passages), battery, the speed of the first search after install (the model loads and every passage is embedded once).

## Things found along the way

- `knowledge.search` had been left unregistered since V1 shipped as a chat only, and its tool group had no switch. It is registered now and allowed when notes or memory are on; the tool still skips any source whose own tool is off. Small chat models often pick `notes.search` (word match) over `knowledge.search`. Making the better one win is a prompt or tool-design question, not done.
- The Models screen hid the embedding model, so nobody could install it. It now has a **Search** section with Get and Remove (no Use, since it cannot chat).

## Score cut-off

A nearest-neighbour search always returns something, so each `Embedder` has a `minScore` and weaker matches are dropped. For EmbeddingGemma 2 (exact scores and Charms' quantised scores agree within about 0.02), measured on a small set of notes and questions on 2026-12-24:

| | Scores |
|---|---|
| Question about the note's topic, best hit | 0.70 to 0.78 |
| Unrelated question, best hit | 0.50 to 0.68 |

AURA uses **0.65**: it prefers one extra note over a missed one. This is tuned on about a dozen questions in English, not a benchmark. Other embedding models need their own number.

`notes.search` also uses it: word matches first, then notes found by meaning (`meaningNotesSearch`), because the chat models often pick "Search your notes" over `knowledge.search`. Checked on the emulator: "when do I fly" finds a note that says "flight ... leaves" through `notes.search`. A model-written query that is very short may still score under the cut-off.

## Follow-ups

- Calibrate the quantiser once there are 256 or more vectors.
- Update the index when a note is saved, not at search time.
- Test on a real phone.
- Add Charms to the licence list. Security: see `docs/SECURITY_REVIEW.md`, review 2, #14 and #18.

## Rules any store must follow

Written on `VectorStore` and checked by `VectorStoreChecks`:

- Runs on the device, no network calls.
- Stores only keys, hashes, vectors and a version tag. No readable passage text, labels or file paths (vectors still carry meaning).
- `nearest` is best first; scores are inner products, equal to cosine because vectors are unit length.
- One vector size per store; after `clear` the size may change.
- Writes are all or nothing as far as the database allows (see `put` above).

## Charms 1.4 to 1.6 (checked 2026-12-25)

Moved from 1.3.1 to 1.6.1. No change to the AURA code was needed; the Kotlin API AURA uses is the same.

- **Checked:** the AAR matches the release's `SHA256SUMS.txt`. The arm64 native library links only libc, libdl and libm, imports the same 83 symbols as 1.3.1, has no socket calls and nothing that runs programs. `CharmsVectorStoreTest` (the shared store checks and the `SemanticIndex` run) passes on the Android 16 emulator. An index written by 1.3.1 was kept in place across an app upgrade, then read, searched, edited and emptied by 1.6.1 (a temporary probe test, not kept).
- **`keep_vectors` (new in 1.6.0): not used, on purpose.** It stores each original float vector next to the quantised one and reranks exactly. Our index holds a few hundred passages, where 4-bit search is already accurate, and the original vectors would be a more faithful copy of the meaning of the user's notes than the quantised ones, which makes review 2 #14 worse. Revisit only if the index grows to tens of thousands of passages and recall is measured to fall.
- **Faster filtered search (1.5.2), crash and damage tests (1.5.2), repair and quarantine (1.6.x):** nothing to adjust. AURA does not filter. The quarantine would hold removed records, which carry empty text here.
- **iOS and macOS libraries (1.4.0, 1.5.0):** `Charms-ios-<version>.xcframework.zip` with a Swift API (iOS 17, macOS 14). iOS search is possible now but AURA's iOS app has no embedding model yet, so it waits for that.
- **Desktop (Windows, macOS, Linux):** Charms has no JVM library: it ships Python wheels and Swift/Kotlin-Android libraries. The desktop app therefore uses the file store (`FileVectorStore`, pure Kotlin, `index.txt` in the data folder), which is exact and fast enough at this size. Search by meaning on desktop was added on 2026-12-26 (see below). Move it to Charms if Charms ships a JVM library.
- **Calibration:** still open. Charms advises calibrating on at least 256 vectors before a large ingest; AURA ingests a few passages at a time.

**1.6.2 (same day):** only the Python package was renamed to `charms-db` and version numbers moved; the Android library has no code change. Hash matches `SHA256SUMS.txt`, the native library has the same 83 imports, only libc, libdl and libm, and no sockets. `CharmsVectorStoreTest` passes again.

## Search by meaning on desktop (2026-12-26)

The phone and desktop share one implementation of notes search by meaning (`MeaningSearch.kt`: `MeaningSearchHost`, `notePassages`, `meaningNotesSearch`, `wordMatch`, the 0.65 cut-off). Each store supplies its own embedder (`LiteRtEmbedder`, the same class on both, built on the `EmbeddingEngine` in the LiteRT-LM JVM library) and vector store (Charms or the file store on the phone, the file store on desktop). `knowledge.search` has a desktop version that covers notes and saved facts; shared documents are a phone feature.

Checked on macOS arm64 with the real EmbeddingGemma 2 model: "when do I fly" finds the note "My flight to Tokyo leaves at 9am", an unrelated query finds nothing, and both also pass with all outbound network blocked. Windows and Linux were not run.
