package com.example.app.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.app.AppContainer
import com.example.domain.models.ReportKind
import com.example.features.admin.AdminControlPanelScreen
import com.example.features.barcode.BarcodeScannerScreen
import com.example.features.barcode.BarcodeStudioScreen
import com.example.features.billing.BillingScreen
import com.example.features.billing.InvoiceDetailScreen
import com.example.features.billing.InvoiceListScreen
import com.example.features.billing.SalesReturnsScreen
import com.example.features.dashboard.HomeDashboardScreen
import com.example.features.expenses.ExpensesScreen
import com.example.features.inventory.InventoryScreen
import com.example.features.onboarding.BusinessSetupScreen
import com.example.features.onboarding.OnboardingScreen
import com.example.features.parties.CustomerDetailScreen
import com.example.features.parties.PartiesScreen
import com.example.features.parties.SupplierDetailScreen
import com.example.features.payments.CashbookDaybookScreen
import com.example.features.payments.PaymentsScreen
import com.example.features.products.CategoriesScreen
import com.example.features.products.ProductDetailScreen
import com.example.features.products.ProductFormScreen
import com.example.features.products.ProductsScreen
import com.example.features.products.UnitsScreen
import com.example.features.purchases.PurchaseDetailScreen
import com.example.features.purchases.PurchaseFormScreen
import com.example.features.purchases.PurchasesScreen
import com.example.features.reminders.ReminderHubScreen
import com.example.features.reports.ReportViewerScreen
import com.example.features.reports.ReportsScreen
import com.example.features.security.SecurityLockGate
import com.example.features.security.SecuritySettingsScreen
import com.example.features.settings.BusinessAndTaxSettingsScreen
import com.example.features.settings.EditBusinessProfileScreen
import com.example.features.settings.MoreSettingsScreen
import com.example.features.splash.SplashScreen
import com.example.features.transfer.BackupRestoreScreen
import com.example.features.transfer.ImportExportScreen
import com.example.features.udhaar.UdhaarAnalyticsScreen
import com.example.features.udhaar.UdhaarRecoveryScreen

