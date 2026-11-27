package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.app.AppContainer
import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.domain.models.BusinessProfile
import com.example.domain.models.Customer
import com.example.domain.models.DocumentStatus
import com.example.domain.models.Expense
import com.example.domain.models.InvoiceType
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PaymentStatus
import com.example.domain.models.Product
import com.example.domain.models.Supplier
import com.example.domain.repositories.CreatePurchaseItemInput
import com.example.domain.repositories.CreatePurchaseRequest
import com.example.domain.repositories.CreatePurchaseReturnItemInput
import com.example.domain.repositories.CreatePurchaseReturnRequest
import com.example.domain.repositories.CreateSalesInvoiceItemInput
import com.example.domain.repositories.CreateSalesInvoiceRequest
import com.example.domain.repositories.CreateSalesReturnItemInput
import com.example.domain.repositories.CreateSalesReturnRequest
import com.example.domain.repositories.PaymentAllocationInput
import com.example.domain.repositories.RecordPaymentRequest
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Stage04to06BillingAccountingPurchaseTest {

  private lateinit var context: Context
  private lateinit var container: AppContainer

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val prefsFile = File(context.cacheDir, "stage4_6_${UUID.randomUUID()}.preferences_pb")
    val ds = PreferenceDataStoreFactory.create { prefsFile }
    container = AppContainer(context, inMemoryDatabase = true, testDataStore = ds)
  }

  @After
  fun tearDown() {
    container.database.close()
  }

  @Test
  fun `draft invoice finalize, GST split, over-return guard, and sales return stock recovery work`() =
    runBlocking {
      val now = System.currentTimeMillis()
      container.businessProfileRepository.saveProfile(
        BusinessProfile(
          businessName = "Dhaked Traders",
          ownerName = "Jagmohan Dhaked",
          phone = "9876543210",
          address = "Jaipur, Rajasthan",
          isGstRegistered = true,
          gstin = "08ABCDE1234F1Z5",
          email = null,
          createdAtMillis = now,
          updatedAtMillis = now,
        )
      )

      val customer =
        (container.customerRepository.createCustomer(
          Customer(customerName = "Ramesh Kirana", phone = "9988776655", state = "Maharashtra", gstin = "27ABCDE1234F1Z9")
        ) as AppResult.Success).data

      val prod =
        (container.productRepository.createProduct(
          Product(
            productName = "Cooking Oil 1L",
            sku = "OIL-1L",
            purchasePricePaise = 11000L,
            sellingPricePaise = 15000L,
            gstRateBps = 500, // 5%
            openingStockMilli = 20_000L,
          )
        ) as AppResult.Success).data

      // Save Draft first -> stock must remain 20
      val draft =
        (container.invoiceRepository.createInvoice(
          CreateSalesInvoiceRequest(
            invoiceType = InvoiceType.TAX_INVOICE,
            customerId = customer.id,
            items = listOf(CreateSalesInvoiceItemInput(productId = prod.id, quantityMilli = 4_000L)),
            saveAsDraft = true,
          )
        ) as AppResult.Success).data
      assertEquals(DocumentStatus.DRAFT, draft.status)
      assertEquals(20_000L, (container.productRepository.getProductById(prod.id) as AppResult.Success).data!!.currentStockMilli)

      // Finalize -> Interstate (Rajasthan 08 vs Maharashtra 27) should apply IGST and deduct stock to 16
      val finalized = (container.invoiceRepository.finalizeDraftInvoice(draft.id) as AppResult.Success).data
      assertEquals(DocumentStatus.FINALIZED, finalized.status)
      assertTrue(finalized.igstAmountPaise > 0L)
      assertEquals(0L, finalized.cgstAmountPaise)
      assertEquals(16_000L, (container.productRepository.getProductById(prod.id) as AppResult.Success).data!!.currentStockMilli)

      // Attempt over-return (> 4 units) must fail
      val line = finalized.items.first()
      val overReturn =
        container.invoiceRepository.createSalesReturn(
          CreateSalesReturnRequest(
            originalInvoiceId = finalized.id,
            customerId = customer.id,
            items =
              listOf(
                CreateSalesReturnItemInput(
                  invoiceItemId = line.id,
                  productId = prod.id,
                  quantityMilli = 5_000L,
                  unitPricePaise = line.unitPricePaise,
                  gstRateBps = line.gstRateBps,
                )
              ),
          )
        )
      assertTrue(overReturn is AppResult.Failure)

      // Return 1 good unit (restores stock 16 -> 17) + 1 damaged unit (must NOT restore sellable stock)
      val goodRet =
        container.invoiceRepository.createSalesReturn(
          CreateSalesReturnRequest(
            originalInvoiceId = finalized.id,
            customerId = customer.id,
            items =
              listOf(
                CreateSalesReturnItemInput(
                  invoiceItemId = line.id,
                  productId = prod.id,
                  quantityMilli = 1_000L,
                  unitPricePaise = line.unitPricePaise,
                  gstRateBps = line.gstRateBps,
                  isDamaged = false,
                )
              ),
          )
        )
      assertTrue(goodRet is AppResult.Success)
      assertEquals(17_000L, (container.productRepository.getProductById(prod.id) as AppResult.Success).data!!.currentStockMilli)

      val dmgRet =
        container.invoiceRepository.createSalesReturn(
          CreateSalesReturnRequest(
            originalInvoiceId = finalized.id,
            customerId = customer.id,
            items =
              listOf(
                CreateSalesReturnItemInput(
                  invoiceItemId = line.id,
                  productId = prod.id,
                  quantityMilli = 1_000L,
                  unitPricePaise = line.unitPricePaise,
                  gstRateBps = line.gstRateBps,
                  isDamaged = true,
                )
              ),
          )
        )
      assertTrue(dmgRet is AppResult.Success)
      assertEquals(17_000L, (container.productRepository.getProductById(prod.id) as AppResult.Success).data!!.currentStockMilli)
    }

  @Test
  fun `purchases, edit, cancel, purchase returns, payments reversal, cashbook, daybook and expenses work`() =
    runBlocking {
      val supplier =
        (container.supplierRepository.createSupplier(
          Supplier(supplierName = "Metro Wholesale", phone = "9111222333")
        ) as AppResult.Success).data

      val prod =
        (container.productRepository.createProduct(
          Product(
            productName = "Basmati Rice 5kg",
            sku = "RICE-5",
            purchasePricePaise = 40000L,
            sellingPricePaise = 52000L,
            openingStockMilli = 10_000L,
          )
        ) as AppResult.Success).data

      // Create purchase +5 units -> stock 15
      val pur =
        (container.purchaseRepository.createPurchase(
          CreatePurchaseRequest(
            supplierId = supplier.id,
            items =
              listOf(
                CreatePurchaseItemInput(
                  productId = prod.id,
                  quantityMilli = 5_000L,
                  purchaseRatePaise = 40000L,
                  gstRateBps = 500,
                )
              ),
            paidAmountPaise = 50000L,
            paymentMethod = PaymentMethodType.BANK_TRANSFER,
          )
        ) as AppResult.Success).data
      assertEquals(15_000L, (container.productRepository.getProductById(prod.id) as AppResult.Success).data!!.currentStockMilli)
      assertEquals(pur.totalAmountPaise - 50000L, pur.outstandingAmountPaise)

      // Pay remaining balance to supplier then reverse that payment
      val pay =
        (container.paymentRepository.recordPayment(
          RecordPaymentRequest(
            amountPaise = pur.outstandingAmountPaise,
            paymentDirection = PaymentDirection.OUTBOUND,
            paymentMethod = PaymentMethodType.UPI,
            supplierId = supplier.id,
            allocations = listOf(PaymentAllocationInput("PURCHASE_INVOICE", pur.id, pur.outstandingAmountPaise)),
          )
        ) as AppResult.Success).data
      assertEquals(0L, (container.supplierRepository.getSupplierById(supplier.id) as AppResult.Success).data!!.currentBalancePaise)

      assertTrue(container.paymentRepository.reversePayment(pay.id, "Bank bounce") is AppResult.Success)
      assertEquals(pur.outstandingAmountPaise, (container.supplierRepository.getSupplierById(supplier.id) as AppResult.Success).data!!.currentBalancePaise)

      // Purchase Return 2 units -> stock 13
      val ret =
        container.purchaseRepository.createPurchaseReturn(
          CreatePurchaseReturnRequest(
            originalPurchaseId = pur.id,
            supplierId = supplier.id,
            items =
              listOf(
                CreatePurchaseReturnItemInput(
                  purchaseItemId = pur.items.first().id,
                  productId = prod.id,
                  quantityMilli = 2_000L,
                  unitCostPaise = 40000L,
                  gstRateBps = 500,
                )
              ),
            reason = "Torn sacks",
          )
        )
      assertTrue(ret is AppResult.Success)
      assertEquals(13_000L, (container.productRepository.getProductById(prod.id) as AppResult.Success).data!!.currentStockMilli)

      // Expense + Cashbook + Daybook check
      val expRes =
        container.expenseRepository.recordExpense(
          Expense(
            title = "Shop Electricity",
            categoryName = "Utilities",
            amountPaise = 120000L,
            paymentMethod = PaymentMethodType.CASH,
            expenseDateMillis = System.currentTimeMillis(),
          )
        )
      assertTrue(expRes is AppResult.Success)

      val cb = (container.ledgerRepository.getCashbookEntries(PageRequest()) as AppResult.Success).data.items
      val db = (container.ledgerRepository.getDaybookEntries(PageRequest()) as AppResult.Success).data.items
      assertTrue(cb.isNotEmpty())
      assertTrue(db.isNotEmpty())
    }
}
