package com.example.features.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.security.AdminConfigRegistry
import com.example.core.security.AdminControlGroup
import com.example.core.security.AdminControlSpec
import com.example.core.security.AdminControlType
import com.example.core.utils.DateTimeHelper
import com.example.features.transfer.TransferAndAdminViewModel
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.ConfirmationDialog
import com.example.ui.components.DkdSearchBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors

@Composable
fun AdminControlPanelScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)
  val viewModel: TransferAndAdminViewModel =
    viewModel(
      factory =
        TransferAndAdminViewModel.Factory(
          appContext = container.appContext,
          database = container.database,
          transferService = container.backupAndTransferService,
          settingsRepo = container.settingsRepository,
          productRepo = container.productRepository,
          customerRepo = container.customerRepository,
          securityManager = container.appSecurityManager,
        )
    )
  LaunchedEffect(Unit) { viewModel.loadAdminPanel() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var selectedTab by remember { mutableIntStateOf(0) }
  var selectedGroup by remember { mutableStateOf<AdminControlGroup?>(null) }
  var query by remember { mutableStateOf("") }
  var editingControl by remember { mutableStateOf<AdminControlSpec?>(null) }
  var confirmResetAll by remember { mutableStateOf(false) }

  val filteredControls =
    remember(selectedGroup, query) {
      AdminConfigRegistry.controls.filter { spec ->
        (selectedGroup == null || spec.group == selectedGroup) &&
          (query.isBlank() ||
            spec.title.contains(query, ignoreCase = true) ||
            spec.subtitle.contains(query, ignoreCase = true) ||
            spec.key.contains(query, ignoreCase = true))
      }
    }

  Column(modifier = Modifier.fillMaxSize().testTag("admin_control_panel_screen")) {
    DkdTopBar(
      title = "Admin Control Panel",
      subtitle = "${AdminConfigRegistry.controls.size} Controls, Audit & Maintenance",
      onNavigateBack = onNavigateBack,
    )

    TabRow(selectedTabIndex = selectedTab) {
      Tab(
        selected = selectedTab == 0,
        onClick = { selectedTab = 0 },
        text = { Text("Controls (${AdminConfigRegistry.controls.size})") },
        modifier = Modifier.testTag("admin_tab_controls"),
      )
      Tab(
        selected = selectedTab == 1,
        onClick = { selectedTab = 1 },
        text = { Text("Audit Log") },
        modifier = Modifier.testTag("admin_tab_audit"),
      )
      Tab(
        selected = selectedTab == 2,
        onClick = { selectedTab = 2 },
        text = { Text("Deleted (${uiState.deletedRecords.size})") },
        modifier = Modifier.testTag("admin_tab_deleted"),
      )
    }

    if (!uiState.statusMessage.isNullOrBlank()) {
      Box(modifier = Modifier.padding(horizontal = AppDimensions.SpaceMd, vertical = 6.dp)) {
        DkdStatusBadge(
          text = uiState.statusMessage!!,
          containerColor = semantic.successContainer,
          contentColor = semantic.success,
        )
      }
    }
    if (!uiState.errorMessage.isNullOrBlank()) {
      Box(modifier = Modifier.padding(horizontal = AppDimensions.SpaceMd, vertical = 6.dp)) {
        DkdStatusBadge(
          text = uiState.errorMessage!!,
          containerColor = MaterialTheme.colorScheme.errorContainer,
          contentColor = MaterialTheme.colorScheme.error,
        )
      }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      when (selectedTab) {
        0 -> {
          LazyColumn(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            contentPadding = PaddingValues(AppDimensions.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
          ) {
            item {
              DkdSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search ${AdminConfigRegistry.controls.size} admin settings...",
                testTag = "admin_search_input",
              )
              Spacer(modifier = Modifier.height(6.dp))
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                FilterChip(
                  selected = selectedGroup == null,
                  onClick = { selectedGroup = null },
                  label = { Text("All") },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                )
                AdminControlGroup.entries.forEach { grp ->
                  FilterChip(
                    selected = selectedGroup == grp,
                    onClick = { selectedGroup = grp },
                    label = { Text(grp.label) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  )
                }
              }
              Spacer(modifier = Modifier.height(6.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DkdOutlinedButton(
                  text = "Optimize SQLite (VACUUM)",
                  onClick = { viewModel.vacuumDatabase() },
                  modifier = Modifier.weight(1f),
                  testTag = "admin_vacuum_btn",
                )
                DkdOutlinedButton(
                  text = "Reset Defaults",
                  onClick = { confirmResetAll = true },
                  modifier = Modifier.weight(1f),
                  testTag = "admin_reset_defaults_btn",
                )
              }
            }

            items(filteredControls, key = { it.key }) { spec ->
              val currentVal = uiState.adminSettings[spec.key] ?: spec.defaultValue
              DkdSectionCard {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text("${spec.group.label} • ${spec.title}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Text(spec.subtitle, style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
                  }
                  when (spec.type) {
                    AdminControlType.TOGGLE -> {
                      val checked = currentVal.equals("true", ignoreCase = true)
                      Switch(
                        checked = checked,
                        onCheckedChange = { viewModel.updateAdminSetting(spec.key, it.toString()) },
                        modifier = Modifier.testTag("admin_ctrl_${spec.key}"),
                      )
                    }
                    AdminControlType.CHOICE,
                    AdminControlType.TEXT,
                    AdminControlType.NUMBER -> {
                      TextButton(
                        onClick = { editingControl = spec },
                        modifier = Modifier.testTag("admin_ctrl_${spec.key}"),
                      ) {
                        Text(currentVal.ifBlank { "(Set)" })
                      }
                    }
                  }
                }
              }
            }
          }
        }

        1 -> {
          LazyColumn(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            contentPadding = PaddingValues(AppDimensions.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          ) {
            if (uiState.auditLogs.isEmpty()) {
              item {
                EmptyStatePanel(
                  icon = Icons.Outlined.History,
                  title = "No Audit Entries Yet",
                  message = "Financial actions, settings updates, backups, and stock adjustments appear here.",
                )
              }
            } else {
              items(uiState.auditLogs, key = { it.id }) { log ->
                DkdSectionCard {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Text(log.operationType, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Text(
                      DateTimeHelper.formatDateTimeIst(log.createdAtMillis),
                      style = MaterialTheme.typography.labelSmall,
                      color = semantic.secondaryText,
                    )
                  }
                  Spacer(modifier = Modifier.height(2.dp))
                  Text(log.summary, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
                  if (!log.newValue.isNullOrBlank()) {
                    Text(
                      text = "Detail: ${log.newValue}",
                      style = MaterialTheme.typography.labelSmall,
                      color = semantic.secondaryText,
                    )
                  }
                }
              }
            }
          }
        }

        2 -> {
          LazyColumn(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            contentPadding = PaddingValues(AppDimensions.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          ) {
            if (uiState.deletedRecords.isEmpty()) {
              item {
                EmptyStatePanel(
                  icon = Icons.Outlined.DeleteOutline,
                  title = "No Deleted Records",
                  message = "Soft-deleted products and customers appear here for safe offline recovery.",
                )
              }
            } else {
              items(uiState.deletedRecords, key = { it.id }) { snap ->
                DkdSectionCard {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Column(modifier = Modifier.weight(1f)) {
                      Text("${snap.entityType.uppercase()} #${snap.entityId}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                      Text(
                        "Deleted: ${DateTimeHelper.formatDateTimeIst(snap.deletedAtMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = semantic.secondaryText,
                      )
                      if (!snap.reason.isNullOrBlank()) {
                        Text("Reason: ${snap.reason}", style = MaterialTheme.typography.bodySmall)
                      }
                    }
                    if (snap.entityType == "products" || snap.entityType == "customers") {
                      TextButton(
                        onClick = { viewModel.restoreDeletedRecord(snap) },
                        modifier = Modifier.testTag("restore_deleted_${snap.id}"),
                      ) {
                        Text("Restore")
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  editingControl?.let { spec ->
    var value by remember(spec.key) { mutableStateOf(uiState.adminSettings[spec.key] ?: spec.defaultValue) }
    AlertDialog(
      onDismissRequest = { editingControl = null },
      title = { Text(spec.title) },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(spec.subtitle, style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
          if (spec.type == AdminControlType.CHOICE && spec.choices.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              spec.choices.forEach { choice ->
                FilterChip(
                  selected = value == choice,
                  onClick = { value = choice },
                  label = { Text(choice) },
                  modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
                )
              }
            }
          } else {
            DkdTextField(
              value = value,
              onValueChange = { value = it },
              label = "Value",
              keyboardOptions =
                KeyboardOptions(
                  keyboardType = if (spec.type == AdminControlType.NUMBER) KeyboardType.Number else KeyboardType.Text
                ),
              testTag = "admin_edit_value_input",
            )
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.updateAdminSetting(spec.key, value.trim())
            editingControl = null
          },
          modifier = Modifier.testTag("admin_edit_save_btn"),
        ) {
          Text("Save")
        }
      },
      dismissButton = { TextButton(onClick = { editingControl = null }) { Text("Cancel") } },
    )
  }

  if (confirmResetAll) {
    ConfirmationDialog(
      title = "Reset All 64 Controls?",
      message = "Restores every admin configuration setting back to its factory default.",
      confirmLabel = "Reset All",
      onConfirm = {
        confirmResetAll = false
        viewModel.saveAllAdminDefaultsReset()
      },
      onDismiss = { confirmResetAll = false },
    )
  }
}
