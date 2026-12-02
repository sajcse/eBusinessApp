package com.example.data.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.domain.AppReleaseInfo
import com.example.domain.AppUpdateEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.coroutineContext

sealed interface UpdateUiState {
    data object Idle : UpdateUiState
    data object NotConfigured : UpdateUiState
    data class Checking(val manual: Boolean) : UpdateUiState
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int,
        val checkedAtEpochMs: Long
    ) : UpdateUiState

    data class UpdateAvailable(
        val release: AppReleaseInfo,
        val currentVersionName: String,
        val currentVersionCode: Int
    ) : UpdateUiState

    data class Downloading(
        val release: AppReleaseInfo,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val progressFraction: Float
    ) : UpdateUiState

    data class Verifying(val release: AppReleaseInfo) : UpdateUiState

    data class PermissionRequired(
        val release: AppReleaseInfo,
        val apkFile: File,
        val downloadedVersionName: String = release.versionName,
        val downloadedVersionCode: Long = (release.parsedVersionCode ?: 0).toLong()
    ) : UpdateUiState

    data class ReadyToInstall(
        val release: AppReleaseInfo,
        val apkFile: File,
        val downloadedVersionName: String = release.versionName,
        val downloadedVersionCode: Long = (release.parsedVersionCode ?: 0).toLong()
    ) : UpdateUiState

    data class Installing(
        val release: AppReleaseInfo,
        val apkFile: File,
        val downloadedVersionName: String = release.versionName,
        val downloadedVersionCode: Long = (release.parsedVersionCode ?: 0).toLong()
    ) : UpdateUiState

    data class Error(
        val message: String,
        val retryable: Boolean = true,
        val release: AppReleaseInfo? = null
    ) : UpdateUiState
}

private sealed interface ApkVerificationResult {
    data class Valid(val versionName: String, val versionCode: Long) : ApkVerificationResult
    data class Invalid(val errorMessage: String) : ApkVerificationResult
}

/**
 * Coordinates free public GitHub Releases update checks, cancellable APK downloads into
 * FileProvider-backed cache storage, strict pre-install integrity/version/signature checks,
 * and modern PackageInstaller.Session in-place upgrades.
 */
class AppUpdateController(private val appContext: Context) {

    companion object {
        const val DEFAULT_GITHUB_REPO = "sajcse/eBusinessApp"
        private const val PREFS_NAME = "smart_shop_erp_updater"
        private const val KEY_GITHUB_REPO = "github_update_repo"
        private const val UPDATES_CACHE_DIR = "updates"
        private const val USER_AGENT = "eBusinessApp-Android/${BuildConfig.VERSION_NAME}"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
        private const val MAX_REDIRECTS = 5
    }

    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _configuredRepo = MutableStateFlow(loadInitialRepo())
    val configuredRepo: StateFlow<String> = _configuredRepo.asStateFlow()

    private val _uiState = MutableStateFlow<UpdateUiState>(
        if (_configuredRepo.value.isBlank()) UpdateUiState.NotConfigured else UpdateUiState.Idle
    )
    val uiState: StateFlow<UpdateUiState> = _uiState.asStateFlow()

    private val _showDialog = MutableStateFlow(false)
    val showDialog: StateFlow<Boolean> = _showDialog.asStateFlow()

    private var dismissedTagForSession: String? = null
    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var installJob: Job? = null

