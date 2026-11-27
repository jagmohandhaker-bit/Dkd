package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.example.app.AppContainer
import com.example.core.errors.AppResult
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.PageRequest
import com.example.domain.models.Customer
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.Product
import com.example.domain.models.ReminderChannel
import com.example.domain.models.ReminderStatus
import com.example.domain.models.UdhaarPriority
import com.example.domain.repositories.CreateSalesInvoiceItemInput
import com.example.domain.repositories.CreateSalesInvoiceRequest
import com.example.domain.repositories.PaymentAllocationInput
import com.example.domain.repositories.RecordPaymentRequest
import com.example.domain.repositories.ScheduleReminderRequest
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
class UdhaarAndReminderTest {

  private lateinit var context: Context
  private lateinit var container: AppContainer

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val prefsFile = File(context.cacheDir, "udhaar_test_${UUID.randomUUID()}.preferences_pb")
    val ds = PreferenceDataStoreFactory.create { prefsFile }
    container = AppContainer(context, inMemoryDatabase = true, testDataStore = ds)
  }

  @After
  fun tearDown() {
    container.database.close()
  }

  @Test
  fun `udhaar priority, ageing buckets, follow-up schedule idempotency, pause or exclude, and auto-cancel on full pay work`() =
    runBlocking {
      val now = System.currentTimeMillis()
      val custOverdue =
        (container.customerRepository.createCustomer(
          Customer(customerName = "Overdue Store", phone = "9811111111")
        ) as AppResult.Success).data
      val custUpcoming =
        (container.customerRepository.createCustomer(
          Customer(customerName = "Upcoming Store", phone = "9822222222")
        ) as AppResult.Success).data
      val prod =
        (container.productRepository.createProduct(
          Product(
            productName = "Atta 10kg",
            sellingPricePaise = 42000L,
            purchasePricePaise = 36000L,
            openingStockMilli = 100_000L,
          )
        ) as AppResult.Success).data

      // Invoice 1: 10 days overdue
      val inv1 =
        (container.invoiceRepository.createInvoice(
          CreateSalesInvoiceRequest(
            customerId = custOverdue.id,
            invoiceDateMillis = DateTimeHelper.addDaysIst(now, -20),
            dueDateMillis = DateTimeHelper.addDaysIst(now, -10),
            items = listOf(CreateSalesInvoiceItemInput(productId = prod.id, quantityMilli = 2_000L)),
            paidAmountPaise = 0L,
            paymentMethod = PaymentMethodType.CREDIT,
          )
        ) as AppResult.Success).data

      // Invoice 2: Due in +5 days
      container.invoiceRepository.createInvoice(
        CreateSalesInvoiceRequest(
          customerId = custUpcoming.id,
          invoiceDateMillis = now,
          dueDateMillis = DateTimeHelper.addDaysIst(now, 5),
          items = listOf(CreateSalesInvoiceItemInput(productId = prod.id, quantityMilli = 1_000L)),
          paidAmountPaise = 0L,
          paymentMethod = PaymentMethodType.CREDIT,
        )
      )

      val summary = (container.udhaarAndReminderRepository.getUdhaarDashboardSummary(now) as AppResult.Success).data
      assertEquals(2, summary.customersWithOutstandingCount)
      assertEquals(1, summary.overdueCustomersCount)
      assertEquals(inv1.dueAmountPaise, summary.totalOverdueAmountPaise)

      val recoveryList =
        (container.udhaarAndReminderRepository.getUdhaarRecoveryCustomers(nowMillis = now) as AppResult.Success).data
      assertEquals(UdhaarPriority.OVERDUE, recoveryList.first { it.customer.id == custOverdue.id }.priority)
      assertEquals(UdhaarPriority.UPCOMING, recoveryList.first { it.customer.id == custUpcoming.id }.priority)

      // Analytics Ageing Bucket (10 days overdue -> bucket8To15Paise)
      val analytics =
        (container.udhaarAndReminderRepository.getUdhaarRecoveryAnalytics(
          startMillis = DateTimeHelper.addDaysIst(now, -30),
          endMillis = DateTimeHelper.endOfDayIst(now),
          nowMillis = now,
        ) as AppResult.Success).data
      val overdueBucket = analytics.ageingBuckets.first { it.customerId == custOverdue.id }
      assertEquals(inv1.dueAmountPaise, overdueBucket.bucket8To15Paise)

      // Generate configured follow-up schedule twice -> idempotent (no duplicates)
      val sched1 =
        (container.udhaarAndReminderRepository.generateConfiguredFollowUpSchedule(
          customerId = custOverdue.id,
          invoiceId = inv1.id,
          baseDueDateMillis = now,
        ) as AppResult.Success).data
      val sched2 =
        (container.udhaarAndReminderRepository.generateConfiguredFollowUpSchedule(
          customerId = custOverdue.id,
          invoiceId = inv1.id,
          baseDueDateMillis = now,
        ) as AppResult.Success).data
      assertEquals(5, sched1.size) // Default 1,3,7,15,30
      assertEquals(sched1.map { it.id }, sched2.map { it.id })

      // Log external WhatsApp action
      val extLog =
        container.udhaarAndReminderRepository.recordExternalMessageAction(
          customerId = custOverdue.id,
          invoiceId = inv1.id,
          channel = ReminderChannel.WHATSAPP,
          message = "Pay due please",
          actionStatus = ReminderStatus.SENT_THROUGH_USER_ACTION,
        )
      assertTrue(extLog is AppResult.Success)

      // Full payment must cancel remaining scheduled reminders for that customer
      val payRes =
        container.paymentRepository.recordPayment(
          RecordPaymentRequest(
            customerId = custOverdue.id,
            amountPaise = inv1.dueAmountPaise,
            paymentDirection = PaymentDirection.INBOUND,
            paymentMethod = PaymentMethodType.UPI,
            allocations = listOf(PaymentAllocationInput("SALES_INVOICE", inv1.id, inv1.dueAmountPaise)),
          )
        )
      assertTrue(payRes is AppResult.Success)
      val hist =
        (container.udhaarAndReminderRepository.searchReminderHistory(
          customerId = custOverdue.id,
          status = ReminderStatus.SCHEDULED,
          request = PageRequest(),
        ) as AppResult.Success).data.items
      assertEquals(0, hist.size)

      // Excluded customer must not accept new reminders
      container.customerRepository.updateReminderFlags(custUpcoming.id, remindersPaused = false, excludedFromReminders = true)
      val blocked =
        container.udhaarAndReminderRepository.scheduleReminder(
          ScheduleReminderRequest(
            customerId = custUpcoming.id,
            scheduledAtMillis = DateTimeHelper.addDaysIst(now, 1),
          )
        )
      assertTrue(blocked is AppResult.Failure)
    }
}
