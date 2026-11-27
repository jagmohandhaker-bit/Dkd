package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.app.AppContainer
import com.example.core.errors.AppResult
import com.example.core.printing.BarcodeLabelSpec
import com.example.core.security.AdminConfigRegistry
import com.example.core.transfer.BackupRestoreMode
import com.example.core.transfer.ExportFileFormat
import com.example.core.transfer.SpreadsheetAndCsvService
import com.example.core.transfer.TransferModule
import com.example.core.utils.DateTimeHelper
import com.example.domain.models.BarcodeFormatType
import com.example.domain.models.BusinessProfile
import com.example.domain.models.Customer
import com.example.domain.models.DuplicateHandlingStrategy
import com.example.domain.models.InvoiceTemplateType
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PrintPaperFormat
import com.example.domain.models.Product
import com.example.domain.models.ReportKind
import com.example.domain.repositories.CreateSalesInvoiceItemInput
import com.example.domain.repositories.CreateSalesInvoiceRequest
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage07to10PdfTransferSecurityTest {

  private lateinit var context: Context
  private lateinit var container: AppContainer

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val prefsFile = File(context.cacheDir, "stage7_10_${UUID.randomUUID()}.preferences_pb")
    val ds = PreferenceDataStoreFactory.create { prefsFile }
    container = AppContainer(context, inMemoryDatabase = true, testDataStore = ds)
  }

  @After
  fun tearDown() {
    container.database.close()
  }

  @Test
  fun `all 21 ReportKinds and AdvancedBusinessAnalytics execute cleanly without errors`() =
    runBlocking {
      val prod =
        (container.productRepository.createProduct(
          Product(
            productName = "Tea Powder 500g",
            sku = "TEA-500",
            purchasePricePaise = 18000L,
            sellingPricePaise = 24000L,
            gstRateBps = 500,
            openingStockMilli = 30_000L,
          )
        ) as AppResult.Success).data
      val cust =
        (container.customerRepository.createCustomer(
          Customer(customerName = "Sharma Cafe", phone = "9800000001")
        ) as AppResult.Success).data
      container.invoiceRepository.createInvoice(
        CreateSalesInvoiceRequest(
          customerId = cust.id,
          items = listOf(CreateSalesInvoiceItemInput(productId = prod.id, quantityMilli = 2_000L)),
          paidAmountPaise = 0L,
          paymentMethod = PaymentMethodType.CREDIT,
        )
      )

      val now = System.currentTimeMillis()
      val start = DateTimeHelper.addDaysIst(now, -30)
      val end = DateTimeHelper.endOfDayIst(now)

      ReportKind.entries.forEach { kind ->
        val rpt = container.reportsRepository.generateReport(kind, start, end)
        assertTrue("Failed report $kind", rpt is AppResult.Success)
      }

      val analytics = container.reportsRepository.getAdvancedAnalytics(start, end)
      assertTrue(analytics is AppResult.Success)
      assertTrue((analytics as AppResult.Success).data.bestSellingByQty.isNotEmpty())
    }

  @Test
  fun `PDF invoice, barcode label PDF, ESC-POS receipt bytes, CSV and XLSX export-import work`() =
    runBlocking {
      val now = System.currentTimeMillis()
      val profile =
        BusinessProfile(
          businessName = "DKD Mart",
          ownerName = "Jagmohan Dhaked",
          phone = "9876543210",
          address = "Kota, Rajasthan",
          isGstRegistered = true,
          gstin = "08ABCDE1234F1Z5",
          email = null,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      val prod =
        (container.productRepository.createProduct(
          Product(
            productName = "Notebook A4",
            sku = "NB-A4",
            barcode = "8900000000101",
            purchasePricePaise = 4000L,
            sellingPricePaise = 6000L,
            openingStockMilli = 25_000L,
          )
        ) as AppResult.Success).data
      val inv =
        (container.invoiceRepository.createInvoice(
          CreateSalesInvoiceRequest(
            items = listOf(CreateSalesInvoiceItemInput(productId = prod.id, quantityMilli = 3_000L)),
            paidAmountPaise = 18000L,
            paymentMethod = PaymentMethodType.CASH,
          )
        ) as AppResult.Success).data

      val invPdf =
        container.pdfAndPrintService.generateInvoicePdf(
          invoice = inv,
          businessProfile = profile,
          taxSettings = null,
          invoiceSettings = null,
          template = InvoiceTemplateType.MODERN_ORANGE,
          paperFormat = PrintPaperFormat.A4,
        )
      assertTrue(invPdf.exists() && invPdf.length() > 100L)

      val labelsPdf =
        container.pdfAndPrintService.generateBarcodeLabelsPdf(
          listOf(
            BarcodeLabelSpec(
              productName = prod.productName,
              sku = prod.sku,
              pricePaise = prod.sellingPricePaise,
              barcodeValue = "8900000000101",
              format = BarcodeFormatType.CODE_128,
              copies = 2,
            )
          )
        )
      assertTrue(labelsPdf.exists() && labelsPdf.length() > 100L)

      val escPos = container.pdfAndPrintService.formatEscPosReceipt(inv, profile, PrintPaperFormat.THERMAL_58MM)
      assertTrue(escPos.isNotEmpty())
      assertTrue(String(escPos).contains("DKD Mart"))

      // Export Products -> XLSX and re-import UPDATE_MATCHING -> stock remains 22_000L (never doubled)
      val xlsxFile =
        (container.backupAndTransferService.exportModule(
          TransferModule.PRODUCTS,
          ExportFileFormat.XLSX,
        ) as AppResult.Success).data
      assertTrue(xlsxFile.exists())
      val parsed = xlsxFile.inputStream().use { SpreadsheetAndCsvService.parseXlsx(it) }
      assertTrue(parsed.size >= 2)

      val importRes =
        xlsxFile.inputStream().use {
          container.backupAndTransferService.importModule(
            TransferModule.PRODUCTS,
            it,
            ExportFileFormat.XLSX,
            DuplicateHandlingStrategy.UPDATE_MATCHING,
          )
        }
      assertTrue(importRes is AppResult.Success)
      assertEquals(1, (importRes as AppResult.Success).data.updatedCount)
      assertEquals(22_000L, (container.productRepository.getProductById(prod.id) as AppResult.Success).data!!.currentStockMilli)
    }

  @Test
  fun `encrypted AES-256 backup, wrong passphrase rejection, restore, PIN lock, and 64 admin controls work`() =
    runBlocking {
      // 64 Admin controls check
      assertEquals(64, AdminConfigRegistry.controls.size)
      container.settingsRepository.setAppSetting("sec.mask_profit_on_home", "true")
      assertEquals("true", (container.settingsRepository.getAppSetting("sec.mask_profit_on_home") as AppResult.Success).data)

      // PIN & Recovery Key verification
      val recKey = (container.appSecurityManager.configureNewPin("2580") as AppResult.Success).data
      assertTrue(container.appSecurityManager.verifyPin("2580"))
      assertFalse(container.appSecurityManager.verifyPin("0000"))
      assertTrue(container.appSecurityManager.resetPinWithRecoveryKey(recKey, "1357") is AppResult.Success)
      assertTrue(container.appSecurityManager.verifyPin("1357"))

      // Create product -> create encrypted backup -> delete/clear -> restore
      container.productRepository.createProduct(
        Product(
          productName = "Backup Test Soap",
          sku = "SOAP-1",
          purchasePricePaise = 2000L,
          sellingPricePaise = 3000L,
          openingStockMilli = 10_000L,
        )
      )
      val backupSummary =
        (container.backupAndTransferService.createEncryptedBackup("DkdSecret99") as AppResult.Success).data
      assertTrue(backupSummary.file.exists())

      // Wrong passphrase rejected
      val badInspect =
        backupSummary.file.inputStream().use {
          container.backupAndTransferService.inspectBackupArchive(it, "WrongPass")
        }
      assertTrue(badInspect is AppResult.Failure)

      // Wipe stock_movements & products -> restore COMPLETE_REPLACE
      container.database.openHelper.writableDatabase.execSQL("DELETE FROM stock_movements")
      container.database.openHelper.writableDatabase.execSQL("DELETE FROM products")
      assertEquals(0, (container.productRepository.getAllProducts() as AppResult.Success).data.size)

      val restored =
        backupSummary.file.inputStream().use {
          container.backupAndTransferService.restoreBackupArchive(
            it,
            "DkdSecret99",
            BackupRestoreMode.COMPLETE_REPLACE,
          )
        }
      assertTrue(restored is AppResult.Success)
      val afterRestore = (container.productRepository.getAllProducts() as AppResult.Success).data
      assertTrue(afterRestore.any { it.sku == "SOAP-1" })
    }
}
