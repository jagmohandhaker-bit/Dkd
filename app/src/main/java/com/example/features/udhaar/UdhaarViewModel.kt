package com.example.features.udhaar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.storage.AppPreferencesState
import com.example.core.storage.LocalPreferencesDataSource
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.core.utils.PageRequest
import com.example.domain.models.BusinessProfile
import com.example.domain.models.Customer
import com.example.domain.models.DateRangePreset
import com.example.domain.models.Payment
import com.example.domain.models.PaymentDirection
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PaymentReminder
import com.example.domain.models.ReminderChannel
import com.example.domain.models.ReminderStatus
import com.example.domain.models.UdhaarDashboardSummary
import com.example.domain.models.UdhaarPriority
import com.example.domain.models.UdhaarRecoveryAnalytics
import com.example.domain.models.UdhaarRecoveryCustomer
import com.example.domain.models.UdhaarSortOrder
import com.example.domain.repositories.BusinessProfileRepository
import com.example.domain.repositories.CustomerRepository
import com.example.domain.repositories.PaymentAllocationInput
import com.example.domain.repositories.PaymentRepository
import com.example.domain.repositories.ScheduleReminderRequest
import com.example.domain.repositories.SettingsRepository
import com.example.domain.repositories.UdhaarAndReminderRepository
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UdhaarUiState(
  val isLoading: Boolean = true,
  val summary: UdhaarDashboardSummary? = null,
  val customers: List<UdhaarRecoveryCustomer> = emptyList(),
  val searchQuery: String = "",
  val priorityFilter: UdhaarPriority? = null,
  val sortOrder: UdhaarSortOrder = UdhaarSortOrder.HIGHEST_OUTSTANDING,
  val analytics: UdhaarRecoveryAnalytics? = null,
  val analyticsPreset: DateRangePreset = DateRangePreset.THIS_MONTH,
  val analyticsStartMillis: Long = DateTimeHelper.rangeForPreset(DateRangePreset.THIS_MONTH).startMillis,
  val analyticsEndMillis: Long = DateTimeHelper.rangeForPreset(DateRangePreset.THIS_MONTH).endMillis,
  val scheduledRangeDays: Int = 7,
  val scheduledReminders: List<PaymentReminder> = emptyList(),
  val historyStatusFilter: ReminderStatus? = null,
  val reminderHistory: List<PaymentReminder> = emptyList(),
  val excludedOrPausedCustomers: List<Customer> = emptyList(),
  val prefs: AppPreferencesState = AppPreferencesState(),
  val businessProfile: BusinessProfile? = null,
  val preferWhatsAppBusiness: Boolean = false,
  val lastCollectedPayment: Payment? = null,
  val lastCollectedPartyName: String = "",
  val lastCollectedBalancePaise: Long = 0L,
  val lastReceiptMessage: String? = null,
  val statusMessage: String? = null,
  val errorMessage: String? = null,
)

