package com.example.data.repositories

import com.example.core.constants.AppConstants
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.errors.runDatabaseSafely
import com.example.core.notifications.PaymentReminderScheduler
import com.example.core.storage.LocalPreferencesDataSource
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.core.utils.PageRequest
import com.example.core.utils.PagedResult
import com.example.data.database.DkdDatabase
import com.example.data.database.entities.CustomerEntity
import com.example.data.database.entities.PaymentReminderEntity
import com.example.data.database.entities.SalesInvoiceEntity
import com.example.data.services.AuditService
import com.example.data.services.DatabaseService
import com.example.domain.models.Customer
import com.example.domain.models.DateRangePreset
import com.example.domain.models.DocumentStatus
import com.example.domain.models.InvoiceType
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PaymentReminder
import com.example.domain.models.PaymentStatus
import com.example.domain.models.ReminderChannel
import com.example.domain.models.ReminderStatus
import com.example.domain.models.SalesInvoice
import com.example.domain.models.UdhaarAgeingCustomerBucket
import com.example.domain.models.UdhaarDashboardSummary
import com.example.domain.models.UdhaarPriority
import com.example.domain.models.UdhaarRecoveryAnalytics
import com.example.domain.models.UdhaarRecoveryCustomer
import com.example.domain.models.UdhaarSortOrder
import com.example.domain.repositories.ScheduleReminderRequest
import com.example.domain.repositories.UdhaarAndReminderRepository
import java.util.UUID

