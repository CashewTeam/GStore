/*
 * SPDX-FileCopyrightText: 2025 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.viewmodel.onboarding

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.aurora.gplayapi.model.AppFile
import com.kangrio.Constants.PACKAGE_NAME_GMS
import com.kangrio.Constants.PACKAGE_NAME_PLAY_STORE
import com.kangrio.extensions.TAG
import com.kangrio.extensions.toast
import com.kangrio.gstore.AuroraApp
import com.kangrio.gstore.R
import com.kangrio.gstore.data.event.InstallerEvent
import com.kangrio.gstore.data.helper.DownloadHelper
import com.kangrio.gstore.data.model.DownloadStatus
import com.kangrio.gstore.data.model.ExternalItem
import com.kangrio.gstore.data.model.InstallStatus
import com.kangrio.gstore.data.model.NetworkStatus
import com.kangrio.gstore.data.providers.NetworkProvider
import com.kangrio.gstore.data.room.download.Download
import com.kangrio.gstore.data.room.suite.ExternalApk
import com.kangrio.gstore.patch.apps.update.MicroGUpdate
import com.kangrio.gstore.util.PackageUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

data class MicroGUIState(
    val items: List<ExternalItem> = emptyList(),
    val isOnline: Boolean = true
) {
    val isInstalled: Boolean
        get() = items.isNotEmpty() && items.all { it.status == InstallStatus.INSTALLED }
    val isInProgress: Boolean
        get() = items.any {
            it.status == InstallStatus.DOWNLOADING || it.status == InstallStatus.INSTALLING
        }
    val hasFailed: Boolean
        get() = !isInstalled && items.any { it.status == InstallStatus.FAILED }
}

@HiltViewModel
class MicroGViewModel @Inject constructor(
    @ApplicationContext
    private val context: Context,
    private val downloadHelper: DownloadHelper,
    networkProvider: NetworkProvider,
    private val okHttpClient: OkHttpClient
) : ViewModel() {

    companion object {
        private const val BASE_URL =
            "https://github.com/GStore0/GmsCore/releases/download"
        private const val MICROG_VERSION = "v0.3.18.1.252432"
        private const val GMS_VERSION_CODE = 252432038
        private const val COMPANION_VERSION_CODE = 84022638

        private const val MICROG_DOWNLOAD_URL =
            "$BASE_URL/$MICROG_VERSION/$PACKAGE_NAME_GMS-$GMS_VERSION_CODE.apk"
        private const val FAKE_STORE_DOWNLOAD_URL =
            "$BASE_URL/$MICROG_VERSION/$PACKAGE_NAME_PLAY_STORE-$COMPANION_VERSION_CODE.apk"

        private const val ICON_BASE_URL = "https://raw.githubusercontent.com/GStore0/GmsCore"
        private const val ICON_FILE_PATH = "src/main/res/mipmap-xxxhdpi/ic_app.png"
    }

    var uiState: MicroGUIState by mutableStateOf(MicroGUIState())
        private set

    private val microGServiceApk = ExternalApk(
        packageName = PACKAGE_NAME_GMS,
        versionCode = GMS_VERSION_CODE.toLong(),
        versionName = MICROG_VERSION,
        displayName = "microG Services",
        iconURL = "$ICON_BASE_URL/refs/heads/master/play-services-core/$ICON_FILE_PATH",
        developerName = "microG Team",
        fileList = listOf(
            AppFile(
                url = MICROG_DOWNLOAD_URL,
                name = "$PACKAGE_NAME_GMS-$GMS_VERSION_CODE.apk",
                size = 108280108,
                sha256 = "95b6a7a8cce9623dcd13d7184b090c630e3df14777174d833f19b245e3a4606a"
            )
        )
    )

    private val microGCompanionApk = ExternalApk(
        packageName = PACKAGE_NAME_PLAY_STORE,
        versionCode = COMPANION_VERSION_CODE.toLong(),
        versionName = MICROG_VERSION,
        displayName = "microG Companion",
        iconURL = "$ICON_BASE_URL/refs/heads/master/vending-app/$ICON_FILE_PATH",
        developerName = "microG Team",
        fileList = listOf(
            AppFile(
                url = FAKE_STORE_DOWNLOAD_URL,
                name = "$PACKAGE_NAME_PLAY_STORE-$COMPANION_VERSION_CODE.apk",
                size = 4212482,
                sha256 = "03327e92a00c820625f4977baabaa29b5df59571aa95c132314a237ec7d8a73b"
            )
        )
    )

    private val bundleFlow = MutableStateFlow(listOf(microGServiceApk, microGCompanionApk))
    private var bundle: List<ExternalApk>
        get() = bundleFlow.value
        set(value) {
            bundleFlow.value = value
        }

    init {
        AuroraApp.events.installerEvent.onEach { event ->
            when (event) {
                is InstallerEvent.Installed -> refresh()
                is InstallerEvent.Uninstalled -> handleUninstall(event.packageName)
                else -> {}
            }
        }.launchIn(AuroraApp.scope)

        viewModelScope.launch {
            bundle.forEach { apk ->
                val download = downloadHelper.getDownload(apk.packageName)
                if (download?.status == DownloadStatus.COMPLETED && !isBundleApkInstalled(apk)) {
                    downloadHelper.removeDownload(apk.packageName)
                }
            }

            combine(
                downloadHelper.downloadsList,
                networkProvider.status.onStart { emit(NetworkStatus.AVAILABLE) },
                bundleFlow
            ) { downloads, network, currentBundle ->
                val byPackage = downloads.associateBy { it.packageName }
                MicroGUIState(
                    items = currentBundle.map { apk ->
                        buildItem(apk, byPackage[apk.packageName])
                    },
                    isOnline = network == NetworkStatus.AVAILABLE
                )
            }.onEach { uiState = it }.launchIn(viewModelScope)
        }
    }

    fun downloadMicroG() {
        viewModelScope.launch(Dispatchers.IO) {
            val latestBundle = runCatching {
                MicroGUpdate.getLatestVersionBundle(okHttpClient)
            }.getOrNull()

            if (!latestBundle.isNullOrEmpty()) {
                bundle = latestBundle
            } else {
                Log.w(TAG, "Falling back to built-in microG bundle")
                context.toast(R.string.microg_fetch_latest_fallback)
            }

            bundle.forEach { apk ->
                runCatching { enqueueIfNeeded(apk) }.onFailure { error ->
                    Log.e(TAG, "Failed to enqueue ${apk.packageName}", error)
                }
            }
        }
    }

    fun retryDownload() {
        viewModelScope.launch(Dispatchers.IO) {
            bundle.forEach { apk ->
                downloadHelper.getDownload(apk.packageName)?.takeIf { it.isFinished }?.let {
                    downloadHelper.clearDownload(apk.packageName, apk.versionCode)
                }
                enqueueIfNeeded(apk)
            }
        }
    }

    private suspend fun enqueueIfNeeded(apk: ExternalApk) {
        if (isBundleApkInstalled(apk)) {
            AuroraApp.events.send(InstallerEvent.Installed(apk.packageName))
        } else {
            downloadHelper.enqueueStandalone(apk)
        }
    }

    // Validate against the microG-specific signature/version checks rather than mere package
    // presence — a stock Play Store or older Companion would otherwise be reported as installed.
    private fun isBundleApkInstalled(apk: ExternalApk): Boolean = when (apk.packageName) {
        PACKAGE_NAME_GMS -> PackageUtil.hasSupportedMicroGVariant(context)
        PACKAGE_NAME_PLAY_STORE -> PackageUtil.hasMicroGCompanion(context)
        else -> apk.isInstalled(context)
    }

    private fun handleUninstall(packageName: String) {
        val apk = bundle.find { it.packageName == packageName } ?: return
        viewModelScope.launch {
            downloadHelper.removeDownload(packageName)
            uiState = uiState.copy(
                items = uiState.items.map { item ->
                    if (item.packageName == apk.packageName) {
                        item.copy(status = InstallStatus.PENDING, progress = 0)
                    } else {
                        item
                    }
                }
            )
        }
    }

    private fun refresh() {
        uiState = uiState.copy(
            items = uiState.items.map { item ->
                val apk = bundle.find { it.packageName == item.packageName }
                if (item.status != InstallStatus.INSTALLED &&
                    apk != null &&
                    isBundleApkInstalled(apk)
                ) {
                    item.copy(status = InstallStatus.INSTALLED)
                } else {
                    item
                }
            }
        )
    }

    private fun buildItem(apk: ExternalApk, download: Download?): ExternalItem {
        val state = when {
            isBundleApkInstalled(apk) -> InstallStatus.INSTALLED
            download == null -> InstallStatus.PENDING
            download.status == DownloadStatus.FAILED -> InstallStatus.FAILED
            download.status == DownloadStatus.CANCELLED -> InstallStatus.PENDING
            download.status == DownloadStatus.INSTALLED -> InstallStatus.INSTALLED
            download.status == DownloadStatus.COMPLETED ||
                download.status == DownloadStatus.INSTALLING -> InstallStatus.INSTALLING
            else -> InstallStatus.DOWNLOADING
        }

        return ExternalItem(
            packageName = apk.packageName,
            displayName = apk.displayName,
            iconURL = apk.iconURL,
            size = apk.fileList.sumOf { it.size },
            status = state,
            progress = download?.progress ?: 0,
            speed = download?.speed ?: 0L,
            timeRemaining = download?.timeRemaining ?: -1L
        )
    }
}
