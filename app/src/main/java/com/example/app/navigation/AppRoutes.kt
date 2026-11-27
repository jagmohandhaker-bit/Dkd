package com.example.app.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.ui.graphics.vector.ImageVector

object AppRoutes {
  const val SPLASH = "splash"
  const val ONBOARDING = "onboarding"
  const val BUSINESS_SETUP = "business_setup"
  const val HOME = "home"
  const val BILLING = "billing"
  const val BILLING_EDIT = "billing_edit/{invoiceId}"
  const val INVENTORY = "inventory"
  const val REPORTS = "reports"
  const val MORE = "more"
  const val EDIT_BUSINESS_PROFILE = "edit_business_profile"

  // Product, Category, Unit & Barcode Routes
  const val PRODUCTS = "products"
  const val PRODUCT_FORM = "product_form?productId={productId}"
  const val PRODUCT_DETAIL = "product_detail/{productId}"
  const val CATEGORIES = "categories"
  const val UNITS = "units"
  const val BARCODE_SCANNER = "barcode_scanner?openProducts={openProducts}"
  const val BARCODE_STUDIO = "barcode_studio?productId={productId}"

  // Billing, Invoices & Sales Returns
  const val INVOICE_LIST = "invoice_list"
  const val INVOICE_DETAIL = "invoice_detail/{invoiceId}"
  const val SALES_RETURNS = "sales_returns"

  // Parties (Customers & Suppliers)
  const val PARTIES = "parties?tab={tab}"
  const val CUSTOMER_DETAIL = "customer_detail/{customerId}"
  const val SUPPLIER_DETAIL = "supplier_detail/{supplierId}"

  // Purchases, Payments, Expenses & Accounting
  const val PURCHASES = "purchases"
  const val PURCHASE_FORM = "purchase_form?purchaseId={purchaseId}"
  const val PURCHASE_DETAIL = "purchase_detail/{purchaseId}"
  const val PAYMENTS = "payments"
  const val EXPENSES = "expenses"
  const val CASHBOOK_DAYBOOK = "cashbook_daybook"

  // Udhaar Recovery & Smart Payment Reminders
  const val UDHAAR_RECOVERY = "udhaar_recovery"
  const val UDHAAR_ANALYTICS = "udhaar_analytics"
  const val REMINDER_HUB = "reminder_hub"

  // Reports Viewer
  const val REPORT_VIEWER = "report_viewer/{reportKind}"

  // Settings, Transfer, Backup, Security & Admin
  const val BUSINESS_TAX_SETTINGS = "business_tax_settings"
  const val IMPORT_EXPORT = "import_export"
  const val BACKUP_RESTORE = "backup_restore"
  const val SECURITY_SETTINGS = "security_settings"
  const val ADMIN_CONTROL_PANEL = "admin_control_panel"

  fun billingEdit(invoiceId: Long) = "billing_edit/$invoiceId"
  fun productForm(productId: Long? = null) =
    if (productId != null && productId > 0L) "product_form?productId=$productId" else "product_form"
  fun productDetail(productId: Long) = "product_detail/$productId"
  fun barcodeScanner(openProductsOnScan: Boolean = false) = "barcode_scanner?openProducts=$openProductsOnScan"
  fun barcodeStudio(productId: Long? = null) =
    if (productId != null && productId > 0L) "barcode_studio?productId=$productId" else "barcode_studio"
  fun invoiceDetail(invoiceId: Long) = "invoice_detail/$invoiceId"
  fun parties(initialTab: Int = 0) = "parties?tab=$initialTab"
  fun customerDetail(customerId: Long) = "customer_detail/$customerId"
  fun supplierDetail(supplierId: Long) = "supplier_detail/$supplierId"
  fun purchaseForm(purchaseId: Long? = null) =
    if (purchaseId != null && purchaseId > 0L) "purchase_form?purchaseId=$purchaseId" else "purchase_form"
  fun purchaseDetail(purchaseId: Long) = "purchase_detail/$purchaseId"
  fun reportViewer(reportKindName: String) = "report_viewer/$reportKindName"
}

enum class MainNavTab(
  val route: String,
  val label: String,
  val testTag: String,
  val selectedIcon: ImageVector,
  val unselectedIcon: ImageVector,
) {
  HOME(
    route = AppRoutes.HOME,
    label = "Home",
    testTag = "nav_home",
    selectedIcon = Icons.Filled.Home,
    unselectedIcon = Icons.Outlined.Home,
  ),
  BILLING(
    route = AppRoutes.BILLING,
    label = "Billing",
    testTag = "nav_billing",
    selectedIcon = Icons.AutoMirrored.Filled.ReceiptLong,
    unselectedIcon = Icons.AutoMirrored.Outlined.ReceiptLong,
  ),
  INVENTORY(
    route = AppRoutes.INVENTORY,
    label = "Inventory",
    testTag = "nav_inventory",
    selectedIcon = Icons.Filled.Inventory2,
    unselectedIcon = Icons.Outlined.Inventory2,
  ),
  REPORTS(
    route = AppRoutes.REPORTS,
    label = "Reports",
    testTag = "nav_reports",
    selectedIcon = Icons.Filled.Analytics,
    unselectedIcon = Icons.Outlined.Analytics,
  ),
  MORE(
    route = AppRoutes.MORE,
    label = "More",
    testTag = "nav_more",
    selectedIcon = Icons.Filled.MoreHoriz,
    unselectedIcon = Icons.Outlined.MoreHoriz,
  );

  companion object {
    val bottomRoutes: Set<String> = entries.map { it.route }.toSet()
  }
}
