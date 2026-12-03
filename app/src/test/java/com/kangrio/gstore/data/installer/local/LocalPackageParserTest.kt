/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.data.installer.local

import com.google.common.truth.Truth.assertThat
import com.kangrio.gstore.data.installer.local.LocalPackageParser.SplitCandidate
import java.io.File
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LocalPackageParserTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun hasZipMagicBytes_recognizesZipAndRejectsEncryptedOrInvalid() {
        assertThat(LocalPackageParser.hasZipMagicBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04)))
            .isTrue()
        assertThat(LocalPackageParser.hasZipMagicBytes(byteArrayOf(0x50, 0x4B, 0x05, 0x06)))
            .isTrue()
        assertThat(LocalPackageParser.hasZipMagicBytes(byteArrayOf(0x50, 0x4B)))
            .isFalse()
        assertThat(LocalPackageParser.hasZipMagicBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03)))
            .isFalse()
    }

    @Test
    fun resolveSafeEntryFile_allowsNestedAndBlocksZipSlip() {
        val root = folder.newFolder("staging")

        val safe = LocalPackageParser.resolveSafeEntryFile(root, "splits/config.arm64_v8a.apk")
        assertThat(safe.canonicalPath.startsWith(root.canonicalPath + File.separator)).isTrue()

        assertThrows(SecurityException::class.java) {
            LocalPackageParser.resolveSafeEntryFile(root, "../evil.apk")
        }
        assertThrows(SecurityException::class.java) {
            LocalPackageParser.resolveSafeEntryFile(root, "splits/../../outside.apk")
        }
    }

    @Test
    fun detectFormat_detectsByExtensionAndFallbackEntries() {
        assertThat(LocalPackageParser.detectFormat("app.apk", emptyList()))
            .isEqualTo(LocalPackageFormat.APK)
        assertThat(LocalPackageParser.detectFormat("game.XAPK", emptyList()))
            .isEqualTo(LocalPackageFormat.XAPK)
        assertThat(LocalPackageParser.detectFormat("bundle.apks", emptyList()))
            .isEqualTo(LocalPackageFormat.APKS)
        assertThat(LocalPackageParser.detectFormat("mirror.apkm", emptyList()))
            .isEqualTo(LocalPackageFormat.APKM)

        assertThat(LocalPackageParser.detectFormat("download.bin", listOf("manifest.json", "base.apk")))
            .isEqualTo(LocalPackageFormat.XAPK)
        assertThat(LocalPackageParser.detectFormat("download.bin", listOf("info.json", "base.apk")))
            .isEqualTo(LocalPackageFormat.APKM)
        assertThat(LocalPackageParser.detectFormat("download.bin", listOf("base.apk", "split.apk")))
            .isEqualTo(LocalPackageFormat.APKS)
        assertThat(LocalPackageParser.detectFormat("download.bin", listOf("AndroidManifest.xml")))
            .isEqualTo(LocalPackageFormat.APK)
        assertThat(LocalPackageParser.detectFormat("download.bin", listOf("readme.txt")))
            .isNull()
    }

    @Test
    fun selectDefaultSplits_picksPrimaryAbiClosestDpiAndMatchingLanguage() {
        val candidates = listOf(
            SplitCandidate("base.apk", null, "base.apk", isBase = true),
            SplitCandidate("config.arm64_v8a.apk", "config.arm64_v8a", "config.arm64_v8a.apk", false),
            SplitCandidate("config.armeabi_v7a.apk", "config.armeabi_v7a", "config.armeabi_v7a.apk", false),
            SplitCandidate("config.x86_64.apk", "config.x86_64", "config.x86_64.apk", false),
            SplitCandidate("config.xxhdpi.apk", "config.xxhdpi", "config.xxhdpi.apk", false),
            SplitCandidate("config.mdpi.apk", "config.mdpi", "config.mdpi.apk", false),
            SplitCandidate("config.zh.apk", "config.zh", "config.zh.apk", false),
            SplitCandidate("config.fr.apk", "config.fr", "config.fr.apk", false),
            SplitCandidate("feature_dynamic.apk", "feature_dynamic", "feature_dynamic.apk", false)
        )

        val selected = LocalPackageParser.selectDefaultSplits(
            splits = candidates,
            supportedAbis = arrayOf("arm64-v8a", "armeabi-v7a"),
            densityDpi = 440,
            localeLanguage = "zh"
        )

        assertThat(selected).containsExactly(
            "base.apk",
            "config.arm64_v8a.apk",
            "config.xxhdpi.apk",
            "config.zh.apk",
            "feature_dynamic.apk"
        )
    }
}
