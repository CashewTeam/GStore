/*
 * SPDX-FileCopyrightText: 2026 GStore Contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package com.kangrio.gstore.compose.ui.sheets

import android.text.format.Formatter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kangrio.gstore.R
import com.kangrio.gstore.data.installer.local.ParsedLocalPackage

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LocalInstallSheet(
    pkg: ParsedLocalPackage,
    autoPatchEnabled: Boolean,
    onToggleAutoPatch: (Boolean) -> Unit,
    onToggleSplit: (String) -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var splitsExpanded by remember { mutableStateOf(false) }

    val formattedSize = remember(pkg.totalSize) {
        Formatter.formatShortFileSize(context, pkg.totalSize)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
        ) {
            LocalPackageHeader(pkg = pkg, formattedSize = formattedSize)

            HorizontalDivider(
                modifier = Modifier.padding(
                    vertical = dimensionResource(R.dimen.spacing_small)
                )
            )

            AutoPatchRow(
                pkg = pkg,
                autoPatchEnabled = autoPatchEnabled,
                onToggleAutoPatch = onToggleAutoPatch
            )

            if (autoPatchEnabled && pkg.hasSignatureConflictRisk) {
                SignatureConflictWarning()
            }

            if (pkg.splits.size > 1) {
                HorizontalDivider(
                    modifier = Modifier.padding(
                        vertical = dimensionResource(R.dimen.spacing_small)
                    )
                )
                SplitApksAccordion(
                    pkg = pkg,
                    expanded = splitsExpanded,
                    onToggleExpand = { splitsExpanded = !splitsExpanded },
                    onToggleSplit = onToggleSplit
                )
            }

            if (pkg.obbFiles.isNotEmpty()) {
                val obbSize = remember(pkg.obbFiles) {
                    Formatter.formatShortFileSize(context, pkg.obbFiles.sumOf { it.size })
                }
                Text(
                    text = stringResource(
                        R.string.local_install_obb_info,
                        pkg.obbFiles.size,
                        obbSize
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        horizontal = dimensionResource(R.dimen.spacing_medium),
                        vertical = dimensionResource(R.dimen.spacing_xsmall)
                    )
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(
                    vertical = dimensionResource(R.dimen.spacing_small)
                )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = dimensionResource(R.dimen.spacing_medium),
                        vertical = dimensionResource(R.dimen.spacing_xsmall)
                    ),
                horizontalArrangement = Arrangement.spacedBy(
                    dimensionResource(R.dimen.spacing_small),
                    Alignment.End
                )
            ) {
                OutlinedButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_cancel))
                }
                Button(
                    onClick = onInstall,
                    enabled = pkg.splits.any { it.selected }
                ) {
                    Text(
                        stringResource(
                            if (autoPatchEnabled && !pkg.isSelfPackage) {
                                R.string.local_install_action_patch_and_install
                            } else {
                                R.string.action_install
                            }
                        )
                    )
                }
            }

            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
private fun LocalPackageHeader(pkg: ParsedLocalPackage, formattedSize: String) {
    val iconBitmap = remember(pkg.iconBitmap) { pkg.iconBitmap?.asImageBitmap() }
    val versionLine = buildString {
        if (pkg.versionName.isNotBlank()) {
            append("v${pkg.versionName}")
            if (pkg.versionCode > 0L) append(" (${pkg.versionCode})")
        } else if (pkg.versionCode > 0L) {
            append(pkg.versionCode.toString())
        }
        if (formattedSize.isNotBlank()) {
            if (isNotEmpty()) append(" · ")
            append(formattedSize)
        }
    }

    val installRelation = when {
        pkg.installedVersionCode <= 0L -> stringResource(R.string.local_install_status_new)
        pkg.versionCode > pkg.installedVersionCode -> stringResource(
            R.string.local_install_status_update,
            pkg.installedVersionName.ifBlank { pkg.installedVersionCode.toString() }
        )
        pkg.versionCode == pkg.installedVersionCode -> stringResource(
            R.string.local_install_status_reinstall
        )
        else -> stringResource(
            R.string.local_install_status_downgrade,
            pkg.installedVersionName.ifBlank { pkg.installedVersionCode.toString() }
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = dimensionResource(R.dimen.spacing_medium),
                vertical = dimensionResource(R.dimen.spacing_xsmall)
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_medium))
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = null,
                modifier = Modifier
                    .requiredSize(dimensionResource(R.dimen.icon_size_medium))
                    .clip(RoundedCornerShape(dimensionResource(R.dimen.radius_medium)))
            )
        } else {
            Box(
                modifier = Modifier
                    .requiredSize(dimensionResource(R.dimen.icon_size_medium))
                    .clip(RoundedCornerShape(dimensionResource(R.dimen.radius_medium)))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Android,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = pkg.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = pkg.format.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = pkg.packageName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (versionLine.isNotEmpty()) {
                Text(
                    text = versionLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = installRelation,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AutoPatchRow(
    pkg: ParsedLocalPackage,
    autoPatchEnabled: Boolean,
    onToggleAutoPatch: (Boolean) -> Unit
) {
    val toggleable = !pkg.isSelfPackage
    val summary = when {
        pkg.isSelfPackage -> stringResource(R.string.local_install_auto_patch_self_skipped)
        pkg.isAlreadyPatched -> stringResource(R.string.local_install_auto_patch_already_patched)
        pkg.isMorpheSupported -> stringResource(R.string.local_install_auto_patch_morphe_desc)
        else -> stringResource(R.string.local_install_auto_patch_desc)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = toggleable) { onToggleAutoPatch(!autoPatchEnabled) }
            .padding(
                horizontal = dimensionResource(R.dimen.spacing_medium),
                vertical = dimensionResource(R.dimen.spacing_small)
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.Rounded.AutoFixHigh,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.width(dimensionResource(R.dimen.spacing_medium)))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.local_install_auto_patch_title),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(dimensionResource(R.dimen.spacing_small)))
        Switch(
            checked = autoPatchEnabled,
            onCheckedChange = onToggleAutoPatch,
            enabled = toggleable
        )
    }
}

@Composable
private fun SignatureConflictWarning() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                horizontal = dimensionResource(R.dimen.spacing_medium),
                vertical = dimensionResource(R.dimen.spacing_xsmall)
            ),
        shape = RoundedCornerShape(dimensionResource(R.dimen.radius_medium)),
        color = MaterialTheme.colorScheme.errorContainer
    ) {
        Row(
            modifier = Modifier.padding(dimensionResource(R.dimen.spacing_medium)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimensionResource(R.dimen.spacing_small))
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = stringResource(R.string.local_install_signature_conflict_warning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun SplitApksAccordion(
    pkg: ParsedLocalPackage,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleSplit: (String) -> Unit
) {
    val context = LocalContext.current
    val selectedCount = pkg.splits.count { it.selected }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggleExpand)
            .padding(
                horizontal = dimensionResource(R.dimen.spacing_medium),
                vertical = dimensionResource(R.dimen.spacing_small)
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(
                R.string.local_install_splits_header,
                selectedCount,
                pkg.splits.size
            ),
            style = MaterialTheme.typography.bodyLarge
        )
        Icon(
            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
            contentDescription = null
        )
    }

    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimensionResource(R.dimen.spacing_xsmall))
                .clip(RoundedCornerShape(dimensionResource(R.dimen.radius_medium)))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            pkg.splits.forEachIndexed { index, split ->
                if (index > 0) HorizontalDivider()
                val splitSize = remember(split.size) {
                    Formatter.formatShortFileSize(context, split.size)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !split.isBase) {
                            onToggleSplit(split.fileName)
                        }
                        .padding(
                            horizontal = dimensionResource(R.dimen.spacing_medium),
                            vertical = dimensionResource(R.dimen.spacing_xsmall)
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = split.selected,
                        onCheckedChange = {
                            if (!split.isBase) onToggleSplit(split.fileName)
                        },
                        enabled = !split.isBase
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = split.fileName,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                if (split.isBase) {
                                    append(stringResource(R.string.local_install_split_base))
                                    append(" · ")
                                } else if (!split.splitName.isNullOrBlank()) {
                                    append(split.splitName)
                                    append(" · ")
                                }
                                append(splitSize)
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
