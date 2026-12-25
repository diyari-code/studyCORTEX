package com.studycortex.pro.data.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build

/**
 * Receives commit status callbacks from Android's official [PackageInstaller.Session].
 * Handles API 26–35 confirmation prompts and maps every failure status to a clear message.
 */
class UpdateInstallerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_INSTALL_COMMIT) return

        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val rawMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty().trim()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        context.startActivity(confirmIntent)
                        AppUpdateManager.emitInstallerEvent(InstallerEvent.PendingPrompt)
                    } catch (_: Exception) {
                        // Strict OEM ROMs (MIUI / HyperOS / ColorOS) sometimes block background Activity launches
                        AppUpdateManager.emitInstallerEvent(InstallerEvent.NeedsUserConfirmation(confirmIntent))
                    }
                } else {
                    AppUpdateManager.emitInstallerEvent(
                        InstallerEvent.Failed(status, "Android did not return an installer confirmation dialog.")
                    )
                }
            }

            PackageInstaller.STATUS_SUCCESS -> {
                AppUpdateManager.emitInstallerEvent(InstallerEvent.Succeeded)
            }

            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                AppUpdateManager.emitInstallerEvent(InstallerEvent.Cancelled)
            }

            PackageInstaller.STATUS_FAILURE_BLOCKED -> {
                AppUpdateManager.emitInstallerEvent(
                    InstallerEvent.Failed(
                        status,
                        rawMsg.ifEmpty { "Installation was blocked by system security policy or Play Protect." }
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                AppUpdateManager.emitInstallerEvent(
                    InstallerEvent.Failed(
                        status,
                        rawMsg.ifEmpty { "Not enough free storage space to install this update." }
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                AppUpdateManager.emitInstallerEvent(
                    InstallerEvent.Failed(
                        status,
                        rawMsg.ifEmpty { "Package conflict or signing key mismatch with the installed version." }
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                AppUpdateManager.emitInstallerEvent(
                    InstallerEvent.Failed(
                        status,
                        rawMsg.ifEmpty { "This APK is not compatible with your Android version or device." }
                    )
                )
            }

            PackageInstaller.STATUS_FAILURE_INVALID -> {
                AppUpdateManager.emitInstallerEvent(
                    InstallerEvent.Failed(
                        status,
                        rawMsg.ifEmpty { "The update package file appears invalid or corrupted." }
                    )
                )
            }

            else -> {
                AppUpdateManager.emitInstallerEvent(
                    InstallerEvent.Failed(
                        status,
                        rawMsg.ifEmpty { "Installation failed (code $status)." }
                    )
                )
            }
        }
    }

    companion object {
        const val ACTION_INSTALL_COMMIT = "com.studycortex.pro.action.INSTALL_COMMIT"
    }
}
