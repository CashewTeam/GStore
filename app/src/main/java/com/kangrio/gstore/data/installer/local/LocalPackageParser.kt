/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.data.installer.local

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap
import com.kangrio.extensions.isTAndAbove
import com.kangrio.gstore.R
import com.kangrio.gstore.patch.ConstantsPatch
import com.kangrio.gstore.patch.apps.PackageUtilPatch
import com.kangrio.gstore.patch.morphe.MorpheApp
import com.kangrio.gstore.util.PackageUtil
import com.kangrio.gstore.util.PathUtil
import com.reandroid.apk.ApkModule
import com.reandroid.app.AndroidManifest
import java.io.File
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlin.math.abs
import org.json.JSONObject

object LocalPackageParser {

    internal data class SplitCandidate(
        val id: String,
        val splitName: String?,
        val fileName: String,
        val isBase: Boolean
    )

    private val ABI_ALIASES: List<Pair<String, Set<String>>> = listOf(
        "arm64-v8a" to setOf("arm64_v8a", "arm64-v8a", "arm64"),
        "armeabi-v7a" to setOf("armeabi_v7a", "armeabi-v7a", "armeabi"),
        "x86_64" to setOf("x86_64"),
        "x86" to setOf("x86")
    )

    private val DPI_BUCKETS: Map<String, Int> = mapOf(
        "ldpi" to 120,
        "mdpi" to 160,
        "tvdpi" to 213,
        "hdpi" to 240,
        "xhdpi" to 320,
        "xxhdpi" to 480,
        "xxxhdpi" to 640
    )

    private val NON_LANGUAGE_TOKENS: Set<String> = setOf(
        "base",
        "master",
        "config",
        "split",
        "nodpi",
        "anydpi",
        "tvdpi",
        "ldpi",
        "mdpi",
        "hdpi",
        "xhdpi",
        "xxhdpi",
        "xxxhdpi",
        "arm64",
        "armeabi",
        "v7a",
        "v8a",
        "x86",
        "x86_64"
    )

    private val ISO_LANGUAGES: Set<String> by lazy { Locale.getISOLanguages().toSet() }

    internal fun hasZipMagicBytes(header: ByteArray): Boolean {
        if (header.size < 4) return false
        val b0 = header[0].toInt() and 0xFF
        val b1 = header[1].toInt() and 0xFF
        val b2 = header[2].toInt() and 0xFF
        val b3 = header[3].toInt() and 0xFF
        return b0 == 0x50 && b1 == 0x4B && ((b2 == 0x03 && b3 == 0x04) || (b2 == 0x05 && b3 == 0x06))
    }

    internal fun resolveSafeEntryFile(targetDir: File, entryName: String): File {
        val cleanRelative = entryName.replace('\\', '/').trimStart('/')
        val resolved = File(targetDir, cleanRelative)
        val rootCanonical = targetDir.canonicalPath
        val targetCanonical = resolved.canonicalPath
        if (targetCanonical != rootCanonical &&
            !targetCanonical.startsWith(rootCanonical + File.separator)
        ) {
            throw SecurityException("Blocked Zip Slip entry: $entryName")
        }
        return resolved
    }

    internal fun detectFormat(
        fileName: String,
        entryNames: Collection<String>
    ): LocalPackageFormat? {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        when (ext) {
            "apk" -> return LocalPackageFormat.APK
            "xapk" -> return LocalPackageFormat.XAPK
            "apks" -> return LocalPackageFormat.APKS
            "apkm" -> return LocalPackageFormat.APKM
        }
        val normalized = entryNames.map { it.lowercase(Locale.ROOT) }
        return when {
            "manifest.json" in normalized -> LocalPackageFormat.XAPK
            "info.json" in normalized -> LocalPackageFormat.APKM
            normalized.count { it.endsWith(".apk") } > 0 -> LocalPackageFormat.APKS
            "androidmanifest.xml" in normalized -> LocalPackageFormat.APK
            else -> null
        }
    }