    init {
        controllerScope.launch {
            ApkInstallEventBus.events.collect { event ->
                val current = _uiState.value
                when (event) {
                    ApkInstallEvent.ConfirmationLaunched -> {
                        // System update confirmation sheet is now on screen.
                    }
                    ApkInstallEvent.Succeeded -> {
                        _showDialog.value = false
                        val (verName, verCode) = getInstalledVersionInfo()
                        _uiState.value = UpdateUiState.UpToDate(
                            currentVersionName = verName,
                            currentVersionCode = verCode.toInt(),
                            checkedAtEpochMs = System.currentTimeMillis()
                        )
                    }
                    ApkInstallEvent.CancelledByUser -> {
                        if (current is UpdateUiState.Installing) {
                            _uiState.value = UpdateUiState.ReadyToInstall(
                                release = current.release,
                                apkFile = current.apkFile,
                                downloadedVersionName = current.downloadedVersionName,
                                downloadedVersionCode = current.downloadedVersionCode
                            )
                            _showDialog.value = true
                        }
                    }
                    is ApkInstallEvent.Failed -> {
                        val activeRelease = when (current) {
                            is UpdateUiState.Installing -> current.release
                            is UpdateUiState.ReadyToInstall -> current.release
                            else -> null
                        }
                        _uiState.value = UpdateUiState.Error(
                            message = event.reason,
                            retryable = true,
                            release = activeRelease
                        )
                        _showDialog.value = true
                    }
                }
            }
        }
    }

    private fun resolveBuildDefaultRepo(): String {
        val raw = BuildConfig.GITHUB_UPDATE_REPO.trim()
        if (raw.isEmpty() || raw.equals("UNCONFIGURED", ignoreCase = true)) {
            return DEFAULT_GITHUB_REPO
        }
        val normalized = AppUpdateEngine.normalizeRepoSlug(raw)
        return if (AppUpdateEngine.isValidRepoSlug(normalized)) normalized else DEFAULT_GITHUB_REPO
    }

    private fun loadInitialRepo(): String {
        val saved = prefs.getString(KEY_GITHUB_REPO, null)?.trim().orEmpty()
        if (saved.equals(DEFAULT_GITHUB_REPO, ignoreCase = true) && saved != DEFAULT_GITHUB_REPO) {
            prefs.edit().putString(KEY_GITHUB_REPO, DEFAULT_GITHUB_REPO).apply()
            return DEFAULT_GITHUB_REPO
        }
        if (saved.isNotEmpty() && AppUpdateEngine.isValidRepoSlug(saved)) return saved
        return resolveBuildDefaultRepo()
    }

