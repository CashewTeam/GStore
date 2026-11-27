/*
 * SPDX-FileCopyrightText: 2026 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.data.receiver

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller.EXTRA_UNARCHIVE_PACKAGE_NAME
import android.util.Log
import androidx.core.content.getSystemService
import com.kangrio.extensions.TAG
import com.kangrio.extensions.isVAndAbove
import com.aurora.gplayapi.PlayClient
import com.kangrio.gstore.AuroraApp
import com.kangrio.gstore.data.helper.DownloadHelper
import com.kangrio.gstore.data.providers.AccountProvider
import com.kangrio.gstore.util.NotificationUtil
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Triggers re-install/unarchive of a previously archived app on Android 15+ devices.
 */
@AndroidEntryPoint
class UnarchivePackageReceiver : BroadcastReceiver() {

    @Inject
    lateinit var playClient: PlayClient

    @Inject
    lateinit var downloadHelper: DownloadHelper

    override fun onReceive(context: Context?, intent: Intent?) {
        if (isVAndAbove && context != null && intent?.action == Intent.ACTION_UNARCHIVE_PACKAGE) {
            val packageName = intent.getStringExtra(EXTRA_UNARCHIVE_PACKAGE_NAME)!!
            Log.i(TAG, "Received request to unarchive $packageName")

            AuroraApp.scope.launch(Dispatchers.IO) {
                if (!AccountProvider.isLoggedIn(context)) {
                    Log.e(TAG, "Failed to authenticate user!")
                    with(context.getSystemService<NotificationManager>()!!) {
                        notify(
                            packageName.hashCode(),
                            NotificationUtil.getUnarchiveAuthNotification(context, packageName)
                        )
                    }
                    return@launch
                }

                val app = playClient.apps.details(packageName)
                downloadHelper.enqueueApp(app)
            }
        }
    }
}
