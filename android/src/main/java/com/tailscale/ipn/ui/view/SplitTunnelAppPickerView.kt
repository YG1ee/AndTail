// Copyright (c) Tailscale Inc & AUTHORS
// SPDX-License-Identifier: BSD-3-Clause

package com.tailscale.ipn.ui.view

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.viewmodel.compose.viewModel
import com.tailscale.ipn.App
import com.tailscale.ipn.R
import com.tailscale.ipn.ui.components.DropdownMenuItem
import com.tailscale.ipn.ui.components.Header
import com.tailscale.ipn.ui.util.AndroidTVUtil
import com.tailscale.ipn.ui.util.Lists
import com.tailscale.ipn.ui.util.set
import com.tailscale.ipn.ui.viewModel.ExitNodeSkipReason
import com.tailscale.ipn.ui.viewModel.ImportResult
import com.tailscale.ipn.ui.viewModel.SplitTunnelAppPickerViewModel
import kotlinx.coroutines.flow.collect

@Composable
fun SplitTunnelAppPickerView(
    backToSettings: () -> Unit,
    model: SplitTunnelAppPickerViewModel = viewModel(),
) {
  val installedApps by model.installedApps.collectAsState()
  val selectedPackageNames by model.selectedPackageNames.collectAsState()
  val allowSelected by model.allowSelected.collectAsState()
  val builtInDisallowedPackageNames: List<String> = App.get().builtInDisallowedPackageNames
  val mdmIncludedPackages by model.mdmIncludedPackages.collectAsState()
  val mdmExcludedPackages by model.mdmExcludedPackages.collectAsState()
  val isMdmManaged =
      mdmExcludedPackages.value?.isNotEmpty() == true ||
          mdmIncludedPackages.value?.isNotEmpty() == true
  val showHeaderMenu by model.showHeaderMenu.collectAsState()
  val showSwitchDialog by model.showSwitchDialog.collectAsState()
  val context = LocalContext.current
  var searchQuery by rememberSaveable { mutableStateOf("") }
  val filteredApps = remember(installedApps, searchQuery) {
    val query = searchQuery.trim()
    installedApps.filter {
      it.name.contains(query, ignoreCase = true) ||
          it.packageName.contains(query, ignoreCase = true)
    }
  }

  LaunchedEffect(model.importResult) {
    model.importResult.collect { result ->
      val message =
          when (result) {
            is ImportResult.Success ->
                if (result.skippedCount == 0) {
                  context.getString(R.string.split_tunnel_import_success)
                } else {
                  context.getString(R.string.split_tunnel_import_skipped, result.skippedCount)
                }
            ImportResult.ExportSuccess -> context.getString(R.string.split_tunnel_export_success)
            is ImportResult.PartialSuccess -> {
                val baseMessage =
                    if (result.skippedCount == 0) {
                      context.getString(R.string.split_tunnel_import_success)
                    } else {
                      context.getString(
                          R.string.split_tunnel_import_skipped, result.skippedCount)
                    }
                val exitNodeTitle =
                    context.getString(R.string.split_tunnel_import_exit_node_skipped_title)
                val exitNodeReason =
                    when (result.exitNodeSkipReason) {
                      ExitNodeSkipReason.NOT_FOUND ->
                          context.getString(
                              R.string.split_tunnel_import_exit_node_skipped_reason_not_found)
                      ExitNodeSkipReason.UNAVAILABLE ->
                          context.getString(
                              R.string.split_tunnel_import_exit_node_skipped_reason_unavailable)
                    }
                "$baseMessage\n$exitNodeTitle\n$exitNodeReason"
              }
            is ImportResult.Error -> result.message
          }
      Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    }
  }
  val iconSize = 40.dp
  val iconSizePx = with(LocalDensity.current) { iconSize.roundToPx() }

  if (showSwitchDialog) {
    SwitchAlertDialog(
        allowSelected = allowSelected,
        onConfirm = { selectAll ->
          model.showSwitchDialog.set(false)
          model.performSelectionSwitch(selectAll)
        },
        onDismiss = { model.showSwitchDialog.set(false) },
    )
  }

  Scaffold(
      topBar = {
        Header(
            titleRes = R.string.split_tunneling,
            onBack = backToSettings,
            isTv = AndroidTVUtil.isAndroidTV(),
            actions = {
              Row {
                FusMenu(
                    viewModel = model,
                    isMdmManaged = isMdmManaged,
                    onSwitchClick = { model.showSwitchDialog.set(true) },
                )
                IconButton(onClick = { model.showHeaderMenu.set(!showHeaderMenu) }) {
                  Icon(Icons.Default.MoreVert, "menu")
                }
              }
            },
        )
      },
  ) { innerPadding ->
    LazyColumn(modifier = Modifier.padding(innerPadding)) {
      if (mdmExcludedPackages.value?.isNotEmpty() == true) {
        item("mdmExcludedNotice") {
          ListItem(
              headlineContent = {
                Text(stringResource(R.string.certain_apps_are_not_routed_via_tailscale))
              }
          )
        }
      } else if (mdmIncludedPackages.value?.isNotEmpty() == true) {
        item("mdmIncludedNotice") {
          ListItem(
              headlineContent = {
                Text(stringResource(R.string.only_specific_apps_are_routed_via_tailscale))
              }
          )
        }
      } else {
        item("header") {
          ListItem(
              headlineContent = {
                Text(
                    stringResource(
                        if (allowSelected) R.string.selected_apps_will_access_tailscale
                        else
                            R.string
                                .selected_apps_will_access_the_internet_directly_without_using_tailscale
                    )
                )
              }
          )
        }
        item("search") {
          OutlinedTextField(
              value = searchQuery,
              onValueChange = { searchQuery = it },
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
              label = { Text(stringResource(R.string.search)) },
              singleLine = true,
              trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                  IconButton(onClick = { searchQuery = "" }) {
                    Icon(
                        Icons.Default.Clear,
                        contentDescription = stringResource(R.string.clear_search),
                        modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                            .padding(2.dp),
                    )
                  }
                }
              },
          )
        }
        item("resolversHeader") {
          Lists.SectionDivider(
              stringResource(
                  if (allowSelected) R.string.count_included_apps else R.string.count_excluded_apps,
                  selectedPackageNames.count(),
              )
          )
        }
        if (installedApps.isEmpty()) {
          item("spinner") {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
              CircularProgressIndicator(
                  modifier = Modifier.width(64.dp),
                  color = MaterialTheme.colorScheme.secondary,
                  trackColor = MaterialTheme.colorScheme.surfaceVariant,
              )
            }
          }
        } else {
          items(filteredApps, key = { it.packageName }) { app ->
            val isSelected = selectedPackageNames.contains(app.packageName)
            val isEnabled = !builtInDisallowedPackageNames.contains(app.packageName)
            val onToggle = {
              if (isSelected) {
                model.deselect(packageName = app.packageName)
              } else {
                model.select(packageName = app.packageName)
              }
            }
            val icon =
                remember(app.packageName, iconSizePx) {
                  model.installedAppsManager.packageManager
                      .getApplicationIcon(app.packageName)
                      .toBitmap(width = iconSizePx, height = iconSizePx)
                      .asImageBitmap()
                }

            ListItem(
                modifier =
                    Modifier.toggleable(
                        value = isSelected,
                        enabled = isEnabled,
                        onValueChange = { onToggle() },
                    ),
                headlineContent = { Text(app.name, fontWeight = FontWeight.SemiBold) },
                leadingContent = {
                  Image(
                      bitmap = icon,
                      contentDescription = null,
                      modifier = Modifier.size(iconSize),
                  )
                },
                supportingContent = {
                  Text(
                      app.packageName,
                      color = MaterialTheme.colorScheme.secondary,
                      fontSize = MaterialTheme.typography.bodySmall.fontSize,
                      letterSpacing = MaterialTheme.typography.bodySmall.letterSpacing,
                  )
                },
                trailingContent = {
                  Checkbox(
                      checked = isSelected,
                      enabled = isEnabled,
                      onCheckedChange = null,
                  )
                },
            )
            Lists.ItemDivider()
          }
        }
      }
    }
  }
}