    @Suppress("DEPRECATION")
    private fun getInstalledVersionInfo(): Pair<String, Long> {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.packageManager.getPackageInfo(
                    appContext.packageName,
                    PackageManager.PackageInfoFlags.of(0L)
                )
            } else {
                appContext.packageManager.getPackageInfo(appContext.packageName, 0)
            }
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode
            } else {
                info.versionCode.toLong()
            }
            val name = info.versionName?.takeIf { it.isNotBlank() } ?: BuildConfig.VERSION_NAME
            name to code
        } catch (_: Exception) {
            BuildConfig.VERSION_NAME to BuildConfig.VERSION_CODE.toLong()
        }
    }

    fun saveConfiguredRepo(rawInput: String): Result<String> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_GITHUB_REPO).apply()
            val resolved = resolveBuildDefaultRepo()
            _configuredRepo.value = resolved
            _uiState.value = if (resolved.isBlank()) UpdateUiState.NotConfigured else UpdateUiState.Idle
            return Result.success(resolved)
        }
        val normalized = AppUpdateEngine.normalizeRepoSlug(trimmed)
        if (!AppUpdateEngine.isValidRepoSlug(normalized)) {
            return Result.failure(
                IllegalArgumentException("Use owner/repo format (for example: $DEFAULT_GITHUB_REPO).")
            )
        }
        prefs.edit().putString(KEY_GITHUB_REPO, normalized).apply()
        _configuredRepo.value = normalized
        dismissedTagForSession = null
        _uiState.value = UpdateUiState.Idle
        return Result.success(normalized)
    }

    fun openUpdateDialog() {
        _showDialog.value = true
    }

    fun dismissForSession() {
        val activeTag = when (val s = _uiState.value) {
            is UpdateUiState.UpdateAvailable -> s.release.tagName
            is UpdateUiState.PermissionRequired -> s.release.tagName
            is UpdateUiState.ReadyToInstall -> s.release.tagName
            is UpdateUiState.Installing -> s.release.tagName
            else -> null
        }
        if (activeTag != null) {
            dismissedTagForSession = activeTag
        }
        _showDialog.value = false
    }

    fun closeDialog() {
        _showDialog.value = false
    }

    fun checkForUpdates(scope: CoroutineScope, manual: Boolean) {
        val repoSlug = _configuredRepo.value.trim()
        if (repoSlug.isEmpty() || !AppUpdateEngine.isValidRepoSlug(repoSlug)) {
            _uiState.value = UpdateUiState.NotConfigured
            return
        }
        if (_uiState.value is UpdateUiState.Downloading ||
            _uiState.value is UpdateUiState.Verifying ||
            _uiState.value is UpdateUiState.Installing
        ) {
            if (manual) _showDialog.value = true
            return
        }

        checkJob?.cancel()
        checkJob = scope.launch {
            _uiState.value = UpdateUiState.Checking(manual = manual)
            val result = withContext(Dispatchers.IO) {
                cleanupOldCachedApks()
                fetchLatestRelease(repoSlug)
            }
            result.fold(
                onSuccess = { release ->
                    val (currentVersionName, currentVersionCodeLong) = getInstalledVersionInfo()
                    val currentVersionCode = currentVersionCodeLong.toInt()
                    if (release != null && AppUpdateEngine.isUpdateAvailable(currentVersionName, currentVersionCode, release)) {
                        _uiState.value = UpdateUiState.UpdateAvailable(
                            release = release,
                            currentVersionName = currentVersionName,
                            currentVersionCode = currentVersionCode
                        )
                        if (manual || dismissedTagForSession != release.tagName) {
                            _showDialog.value = true
                        }
                    } else {
                        _uiState.value = UpdateUiState.UpToDate(
                            currentVersionName = currentVersionName,
                            currentVersionCode = currentVersionCode,
                            checkedAtEpochMs = System.currentTimeMillis()
                        )
                    }
                },
                onFailure = { err ->
                    if (err is CancellationException) throw err
                    if (manual) {
                        _uiState.value = UpdateUiState.Error(
                            message = err.message ?: "Could not check GitHub Releases right now.",
                            retryable = true
                        )
                    } else {
                        // Silent auto-check on launch never disturbs the user if offline or rate-limited
                        _uiState.value = UpdateUiState.Idle
                    }
                }
            )
        }
    }

    fun startDownload(scope: CoroutineScope, activityContext: Context, release: AppReleaseInfo) {
        if (!AppUpdateEngine.isTrustedDownloadUrl(release.apkDownloadUrl)) {
            _uiState.value = UpdateUiState.Error(
                message = "Download blocked: untrusted APK host.",
                retryable = false,
                release = release
            )
            return
        }

        downloadJob?.cancel()
        _showDialog.value = true
        downloadJob = scope.launch {
            _uiState.value = UpdateUiState.Downloading(
                release = release,
                downloadedBytes = 0L,
                totalBytes = release.apkSizeBytes,
                progressFraction = 0f
            )
            try {
                val downloadedFile = withContext(Dispatchers.IO) {
                    cleanupOldCachedApks()
                    downloadApkFile(release) { downloaded, total ->
                        val fraction = if (total > 0L) {
                            (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        _uiState.value = UpdateUiState.Downloading(
                            release = release,
                            downloadedBytes = downloaded,
                            totalBytes = total,
                            progressFraction = fraction
                        )
                    }
                }

                _uiState.value = UpdateUiState.Verifying(release)

                val verification = withContext(Dispatchers.IO) {
                    verifyDownloadedApk(release, downloadedFile)
                }
                when (verification) {
                    is ApkVerificationResult.Invalid -> {
                        downloadedFile.delete()
                        _uiState.value = UpdateUiState.Error(
                            message = verification.errorMessage,
                            retryable = true,
                            release = release
                        )
                        return@launch
                    }
                    is ApkVerificationResult.Valid -> {
                        if (canInstallPackages(activityContext)) {
                            _uiState.value = UpdateUiState.ReadyToInstall(
                                release = release,
                                apkFile = downloadedFile,
                                downloadedVersionName = verification.versionName,
                                downloadedVersionCode = verification.versionCode
                            )
                            launchApkInstaller(activityContext, downloadedFile)
                        } else {
                            _uiState.value = UpdateUiState.PermissionRequired(
                                release = release,
                                apkFile = downloadedFile,
                                downloadedVersionName = verification.versionName,
                                downloadedVersionCode = verification.versionCode
                            )
                        }
                    }
                }
            } catch (_: CancellationException) {
                val (verName, verCode) = getInstalledVersionInfo()
                _uiState.value = UpdateUiState.UpdateAvailable(
                    release = release,
                    currentVersionName = verName,
                    currentVersionCode = verCode.toInt()
                )
            } catch (e: Exception) {
                _uiState.value = UpdateUiState.Error(
                    message = e.message ?: "APK download failed. Please check your internet connection and retry.",
                    retryable = true,
                    release = release
                )
            }
        }
    }

    fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context): Result<Unit> {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        }
    }

    /**
     * Installs the verified APK in place using Android's official PackageInstaller.Session API
     * (explicitly bound to this packageName so OEMs like ColorOS/Realme/MIUI update the running
     * app cleanly and surface real errors). Falls back to FileProvider ACTION_VIEW if needed.
     */
    fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            val err = IllegalStateException("Downloaded APK file is missing. Please download the update again.")
            _uiState.value = UpdateUiState.Error(err.message!!, retryable = true)
            return Result.failure(err)
        }

        val current = _uiState.value
        val activeRelease = when (current) {
            is UpdateUiState.ReadyToInstall -> current.release
            is UpdateUiState.PermissionRequired -> current.release
            is UpdateUiState.Installing -> current.release
            else -> null
        }
        val verName = when (current) {
            is UpdateUiState.ReadyToInstall -> current.downloadedVersionName
            is UpdateUiState.PermissionRequired -> current.downloadedVersionName
            is UpdateUiState.Installing -> current.downloadedVersionName
            else -> activeRelease?.versionName.orEmpty()
        }
        val verCode = when (current) {
            is UpdateUiState.ReadyToInstall -> current.downloadedVersionCode
            is UpdateUiState.PermissionRequired -> current.downloadedVersionCode
            is UpdateUiState.Installing -> current.downloadedVersionCode
            else -> (activeRelease?.parsedVersionCode ?: 0).toLong()
        }

        if (activeRelease != null) {
            _uiState.value = UpdateUiState.Installing(
                release = activeRelease,
                apkFile = apkFile,
                downloadedVersionName = verName,
                downloadedVersionCode = verCode
            )
        }

        installJob?.cancel()
        installJob = controllerScope.launch {
            val sessionResult = withContext(Dispatchers.IO) {
                commitPackageInstallerSession(apkFile)
            }
            sessionResult.onFailure { sessionErr ->
                // Fallback to classic FileProvider ACTION_VIEW if OEM blocks PackageInstaller.Session
                val fallback = launchLegacyFileProviderInstaller(context, apkFile)
                fallback.onFailure { fallbackErr ->
                    _uiState.value = UpdateUiState.Error(
                        message = fallbackErr.message ?: sessionErr.message ?: "Unable to launch Android installer.",
                        retryable = true,
                        release = activeRelease
                    )
                }
            }
        }
        return Result.success(Unit)
    }

    private fun commitPackageInstallerSession(apkFile: File): Result<Unit> {
        return runCatching {
            val packageInstaller = appContext.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(appContext.packageName)
                setSize(apkFile.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_UNSPECIFIED)
                }
            }

            val sessionId = packageInstaller.createSession(params)
            var session: PackageInstaller.Session? = null
            try {
                session = packageInstaller.openSession(sessionId)
                session.openWrite("base.apk", 0L, apkFile.length()).use { outStream ->
                    FileInputStream(apkFile).use { inStream ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) {
                            val read = inStream.read(buffer)
                            if (read <= 0) break
                            outStream.write(buffer, 0, read)
                        }
                    }
                    session.fsync(outStream)
                }

                // Explicit PendingIntent is mandatory on Android 14+ (API 34+) with FLAG_MUTABLE
                val callbackIntent = Intent(appContext, ApkInstallResultReceiver::class.java).apply {
                    action = ApkInstallResultReceiver.ACTION_INSTALL_RESULT
                }
                val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                } else {
                    PendingIntent.FLAG_UPDATE_CURRENT
                }
                val pendingIntent = PendingIntent.getBroadcast(
                    appContext,
                    sessionId,
                    callbackIntent,
                    flags
                )
                session.commit(pendingIntent.intentSender)
            } catch (t: Throwable) {
                runCatching { session?.abandon() }
                throw t
            } finally {
                runCatching { session?.close() }
            }
        }
    }

    private fun launchLegacyFileProviderInstaller(context: Context, apkFile: File): Result<Unit> {
        return runCatching {
            val uri = FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
        }
    }

    /**
     * Called when MainActivity resumes (e.g., returning from Android's "Install unknown apps" screen
     * or returning after dismissing the system installer sheet).
     */
    fun onAppResumed(context: Context) {
        val current = _uiState.value
        when {
            current is UpdateUiState.PermissionRequired && canInstallPackages(context) -> {
                if (current.apkFile.exists() && current.apkFile.length() > 0L) {
                    _uiState.value = UpdateUiState.ReadyToInstall(
                        release = current.release,
                        apkFile = current.apkFile,
                        downloadedVersionName = current.downloadedVersionName,
                        downloadedVersionCode = current.downloadedVersionCode
                    )
                    _showDialog.value = true
                    launchApkInstaller(context, current.apkFile)
                } else {
                    val (verName, verCode) = getInstalledVersionInfo()
                    _uiState.value = UpdateUiState.UpdateAvailable(
                        release = current.release,
                        currentVersionName = verName,
                        currentVersionCode = verCode.toInt()
                    )
                }
            }
            current is UpdateUiState.Installing -> {
                // If user backed out of the system installer without confirming, offer Install Now again.
                if (current.apkFile.exists() && current.apkFile.length() > 0L) {
                    _uiState.value = UpdateUiState.ReadyToInstall(
                        release = current.release,
                        apkFile = current.apkFile,
                        downloadedVersionName = current.downloadedVersionName,
                        downloadedVersionCode = current.downloadedVersionCode
                    )
                }
            }
        }
    }

    private fun fetchLatestRelease(repoSlug: String): Result<AppReleaseInfo?> {
        return runCatching {
            val apiUrl = AppUpdateEngine.buildLatestReleaseApiUrl(repoSlug)
            val connection = openTrustedConnection(
                urlString = apiUrl,
                acceptHeader = "application/vnd.github+json"
            )
            try {
                when (val code = connection.responseCode) {
                    HttpURLConnection.HTTP_OK -> {
                        val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                        val parsed = AppUpdateEngine.parseReleaseJson(body)
                            ?: throw IllegalStateException("Latest GitHub Release has no public .apk file attached.")
                        parsed
                    }
                    HttpURLConnection.HTTP_NOT_FOUND -> {
                        throw IllegalStateException("No published GitHub Release found for $repoSlug.")
                    }
                    HttpURLConnection.HTTP_FORBIDDEN -> {
                        val remaining = connection.getHeaderField("X-RateLimit-Remaining")
                        if (remaining == "0") {
                            throw IllegalStateException("GitHub API rate limit reached (60 checks/hour). Please try again later.")
                        } else {
                            throw IllegalStateException("Repository $repoSlug is private or inaccessible.")
                        }
                    }
                    else -> {
                        throw IllegalStateException("GitHub Releases check failed (HTTP $code).")
                    }
                }
            } finally {
                connection.disconnect()
            }
        }
    }

    private suspend fun downloadApkFile(
        release: AppReleaseInfo,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File {
        val updatesDir = File(appContext.cacheDir, UPDATES_CACHE_DIR).apply { mkdirs() }
        val uniqueName = AppUpdateEngine.sanitizeApkFileName("${release.tagName}_${release.apkName}")
        val finalFile = File(updatesDir, uniqueName)
        val tempFile = File(updatesDir, "${finalFile.name}.part")

        if (tempFile.exists()) tempFile.delete()
        if (finalFile.exists()) finalFile.delete()

        val connection = openTrustedConnection(
            urlString = release.apkDownloadUrl,
            acceptHeader = "application/octet-stream"
        )
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("Failed to download APK from GitHub (HTTP $code).")
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloadedBytes = 0L
            var lastEmitMs = 0L

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 80L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                            lastEmitMs = now
                            onProgress(downloadedBytes, totalBytes)
                        }
                    }
                    output.flush()
                }
            }

            if (downloadedBytes <= 0L) {
                tempFile.delete()
                throw IllegalStateException("Downloaded APK file is empty.")
            }

            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }
            return finalFile
        } catch (e: Throwable) {
            tempFile.delete()
            throw e
        } finally {
            connection.disconnect()
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyDownloadedApk(release: AppReleaseInfo, apkFile: File): ApkVerificationResult {
        if (!AppUpdateEngine.verifyApkFileHeader(apkFile)) {
            return ApkVerificationResult.Invalid("Downloaded file is not a valid Android APK package.")
        }
        if (release.apkSizeBytes > 0L && apkFile.length() != release.apkSizeBytes) {
            return ApkVerificationResult.Invalid(
                "Incomplete APK download (${apkFile.length()} / ${release.apkSizeBytes} bytes). Please retry."
            )
        }

        // Priority: GitHub server-computed asset digest > companion .sha256 file > release-body sha256 note.
        val expectedHash = release.assetDigestSha256
            ?: fetchCompanionSha256(release)
            ?: release.expectedSha256
        if (!expectedHash.isNullOrBlank()) {
            val actualHash = AppUpdateEngine.computeFileSha256(apkFile)
            if (!actualHash.equals(expectedHash.trim(), ignoreCase = true)) {
                return ApkVerificationResult.Invalid(
                    "APK integrity check failed (SHA-256 mismatch: expected ${expectedHash.take(8)}…, got ${actualHash.take(8)}…). If you wrote sha256 in the GitHub Release notes, remove or update it to match the uploaded APK."
                )
            }
        }

        val archiveInfo = readApkPackageInfo(apkFile)
            ?: return ApkVerificationResult.Invalid("Downloaded APK package could not be parsed by Android. Please retry.")

        if (archiveInfo.packageName != appContext.packageName) {
            return ApkVerificationResult.Invalid(
                "Package ID mismatch: the APK on GitHub is '${archiveInfo.packageName}', but this installed app is '${appContext.packageName}'. Upload an APK with the same applicationId."
            )
        }

        val downloadedVersionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            archiveInfo.longVersionCode
        } else {
            archiveInfo.versionCode.toLong()
        }
        val downloadedVersionName = archiveInfo.versionName?.takeIf { it.isNotBlank() } ?: release.versionName
        val (installedVersionName, installedVersionCode) = getInstalledVersionInfo()

        if (downloadedVersionCode <= installedVersionCode) {
            return ApkVerificationResult.Invalid(
                "The APK attached to GitHub Release ${release.tagName} is v$downloadedVersionName (Build $downloadedVersionCode), which is NOT newer than your installed v$installedVersionName (Build $installedVersionCode). Please upload the freshly built higher-versionCode APK to GitHub Releases."
            )
        }

        // Verify signing certificate compatibility before invoking Android's installer
        val installedCertDigests = extractCertSha256Digests(readInstalledPackageInfoWithSigners())
        val downloadedCertDigests = extractCertSha256Digests(archiveInfo)
        if (installedCertDigests.isNotEmpty() && downloadedCertDigests.isNotEmpty() &&
            installedCertDigests.intersect(downloadedCertDigests).isEmpty()
        ) {
            return ApkVerificationResult.Invalid(
                "Signing key mismatch: the APK on GitHub Release ${release.tagName} was signed with a different keystore than the installed app, so Android cannot update it in place. Sign with the same keystore or uninstall the old app first."
            )
        }

        return ApkVerificationResult.Valid(
            versionName = downloadedVersionName,
            versionCode = downloadedVersionCode
        )
    }

    @Suppress("DEPRECATION")
    private fun readApkPackageInfo(apkFile: File): PackageInfo? {
        return try {
            val pm = appContext.packageManager
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    pm.getPackageArchiveInfo(
                        apkFile.absolutePath,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                    ) ?: pm.getPackageArchiveInfo(
                        apkFile.absolutePath,
                        PackageManager.PackageInfoFlags.of(0L)
                    )
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                    pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)
                        ?: pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
                }
                else -> {
                    pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_SIGNATURES)
                        ?: pm.getPackageArchiveInfo(apkFile.absolutePath, 0)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun readInstalledPackageInfoWithSigners(): PackageInfo? {
        return try {
            val pm = appContext.packageManager
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                    pm.getPackageInfo(
                        appContext.packageName,
                        PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong())
                    )
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> {
                    pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                }
                else -> {
                    pm.getPackageInfo(appContext.packageName, PackageManager.GET_SIGNATURES)
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    @Suppress("DEPRECATION")
    private fun extractCertSha256Digests(info: PackageInfo?): Set<String> {
        if (info == null) return emptySet()
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = info.signingInfo
            when {
                signingInfo == null -> emptyArray()
                signingInfo.hasMultipleSigners() -> signingInfo.apkContentsSigners
                else -> signingInfo.signingCertificateHistory
            }
        } else {
            info.signatures ?: emptyArray()
        }
        if (signatures.isEmpty()) return emptySet()
        val digest = MessageDigest.getInstance("SHA-256")
        return signatures.mapNotNull { sig ->
            runCatching {
                digest.reset()
                digest.digest(sig.toByteArray()).joinToString("") { "%02x".format(Locale.US, it) }
            }.getOrNull()
        }.toSet()
    }

    private fun fetchCompanionSha256(release: AppReleaseInfo): String? {
        val shaUrl = release.sha256AssetUrl ?: return null
        if (!AppUpdateEngine.isTrustedDownloadUrl(shaUrl)) return null
        return try {
            val conn = openTrustedConnection(shaUrl, "text/plain")
            try {
                if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                    val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    AppUpdateEngine.extractSha256FromChecksumText(text, release.apkName)
                } else {
                    null
                }
            } finally {
                conn.disconnect()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun openTrustedConnection(urlString: String, acceptHeader: String): HttpURLConnection {
        var currentUrl = urlString
        for (hop in 0..MAX_REDIRECTS) {
            require(AppUpdateEngine.isTrustedDownloadUrl(currentUrl)) {
                "Blocked redirect to untrusted host."
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                useCaches = false
                defaultUseCaches = false
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("Cache-Control", "no-cache")
                setRequestProperty("User-Agent", USER_AGENT)
                if (currentUrl.startsWith("https://api.github.com/")) {
                    setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                }
            }
            val status = conn.responseCode
            val isRedirect = status == HttpURLConnection.HTTP_MOVED_PERM ||
                status == HttpURLConnection.HTTP_MOVED_TEMP ||
                status == HttpURLConnection.HTTP_SEE_OTHER ||
                status == 307 ||
                status == 308
            if (!isRedirect) {
                return conn
            }
            val location = conn.getHeaderField("Location")
            conn.disconnect()
            if (location.isNullOrBlank()) {
                throw IllegalStateException("Incomplete redirect response from GitHub.")
            }
            currentUrl = URL(URL(currentUrl), location).toString()
        }
        throw IllegalStateException("Too many redirects while contacting GitHub.")
    }

    private fun cleanupOldCachedApks() {
        val dir = File(appContext.cacheDir, UPDATES_CACHE_DIR)
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()?.forEach { file ->
            if (file.isFile) {
                file.delete()
            }
        }
    }
}