    internal fun selectDefaultSplits(
        splits: List<SplitCandidate>,
        supportedAbis: Array<String>,
        densityDpi: Int,
        localeLanguage: String
    ): Set<String> {
        if (splits.isEmpty()) return emptySet()

        val selected = mutableSetOf<String>()
        val abiSplits = mutableListOf<Pair<SplitCandidate, String>>()
        val dpiSplits = mutableListOf<Pair<SplitCandidate, Int>>()
        val langSplits = mutableListOf<Pair<SplitCandidate, String>>()

        for (candidate in splits) {
            if (candidate.isBase) {
                selected += candidate.id
                continue
            }

            val token = extractConfigToken(candidate)
            val matchedAbi = matchAbi(token)
            if (matchedAbi != null) {
                abiSplits += candidate to matchedAbi
                continue
            }

            val matchedDpi = matchDpi(token)
            if (matchedDpi != null) {
                dpiSplits += candidate to matchedDpi
                continue
            }

            val matchedLang = matchLanguage(token)
            if (matchedLang != null) {
                langSplits += candidate to matchedLang
                continue
            }

            // Feature splits or unrecognized auxiliary splits are enabled by default
            selected += candidate.id
        }

        if (abiSplits.isNotEmpty()) {
            val preferredAbi = supportedAbis.firstOrNull { deviceAbi ->
                abiSplits.any { (_, splitAbi) -> splitAbi.equals(deviceAbi, ignoreCase = true) }
            }
            if (preferredAbi != null) {
                abiSplits.filter { (_, splitAbi) ->
                    splitAbi.equals(preferredAbi, ignoreCase = true)
                }.forEach { (candidate, _) -> selected += candidate.id }
            }
        }

        if (dpiSplits.isNotEmpty()) {
            val bestDpi = dpiSplits.minByOrNull { (_, dpi) -> abs(dpi - densityDpi) }?.second
            if (bestDpi != null) {
                dpiSplits.filter { (_, dpi) -> dpi == bestDpi }
                    .forEach { (candidate, _) -> selected += candidate.id }
            }
        }

        if (langSplits.isNotEmpty()) {
            val targetLang = localeLanguage.lowercase(Locale.ROOT)
            val matched = langSplits.filter { (_, lang) -> lang == targetLang }
            if (matched.isNotEmpty()) {
                matched.forEach { (candidate, _) -> selected += candidate.id }
            } else {
                langSplits.filter { (_, lang) -> lang == "en" }
                    .forEach { (candidate, _) -> selected += candidate.id }
            }
        }

        return selected
    }

    private fun extractConfigToken(candidate: SplitCandidate): String {
        val raw = (candidate.splitName ?: candidate.fileName.removeSuffix(".apk"))
            .lowercase(Locale.ROOT)
        return raw.substringAfter("config.")
            .substringAfter("split_config.")
            .ifBlank { raw }
    }

    private fun matchAbi(token: String): String? = ABI_ALIASES.firstOrNull { (_, aliases) ->
        aliases.any { alias -> token == alias || token.endsWith(".$alias") }
    }?.first

    private fun matchDpi(token: String): Int? = DPI_BUCKETS[token]

    private fun matchLanguage(token: String): String? {
        if (token in NON_LANGUAGE_TOKENS) return null
        val langPart = token.substringBefore('_').substringBefore('-')
        return if (langPart in ISO_LANGUAGES) langPart else null
    }

    fun parse(context: Context, uri: Uri): ParsedLocalPackage {
        val fileName = queryDisplayName(context, uri)
        val sessionDir = PathUtil.createLocalInstallSessionDir(context)
        val sourceFile = File(sessionDir, "source.tmp")

        try {
            copyUriToFile(context, uri, sourceFile)
            val header = ByteArray(4)
            sourceFile.inputStream().use { input -> input.read(header) }

            val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            if (!hasZipMagicBytes(header)) {
                val msg = if (ext == "apkm") {
                    context.getString(R.string.local_install_error_encrypted_apkm)
                } else {
                    context.getString(R.string.local_install_error_invalid_archive)
                }
                throw IllegalArgumentException(msg)
            }

            val rawApksDir = File(sessionDir, "raw_apks").apply { mkdirs() }
            val metaDir = File(sessionDir, "meta").apply { mkdirs() }
            val obbDir = File(sessionDir, "obb").apply { mkdirs() }

            val extractedApks = mutableListOf<File>()
            val extractedObbs = mutableListOf<ObbEntry>()
            var format: LocalPackageFormat

            ZipFile(sourceFile).use { zip ->
                val entries = zip.entries().toList().filterNot { it.isDirectory }
                val entryNames = entries.map { it.name }
                format = detectFormat(fileName, entryNames)
                    ?: throw IllegalArgumentException(
                        context.getString(R.string.local_install_error_unsupported_format)
                    )

                val isSingleApk = "AndroidManifest.xml" in entryNames &&
                    entryNames.none { it.endsWith(".apk", ignoreCase = true) }

                if (isSingleApk) {
                    format = LocalPackageFormat.APK
                    val targetApk = File(rawApksDir, "base.apk")
                    sourceFile.copyTo(targetApk, overwrite = true)
                    extractedApks += targetApk
                } else {
                    val usedNames = mutableSetOf<String>()
                    entries.forEachIndexed { index, entry ->
                        val lower = entry.name.lowercase(Locale.ROOT)
                        when {
                            lower.endsWith(".apk") -> {
                                val baseName = sanitizeEntryBaseName(entry.name)
                                val uniqueName = if (usedNames.add(baseName)) {
                                    baseName
                                } else {
                                    val prefixName = "${index}_$baseName"
                                    usedNames.add(prefixName)
                                    prefixName
                                }
                                val outFile = resolveSafeEntryFile(rawApksDir, uniqueName)
                                extractEntry(zip, entry, outFile)
                                extractedApks += outFile
                            }

                            lower == "manifest.json" ||
                                lower == "info.json" ||
                                lower == "icon.png" -> {
                                val outFile = resolveSafeEntryFile(metaDir, File(entry.name).name)
                                extractEntry(zip, entry, outFile)
                            }

                            lower.endsWith(".obb") -> {
                                val obbName = sanitizeEntryBaseName(entry.name)
                                val outFile = resolveSafeEntryFile(obbDir, obbName)
                                extractEntry(zip, entry, outFile)
                                extractedObbs += ObbEntry(
                                    tempFile = outFile,
                                    fileName = obbName,
                                    targetRelativePath = entry.name,
                                    size = outFile.length()
                                )
                            }
                        }
                    }
                }
            }

            sourceFile.delete()

            if (extractedApks.isEmpty()) {
                throw IllegalArgumentException(
                    context.getString(R.string.local_install_error_no_apks)
                )
            }

            val manifestJson = File(metaDir, "manifest.json")
                .takeIf { it.isFile }
                ?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }
            val infoJson = File(metaDir, "info.json")
                .takeIf { it.isFile }
                ?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }

