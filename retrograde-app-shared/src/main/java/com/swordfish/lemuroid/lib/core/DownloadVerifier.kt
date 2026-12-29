package com.swordfish.lemuroid.lib.core

import com.swordfish.lemuroid.lib.library.CoreID
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/** The downloaded file is not the one Arcadune published, so it is never loaded. */
class UntrustedDownloadException(message: String) : IOException(message)

/**
 * Checks downloaded emulator cores and assets against the SHA-256 fingerprints built into the app
 * ([CoreFingerprints]). A core is native code that runs with all of Arcadune's rights, so a file
 * that was changed on the server or on the way is refused instead of loaded.
 */
object DownloadVerifier {
    private data class CoreCacheKey(
        val absolutePath: String,
        val sizeBytes: Long,
        val lastModifiedMs: Long,
        val abi: String,
        val coreID: CoreID,
    )

    private val verifiedCoreCache = ConcurrentHashMap<CoreCacheKey, String>()

    fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun expectedCoreFingerprint(
        abi: String,
        coreID: CoreID,
    ): String? = CoreFingerprints.CORES["${abi}__${coreID.libretroFileName}"]

    fun verifyCore(
        file: File,
        abi: String,
        coreID: CoreID,
    ) {
        val expected =
            expectedCoreFingerprint(abi, coreID)
                ?: throw UntrustedDownloadException("No fingerprint is known for ${coreID.coreName} ($abi)")
        verify(file, expected, coreID.coreName)
    }

    /**
     * Verifies a downloaded core against [CoreFingerprints] with an in-memory cache keyed by
     * `(path, size, lastModified, abi, coreID)` and the expected fingerprint. Any change to size,
     * mtime, or pinned fingerprint forces a full SHA-256 re-hash.
     */
    fun verifyCoreCached(
        file: File,
        abi: String,
        coreID: CoreID,
    ) {
        val expected =
            expectedCoreFingerprint(abi, coreID)
                ?: throw UntrustedDownloadException("No fingerprint is known for ${coreID.coreName} ($abi)")
        if (!file.isFile) {
            invalidateCoreCache(file)
            throw UntrustedDownloadException("Core file missing for ${coreID.coreName} ($abi)")
        }
        val key =
            CoreCacheKey(
                absolutePath = file.absolutePath,
                sizeBytes = file.length(),
                lastModifiedMs = file.lastModified(),
                abi = abi,
                coreID = coreID,
            )
        if (verifiedCoreCache[key]?.equals(expected, ignoreCase = true) == true) {
            return
        }
        try {
            verify(file, expected, coreID.coreName)
            verifiedCoreCache[key] = expected
        } catch (e: Throwable) {
            verifiedCoreCache.remove(key)
            throw e
        }
    }

    fun invalidateCoreCache(file: File) {
        val path = file.absolutePath
        verifiedCoreCache.keys.removeIf { it.absolutePath == path }
    }

    internal fun clearCacheForTests() {
        verifiedCoreCache.clear()
    }

    fun verify(
        file: File,
        expectedSha256: String,
        label: String,
    ) {
        val actual = sha256(file)
        if (!actual.equals(expectedSha256, ignoreCase = true)) {
            throw UntrustedDownloadException("$label does not match its published fingerprint")
        }
    }
}
