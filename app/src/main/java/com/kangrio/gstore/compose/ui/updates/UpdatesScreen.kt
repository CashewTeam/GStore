/*
 * SPDX-FileCopyrightText: 2026 Aurora OSS
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.compose.ui.updates

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kangrio.extensions.copyToClipBoard
import com.kangrio.extensions.toast
import com.kangrio.gstore.R
import com.kangrio.gstore.compose.composable.Placeholder
import com.kangrio.gstore.compose.composable.SectionHeader
import com.kangrio.gstore.compose.composable.ShimmerUpdateItem
import com.kangrio.gstore.compose.composable.app.AppUpdateItem
import com.kangrio.gstore.compose.navigation.Destination
import com.kangrio.gstore.compose.ui.commons.LoadingDialog
import com.kangrio.gstore.compose.ui.sheets.LocalInstallSheet
import com.kangrio.gstore.data.installer.local.LocalInstallUiState
import com.kangrio.gstore.data.model.DownloadStatus
import com.kangrio.gstore.data.model.PermissionType
import com.kangrio.gstore.data.providers.PermissionProvider
import com.kangrio.gstore.data.room.download.Download
import com.kangrio.gstore.data.room.update.Update
import com.kangrio.gstore.patch.compose.composable.PatchProgressDialog
import com.kangrio.gstore.viewmodel.all.LocalInstallViewModel
import com.kangrio.gstore.viewmodel.all.UpdatesViewModel

@Composable
fun UpdatesScreen(
    viewModel: UpdatesViewModel = hiltViewModel(),
    localInstallViewModel: LocalInstallViewModel = hiltViewModel(),
    initialLocalPackageUri: String? = null,
    onNavigateTo: (Destination) -> Unit = {},
    onRequestUpdate: (Update) -> Unit = {},
    onRequestUpdateAll: (List<Update>) -> Unit = {},
    onCancelUpdate: (String) -> Unit = {},
    onCancelAll: () -> Unit = {},
    checkingPackages: Set<String> = emptySet()
) {
    val context = LocalContext.current
    val updates by viewModel.updates.collectAsStateWithLifecycle()
    val ignoredUpdates by viewModel.ignoredUpdates.collectAsStateWithLifecycle()
    val downloads by viewModel.downloadsList.collectAsStateWithLifecycle()
    val fetchingUpdates by viewModel.fetchingUpdates.collectAsStateWithLifecycle()
    val installing by viewModel.installing.collectAsStateWithLifecycle()
    val localInstallState by localInstallViewModel.uiState.collectAsStateWithLifecycle()

    var handledInitialUri by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(initialLocalPackageUri) {
        if (!initialLocalPackageUri.isNullOrBlank() && handledInitialUri != initialLocalPackageUri) {
            handledInitialUri = initialLocalPackageUri
            localInstallViewModel.parseUri(initialLocalPackageUri.toUri())
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { localInstallViewModel.parseUri(it) }
    }

    val updateMap = remember(updates, downloads, installing) {
        updates?.associateWith { update ->
            downloads.find {
                it.packageName == update.packageName &&
                    it.versionCode == update.versionCode
            }?.let {
                if (it.isAwaitingInstall && it.packageName in installing) {
                    it.copy(status = DownloadStatus.INSTALLING)
                } else {
                    it
                }
            }
        }
    }

    val groupedUpdates = remember(updateMap) {
        val self = mutableListOf<Map.Entry<Update, Download?>>()
        val main = mutableListOf<Map.Entry<Update, Download?>>()
        val approval = mutableListOf<Map.Entry<Update, Download?>>()
        val incompatible = mutableListOf<Map.Entry<Update, Download?>>()
        updateMap?.entries?.forEach { entry ->
            when {
                entry.key.isSelfUpdate(context) -> self += entry
                entry.key.isIncompatible -> incompatible += entry
                entry.key.requiresOwnershipTransfer(context) -> approval += entry
                else -> main += entry
            }
        }
        listOf(self.toList(), main.toList(), approval.toList(), incompatible.toList())
    }
    val (selfEntries, mainEntries, approvalEntries, incompatibleEntries) = groupedUpdates

    val mainAnyActive = mainEntries.any { it.value.isActive() }
    val approvalAnyActive = approvalEntries.any { it.value.isActive() }

    Column(modifier = Modifier.fillMaxSize()) {
        LocalInstallTopBar(
            onClick = { filePickerLauncher.launch(arrayOf("*/*")) }
        )

        PullToRefreshBox(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            isRefreshing = fetchingUpdates,
            onRefresh = { viewModel.fetchUpdates() }
        ) {
            when {
                updateMap == null -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(10) { ShimmerUpdateItem() }
                    }
                }

                updateMap.isEmpty() && ignoredUpdates.isEmpty() -> {
                    // PullToRefreshBox only sees a pull through a scrollable child
                    LazyColumn(modifier = Modifier.fillMaxSize()) {
                        item {
                            Placeholder(
                                modifier = Modifier.fillParentMaxSize(),
                                painter = painterResource(R.drawable.ic_updates),
                                message = stringResource(R.string.details_no_updates),
                                actionLabel = stringResource(R.string.check_updates),
                                onAction = { viewModel.fetchUpdates() }
                            )
                        }
                    }
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize()
                    ) {
                        if (selfEntries.isNotEmpty()) {
                            item(key = "header_self") {
                                SectionHeader(
                                    title = stringResource(R.string.updates_self_header),
                                    subtitle = stringResource(R.string.updates_self_desc)
                                )
                            }
                            items(
                                items = selfEntries,
                                key = { "self-${it.key.packageName}" }
                            ) { (update, download) ->
                                AppUpdateItem(
                                    update = update,
                                    download = download,
                                    isChecking = update.packageName in checkingPackages,
                                    // Served from the Aurora OSS feed, not Play — there is
                                    // no app details page to open.
                                    onClick = { onNavigateTo(Destination.AppUpdate(update)) },
                                    onUpdate = { onRequestUpdate(update) },
                                    onCancel = { onCancelUpdate(update.packageName) }
                                )
                            }
                        }

                        if (mainEntries.isNotEmpty()) {
                            item(key = "header_main") {
                                val title = "${mainEntries.size} " + stringResource(
                                    if (mainEntries.size == 1) {
                                        R.string.update_available
                                    } else {
                                        R.string.updates_available
                                    }
                                )
                                val actionLabel = stringResource(
                                    if (mainAnyActive) {
                                        R.string.download_cancel_all
                                    } else {
                                        R.string.action_update_all
                                    }
                                )
                                SectionHeader(
                                    title = title,
                                    trailing = {
                                        TextButton(
                                            onClick = {
                                                if (mainAnyActive) {
                                                    onCancelAll()
                                                } else {
                                                    onRequestUpdateAll(mainEntries.map { it.key })
                                                }
                                            }
                                        ) { Text(actionLabel) }
                                    }
                                )
                            }
                            updateItems(
                                entries = mainEntries,
                                keyPrefix = "main",
                                onNavigateTo = onNavigateTo,
                                onRequestUpdate = onRequestUpdate,
                                onCancelUpdate = onCancelUpdate,
                                checkingPackages = checkingPackages
                            )
                        }

                        if (approvalEntries.isNotEmpty()) {
                            item(key = "header_approval") {
                                val actionLabel = stringResource(
                                    if (approvalAnyActive) {
                                        R.string.download_cancel_all
                                    } else {
                                        R.string.action_update_all
                                    }
                                )
                                SectionHeader(
                                    title = stringResource(R.string.updates_approval_header),
                                    subtitle = stringResource(R.string.updates_approval_desc),
                                    trailing = {
                                        TextButton(
                                            onClick = {
                                                if (approvalAnyActive) {
                                                    onCancelAll()
                                                } else {
                                                    onRequestUpdateAll(
                                                        approvalEntries.map { it.key }
                                                    )
                                                }
                                            }
                                        ) { Text(actionLabel) }
                                    }
                                )
                            }
                            updateItems(
                                entries = approvalEntries,
                                keyPrefix = "approval",
                                onNavigateTo = onNavigateTo,
                                onRequestUpdate = onRequestUpdate,
                                onCancelUpdate = onCancelUpdate,
                                checkingPackages = checkingPackages
                            )
                        }

                        if (incompatibleEntries.isNotEmpty()) {
                            item(key = "header_incompatible") {
                                SectionHeader(
                                    title = stringResource(R.string.updates_incompatible_header),
                                    subtitle = stringResource(R.string.updates_incompatible_desc)
                                )
                            }
                            updateItems(
                                entries = incompatibleEntries,
                                keyPrefix = "incompatible",
                                onNavigateTo = onNavigateTo,
                                onRequestUpdate = onRequestUpdate,
                                onCancelUpdate = onCancelUpdate,
                                checkingPackages = checkingPackages
                            )
                        }

                        if (ignoredUpdates.isNotEmpty()) {
                            item(key = "header_ignored") {
                                SectionHeader(
                                    title = stringResource(R.string.updates_ignored_header),
                                    subtitle = stringResource(R.string.updates_ignored_desc)
                                )
                            }
                            items(
                                items = ignoredUpdates,
                                key = { "ignored-${it.packageName}" }
                            ) { update ->
                                AppUpdateItem(
                                    update = update,
                                    onClick = {},
                                    onUnignore = { viewModel.unignore(update.packageName) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    when (val state = localInstallState) {
        LocalInstallUiState.Idle -> Unit

        is LocalInstallUiState.Parsing -> {
            LoadingDialog(message = stringResource(R.string.local_install_parsing))
        }

        is LocalInstallUiState.Preview -> {
            LocalInstallSheet(
                pkg = state.pkg,
                autoPatchEnabled = state.autoPatchEnabled,
                onToggleAutoPatch = localInstallViewModel::setAutoPatch,
                onToggleSplit = localInstallViewModel::toggleSplit,
                onInstall = {
                    val missingPermissions = buildSet {
                        if (!PermissionProvider.isGranted(
                                context,
                                PermissionType.INSTALL_UNKNOWN_APPS
                            )
                        ) {
                            add(PermissionType.INSTALL_UNKNOWN_APPS)
                        }
                        if (state.pkg.obbFiles.isNotEmpty() &&
                            !PermissionProvider.isGranted(context, PermissionType.STORAGE_MANAGER)
                        ) {
                            add(PermissionType.STORAGE_MANAGER)
                        }
                    }
                    if (missingPermissions.isNotEmpty()) {
                        onNavigateTo(Destination.PermissionRationale(missingPermissions))
                    } else {
                        localInstallViewModel.startInstall()
                    }
                },
                onDismiss = localInstallViewModel::dismiss
            )
        }

        is LocalInstallUiState.Patching -> {
            PatchProgressDialog(
                packageName = state.pkg.packageName,
                displayName = state.pkg.displayName
            )
        }

        is LocalInstallUiState.Installing -> Unit

        is LocalInstallUiState.Error -> {
            AlertDialog(
                onDismissRequest = localInstallViewModel::dismiss,
                title = { Text(state.title) },
                text = { Text(state.message) },
                confirmButton = {
                    if (state.retryPkg != null) {
                        TextButton(onClick = localInstallViewModel::retryWithoutPatch) {
                            Text(stringResource(R.string.local_install_retry_without_patch))
                        }
                    } else {
                        TextButton(onClick = localInstallViewModel::dismiss) {
                            Text(stringResource(R.string.action_ok))
                        }
                    }
                },
                dismissButton = {
                    Row {
                        if (!state.detail.isNullOrBlank()) {
                            TextButton(
                                onClick = {
                                    context.copyToClipBoard(
                                        listOfNotNull(state.message, state.detail)
                                            .joinToString("\n\n")
                                    )
                                    context.toast(R.string.toast_clipboard_copied)
                                }
                            ) {
                                Text(stringResource(R.string.action_copy))
                            }
                        }
                        if (state.retryPkg != null) {
                            TextButton(onClick = localInstallViewModel::dismiss) {
                                Text(stringResource(R.string.action_cancel))
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun LocalInstallTopBar(onClick: () -> Unit) {
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = dimensionResource(R.dimen.spacing_medium),
                vertical = dimensionResource(R.dimen.spacing_small)
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = dimensionResource(R.dimen.spacing_medium),
                    vertical = dimensionResource(R.dimen.spacing_small)
                ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.local_install_banner_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = stringResource(R.string.local_install_banner_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(dimensionResource(R.dimen.spacing_small)))
            FilledTonalButton(onClick = onClick) {
                Icon(
                    imageVector = Icons.Rounded.InstallMobile,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.local_install_button))
            }
        }
    }
}

private fun Download?.isActive(): Boolean {
    if (this == null) return false
    if (isAwaitingInstall) return false
    return !isFinished || status == DownloadStatus.COMPLETED
}

private fun LazyListScope.updateItems(
    entries: List<Map.Entry<Update, Download?>>,
    keyPrefix: String,
    onNavigateTo: (Destination) -> Unit,
    onRequestUpdate: (Update) -> Unit,
    onCancelUpdate: (String) -> Unit,
    checkingPackages: Set<String>
) {
    items(
        items = entries,
        key = { "$keyPrefix-${it.key.packageName}" }
    ) { (update, download) ->
        AppUpdateItem(
            update = update,
            download = download,
            isChecking = update.packageName in checkingPackages,
            onClick = {
                onNavigateTo(Destination.AppUpdate(update))
            },
            onUpdate = { onRequestUpdate(update) },
            onCancel = { onCancelUpdate(update.packageName) }
        )
        PatchProgressDialog(update.packageName, update.displayName)
    }
}
