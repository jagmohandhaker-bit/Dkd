package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.core.constants.AppConstants
import com.example.core.logging.AppLogger
import com.example.data.database.dao.AuditLogDao
import com.example.data.database.dao.BusinessProfileDao
import com.example.data.database.dao.DashboardDao
import com.example.data.database.dao.DatabaseHealthDao
import com.example.data.database.dao.InventoryAndSystemDao
import com.example.data.database.dao.PartyDao
import com.example.data.database.dao.ProductDao
import com.example.data.database.dao.PurchaseAndPaymentDao
import com.example.data.database.dao.ReminderDao
import com.example.data.database.dao.ReportsDao
import com.example.data.database.dao.SalesDao
import com.example.data.database.entities.AppSettingEntity
import com.example.data.database.entities.AuditLogEntity
import com.example.data.database.entities.BackupHistoryEntity
import com.example.data.database.entities.BusinessProfileEntity
import com.example.data.database.entities.BusinessSettingsEntity
import com.example.data.database.entities.BusinessTaxSettingsEntity
import com.example.data.database.entities.CashbookEntryEntity
import com.example.data.database.entities.CustomerAddressEntity
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.CustomerLedgerEntity
import com.example.data.database.entities.CustomerOpeningBalanceEntity
import com.example.data.database.entities.DaybookEntryEntity
import com.example.data.database.entities.DeletedRecordEntity
import com.example.data.database.entities.ExpenseCategoryEntity
import com.example.data.database.entities.ExpenseEntity
import com.example.data.database.entities.InvoiceSettingsEntity
import com.example.data.database.entities.PaymentAllocationEntity
import com.example.data.database.entities.PaymentEntity
import com.example.data.database.entities.PaymentMethodEntity
import com.example.data.database.entities.PaymentReminderEntity
import com.example.data.database.entities.PaymentTransactionEntity
import com.example.data.database.entities.ProductBarcodeEntity
import com.example.data.database.entities.ProductBatchEntity
import com.example.data.database.entities.ProductCategoryEntity
import com.example.data.database.entities.ProductEntity
import com.example.data.database.entities.ProductPriceEntity
import com.example.data.database.entities.ProductUnitConversionEntity
import com.example.data.database.entities.ProductUnitEntity
import com.example.data.database.entities.PurchaseInvoiceEntity
import com.example.data.database.entities.PurchaseInvoiceItemEntity
import com.example.data.database.entities.PurchaseReturnEntity
import com.example.data.database.entities.PurchaseReturnItemEntity
import com.example.data.database.entities.QuotationEntity
import com.example.data.database.entities.QuotationItemEntity
import com.example.data.database.entities.SalesInvoiceEntity
import com.example.data.database.entities.SalesInvoiceItemEntity
import com.example.data.database.entities.SalesInvoiceTaxEntity
import com.example.data.database.entities.SalesReturnEntity
import com.example.data.database.entities.SalesReturnItemEntity
import com.example.data.database.entities.StockAdjustmentEntity
import com.example.data.database.entities.StockLocationEntity
import com.example.data.database.entities.StockMovementEntity
import com.example.data.database.entities.StockOpeningBalanceEntity
import com.example.data.database.entities.SupplierAddressEntity
import com.example.data.database.entities.SupplierEntity
import com.example.data.database.entities.SupplierLedgerEntity
import com.example.data.database.entities.SupplierOpeningBalanceEntity

@Database(
  entities =
    [
      BusinessProfileEntity::class,
      BusinessSettingsEntity::class,
      BusinessTaxSettingsEntity::class,
      InvoiceSettingsEntity::class,
      ProductCategoryEntity::class,
      ProductUnitEntity::class,
      ProductUnitConversionEntity::class,
      ProductEntity::class,
      ProductBarcodeEntity::class,
      ProductPriceEntity::class,
      ProductBatchEntity::class,
      StockLocationEntity::class,
      StockMovementEntity::class,
      StockAdjustmentEntity::class,
      StockOpeningBalanceEntity::class,
      CustomerEntity::class,
      CustomerAddressEntity::class,
      CustomerLedgerEntity::class,
      CustomerOpeningBalanceEntity::class,
      SupplierEntity::class,
      SupplierAddressEntity::class,
      SupplierLedgerEntity::class,
      SupplierOpeningBalanceEntity::class,
      SalesInvoiceEntity::class,
      SalesInvoiceItemEntity::class,
      SalesInvoiceTaxEntity::class,
      SalesReturnEntity::class,
      SalesReturnItemEntity::class,
      QuotationEntity::class,
      QuotationItemEntity::class,
      PurchaseInvoiceEntity::class,
      PurchaseInvoiceItemEntity::class,
      PurchaseReturnEntity::class,
      PurchaseReturnItemEntity::class,
      PaymentEntity::class,
      PaymentAllocationEntity::class,
      PaymentMethodEntity::class,
      PaymentTransactionEntity::class,
      ExpenseCategoryEntity::class,
      ExpenseEntity::class,
      CashbookEntryEntity::class,
      DaybookEntryEntity::class,
      AuditLogEntity::class,
      AppSettingEntity::class,
      BackupHistoryEntity::class,
      DeletedRecordEntity::class,
      PaymentReminderEntity::class,
    ],
  version = AppConstants.DATABASE_VERSION,
  exportSchema = false,
)
abstract class DkdDatabase : RoomDatabase() {
  abstract fun businessProfileDao(): BusinessProfileDao

  abstract fun productDao(): ProductDao

  abstract fun partyDao(): PartyDao

  abstract fun salesDao(): SalesDao

  abstract fun purchaseAndPaymentDao(): PurchaseAndPaymentDao

  abstract fun inventoryAndSystemDao(): InventoryAndSystemDao

  abstract fun auditLogDao(): AuditLogDao

  abstract fun databaseHealthDao(): DatabaseHealthDao

  abstract fun dashboardDao(): DashboardDao

  abstract fun reportsDao(): ReportsDao

  abstract fun reminderDao(): ReminderDao

  companion object {
    private const val TAG = "DkdDatabase"

    @Volatile private var singletonInstance: DkdDatabase? = null

    val ALL_MIGRATIONS: Array<Migration> = MigrationService.ALL_MIGRATIONS

    fun getMigrations(): Array<Migration> = ALL_MIGRATIONS

    /**
     * Thread-safe singleton factory preventing simultaneous multiple initializations.
     */
    fun getInstance(context: Context): DkdDatabase {
      return singletonInstance
        ?: synchronized(this) {
          singletonInstance ?: create(context, inMemory = false).also { singletonInstance = it }
        }
    }

    fun create(
      context: Context,
      inMemory: Boolean = false,
      databaseName: String = AppConstants.DATABASE_NAME,
    ): DkdDatabase {
      val builder =
        if (inMemory) {
          Room.inMemoryDatabaseBuilder(context.applicationContext, DkdDatabase::class.java)
            .allowMainThreadQueries()
        } else {
          Room.databaseBuilder(
            context.applicationContext,
            DkdDatabase::class.java,
            databaseName,
          )
        }

      return builder
        .addMigrations(*ALL_MIGRATIONS)
        .addCallback(
          object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
              super.onCreate(db)
              MigrationService.seedSystemDefaults(db)
              AppLogger.d(TAG, "Created SQLite schema v${AppConstants.DATABASE_VERSION}")
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
              super.onOpen(db)
              db.execSQL("PRAGMA foreign_keys = ON;")
              AppLogger.d(TAG, "Opened SQLite database with foreign_keys=ON (v${AppConstants.DATABASE_VERSION})")
            }
          }
        )
        .build()
    }
  }
}
