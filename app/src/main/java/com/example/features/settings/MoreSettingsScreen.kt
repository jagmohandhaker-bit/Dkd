package com.example.features.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CurrencyRupee
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ImportExport
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.constants.AppConstants
import com.example.domain.models.ThemeMode
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTopBar
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors

@Composable
fun MoreSettingsScreen(
  container: AppContainer,
  onEditBusinessProfile: () -> Unit,
  onOpenParties: () -> Unit = {},
  onOpenUdhaarRecovery: () -> Unit = {},
  onOpenReminderHub: () -> Unit = {},
  onOpenPurchases: () -> Unit = {},
  onOpenPayments: () -> Unit = {},
  onOpenExpenses: () -> Unit = {},
  onOpenCashbookDaybook: () -> Unit = {},
  onOpenInvoiceList: () -> Unit = {},
  onOpenProducts: () -> Unit = {},
  onOpenCategories: () -> Unit = {},
  onOpenUnits: () -> Unit = {},
  onOpenBarcodeStudio: () -> Unit = {},
  onOpenBusinessTaxSettings: () -> Unit = {},
  onOpenImportExport: () -> Unit = {},
  onOpenBackupRestore: () -> Unit = {},
  onOpenSecuritySettings: () -> Unit = {},
  onOpenAdminPanel: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val viewModel: SettingsViewModel =
    viewModel(
      factory =
        SettingsViewModel.Factory(
          observeBusinessProfileUseCase = container.observeBusinessProfileUseCase,
          repository = container.businessProfileRepository,
          localPreferences = container.localPreferences,
          securityFoundation = container.securityFoundation,
        )
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  Column(modifier = modifier.fillMaxSize().testTag("more_settings_screen")) {
    DkdTopBar(
      title = "More & Settings",
      subtitle = "Modules, GST, Backup & Admin Panel",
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
        // Business Profile Summary + Edit
        DkdSectionCard {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          ) {
            Icon(
              imageVector = Icons.Outlined.Business,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(text = "Business Profile", style = MaterialTheme.typography.titleMedium)
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          val profile = uiState.businessProfile
          if (profile != null) {
            Text(text = profile.businessName, style = MaterialTheme.typography.titleLarge)
            Text(
              text = "${profile.ownerName} • +91 ${profile.phone}",
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.secondaryText,
            )
            if (!profile.gstin.isNullOrBlank()) {
              Text(
                text = "GSTIN: ${profile.gstin}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
              )
            }
          } else {
            Text(
              text = "No business profile saved yet.",
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.secondaryText,
            )
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          DkdOutlinedButton(
            text = "Edit Business Profile",
            onClick = onEditBusinessProfile,
            testTag = "settings_edit_business_button",
          )
        }

        // Accounting, Parties & Udhaar Modules
        DkdSectionCard {
          Text("Parties, Udhaar & Accounting", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(4.dp))
          SettingsNavRow(Icons.Outlined.People, "Customers & Suppliers", "Ledgers, credit limits & party balances", "nav_tile_parties", onOpenParties)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.CurrencyRupee, "Udhaar Recovery Center", "Overdue dues, collection & ageing", "nav_tile_udhaar", onOpenUdhaarRecovery)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.NotificationsActive, "Smart Payment Reminders", "Follow-up rules, quiet hours & logs", "nav_tile_reminders", onOpenReminderHub)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.AutoMirrored.Outlined.ReceiptLong, "Invoices & Sales Returns", "All GST/Non-GST bills & returns", "nav_tile_invoices", onOpenInvoiceList)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.ShoppingBag, "Purchases & Supplier Returns", "Inward stock bills & supplier dues", "nav_tile_purchases", onOpenPurchases)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.Payments, "Payments & Receipts", "Cash/UPI/Bank entries & reversals", "nav_tile_payments", onOpenPayments)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.Receipt, "Expenses", "Operating expense categories & entries", "nav_tile_expenses", onOpenExpenses)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.AutoMirrored.Outlined.MenuBook, "Cashbook & Daybook", "Daily inflow/outflow & voucher journal", "nav_tile_cashbook", onOpenCashbookDaybook)
        }

        // Catalog & Barcode Modules
        DkdSectionCard {
          Text("Catalog, Units & Barcode", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(4.dp))
          SettingsNavRow(Icons.Outlined.Inventory2, "Products Catalog", "Prices, GST slabs, batches & stock", "nav_tile_products", onOpenProducts)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.Category, "Categories", "Group products & view stock valuation", "nav_tile_categories", onOpenCategories)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.Straighten, "Units & Custom Units", "11 built-in units & custom codes", "nav_tile_units", onOpenUnits)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.QrCode2, "Barcode Label Studio", "Generate EAN-13/Code128/QR label sheets", "nav_tile_barcode_studio", onOpenBarcodeStudio)
        }

        // System, Backup & Admin Controls
        DkdSectionCard {
          Text("Configuration, Backup & Security", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(4.dp))
          SettingsNavRow(Icons.Outlined.Settings, "Business, GST & Invoice Rules", "GSTIN, prefixes, negative stock & round-off", "nav_tile_biz_tax", onOpenBusinessTaxSettings)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.ImportExport, "Import & Export Center", "Offline CSV, Excel (.xlsx) & JSON", "nav_tile_import_export", onOpenImportExport)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.Backup, "Encrypted Backup & Restore", "AES-256-GCM local .dkdbackup snapshots", "nav_tile_backup", onOpenBackupRestore)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.Security, "Security & App Lock", "4-6 digit PIN, Biometrics & Privacy", "nav_tile_security", onOpenSecuritySettings)
          HorizontalDivider(color = semantic.cardBorder)
          SettingsNavRow(Icons.Outlined.AdminPanelSettings, "Admin Control Panel (64 Controls)", "Fine-grained controls, Audit Log & VACUUM", "nav_tile_admin", onOpenAdminPanel)
        }

        // Theme Mode Switcher
        DkdSectionCard {
          Text(text = "Appearance", style = MaterialTheme.typography.titleMedium)
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "Switch between System, Light, and Dark themes across the entire app.",
            style = MaterialTheme.typography.bodySmall,
            color = semantic.secondaryText,
          )
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          ) {
            ThemeOptionChip(
              label = "System",
              icon = Icons.Outlined.PhoneAndroid,
              selected = uiState.preferences.themeMode == ThemeMode.SYSTEM,
              testTag = "theme_option_system",
              onClick = { viewModel.setThemeMode(ThemeMode.SYSTEM) },
              modifier = Modifier.weight(1f),
            )
            ThemeOptionChip(
              label = "Light",
              icon = Icons.Outlined.LightMode,
              selected = uiState.preferences.themeMode == ThemeMode.LIGHT,
              testTag = "theme_option_light",
              onClick = { viewModel.setThemeMode(ThemeMode.LIGHT) },
              modifier = Modifier.weight(1f),
            )
            ThemeOptionChip(
              label = "Dark",
              icon = Icons.Outlined.DarkMode,
              selected = uiState.preferences.themeMode == ThemeMode.DARK,
              testTag = "theme_option_dark",
              onClick = { viewModel.setThemeMode(ThemeMode.DARK) },
              modifier = Modifier.weight(1f),
            )
          }
        }

        // Local Database & Storage Diagnostics
        DkdSectionCard {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          ) {
            Icon(
              imageVector = Icons.Outlined.Storage,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(text = "Offline SQLite & Security Status", style = MaterialTheme.typography.titleMedium)
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          DiagnosticRow(label = "Network Access", value = "Disabled (100% Offline)")
          DiagnosticRow(
            label = "PIN App Lock",
            value = if (uiState.preferences.pinLockEnabled) "Enabled" else "Off (Tap Security above to enable)",
          )
          DiagnosticRow(label = "Encrypted Backups", value = "AES-256-GCM (.dkdbackup)")
          uiState.diagnostics?.let { diag ->
            DiagnosticRow(label = "Schema Version", value = "v${diag.databaseVersion}")
            DiagnosticRow(label = "Provisioned Tables", value = "${diag.tableCount} tables")
            DiagnosticRow(label = "Database File", value = diag.databaseFilePath.substringAfterLast('/'))
          }
          DiagnosticRow(
            label = "Currency & Region",
            value = "${AppConstants.DEFAULT_CURRENCY_CODE} (${AppConstants.DEFAULT_CURRENCY_SYMBOL}) • ${AppConstants.DEFAULT_COUNTRY}",
          )
          DiagnosticRow(label = "Timezone", value = AppConstants.DEFAULT_TIMEZONE)
        }

        // Developer & App Identity Footer
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = AppDimensions.SpaceSm),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          DkdStatusBadge(text = AppConstants.APP_NAME, icon = Icons.Outlined.Edit)
          Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
          Text(
            text = "${AppConstants.APP_TAGLINE} • v1.0",
            style = MaterialTheme.typography.bodySmall,
            color = semantic.secondaryText,
          )
          Text(
            text = AppConstants.DEVELOPER_CREDIT,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

@Composable
private fun SettingsNavRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  testTag: String,
  onClick: () -> Unit,
) {
  val semantic = LocalDkdSemanticColors.current
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onClick)
        .padding(vertical = 10.dp)
        .testTag(testTag),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
  ) {
    Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
    }
    Icon(
      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = "Open $title",
      tint = semantic.secondaryText,
    )
  }
}

@Composable
private fun ThemeOptionChip(
  label: String,
  icon: ImageVector,
  selected: Boolean,
  testTag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalDkdSemanticColors.current
  Surface(
    selected = selected,
    onClick = onClick,
    modifier = modifier.minimumInteractiveComponentSize().testTag(testTag),
    shape = RoundedCornerShape(AppDimensions.ButtonCornerRadius),
    color =
      if (selected) MaterialTheme.colorScheme.primaryContainer
      else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
    border =
      BorderStroke(
        width = if (selected) 1.5.dp else 1.dp,
        color = if (selected) MaterialTheme.colorScheme.primary else semantic.cardBorder,
      ),
  ) {
    Column(
      modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = label,
        tint =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.size(20.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color =
          if (selected) MaterialTheme.colorScheme.primary
          else MaterialTheme.colorScheme.onSurface,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      )
    }
  }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
  val semantic = LocalDkdSemanticColors.current
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = label, style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
    Text(
      text = value,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.SemiBold,
    )
  }
}