class UdhaarAndReminderRepositoryImpl(
  private val database: DkdDatabase,
  private val databaseService: DatabaseService,
  private val localPreferences: LocalPreferencesDataSource,
  private val reminderScheduler: PaymentReminderScheduler,
  private val auditService: AuditService,
) : UdhaarAndReminderRepository {

  private val partyDao = database.partyDao()
  private val salesDao = database.salesDao()
  private val purchaseDao = database.purchaseAndPaymentDao()
  private val reminderDao = database.reminderDao()
  private val dashboardDao = database.dashboardDao()
  private val businessDao = database.businessProfileDao()

  override suspend fun computeUdhaarSummaryInternal(nowMillis: Long): UdhaarDashboardSummary {
    val prefs = localPreferences.getCurrentPreferences()
    val todayRange = DateTimeHelper.rangeForPreset(DateRangePreset.TODAY, nowMillis)
    val monthRange = DateTimeHelper.rangeForPreset(DateRangePreset.THIS_MONTH, nowMillis)
    val weekEnd = DateTimeHelper.endOfDayIst(DateTimeHelper.addDaysIst(nowMillis, 7))

    val recoveryCustomers = buildRecoveryListInternal(nowMillis, prefs.highOutstandingThresholdPaise)
    val totalPending = dashboardDao.sumPendingReceivables()
    val totalOverdue = recoveryCustomers.sumOf { it.overduePaise }
    val overdueCustomersCount = recoveryCustomers.count { it.overduePaise > 0L }
    val dueTodayAmount = recoveryCustomers.sumOf { it.dueTodayPaise }

    val openInvoices = salesDao.getAllOutstandingInvoices()
    val dueThisWeek =
      openInvoices
        .filter { inv ->
          val d = inv.dueDate ?: inv.invoiceDate
          d in todayRange.startMillis..weekEnd
        }
        .sumOf { it.dueAmountPaise }
    val upcomingAmount =
      openInvoices
        .filter { inv ->
          val d = inv.dueDate ?: inv.invoiceDate
          d > todayRange.endMillis
        }
        .sumOf { it.dueAmountPaise }

    val scheduledToday =
      reminderDao.countScheduledRemindersInRange(todayRange.startMillis, todayRange.endMillis)
    val collectedToday =
      dashboardDao.sumInboundPaymentsInRange(todayRange.startMillis, todayRange.endMillis)
    val collectedMonth =
      dashboardDao.sumInboundPaymentsInRange(monthRange.startMillis, monthRange.endMillis)

    return UdhaarDashboardSummary(
      totalPendingReceivablesPaise = totalPending,
      totalOverdueAmountPaise = totalOverdue,
      customersWithOutstandingCount = recoveryCustomers.size,
      overdueCustomersCount = overdueCustomersCount,
      dueTodayAmountPaise = dueTodayAmount,
      dueThisWeekAmountPaise = dueThisWeek,
      upcomingAmountPaise = upcomingAmount,
      scheduledRemindersTodayCount = scheduledToday,
      collectedTodayPaise = collectedToday,
      collectedThisMonthPaise = collectedMonth,
      dailyCollectionTargetPaise = prefs.dailyUdhaarTargetPaise,
    )
  }

  override suspend fun getUdhaarDashboardSummary(nowMillis: Long): AppResult<UdhaarDashboardSummary> {
    return runDatabaseSafely { computeUdhaarSummaryInternal(nowMillis) }
  }

  override suspend fun getUdhaarRecoveryCustomers(
    query: String,
    priorityFilter: UdhaarPriority?,
    sortOrder: UdhaarSortOrder,
    nowMillis: Long,
  ): AppResult<List<UdhaarRecoveryCustomer>> {
    return runDatabaseSafely {
      val prefs = localPreferences.getCurrentPreferences()
      val cleanQuery = query.trim().lowercase()
      var list = buildRecoveryListInternal(nowMillis, prefs.highOutstandingThresholdPaise)
      if (cleanQuery.isNotEmpty()) {
        list =
          list.filter { item ->
            item.customer.customerName.lowercase().contains(cleanQuery) ||
              (item.customer.phone?.lowercase()?.contains(cleanQuery) == true) ||
              (item.oldestPendingInvoiceNumber?.lowercase()?.contains(cleanQuery) == true)
          }
      }
      if (priorityFilter != null) {
        list = list.filter { it.priority == priorityFilter }
      }
      when (sortOrder) {
        UdhaarSortOrder.HIGHEST_OUTSTANDING -> list.sortedByDescending { it.outstandingPaise }
        UdhaarSortOrder.OLDEST_DUE -> list.sortedBy { it.dueDateMillis ?: Long.MAX_VALUE }
        UdhaarSortOrder.MOST_OVERDUE ->
          list.sortedWith(
            compareByDescending<UdhaarRecoveryCustomer> { it.daysOverdue }
              .thenByDescending { it.overduePaise }
          )
        UdhaarSortOrder.RECENTLY_ADDED -> list.sortedByDescending { it.customer.createdAtMillis }
      }
    }
  }

  override suspend fun getCustomerOutstandingInvoices(customerId: Long): AppResult<List<SalesInvoice>> {
    return runDatabaseSafely {
      salesDao.getCustomerOutstandingInvoices(customerId).map { it.toSummaryDomain() }
    }
  }

  override suspend fun getUdhaarRecoveryAnalytics(
    startMillis: Long,
    endMillis: Long,
    nowMillis: Long,
  ): AppResult<UdhaarRecoveryAnalytics> {
    return runDatabaseSafely {
      val todayStart = DateTimeHelper.startOfDayIst(nowMillis)
      val allCustomers = partyDao.getAllCustomers().filter { it.currentBalancePaise > 0L }
      val openInvoicesByCustomer = salesDao.getAllOutstandingInvoices().groupBy { it.customerId }
      val allInvoices = salesDao.getAllInvoices()
      val allPayments = purchaseDao.getAllPayments().filter { !it.isReversed }

      val totalRecovered =
        allPayments
          .filter {
            it.paymentDirection == "INBOUND" && it.paymentDate in startMillis..endMillis
          }
          .sumOf { it.amountPaise }
      val creditIssued =
        allInvoices
          .filter {
            !it.isCancelled &&
              it.status == DocumentStatus.FINALIZED.name &&
              it.invoiceDate in startMillis..endMillis &&
              it.dueAmountPaise > 0L
          }
          .sumOf { it.grandTotalPaise }

      val denominator = creditIssued + totalRecovered
      val recoveryRate =
        if (denominator > 0L) ((totalRecovered * 100L) / denominator).toInt().coerceIn(0, 100)
        else if (totalRecovered > 0L) 100
        else 0

      val remindersCount =
        reminderDao.searchRemindersPaged(null, null, 500, 0).count {
          it.createdAt in startMillis..endMillis
        }

      var totalDaysAccum = 0L
      var avgSamples = 0
      val paymentsByInvoice =
        allPayments.filter { it.invoiceId != null }.groupBy { it.invoiceId }
      allInvoices.filter { !it.isCancelled && it.paymentStatus == PaymentStatus.PAID.name }.forEach { inv ->
        val lastPay = paymentsByInvoice[inv.id]?.maxOfOrNull { it.paymentDate }
        if (lastPay != null && lastPay >= inv.invoiceDate) {
          totalDaysAccum += DateTimeHelper.daysBetweenIst(inv.invoiceDate, lastPay).coerceAtLeast(0)
          avgSamples++
        }
      }
      val avgDays = if (avgSamples > 0) (totalDaysAccum / avgSamples).toInt() else 0

      val ageingBuckets =
        allCustomers.map { c ->
          val invs = openInvoicesByCustomer[c.id].orEmpty()
          var b1To7 = 0L
          var b8To15 = 0L
          var b16To30 = 0L
          var b30Plus = 0L
          var notYetDue = 0L

          invs.forEach { inv ->
            val dueAt = inv.dueDate ?: inv.invoiceDate
            if (dueAt >= todayStart) {
              notYetDue += inv.dueAmountPaise
            } else {
              val overdueDays = DateTimeHelper.daysBetweenIst(dueAt, todayStart).coerceAtLeast(1)
              when {
                overdueDays <= 7 -> b1To7 += inv.dueAmountPaise
                overdueDays <= 15 -> b8To15 += inv.dueAmountPaise
                overdueDays <= 30 -> b16To30 += inv.dueAmountPaise
                else -> b30Plus += inv.dueAmountPaise
              }
            }
          }

          val invoiceTotal = b1To7 + b8To15 + b16To30 + b30Plus + notYetDue
          if (c.currentBalancePaise > invoiceTotal) {
            val unallocatedOpening = c.currentBalancePaise - invoiceTotal
            val ageDays = DateTimeHelper.daysBetweenIst(c.createdAt, todayStart).coerceAtLeast(0)
            when {
              ageDays == 0 -> notYetDue += unallocatedOpening
              ageDays <= 7 -> b1To7 += unallocatedOpening
              ageDays <= 15 -> b8To15 += unallocatedOpening
              ageDays <= 30 -> b16To30 += unallocatedOpening
              else -> b30Plus += unallocatedOpening
            }
          }

          UdhaarAgeingCustomerBucket(
            customerId = c.id,
            customerName = c.customerName,
            phone = c.phone,
            bucket1To7Paise = b1To7,
            bucket8To15Paise = b8To15,
            bucket16To30Paise = b16To30,
            bucket30PlusPaise = b30Plus,
            notYetDuePaise = notYetDue,
            totalOutstandingPaise = c.currentBalancePaise,
          )
        }

      val overdueCustCount =
        ageingBuckets.count {
          (it.bucket1To7Paise + it.bucket8To15Paise + it.bucket16To30Paise + it.bucket30PlusPaise) > 0L
        }

      UdhaarRecoveryAnalytics(
        totalRecoveredInPeriodPaise = totalRecovered,
        totalCreditIssuedInPeriodPaise = creditIssued,
        recoveryRatePercent = recoveryRate,
        activeOverdueCustomers = overdueCustCount,
        averageDaysToCollect = avgDays,
        remindersTriggeredCount = remindersCount,
        ageingBuckets = ageingBuckets.sortedByDescending { it.totalOutstandingPaise },
      )
    }
  }

  override suspend fun scheduleReminder(request: ScheduleReminderRequest): AppResult<PaymentReminder> {
    val customer =
      partyDao.getCustomerById(request.customerId)
        ?: return AppResult.Failure(AppError.ValidationError("Customer not found"))
    if (customer.currentBalancePaise <= 0L) {
      return AppResult.Failure(
        AppError.ValidationError("Reminders can only be scheduled for customers with an outstanding balance.")
      )
    }
    if (customer.excludedFromReminders) {
      return AppResult.Failure(
        AppError.ValidationError("${customer.customerName} is opted out of reminders.")
      )
    }

    val prefs = localPreferences.getCurrentPreferences()
    return databaseService.runInTransaction {
      val cleanKey = request.idempotencyKey?.trim()?.takeIf { it.isNotEmpty() }
      if (cleanKey != null) {
        val existing = reminderDao.findByIdempotencyKey(cleanKey)
        if (existing != null) {
          return@runInTransaction existing.toDomain(customer.customerName, customer.phone, customer.currentBalancePaise, null)
        }
      }

      val now = System.currentTimeMillis()
      val inv = request.invoiceId?.let { salesDao.getInvoiceById(it) }
      val resolvedMsg =
        request.message?.trim()?.takeIf { it.isNotEmpty() }
          ?: buildDefaultReminderMessage(
            customerName = customer.customerName,
            outstandingPaise = customer.currentBalancePaise,
            dueDateMillis = inv?.dueDate,
            invoiceNumber = inv?.invoiceNumber,
          )

      val adjustedTime =
        if (
          request.channel == ReminderChannel.NOTIFICATION &&
          reminderScheduler.isInsideQuietHours(
            prefs.reminderQuietHoursStart,
            prefs.reminderQuietHoursEnd,
            request.scheduledAtMillis,
          )
        ) {
          reminderScheduler.nextActiveTimeAfterQuietHours(
            prefs.reminderQuietHoursEnd,
            request.scheduledAtMillis,
          )
        } else {
          request.scheduledAtMillis
        }

      val isPaused = prefs.pauseAllReminders || customer.remindersPaused
      val initialStatus = if (isPaused) ReminderStatus.PAUSED else ReminderStatus.SCHEDULED

      val entity =
        PaymentReminderEntity(
          customerId = customer.id,
          invoiceId = inv?.id,
          scheduledAt = adjustedTime,
          channel = request.channel.name,
          reminderType = request.reminderType,
          status = initialStatus.name,
          message = resolvedMsg,
          isPaused = isPaused,
          nextReminderAt = adjustedTime,
          idempotencyKey = cleanKey,
          createdAt = now,
          updatedAt = now,
        )
      val id = reminderDao.insertReminder(entity)

      if (!isPaused && request.channel == ReminderChannel.NOTIFICATION) {
        reminderScheduler.scheduleReminderAlarm(id, customer.id, adjustedTime)
      }

      auditService.log(
        entityType = "payment_reminders",
        entityId = id,
        operationType = "SCHEDULE_REMINDER",
        newValue = "${customer.customerName}:$adjustedTime",
        summary = "Scheduled ${request.channel.label} reminder for ${customer.customerName}",
        timestampMillis = now,
      )

      entity.copy(id = id).toDomain(
        customerName = customer.customerName,
        customerPhone = customer.phone,
        outstandingPaise = customer.currentBalancePaise,
        invoiceNumber = inv?.invoiceNumber,
      )
    }
  }

  override suspend fun generateConfiguredFollowUpSchedule(
    customerId: Long,
    invoiceId: Long?,
    baseDueDateMillis: Long,
  ): AppResult<List<PaymentReminder>> {
    val customer =
      partyDao.getCustomerById(customerId)
        ?: return AppResult.Failure(AppError.ValidationError("Customer not found"))
    if (customer.currentBalancePaise <= 0L || customer.excludedFromReminders) {
      return AppResult.Success(emptyList())
    }
    val prefs = localPreferences.getCurrentPreferences()
    val daysList =
      prefs.reminderScheduleDaysCsv
        .split(",")
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it >= 0 }
        .distinct()
        .sorted()
        .ifEmpty { listOf(1, 3, 7, 15, 30) }

    val created = mutableListOf<PaymentReminder>()
    val now = System.currentTimeMillis()
    for (day in daysList) {
      val slotTime = DateTimeHelper.addDaysIst(baseDueDateMillis, day)
      if (slotTime < now - 3_600_000L) continue
      val key = "auto_rem_${customerId}_${invoiceId ?: 0L}_d$day"
      val res =
        scheduleReminder(
          ScheduleReminderRequest(
            customerId = customerId,
            invoiceId = invoiceId,
            scheduledAtMillis = maxOf(slotTime, now + 60_000L),
            channel = ReminderChannel.NOTIFICATION,
            reminderType = "DAY_$day",
            idempotencyKey = key,
          )
        )
      if (res is AppResult.Success) {
        created += res.data
      }
    }
    return AppResult.Success(created)
  }

  override suspend fun rescheduleReminder(
    reminderId: Long,
    newScheduledAtMillis: Long,
  ): AppResult<Unit> {
    return databaseService.runInTransaction {
      val existing =
        reminderDao.getReminderById(reminderId)
          ?: throw IllegalArgumentException("Reminder not found (id=$reminderId)")
      val now = System.currentTimeMillis()
      reminderDao.rescheduleReminder(reminderId, newScheduledAtMillis, now)
      if (!existing.isPaused) {
        reminderScheduler.scheduleReminderAlarm(reminderId, existing.customerId, newScheduledAtMillis)
      }
    }
  }

  override suspend fun cancelReminder(reminderId: Long): AppResult<Unit> {
    return databaseService.runInTransaction {
      val existing =
        reminderDao.getReminderById(reminderId)
          ?: throw IllegalArgumentException("Reminder not found (id=$reminderId)")
      val now = System.currentTimeMillis()
      reminderDao.updateReminderStatus(reminderId, ReminderStatus.CANCELLED.name, now, now)
      reminderScheduler.cancelReminderAlarm(reminderId, existing.customerId)
    }
  }

  override suspend fun setAllRemindersPaused(paused: Boolean): AppResult<Unit> {
    return databaseService.runInTransaction {
      val now = System.currentTimeMillis()
      reminderDao.setAllRemindersPaused(paused, now)
      val prefs = localPreferences.getCurrentPreferences()
      localPreferences.setReminderSettings(
        scheduleDaysCsv = prefs.reminderScheduleDaysCsv,
        quietStartHour = prefs.reminderQuietHoursStart,
        quietEndHour = prefs.reminderQuietHoursEnd,
        pauseAll = paused,
      )
      if (!paused) {
        reminderScheduler.rescheduleAllActiveReminders(database)
      }
    }
  }

  override suspend fun getScheduledRemindersInRange(
    startMillis: Long,
    endMillis: Long,
  ): AppResult<List<PaymentReminder>> {
    return runDatabaseSafely {
      val rows = reminderDao.getScheduledRemindersInRange(startMillis, endMillis)
      val customers = partyDao.getAllCustomers().associateBy { it.id }
      rows.map { r ->
        val c = customers[r.customerId]
        r.toDomain(
          customerName = c?.customerName ?: "Customer #${r.customerId}",
          customerPhone = c?.phone,
          outstandingPaise = c?.currentBalancePaise ?: 0L,
          invoiceNumber = null,
        )
      }
    }
  }

  override suspend fun searchReminderHistory(
    customerId: Long?,
    status: ReminderStatus?,
    request: PageRequest,
  ): AppResult<PagedResult<PaymentReminder>> {
    return runDatabaseSafely {
      val rows =
        reminderDao.searchRemindersPaged(
          customerId = customerId,
          status = status?.name,
          limit = request.pageSize,
          offset = request.offset,
        )
      val total = reminderDao.countReminders(customerId, status?.name)
      val customers = partyDao.getAllCustomers().associateBy { it.id }
      PagedResult(
        items =
          rows.map { r ->
            val c = customers[r.customerId]
            r.toDomain(
              customerName = c?.customerName ?: "Customer #${r.customerId}",
              customerPhone = c?.phone,
              outstandingPaise = c?.currentBalancePaise ?: 0L,
              invoiceNumber = null,
            )
          },
        totalCount = total,
        page = request.page,
        pageSize = request.pageSize,
      )
    }
  }

  override suspend fun recordExternalMessageAction(
    customerId: Long,
    invoiceId: Long?,
    channel: ReminderChannel,
    message: String,
    actionStatus: ReminderStatus,
  ): AppResult<PaymentReminder> {
    return databaseService.runInTransaction {
      val customer =
        partyDao.getCustomerById(customerId)
          ?: throw IllegalArgumentException("Customer not found (id=$customerId)")
      val now = System.currentTimeMillis()
      val inv = invoiceId?.let { salesDao.getInvoiceById(it) }
      val entity =
        PaymentReminderEntity(
          customerId = customerId,
          invoiceId = invoiceId,
          scheduledAt = now,
          channel = channel.name,
          reminderType = "MANUAL_${channel.name}",
          status = actionStatus.name,
          message = message,
          isPaused = false,
          completedAt = now,
          idempotencyKey = "msg_${customerId}_${now}_${UUID.randomUUID().toString().take(4)}",
          createdAt = now,
          updatedAt = now,
        )
      val id = reminderDao.insertReminder(entity)
      auditService.log(
        entityType = "payment_reminders",
        entityId = id,
        operationType = "EXTERNAL_REMINDER_${channel.name}",
        newValue = "${customer.customerName}:${actionStatus.name}",
        summary = "Launched ${channel.label} reminder (${actionStatus.label}) for ${customer.customerName}",
        timestampMillis = now,
      )
      entity.copy(id = id).toDomain(
        customerName = customer.customerName,
        customerPhone = customer.phone,
        outstandingPaise = customer.currentBalancePaise,
        invoiceNumber = inv?.invoiceNumber,
      )
    }
  }

  override suspend fun buildDefaultReminderMessage(
    customerName: String,
    outstandingPaise: Long,
    dueDateMillis: Long?,
    invoiceNumber: String?,
  ): String {
    val businessName = businessDao.getProfileOnce()?.businessName ?: AppConstants.APP_NAME
    val amountStr = MoneyFormatter.formatPaise(outstandingPaise)
    val invPart = if (!invoiceNumber.isNullOrBlank()) " (Ref: $invoiceNumber)" else ""
    val duePart =
      if (dueDateMillis != null) " due on ${DateTimeHelper.formatDateIst(dueDateMillis)}" else ""
    return "Namaste $customerName, gentle payment reminder from $businessName: Your pending Udhaar balance is $amountStr$invPart$duePart. Please arrange payment at your convenience. Thank you!"
  }

  override suspend fun buildPaymentReceiptMessage(
    customerName: String,
    paidPaise: Long,
    remainingPaise: Long,
    paymentNumber: String,
    paymentMethodLabel: String,
  ): String {
    val businessName = businessDao.getProfileOnce()?.businessName ?: AppConstants.APP_NAME
    val paidStr = MoneyFormatter.formatPaise(paidPaise)
    val remStr = MoneyFormatter.formatPaise(remainingPaise.coerceAtLeast(0L))
    return "Namaste $customerName, thank you for your payment of $paidStr via $paymentMethodLabel to $businessName (Receipt: $paymentNumber). Remaining balance: $remStr."
  }

  private suspend fun buildRecoveryListInternal(
    nowMillis: Long,
    highOutstandingThresholdPaise: Long,
  ): List<UdhaarRecoveryCustomer> {
    val todayStart = DateTimeHelper.startOfDayIst(nowMillis)
    val todayEnd = DateTimeHelper.endOfDayIst(nowMillis)
    val customers = partyDao.getAllCustomers().filter { it.currentBalancePaise > 0L }
    if (customers.isEmpty()) return emptyList()

    val openInvoicesByCust = salesDao.getAllOutstandingInvoices().groupBy { it.customerId }
    val allPaymentsByCust =
      purchaseDao.getAllPayments()
        .filter { !it.isReversed && it.paymentDirection == "INBOUND" && it.customerId != null }
        .groupBy { it.customerId }

    return customers.map { c ->
      val openInvs = openInvoicesByCust[c.id].orEmpty()
      val overdueInvs = openInvs.filter { (it.dueDate ?: it.invoiceDate) < todayStart }
      val dueTodayInvs = openInvs.filter { (it.dueDate ?: it.invoiceDate) in todayStart..todayEnd }
      val overduePaise = overdueInvs.sumOf { it.dueAmountPaise }
      val dueTodayPaise = dueTodayInvs.sumOf { it.dueAmountPaise }
      val upcomingPaise = (c.currentBalancePaise - overduePaise - dueTodayPaise).coerceAtLeast(0L)

      val oldestInv = openInvs.firstOrNull()
      val dueAt = oldestInv?.let { it.dueDate ?: it.invoiceDate }
      val daysOverdue =
        if (dueAt != null && dueAt < todayStart) {
          DateTimeHelper.daysBetweenIst(dueAt, todayStart).coerceAtLeast(1)
        } else {
          0
        }

      val lastPaymentDate = allPaymentsByCust[c.id]?.maxOfOrNull { it.paymentDate }
      val latestReminder = reminderDao.getLatestReminderForCustomer(c.id)
      val nextScheduled =
        reminderDao
          .searchRemindersPaged(c.id, ReminderStatus.SCHEDULED.name, 5, 0)
          .minByOrNull { it.scheduledAt }
          ?.scheduledAt

      val hasPartial = openInvs.any { it.paidAmountPaise > 0L }
      val priority =
        when {
          overduePaise > 0L -> UdhaarPriority.OVERDUE
          dueTodayPaise > 0L -> UdhaarPriority.DUE_TODAY
          c.currentBalancePaise >= highOutstandingThresholdPaise -> UdhaarPriority.HIGH_OUTSTANDING
          hasPartial -> UdhaarPriority.PARTIALLY_PAID
          else -> UdhaarPriority.UPCOMING
        }

      UdhaarRecoveryCustomer(
        customer = c.toDomain(),
        outstandingPaise = c.currentBalancePaise,
        overduePaise = overduePaise,
        dueTodayPaise = dueTodayPaise,
        upcomingPaise = upcomingPaise,
        oldestPendingInvoiceId = oldestInv?.id,
        oldestPendingInvoiceNumber = oldestInv?.invoiceNumber,
        dueDateMillis = dueAt,
        daysOverdue = daysOverdue,
        lastPaymentDateMillis = lastPaymentDate,
        lastReminderDateMillis = latestReminder?.completedAt ?: latestReminder?.createdAt,
        nextScheduledReminderMillis = nextScheduled,
        pendingInvoicesCount = openInvs.size,
        priority = priority,
      )
    }
  }

  private fun CustomerEntity.toDomain(): Customer =
    Customer(
      id = id,
      customerName = customerName,
      phone = phone,
      alternatePhone = alternatePhone,
      email = email,
      address = address,
      city = city,
      state = state,
      pincode = pincode,
      gstin = gstin,
      openingBalancePaise = openingBalancePaise,
      currentBalancePaise = currentBalancePaise,
      creditLimitPaise = creditLimitPaise,
      notes = notes,
      remindersPaused = remindersPaused,
      excludedFromReminders = excludedFromReminders,
      isActive = isActive,
      isDeleted = isDeleted,
      createdAtMillis = createdAt,
      updatedAtMillis = updatedAt,
    )

  private fun SalesInvoiceEntity.toSummaryDomain(): SalesInvoice =
    SalesInvoice(
      id = id,
      invoiceNumber = invoiceNumber,
      invoiceType = InvoiceType.valueOf(invoiceType),
      invoiceDateMillis = invoiceDate,
      dueDateMillis = dueDate,
      customerId = customerId,
      customerNameSnapshot = customerNameSnapshot,
      customerPhoneSnapshot = customerPhoneSnapshot,
      customerGstinSnapshot = customerGstinSnapshot,
      customerAddressSnapshot = customerAddressSnapshot,
      subtotalPaise = subtotalPaise,
      itemDiscountPaise = itemDiscountPaise,
      invoiceDiscountPaise = invoiceDiscountPaise,
      taxableAmountPaise = taxableAmountPaise,
      cgstAmountPaise = cgstAmountPaise,
      sgstAmountPaise = sgstAmountPaise,
      igstAmountPaise = igstAmountPaise,
      cessAmountPaise = cessAmountPaise,
      roundOffPaise = roundOffPaise,
      grandTotalPaise = grandTotalPaise,
      paidAmountPaise = paidAmountPaise,
      dueAmountPaise = dueAmountPaise,
      paymentStatus = PaymentStatus.valueOf(paymentStatus),
      paymentMethod = PaymentMethodType.fromCode(paymentMethod),
      notes = notes,
      terms = terms,
      status = DocumentStatus.valueOf(status),
      isCancelled = isCancelled,
      cancelledAtMillis = cancelledAt,
      cancellationReason = cancellationReason,
      idempotencyKey = idempotencyKey,
      createdAtMillis = createdAt,
      updatedAtMillis = updatedAt,
    )

  private fun PaymentReminderEntity.toDomain(
    customerName: String,
    customerPhone: String?,
    outstandingPaise: Long,
    invoiceNumber: String?,
  ): PaymentReminder =
    PaymentReminder(
      id = id,
      customerId = customerId,
      customerName = customerName,
      customerPhone = customerPhone,
      invoiceId = invoiceId,
      invoiceNumber = invoiceNumber,
      outstandingPaise = outstandingPaise,
      scheduledAtMillis = scheduledAt,
      channel = runCatching { ReminderChannel.valueOf(channel) }.getOrDefault(ReminderChannel.NOTIFICATION),
      reminderType = reminderType,
      status = runCatching { ReminderStatus.valueOf(status) }.getOrDefault(ReminderStatus.SCHEDULED),
      message = message,
      isPaused = isPaused,
      nextReminderAtMillis = nextReminderAt,
      idempotencyKey = idempotencyKey,
      completedAtMillis = completedAt,
      createdAtMillis = createdAt,
      updatedAtMillis = updatedAt,
    )
}
