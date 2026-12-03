/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.data.installer.local

import android.graphics.Bitmap
import java.io.File

enum class LocalPackageFormat(val label: String) {
    APK("APK"),
    XAPK("XAPK"),
    APKS("APKS"),
    APKM("APKM")
}

data class SplitApkEntry(
    val file: File,
    val fileName: String,
    val splitName: String?,
    val size: Long,
    val isBase: Boolean,
    val selected: Boolean,
    val detail: String? = null
)

data class ObbEntry(
    val tempFile: File,
    val fileName: String,
    val targetRelativePath: String,
    val size: Long
)

data class ParsedLocalPackage(
    val sessionDir: File,
    val sourceFileName: String,
    val format: LocalPackageFormat,
    val packageName: String,
    val displayName: String,
    val versionName: String,
    val versionCode: Long,
    val iconBitmap: Bitmap?,
    val splits: List<SplitApkEntry>,
    val obbFiles: List<ObbEntry>,
    val totalSize: Long,
    val isAlreadyPatched: Boolean,
    val isSelfPackage: Boolean,
    val isMorpheSupported: Boolean,
    val installedVersionCode: Long,
    val installedVersionName: String,
    val isInstalledPatched: Boolean
) {
    val hasSignatureConflictRisk: Boolean
        get() = installedVersionCode > 0L && !isInstalledPatched
}

sealed interface LocalInstallUiState {
    data object Idle : LocalInstallUiState

    data class Parsing(val fileName: String) : LocalInstallUiState

    data class Preview(
        val pkg: ParsedLocalPackage,
        val autoPatchEnabled: Boolean
    ) : LocalInstallUiState

    data class Patching(val pkg: ParsedLocalPackage) : LocalInstallUiState

    data class Installing(val pkg: ParsedLocalPackage) : LocalInstallUiState

    data class Error(
        val title: String,
        val message: String,
        val detail: String? = null,
        val retryPkg: ParsedLocalPackage? = null
    ) : LocalInstallUiState
}
