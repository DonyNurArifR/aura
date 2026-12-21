import Foundation

/// A model file and how to prove we got the right one. Downloads are pinned by commit.
public struct ModelEntry: Identifiable, Equatable, Sendable {
    public let id, name, family, repo, commit, file: String
    public let size: Int64
    public let sha256: String
    public let ramGB: Int
    public let license, note: String
    /// Writes its reasoning before the answer.
    public let thinks: Bool

    public init(
        id: String, name: String, family: String, repo: String, commit: String, file: String,
        size: Int64, sha256: String, ramGB: Int, license: String, note: String, thinks: Bool = false
    ) {
        self.id = id; self.name = name; self.family = family; self.repo = repo; self.commit = commit; self.file = file
        self.size = size; self.sha256 = sha256; self.ramGB = ramGB; self.license = license; self.note = note
        self.thinks = thinks
    }

    /// Imported by the user: nothing to download from.
    public var isImported: Bool { repo.isEmpty }
    public var url: URL? { isImported ? nil : URL(string: "https://huggingface.co/\(repo)/resolve/\(commit)/\(file)") }
}

/// The same chat models as the Android catalog. `CatalogTests` checks the two agree.
public enum ModelCatalog {
    public static let entries: [ModelEntry] = [
        ModelEntry(
            id: "gemma-4-E2B-it", name: "Gemma 4 E2B", family: "Gemma", repo: "litert-community/gemma-4-E2B-it-litert-lm",
            commit: "6e5c4f1e395deb959c494953478fa5cec4b8008f", file: "gemma-4-E2B-it.litertlm",
            size: 2_588_147_712, sha256: "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c", ramGB: 8, license: "Apache-2.0",
            note: "Balanced default for phone agents."
        ),
        ModelEntry(
            id: "gemma-4-E4B-it", name: "Gemma 4 E4B", family: "Gemma", repo: "litert-community/gemma-4-E4B-it-litert-lm",
            commit: "28299f30ee4d43294517a4ac93abd6163412f07f", file: "gemma-4-E4B-it.litertlm",
            size: 3_659_530_240, sha256: "0b2a8980ce155fd97673d8e820b4d29d9c7d99b8fa6806f425d969b145bd52e0", ramGB: 12, license: "Apache-2.0",
            note: "Stronger planning, needs more memory."
        ),
        ModelEntry(
            id: "qwen2.5-1.5b", name: "Qwen 2.5 1.5B", family: "Qwen", repo: "litert-community/Qwen2.5-1.5B-Instruct",
            commit: "60257f9f1d00ca1f24cc5ce3b829b4139be1ca2b", file: "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            size: 1_597_922_856, sha256: "c4a9b7289365ab80fe599b844b77ad253eb3c53fb0e5d963d699146a6f01255e", ramGB: 6, license: "Apache-2.0",
            note: "Smaller and lighter, for devices with less memory."
        ),
        ModelEntry(
            id: "deepseek-r1-1.5b", name: "DeepSeek R1 1.5B", family: "DeepSeek", repo: "litert-community/DeepSeek-R1-Distill-Qwen-1.5B",
            commit: "1e4af2ff557cbb7b7ff12ff4b0a7a1fac1f126a5", file: "DeepSeek-R1-Distill-Qwen-1.5B_multi-prefill-seq_q8_ekv4096.litertlm",
            size: 1_833_451_520, sha256: "69b35f01759eed765641ab4af589bbe98131fd2825662a086d9037409b8c1295", ramGB: 6, license: "MIT",
            note: "Thinks before answering, so replies take longer.", thinks: true
        ),
        ModelEntry(
            id: "phi-4-mini", name: "Phi-4 mini", family: "Phi", repo: "litert-community/Phi-4-mini-instruct",
            commit: "56afc01737f19f1b3fc9713be1f9cc859e4684b6", file: "Phi-4-mini-instruct_multi-prefill-seq_q8_ekv4096.litertlm",
            size: 3_910_090_752, sha256: "7764d4deb53800578307be33039476b38a6c370fff71bedb3c0552563e23ab02", ramGB: 6, license: "MIT",
            note: "Large download, good at reasoning in English."
        ),
        ModelEntry(
            id: "qwen3-0.6b", name: "Qwen 3 0.6B", family: "Qwen", repo: "litert-community/Qwen3-0.6B",
            commit: "8d42ab5f1db14cad987fac57aeb17d070f9e180d", file: "Qwen3-0.6B.litertlm",
            size: 613_722_264, sha256: "c5f39b4191926786c3e6668b62af4d6eb15248dfc7a5348252a9b406f33f2108", ramGB: 6, license: "Apache-2.0",
            note: "Small and quick, for modest devices."
        ),
        ModelEntry(
            id: "qwen3.5-2b", name: "Qwen 3.5 2B", family: "Qwen", repo: "litert-community/Qwen3.5-2B",
            commit: "35ec147741659e16b156be7b46c35b2a624cb80a", file: "Qwen3.5-2B_int8.litertlm",
            size: 2_119_843_840, sha256: "c2438cb9c050220e667366b4beeca4daac56e693b226420674f53fc40f007c49", ramGB: 8, license: "Apache-2.0",
            note: "A newer mid-size Qwen."
        ),
        ModelEntry(
            id: "smollm3-3b", name: "SmolLM3 3B", family: "SmolLM", repo: "litert-community/SmolLM3-3B",
            commit: "31b930cf81cb1dbb99154d225989706d6468a26e", file: "SmolLM3-3B_q4_block32_ekv4096.litertlm",
            size: 2_004_664_320, sha256: "7ff3bf595a29cc8784d0cb6f68325922e70c2e5f3ac2e0050eb6a0bd5290468c", ramGB: 8, license: "Apache-2.0",
            note: "An open mid-size model from Hugging Face."
        ),
        ModelEntry(
            id: "smollm2-360m", name: "SmolLM2 360M", family: "SmolLM", repo: "litert-community/SmolLM2-360M-Instruct",
            commit: "327625a06971d1333da38549f7680e30ced80a6e", file: "SmolLM2_360M_instruct.litertlm",
            size: 373_719_040, sha256: "8e2834da211b439751af968ed650febdde5a8cb8d88bc6c1a3059f049caa5c2e", ramGB: 4, license: "Apache-2.0",
            note: "Tiny. Simple English only."
        ),
        ModelEntry(
            id: "granite-4.0-h-1b", name: "Granite 4.0 1B", family: "Granite", repo: "litert-community/granite-4.0-h-1b",
            commit: "0f0154942e31f71bea8e262234fbcd51a3a21520", file: "granite-4.0-h-1b_int8.litertlm",
            size: 1_683_243_008, sha256: "4224bea12220dc211a1975599842e4a0c0e29f47dfdf311a5f9cc688c4bed971", ramGB: 6, license: "Apache-2.0",
            note: "A compact model from IBM."
        ),
    ]
}
