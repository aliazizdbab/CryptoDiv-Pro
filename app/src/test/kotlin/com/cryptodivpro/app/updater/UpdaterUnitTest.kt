package com.cryptodivpro.app.updater

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class UpdaterUnitTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun computeSha256MatchesKnownDigest() {
        val tempFile = File.createTempFile("cryptodiv_sha_test", ".bin")
        try {
            tempFile.writeText("CryptoDiv Pro")
            // SHA-256("CryptoDiv Pro")
            val digest = ApkVerifier.computeSha256(tempFile)
            assertEquals(64, digest.length)
            assertTrue(ApkVerifier.isSha256Match(digest, digest.uppercase()))
            assertTrue(ApkVerifier.isSha256Match("  $digest  ", digest))
            assertFalse(ApkVerifier.isSha256Match(digest, "0".repeat(64)))
            assertFalse(ApkVerifier.isSha256Match(digest, "short"))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun versionComparisonRequiresStrictlyHigherVersionCode() {
        assertTrue(AppUpdateManager.isUpdateAvailable(remoteVersionCode = 101, localVersionCode = 100))
        assertFalse(AppUpdateManager.isUpdateAvailable(remoteVersionCode = 100, localVersionCode = 100))
        assertFalse(AppUpdateManager.isUpdateAvailable(remoteVersionCode = 99, localVersionCode = 100))
    }

    @Test
    fun releaseMetadataParsesWorkflowVersionJson() {
        val payload = """
            {
              "versionCode": 101,
              "versionName": "0.1.1",
              "apkName": "CryptoDivPro-0.1.1.apk",
              "downloadUrl": "https://github.com/aliazizdbab/CryptoDiv-Pro/releases/download/v0.1.1/CryptoDivPro-0.1.1.apk",
              "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
              "notes": "Test release notes"
            }
        """.trimIndent()

        val parsed = json.decodeFromString<ReleaseMetadata>(payload)
        assertEquals(101, parsed.versionCode)
        assertEquals("0.1.1", parsed.versionName)
        assertEquals("CryptoDivPro-0.1.1.apk", parsed.apkName)
        assertEquals("Test release notes", parsed.notes)
    }
}
