/*
 * SPDX-FileCopyrightText: 2025 The Calyx Institute
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.extensions

import com.kangrio.Constants.PACKAGE_NAME_GMS
import com.aurora.gplayapi.model.App

fun App.requiresGMS() = dependencies.dependentPackages.contains(PACKAGE_NAME_GMS)
