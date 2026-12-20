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

    /** A chat model whose tool calling has not been checked, so it is not offered for tools. */
    private fun chat(
        id: String, label: String, family: String, repo: String, commit: String, file: String,
        size: Long, sha: String, ramGb: Int, license: String, note: String, thinks: Boolean = false,
    ) = CatalogEntry(
        ModelInfo(
            id, label, family, size, ramGb, 4_096,
            if (thinks) setOf(Capability.TEXT, Capability.THINKING) else setOf(Capability.TEXT), license, note,
        ),
        ModelArtifact(hf(repo, commit, file), sha, size, file),
    )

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
        chat(
            "qwen2.5-1.5b", "Qwen 2.5 1.5B", "Qwen", "litert-community/Qwen2.5-1.5B-Instruct",
            "60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b", "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            1_597_922_856, "c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e", 6, "Apache-2.0",
            "Smaller and lighter, for phones with less memory.",
        ),
        chat(
            "deepseek-r1-1.5b", "DeepSeek R1 1.5B", "DeepSeek", "litert-community/DeepSeek-R1-Distill-Qwen-1.5B",
            "1e4af2ff557cbb7b7ff12ff4b0a7a1fac1f126a5", "DeepSeek-R1-Distill-Qwen-1.5B_multi-prefill-seq_q8_ekv4096.litertlm",
            1_833_451_520, "69b35f01759eed765641ab4af589bbe98131fd2825662a086d9037409b8c1295", 6, "MIT",
            "Thinks before answering, so replies take longer.", thinks = true,
        ),
        chat(
            "phi-4-mini", "Phi-4 mini", "Phi", "litert-community/Phi-4-mini-instruct",
            "56afc01737f19f1b3fc9713be1f9cc859e4684b6", "Phi-4-mini-instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            3_910_090_752, "7764d4deb53800578307be33039476b38a6c370fff71bedb3c0552563e23ab02", 6, "MIT",
            "Large download, good at reasoning in English.",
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
