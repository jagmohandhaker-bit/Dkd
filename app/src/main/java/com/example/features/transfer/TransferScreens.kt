package com.example.features.transfer

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.transfer.BackupRestoreMode
import com.example.core.transfer.ExportFileFormat
import com.example.core.transfer.TransferModule
import com.example.core.utils.DateTimeHelper
import com.example.domain.models.DuplicateHandlingStrategy
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.ConfirmationDialog
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors

@Composable
fun ImportExportScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current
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
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var selectedModule by remember { mutableStateOf(TransferModule.PRODUCTS) }
  var selectedFormat by remember { mutableStateOf(ExportFileFormat.CSV) }
  var duplicateStrategy by remember { mutableStateOf(DuplicateHandlingStrategy.SKIP_DUPLICATES) }

  val importPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
      if (uri != null) {
        viewModel.importFromUri(uri, selectedModule, selectedFormat, duplicateStrategy)
      }
    }

  Column(modifier = Modifier.fillMaxSize().testTag("import_export_screen")) {
    DkdTopBar(
      title = "Import & Export Center",
      subtitle = "Offline CSV, Excel (.xlsx) & JSON",
      onNavigateBack = onNavigateBack,
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.widthIn(max = AppDimensions.MaxContentWidth)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
      ) {
        if (uiState.isBusy) {
          LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        if (!uiState.statusMessage.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.statusMessage!!,
            containerColor = semantic.successContainer,
            contentColor = semantic.success,
          )
        }
        if (!uiState.errorMessage.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.errorMessage!!,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.error,
          )
        }

        // Module Picker
        DkdSectionCard {
          Text("1. Choose Data Module", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            TransferModule.entries.forEach { mod ->
              FilterChip(
                selected = selectedModule == mod,
                onClick = { selectedModule = mod },
                label = { Text(mod.label) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("transfer_mod_${mod.name.lowercase()}"),
              )
            }
          }
          Spacer(modifier = Modifier.height(8.dp))
          Text("2. Choose File Format", style = MaterialTheme.typography.titleSmall)
          Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ExportFileFormat.entries.forEach { fmt ->
              FilterChip(
                selected = selectedFormat == fmt,
                onClick = { selectedFormat = fmt },
                label = { Text(fmt.label) },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("transfer_fmt_${fmt.name.lowercase()}"),
              )
            }
          }
        }

        // Export Card
        DkdSectionCard {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Download, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Export ${selectedModule.label}", style = MaterialTheme.typography.titleMedium)
          }
          Spacer(modifier = Modifier.height(8.dp))
          DkdPrimaryButton(
            text = "Generate ${selectedFormat.label} File",
            onClick = { viewModel.exportModule(selectedModule, selectedFormat) },
            enabled = !uiState.isBusy,
            testTag = "transfer_export_btn",
          )
          uiState.exportedFile?.let { file ->
            Spacer(modifier = Modifier.height(8.dp))
            Text("Saved locally: ${file.name}", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
            Spacer(modifier = Modifier.height(6.dp))
            DkdOutlinedButton(
              text = "Share Exported File",
              onClick = {
                context.startActivity(
                  container.pdfAndPrintService.createShareFileIntent(file, selectedFormat.mimeType, "Share ${file.name}")
                )
              },
              testTag = "transfer_share_exported_btn",
            )
          }
        }

        // Import Card
        DkdSectionCard {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.UploadFile, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Import ${selectedModule.label}", style = MaterialTheme.typography.titleMedium)
          }
          Spacer(modifier = Modifier.height(6.dp))
          if (!selectedModule.supportsImport) {
            Text(
              text = "${selectedModule.label} is export-only to safeguard ledger & stock balances. Use Encrypted Backup & Restore for full transaction snapshots.",
              style = MaterialTheme.typography.bodySmall,
              color = semantic.secondaryText,
            )
          } else {
            Text("Duplicate Handling", style = MaterialTheme.typography.labelLarge)
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              DuplicateHandlingStrategy.entries.forEach { st ->
                FilterChip(
                  selected = duplicateStrategy == st,
                  onClick = { duplicateStrategy = st },
                  label = { Text(st.label) },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                )
              }
            }
            Spacer(modifier = Modifier.height(8.dp))
            DkdPrimaryButton(
              text = "Pick ${selectedFormat.label} File & Import",
              onClick = { importPicker.launch(arrayOf("*/*")) },
              enabled = !uiState.isBusy,
              testTag = "transfer_import_btn",
            )
          }

          uiState.importSummary?.let { summary ->
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "Result (${summary.module.label}): ${summary.importedCount} added • ${summary.updatedCount} updated • ${summary.skippedCount} skipped",
              style = MaterialTheme.typography.titleSmall,
              color = semantic.success,
            )
            summary.errors.take(10).forEach { err ->
              Text("• $err", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
          }
        }
      }
    }
  }
}

