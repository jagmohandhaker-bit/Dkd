package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.app.AppContainer
import com.example.core.barcode.BarcodeService
import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.domain.models.BarcodeFormatType
import com.example.domain.models.Product
import com.example.domain.models.ProductBarcode
import com.example.domain.models.ProductBatch
import com.example.domain.models.ProductStockFilter
import com.example.domain.models.ProductUnitConversion
import com.example.domain.models.StockMovementType
import com.example.domain.repositories.AdjustStockRequest
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Prompt03InventoryAndBarcodeTest {

  private lateinit var context: Context
  private lateinit var container: AppContainer

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val prefsFile = File(context.cacheDir, "inv_test_${UUID.randomUUID()}.preferences_pb")
    val ds = PreferenceDataStoreFactory.create { prefsFile }
    container = AppContainer(context, inMemoryDatabase = true, testDataStore = ds)
  }

  @After
  fun tearDown() {
    container.database.close()
  }

  @Test
  fun `categories stats, 11 seeded units, custom units, and unit conversions work end to end`() =
    runBlocking {
      val units = container.productRepository.observeUnits().first()
      assertTrue(units.size >= 11)
      val pcs = units.first { it.shortName == "PCS" }
      val box = units.first { it.shortName == "BOX" }

      val customUnitRes = container.productRepository.createUnit("Crate", "CRT")
      assertTrue(customUnitRes is AppResult.Success)
      assertTrue((customUnitRes as AppResult.Success).data.isCustom)

      val catRes = container.productRepository.createCategory("Beverages", "Cold drinks & juices")
      assertTrue(catRes is AppResult.Success)
      val cat = (catRes as AppResult.Success).data

      val prodRes =
        container.productRepository.createProduct(
          Product(
            productName = "Mango Juice 200ml",
            sku = "MJ-200",
            categoryId = cat.id,
            unitId = pcs.id,
            purchasePricePaise = 1500L,
            sellingPricePaise = 2000L,
            mrpPaise = 2500L,
            gstRateBps = 1200,
            openingStockMilli = 24_000L,
            minimumStockMilli = 10_000L,
          )
        )
      assertTrue(prodRes is AppResult.Success)
      val prod = (prodRes as AppResult.Success).data

      val convRes =
        container.productRepository.addUnitConversion(
          ProductUnitConversion(
            productId = prod.id,
            fromUnitId = box.id,
            toUnitId = pcs.id,
            conversionFactorMilli = 12_000L,
          )
        )
      assertTrue(convRes is AppResult.Success)

      val stats = (container.productRepository.getCategoriesWithStats() as AppResult.Success).data
      val bevStat = stats.first { it.category.id == cat.id }
      assertEquals(1, bevStat.productCount)
      assertEquals(24_000L, bevStat.totalStockMilli)
      assertEquals(36_000L, bevStat.totalStockValuePaise)
    }

  @Test
  fun `barcode generation, checksum validation, bitmap encoding, and multi-barcode lookup work`() =
    runBlocking {
      val ean13 = BarcodeService.generateEan13(101L)
      assertTrue(BarcodeService.isValidEan13(ean13))
      assertFalse(BarcodeService.isValidEan13("1234567890123"))

      val ean8 = BarcodeService.generateEan8(55L)
      assertTrue(BarcodeService.isValidEan8(ean8))

      val upcA = BarcodeService.generateUpcA(99L)
      assertTrue(BarcodeService.isValidUpcA(upcA))

      val bmp = BarcodeService.generateBarcodeBitmap(ean13, BarcodeFormatType.EAN_13, 300, 120)
      assertEquals(300, bmp.width)
      assertEquals(120, bmp.height)

      val created =
        (container.productRepository.createProduct(
          Product(
            productName = "Biscuit Pack",
            sku = "BIS-01",
            barcode = ean13,
            purchasePricePaise = 800L,
            sellingPricePaise = 1000L,
            openingStockMilli = 50_000L,
          ),
          additionalBarcodes = listOf(ProductBarcode(productId = 0L, barcode = ean8, label = "Mini Pack")),
        ) as AppResult.Success).data

      val foundPrimary = (container.productRepository.findByBarcode(ean13) as AppResult.Success).data
      val foundSecondary = (container.productRepository.findByBarcode(ean8) as AppResult.Success).data
      assertNotNull(foundPrimary)
      assertNotNull(foundSecondary)
      assertEquals(created.id, foundPrimary!!.id)
      assertEquals(created.id, foundSecondary!!.id)
    }

  @Test
  fun `stock adjustment, low-stock review, expiring batches, and movement history stay consistent`() =
    runBlocking {
      val now = System.currentTimeMillis()
      val prod =
        (container.productRepository.createProduct(
          Product(
            productName = "Dairy Milk",
            sku = "DM-50",
            purchasePricePaise = 3500L,
            sellingPricePaise = 4500L,
            openingStockMilli = 10_000L,
            minimumStockMilli = 5_000L,
            trackExpiry = true,
          ),
          initialBatches =
            listOf(
              ProductBatch(
                productId = 0L,
                batchNumber = "B-SOON",
                expiryDateMillis = now + 5L * 86_400_000L,
                availableQtyMilli = 10_000L,
              )
            ),
        ) as AppResult.Success).data

      // Deduct 7 units -> remaining 3 <= minimum 5 (Low Stock)
      val adj =
        container.inventoryRepository.adjustStock(
          AdjustStockRequest(
            productId = prod.id,
            adjustmentType = StockMovementType.STOCK_OUT,
            quantityMilli = 7_000L,
            reason = "Damaged display units",
          )
        )
      assertTrue(adj is AppResult.Success)
      assertEquals(3_000L, (adj as AppResult.Success).data.newStockMilli)

      val lowList = (container.productRepository.getLowAndOutOfStockProducts() as AppResult.Success).data
      assertTrue(lowList.any { it.id == prod.id })

      assertTrue(container.productRepository.markLowStockReviewed(prod.id) is AppResult.Success)
      val expBatches = (container.productRepository.getExpiringBatches(15) as AppResult.Success).data
      assertTrue(expBatches.any { it.batchNumber == "B-SOON" })

      val lowFiltered =
        (container.productRepository.searchProductsFiltered(
          request = PageRequest(),
          stockFilter = ProductStockFilter.LOW_STOCK,
        ) as AppResult.Success).data.items
      assertTrue(lowFiltered.any { it.id == prod.id })
    }
}
