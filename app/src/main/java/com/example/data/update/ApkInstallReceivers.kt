package com.example.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import java.io.File

sealed interface ApkInstallEvent {
    data object ConfirmationLaunched : ApkInstallEvent
    data object Succeeded : ApkInstallEvent
    data object CancelledByUser : ApkInstallEvent
    data class Failed(val reason: String) : ApkInstallEvent
}

object ApkInstallEventBus {
    private val _events = MutableSharedFlow<ApkInstallEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ApkInstallEvent> = _events.asSharedFlow()

    fun emit(event: ApkInstallEvent) {
        _events.tryEmit(event)
    }
}

/**
 * Receives Android PackageInstaller session callbacks for in-place APK updates.
 * Handles STATUS_PENDING_USER_ACTION (launches system confirmation sheet) and surfaces
 * exact system install errors instead of failing silently.
 */
class ApkInstallResultReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_INSTALL_RESULT = "com.example.action.APK_INSTALL_RESULT"
    }

    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val rawMessage = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching {
                        context.startActivity(confirmIntent)
                        ApkInstallEventBus.emit(ApkInstallEvent.ConfirmationLaunched)
                    }.onFailure { err ->
                        ApkInstallEventBus.emit(
                            ApkInstallEvent.Failed(
                                err.message ?: "Unable to launch Android update confirmation."
                            )
                        )
                    }
                } else {
                    ApkInstallEventBus.emit(
                        ApkInstallEvent.Failed("Android installer confirmation intent was missing.")
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                cleanupUpdateCache(context)
                ApkInstallEventBus.emit(ApkInstallEvent.Succeeded)
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                ApkInstallEventBus.emit(ApkInstallEvent.CancelledByUser)
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                ApkInstallEventBus.emit(
                    ApkInstallEvent.Failed(
                        "Package conflict: the update APK is signed with a different keystore than the installed app, so Android cannot update in place. (${rawMessage.ifBlank { "INSTALL_FAILED_UPDATE_INCOMPATIBLE" }})"
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                ApkInstallEventBus.emit(
                    ApkInstallEvent.Failed(
                        "Update APK is incompatible with this device or has a lower versionCode than the installed app. (${rawMessage.ifBlank { "INSTALL_FAILED_VERSION_DOWNGRADE" }})"
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                ApkInstallEventBus.emit(
                    ApkInstallEvent.Failed("Not enough free storage space to install the update.")
                )
            }

            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                ApkInstallEventBus.emit(
                    ApkInstallEvent.Failed("Installation was blocked by Android security settings or Play Protect.")
                )
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                ApkInstallEventBus.emit(
                    ApkInstallEvent.Failed("The downloaded APK package is invalid or corrupted. Please retry.")
                )
            }

            else -> {
                ApkInstallEventBus.emit(
                    ApkInstallEvent.Failed(
                        rawMessage.ifBlank { "Android package installation failed (status $status)." }
                    )
                )
            }
        }
    }

    private fun cleanupUpdateCache(context: Context) {
        val dir = File(context.cacheDir, "updates")
        if (dir.exists() && dir.isDirectory) {
            dir.listFiles()?.forEach { if (it.isFile) it.delete() }
        }
    }
}

/**
 * Cleans up cached update APK files immediately after Android replaces this app with a newer version.
 */
class ApkUpdateCleanupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val dir = File(context.cacheDir, "updates")
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles()?.forEach { if (it.isFile) it.delete() }
            }
        }
    }
}
