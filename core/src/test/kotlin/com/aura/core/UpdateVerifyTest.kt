package com.aura.core

import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The keys here are made by the test, in memory, and thrown away. No key in the product, and no private key anywhere in the repository.
 */
class UpdateVerifyTest {
    private class Keys {
        private val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        /** The last 32 bytes of the encoded public key are the raw key. */
        val publicBase64: String = Base64.getEncoder().encodeToString(pair.public.encoded.takeLast(32).toByteArray())
        fun sign(data: ByteArray): ByteArray = Signature.getInstance("Ed25519").run { initSign(pair.private); update(data); sign() }
    }

    private val keys = Keys()
    private val installer = "installer bytes".toByteArray()
    private val name = "AURA-2.1.0.dmg"
    private fun sums(vararg lines: String) = lines.joinToString("\n", postfix = "\n").toByteArray()
    private val goodSums = sums("${UpdateVerify.sha256Hex(installer)}  $name", "${"a".repeat(64)}  other.msi")
    private val goodSig = keys.sign(goodSums)
    private fun verify(
        key: String = keys.publicBase64, s: ByteArray? = goodSums, sig: ByteArray? = goodSig,
        file: String = name, hash: String = UpdateVerify.sha256Hex(installer),
    ) = UpdateVerify.verify(key, s, sig, file, hash)

    @Test fun aGoodSignatureAndMatchingHashPass() {
        assertEquals(UpdateVerify.Verdict.Ok, verify())
    }

    @Test fun aTamperedFileFails() {
        val r = verify(hash = UpdateVerify.sha256Hex("tampered".toByteArray()))
        assertIs<UpdateVerify.Verdict.Failed>(r)
    }

    @Test fun aTamperedChecksumListFails() {
        val evil = sums("${UpdateVerify.sha256Hex("tampered".toByteArray())}  $name")
        assertIs<UpdateVerify.Verdict.Failed>(verify(s = evil, hash = UpdateVerify.sha256Hex("tampered".toByteArray())))
    }

    @Test fun aSignatureFromAnotherKeyFails() {
        val other = Keys()
        assertIs<UpdateVerify.Verdict.Failed>(verify(sig = other.sign(goodSums)))
        assertIs<UpdateVerify.Verdict.Failed>(verify(key = other.publicBase64))
    }

    @Test fun aMissingSignatureOrListFails() {
        assertIs<UpdateVerify.Verdict.Failed>(verify(sig = null))
        assertIs<UpdateVerify.Verdict.Failed>(verify(s = null))
        assertIs<UpdateVerify.Verdict.Failed>(verify(sig = ByteArray(0)))
        assertIs<UpdateVerify.Verdict.Failed>(verify(sig = ByteArray(63)))
        assertIs<UpdateVerify.Verdict.Failed>(verify(sig = ByteArray(64)))
    }

    @Test fun aHashThatDoesNotMatchFails() {
        assertIs<UpdateVerify.Verdict.Failed>(verify(hash = "0".repeat(64)))
        assertIs<UpdateVerify.Verdict.Failed>(verify(hash = ""))
    }

    @Test fun aFileNotOnTheSignedListFails() {
        assertIs<UpdateVerify.Verdict.Failed>(verify(file = "AURA-other.dmg"))
    }

    @Test fun aNameListedTwiceFails() {
        val twice = sums("${UpdateVerify.sha256Hex(installer)}  $name", "${"b".repeat(64)}  $name")
        assertIs<UpdateVerify.Verdict.Failed>(verify(s = twice, sig = keys.sign(twice)))
    }

    @Test fun withNoKeyNothingIsVerified() {
        assertIs<UpdateVerify.Verdict.Failed>(verify(key = ""))
        assertIs<UpdateVerify.Verdict.Failed>(verify(key = "not base64 !!"))
        assertIs<UpdateVerify.Verdict.Failed>(verify(key = Base64.getEncoder().encodeToString(ByteArray(31))))
    }

    @Test fun anOversizedListFails() {
        val big = ByteArray(UpdateVerify.SUMS_MAX_BYTES + 1) { '\n'.code.toByte() }
        assertIs<UpdateVerify.Verdict.Failed>(verify(s = big, sig = keys.sign(big)))
    }

    @Test fun theProductShipsNoKeyYet() {
        assertEquals("", UpdateKey.PUBLIC_KEY_BASE64)
        assertFalse(UpdateKey.configured)
    }

    @Test fun hashLinesAreReadStrictly() {
        val h = "c".repeat(64)
        assertEquals(h, UpdateVerify.hashFor("$h  a.dmg\n", "a.dmg"))
        assertEquals(h, UpdateVerify.hashFor("$h *a.dmg\r\n", "a.dmg"))
        assertNull(UpdateVerify.hashFor("$h  sub/a.dmg\n", "a.dmg"))
        assertNull(UpdateVerify.hashFor("short  a.dmg\n", "a.dmg"))
        assertNull(UpdateVerify.hashFor("$h  a.dmg.sig\n", "a.dmg"))
    }

    private fun asset(name: String, size: Long = 1000) = UpdateAsset(name, "https://github.com/DonyNurArifR/aura/releases/download/v2.1.0/$name", size)
    private val files = listOf(
        asset("AURA-2.1.0.dmg"), asset("AURA-2.1.0.msi"), asset("aura_2.1.0_amd64.deb"),
        asset(UpdateVerify.SUMS_NAME, 400), asset(UpdateVerify.SIG_NAME, 64),
    )

    @Test fun thePlanPicksTheInstallerForThisSystem() {
        assertEquals("AURA-2.1.0.dmg", UpdatePlanner.plan(DesktopOs.MAC, files).first?.installer?.name)
        assertEquals("AURA-2.1.0.msi", UpdatePlanner.plan(DesktopOs.WINDOWS, files).first?.installer?.name)
        assertEquals("aura_2.1.0_amd64.deb", UpdatePlanner.plan(DesktopOs.LINUX, files).first?.installer?.name)
    }

    @Test fun noPlanWithoutTheChecksumFilesOrWithAnOversizedInstaller() {
        assertNull(UpdatePlanner.plan(DesktopOs.MAC, files.filter { it.name != UpdateVerify.SIG_NAME }).first)
        assertNull(UpdatePlanner.plan(DesktopOs.MAC, files.filter { it.name != UpdateVerify.SUMS_NAME }).first)
        assertNull(UpdatePlanner.plan(DesktopOs.MAC, files.filter { !it.name.endsWith(".dmg") }).first)
        assertNull(UpdatePlanner.plan(DesktopOs.MAC, files + asset("Second.dmg")).first)
        assertNull(UpdatePlanner.plan(DesktopOs.MAC, files.map { if (it.name.endsWith(".dmg")) it.copy(size = UpdatePlanner.MAX_INSTALLER_BYTES + 1) else it }).first)
        assertNull(UpdatePlanner.plan(DesktopOs.MAC, files.map { if (it.name == UpdateVerify.SIG_NAME) it.copy(size = 65) else it }).first)
    }

    @Test fun systemsAreRecognisedByName() {
        assertEquals(DesktopOs.MAC, DesktopOs.of("Mac OS X"))
        assertEquals(DesktopOs.WINDOWS, DesktopOs.of("Windows 11"))
        assertEquals(DesktopOs.LINUX, DesktopOs.of("Linux"))
        assertNull(DesktopOs.of("FreeBSD"))
        assertTrue(true)
    }
}
