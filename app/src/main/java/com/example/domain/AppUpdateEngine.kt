package com.example.domain

import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val parsedVersionCode: Int?,
    val releaseTitle: String,
    val changelog: String,
    val publishedAt: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val expectedSha256: String? = null,
    val sha256AssetUrl: String? = null,
    val assetDigestSha256: String? = null
)

/**
 * Pure domain logic for GitHub Releases APK update checking, version comparison,
 * repository slug validation, trusted download host enforcement, and integrity verification.
 */
object AppUpdateEngine {

    private val REPO_SLUG_REGEX = Regex("^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$")
    private val VERSION_CODE_REGEX = Regex(
        pattern = "(?:versionCode|version_code|build)\\s*[:=#]\\s*(\\d+)",
        option = RegexOption.IGNORE_CASE
    )
    private val LABELED_SHA256_REGEX = Regex(
        pattern = "sha-?256\\s*[:=]\\s*([0-9a-fA-F]{64})",
        option = RegexOption.IGNORE_CASE
    )
    private val STANDALONE_SHA256_REGEX = Regex("\\b([0-9a-fA-F]{64})\\b")

    private val TRUSTED_EXACT_HOSTS = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    /**
     * Normalizes user input like "https://github.com/owner/repo.git" or "owner/repo/" into "owner/repo".
     */
    fun normalizeRepoSlug(rawInput: String): String {
        var cleaned = rawInput.trim()
        if (cleaned.isEmpty()) return ""
        cleaned = cleaned
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
        if (cleaned.startsWith("github.com/", ignoreCase = true)) {
            cleaned = cleaned.substring("github.com/".length)
        }
        cleaned = cleaned.substringBefore("?").substringBefore("#").trim('/')
        val segments = cleaned.split('/').filter { it.isNotBlank() }
        if (segments.size < 2) return cleaned
        val owner = segments[0]
        val repo = segments[1].removeSuffix(".git")
        return "$owner/$repo"
    }

    fun isValidRepoSlug(repoSlug: String): Boolean {
        val trimmed = repoSlug.trim()
        if (!REPO_SLUG_REGEX.matches(trimmed)) return false
        if (trimmed.contains("..")) return false
        return true
    }

    fun buildLatestReleaseApiUrl(repoSlug: String): String {
        val normalized = normalizeRepoSlug(repoSlug)
        require(isValidRepoSlug(normalized)) { "Invalid GitHub repository format. Expected owner/repo." }
        return "https://api.github.com/repos/$normalized/releases/latest"
    }

    /**
     * Strictly allows HTTPS downloads from official GitHub / GitHubusercontent release hosts only.
     */
    fun isTrustedDownloadUrl(url: String): Boolean {
        return try {
            val uri = URI(url.trim())
            val scheme = uri.scheme?.lowercase(Locale.US) ?: return false
            val host = uri.host?.lowercase(Locale.US) ?: return false
            if (scheme != "https") return false
            host in TRUSTED_EXACT_HOSTS || host.endsWith(".githubusercontent.com")
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Parses a GitHub `/releases/latest` JSON payload.
     * Skips draft and prerelease entries and picks the best `.apk` release asset.
     */
    fun parseReleaseJson(jsonText: String): AppReleaseInfo? {
        if (jsonText.isBlank()) return null
        val root = try {
            JSONObject(jsonText)
        } catch (_: Exception) {
            return null
        }

        if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) {
            return null
        }

        val tagName = root.optString("tag_name", "").trim()
        if (tagName.isEmpty()) return null

        val normalizedVersionName = cleanVersionString(tagName)
        val releaseTitle = root.optString("name", "").trim().ifEmpty { tagName }
        val changelog = root.optString("body", "").trim()
        val publishedAt = root.optString("published_at", "").trim()

        val assetsArray = root.optJSONArray("assets") ?: return null

        data class AssetCandidate(
            val name: String,
            val url: String,
            val size: Long,
            val digestSha256: String?
        )

        val apkAssets = mutableListOf<AssetCandidate>()
        var sha256AssetUrl: String? = null

        for (i in 0 until assetsArray.length()) {
            val asset = assetsArray.optJSONObject(i) ?: continue
            val name = asset.optString("name", "").trim()
            val url = asset.optString("browser_download_url", "").trim()
            val size = asset.optLong("size", 0L)
            val digestSha256 = extractAssetDigestSha256(asset.optString("digest", ""))
            if (name.isEmpty() || url.isEmpty() || !isTrustedDownloadUrl(url)) continue

            val lower = name.lowercase(Locale.US)
            when {
                lower.endsWith(".apk") -> apkAssets.add(AssetCandidate(name, url, size, digestSha256))
                lower.endsWith(".sha256") || lower.endsWith(".sha256.txt") || lower == "checksums.txt" -> {
                    if (sha256AssetUrl == null || lower.contains(".apk.sha256")) {
                        sha256AssetUrl = url
                    }
                }
            }
        }

        if (apkAssets.isEmpty()) return null

        val chosenApk = apkAssets.maxByOrNull { candidate ->
            val lower = candidate.name.lowercase(Locale.US)
            var score = 0
            if (lower.contains("release")) score += 4
            if (lower.contains("universal")) score += 3
            if (lower.contains("signed")) score += 2
            if (lower.contains("debug")) score -= 5
            score
        } ?: apkAssets.first()

        // Prefer GitHub's server-computed asset digest over manual release-body SHA-256 notes.
        val bodySha256 = extractLabeledSha256(changelog)
        val resolvedSha256 = chosenApk.digestSha256 ?: bodySha256

        return AppReleaseInfo(
            tagName = tagName,
            versionName = normalizedVersionName,
            parsedVersionCode = extractVersionCode(changelog),
            releaseTitle = releaseTitle,
            changelog = changelog,
            publishedAt = publishedAt,
            apkName = chosenApk.name,
            apkDownloadUrl = chosenApk.url,
            apkSizeBytes = chosenApk.size,
            expectedSha256 = resolvedSha256,
            sha256AssetUrl = sha256AssetUrl,
            assetDigestSha256 = chosenApk.digestSha256
        )
    }

    fun cleanVersionString(rawVersion: String): String {
        return rawVersion
            .trim()
            .removePrefix("v")
            .removePrefix("V")
            .trim()
    }

    /**
     * Compares two semantic version strings (e.g., "1.10.0" > "1.2.0", "1.0.1" > "1.0", "1.0" == "1.0.0").
     * Returns > 0 if [remoteVersion] is newer than [currentVersion], 0 if equal, < 0 if older.
     */
    fun compareSemanticVersions(remoteVersion: String, currentVersion: String): Int {
        val remoteParts = parseVersionSegments(remoteVersion)
        val currentParts = parseVersionSegments(currentVersion)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }

    private fun parseVersionSegments(version: String): List<Int> {
        val core = cleanVersionString(version)
            .substringBefore('-')
            .substringBefore('+')
        if (core.isEmpty()) return listOf(0)
        return core.split('.').map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }
    }

