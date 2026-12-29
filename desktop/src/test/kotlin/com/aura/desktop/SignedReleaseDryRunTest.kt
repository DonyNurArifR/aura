package com.aura.desktop

import com.aura.core.UpdateVerify
import org.junit.jupiter.api.Assumptions.assumeTrue
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * Dry run of the release signing, off unless run with `-PdryRunDir=<folder>`. The folder is made outside the repository by
 * scripts that sign exactly as the release workflow does, with a throwaway key; this test only reads it, using the app's own
 * verification code and the throwaway public key passed in. The folder holds: AURA-9.9.9.dmg, SHA256SUMS, SHA256SUMS.sig,
 * other.sig (a signature from a different key), and public.b64.
 */
class SignedReleaseDryRunTest {
    private val dir: Path? = System.getProperty("aura.dryRunDir")?.let(Path::of)

    private fun verify(file: ByteArray, sums: ByteArray, sig: ByteArray, key: String) =
        UpdateVerify.verify(key, sums, sig, "AURA-9.9.9.dmg", UpdateVerify.sha256Hex(file))

    @Test fun theSignedReleaseVerifiesAndAlteredOnesDoNot() {
        assumeTrue(dir != null)
        val d = dir!!
        val file = Files.readAllBytes(d.resolve("AURA-9.9.9.dmg"))
        val sums = Files.readAllBytes(d.resolve("SHA256SUMS"))
        val sig = Files.readAllBytes(d.resolve("SHA256SUMS.sig"))
        val other = Files.readAllBytes(d.resolve("other.sig"))
        val key = Files.readString(d.resolve("public.b64")).trim()
        assertEquals(64, sig.size)
        println("DRY RUN: genuine file and signature -> ${verify(file, sums, sig, key)}")
        assertEquals(UpdateVerify.Verdict.Ok, verify(file, sums, sig, key))
        val flipped = file.copyOf().also { it[0] = (it[0].toInt() xor 1).toByte() }
        println("DRY RUN: one byte of the file changed -> ${verify(flipped, sums, sig, key)}")
        assertIs<UpdateVerify.Verdict.Failed>(verify(flipped, sums, sig, key))
        println("DRY RUN: signature made by another key -> ${verify(file, sums, other, key)}")
        assertIs<UpdateVerify.Verdict.Failed>(verify(file, sums, other, key))
        val flippedSums = sums.copyOf().also { it[0] = (if (it[0] == '0'.code.toByte()) '1' else '0').code.toByte() }
        println("DRY RUN: one character of SHA256SUMS changed -> ${verify(file, flippedSums, sig, key)}")
        assertIs<UpdateVerify.Verdict.Failed>(verify(file, flippedSums, sig, key))
    }
}
