# Vector store: preparing for an embedded vector database

Status: **prepared, not integrated.** The planned database ("Charms", the user's own embedded vector DB) is not in the app. Nothing below depends on it, and nothing here describes its API, because it has not been shared yet.

## What changed

Search by meaning used to be one class that embedded text, kept vectors in a file and compared them by brute force. It is now split in two:

| Part | File | Job |
|---|---|---|
| `SemanticIndex` | `core/.../SemanticIndex.kt` | Chooses which passages need a vector (new or edited), asks the `Embedder` for them, queries the store, maps hits back to passages |
| `VectorStore` | `core/.../VectorStore.kt` | Keeps vectors and finds the nearest ones. The one place a database plugs in |
| `FileVectorStore` | same file | The current brute-force store, saved to `index.txt`. Stays as the fallback and the reference |

`Embedder` also gained `modelId`. Vectors from different embedding models cannot be compared, so when the id changes the index empties itself and is rebuilt on the next search. Before this, switching embedding model would have compared unrelated numbers.

Behaviour for users is the same. An old `index.txt` is read as empty and rebuilt once.

## Rules any store must follow

These are written on the `VectorStore` interface and checked by `VectorStoreContract` (`core/src/test`):

- Runs on the device, no network calls.
- Stores only keys, hashes, vectors and a version tag. No passage text, labels or file paths. The index keys are hashes of passage ids, so deleting a note cannot leave its words in the index.
- `nearest` is best first with cosine scores, and a vector of another size scores 0.
- Writes are all or nothing.

## How to add the database

1. Write `CharmsVectorStore : VectorStore` in the app module.
2. Add `class CharmsVectorStoreTest : VectorStoreContract()` returning a fresh store from `create(reopenKey)`; all six contract checks must pass, including "data survives reopening".
3. In `KnowledgeTool`, replace `SemanticIndex(File(filesDir, "index.txt"), embedder)` with `SemanticIndex(CharmsVectorStore(...), embedder)`. Keep `FileVectorStore` as the fallback if the database fails to open.
4. Run `EmbedderDeviceTest` (flight beats recipe) on a device with the embedding model.
5. Add the database to `docs/SECURITY_REVIEW.md` (what it stores, where, whether it is encrypted at rest) and to the licence list.

## Open questions for the owner

- Where is the package, and which targets does it support: Android (JVM or native), iOS (Swift), or both? iOS has no search yet.
- Does it keep only vectors and keys, or can it hold the text too? The rule above says no text; say so if the database needs it.
- Is writing atomic after a crash, and can it be opened by one process only?
- Does it do its own nearest-neighbour search, and with which metric? The contract expects cosine.
- Licence, and size added to the app.

## Known limits of the current store

- It reads every vector into memory and compares all of them per query. Fine for a few thousand passages; this is the reason for a real database later.
- `SemanticIndex.search` still gathers every passage on each query and syncs before searching. Updating the index when a note is saved (instead of at search time) is a follow-up that needs the database first.
