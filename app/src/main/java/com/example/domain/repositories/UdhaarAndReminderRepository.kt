package com.example.domain.repositories

import com.example.core.errors.AppResult
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.domain.models.PaymentReminder
import com.example.domain.models.ReminderChannel
import com.example.domain.models.ReminderStatus
import com.example.domain.models.SalesInvoice
import com.example.domain.models.UdhaarDashboardSummary
import com.example.domain.models.UdhaarPriority
import com.example.domain.models.UdhaarRecoveryAnalytics
import com.example.domain.models.UdhaarRecoveryCustomer
import com.example.domain.models.UdhaarSortOrder

data class ScheduleReminderRequest(
  val customerId: Long,
  val invoiceId: Long? = null,
  val scheduledAtMillis: Long,
  val channel: ReminderChannel = ReminderChannel.NOTIFICATION,
  val reminderType: String = "CUSTOM",
  val message: String? = null,
  val idempotencyKey: String? = null,
)

interface UdhaarAndReminderRepository {
  suspend fun computeUdhaarSummaryInternal(nowMillis: Long = System.currentTimeMillis()): UdhaarDashboardSummary

  suspend fun getUdhaarDashboardSummary(
    nowMillis: Long = System.currentTimeMillis()
  ): AppResult<UdhaarDashboardSummary>

  suspend fun getUdhaarRecoveryCustomers(
    query: String = "",
    priorityFilter: UdhaarPriority? = null,
    sortOrder: UdhaarSortOrder = UdhaarSortOrder.HIGHEST_OUTSTANDING,
    nowMillis: Long = System.currentTimeMillis(),
  ): AppResult<List<UdhaarRecoveryCustomer>>

  suspend fun getCustomerOutstandingInvoices(customerId: Long): AppResult<List<SalesInvoice>>

  suspend fun getUdhaarRecoveryAnalytics(
    startMillis: Long,
    endMillis: Long,
    nowMillis: Long = System.currentTimeMillis(),
  ): AppResult<UdhaarRecoveryAnalytics>

  suspend fun scheduleReminder(request: ScheduleReminderRequest): AppResult<PaymentReminder>

  suspend fun generateConfiguredFollowUpSchedule(
    customerId: Long,
    invoiceId: Long? = null,
    baseDueDateMillis: Long = System.currentTimeMillis(),
  ): AppResult<List<PaymentReminder>>

  suspend fun rescheduleReminder(reminderId: Long, newScheduledAtMillis: Long): AppResult<Unit>

  suspend fun cancelReminder(reminderId: Long): AppResult<Unit>

  suspend fun setAllRemindersPaused(paused: Boolean): AppResult<Unit>

  suspend fun getScheduledRemindersInRange(
    startMillis: Long,
    endMillis: Long,
  ): AppResult<List<PaymentReminder>>

  suspend fun searchReminderHistory(
    customerId: Long? = null,
    status: ReminderStatus? = null,
    request: PageRequest,
  ): AppResult<PagedResult<PaymentReminder>>

  suspend fun recordExternalMessageAction(
    customerId: Long,
    invoiceId: Long?,
    channel: ReminderChannel,
    message: String,
    actionStatus: ReminderStatus = ReminderStatus.OPENED,
  ): AppResult<PaymentReminder>

  suspend fun buildDefaultReminderMessage(
    customerName: String,
    outstandingPaise: Long,
    dueDateMillis: Long? = null,
    invoiceNumber: String? = null,
  ): String

  suspend fun buildPaymentReceiptMessage(
    customerName: String,
    paidPaise: Long,
    remainingPaise: Long,
    paymentNumber: String,
    paymentMethodLabel: String,
  ): String
}