@Composable
fun DkdBillingRoot(
  container: AppContainer,
  navController: NavHostController = rememberNavController(),
  startDestination: String = AppRoutes.SPLASH,
) {
  val backStackEntry by navController.currentBackStackEntryAsState()
  val currentRoute = backStackEntry?.destination?.route
  val showMainNav = currentRoute in MainNavTab.bottomRoutes

  fun navigateToTab(route: String) {
    navController.navigate(route) {
      popUpTo(navController.graph.findStartDestination().id) {
        saveState = true
      }
      launchSingleTop = true
      restoreState = true
    }
  }

  SecurityLockGate(container = container) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
      val useNavigationRail = maxWidth >= 600.dp

      Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
          if (showMainNav && !useNavigationRail) {
            NavigationBar(
              containerColor = MaterialTheme.colorScheme.surface,
              windowInsets = WindowInsets.navigationBars,
              modifier = Modifier.testTag("main_bottom_navigation"),
            ) {
              MainNavTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationBarItem(
                  selected = selected,
                  onClick = { navigateToTab(tab.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label,
                    )
                  },
                  label = { Text(tab.label, maxLines = 1) },
                  colors =
                    NavigationBarItemDefaults.colors(
                      selectedIconColor = MaterialTheme.colorScheme.primary,
                      selectedTextColor = MaterialTheme.colorScheme.primary,
                      indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                  modifier = Modifier.testTag(tab.testTag),
                )
              }
            }
          }
        },
      ) { innerPadding ->
        Row(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
          if (showMainNav && useNavigationRail) {
            NavigationRail(
              containerColor = MaterialTheme.colorScheme.surface,
              modifier = Modifier.testTag("main_navigation_rail"),
            ) {
              MainNavTab.entries.forEach { tab ->
                val selected = currentRoute == tab.route
                NavigationRailItem(
                  selected = selected,
                  onClick = { navigateToTab(tab.route) },
                  icon = {
                    Icon(
                      imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                      contentDescription = tab.label,
                    )
                  },
                  label = { Text(tab.label) },
                  colors =
                    NavigationRailItemDefaults.colors(
                      selectedIconColor = MaterialTheme.colorScheme.primary,
                      selectedTextColor = MaterialTheme.colorScheme.primary,
                      indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                  modifier = Modifier.testTag(tab.testTag),
                )
              }
            }
          }

          NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.weight(1f).fillMaxSize(),
          ) {
            composable(AppRoutes.SPLASH) {
              SplashScreen(
                container = container,
                onNavigateToOnboarding = {
                  navController.navigate(AppRoutes.ONBOARDING) {
                    popUpTo(AppRoutes.SPLASH) { inclusive = true }
                  }
                },
                onNavigateToHome = {
                  navController.navigate(AppRoutes.HOME) {
                    popUpTo(AppRoutes.SPLASH) { inclusive = true }
                  }
                },
              )
            }

            composable(AppRoutes.ONBOARDING) {
              OnboardingScreen(
                onContinueToBusinessSetup = {
                  navController.navigate(AppRoutes.BUSINESS_SETUP)
                }
              )
            }

            composable(AppRoutes.BUSINESS_SETUP) {
              BusinessSetupScreen(
                container = container,
                onNavigateBack = { navController.popBackStack() },
                onSetupComplete = {
                  navController.navigate(AppRoutes.HOME) {
                    popUpTo(AppRoutes.ONBOARDING) { inclusive = true }
                  }
                },
              )
            }

            composable(AppRoutes.HOME) {
              HomeDashboardScreen(
                container = container,
                onOpenBilling = { navigateToTab(AppRoutes.BILLING) },
                onOpenInventory = { navigateToTab(AppRoutes.INVENTORY) },
                onOpenReports = { navigateToTab(AppRoutes.REPORTS) },
                onEditBusinessProfile = { navController.navigate(AppRoutes.EDIT_BUSINESS_PROFILE) },
                onOpenAddProduct = { navController.navigate(AppRoutes.productForm()) },
                onOpenNewPurchase = { navController.navigate(AppRoutes.purchaseForm()) },
                onOpenUdhaarRecovery = { navController.navigate(AppRoutes.UDHAAR_RECOVERY) },
                onOpenScanner = { navController.navigate(AppRoutes.barcodeScanner(openProductsOnScan = true)) },
                onOpenExpenses = { navController.navigate(AppRoutes.EXPENSES) },
                onOpenInvoiceDetail = { id -> navController.navigate(AppRoutes.invoiceDetail(id)) },
                onOpenProductDetail = { id -> navController.navigate(AppRoutes.productDetail(id)) },
              )
            }

            composable(AppRoutes.BILLING) { entry ->
              val scannedBarcode by entry.savedStateHandle.getStateFlow<String?>("scanned_barcode", null).collectAsStateWithLifecycle()
              BillingScreen(
                container = container,
                scannedBarcode = scannedBarcode,
                onClearScannedBarcode = { entry.savedStateHandle["scanned_barcode"] = null },
                onOpenScanner = { navController.navigate(AppRoutes.barcodeScanner()) },
                onOpenInvoiceList = { navController.navigate(AppRoutes.INVOICE_LIST) },
                onOpenAddCustomer = { navController.navigate(AppRoutes.parties(0)) },
                onInvoiceSaved = { id -> navController.navigate(AppRoutes.invoiceDetail(id)) },
              )
            }

            composable(
              route = AppRoutes.BILLING_EDIT,
              arguments = listOf(navArgument("invoiceId") { type = NavType.LongType }),
            ) { entry ->
              val invoiceId = entry.arguments?.getLong("invoiceId") ?: 0L
              val scannedBarcode by entry.savedStateHandle.getStateFlow<String?>("scanned_barcode", null).collectAsStateWithLifecycle()
              BillingScreen(
                container = container,
                editInvoiceId = invoiceId,
                scannedBarcode = scannedBarcode,
                onClearScannedBarcode = { entry.savedStateHandle["scanned_barcode"] = null },
                onOpenScanner = { navController.navigate(AppRoutes.barcodeScanner()) },
                onOpenInvoiceList = { navController.navigate(AppRoutes.INVOICE_LIST) },
                onOpenAddCustomer = { navController.navigate(AppRoutes.parties(0)) },
                onInvoiceSaved = { id ->
                  navController.popBackStack()
                  navController.navigate(AppRoutes.invoiceDetail(id))
                },
              )
            }

            composable(AppRoutes.INVENTORY) {
              InventoryScreen(
                container = container,
                onOpenProducts = { navController.navigate(AppRoutes.PRODUCTS) },
                onOpenAddProduct = { navController.navigate(AppRoutes.productForm()) },
                onOpenProductDetail = { id -> navController.navigate(AppRoutes.productDetail(id)) },
                onOpenCategories = { navController.navigate(AppRoutes.CATEGORIES) },
                onOpenUnits = { navController.navigate(AppRoutes.UNITS) },
                onOpenBarcodeStudio = { navController.navigate(AppRoutes.barcodeStudio()) },
                onOpenScanner = { navController.navigate(AppRoutes.barcodeScanner(openProductsOnScan = true)) },
              )
            }

            composable(AppRoutes.REPORTS) {
              ReportsScreen(
                container = container,
                onOpenReport = { kind -> navController.navigate(AppRoutes.reportViewer(kind.name)) },
              )
            }

            composable(AppRoutes.MORE) {
              MoreSettingsScreen(
                container = container,
                onEditBusinessProfile = { navController.navigate(AppRoutes.EDIT_BUSINESS_PROFILE) },
                onOpenParties = { navController.navigate(AppRoutes.parties(0)) },
                onOpenUdhaarRecovery = { navController.navigate(AppRoutes.UDHAAR_RECOVERY) },
                onOpenReminderHub = { navController.navigate(AppRoutes.REMINDER_HUB) },
                onOpenPurchases = { navController.navigate(AppRoutes.PURCHASES) },
                onOpenPayments = { navController.navigate(AppRoutes.PAYMENTS) },
                onOpenExpenses = { navController.navigate(AppRoutes.EXPENSES) },
                onOpenCashbookDaybook = { navController.navigate(AppRoutes.CASHBOOK_DAYBOOK) },
                onOpenInvoiceList = { navController.navigate(AppRoutes.INVOICE_LIST) },
                onOpenProducts = { navController.navigate(AppRoutes.PRODUCTS) },
                onOpenCategories = { navController.navigate(AppRoutes.CATEGORIES) },
                onOpenUnits = { navController.navigate(AppRoutes.UNITS) },
                onOpenBarcodeStudio = { navController.navigate(AppRoutes.barcodeStudio()) },
                onOpenBusinessTaxSettings = { navController.navigate(AppRoutes.BUSINESS_TAX_SETTINGS) },
                onOpenImportExport = { navController.navigate(AppRoutes.IMPORT_EXPORT) },
                onOpenBackupRestore = { navController.navigate(AppRoutes.BACKUP_RESTORE) },
                onOpenSecuritySettings = { navController.navigate(AppRoutes.SECURITY_SETTINGS) },
                onOpenAdminPanel = { navController.navigate(AppRoutes.ADMIN_CONTROL_PANEL) },
              )
            }

            composable(AppRoutes.EDIT_BUSINESS_PROFILE) {
              EditBusinessProfileScreen(
                container = container,
                onNavigateBack = { navController.popBackStack() },
              )
            }

            composable(AppRoutes.PRODUCTS) { entry ->
              val scannedBarcode by entry.savedStateHandle.getStateFlow<String?>("scanned_barcode", null).collectAsStateWithLifecycle()
              ProductsScreen(
                container = container,
                scannedBarcode = scannedBarcode,
                onClearScannedBarcode = { entry.savedStateHandle["scanned_barcode"] = null },
                onNavigateBack = { navController.popBackStack() },
                onAddProduct = { navController.navigate(AppRoutes.productForm()) },
                onOpenProductDetail = { id -> navController.navigate(AppRoutes.productDetail(id)) },
                onOpenCategories = { navController.navigate(AppRoutes.CATEGORIES) },
                onOpenScanner = { navController.navigate(AppRoutes.barcodeScanner()) },
              )
            }

            composable(
              route = AppRoutes.PRODUCT_FORM,
              arguments = listOf(navArgument("productId") { type = NavType.LongType; defaultValue = -1L }),
            ) { entry ->
              val rawId = entry.arguments?.getLong("productId") ?: -1L
              val scannedBarcode by entry.savedStateHandle.getStateFlow<String?>("scanned_barcode", null).collectAsStateWithLifecycle()
              ProductFormScreen(
                container = container,
                productId = rawId.takeIf { it > 0L },
                scannedBarcode = scannedBarcode,
                onClearScannedBarcode = { entry.savedStateHandle["scanned_barcode"] = null },
                onOpenScanner = { navController.navigate(AppRoutes.barcodeScanner()) },
                onNavigateBack = { navController.popBackStack() },
                onSaved = { id ->
                  navController.popBackStack()
                  navController.navigate(AppRoutes.productDetail(id))
                },
              )
            }

            composable(
              route = AppRoutes.PRODUCT_DETAIL,
              arguments = listOf(navArgument("productId") { type = NavType.LongType }),
            ) { entry ->
              val productId = entry.arguments?.getLong("productId") ?: 0L
              ProductDetailScreen(
                container = container,
                productId = productId,
                onNavigateBack = { navController.popBackStack() },
                onEditProduct = { id -> navController.navigate(AppRoutes.productForm(id)) },
                onOpenBarcodeStudio = { id -> navController.navigate(AppRoutes.barcodeStudio(id)) },
              )
            }

            composable(AppRoutes.CATEGORIES) {
              CategoriesScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.UNITS) {
              UnitsScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(
              route = AppRoutes.BARCODE_SCANNER,
              arguments = listOf(navArgument("openProducts") { type = NavType.BoolType; defaultValue = false }),
            ) { entry ->
              val openProducts = entry.arguments?.getBoolean("openProducts") ?: false
              BarcodeScannerScreen(
                onNavigateBack = { navController.popBackStack() },
                onBarcodeDetected = { code ->
                  if (openProducts) {
                    navController.popBackStack()
                    navController.navigate(AppRoutes.PRODUCTS)
                    navController.currentBackStackEntry?.savedStateHandle?.set("scanned_barcode", code)
                  } else {
                    navController.previousBackStackEntry?.savedStateHandle?.set("scanned_barcode", code)
                    navController.popBackStack()
                  }
                },
              )
            }

            composable(
              route = AppRoutes.BARCODE_STUDIO,
              arguments = listOf(navArgument("productId") { type = NavType.LongType; defaultValue = -1L }),
            ) { entry ->
              val rawId = entry.arguments?.getLong("productId") ?: -1L
              BarcodeStudioScreen(
                container = container,
                initialProductId = rawId.takeIf { it > 0L },
                onNavigateBack = { navController.popBackStack() },
              )
            }

            composable(AppRoutes.INVOICE_LIST) {
              InvoiceListScreen(
                container = container,
                onNavigateBack = { navController.popBackStack() },
                onOpenInvoiceDetail = { id -> navController.navigate(AppRoutes.invoiceDetail(id)) },
                onOpenSalesReturns = { navController.navigate(AppRoutes.SALES_RETURNS) },
              )
            }

            composable(
              route = AppRoutes.INVOICE_DETAIL,
              arguments = listOf(navArgument("invoiceId") { type = NavType.LongType }),
            ) { entry ->
              val invoiceId = entry.arguments?.getLong("invoiceId") ?: 0L
              InvoiceDetailScreen(
                container = container,
                invoiceId = invoiceId,
                onNavigateBack = { navController.popBackStack() },
                onEditInvoice = { id -> navController.navigate(AppRoutes.billingEdit(id)) },
                onOpenDuplicated = { newId -> navController.navigate(AppRoutes.invoiceDetail(newId)) },
              )
            }

            composable(AppRoutes.SALES_RETURNS) {
              SalesReturnsScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(
              route = AppRoutes.PARTIES,
              arguments = listOf(navArgument("tab") { type = NavType.IntType; defaultValue = 0 }),
            ) { entry ->
              val tab = entry.arguments?.getInt("tab") ?: 0
              PartiesScreen(
                container = container,
                initialTab = tab,
                onNavigateBack = { navController.popBackStack() },
                onOpenCustomerDetail = { id -> navController.navigate(AppRoutes.customerDetail(id)) },
                onOpenSupplierDetail = { id -> navController.navigate(AppRoutes.supplierDetail(id)) },
              )
            }

            composable(
              route = AppRoutes.CUSTOMER_DETAIL,
              arguments = listOf(navArgument("customerId") { type = NavType.LongType }),
            ) { entry ->
              val customerId = entry.arguments?.getLong("customerId") ?: 0L
              CustomerDetailScreen(
                container = container,
                customerId = customerId,
                onNavigateBack = { navController.popBackStack() },
                onOpenInvoiceDetail = { id -> navController.navigate(AppRoutes.invoiceDetail(id)) },
              )
            }

            composable(
              route = AppRoutes.SUPPLIER_DETAIL,
              arguments = listOf(navArgument("supplierId") { type = NavType.LongType }),
            ) { entry ->
              val supplierId = entry.arguments?.getLong("supplierId") ?: 0L
              SupplierDetailScreen(
                container = container,
                supplierId = supplierId,
                onNavigateBack = { navController.popBackStack() },
                onOpenPurchaseDetail = { id -> navController.navigate(AppRoutes.purchaseDetail(id)) },
              )
            }

            composable(AppRoutes.PURCHASES) {
              PurchasesScreen(
                container = container,
                onNavigateBack = { navController.popBackStack() },
                onNewPurchase = { navController.navigate(AppRoutes.purchaseForm()) },
                onOpenPurchaseDetail = { id -> navController.navigate(AppRoutes.purchaseDetail(id)) },
              )
            }

            composable(
              route = AppRoutes.PURCHASE_FORM,
              arguments = listOf(navArgument("purchaseId") { type = NavType.LongType; defaultValue = -1L }),
            ) { entry ->
              val rawId = entry.arguments?.getLong("purchaseId") ?: -1L
              PurchaseFormScreen(
                container = container,
                editPurchaseId = rawId.takeIf { it > 0L },
                onNavigateBack = { navController.popBackStack() },
                onSaved = { id ->
                  navController.popBackStack()
                  navController.navigate(AppRoutes.purchaseDetail(id))
                },
              )
            }

            composable(
              route = AppRoutes.PURCHASE_DETAIL,
              arguments = listOf(navArgument("purchaseId") { type = NavType.LongType }),
            ) { entry ->
              val purchaseId = entry.arguments?.getLong("purchaseId") ?: 0L
              PurchaseDetailScreen(
                container = container,
                purchaseId = purchaseId,
                onNavigateBack = { navController.popBackStack() },
                onEditPurchase = { id -> navController.navigate(AppRoutes.purchaseForm(id)) },
              )
            }

            composable(AppRoutes.PAYMENTS) {
              PaymentsScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.EXPENSES) {
              ExpensesScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.CASHBOOK_DAYBOOK) {
              CashbookDaybookScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.UDHAAR_RECOVERY) {
              UdhaarRecoveryScreen(
                container = container,
                onNavigateBack = { navController.popBackStack() },
                onOpenAnalytics = { navController.navigate(AppRoutes.UDHAAR_ANALYTICS) },
                onOpenReminderHub = { navController.navigate(AppRoutes.REMINDER_HUB) },
                onOpenCustomerDetail = { id -> navController.navigate(AppRoutes.customerDetail(id)) },
              )
            }

            composable(AppRoutes.UDHAAR_ANALYTICS) {
              UdhaarAnalyticsScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.REMINDER_HUB) {
              ReminderHubScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(
              route = AppRoutes.REPORT_VIEWER,
              arguments = listOf(navArgument("reportKind") { type = NavType.StringType }),
            ) { entry ->
              val rawKind = entry.arguments?.getString("reportKind") ?: ReportKind.SALES_REPORT.name
              val kind = runCatching { ReportKind.valueOf(rawKind) }.getOrDefault(ReportKind.SALES_REPORT)
              ReportViewerScreen(
                container = container,
                reportKind = kind,
                onNavigateBack = { navController.popBackStack() },
              )
            }

            composable(AppRoutes.BUSINESS_TAX_SETTINGS) {
              BusinessAndTaxSettingsScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.IMPORT_EXPORT) {
              ImportExportScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.BACKUP_RESTORE) {
              BackupRestoreScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.SECURITY_SETTINGS) {
              SecuritySettingsScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }

            composable(AppRoutes.ADMIN_CONTROL_PANEL) {
              AdminControlPanelScreen(container = container, onNavigateBack = { navController.popBackStack() })
            }
          }
        }
      }
    }
  }
}