@Composable
fun BackupRestoreScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current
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
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var createPassphrase by remember { mutableStateOf("") }
  var restorePassphrase by remember { mutableStateOf("") }
  var selectedBackupUri by remember { mutableStateOf<Uri?>(null) }
  var restoreMode by remember { mutableStateOf(BackupRestoreMode.COMPLETE_REPLACE) }
  var confirmRestore by remember { mutableStateOf(false) }

  val backupPicker =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
      if (uri != null) {
        selectedBackupUri = uri
        if (restorePassphrase.trim().length >= 4) {
          viewModel.inspectBackupUri(uri, restorePassphrase)
        }
      }
    }

  Column(modifier = Modifier.fillMaxSize().testTag("backup_restore_screen")) {
    DkdTopBar(
      title = "Encrypted Backup & Restore",
      subtitle = "AES-256-GCM Local .dkdbackup Archives",
      onNavigateBack = onNavigateBack,
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.widthIn(max = AppDimensions.MaxContentWidth)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
      ) {
        if (uiState.isBusy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        if (!uiState.statusMessage.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.statusMessage!!,
            containerColor = semantic.successContainer,
            contentColor = semantic.success,
          )
        }
        if (!uiState.errorMessage.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.errorMessage!!,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.error,
          )
        }

        // Create Backup
        DkdSectionCard {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Create Encrypted Backup", style = MaterialTheme.typography.titleMedium)
          }
          Spacer(modifier = Modifier.height(6.dp))
          DkdTextField(
            value = createPassphrase,
            onValueChange = { createPassphrase = it },
            label = "Encryption Passphrase (min 4 chars)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            testTag = "backup_create_passphrase_input",
          )
          Spacer(modifier = Modifier.height(8.dp))
          DkdPrimaryButton(
            text = "Create .dkdbackup Archive",
            onClick = { viewModel.createBackup(createPassphrase) },
            enabled = !uiState.isBusy && createPassphrase.trim().length >= 4,
            testTag = "backup_create_btn",
          )
          uiState.createdBackup?.let { created ->
            Spacer(modifier = Modifier.height(8.dp))
            Text(
              text = "Saved: ${created.file.name} (${created.preview.totalRecords} records, ${created.sizeBytes / 1024} KB)",
              style = MaterialTheme.typography.bodySmall,
              color = semantic.success,
            )
            Spacer(modifier = Modifier.height(6.dp))
            DkdOutlinedButton(
              text = "Share Backup File",
              onClick = {
                context.startActivity(
                  container.pdfAndPrintService.createShareFileIntent(
                    created.file,
                    "application/octet-stream",
                    "Share DKD Backup",
                  )
                )
              },
              testTag = "backup_share_btn",
            )
          }
        }

        // Restore Backup
        DkdSectionCard {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Backup, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text("Inspect & Restore Backup", style = MaterialTheme.typography.titleMedium)
          }
          Spacer(modifier = Modifier.height(6.dp))
          DkdTextField(
            value = restorePassphrase,
            onValueChange = { restorePassphrase = it },
            label = "Archive Passphrase",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            testTag = "backup_restore_passphrase_input",
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DkdOutlinedButton(
              text = "Pick .dkdbackup File",
              onClick = { backupPicker.launch(arrayOf("*/*")) },
              modifier = Modifier.weight(1f),
              testTag = "backup_pick_file_btn",
            )
            if (selectedBackupUri != null) {
              DkdOutlinedButton(
                text = "Verify",
                onClick = { viewModel.inspectBackupUri(selectedBackupUri!!, restorePassphrase) },
                modifier = Modifier.weight(1f),
                testTag = "backup_inspect_btn",
              )
            }
          }

          uiState.inspectedPreview?.let { preview ->
            Spacer(modifier = Modifier.height(10.dp))
            Text(
              text = "Archive Verified • Schema v${preview.schemaVersion} • ${preview.totalRecords} records (${DateTimeHelper.formatDateTimeIst(preview.createdAtMillis)})",
              style = MaterialTheme.typography.bodySmall,
              color = semantic.success,
              fontWeight = FontWeight.SemiBold,
            )
            Spacer(modifier = Modifier.height(6.dp))
            BackupRestoreMode.entries.forEach { mode ->
              FilterChip(
                selected = restoreMode == mode,
                onClick = { restoreMode = mode },
                label = { Text(mode.label) },
                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize(),
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            DkdPrimaryButton(
              text = "Restore Database Safely",
              onClick = { confirmRestore = true },
              enabled = !uiState.isBusy && selectedBackupUri != null,
              testTag = "backup_restore_execute_btn",
            )
          }
        }

        // Backup History
        DkdSectionCard {
          Text("Local Backup History (${uiState.backupHistory.size})", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          if (uiState.backupHistory.isEmpty()) {
            Text("No local backups recorded yet.", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
          } else {
            uiState.backupHistory.take(15).forEach { h ->
              Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text(h.fileName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                  Text(
                    "${DateTimeHelper.formatDateTimeIst(h.createdAt)} • ${h.sizeBytes / 1024} KB",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.secondaryText,
                  )
                }
                DkdStatusBadge(text = h.status)
              }
            }
          }
        }
      }
    }
  }

  if (confirmRestore && selectedBackupUri != null) {
    ConfirmationDialog(
      title = "Restore Encrypted Backup?",
      message = "An automatic pre-restore safety backup will be created first before applying '${restoreMode.label}'.",
      confirmLabel = "Restore Now",
      onConfirm = {
        confirmRestore = false
        viewModel.restoreBackupUri(selectedBackupUri!!, restorePassphrase, restoreMode)
      },
      onDismiss = { confirmRestore = false },
    )
  }
}
