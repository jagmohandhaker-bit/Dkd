package com.example

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.app.AppContainer
import com.example.core.constants.AppConstants
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.data.database.DkdDatabase
import com.example.domain.models.BusinessProfile
import com.example.domain.models.Customer
import com.example.domain.models.CustomerAddress
import com.example.domain.models.Expense
import com.example.domain.models.InvoiceType
import com.example.domain.models.LedgerDirection
import com.example.domain.models.LedgerEntryType
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PaymentStatus
import com.example.domain.models.PriceTier
import com.example.domain.models.Product
import com.example.domain.models.ProductBarcode
import com.example.domain.models.ProductBatch
import com.example.domain.models.ProductPrice
import com.example.domain.models.StockMovementType
import com.example.domain.models.Supplier
import com.example.domain.models.SupplierAddress
import com.example.domain.repositories.AdjustStockRequest
import com.example.domain.repositories.CreatePurchaseItemInput
import com.example.domain.repositories.CreatePurchaseRequest
import com.example.domain.repositories.CreateSalesInvoiceItemInput
import com.example.domain.repositories.CreateSalesInvoiceRequest
import com.example.domain.repositories.PaymentAllocationInput
import com.example.domain.repositories.RecordPaymentRequest
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DatabaseEngineRobolectricTest {

  private lateinit var context: Context
  private lateinit var container: AppContainer

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val testPrefsFile = File(context.cacheDir, "db_engine_prefs_${UUID.randomUUID()}.preferences_pb")
    val testDataStore = PreferenceDataStoreFactory.create { testPrefsFile }
    container = AppContainer(context, inMemoryDatabase = true, testDataStore = testDataStore)
  }

  @After
  fun tearDown() {
    container.database.close()
  }

  private fun <T> unwrapSuccess(result: AppResult<T>): T {
    assertTrue("Expected Success but got $result", result is AppResult.Success)
    return (result as AppResult.Success).data
  }

  @Test
  fun `1 and 19 - database initialization creates 47 tables and passes integrity checks`() =
    runBlocking {
      unwrapSuccess(container.databaseService.ensureInitialized())
      val diagnostics = unwrapSuccess(container.databaseService.getDiagnostics())
      assertEquals(47, diagnostics.tableCount)
      assertEquals(AppConstants.DATABASE_VERSION, diagnostics.databaseVersion)

      val integrity = unwrapSuccess(container.databaseService.verifyIntegrity())
      assertTrue(integrity.isIntegrityOk)
      assertEquals("ok", integrity.integrityMessage.lowercase())
      assertEquals(0, integrity.foreignKeyViolationCount)
      assertEquals(47, integrity.tableCount)
    }

  @Test
  fun `2 - non-destructive v1 to v2 migration preserves existing business, products, parties, and invoices`() =
    runBlocking {
      val dbName = "migration_test_${UUID.randomUUID()}.db"
      context.deleteDatabase(dbName)

      // Create authentic Prompt 01 SQLite v1 database on disk
      val v1Helper =
        object : SQLiteOpenHelper(context, dbName, null, 1) {
          override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
              """
              CREATE TABLE business_profiles (
                id INTEGER NOT NULL PRIMARY KEY,
                business_name TEXT NOT NULL,
                owner_name TEXT NOT NULL,
                phone TEXT NOT NULL,
                address TEXT NOT NULL,
                is_gst_registered INTEGER NOT NULL,
                gstin TEXT,
                email TEXT,
                currency_code TEXT NOT NULL,
                currency_symbol TEXT NOT NULL,
                country TEXT NOT NULL,
                timezone TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
              )
              """.trimIndent()
            )
            db.execSQL("CREATE TABLE categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, description TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE units (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, short_name TEXT NOT NULL, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE products (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, sku TEXT, barcode TEXT, category_id INTEGER, unit_id INTEGER, hsn_code TEXT, purchase_price_paise INTEGER NOT NULL, sale_price_paise INTEGER NOT NULL, gst_rate_bps INTEGER NOT NULL, stock_qty_milli INTEGER NOT NULL, low_stock_threshold_milli INTEGER NOT NULL, is_active INTEGER NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE customers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, phone TEXT, email TEXT, gstin TEXT, billing_address TEXT, opening_balance_paise INTEGER NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE suppliers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, phone TEXT, email TEXT, gstin TEXT, address TEXT, opening_balance_paise INTEGER NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE sales_invoices (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, invoice_number TEXT NOT NULL, customer_id INTEGER, invoice_date INTEGER NOT NULL, subtotal_paise INTEGER NOT NULL, tax_paise INTEGER NOT NULL, discount_paise INTEGER NOT NULL, total_paise INTEGER NOT NULL, paid_paise INTEGER NOT NULL, status TEXT NOT NULL, notes TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE sales_invoice_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, invoice_id INTEGER NOT NULL, product_id INTEGER, item_name TEXT NOT NULL, quantity_milli INTEGER NOT NULL, unit_price_paise INTEGER NOT NULL, gst_rate_bps INTEGER NOT NULL, tax_paise INTEGER NOT NULL, line_total_paise INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE purchases (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, purchase_number TEXT NOT NULL, supplier_id INTEGER, purchase_date INTEGER NOT NULL, subtotal_paise INTEGER NOT NULL, tax_paise INTEGER NOT NULL, total_paise INTEGER NOT NULL, paid_paise INTEGER NOT NULL, status TEXT NOT NULL, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE purchase_items (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, purchase_id INTEGER NOT NULL, product_id INTEGER, item_name TEXT NOT NULL, quantity_milli INTEGER NOT NULL, unit_cost_paise INTEGER NOT NULL, gst_rate_bps INTEGER NOT NULL, tax_paise INTEGER NOT NULL, line_total_paise INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE payments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, party_type TEXT NOT NULL, party_id INTEGER, reference_type TEXT, reference_id INTEGER, amount_paise INTEGER NOT NULL, payment_mode TEXT NOT NULL, payment_date INTEGER NOT NULL, notes TEXT, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE expenses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, category TEXT NOT NULL, amount_paise INTEGER NOT NULL, expense_date INTEGER NOT NULL, notes TEXT, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE stock_movements (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, product_id INTEGER NOT NULL, movement_type TEXT NOT NULL, quantity_delta_milli INTEGER NOT NULL, reference_type TEXT, reference_id INTEGER, notes TEXT, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE audit_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, action TEXT NOT NULL, entity_type TEXT NOT NULL, entity_id INTEGER, summary TEXT NOT NULL, created_at INTEGER NOT NULL)")
            db.execSQL("CREATE TABLE backup_history (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, file_name TEXT NOT NULL, file_path TEXT NOT NULL, size_bytes INTEGER NOT NULL, created_at INTEGER NOT NULL)")

            db.execSQL("INSERT INTO business_profiles VALUES (1, 'DKD Legacy Mart', 'Jagmohan Dhaked', '9988776655', 'Jaipur', 1, '08ABCDE1234F1Z5', NULL, 'INR', '₹', 'India', 'Asia/Kolkata', 1000, 1000)")
            db.execSQL("INSERT INTO categories (id, name, description, created_at, updated_at) VALUES (1, 'Hardware', 'Tools', 1000, 1000)")
            db.execSQL("INSERT INTO units (id, name, short_name, created_at) VALUES (1, 'Pieces', 'PCS', 1000)")
            db.execSQL("INSERT INTO products (id, name, sku, barcode, category_id, unit_id, hsn_code, purchase_price_paise, sale_price_paise, gst_rate_bps, stock_qty_milli, low_stock_threshold_milli, is_active, created_at, updated_at) VALUES (1, 'Steel Bolt', 'BOLT-1', '890123456', 1, 1, '7318', 1000, 1500, 1800, 25000, 5000, 1, 1000, 1000)")
            db.execSQL("INSERT INTO customers (id, name, phone, email, gstin, billing_address, opening_balance_paise, created_at, updated_at) VALUES (1, 'Ramesh Traders', '9111111111', NULL, NULL, 'Kota', 5000, 1000, 1000)")
            db.execSQL("INSERT INTO suppliers (id, name, phone, email, gstin, address, opening_balance_paise, created_at, updated_at) VALUES (1, 'Bharat Steels', '9222222222', NULL, NULL, 'Delhi', 12000, 1000, 1000)")
            db.execSQL("INSERT INTO expenses (id, title, category, amount_paise, expense_date, notes, created_at) VALUES (1, 'Shop Rent', 'Rent', 1500000, 1000, 'Jan', 1000)")
            db.execSQL("INSERT INTO audit_logs (id, action, entity_type, entity_id, summary, created_at) VALUES (1, 'CREATE_BUSINESS_PROFILE', 'business_profiles', 1, 'Created legacy profile', 1000)")
            db.execSQL("INSERT INTO backup_history (id, file_name, file_path, size_bytes, created_at) VALUES (1, 'dkd_v1.db', '/backups/dkd_v1.db', 2048, 1000)")
          }

          override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
      v1Helper.writableDatabase.close()
      v1Helper.close()

      // Open via Room v3 triggering MIGRATION_1_2 and MIGRATION_2_3
      val migratedDb = DkdDatabase.create(context, inMemory = false, databaseName = dbName)
      try {
        val tableCount = migratedDb.databaseHealthDao().getUserTableCount()
        assertEquals(47, tableCount)

        val migratedProfile = migratedDb.businessProfileDao().getProfileOnce()
        assertNotNull(migratedProfile)
        assertEquals("DKD Legacy Mart", migratedProfile!!.businessName)

        val migratedProduct = migratedDb.productDao().getProductById(1L)
        assertNotNull(migratedProduct)
        assertEquals("Steel Bolt", migratedProduct!!.productName)
        assertEquals(25000L, migratedProduct.currentStockMilli)

        val migratedCustomer = migratedDb.partyDao().getCustomerById(1L)
        assertNotNull(migratedCustomer)
        assertEquals("Ramesh Traders", migratedCustomer!!.customerName)
        assertEquals(5000L, migratedCustomer.currentBalancePaise)

        val migratedSupplier = migratedDb.partyDao().getSupplierById(1L)
        assertNotNull(migratedSupplier)
        assertEquals("Bharat Steels", migratedSupplier!!.supplierName)
        assertEquals(12000L, migratedSupplier.currentBalancePaise)

        val migratedExpense = migratedDb.purchaseAndPaymentDao().getExpenseById(1L)
        assertNotNull(migratedExpense)
        assertEquals("Shop Rent", migratedExpense!!.title)
        assertEquals("CASH", migratedExpense.paymentMethod)

        val migratedLogs = migratedDb.auditLogDao().observeRecentLogs(5).first()
        assertEquals(1, migratedLogs.size)
        assertEquals("CREATE_BUSINESS_PROFILE", migratedLogs.first().operationType)

        migratedDb.openHelper.writableDatabase.query("PRAGMA foreign_key_check;").use { c ->
          assertEquals(0, c.count)
        }
      } finally {
        migratedDb.close()
        context.deleteDatabase(dbName)
      }
    }

  @Test
  fun `3, 4, and 5 - product creation, barcodes, tiers, batches, updates, and safe deletion restrictions`() =
    runBlocking {
      val category = unwrapSuccess(container.productRepository.createCategory("Electrical"))
      val unit = unwrapSuccess(container.productRepository.createUnit("Box", "BX"))

      // Product without barcode
      val unbarcoded =
        unwrapSuccess(
          container.productRepository.createProduct(
            Product(
              productName = "Copper Wire Coil",
              sku = "WIRE-01",
              barcode = null,
              categoryId = category.id,
              unitId = unit.id,
              purchasePricePaise = 40000L,
              sellingPricePaise = 55000L,
              mrpPaise = 60000L,
              gstRateBps = 1800,
              openingStockMilli = 10000L,
            ),
            additionalBarcodes = listOf(ProductBarcode(productId = 0L, barcode = "ALT-WIRE-99", label = "Carton")),
            prices = listOf(
              ProductPrice(productId = 0L, priceTier = PriceTier.WHOLESALE, pricePaise = 50000L, minQtyMilli = 5000L),
              ProductPrice(productId = 0L, priceTier = PriceTier.RETAIL, pricePaise = 55000L, minQtyMilli = 1000L),
            ),
            initialBatches = listOf(
              ProductBatch(
                productId = 0L,
                batchNumber = "B-2026-01",
                expiryDateMillis = 1900000000000L,
                purchasePricePaise = 40000L,
                sellingPricePaise = 55000L,
                availableQtyMilli = 10000L,
              )
            ),
          )
        )

      assertEquals(10000L, unbarcoded.currentStockMilli)
      assertNull(unbarcoded.barcode)
      assertNotNull(unwrapSuccess(container.productRepository.findByBarcode("ALT-WIRE-99")))
      assertEquals(2, unwrapSuccess(container.productRepository.getPrices(unbarcoded.id)).size)
      assertEquals(1, unwrapSuccess(container.productRepository.getBatches(unbarcoded.id)).size)

      // Update product preserves stock balance
      val updated =
        unwrapSuccess(
          container.productRepository.updateProduct(
            unbarcoded.copy(productName = "Copper Wire Coil Heavy", sellingPricePaise = 58000L)
          )
        )
      assertEquals("Copper Wire Coil Heavy", updated.productName)
      assertEquals(58000L, updated.sellingPricePaise)
      assertEquals(10000L, updated.currentStockMilli)

      // Referenced product (has opening stock movement) MUST be blocked from deletion
      val blockedDelete = container.productRepository.deleteProduct(unbarcoded.id, "Test delete")
      assertTrue(blockedDelete is AppResult.Failure)
      assertTrue((blockedDelete as AppResult.Failure).error is AppError.ValidationError)

      // Unreferenced product (0 opening stock, no invoices/movements) CAN be soft-deleted
      val spare =
        unwrapSuccess(
          container.productRepository.createProduct(
            Product(productName = "Temporary Item", sellingPricePaise = 1000L, openingStockMilli = 0L)
          )
        )
      unwrapSuccess(container.productRepository.deleteProduct(spare.id, "No longer sold"))
      assertNull(unwrapSuccess(container.productRepository.getProductById(spare.id)))
    }

  @Test
  fun `6, 7, 14, and 15 - customer and supplier creation with opening balances and running ledgers`() =
    runBlocking {
      val customer =
        unwrapSuccess(
          container.customerRepository.createCustomer(
            Customer(
              customerName = "Mehta Hardware",
              phone = "9829012345",
              gstin = "08ABCDE1234F1Z5",
              openingBalancePaise = 100000L, // ₹1000.00 receivable
              creditLimitPaise = 500000L,
            ),
            addresses = listOf(CustomerAddress(customerId = 0L, addressLine = "MI Road, Jaipur", isDefault = true)),
          )
        )
      assertEquals(100000L, customer.currentBalancePaise)
      assertEquals(1, unwrapSuccess(container.customerRepository.getAddresses(customer.id)).size)

      val supplier =
        unwrapSuccess(
          container.supplierRepository.createSupplier(
            Supplier(
              supplierName = "Shree Cement Agency",
              phone = "9414012345",
              gstin = "08XYZDE1234F1Z5",
              openingBalancePaise = 250000L, // ₹2500.00 payable
            ),
            addresses = listOf(SupplierAddress(supplierId = 0L, addressLine = "RIICO Industrial Area", isDefault = true)),
          )
        )
      assertEquals(250000L, supplier.currentBalancePaise)
      assertEquals(1, unwrapSuccess(container.supplierRepository.getAddresses(supplier.id)).size)

      // Record purchase + payment for supplier
      val product =
        unwrapSuccess(
          container.productRepository.createProduct(
            Product(productName = "OPC Cement 50kg", sellingPricePaise = 40000L, gstRateBps = 2800, openingStockMilli = 0L)
          )
        )
      val purchase =
        unwrapSuccess(
          container.purchaseRepository.createPurchase(
            CreatePurchaseRequest(
              supplierId = supplier.id,
              items = listOf(CreatePurchaseItemInput(productId = product.id, quantityMilli = 10000L, purchaseRatePaise = 30000L, gstRateBps = 0)),
              paidAmountPaise = 100000L,
              paymentMethod = PaymentMethodType.BANK_TRANSFER,
            )
          )
        )
      assertEquals(300000L, purchase.totalAmountPaise)
      assertEquals(200000L, purchase.outstandingAmountPaise)

      // Supplier balance = 250,000 opening + 300,000 purchase - 100,000 immediate payment = 450,000
      assertEquals(450000L, unwrapSuccess(container.ledgerRepository.getSupplierBalancePaise(supplier.id)))
      val supplierLedger = unwrapSuccess(container.ledgerRepository.getSupplierLedger(supplier.id, PageRequest()))
      assertEquals(3, supplierLedger.totalCount)
    }

  @Test
  fun `8, 9, 10, 12, 13, 16, and 17 - GST billing, partial & multi-invoice payments, stock rollback, and idempotency`() =
    runBlocking {
      // Configure GST-registered Rajasthan (08) business
      unwrapSuccess(
        container.businessProfileRepository.saveProfile(
          BusinessProfile(
            businessName = "DKD Billing Store",
            ownerName = "Jagmohan Dhaked",
            phone = "9876543210",
            address = "Jaipur",
            isGstRegistered = true,
            gstin = "08ABCDE1234F1Z5",
            email = null,
            createdAtMillis = 1000L,
            updatedAtMillis = 1000L,
          )
        )
      )

      val itemA =
        unwrapSuccess(
          container.productRepository.createProduct(
            Product(productName = "LED Bulb 9W", sellingPricePaise = 10000L, gstRateBps = 1800, openingStockMilli = 10000L)
          )
        )
      val itemB =
        unwrapSuccess(
          container.productRepository.createProduct(
            Product(productName = "Switch Socket", sellingPricePaise = 5000L, gstRateBps = 1800, openingStockMilli = 2000L)
          )
        )
      val customer =
        unwrapSuccess(
          container.customerRepository.createCustomer(
            Customer(customerName = "Anil Electric", gstin = "08PQRST1234F1Z5", openingBalancePaise = 0L)
          )
        )

      // 13. Stock Rollback on failed multi-line invoice (itemA has enough stock, itemB only has 2.000 vs requested 5.000)
      val failedInvoice =
        container.invoiceRepository.createInvoice(
          CreateSalesInvoiceRequest(
            customerId = customer.id,
            items =
              listOf(
                CreateSalesInvoiceItemInput(productId = itemA.id, quantityMilli = 3000L),
                CreateSalesInvoiceItemInput(productId = itemB.id, quantityMilli = 5000L),
              ),
          )
        )
      assertTrue(failedInvoice is AppResult.Failure)
      // Verify itemA stock was NOT deducted and no invoice or ledger entry leaked
      assertEquals(10000L, unwrapSuccess(container.productRepository.getProductById(itemA.id))!!.currentStockMilli)
      assertEquals(0L, unwrapSuccess(container.ledgerRepository.getCustomerBalancePaise(customer.id)))
      assertEquals(0, unwrapSuccess(container.invoiceRepository.searchInvoices(PageRequest())).totalCount)

      // 8 & 17. Create valid invoice #1 with idempotency key + replay duplicate request
      val invRequest1 =
        CreateSalesInvoiceRequest(
          invoiceType = InvoiceType.TAX_INVOICE,
          customerId = customer.id,
          items = listOf(CreateSalesInvoiceItemInput(productId = itemA.id, quantityMilli = 2000L)), // 2 * 100 = 200 + 18% GST (18+18) = ₹236.00
          paidAmountPaise = 10000L, // Partial ₹100.00
          paymentMethod = PaymentMethodType.UPI,
          idempotencyKey = "inv-idem-001",
        )
      val invoice1 = unwrapSuccess(container.invoiceRepository.createInvoice(invRequest1))
      val duplicateInvoice1 = unwrapSuccess(container.invoiceRepository.createInvoice(invRequest1))
      assertEquals(invoice1.id, duplicateInvoice1.id)
      assertEquals(23600L, invoice1.grandTotalPaise)
      assertEquals(1800L, invoice1.cgstAmountPaise)
      assertEquals(1800L, invoice1.sgstAmountPaise)
      assertEquals(13600L, invoice1.dueAmountPaise)
      assertEquals(PaymentStatus.PARTIAL, invoice1.paymentStatus)
      assertEquals(8000L, unwrapSuccess(container.productRepository.getProductById(itemA.id))!!.currentStockMilli)

      // Create invoice #2 (₹59.00 unpaid)
      val invoice2 =
        unwrapSuccess(
          container.invoiceRepository.createInvoice(
            CreateSalesInvoiceRequest(
              customerId = customer.id,
              items = listOf(CreateSalesInvoiceItemInput(productId = itemB.id, quantityMilli = 1000L)), // ₹50 + 18% GST = ₹59.00
              paidAmountPaise = 0L,
            )
          )
        )
      assertEquals(5900L, invoice2.dueAmountPaise)
      assertEquals(PaymentStatus.UNPAID, invoice2.paymentStatus)

      // 9 & 10. Multi-invoice payment allocation settling remaining ₹136.00 of invoice1 + partial ₹29.00 of invoice2
      val paymentReq =
        RecordPaymentRequest(
          amountPaise = 16500L,
          paymentDirection = PaymentDirection.INBOUND,
          paymentMethod = PaymentMethodType.CASH,
          customerId = customer.id,
          allocations =
            listOf(
              PaymentAllocationInput("SALES_INVOICE", invoice1.id, 13600L),
              PaymentAllocationInput("SALES_INVOICE", invoice2.id, 2900L),
            ),
          idempotencyKey = "pay-idem-001",
        )
      val payment = unwrapSuccess(container.paymentRepository.recordPayment(paymentReq))
      val duplicatePayment = unwrapSuccess(container.paymentRepository.recordPayment(paymentReq))
      assertEquals(payment.id, duplicatePayment.id)

      val refreshedInv1 = unwrapSuccess(container.invoiceRepository.getInvoiceById(invoice1.id))!!
      val refreshedInv2 = unwrapSuccess(container.invoiceRepository.getInvoiceById(invoice2.id))!!
      assertEquals(PaymentStatus.PAID, refreshedInv1.paymentStatus)
      assertEquals(0L, refreshedInv1.dueAmountPaise)
      assertEquals(PaymentStatus.PARTIAL, refreshedInv2.paymentStatus)
      assertEquals(3000L, refreshedInv2.dueAmountPaise)

      // Customer balance = 23,600 (inv1) - 10,000 (initial) + 5,900 (inv2) - 16,500 (multi-alloc) = 3,000
      assertEquals(3000L, unwrapSuccess(container.ledgerRepository.getCustomerBalancePaise(customer.id)))
      val ledgerEntries = unwrapSuccess(container.ledgerRepository.getCustomerLedger(customer.id, PageRequest()))
      assertEquals(4, ledgerEntries.totalCount)

      // 12. Stock adjustment + expense recording
      val adjMovement =
        unwrapSuccess(
          container.inventoryRepository.adjustStock(
            AdjustStockRequest(
              productId = itemA.id,
              adjustmentType = StockMovementType.DAMAGED_STOCK,
              quantityMilli = 1000L,
              reason = "1 bulb cracked",
            )
          )
        )
      assertEquals(7000L, adjMovement.newStockMilli)

      val exp =
        unwrapSuccess(
          container.expenseRepository.recordExpense(
            Expense(
              title = "Shop Electricity Bill",
              categoryName = "Electricity & Utilities",
              amountPaise = 125000L,
              expenseDateMillis = System.currentTimeMillis(),
            )
          )
        )
      assertTrue(exp.id > 0L)

      // 16. Explicit transaction rollback check
      val rollbackResult =
        container.databaseService.runInTransaction {
          container.database.inventoryAndSystemDao().insertStockLocation(
            com.example.data.database.entities.StockLocationEntity(
              name = "Should Rollback",
              code = "ROLLBACK_TMP",
              createdAt = System.currentTimeMillis(),
            )
          )
          throw IllegalStateException("Forced failure to test SQLite rollback")
        }
      assertTrue(rollbackResult is AppResult.Failure)
      val locations = unwrapSuccess(container.inventoryRepository.getActiveLocations())
      assertTrue(locations.none { it.code == "ROLLBACK_TMP" })
    }
}