            val inspectedApks = extractedApks.map { file -> inspectApkFile(file) }
            val baseApk = inspectedApks.firstOrNull { it.isBase } ?: inspectedApks.first()

            val archivePackageInfo = readArchivePackageInfo(context, baseApk.file)
            val packageName = archivePackageInfo?.packageName
                ?: baseApk.packageName
                ?: manifestJson?.optString("package_name")?.takeIf { it.isNotBlank() }
                ?: infoJson?.optString("pname")?.takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException(
                    context.getString(R.string.local_install_error_no_package_info)
                )

            val versionCode = archivePackageInfo?.let { PackageInfoCompat.getLongVersionCode(it) }
                ?: baseApk.versionCode
                ?: manifestJson?.optString("version_code")?.toLongOrNull()
                ?: 0L

            val versionName = archivePackageInfo?.versionName
                ?: baseApk.versionName
                ?: manifestJson?.optString("version_name")?.takeIf { it.isNotBlank() }
                ?: infoJson?.optString("release_version")?.takeIf { it.isNotBlank() }
                ?: ""

            val displayName = archivePackageInfo?.applicationInfo
                ?.loadLabel(context.packageManager)
                ?.toString()
                ?.takeIf { it.isNotBlank() }
                ?: manifestJson?.optString("name")?.takeIf { it.isNotBlank() }
                ?: infoJson?.optString("app_name")?.takeIf { it.isNotBlank() }
                ?: packageName

            val iconBitmap = decodeIcon(context, metaDir, archivePackageInfo)

            val candidates = inspectedApks.map { info ->
                SplitCandidate(
                    id = info.file.name,
                    splitName = info.splitName,
                    fileName = info.file.name,
                    isBase = info.file == baseApk.file
                )
            }
            val selectedIds = selectDefaultSplits(
                splits = candidates,
                supportedAbis = Build.SUPPORTED_ABIS,
                densityDpi = context.resources.displayMetrics.densityDpi,
                localeLanguage = Locale.getDefault().language
            )

            val splitEntries = inspectedApks.map { info ->
                val isBase = info.file == baseApk.file
                SplitApkEntry(
                    file = info.file,
                    fileName = info.file.name,
                    splitName = info.splitName,
                    size = info.file.length(),
                    isBase = isBase,
                    selected = isBase || info.file.name in selectedIds,
                    detail = if (isBase) null else info.splitName
                )
            }.sortedWith(
                compareByDescending<SplitApkEntry> { it.isBase }
                    .thenByDescending { it.selected }
                    .thenBy { it.fileName }
            )

            val installedVersionCode = PackageUtil.getInstalledVersionCode(context, packageName)
            val installedVersionName = PackageUtil.getInstalledVersionName(context, packageName)
            val isInstalledPatched = installedVersionCode > 0L &&
                PackageUtilPatch.getPatchVersionCode(context, packageName) != Int.MIN_VALUE

