package com.example

import com.example.domain.AppUpdateEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateEngineTest {

    @Test
    fun normalizeAndValidateRepoSlug_handlesUrlsAndPlainSlugs() {
        assertEquals("myshop/eBusinessApp", AppUpdateEngine.normalizeRepoSlug("myshop/eBusinessApp"))
        assertEquals(
            "myshop/eBusinessApp",
            AppUpdateEngine.normalizeRepoSlug("https://github.com/myshop/eBusinessApp.git")
        )
        assertEquals(
            "myshop/eBusinessApp",
            AppUpdateEngine.normalizeRepoSlug("https://github.com/myshop/eBusinessApp/releases/latest")
        )
        assertTrue(AppUpdateEngine.isValidRepoSlug("myshop/eBusinessApp"))
        assertFalse(AppUpdateEngine.isValidRepoSlug("only-owner"))
        assertFalse(AppUpdateEngine.isValidRepoSlug("owner/repo with spaces"))
        assertFalse(AppUpdateEngine.isValidRepoSlug("../evil/repo"))
    }

    @Test
    fun compareSemanticVersions_handlesMultiDigitAndVariableLengthVersions() {
        assertTrue(AppUpdateEngine.compareSemanticVersions("v1.0.1", "1.0") > 0)
        assertTrue(AppUpdateEngine.compareSemanticVersions("v1.10.0", "1.2.0") > 0)
        assertTrue(AppUpdateEngine.compareSemanticVersions("2.0", "1.9.9") > 0)
        assertEquals(0, AppUpdateEngine.compareSemanticVersions("v1.0.0", "1.0"))
        assertTrue(AppUpdateEngine.compareSemanticVersions("0.9.5", "1.0") < 0)
    }

    @Test
    fun parseReleaseJson_selectsReleaseApkAndExtractsMetadata() {
        val sampleJson = """
            {
              "tag_name": "v1.2.0",
              "name": "eBusinessApp v1.2.0",
              "draft": false,
              "prerelease": false,
              "published_at": "2026-11-28T10:15:00Z",
              "body": "### What's New\n- Faster billing\nversionCode: 3\nsha256: aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
              "assets": [
                {
                  "name": "app-debug.apk",
                  "size": 12000000,
                  "browser_download_url": "https://github.com/myshop/eBusinessApp/releases/download/v1.2.0/app-debug.apk"
                },
                {
                  "name": "eBusinessApp-v1.2.0-release.apk",
                  "size": 14800000,
                  "browser_download_url": "https://github.com/myshop/eBusinessApp/releases/download/v1.2.0/eBusinessApp-v1.2.0-release.apk"
                },
                {
                  "name": "eBusinessApp-v1.2.0-release.apk.sha256",
                  "size": 120,
                  "browser_download_url": "https://github.com/myshop/eBusinessApp/releases/download/v1.2.0/eBusinessApp-v1.2.0-release.apk.sha256"
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateEngine.parseReleaseJson(sampleJson)
        assertNotNull(release)
        release!!
        assertEquals("v1.2.0", release.tagName)
        assertEquals("1.2.0", release.versionName)
        assertEquals(3, release.parsedVersionCode)
        assertEquals("eBusinessApp-v1.2.0-release.apk", release.apkName)
        assertEquals(14800000L, release.apkSizeBytes)
        assertEquals("a".repeat(64), release.expectedSha256)
        assertNotNull(release.sha256AssetUrl)

        assertTrue(AppUpdateEngine.isUpdateAvailable("1.0", 1, release))
        assertFalse(AppUpdateEngine.isUpdateAvailable("1.2.0", 3, release))
        assertFalse(AppUpdateEngine.isUpdateAvailable("1.2.0", 4, release))
    }

    @Test
    fun parseReleaseJson_skipsDraftAndPrerelease() {
        val prereleaseJson = """
            {
              "tag_name": "v2.0.0-beta.1",
              "draft": false,
              "prerelease": true,
              "assets": [
                {
                  "name": "app-release.apk",
                  "size": 10000,
                  "browser_download_url": "https://github.com/myshop/eBusinessApp/releases/download/v2.0.0-beta.1/app-release.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(AppUpdateEngine.parseReleaseJson(prereleaseJson))
    }

    @Test
    fun isTrustedDownloadUrl_enforcesHttpsAndGitHubHosts() {
        assertTrue(
            AppUpdateEngine.isTrustedDownloadUrl(
                "https://github.com/myshop/eBusinessApp/releases/download/v1.1/app-release.apk"
            )
        )
        assertTrue(
            AppUpdateEngine.isTrustedDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset-123/app.apk"
            )
        )
        assertFalse(
            AppUpdateEngine.isTrustedDownloadUrl(
                "http://github.com/myshop/eBusinessApp/releases/download/v1.1/app-release.apk"
            )
        )
        assertFalse(
            AppUpdateEngine.isTrustedDownloadUrl(
                "https://evil.example.com/github.com/app-release.apk"
            )
        )
    }

    @Test
    fun verifyApkFileHeaderAndSha256_validatesBinaryPackage() {
        val tempFile = File.createTempFile("test_update_", ".apk")
        try {
            // Write valid ZIP/APK local file header magic bytes PK\x03\x04 followed by payload
            val bytes = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x08, 0x00)
            tempFile.writeBytes(bytes)

            assertTrue(AppUpdateEngine.verifyApkFileHeader(tempFile))
            val actualHash = AppUpdateEngine.computeFileSha256(tempFile)
            assertEquals(64, actualHash.length)
            assertTrue(AppUpdateEngine.verifyFileSha256(tempFile, actualHash))
            assertFalse(AppUpdateEngine.verifyFileSha256(tempFile, "0".repeat(64)))

            // Corrupt header should fail APK check
            tempFile.writeText("<html>not an apk</html>")
            assertFalse(AppUpdateEngine.verifyApkFileHeader(tempFile))
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun parseReleaseJson_prefersGitHubAssetDigestOverStaleBodySha256() {
        val assetDigest = "b".repeat(64)
        val staleBodyHash = "a".repeat(64)
        val json = """
            {
              "tag_name": "v1.0.1",
              "name": "eBusinessApp v1.0.1",
              "draft": false,
              "prerelease": false,
              "body": "versionCode: 2\nsha256: $staleBodyHash",
              "assets": [
                {
                  "name": "eBusinessApp-v1.0.1.apk",
                  "size": 15000000,
                  "digest": "sha256:$assetDigest",
                  "browser_download_url": "https://github.com/sajcse/eBusinessApp_release/releases/download/v1.0.1/eBusinessApp-v1.0.1.apk"
                }
              ]
            }
        """.trimIndent()

        val release = AppUpdateEngine.parseReleaseJson(json)
        assertNotNull(release)
        release!!
        assertEquals(assetDigest, release.assetDigestSha256)
        assertEquals(assetDigest, release.expectedSha256)
    }
}
