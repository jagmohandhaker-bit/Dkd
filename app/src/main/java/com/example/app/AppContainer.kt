package com.example.app

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.example.core.finance.FinancialCalculationService
import com.example.core.finance.TaxCalculationService
import com.example.core.notifications.PaymentReminderScheduler
import com.example.core.printing.PdfAndPrintService
import com.example.core.security.AppSecurityManager
import com.example.core.security.SecurityFoundation
import com.example.core.storage.LocalPreferencesDataSource
import com.example.core.transfer.BackupAndTransferService
import com.example.data.database.DkdDatabase
import com.example.data.repositories.BusinessProfileRepositoryImpl
import com.example.data.repositories.CustomerRepositoryImpl
import com.example.data.repositories.DashboardRepositoryImpl
import com.example.data.repositories.ExpenseRepositoryImpl
import com.example.data.repositories.InventoryRepositoryImpl
import com.example.data.repositories.InvoiceRepositoryImpl
import com.example.data.repositories.LedgerRepositoryImpl
import com.example.data.repositories.PaymentRepositoryImpl
import com.example.data.repositories.ProductRepositoryImpl
import com.example.data.repositories.PurchaseRepositoryImpl
import com.example.data.repositories.ReportsRepositoryImpl
import com.example.data.repositories.SettingsRepositoryImpl
import com.example.data.repositories.SupplierRepositoryImpl
import com.example.data.repositories.UdhaarAndReminderRepositoryImpl
import com.example.data.services.AuditService
import com.example.data.services.DatabaseService
import com.example.data.services.LedgerService
import com.example.data.services.StockService
import com.example.domain.repositories.BusinessProfileRepository
import com.example.domain.repositories.CustomerRepository
import com.example.domain.repositories.DashboardRepository
import com.example.domain.repositories.ExpenseRepository
import com.example.domain.repositories.InventoryRepository
import com.example.domain.repositories.InvoiceRepository
import com.example.domain.repositories.LedgerRepository
import com.example.domain.repositories.PaymentRepository
import com.example.domain.repositories.ProductRepository
import com.example.domain.repositories.PurchaseRepository
import com.example.domain.repositories.ReportsRepository
import com.example.domain.repositories.SettingsRepository
import com.example.domain.repositories.SupplierRepository
import com.example.domain.repositories.UdhaarAndReminderRepository
import com.example.domain.usecases.ObserveBusinessProfileUseCase
import com.example.domain.usecases.SaveBusinessProfileUseCase

/**
 * Pure constructor-injection application container.
 * Exposes all engines, repositories, and use-cases cleanly.
 */
class AppContainer(
  val appContext: Context,
  inMemoryDatabase: Boolean = false,
  testDataStore: DataStore<Preferences>? = null,
) {
  val localPreferences: LocalPreferencesDataSource =
    LocalPreferencesDataSource(appContext, injectedDataStore = testDataStore)

  val database: DkdDatabase =
    if (inMemoryDatabase) {
      DkdDatabase.create(appContext, inMemory = true)
    } else {
      DkdDatabase.getInstance(appContext)
    }

  val securityFoundation: SecurityFoundation = SecurityFoundation()
  val reminderScheduler: PaymentReminderScheduler = PaymentReminderScheduler(appContext)

  // Core Engines & Services
  val databaseService: DatabaseService = DatabaseService(database, localPreferences)
  val taxCalculationService: TaxCalculationService = TaxCalculationService()
  val financialCalculationService: FinancialCalculationService =
    FinancialCalculationService(taxCalculationService)
  val auditService: AuditService = AuditService(database)
  val stockService: StockService = StockService(database)
  val ledgerService: LedgerService = LedgerService(database)

  // Repositories
  val businessProfileRepository: BusinessProfileRepository =
    BusinessProfileRepositoryImpl(
      database = database,
      localPreferences = localPreferences,
      taxCalculationService = taxCalculationService,
    )

  val productRepository: ProductRepository =
    ProductRepositoryImpl(
      database = database,
      databaseService = databaseService,
      stockService = stockService,
      auditService = auditService,
    )

  val customerRepository: CustomerRepository =
    CustomerRepositoryImpl(
      database = database,
      databaseService = databaseService,
      ledgerService = ledgerService,
      auditService = auditService,
    )

  val supplierRepository: SupplierRepository =
    SupplierRepositoryImpl(
      database = database,
      databaseService = databaseService,
      ledgerService = ledgerService,
      auditService = auditService,
    )

  val invoiceRepository: InvoiceRepository =
    InvoiceRepositoryImpl(
      database = database,
      databaseService = databaseService,
      financialCalculationService = financialCalculationService,
      taxCalculationService = taxCalculationService,
      stockService = stockService,
      ledgerService = ledgerService,
      auditService = auditService,
    )

  val purchaseRepository: PurchaseRepository =
    PurchaseRepositoryImpl(
      database = database,
      databaseService = databaseService,
      financialCalculationService = financialCalculationService,
      taxCalculationService = taxCalculationService,
      stockService = stockService,
      ledgerService = ledgerService,
      auditService = auditService,
    )

  val paymentRepository: PaymentRepository =
    PaymentRepositoryImpl(
      database = database,
      databaseService = databaseService,
      ledgerService = ledgerService,
      auditService = auditService,
    )

  val expenseRepository: ExpenseRepository =
    ExpenseRepositoryImpl(
      database = database,
      databaseService = databaseService,
      auditService = auditService,
    )

  val inventoryRepository: InventoryRepository =
    InventoryRepositoryImpl(
      database = database,
      databaseService = databaseService,
      stockService = stockService,
      auditService = auditService,
    )

  val ledgerRepository: LedgerRepository =
    LedgerRepositoryImpl(
      database = database,
      databaseService = databaseService,
      ledgerService = ledgerService,
      auditService = auditService,
    )

  val settingsRepository: SettingsRepository =
    SettingsRepositoryImpl(
      database = database,
      databaseService = databaseService,
      auditService = auditService,
    )

  val udhaarAndReminderRepository: UdhaarAndReminderRepository =
    UdhaarAndReminderRepositoryImpl(
      database = database,
      databaseService = databaseService,
      localPreferences = localPreferences,
      reminderScheduler = reminderScheduler,
      auditService = auditService,
    )

  val dashboardRepository: DashboardRepository =
    DashboardRepositoryImpl(
      database = database,
      localPreferences = localPreferences,
      udhaarAndReminderRepository = udhaarAndReminderRepository,
    )

  val reportsRepository: ReportsRepository =
    ReportsRepositoryImpl(
      database = database,
      udhaarAndReminderRepository = udhaarAndReminderRepository,
    )

  // Step 3 Hardware, Security, Print/PDF & Transfer Engines
  val pdfAndPrintService: PdfAndPrintService =
    PdfAndPrintService(appContext, localPreferences)

  val appSecurityManager: AppSecurityManager =
    AppSecurityManager(localPreferences, securityFoundation, auditService)

  val backupAndTransferService: BackupAndTransferService =
    BackupAndTransferService(
      database = database,
      localPreferences = localPreferences,
      productRepository = productRepository,
      customerRepository = customerRepository,
      supplierRepository = supplierRepository,
      auditService = auditService,
    )

  // Prompt 01 UseCases
  val observeBusinessProfileUseCase: ObserveBusinessProfileUseCase =
    ObserveBusinessProfileUseCase(businessProfileRepository)

  val saveBusinessProfileUseCase: SaveBusinessProfileUseCase =
    SaveBusinessProfileUseCase(businessProfileRepository)

  init {
    localPreferences.ensureLocalDirectories()
  }
}
