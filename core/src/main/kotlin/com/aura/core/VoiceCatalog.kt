package com.aura.core

/**
 * The speech models AURA offers. Each file was downloaded and opened before it was listed: standard ONNX operators only,
 * no executables, no pickles. The SHA-256 of every file is the one measured on 2026-12-24; see docs/VOICE_SECURITY_AUDIT.md.
 * Nothing outside this list can be loaded as a voice model.
 */
object VoiceCatalog {
    private fun hf(repo: String, commit: String, file: String) = "https://huggingface.co/$repo/resolve/$commit/$file"

    private fun file(role: String, repo: String, commit: String, name: String, size: Long, sha: String) =
        VoiceFile(role, ModelArtifact(hf(repo, commit, name), sha, size, "voice-${repo.substringAfter('/')}-$name"))

    private const val MOONSHINE = "csukuangfj2/sherpa-onnx-moonshine-tiny-en-quantized-2026-02-27"
    private const val MOONSHINE_AT = "d1e6c30921780b8508d04b492dfb3ce8a51605d4"
    private const val WHISPER = "csukuangfj/sherpa-onnx-whisper-tiny"
    private const val WHISPER_AT = "65176e2deb88badc814a94058666cadccc29b61c"
    private const val KOKORO = "csukuangfj/kokoro-int8-multi-lang-v1_1"
    private const val KOKORO_AT = "1355334be009ccce397060ee639a874137a128fa"

    val entries: List<VoiceModel> = listOf(
        VoiceModel(
            "moonshine-tiny-en", "Moonshine tiny", VoiceKind.LISTEN, "English", "MIT",
            "Small and quick. English only.",
            listOf(
                file("encoder", MOONSHINE, MOONSHINE_AT, "encoder_model.ort", 13_281_600, "94e90a4654fc45cdfedb77c4c08e1739f48862998e58fada384b25118134f221"),
                file("decoder", MOONSHINE, MOONSHINE_AT, "decoder_model_merged.ort", 30_412_256, "cf524c4862d36e9e5ab032eddc73637efd822d70e868ac575cf1a46e1e4708a0"),
                file("tokens", MOONSHINE, MOONSHINE_AT, "tokens.txt", 549_350, "2870d843e14c1e187bf1913a521562a63b53933814bd7f2145120468f494a049"),
            ),
        ),
        VoiceModel(
            "whisper-tiny", "Whisper tiny", VoiceKind.LISTEN, "Many languages, including Indonesian", "MIT",
            "Understands many languages. Less accurate than larger Whisper models.",
            listOf(
                file("encoder", WHISPER, WHISPER_AT, "tiny-encoder.int8.onnx", 12_937_772, "d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434"),
                file("decoder", WHISPER, WHISPER_AT, "tiny-decoder.int8.onnx", 89_855_401, "d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925"),
                file("tokens", WHISPER, WHISPER_AT, "tiny-tokens.txt", 816_730, "b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126"),
            ),
        ),
        VoiceModel(
            "kokoro-en", "Kokoro", VoiceKind.SPEAK, "English", "Apache-2.0",
            "A natural voice. It can be slow on older phones.",
            listOf(
                file("model", KOKORO, KOKORO_AT, "model.int8.onnx", 114_203_914, "05d793700b0b507f760c183c0e39bdd6a97b43d32fdc7bf7b54a5179f1b11222"),
                file("voices", KOKORO, KOKORO_AT, "voices.bin", 53_790_720, "e64a5a581d8c2a350d848f51c3121657cd83aa07ed6109172177345874a7244c"),
                file("tokens", KOKORO, KOKORO_AT, "tokens.txt", 1_111, "931ab2df2400cd65d580a22402024c2347ced8ae9ea300e545144b1aacc48e14"),
                file("lexicon", KOKORO, KOKORO_AT, "lexicon-us-en.txt", 5_956_885, "7daaab53a181be9885b853a8582bf1838186317e5dadacbcef9c426d6fa0da14"),
            ),
        ),
    )

    fun byId(id: String): VoiceModel? = entries.firstOrNull { it.id == id }
    fun of(kind: VoiceKind): List<VoiceModel> = entries.filter { it.kind == kind }
}