class UdhaarViewModel(
  private val udhaarRepo: UdhaarAndReminderRepository,
  private val paymentRepo: PaymentRepository,
  private val customerRepo: CustomerRepository,
  private val localPrefs: LocalPreferencesDataSource,
  private val settingsRepo: SettingsRepository,
  private val businessRepo: BusinessProfileRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(UdhaarUiState())
  val uiState: StateFlow<UdhaarUiState> = _uiState.asStateFlow()

  init {
    viewModelScope.launch {
      localPrefs.preferencesFlow.collect { prefs ->
        _uiState.update { it.copy(prefs = prefs) }
      }
    }
    refreshAll()
  }

  fun clearBanner() {
    _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
  }

  fun clearLastCollectedReceipt() {
    _uiState.update { it.copy(lastCollectedPayment = null, lastReceiptMessage = null) }
  }

  fun refreshAll() {
    viewModelScope.launch {
      _uiState.update { it.copy(isLoading = true) }
      val summary = (udhaarRepo.getUdhaarDashboardSummary() as? AppResult.Success)?.data
      val state = _uiState.value
      val customers =
        (udhaarRepo.getUdhaarRecoveryCustomers(
          query = state.searchQuery,
          priorityFilter = state.priorityFilter,
          sortOrder = state.sortOrder,
        ) as? AppResult.Success)?.data.orEmpty()
      val profile = (businessRepo.getProfileOnce() as? AppResult.Success)?.data
      val appSettings = (settingsRepo.getAllAppSettings() as? AppResult.Success)?.data.orEmpty()
      val preferBizWa = appSettings["pay.whatsapp_prefer_business"]?.toBooleanStrictOrNull() ?: false
      val allCustomers = (customerRepo.getAllCustomers() as? AppResult.Success)?.data.orEmpty()
      val excludedPaused = allCustomers.filter { it.remindersPaused || it.excludedFromReminders }

      _uiState.update {
        it.copy(
          isLoading = false,
          summary = summary,
          customers = customers,
          businessProfile = profile,
          preferWhatsAppBusiness = preferBizWa,
          excludedOrPausedCustomers = excludedPaused,
        )
      }
      loadRemindersTab()
    }
  }

  fun setSearchQuery(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
    reloadRecoveryList()
  }

  fun setPriorityFilter(priority: UdhaarPriority?) {
    _uiState.update { it.copy(priorityFilter = priority) }
    reloadRecoveryList()
  }

  fun setSortOrder(order: UdhaarSortOrder) {
    _uiState.update { it.copy(sortOrder = order) }
    reloadRecoveryList()
  }

  private fun reloadRecoveryList() {
    viewModelScope.launch {
      val s = _uiState.value
      when (
        val res =
          udhaarRepo.getUdhaarRecoveryCustomers(
            query = s.searchQuery,
            priorityFilter = s.priorityFilter,
            sortOrder = s.sortOrder,
          )
      ) {
        is AppResult.Success -> _uiState.update { it.copy(customers = res.data) }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun updateDailyTarget(targetRupeesText: String) {
    val paise = MoneyFormatter.parseRupeesToPaise(targetRupeesText) ?: 0L
    viewModelScope.launch {
      when (val res = localPrefs.setDailyUdhaarTarget(paise)) {
        is AppResult.Success -> {
          settingsRepo.setAppSetting("pay.daily_collection_target", (paise / 100L).toString())
          _uiState.update { it.copy(statusMessage = "Daily collection target updated") }
          refreshAll()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun collectPayment(
    customerItem: UdhaarRecoveryCustomer,
    amountPaise: Long,
    method: PaymentMethodType,
    reference: String?,
    notes: String?,
    onSuccess: () -> Unit = {},
  ) {
    viewModelScope.launch {
      val allocations =
        if (customerItem.oldestPendingInvoiceId != null && amountPaise > 0L) {
          val pending =
            (udhaarRepo.getCustomerOutstandingInvoices(customerItem.customer.id) as? AppResult.Success)
              ?.data
              .orEmpty()
          var remaining = amountPaise
          buildList {
            for (inv in pending) {
              if (remaining <= 0L) break
              val alloc = minOf(remaining, inv.dueAmountPaise)
              if (alloc > 0L) {
                add(PaymentAllocationInput("SALES_INVOICE", inv.id, alloc))
                remaining -= alloc
              }
            }
          }
        } else emptyList()

      val res =
        paymentRepo.recordPayment(
          com.example.domain.repositories.RecordPaymentRequest(
            paymentMethod = method,
            paymentDirection = PaymentDirection.INBOUND,
            amountPaise = amountPaise,
            customerId = customerItem.customer.id,
            transactionReference = reference?.trim()?.takeIf { it.isNotEmpty() },
            allocations = allocations,
            idempotencyKey = "udhaar_pay_${customerItem.customer.id}_${UUID.randomUUID()}",
            notes = notes?.trim()?.takeIf { it.isNotEmpty() } ?: "Udhaar recovery collection",
          )
        )
      when (res) {
        is AppResult.Success -> {
          val updatedCust = (customerRepo.getCustomerById(customerItem.customer.id) as? AppResult.Success)?.data
          val newBal = updatedCust?.currentBalancePaise ?: (customerItem.outstandingPaise - amountPaise).coerceAtLeast(0L)
          val receiptMsg =
            udhaarRepo.buildPaymentReceiptMessage(
              customerName = customerItem.customer.customerName,
              paidPaise = amountPaise,
              remainingPaise = newBal,
              paymentNumber = res.data.paymentNumber,
              paymentMethodLabel = method.displayName,
            )
          _uiState.update {
            it.copy(
              statusMessage = "Collected ${MoneyFormatter.formatPaise(amountPaise)} (${res.data.paymentNumber})",
              lastCollectedPayment = res.data,
              lastCollectedPartyName = customerItem.customer.customerName,
              lastCollectedBalancePaise = newBal,
              lastReceiptMessage = receiptMsg,
            )
          }
          refreshAll()
          onSuccess()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  suspend fun buildReminderPreviewMessage(item: UdhaarRecoveryCustomer): String {
    return udhaarRepo.buildDefaultReminderMessage(
      customerName = item.customer.customerName,
      outstandingPaise = item.outstandingPaise,
      dueDateMillis = item.dueDateMillis,
      invoiceNumber = item.oldestPendingInvoiceNumber,
    )
  }

  fun logExternalMessage(
    customerId: Long,
    invoiceId: Long?,
    channel: ReminderChannel,
    message: String,
    status: ReminderStatus = ReminderStatus.OPENED,
  ) {
    viewModelScope.launch {
      udhaarRepo.recordExternalMessageAction(
        customerId = customerId,
        invoiceId = invoiceId,
        channel = channel,
        message = message,
        actionStatus = status,
      )
      refreshAll()
    }
  }

  fun scheduleCustomerReminder(
    customerId: Long,
    invoiceId: Long?,
    scheduledAtMillis: Long,
    channel: ReminderChannel,
    message: String,
  ) {
    viewModelScope.launch {
      val res =
        udhaarRepo.scheduleReminder(
          ScheduleReminderRequest(
            customerId = customerId,
            invoiceId = invoiceId,
            scheduledAtMillis = scheduledAtMillis,
            channel = channel,
            reminderType = "MANUAL",
            message = message.trim().takeIf { it.isNotEmpty() },
          )
        )
      when (res) {
        is AppResult.Success -> {
          _uiState.update {
            it.copy(statusMessage = "Reminder scheduled for ${DateTimeHelper.formatDateIst(scheduledAtMillis)}")
          }
          refreshAll()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun setAnalyticsRange(preset: DateRangePreset, customStart: Long? = null, customEnd: Long? = null) {
    val range =
      if (preset == DateRangePreset.CUSTOM && customStart != null && customEnd != null) {
        com.example.core.utils.EpochRange(customStart, customEnd)
      } else {
        DateTimeHelper.rangeForPreset(preset)
      }
    _uiState.update {
      it.copy(
        analyticsPreset = preset,
        analyticsStartMillis = range.startMillis,
        analyticsEndMillis = range.endMillis,
      )
    }
    loadAnalytics()
  }

  fun loadAnalytics() {
    viewModelScope.launch {
      val s = _uiState.value
      when (val res = udhaarRepo.getUdhaarRecoveryAnalytics(s.analyticsStartMillis, s.analyticsEndMillis)) {
        is AppResult.Success -> _uiState.update { it.copy(analytics = res.data) }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun setScheduledRangeDays(days: Int) {
    _uiState.update { it.copy(scheduledRangeDays = days) }
    loadRemindersTab()
  }

  fun setHistoryStatusFilter(status: ReminderStatus?) {
    _uiState.update { it.copy(historyStatusFilter = status) }
    loadRemindersTab()
  }

  fun loadRemindersTab() {
    viewModelScope.launch {
      val now = System.currentTimeMillis()
      val start = DateTimeHelper.startOfDayIst(now)
      val end = DateTimeHelper.endOfDayIst(DateTimeHelper.addDaysIst(now, _uiState.value.scheduledRangeDays))
      val scheduled =
        (udhaarRepo.getScheduledRemindersInRange(start, end) as? AppResult.Success)?.data.orEmpty()
      val history =
        (udhaarRepo.searchReminderHistory(
          customerId = null,
          status = _uiState.value.historyStatusFilter,
          request = PageRequest(pageSize = 100),
        ) as? AppResult.Success)?.data?.items.orEmpty()
      _uiState.update { it.copy(scheduledReminders = scheduled, reminderHistory = history) }
    }
  }

  fun snoozeReminder(reminder: PaymentReminder, plusDays: Int) {
    viewModelScope.launch {
      val base = maxOf(System.currentTimeMillis(), reminder.scheduledAtMillis)
      val newMillis = DateTimeHelper.addDaysIst(base, plusDays)
      when (val res = udhaarRepo.rescheduleReminder(reminder.id, newMillis)) {
        is AppResult.Success -> {
          _uiState.update { it.copy(statusMessage = "Snoozed reminder by $plusDays day(s)") }
          refreshAll()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun cancelReminder(reminderId: Long) {
    viewModelScope.launch {
      when (val res = udhaarRepo.cancelReminder(reminderId)) {
        is AppResult.Success -> {
          _uiState.update { it.copy(statusMessage = "Reminder cancelled") }
          refreshAll()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun setAllRemindersPaused(paused: Boolean) {
    viewModelScope.launch {
      when (val res = udhaarRepo.setAllRemindersPaused(paused)) {
        is AppResult.Success -> {
          _uiState.update {
            it.copy(statusMessage = if (paused) "All payment reminders paused" else "Payment reminders resumed")
          }
          refreshAll()
        }
        is AppResult.Failure -> _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun saveReminderSettings(
    scheduleDaysCsv: String,
    quietStartHour: Int,
    quietEndHour: Int,
    highThresholdRupees: String,
    pauseAll: Boolean,
  ) {
    val parsedDays =
      scheduleDaysCsv.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 0..365 }.distinct().sorted()
    if (parsedDays.isEmpty()) {
      _uiState.update { it.copy(errorMessage = "Enter at least one valid day interval (e.g. 1,3,7,15,30)") }
      return
    }
    val cleanCsv = parsedDays.joinToString(",")
    val thresholdPaise = MoneyFormatter.parseRupeesToPaise(highThresholdRupees) ?: 500_000L

    viewModelScope.launch {
      localPrefs.setReminderSettings(cleanCsv, quietStartHour, quietEndHour, pauseAll)
      localPrefs.setHighOutstandingThreshold(thresholdPaise)
      settingsRepo.setAppSetting("pay.udhaar_high_threshold", (thresholdPaise / 100L).toString())
      _uiState.update { it.copy(statusMessage = "Reminder schedule & quiet hours saved") }
      refreshAll()
    }
  }

  fun clearCustomerExclusion(customerId: Long) {
    viewModelScope.launch {
      customerRepo.updateReminderFlags(customerId, remindersPaused = false, excludedFromReminders = false)
      refreshAll()
    }
  }

  class Factory(
    private val udhaarRepo: UdhaarAndReminderRepository,
    private val paymentRepo: PaymentRepository,
    private val customerRepo: CustomerRepository,
    private val localPrefs: LocalPreferencesDataSource,
    private val settingsRepo: SettingsRepository,
    private val businessRepo: BusinessProfileRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return UdhaarViewModel(udhaarRepo, paymentRepo, customerRepo, localPrefs, settingsRepo, businessRepo) as T
    }
  }
}
