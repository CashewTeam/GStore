/*
 * SPDX-FileCopyrightText: 2021 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extensions

import android.content.Intent
import android.net.Uri
import android.net.UrlQuerySanitizer
import android.os.Bundle
import androidx.core.content.IntentCompat

fun Intent.getPackageName(fallbackBundle: Bundle? = null): String? = when (action) {
    Intent.ACTION_VIEW -> {
        data?.getQueryParameter("id")
    }

    Intent.ACTION_SEND -> {
        val clipData = getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        UrlQuerySanitizer(clipData).getValue("id")
    }

    Intent.ACTION_SHOW_APP_INFO -> {
        extras?.getString(Intent.EXTRA_PACKAGE_NAME)
    }

    else -> {
        extras?.getString("packageName") ?: fallbackBundle?.getString("packageName")
    }
}

fun Intent.getLocalPackageUri(): Uri? = when (action) {
    Intent.ACTION_VIEW -> data?.takeIf {
        it.scheme.equals("content", ignoreCase = true) ||
            it.scheme.equals("file", ignoreCase = true)
    }

    Intent.ACTION_SEND -> {
        if (type.equals("text/plain", ignoreCase = true)) {
            null
        } else {
            IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
                ?: clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        }
    }

    else -> null
}
