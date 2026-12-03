/*
 * SPDX-FileCopyrightText: 2021 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.data.installer.base

import android.content.Context
import android.content.pm.PackageInstaller
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.kangrio.extensions.TAG
import com.kangrio.gstore.AuroraApp
import com.kangrio.gstore.BuildConfig
import com.kangrio.gstore.R
import com.kangrio.gstore.data.event.InstallerEvent
import com.kangrio.gstore.data.room.download.Download
import com.kangrio.gstore.util.NotificationUtil
import com.kangrio.gstore.util.PathUtil
import com.kangrio.gstore.util.Preferences
import com.kangrio.gstore.util.Preferences.PREFERENCE_AUTO_DELETE
import java.io.File
import java.util.concurrent.ConcurrentHashMap

abstract class InstallerBase(private val context: Context) : IInstaller {

    companion object {
        private val localFilesOverrides = ConcurrentHashMap<String, List<File>>()

        private fun localKey(packageName: String, versionCode: Long): String =
            "$packageName:$versionCode"

        fun registerLocalFiles(packageName: String, versionCode: Long, files: List<File>) {
            localFilesOverrides[localKey(packageName, versionCode)] = files
        }

        fun clearLocalFiles(packageName: String, versionCode: Long) {
            localFilesOverrides.remove(localKey(packageName, versionCode))
        }

        fun notifyInstallation(context: Context, displayName: String, packageName: String) {
            NotificationUtil.notifyInstalled(context, displayName, packageName)
        }

        fun getErrorString(context: Context, status: Int): String = when (status) {
            PackageInstaller.STATUS_FAILURE_ABORTED -> context.getString(
                R.string.installer_status_aborted
            )

            PackageInstaller.STATUS_FAILURE_BLOCKED -> context.getString(
                R.string.installer_status_failure_blocked
            )

            PackageInstaller.STATUS_FAILURE_CONFLICT -> context.getString(
                R.string.installer_status_failure_conflict
            )

            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> context.getString(
                R.string.installer_status_failure_incompatible
            )

            PackageInstaller.STATUS_FAILURE_INVALID -> context.getString(
                R.string.installer_status_failure_invalid
            )

            PackageInstaller.STATUS_FAILURE_STORAGE -> context.getString(
                R.string.installer_status_failure_storage
            )

            else -> context.getString(R.string.installer_status_failure)
        }
    }

    var download: Download? = null
        private set

    override fun install(download: Download) {
        this.download = download
    }

    override fun clearQueue() {
        AuroraApp.enqueuedInstalls.clear()
    }

    override fun isAlreadyQueued(packageName: String): Boolean =
        AuroraApp.enqueuedInstalls.contains(packageName)

    override fun removeFromInstallQueue(packageName: String) {
        AuroraApp.enqueuedInstalls.remove(packageName)
    }

    fun onInstallationSuccess() {
        download?.let {
            notifyInstallation(context, it.displayName, it.packageName)
            if (Preferences.getBoolean(context, PREFERENCE_AUTO_DELETE)) {
                PathUtil.getAppDownloadDir(context, it.packageName, it.versionCode)
                    .deleteRecursively()
            }
        }
    }

    open fun postError(packageName: String, error: String?, extra: String?) {
        Log.e(TAG, "Installer Error :$error")
        AuroraApp.events.send(
            InstallerEvent.Failed(
                packageName = packageName,
                error = error,
                extra = extra
            )
        )
    }

    fun getFiles(
        packageName: String,
        versionCode: Long,
        sharedLibPackageName: String = ""
    ): List<File> {
        if (sharedLibPackageName.isBlank()) {
            localFilesOverrides[localKey(packageName, versionCode)]
                ?.takeIf { it.isNotEmpty() }
                ?.let { return it }
        }
        val downloadDir = if (sharedLibPackageName.isNotBlank()) {
            PathUtil.getLibDownloadDir(context, packageName, versionCode, sharedLibPackageName)
        } else {
            PathUtil.getAppDownloadDir(context, packageName, versionCode)
        }
        return downloadDir.listFiles()?.filter { it.path.endsWith(".apk") }.orEmpty()
    }

    fun getUri(file: File): Uri = FileProvider.getUriForFile(
        context,
        "${BuildConfig.APPLICATION_ID}.fileProvider",
        file
    )
}
