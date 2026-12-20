package com.aura.core

/** Where a model file comes from and how to prove we got the right one. Pinned by commit. */
data class ModelArtifact(val url: String, val sha256: String, val sizeBytes: Long, val fileName: String)

data class CatalogEntry(val info: ModelInfo, val artifact: ModelArtifact)

/** Only models AURA has a verified artifact for. Sizes and hashes read from Hugging Face on 2026-12-20. */
object ModelCatalog {
    private fun hf(repo: String, commit: String, file: String) = "https://huggingface.co/$repo/resolve/$commit/$file"

    private fun gemma(id: String, label: String, repo: String, commit: String, size: Long, sha: String, ramGb: Int, note: String): CatalogEntry {
        val file = "$id.litertlm"
        return CatalogEntry(
            ModelInfo(
                id, label, "Gemma", size, ramGb, 32_000,
                setOf(Capability.TEXT, Capability.TOOL_CALLING), "Apache-2.0", note,
            ),
            ModelArtifact(hf(repo, commit, file), sha, size, file),
        )
    }

    val entries: List<CatalogEntry> = listOf(
        gemma(
            "gemma-4-E2B-it", "Gemma 4 E2B", "litert-community/gemma-4-E2B-it-litert-lm",
            "6e5c4f1e395deb959c494953478fa5cec4b8008f", 2_588_147_712,
            "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c", 8, "Balanced default for phone agents.",
        ),
        gemma(
            "gemma-4-E4B-it", "Gemma 4 E4B", "litert-community/gemma-4-E4B-it-litert-lm",
            "28299f30ee4d43294517a4ac93abd6163412f07f", 3_659_530_240,
            "0b2a8980ce155fd97673d8e820b4d29d9c7d99b8fa6806f425d969b145bd52e0", 12, "Stronger planning, needs more memory.",
        ),
        CatalogEntry(
            ModelInfo(
                "embeddinggemma-2-740m", "EmbeddingGemma 2", "Gemma", 484_622_336, 8, 2_048,
                setOf(Capability.EMBEDDING), "Apache-2.0", "Optional. Lets search match meaning, not only words.",
            ),
            ModelArtifact(
                hf("litert-community/embeddinggemma-2-740m-litert-lm", "86b903a293f96d042bb92e1b7af333d94114458f", "embeddinggemma-2-740m.litertlm"),
                "e7a8a2204b91e0f96e92960e84a09a89212e1633dcb7575a9bf3378b4df77f4c", 484_622_336, "embeddinggemma-2-740m.litertlm",
            ),
        ),
    )
}