@Composable
fun FusMenu(
    viewModel: SplitTunnelAppPickerViewModel,
    isMdmManaged: Boolean,
    onSwitchClick: (() -> Unit),
) {
  val expanded by viewModel.showHeaderMenu.collectAsState()
  val allowSelected by viewModel.allowSelected.collectAsState()

  DropdownMenu(
      expanded = expanded,
      onDismissRequest = { viewModel.showHeaderMenu.set(false) },
      modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer),
  ) {
    DropdownMenuItem(
        onClick = {
          viewModel.showHeaderMenu.set(false)
          onSwitchClick()
        },
        text =
            stringResource(
                if (allowSelected) R.string.switch_to_select_to_exclude
                else R.string.switch_to_select_to_include
            ),
    )
    if (!isMdmManaged) {
      DropdownMenuItem(
          onClick = {
            viewModel.showHeaderMenu.set(false)
            viewModel.onImportRequested()
          },
          text = stringResource(R.string.split_tunnel_import_list),
      )
      DropdownMenuItem(
          onClick = {
            viewModel.showHeaderMenu.set(false)
            viewModel.onExportRequested()
          },
          text = stringResource(R.string.split_tunnel_export_list),
      )
    }
  }
}

@Composable
fun SwitchAlertDialog(allowSelected: Boolean, onConfirm: (Boolean) -> Unit, onDismiss: (() -> Unit)) {
  var selectAll by rememberSaveable { mutableStateOf(false) }
  val switchString =
      stringResource(
          if (allowSelected) R.string.switch_to_select_to_exclude
          else R.string.switch_to_select_to_include
      )
  val switchDescription =
      stringResource(
          if (allowSelected)
              R.string.selected_apps_will_access_the_internet_directly_without_using_tailscale
          else R.string.selected_apps_will_access_tailscale
      )

  AlertDialog(
      title = { Text(text = "$switchString?") },
      text = {
        Column {
          Text(text = switchDescription)
          Row(
              modifier = Modifier.fillMaxWidth().padding(top = 12.dp).toggleable(
                  value = selectAll,
                  onValueChange = { selectAll = it },
              ),
              verticalAlignment = Alignment.CenterVertically,
          ) {
            Checkbox(checked = selectAll, onCheckedChange = null)
            Text(
                text = stringResource(R.string.select_all_apps_after_switching),
                modifier = Modifier.padding(start = 8.dp),
            )
          }
        }
      },
      onDismissRequest = onDismiss,
      confirmButton = { TextButton(onClick = { onConfirm(selectAll) }) { Text(text = switchString) } },
      dismissButton = {
        TextButton(onClick = onDismiss) { Text(text = stringResource(R.string.cancel)) }
      },
  )
}