            val totalSize = splitEntries.filter { it.selected }.sumOf { it.size } +
                extractedObbs.sumOf { it.size }

            return ParsedLocalPackage(
                sessionDir = sessionDir,
                sourceFileName = fileName,
                format = format,
                packageName = packageName,
                displayName = displayName,
                versionName = versionName,
                versionCode = versionCode,
                iconBitmap = iconBitmap,
                splits = splitEntries,
                obbFiles = extractedObbs,
                totalSize = totalSize,
                isAlreadyPatched = baseApk.isAlreadyPatched,
                isSelfPackage = packageName == context.packageName,
                isMorpheSupported = packageName in MorpheApp.apps.keys,
                installedVersionCode = installedVersionCode,
                installedVersionName = installedVersionName,
                isInstalledPatched = isInstalledPatched
            )
        } catch (t: Throwable) {
            sessionDir.deleteRecursively()
            throw t
        }
    }

    private data class InspectedApk(
        val file: File,
        val isBase: Boolean,
        val splitName: String?,
        val packageName: String?,
        val versionCode: Long?,
        val versionName: String?,
        val isAlreadyPatched: Boolean
    )

    private fun inspectApkFile(file: File): InspectedApk = runCatching {
        ApkModule.loadApkFile(file).use { module ->
            if (!module.hasAndroidManifest()) {
                return@use InspectedApk(
                    file = file,
                    isBase = false,
                    splitName = null,
                    packageName = null,
                    versionCode = null,
                    versionName = null,
                    isAlreadyPatched = false
                )
            }
            val manifest = module.androidManifest
            val isBase = !manifest.isSplit
            val appElement = manifest.applicationElement
            val hasPatchedFactory = appElement
                ?.searchAttributeByName("appComponentFactory")
                ?.dataAsString == ConstantsPatch.PATCH_APP_COMPONENT_FACTORY_CLASS
            val hasPatchMeta = appElement
                ?.listElements(AndroidManifest.TAG_meta_data)
                ?.any { element ->
                    element.searchAttributeByName("name")?.dataAsString ==
                        ConstantsPatch.META_DATA_PATCH_VERSION_CODE
                } == true

            InspectedApk(
                file = file,
                isBase = isBase,
                splitName = manifest.split,
                packageName = manifest.packageName,
                versionCode = manifest.versionCode?.toLong(),
                versionName = manifest.versionName,
                isAlreadyPatched = hasPatchedFactory || hasPatchMeta
            )
        }
    }.getOrElse {
        InspectedApk(
            file = file,
            isBase = file.name.equals("base.apk", ignoreCase = true),
            splitName = null,
            packageName = null,
            versionCode = null,
            versionName = null,
            isAlreadyPatched = false
        )
    }

    @Suppress("DEPRECATION")
    private fun readArchivePackageInfo(context: Context, apkFile: File): PackageInfo? = runCatching {
        val pm = context.packageManager
        val info = if (isTAndAbove) {
            pm.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.PackageInfoFlags.of(PackageManager.GET_META_DATA.toLong())
            )
        } else {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.GET_META_DATA)
        }
        info?.applicationInfo?.apply {
            sourceDir = apkFile.absolutePath
            publicSourceDir = apkFile.absolutePath
        }
        info
    }.getOrNull()

    private fun decodeIcon(
        context: Context,
        metaDir: File,
        archivePackageInfo: PackageInfo?
    ): Bitmap? {
        val metaIcon = File(metaDir, "icon.png")
        if (metaIcon.isFile) {
            runCatching { BitmapFactory.decodeFile(metaIcon.absolutePath) }.getOrNull()?.let {
                return it
            }
        }
        return runCatching {
            archivePackageInfo?.applicationInfo
                ?.loadIcon(context.packageManager)
                ?.toBitmap(128, 128)
        }.getOrNull()
    }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    cursor.getString(index)?.takeIf { it.isNotBlank() }?.let { return it }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "package.apk"
    }

    private fun copyUriToFile(context: Context, uri: Uri, dest: File) {
        val input: InputStream = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open selected file")
        input.use { src ->
            dest.outputStream().use { dst ->
                src.copyTo(dst)
            }
        }
    }

    private fun extractEntry(zip: ZipFile, entry: ZipEntry, targetFile: File) {
        targetFile.parentFile?.mkdirs()
        zip.getInputStream(entry).use { src ->
            targetFile.outputStream().use { dst ->
                src.copyTo(dst)
            }
        }
    }

    private fun sanitizeEntryBaseName(entryName: String): String =
        entryName.replace('\\', '/').substringAfterLast('/').ifBlank { "entry" }
}
