package com.swordfish.lemuroid.lib.core

import com.swordfish.lemuroid.lib.library.CoreID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DownloadVerifierCacheTest {
    @Test
    fun verifyCoreCachedAcceptsMatchingDigestAndRejectsCorruptionOrModification() {
        DownloadVerifier.clearCacheForTests()
        val tempDir = Files.createTempDirectory("kairo-verifier-test").toFile()
        try {
            val coreFile = File(tempDir, CoreID.MGBA.libretroFileName)
            val content = ByteArray(4096) { (it % 127).toByte() }
            coreFile.writeBytes(content)
            val expected = DownloadVerifier.sha256(coreFile)

            // Verify raw digest helper fails on 1-byte tampering
            DownloadVerifier.verify(coreFile, expected, "mgba")
            val tampered = content.copyOf().apply { this[100] = (this[100] + 1).toByte() }
            coreFile.writeBytes(tampered)
            assertThrows(UntrustedDownloadException::class.java) {
                DownloadVerifier.verify(coreFile, expected, "mgba")
            }
            assertThrows(UntrustedDownloadException::class.java) {
                DownloadVerifier.verifyCoreCached(coreFile, "arm64-v8a", CoreID.MGBA)
            }
        } finally {
            DownloadVerifier.clearCacheForTests()
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun verifyCoreCachedFailsWhenFileIsMissingOrUnpinned() {
        DownloadVerifier.clearCacheForTests()
        val tempDir = Files.createTempDirectory("kairo-verifier-missing").toFile()
        try {
            val missing = File(tempDir, CoreID.AZAHAR.libretroFileName)
            assertThrows(UntrustedDownloadException::class.java) {
                DownloadVerifier.verifyCoreCached(missing, "arm64-v8a", CoreID.AZAHAR)
            }

            // Unknown ABI has no pinned fingerprint -> must fail closed
            missing.writeBytes(byteArrayOf(0x7F, 'E'.code.toByte(), 'L'.code.toByte(), 'F'.code.toByte()))
            assertThrows(UntrustedDownloadException::class.java) {
                DownloadVerifier.verifyCoreCached(missing, "x86_99", CoreID.AZAHAR)
            }
            assertEquals(null, DownloadVerifier.expectedCoreFingerprint("x86_99", CoreID.AZAHAR))
        } finally {
            DownloadVerifier.clearCacheForTests()
            tempDir.deleteRecursively()
        }
    }
}
