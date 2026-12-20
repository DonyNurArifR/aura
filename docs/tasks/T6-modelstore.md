# T6: Model store
Implement `core/src/main/kotlin/com/aura/core/ModelStore.kt` so `core/src/test/kotlin/com/aura/core/ModelStoreTest.kt` passes.
The test is the specification; do not edit it or other existing files. JDK only (HttpURLConnection), no new dependencies.

    class ModelStore(private val dir: File) {
        fun file(a: ModelArtifact): File                 // dir/fileName
        fun isInstalled(a: ModelArtifact): Boolean       // file exists with the right length
        fun install(a: ModelArtifact): Flow<InstallState>   // cold flow on Dispatchers.IO
        fun remove(a: ModelArtifact)
    }

Download to fileName.part (resume with a Range header; restart if the server answers 200), check free space first
(dir.usableSpace against the remaining bytes), verify length and SHA-256, then rename. Emit Downloading at most once per
percent. Cancelling the collector must stop the download and keep the .part file. Failures are emitted as
InstallState.Failed with a short user-readable reason, never thrown (but rethrow CancellationException).
Run: JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew -q :core:test
No git, no graphify.
