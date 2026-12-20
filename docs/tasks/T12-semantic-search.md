# T12: Wire semantic search into the live build
Core is done: core/.../SemanticIndex.kt (Embedder, Passage, chunk, SemanticIndex), ModelCatalog entry
"embeddinggemma-2-740m" with Capability.EMBEDDING, ToolCatalog "knowledge.search". Do not edit core/.
1. app/src/main/kotlin/com/aura/app/llm/LiteRtEmbedder.kt: Embedder over com.google.ai.edge.litertlm.EmbeddingEngine
   (EmbeddingEngineConfig(modelPath, backend = Backend.CPU(), cacheDir = ...); initialize(); computeEmbedding(listOf(InputData.Text(t)),
   EmbeddingOptions(normalize = true))`.embedding`). Check real names with javap on the AAR. Task prompt prefixes for EmbeddingGemma:
   query = "task: search result | query: " + text; document = "title: none | text: " + text. Run off the main thread; closeable.
2. app/src/main/kotlin/com/aura/app/tools/FileTools.kt: an internal function listing text documents (path, content) from the
   persisted read grants, same depth/type rules, at most 200 files and 20000 chars each.
3. A knowledge.search tool in app/src/live: gathers passages from notes (NotesDb, add a list-all if missing), saved facts (only
   if memory enabled) and shared documents (chunked), runs SemanticIndex with cache File(filesDir,"index.txt"), returns the top 4 as
   "label: text" (text cut to 500 chars). Respect the stored policies: skip notes when notes.search is DENIED and documents when
   files.read_authorized_document is DENIED. Without the embedding model installed, fall back to simple word matching over the same
   passages and say "(word match)". Register it in the live MainActivity.
4. LiveStore: an embedding model must never become the active chat model (select, auto-select after download). Its RAM check
   stays. Load the embedder lazily, close it when the model is removed.
5. Models screen (app/src/main/.../ui/screens): no "use/select" action for a model with Capability.EMBEDDING; show it as
   installed. Check the demo MockStore still compiles and behaves.
6. Add app/src/androidTestLive/kotlin/com/aura/app/EmbedderDeviceTest.kt: skip (assumeTrue) unless
   /data/local/tmp/aura/embed.litertlm exists; assert a query about a flight ranks a flight passage above a recipe passage via
   SemanticIndex.
Compile with: JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew -q :app:compileDemoDebugKotlin :app:compileLiveDebugKotlin :app:compileLiveDebugAndroidTestKotlin
No git, no graphify, no installs, do not run device tests.
