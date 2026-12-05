/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.patch.apps.update

import com.google.common.truth.Truth.assertThat
import com.kangrio.Constants.PACKAGE_NAME_GMS
import com.kangrio.Constants.PACKAGE_NAME_PLAY_STORE
import com.kangrio.gstore.patch.data.Asset
import com.kangrio.gstore.patch.data.GitHubRelease
import org.junit.Test

class MicroGUpdateTest {

    @Test
    fun getApkMethods_returnNullOnEmptyOrInvalidReleaseWithoutThrowing() {
        val emptyRelease = GitHubRelease()
        assertThat(MicroGUpdate.getMicroGApk(emptyRelease)).isNull()
        assertThat(MicroGUpdate.getCompanionApk(emptyRelease)).isNull()

        val hwOnlyOrMalformed = GitHubRelease(
            tag_name = "v0.3.18.1.252432",
            assets = listOf(
                Asset(
                    name = "$PACKAGE_NAME_GMS-252432038-hw.apk",
                    browser_download_url = "https://example.com/gms-hw.apk",
                    size = 100L
                ),
                Asset(
                    name = "$PACKAGE_NAME_PLAY_STORE-notanumber.apk",
                    browser_download_url = "https://example.com/vending.apk",
                    size = 100L
                )
            )
        )
        assertThat(MicroGUpdate.getMicroGApk(hwOnlyOrMalformed)).isNull()
        assertThat(MicroGUpdate.getCompanionApk(hwOnlyOrMalformed)).isNull()
    }

    @Test
    fun getApkMethods_parseValidReleaseAssetsAccurately() {
        val release = GitHubRelease(
            tag_name = "v0.3.18.1.252432",
            assets = listOf(
                Asset(
                    name = "$PACKAGE_NAME_GMS-252432038.apk",
                    browser_download_url = "https://example.com/gms.apk",
                    size = 108280108L,
                    digest = "sha256:95b6a7a8cce9623dcd13d7184b090c630e3df14777174d833f19b245e3a4606a"
                ),
                Asset(
                    name = "$PACKAGE_NAME_PLAY_STORE-84022638.apk",
                    browser_download_url = "https://example.com/vending.apk",
                    size = 4212482L,
                    digest = "sha256:03327e92a00c820625f4977baabaa29b5df59571aa95c132314a237ec7d8a73b"
                )
            )
        )

        val gms = MicroGUpdate.getMicroGApk(release)
        assertThat(gms).isNotNull()
        assertThat(gms!!.packageName).isEqualTo(PACKAGE_NAME_GMS)
        assertThat(gms.versionCode).isEqualTo(252432038L)
        assertThat(gms.fileList.single().sha256)
            .isEqualTo("95b6a7a8cce9623dcd13d7184b090c630e3df14777174d833f19b245e3a4606a")

        val companion = MicroGUpdate.getCompanionApk(release)
        assertThat(companion).isNotNull()
        assertThat(companion!!.packageName).isEqualTo(PACKAGE_NAME_PLAY_STORE)
        assertThat(companion.versionCode).isEqualTo(84022638L)
        assertThat(companion.fileList.single().size).isEqualTo(4212482L)
    }
}