    fun isUpdateAvailable(
        currentVersionName: String,
        currentVersionCode: Int,
        release: AppReleaseInfo
    ): Boolean {
        val remoteCode = release.parsedVersionCode
        if (remoteCode != null) {
            return remoteCode > currentVersionCode
        }
        return compareSemanticVersions(release.versionName, currentVersionName) > 0
    }

    fun extractVersionCode(releaseBody: String): Int? {
        val match = VERSION_CODE_REGEX.find(releaseBody) ?: return null
        return match.groupValues.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
    }

    fun extractAssetDigestSha256(digestField: String): String? {
        val trimmed = digestField.trim()
        if (trimmed.isEmpty()) return null
        val match = LABELED_SHA256_REGEX.find(trimmed)
        if (match != null) {
            return match.groupValues.getOrNull(1)?.lowercase(Locale.US)
        }
        return if (trimmed.length == 64 && trimmed.all { it.isDigit() || it in 'a'..'f' || it in 'A'..'F' }) {
            trimmed.lowercase(Locale.US)
        } else {
            null
        }
    }

    fun extractLabeledSha256(releaseBody: String): String? {
        val match = LABELED_SHA256_REGEX.find(releaseBody) ?: return null
        return match.groupValues.getOrNull(1)?.lowercase(Locale.US)
    }

    fun extractSha256FromChecksumText(content: String, targetApkName: String? = null): String? {
        val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (targetApkName != null) {
            val matchingLine = lines.firstOrNull { line ->
                line.contains(targetApkName, ignoreCase = true)
            }
            if (matchingLine != null) {
                STANDALONE_SHA256_REGEX.find(matchingLine)?.groupValues?.getOrNull(1)?.let {
                    return it.lowercase(Locale.US)
                }
            }
        }
        for (line in lines) {
            STANDALONE_SHA256_REGEX.find(line)?.groupValues?.getOrNull(1)?.let {
                return it.lowercase(Locale.US)
            }
        }
        return null
    }

    fun sanitizeApkFileName(rawName: String): String {
        val base = rawName.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trim('.')
            .ifBlank { "eBusinessApp_update.apk" }
        return if (base.lowercase(Locale.US).endsWith(".apk")) base else "$base.apk"
    }

    /**
     * Checks that a downloaded file starts with the APK/ZIP local file header magic bytes (`PK\u0003\u0004`).
     */
    fun verifyApkFileHeader(file: File): Boolean {
        if (!file.exists() || !file.isFile || file.length() < 4L) return false
        return try {
            FileInputStream(file).use { input ->
                val header = ByteArray(4)
                val read = input.read(header)
                read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
            }
        } catch (_: Exception) {
            false
        }
    }

    fun computeFileSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(Locale.US, it) }
    }

    fun verifyFileSha256(file: File, expectedHex: String): Boolean {
        val normalizedExpected = expectedHex.trim().lowercase(Locale.US)
        if (normalizedExpected.length != 64) return false
        return computeFileSha256(file).equals(normalizedExpected, ignoreCase = true)
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "Unknown size"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatReleaseDate(isoTimestamp: String): String {
        if (isoTimestamp.isBlank()) return ""
        return isoTimestamp.substringBefore('T').trim()
    }
}
