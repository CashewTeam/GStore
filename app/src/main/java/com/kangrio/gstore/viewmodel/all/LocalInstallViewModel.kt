/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.viewmodel.all

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kangrio.extensions.TAG
import com.kangrio.extensions.toast
import com.kangrio.gstore.AuroraApp
import com.kangrio.gstore.R
import com.kangrio.gstore.data.event.InstallerEvent
import com.kangrio.gstore.data.installer.AppInstaller
import com.kangrio.gstore.data.installer.base.InstallerBase
import com.kangrio.gstore.data.installer.local.LocalInstallUiState
import com.kangrio.gstore.data.installer.local.LocalPackageParser
import com.kangrio.gstore.data.installer.local.ParsedLocalPackage
import com.kangrio.gstore.data.model.DownloadStatus
import com.kangrio.gstore.data.room.download.Download
import com.kangrio.gstore.patch.util.Patcher
import com.kangrio.gstore.util.PathUtil
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.util.Date
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@HiltViewModel
class LocalInstallViewModel @Inject constructor(
    private val appInstaller: AppInstaller,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow<LocalInstallUiState>(LocalInstallUiState.Idle)
    val uiState = _uiState.asStateFlow()

    private val patchMutex = Mutex()
    private var activePackageName: String? = null
    private var activeVersionCode: Long = 0L
    private var activeSessionDir: File? = null

    init {
        AuroraApp.events.installerEvent.onEach { event ->
            val targetPkg = activePackageName ?: return@onEach
            if (event.packageName != targetPkg) return@onEach

            when (event) {
                is InstallerEvent.Installed -> {
                    cleanupActiveSession()
                    _uiState.value = LocalInstallUiState.Idle
                    context.toast(R.string.local_install_success)
                }

                is InstallerEvent.Failed -> {
                    cleanupActiveSession()
                    if (event.cancelled) {
                        _uiState.value = LocalInstallUiState.Idle
                    } else {
                        _uiState.value = LocalInstallUiState.Error(
                            title = context.getString(R.string.local_install_failed_title),
                            message = event.error?.takeIf { it.isNotBlank() }
                                ?: context.getString(R.string.installer_status_failure),
                            detail = event.extra
                        )
                    }
                }

                else -> Unit
            }
        }.launchIn(viewModelScope)
    }

    fun parseUri(uri: Uri) {
        cleanupPreviewSession(_uiState.value)
        _uiState.value = LocalInstallUiState.Parsing(uri.lastPathSegment ?: "")

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { LocalPackageParser.parse(context, uri) }
            }
            result.onSuccess { pkg ->
                val defaultAutoPatch = !pkg.isSelfPackage && !pkg.isAlreadyPatched
                _uiState.value = LocalInstallUiState.Preview(
                    pkg = pkg,
                    autoPatchEnabled = defaultAutoPatch
                )
            }.onFailure { error ->
                Log.e(TAG, "Failed to parse local package", error)
                _uiState.value = LocalInstallUiState.Error(
                    title = context.getString(R.string.local_install_parse_failed_title),
                    message = error.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.local_install_error_invalid_archive),
                    detail = error.stackTraceToString()
                )
            }
        }
    }

    fun toggleSplit(fileName: String) {
        val current = _uiState.value as? LocalInstallUiState.Preview ?: return
        val updatedSplits = current.pkg.splits.map { split ->
            if (split.fileName == fileName && !split.isBase) {
                split.copy(selected = !split.selected)
            } else {
                split
            }
        }
        val newTotalSize = updatedSplits.filter { it.selected }.sumOf { it.size } +
            current.pkg.obbFiles.sumOf { it.size }
        _uiState.value = current.copy(
            pkg = current.pkg.copy(splits = updatedSplits, totalSize = newTotalSize)
        )
    }

    fun setAutoPatch(enabled: Boolean) {
        val current = _uiState.value as? LocalInstallUiState.Preview ?: return
        if (current.pkg.isSelfPackage) return
        _uiState.value = current.copy(autoPatchEnabled = enabled)
    }

    fun dismiss() {
        val current = _uiState.value
        if (current is LocalInstallUiState.Patching || current is LocalInstallUiState.Parsing) {
            return
        }
        cleanupPreviewSession(current)
        _uiState.value = LocalInstallUiState.Idle
    }

    fun retryWithoutPatch() {
        val current = _uiState.value as? LocalInstallUiState.Error ?: return
        val pkg = current.retryPkg
        if (pkg != null && pkg.sessionDir.exists()) {
            _uiState.value = LocalInstallUiState.Preview(
                pkg = pkg,
                autoPatchEnabled = false
            )
        } else {
            _uiState.value = LocalInstallUiState.Idle
        }
    }

    fun startInstall() {
        val current = _uiState.value as? LocalInstallUiState.Preview ?: return
        val pkg = current.pkg
        val autoPatch = current.autoPatchEnabled && !pkg.isSelfPackage
        val selectedSplits = pkg.splits.filter { it.selected }
        if (selectedSplits.isEmpty()) {
            context.toast(R.string.local_install_error_no_apks)
            return
        }

        viewModelScope.launch {
            val apksDir = File(pkg.sessionDir, "apks")
            val stagedApks = withContext(Dispatchers.IO) {
                apksDir.deleteRecursively()
                apksDir.mkdirs()
                selectedSplits.map { split ->
                    val dest = File(apksDir, split.fileName)
                    split.file.copyTo(dest, overwrite = true)
                    dest
                }
            }

            if (autoPatch) {
                if (Patcher.progressState.isRunning || patchMutex.isLocked) {
                    _uiState.value = LocalInstallUiState.Error(
                        title = context.getString(R.string.local_install_patch_failed_title),
                        message = context.getString(R.string.local_install_error_patcher_busy),
                        retryPkg = pkg
                    )
                    return@launch
                }

                val patchError = patchMutex.withLock {
                    _uiState.value = LocalInstallUiState.Patching(pkg)
                    try {
                        withContext(Dispatchers.IO) {
                            runCatching {
                                Patcher(
                                    context = context,
                                    packageName = pkg.packageName,
                                    apkFiles = stagedApks,
                                    versionCode = pkg.versionCode
                                ).startWithReplace()
                            }.exceptionOrNull()
                        }
                    } finally {
                        Patcher.progressState.dismiss()
                    }
                }

                if (patchError != null) {
                    Log.e(TAG, "Local package patching failed for ${pkg.packageName}", patchError)
                    _uiState.value = LocalInstallUiState.Error(
                        title = context.getString(R.string.local_install_patch_failed_title),
                        message = patchError.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: context.getString(R.string.local_install_patch_failed_message),
                        detail = patchError.stackTraceToString(),
                        retryPkg = pkg
                    )
                    return@launch
                }
            }

            if (pkg.obbFiles.isNotEmpty()) {
                val obbError = withContext(Dispatchers.IO) {
                    runCatching {
                        val obbDir = PathUtil.getObbDownloadDir(pkg.packageName)
                        obbDir.mkdirs()
                        pkg.obbFiles.forEach { obb ->
                            obb.tempFile.copyTo(File(obbDir, obb.fileName), overwrite = true)
                        }
                    }.exceptionOrNull()
                }
                if (obbError != null) {
                    Log.e(TAG, "Failed to copy OBB files for ${pkg.packageName}", obbError)
                    _uiState.value = LocalInstallUiState.Error(
                        title = context.getString(R.string.local_install_failed_title),
                        message = obbError.localizedMessage?.takeIf { it.isNotBlank() }
                            ?: context.getString(R.string.installer_status_failure_storage),
                        detail = obbError.stackTraceToString(),
                        retryPkg = pkg
                    )
                    return@launch
                }
            }

            val finalApks = withContext(Dispatchers.IO) {
                apksDir.listFiles()
                    ?.filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
                    ?.sortedBy { it.name }
                    .orEmpty()
            }

            if (finalApks.isEmpty()) {
                _uiState.value = LocalInstallUiState.Error(
                    title = context.getString(R.string.local_install_failed_title),
                    message = context.getString(R.string.local_install_error_no_apks),
                    retryPkg = pkg
                )
                return@launch
            }

            val download = Download(
                packageName = pkg.packageName,
                versionCode = pkg.versionCode,
                offerType = 0,
                isInstalled = pkg.installedVersionCode > 0L,
                displayName = pkg.displayName,
                iconURL = "",
                size = finalApks.sumOf { it.length() },
                id = 0,
                status = DownloadStatus.COMPLETED,
                progress = 100,
                speed = 0L,
                timeRemaining = 0L,
                totalFiles = finalApks.size,
                downloadedFiles = finalApks.size,
                fileList = emptyList(),
                sharedLibs = emptyList(),
                downloadedAt = Date().time
            )

            activePackageName = pkg.packageName
            activeVersionCode = pkg.versionCode
            activeSessionDir = pkg.sessionDir
            _uiState.value = LocalInstallUiState.Installing(pkg)

            runCatching {
                appInstaller.installLocal(download, finalApks)
            }.onFailure { error ->
                Log.e(TAG, "Failed to start local install for ${pkg.packageName}", error)
                cleanupActiveSession()
                _uiState.value = LocalInstallUiState.Error(
                    title = context.getString(R.string.local_install_failed_title),
                    message = error.localizedMessage?.takeIf { it.isNotBlank() }
                        ?: context.getString(R.string.installer_status_failure),
                    detail = error.stackTraceToString()
                )
            }
        }
    }

    private fun cleanupActiveSession() {
        val pkg = activePackageName
        val vc = activeVersionCode
        if (pkg != null) {
            InstallerBase.clearLocalFiles(pkg, vc)
        }
        val dir = activeSessionDir
        activePackageName = null
        activeVersionCode = 0L
        activeSessionDir = null
        if (dir != null) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching { dir.deleteRecursively() }
            }
        }
    }

    private fun cleanupPreviewSession(state: LocalInstallUiState) {
        val dir = when (state) {
            is LocalInstallUiState.Preview -> state.pkg.sessionDir
            is LocalInstallUiState.Error -> state.retryPkg?.sessionDir
            else -> null
        } ?: return
        if (dir == activeSessionDir) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { dir.deleteRecursively() }
        }
    }

    override fun onCleared() {
        cleanupPreviewSession(_uiState.value)
        cleanupActiveSession()
    }
}
