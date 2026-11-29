package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.data.update.UpdateUiState
import com.example.domain.AppLanguage
import com.example.domain.AppReleaseInfo
import com.example.domain.AppUpdateEngine
import com.example.domain.ErpStrings
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.RoyalBlue
import java.io.File
import kotlin.math.roundToInt

@Composable
fun AppUpdatesSettingsCard(
    lang: AppLanguage,
    updateState: UpdateUiState,
    configuredRepo: String,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateDialog: () -> Unit,
    onSaveRepo: (String) -> Result<String>
) {
    var showRepoDialog by remember { mutableStateOf(false) }

    val (pillLabel, pillColor) = when (updateState) {
        is UpdateUiState.UpdateAvailable -> ErpStrings.tr(lang, "UPDATE READY", "আপডেট প্রস্তুত") to RoyalBlue
        is UpdateUiState.Downloading -> ErpStrings.tr(lang, "DOWNLOADING", "ডাউনলোড হচ্ছে") to RoyalBlue
        is UpdateUiState.Verifying -> ErpStrings.tr(lang, "VERIFYING", "যাচাই হচ্ছে") to RoyalBlue
        is UpdateUiState.PermissionRequired -> ErpStrings.tr(lang, "PERMISSION", "অনুমতি প্রয়োজন") to AmberWarning
        is UpdateUiState.ReadyToInstall -> ErpStrings.tr(lang, "INSTALL READY", "ইনস্টল প্রস্তুত") to EmeraldSuccess
        is UpdateUiState.Installing -> ErpStrings.tr(lang, "INSTALLING", "ইনস্টল হচ্ছে") to RoyalBlue
        is UpdateUiState.Checking -> ErpStrings.tr(lang, "CHECKING", "যাচাই হচ্ছে") to RoyalBlue
        is UpdateUiState.UpToDate -> ErpStrings.tr(lang, "UP TO DATE", "সর্বশেষ ভার্সন") to EmeraldSuccess
        is UpdateUiState.NotConfigured -> ErpStrings.tr(lang, "SETUP NEEDED", "সেটআপ প্রয়োজন") to AmberWarning
        is UpdateUiState.Error -> ErpStrings.tr(lang, "ERROR", "ত্রুটি") to CrimsonAlert
        UpdateUiState.Idle -> ErpStrings.tr(lang, "GITHUB RELEASES", "গিটহাব রিলিজ") to RoyalBlue
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = CardDefaults.outlinedCardBorder(),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_app_updates_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(RoyalBlue.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SystemUpdate,
                            contentDescription = ErpStrings.tr(lang, "App Updates", "অ্যাপ আপডেট"),
                            tint = RoyalBlue,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Column {
                        Text(
                            text = ErpStrings.tr(lang, "App Updates", "অ্যাপ আপডেট"),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = BuildConfig.APPLICATION_ID,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = MonoFontFamily,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                StatusPill(pillLabel, pillColor)
            }

            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = ErpStrings.tr(lang, "Public GitHub Repository", "পাবলিক গিটহাব রিপোজিটরি"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = configuredRepo.ifBlank {
                                ErpStrings.tr(lang, "Not linked yet (owner/repo)", "যুক্ত করা হয়নি (owner/repo)")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = if (configuredRepo.isNotBlank()) MonoFontFamily else MaterialTheme.typography.bodySmall.fontFamily,
                            fontWeight = FontWeight.SemiBold,
                            color = if (configuredRepo.isNotBlank()) MaterialTheme.colorScheme.onSurface else AmberWarning,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = { showRepoDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_edit_update_repo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = ErpStrings.tr(lang, "Configure Repository", "রিপোজিটরি সেট করুন"),
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (configuredRepo.isBlank()) {
                                ErpStrings.tr(lang, "Set Repo", "সেট করুন")
                            } else {
                                ErpStrings.tr(lang, "Edit", "পরিবর্তন")
                            }
                        )
                    }
                }
            }

            val detailText: Pair<String, Color>? = when (updateState) {
                is UpdateUiState.UpdateAvailable -> ErpStrings.tr(
                    lang,
                    "New version v${updateState.release.versionName} is available (${AppUpdateEngine.formatFileSize(updateState.release.apkSizeBytes)}).",
                    "নতুন ভার্সন v${updateState.release.versionName} পাওয়া গেছে (${AppUpdateEngine.formatFileSize(updateState.release.apkSizeBytes)})।"
                ) to RoyalBlue

                is UpdateUiState.UpToDate -> ErpStrings.tr(
                    lang,
                    "You are running the latest published release.",
                    "আপনি সর্বশেষ ভার্সন ব্যবহার করছেন।"
                ) to EmeraldSuccess

                is UpdateUiState.Downloading -> {
                    val pct = (updateState.progressFraction * 100f).roundToInt()
                    ErpStrings.tr(
                        lang,
                        "Downloading v${updateState.release.versionName}... $pct%",
                        "v${updateState.release.versionName} ডাউনলোড হচ্ছে... $pct%"
                    ) to RoyalBlue
                }

                is UpdateUiState.PermissionRequired -> ErpStrings.tr(
                    lang,
                    "Allow 'Install unknown apps' to finish installing v${updateState.release.versionName}.",
                    "v${updateState.release.versionName} ইনস্টল করতে অনুমতি দিন।"
                ) to AmberWarning

                is UpdateUiState.ReadyToInstall -> ErpStrings.tr(
                    lang,
                    "v${updateState.downloadedVersionName} (Build ${updateState.downloadedVersionCode}) is verified and ready to install.",
                    "v${updateState.downloadedVersionName} (Build ${updateState.downloadedVersionCode}) যাচাই সম্পন্ন এবং ইনস্টলের জন্য প্রস্তুত।"
                ) to EmeraldSuccess

                is UpdateUiState.Installing -> ErpStrings.tr(
                    lang,
                    "Installing v${updateState.downloadedVersionName} (Build ${updateState.downloadedVersionCode})… Confirm Android's Update prompt.",
                    "v${updateState.downloadedVersionName} (Build ${updateState.downloadedVersionCode}) ইনস্টল হচ্ছে… অ্যান্ড্রয়েডের Update বাটনে ট্যাপ করুন।"
                ) to RoyalBlue

                is UpdateUiState.Error -> updateState.message to CrimsonAlert
                is UpdateUiState.NotConfigured -> ErpStrings.tr(
                    lang,
                    "Link your public GitHub repository (owner/repo) to enable free automatic APK updates.",
                    "ফ্রি ইন-অ্যাপ APK আপডেটের জন্য আপনার পাবলিক গিটহাব রিপোজিটরি (owner/repo) যুক্ত করুন।"
                ) to MaterialTheme.colorScheme.onSurfaceVariant

                else -> null
            }

            if (detailText != null) {
                Text(
                    text = detailText.first,
                    style = MaterialTheme.typography.bodySmall,
                    color = detailText.second
                )
            }

            val hasActiveUpdateFlow = updateState is UpdateUiState.UpdateAvailable ||
                updateState is UpdateUiState.Downloading ||
                updateState is UpdateUiState.Verifying ||
                updateState is UpdateUiState.PermissionRequired ||
                updateState is UpdateUiState.ReadyToInstall ||
                updateState is UpdateUiState.Installing

            if (hasActiveUpdateFlow) {
                Button(
                    onClick = onOpenUpdateDialog,
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_view_update_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.InstallMobile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = when (updateState) {
                            is UpdateUiState.Downloading -> ErpStrings.tr(lang, "View Download Progress", "ডাউনলোড অগ্রগতি দেখুন")
                            is UpdateUiState.ReadyToInstall -> ErpStrings.tr(lang, "Install Downloaded Update", "ডাউনলোডকৃত আপডেট ইনস্টল করুন")
                            is UpdateUiState.PermissionRequired -> ErpStrings.tr(lang, "Complete Update Install", "আপডেট ইনস্টল সম্পন্ন করুন")
                            else -> ErpStrings.tr(lang, "View & Install Update", "আপডেট দেখুন ও ইনস্টল করুন")
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                OutlinedButton(
                    enabled = updateState !is UpdateUiState.Checking,
                    onClick = {
                        if (configuredRepo.isBlank()) {
                            showRepoDialog = true
                        } else {
                            onCheckForUpdates()
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("settings_check_updates_button")
                ) {
                    if (updateState is UpdateUiState.Checking) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(ErpStrings.tr(lang, "Checking GitHub Releases...", "গিটহাব রিলিজ যাচাই হচ্ছে..."))
                    } else {
                        Icon(
                            imageVector = if (configuredRepo.isBlank()) Icons.Filled.Edit else Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (configuredRepo.isBlank()) {
                                ErpStrings.tr(lang, "Configure GitHub Repo", "গিটহাব রিপো সেট করুন")
                            } else {
                                ErpStrings.tr(lang, "Check for Updates", "আপডেট চেক করুন")
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showRepoDialog) {
        ConfigureGitHubRepoDialog(
            lang = lang,
            initialRepo = configuredRepo,
            onDismiss = { showRepoDialog = false },
            onSave = { raw ->
                val result = onSaveRepo(raw)
                if (result.isSuccess) {
                    showRepoDialog = false
                    if (result.getOrNull().orEmpty().isNotBlank()) {
                        onCheckForUpdates()
                    }
                }
                result
            }
        )
    }
}

@Composable
private fun ConfigureGitHubRepoDialog(
    lang: AppLanguage,
    initialRepo: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Result<String>
) {
    var repoInput by remember(initialRepo) { mutableStateOf(initialRepo) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(20.dp),
        title = {
            Text(
                text = ErpStrings.tr(lang, "GitHub Releases Repository", "গিটহাব রিলিজ রিপোজিটরি"),
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = ErpStrings.tr(
                        lang,
                        "Enter your public GitHub repository as owner/repo (or paste its GitHub URL). Attach your signed release APK to each GitHub Release.",
                        "আপনার পাবলিক গিটহাব রিপোজিটরি owner/repo ফরম্যাটে লিখুন। প্রতিটি গিটহাব রিলিজে সাইন করা APK ফাইল যুক্ত করুন।"
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = repoInput,
                    onValueChange = {
                        repoInput = it
                        errorMessage = null
                    },
                    label = { Text(ErpStrings.tr(lang, "Repository (owner/repo)", "রিপোজিটরি (owner/repo)")) },
                    placeholder = { Text("sajcse/eBusinessAPP") },
                    singleLine = true,
                    isError = errorMessage != null,
                    supportingText = errorMessage?.let { msg -> { Text(msg, color = CrimsonAlert) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("update_repo_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val result = onSave(repoInput)
                    if (result.isFailure) {
                        errorMessage = result.exceptionOrNull()?.message ?: "Invalid repository format."
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("update_repo_save_button")
            ) {
                Text(ErpStrings.tr(lang, "Save & Check", "সেভ ও চেক করুন"), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("update_repo_cancel_button")
            ) {
                Text(ErpStrings.tr(lang, "Cancel", "বাতিল"))
            }
        }
    )
}

@Composable
fun AppUpdateDialog(
    lang: AppLanguage,
    state: UpdateUiState,
    onUpdateNow: (AppReleaseInfo) -> Unit,
    onLater: () -> Unit,
    onCancelDownload: () -> Unit,
    onOpenPermissionSettings: () -> Unit,
    onInstallApk: (File) -> Unit,
    onRetryCheck: () -> Unit,
    onClose: () -> Unit
) {
    val isBusy = state is UpdateUiState.Downloading ||
        state is UpdateUiState.Verifying ||
        state is UpdateUiState.Installing

    Dialog(
        onDismissRequest = {
            if (!isBusy) {
                if (state is UpdateUiState.UpdateAvailable) onLater() else onClose()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isBusy,
            dismissOnClickOutside = !isBusy,
            usePlatformDefaultWidth = true
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("app_update_dialog")
        ) {
            AnimatedContent(
                targetState = state,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                contentKey = { it::class },
                label = "app_update_dialog_content"
            ) { currentState ->
                when (currentState) {
                    is UpdateUiState.UpdateAvailable -> UpdateAvailableContent(
                        lang = lang,
                        state = currentState,
                        onUpdateNow = { onUpdateNow(currentState.release) },
                        onLater = onLater
                    )

                    is UpdateUiState.Downloading -> DownloadingContent(
                        lang = lang,
                        state = currentState,
                        onCancel = onCancelDownload
                    )

                    is UpdateUiState.Verifying -> VerifyingContent(
                        lang = lang,
                        release = currentState.release
                    )

                    is UpdateUiState.PermissionRequired -> PermissionRequiredContent(
                        lang = lang,
                        release = currentState.release,
                        onOpenSettings = onOpenPermissionSettings,
                        onLater = onLater
                    )

                    is UpdateUiState.ReadyToInstall -> ReadyToInstallContent(
                        lang = lang,
                        release = currentState.release,
                        downloadedVersionName = currentState.downloadedVersionName,
                        downloadedVersionCode = currentState.downloadedVersionCode,
                        onInstall = { onInstallApk(currentState.apkFile) },
                        onLater = onLater
                    )

                    is UpdateUiState.Installing -> InstallingContent(
                        lang = lang,
                        versionName = currentState.downloadedVersionName,
                        versionCode = currentState.downloadedVersionCode
                    )

                    is UpdateUiState.Error -> UpdateErrorContent(
                        lang = lang,
                        state = currentState,
                        onRetry = {
                            val rel = currentState.release
                            if (rel != null) onUpdateNow(rel) else onRetryCheck()
                        },
                        onClose = onClose
                    )

                    else -> {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            CircularProgressIndicator()
                            Text(ErpStrings.tr(lang, "Checking for updates...", "আপডেট যাচাই হচ্ছে..."))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateAvailableContent(
    lang: AppLanguage,
    state: UpdateUiState.UpdateAvailable,
    onUpdateNow: () -> Unit,
    onLater: () -> Unit
) {
    val release = state.release
    val releaseDate = remember(release.publishedAt) { AppUpdateEngine.formatReleaseDate(release.publishedAt) }
    val sizeText = remember(release.apkSizeBytes) { AppUpdateEngine.formatFileSize(release.apkSizeBytes) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(RoyalBlue.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudDownload,
                    contentDescription = ErpStrings.tr(lang, "New Update Available", "নতুন আপডেট পাওয়া গেছে"),
                    tint = RoyalBlue,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ErpStrings.tr(lang, "Update Available", "নতুন আপডেট পাওয়া গেছে"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = release.releaseTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Surface(
            color = RoyalBlue.copy(alpha = 0.08f),
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.2f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "v${state.currentVersionName}",
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = MonoFontFamily,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = null,
                        tint = RoyalBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "v${release.versionName}",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = RoyalBlue
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${ErpStrings.tr(lang, "APK Size", "ফাইলের আকার")}: $sizeText",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (releaseDate.isNotEmpty()) {
                        Text(
                            text = releaseDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = ErpStrings.tr(lang, "What's New", "নতুন যা যুক্ত হয়েছে"),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp, max = 180.dp)
            ) {
                Text(
                    text = release.changelog.ifBlank {
                        ErpStrings.tr(
                            lang,
                            "Performance improvements, stability enhancements, and bug fixes.",
                            "পারফরম্যান্স উন্নয়ন এবং বাগ ফিক্স করা হয়েছে।"
                        )
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                )
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onLater,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("update_dialog_later_button")
            ) {
                Text(ErpStrings.tr(lang, "Later", "পরে"))
            }
            Button(
                onClick = onUpdateNow,
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .weight(1.35f)
                    .height(48.dp)
                    .testTag("update_dialog_update_now_button")
            ) {
                Icon(Icons.Filled.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = ErpStrings.tr(lang, "Update Now", "আপডেট করুন"),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }
}

@Composable
private fun DownloadingContent(
    lang: AppLanguage,
    state: UpdateUiState.Downloading,
    onCancel: () -> Unit
) {
    val pct = (state.progressFraction * 100f).roundToInt().coerceIn(0, 100)
    val downloadedLabel = AppUpdateEngine.formatFileSize(state.downloadedBytes)
    val totalLabel = if (state.totalBytes > 0L) AppUpdateEngine.formatFileSize(state.totalBytes) else "..."

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(RoyalBlue.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CloudDownload,
                    contentDescription = ErpStrings.tr(lang, "Downloading Update", "আপডেট ডাউনলোড হচ্ছে"),
                    tint = RoyalBlue,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = ErpStrings.tr(lang, "Downloading Update...", "আপডেট ডাউনলোড হচ্ছে..."),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "v${state.release.versionName} • ${state.release.apkName}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = "$pct%",
                style = MaterialTheme.typography.titleMedium,
                fontFamily = MonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = RoyalBlue
            )
        }

        if (state.totalBytes > 0L) {
            LinearProgressIndicator(
                progress = { state.progressFraction.coerceIn(0f, 1f) },
                color = RoyalBlue,
                trackColor = RoyalBlue.copy(alpha = 0.15f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        } else {
            LinearProgressIndicator(
                color = RoyalBlue,
                trackColor = RoyalBlue.copy(alpha = 0.15f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp))
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$downloadedLabel / $totalLabel",
                style = MaterialTheme.typography.labelMedium,
                fontFamily = MonoFontFamily,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = ErpStrings.tr(lang, "HTTPS Verified", "নিরাপদ ডাউনলোড"),
                style = MaterialTheme.typography.labelSmall,
                color = EmeraldSuccess
            )
        }

        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("update_dialog_cancel_download_button")
        ) {
            Text(ErpStrings.tr(lang, "Cancel Download", "ডাউনলোড বাতিল করুন"))
        }
    }
}

@Composable
private fun VerifyingContent(
    lang: AppLanguage,
    release: AppReleaseInfo
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(EmeraldSuccess.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.VerifiedUser,
                contentDescription = ErpStrings.tr(lang, "Verifying APK", "APK যাচাই হচ্ছে"),
                tint = EmeraldSuccess,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = ErpStrings.tr(lang, "Verifying Package...", "প্যাকেজ যাচাই হচ্ছে..."),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = ErpStrings.tr(
                lang,
                "Checking v${release.versionName} APK integrity before launching Android installer.",
                "ইনস্টল শুরু করার আগে v${release.versionName} APK ফাইলটি যাচাই করা হচ্ছে।"
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        CircularProgressIndicator(color = RoyalBlue, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun PermissionRequiredContent(
    lang: AppLanguage,
    release: AppReleaseInfo,
    onOpenSettings: () -> Unit,
    onLater: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(AmberWarning.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Security,
                    contentDescription = ErpStrings.tr(lang, "Install Permission Needed", "ইনস্টল অনুমতি প্রয়োজন"),
                    tint = AmberWarning,
                    modifier = Modifier.size(24.dp)
                )
            }
            Column {
                Text(
                    text = ErpStrings.tr(lang, "Allow App Updates", "আপডেট অনুমতি দিন"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "v${release.versionName} ${ErpStrings.tr(lang, "downloaded", "ডাউনলোড সম্পন্ন")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EmeraldSuccess
                )
            }
        }

        Text(
            text = ErpStrings.tr(
                lang,
                "Android requires one-time permission to install updates directly from eBusinessAPP. Tap below, turn on 'Allow from this source', then return to finish installing automatically.",
                "সরাসরি আপডেট ইনস্টল করতে অ্যান্ড্রয়েডে একবার 'Allow from this source' চালু করতে হবে। নিচের বাটনে ট্যাপ করে অনুমতি দিন, ফিরে এলেই ইনস্টল শুরু হবে।"
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onLater,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("update_dialog_permission_later_button")
            ) {
                Text(ErpStrings.tr(lang, "Later", "পরে"))
            }
            Button(
                onClick = onOpenSettings,
                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1.4f)
                    .height(48.dp)
                    .testTag("update_dialog_allow_permission_button")
            ) {
                Text(
                    text = ErpStrings.tr(lang, "Open Settings", "সেটিংস খুলুন"),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun ReadyToInstallContent(
    lang: AppLanguage,
    release: AppReleaseInfo,
    downloadedVersionName: String,
    downloadedVersionCode: Long,
    onInstall: () -> Unit,
    onLater: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(EmeraldSuccess.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = ErpStrings.tr(lang, "Ready to Install", "ইনস্টলের জন্য প্রস্তুত"),
                    tint = EmeraldSuccess,
                    modifier = Modifier.size(26.dp)
                )
            }
            Column {
                Text(
                    text = ErpStrings.tr(lang, "Ready to Install", "ইনস্টলের জন্য প্রস্তুত"),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "v$downloadedVersionName (Build $downloadedVersionCode) • ${release.apkName}",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = MonoFontFamily,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Text(
            text = ErpStrings.tr(
                lang,
                "The APK is verified and compatible for in-place upgrade. Tap 'Install Now' and confirm Android's Update prompt to replace the running app.",
                "APK যাচাই সম্পন্ন এবং সরাসরি আপগ্রেডের জন্য উপযোগী। 'ইনস্টল করুন' বাটনে ট্যাপ করে অ্যান্ড্রয়েডের Update নিশ্চিত করুন।"
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onLater,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("update_dialog_install_later_button")
            ) {
                Text(ErpStrings.tr(lang, "Later", "পরে"))
            }
            Button(
                onClick = onInstall,
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1.35f)
                    .height(48.dp)
                    .testTag("update_dialog_install_now_button")
            ) {
                Icon(Icons.Filled.InstallMobile, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    text = ErpStrings.tr(lang, "Install Now", "ইনস্টল করুন"),
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun InstallingContent(
    lang: AppLanguage,
    versionName: String,
    versionCode: Long
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(RoyalBlue.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.InstallMobile,
                contentDescription = ErpStrings.tr(lang, "Installing Update", "আপডেট ইনস্টল হচ্ছে"),
                tint = RoyalBlue,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = ErpStrings.tr(lang, "Installing Update…", "আপডেট ইনস্টল হচ্ছে…"),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = ErpStrings.tr(
                lang,
                "Preparing v$versionName (Build $versionCode). Tap 'Update' on Android's system dialog—the app will restart automatically once installed.",
                "v$versionName (Build $versionCode) প্রস্তুত হচ্ছে। অ্যান্ড্রয়েডের সিস্টেম ডায়ালগে 'Update' ট্যাপ করুন—ইনস্টল শেষ হলে অ্যাপ নতুন ভার্সনে চালু হবে।"
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        CircularProgressIndicator(color = RoyalBlue, strokeWidth = 3.dp, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun UpdateErrorContent(
    lang: AppLanguage,
    state: UpdateUiState.Error,
    onRetry: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(CrimsonAlert.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.ErrorOutline,
                    contentDescription = ErpStrings.tr(lang, "Update Error", "আপডেট ত্রুটি"),
                    tint = CrimsonAlert,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text(
                text = ErpStrings.tr(lang, "Update Failed", "আপডেট ব্যর্থ হয়েছে"),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = CrimsonAlert
            )
        }

        Text(
            text = state.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onClose,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("update_dialog_close_button")
            ) {
                Text(ErpStrings.tr(lang, "Close", "বন্ধ করুন"))
            }
            if (state.retryable) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("update_dialog_retry_button")
                ) {
                    Text(ErpStrings.tr(lang, "Retry", "আবার চেষ্টা"), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
