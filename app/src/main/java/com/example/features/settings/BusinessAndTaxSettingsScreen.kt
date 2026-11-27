package com.example.features.settings

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.app.AppContainer
import com.example.core.errors.AppResult
import com.example.domain.models.BusinessSettings
import com.example.domain.models.BusinessTaxSettings
import com.example.domain.models.InvoiceSettings
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import kotlinx.coroutines.launch

@Composable
fun BusinessAndTaxSettingsScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)
  val scope = rememberCoroutineScope()
  val semantic = LocalDkdSemanticColors.current

  var bizSettings by remember { mutableStateOf(BusinessSettings()) }
  var taxSettings by remember { mutableStateOf(BusinessTaxSettings()) }
  var invSettings by remember { mutableStateOf(InvoiceSettings()) }

  var gstin by remember { mutableStateOf("") }
  var stateCode by remember { mutableStateOf("") }
  var stateName by remember { mutableStateOf("") }
  var invoicePrefix by remember { mutableStateOf("DKD-") }
  var nextInvoiceNum by remember { mutableStateOf("1") }
  var quotationPrefix by remember { mutableStateOf("QTN-") }
  var purchasePrefix by remember { mutableStateOf("PUR-") }
  var defaultTerms by remember { mutableStateOf("") }
  var defaultNotes by remember { mutableStateOf("") }

  var statusMsg by remember { mutableStateOf<String?>(null) }
  var errorMsg by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(Unit) {
    (container.settingsRepository.getBusinessSettings() as? AppResult.Success)?.data?.let { bizSettings = it }
    (container.settingsRepository.getBusinessTaxSettings() as? AppResult.Success)?.data?.let {
      taxSettings = it
      gstin = it.gstin.orEmpty()
      stateCode = it.stateCode.orEmpty()
      stateName = it.stateName.orEmpty()
    }
    (container.settingsRepository.getInvoiceSettings() as? AppResult.Success)?.data?.let {
      invSettings = it
      invoicePrefix = it.invoicePrefix
      nextInvoiceNum = it.nextInvoiceNumber.toString()
      quotationPrefix = it.quotationPrefix
      purchasePrefix = it.purchasePrefix
      defaultTerms = it.defaultTerms
      defaultNotes = it.defaultNotes
    }
  }

  Column(modifier = Modifier.fillMaxSize().testTag("business_tax_settings_screen")) {
    DkdTopBar(
      title = "Business, GST & Invoice Settings",
      subtitle = "Tax Rules, Numbering & Inventory Controls",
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
        statusMsg?.let {
          DkdStatusBadge(text = it, containerColor = semantic.successContainer, contentColor = semantic.success)
        }
        errorMsg?.let {
          DkdStatusBadge(
            text = it,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.error,
          )
        }

        DkdSectionCard {
          Text("Business & Inventory Rules", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          ToggleSettingRow(
            title = "Allow Negative Stock Billing",
            subtitle = "Permit finalizing sales even if stock reaches zero",
            checked = bizSettings.allowNegativeStock,
            onCheckedChange = { bizSettings = bizSettings.copy(allowNegativeStock = it) },
          )
          ToggleSettingRow(
            title = "Tax-Inclusive Price Default",
            subtitle = "Treat new product selling prices as GST-inclusive",
            checked = bizSettings.defaultGstInclusive,
            onCheckedChange = { bizSettings = bizSettings.copy(defaultGstInclusive = it) },
          )
          ToggleSettingRow(
            title = "Low Stock Dashboard Alerts",
            subtitle = "Highlight items below minimum threshold",
            checked = bizSettings.lowStockAlertEnabled,
            onCheckedChange = { bizSettings = bizSettings.copy(lowStockAlertEnabled = it) },
          )
          ToggleSettingRow(
            title = "Auto Round-Off Invoice Totals",
            subtitle = "Round grand totals to nearest Rupee",
            checked = bizSettings.enableRoundOff,
            onCheckedChange = { bizSettings = bizSettings.copy(enableRoundOff = it) },
          )
        }

        DkdSectionCard {
          Text("GST & Tax Settings", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          ToggleSettingRow(
            title = "GST Registered Business",
            subtitle = "Enable CGST/SGST/IGST breakup on invoices",
            checked = taxSettings.isGstRegistered,
            onCheckedChange = { taxSettings = taxSettings.copy(isGstRegistered = it) },
          )
          if (taxSettings.isGstRegistered) {
            Spacer(modifier = Modifier.height(6.dp))
            DkdTextField(
              value = gstin,
              onValueChange = { gstin = it.uppercase() },
              label = "GSTIN (15 chars)",
              testTag = "tax_gstin_input",
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              DkdTextField(
                value = stateCode,
                onValueChange = { stateCode = it },
                label = "State Code",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(0.4f),
              )
              DkdTextField(
                value = stateName,
                onValueChange = { stateName = it },
                label = "State Name",
                modifier = Modifier.weight(0.6f),
              )
            }
          }
          ToggleSettingRow(
            title = "Composition Scheme",
            subtitle = "Issue Bill of Supply without charging output GST",
            checked = taxSettings.compositionScheme,
            onCheckedChange = { taxSettings = taxSettings.copy(compositionScheme = it) },
          )
          ToggleSettingRow(
            title = "Enable Additional Cess",
            subtitle = "Support Cess rates on applicable products",
            checked = taxSettings.cessEnabled,
            onCheckedChange = { taxSettings = taxSettings.copy(cessEnabled = it) },
          )
        }

        DkdSectionCard {
          Text("Invoice Numbering & Terms", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DkdTextField(
              value = invoicePrefix,
              onValueChange = { invoicePrefix = it },
              label = "Sales Prefix",
              modifier = Modifier.weight(1f),
            )
            DkdTextField(
              value = nextInvoiceNum,
              onValueChange = { if (it.all { c -> c.isDigit() }) nextInvoiceNum = it },
              label = "Next Invoice #",
              keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
              modifier = Modifier.weight(1f),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DkdTextField(
              value = quotationPrefix,
              onValueChange = { quotationPrefix = it },
              label = "Quotation Prefix",
              modifier = Modifier.weight(1f),
            )
            DkdTextField(
              value = purchasePrefix,
              onValueChange = { purchasePrefix = it },
              label = "Purchase Prefix",
              modifier = Modifier.weight(1f),
            )
          }
          Spacer(modifier = Modifier.height(6.dp))
          DkdTextField(
            value = defaultTerms,
            onValueChange = { defaultTerms = it },
            label = "Default Terms & Conditions",
            singleLine = false,
          )
          Spacer(modifier = Modifier.height(6.dp))
          DkdTextField(
            value = defaultNotes,
            onValueChange = { defaultNotes = it },
            label = "Default Footer Note",
          )
          ToggleSettingRow(
            title = "Show HSN Column on Bills",
            subtitle = "Print HSN code per line item on PDFs",
            checked = invSettings.showHsnColumn,
            onCheckedChange = { invSettings = invSettings.copy(showHsnColumn = it) },
          )
        }

        DkdPrimaryButton(
          text = "Save Business, Tax & Invoice Settings",
          onClick = {
            statusMsg = null
            errorMsg = null
            scope.launch {
              val r1 = container.settingsRepository.updateBusinessSettings(bizSettings)
              val r2 =
                container.settingsRepository.updateBusinessTaxSettings(
                  taxSettings.copy(
                    gstin = gstin.trim().takeIf { it.isNotEmpty() },
                    stateCode = stateCode.trim().takeIf { it.isNotEmpty() },
                    stateName = stateName.trim().takeIf { it.isNotEmpty() },
                  )
                )
              val r3 =
                container.settingsRepository.updateInvoiceSettings(
                  invSettings.copy(
                    invoicePrefix = invoicePrefix.ifBlank { "DKD-" },
                    nextInvoiceNumber = nextInvoiceNum.toLongOrNull()?.coerceAtLeast(1L) ?: 1L,
                    quotationPrefix = quotationPrefix.ifBlank { "QTN-" },
                    purchasePrefix = purchasePrefix.ifBlank { "PUR-" },
                    defaultTerms = defaultTerms,
                    defaultNotes = defaultNotes,
                  )
                )
              val failed = listOf(r1, r2, r3).filterIsInstance<AppResult.Failure>().firstOrNull()
              if (failed != null) {
                errorMsg = failed.error.userMessage
              } else {
                statusMsg = "Saved all business, GST & invoice settings"
              }
            }
          },
          testTag = "save_business_tax_settings_btn",
        )
      }
    }
  }
}

@Composable
private fun ToggleSettingRow(
  title: String,
  subtitle: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalDkdSemanticColors.current.secondaryText)
    }
    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}
