package com.example.features.udhaar

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.outlined.AlarmAdd
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.ReminderChannel
import com.example.domain.models.ReminderStatus
import com.example.domain.models.UdhaarPriority
import com.example.domain.models.UdhaarRecoveryCustomer
import com.example.domain.models.UdhaarSortOrder
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.DateRangePresetBar
import com.example.ui.components.DkdSearchBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.components.KpiStatCard
import com.example.ui.components.PaymentMethodChipRow
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun UdhaarRecoveryScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
  onOpenAnalytics: () -> Unit,
  onOpenReminderHub: () -> Unit,
  onOpenCustomerDetail: (Long) -> Unit,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val viewModel: UdhaarViewModel =
    viewModel(
      factory =
        UdhaarViewModel.Factory(
          container.udhaarAndReminderRepository,
          container.paymentRepository,
          container.customerRepository,
          container.localPreferences,
          container.settingsRepository,
          container.businessProfileRepository,
        )
    )
  LaunchedEffect(Unit) { viewModel.refreshAll() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var collectTarget by remember { mutableStateOf<UdhaarRecoveryCustomer?>(null) }
  var messageTarget by remember { mutableStateOf<UdhaarRecoveryCustomer?>(null) }
  var messageDraft by remember { mutableStateOf("") }
  var scheduleTarget by remember { mutableStateOf<UdhaarRecoveryCustomer?>(null) }
  var showTargetDialog by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxSize().testTag("udhaar_recovery_screen")) {
    DkdTopBar(
      title = "Udhaar Recovery Center",
      subtitle = "Receivables, Collections & Reminders",
      onNavigateBack = onNavigateBack,
      actions = {
        IconButton(
          onClick = onOpenReminderHub,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("udhaar_open_reminders_btn"),
        ) {
          Icon(Icons.Outlined.NotificationsActive, contentDescription = "Payment Reminders")
        }
        IconButton(
          onClick = onOpenAnalytics,
          modifier = Modifier.minimumInteractiveComponentSize().testTag("udhaar_open_analytics_btn"),
        ) {
          Icon(Icons.Outlined.Analytics, contentDescription = "Recovery Analytics")
        }
      },
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      LazyColumn(
        modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
        contentPadding = PaddingValues(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
      ) {
        if (!uiState.statusMessage.isNullOrBlank()) {
          item {
            DkdStatusBadge(
              text = uiState.statusMessage!!,
              containerColor = semantic.successContainer,
              contentColor = semantic.success,
            )
          }
        }
        if (!uiState.errorMessage.isNullOrBlank()) {
          item {
            DkdStatusBadge(
              text = uiState.errorMessage!!,
              containerColor = MaterialTheme.colorScheme.errorContainer,
              contentColor = MaterialTheme.colorScheme.error,
            )
          }
        }

        // Receipt Share Banner after a collection
        uiState.lastCollectedPayment?.let { paid ->
          item {
            DkdSectionCard {
              Text("Payment Collected • ${paid.paymentNumber}", style = MaterialTheme.typography.titleSmall, color = semantic.success)
              Spacer(modifier = Modifier.height(6.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DkdOutlinedButton(
                  text = "WhatsApp Receipt",
                  onClick = {
                    val msg = uiState.lastReceiptMessage ?: ""
                    val intent =
                      container.pdfAndPrintService.buildWhatsAppMessageIntent(
                        phoneNumber = null,
                        message = msg,
                        preferWhatsAppBusiness = uiState.preferWhatsAppBusiness,
                      )
                    context.startActivity(intent)
                  },
                  modifier = Modifier.weight(1f),
                  testTag = "share_collected_whatsapp_btn",
                )
                DkdOutlinedButton(
                  text = "Share PDF",
                  onClick = {
                    scope.launch {
                      val file =
                        withContext(Dispatchers.IO) {
                          container.pdfAndPrintService.generatePaymentReceiptPdf(
                            payment = paid,
                            partyName = uiState.lastCollectedPartyName,
                            currentBalancePaise = uiState.lastCollectedBalancePaise,
                            businessProfile = uiState.businessProfile,
                          )
                        }
                      context.startActivity(
                        container.pdfAndPrintService.createShareFileIntent(file, "application/pdf", "Share Receipt PDF")
                      )
                    }
                  },
                  modifier = Modifier.weight(1f),
                  testTag = "share_collected_pdf_btn",
                )
                TextButton(onClick = { viewModel.clearLastCollectedReceipt() }) { Text("Dismiss") }
              }
            }
          }
        }

        // Overview KPIs
        item {
          val u = uiState.summary
          Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
              KpiStatCard(
                title = "Total Outstanding",
                value = MoneyFormatter.formatPaise(u?.totalPendingReceivablesPaise ?: 0L),
                subtitle = "${u?.customersWithOutstandingCount ?: 0} customers",
                icon = Icons.Outlined.Payments,
                modifier = Modifier.weight(1f),
              )
              KpiStatCard(
                title = "Overdue Amount",
                value = MoneyFormatter.formatPaise(u?.totalOverdueAmountPaise ?: 0L),
                subtitle = "${u?.overdueCustomersCount ?: 0} overdue",
                icon = Icons.Outlined.Payments,
                accentColor = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f),
              )
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
              KpiStatCard(
                title = "Due Today",
                value = MoneyFormatter.formatPaise(u?.dueTodayAmountPaise ?: 0L),
                subtitle = "This week: ${MoneyFormatter.formatPaise(u?.dueThisWeekAmountPaise ?: 0L)}",
                icon = Icons.Outlined.AlarmAdd,
                modifier = Modifier.weight(1f),
              )
              KpiStatCard(
                title = "Collected This Month",
                value = MoneyFormatter.formatPaise(u?.collectedThisMonthPaise ?: 0L),
                subtitle = "Today: ${MoneyFormatter.formatPaise(u?.collectedTodayPaise ?: 0L)}",
                icon = Icons.Outlined.Payments,
                accentColor = semantic.success,
                modifier = Modifier.weight(1f),
              )
            }
            DkdSectionCard {
              val target = u?.dailyCollectionTargetPaise ?: 0L
              val collectedToday = u?.collectedTodayPaise ?: 0L
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Daily Collection Goal", style = MaterialTheme.typography.titleSmall)
                  Text(
                    text =
                      if (target > 0L) "${MoneyFormatter.formatPaise(collectedToday)} / ${MoneyFormatter.formatPaise(target)}"
                      else "Not set • Upcoming dues: ${MoneyFormatter.formatPaise(u?.upcomingAmountPaise ?: 0L)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.secondaryText,
                  )
                }
                TextButton(
                  onClick = { showTargetDialog = true },
                  modifier = Modifier.testTag("udhaar_set_target_btn"),
                ) {
                  Text(if (target > 0L) "Edit Goal" else "Set Target")
                }
              }
              if (target > 0L) {
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                  progress = { (collectedToday.toFloat() / target.toFloat()).coerceIn(0f, 1f) },
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }
        }

        // Search, Priority Filters & Sort
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DkdSearchBar(
              query = uiState.searchQuery,
              onQueryChange = { viewModel.setSearchQuery(it) },
              placeholder = "Search customer or phone...",
              testTag = "udhaar_search_input",
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              FilterChip(
                selected = uiState.priorityFilter == null,
                onClick = { viewModel.setPriorityFilter(null) },
                label = { Text("All") },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("priority_all"),
              )
              UdhaarPriority.entries.forEach { priority ->
                FilterChip(
                  selected = uiState.priorityFilter == priority,
                  onClick = { viewModel.setPriorityFilter(priority) },
                  label = { Text(priority.label) },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("priority_${priority.name.lowercase()}"),
                )
              }
            }
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              UdhaarSortOrder.entries.forEach { sort ->
                FilterChip(
                  selected = uiState.sortOrder == sort,
                  onClick = { viewModel.setSortOrder(sort) },
                  label = { Text("Sort: ${sort.label}") },
                  modifier = Modifier.minimumInteractiveComponentSize().testTag("udhaar_sort_${sort.name.lowercase()}"),
                )
              }
            }
          }
        }

        if (uiState.customers.isEmpty()) {
          item {
            EmptyStatePanel(
              icon = Icons.Outlined.Payments,
              title = "No Pending Udhaar",
              message = "No customers match the current outstanding filter. Credit invoices and customer opening balances appear here automatically.",
            )
          }
        } else {
          items(uiState.customers, key = { it.customer.id }) { item ->
            UdhaarCustomerRecoveryCard(
              item = item,
              onOpenProfile = { onOpenCustomerDetail(item.customer.id) },
              onCollect = { collectTarget = item },
              onSendMessage = {
                scope.launch {
                  messageDraft = viewModel.buildReminderPreviewMessage(item)
                  messageTarget = item
                }
              },
              onScheduleReminder = { scheduleTarget = item },
            )
          }
        }
      }
    }
  }

  collectTarget?.let { target ->
    CollectUdhaarDialog(
      item = target,
      onDismiss = { collectTarget = null },
      onConfirm = { amountPaise, method, ref, notes ->
        viewModel.collectPayment(target, amountPaise, method, ref, notes) {
          collectTarget = null
        }
      },
    )
  }

  messageTarget?.let { target ->
    var msg by remember(target.customer.id) { mutableStateOf(messageDraft) }
    AlertDialog(
      onDismissRequest = { messageTarget = null },
      title = { Text("Send Payment Reminder") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm)) {
          Text(
            text = "${target.customer.customerName} (${target.customer.phone ?: "No phone"})",
            style = MaterialTheme.typography.titleSmall,
          )
          DkdTextField(
            value = msg,
            onValueChange = { msg = it },
            label = "Editable Message Preview",
            singleLine = false,
            testTag = "udhaar_msg_preview_input",
          )
        }
      },
      confirmButton = {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          TextButton(
            onClick = {
              viewModel.logExternalMessage(
                customerId = target.customer.id,
                invoiceId = target.oldestPendingInvoiceId,
                channel = ReminderChannel.SMS,
                message = msg,
                status = ReminderStatus.OPENED,
              )
              context.startActivity(container.pdfAndPrintService.buildSmsIntent(target.customer.phone, msg))
              messageTarget = null
            },
            modifier = Modifier.testTag("udhaar_send_sms_btn"),
          ) {
            Text("SMS")
          }
          TextButton(
            onClick = {
              viewModel.logExternalMessage(
                customerId = target.customer.id,
                invoiceId = target.oldestPendingInvoiceId,
                channel = ReminderChannel.WHATSAPP,
                message = msg,
                status = ReminderStatus.SENT_THROUGH_USER_ACTION,
              )
              context.startActivity(
                container.pdfAndPrintService.buildWhatsAppMessageIntent(
                  phoneNumber = target.customer.phone,
                  message = msg,
                  preferWhatsAppBusiness = uiState.preferWhatsAppBusiness,
                )
              )
              messageTarget = null
            },
            modifier = Modifier.testTag("udhaar_send_whatsapp_btn"),
          ) {
            Text("WhatsApp")
          }
        }
      },
      dismissButton = { TextButton(onClick = { messageTarget = null }) { Text("Cancel") } },
    )
  }

  scheduleTarget?.let { target ->
    ScheduleReminderDialog(
      item = target,
      onDismiss = { scheduleTarget = null },
      onSchedule = { millis, channel, note ->
        viewModel.scheduleCustomerReminder(target.customer.id, target.oldestPendingInvoiceId, millis, channel, note)
        scheduleTarget = null
      },
    )
  }

  if (showTargetDialog) {
    var targetStr by remember {
      val cur = uiState.prefs.dailyUdhaarTargetPaise
      mutableStateOf(if (cur > 0L) (cur / 100L).toString() else "")
    }
    AlertDialog(
      onDismissRequest = { showTargetDialog = false },
      title = { Text("Set Daily Collection Target") },
      text = {
        DkdTextField(
          value = targetStr,
          onValueChange = { targetStr = it },
          label = "Daily Target (INR ₹)",
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          testTag = "udhaar_target_input",
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.updateDailyTarget(targetStr)
            showTargetDialog = false
          },
          modifier = Modifier.testTag("udhaar_target_save_btn"),
        ) {
          Text("Save")
        }
      },
      dismissButton = { TextButton(onClick = { showTargetDialog = false }) { Text("Cancel") } },
    )
  }
}

@Composable
private fun UdhaarCustomerRecoveryCard(
  item: UdhaarRecoveryCustomer,
  onOpenProfile: () -> Unit,
  onCollect: () -> Unit,
  onSendMessage: () -> Unit,
  onScheduleReminder: () -> Unit,
) {
  val semantic = LocalDkdSemanticColors.current
  val priorityColor =
    when (item.priority) {
      UdhaarPriority.OVERDUE -> MaterialTheme.colorScheme.error
      UdhaarPriority.DUE_TODAY -> semantic.warning
      UdhaarPriority.HIGH_OUTSTANDING -> MaterialTheme.colorScheme.primary
      UdhaarPriority.PARTIALLY_PAID -> MaterialTheme.colorScheme.secondary
      UdhaarPriority.UPCOMING -> semantic.success
    }

  DkdSectionCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(item.customer.customerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
          text = item.customer.phone ?: "No phone number",
          style = MaterialTheme.typography.bodySmall,
          color = semantic.secondaryText,
        )
      }
      DkdStatusBadge(
        text = item.priority.label,
        containerColor = priorityColor.copy(alpha = 0.14f),
        contentColor = priorityColor,
      )
    }

    Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Column {
        Text("Outstanding", style = MaterialTheme.typography.labelSmall, color = semantic.secondaryText)
        Text(
          text = MoneyFormatter.formatPaise(item.outstandingPaise),
          style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily),
          fontWeight = FontWeight.Bold,
        )
      }
      Column(horizontalAlignment = Alignment.End) {
        Text("Overdue", style = MaterialTheme.typography.labelSmall, color = semantic.secondaryText)
        Text(
          text =
            if (item.overduePaise > 0L) "${MoneyFormatter.formatPaise(item.overduePaise)} (${item.daysOverdue}d)"
            else "₹0.00",
          style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
          color = if (item.overduePaise > 0L) MaterialTheme.colorScheme.error else semantic.secondaryText,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }

    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text =
        buildString {
          append("Oldest Bill: ${item.oldestPendingInvoiceNumber ?: "Opening / Ledger"}")
          item.dueDateMillis?.let { append(" • Due: ${DateTimeHelper.formatDateIst(it)}") }
        },
      style = MaterialTheme.typography.bodySmall,
      color = semantic.secondaryText,
    )
    Text(
      text =
        buildString {
          append("Last Pay: ${item.lastPaymentDateMillis?.let { DateTimeHelper.formatDateIst(it) } ?: "Never"}")
          append(" • Last Remind: ${item.lastReminderDateMillis?.let { DateTimeHelper.formatDateIst(it) } ?: "None"}")
        },
      style = MaterialTheme.typography.labelSmall,
      color = semantic.secondaryText,
    )

    Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      OutlinedButton(
        onClick = onCollect,
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("udhaar_collect_${item.customer.id}"),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
      ) {
        Icon(Icons.Outlined.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Collect", maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      OutlinedButton(
        onClick = onSendMessage,
        modifier = Modifier.weight(1f).minimumInteractiveComponentSize().testTag("udhaar_message_${item.customer.id}"),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
      ) {
        Icon(Icons.AutoMirrored.Outlined.Message, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(4.dp))
        Text("Remind", maxLines = 1, overflow = TextOverflow.Ellipsis)
      }
      IconButton(
        onClick = onScheduleReminder,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("udhaar_schedule_${item.customer.id}"),
      ) {
        Icon(Icons.Outlined.AlarmAdd, contentDescription = "Schedule reminder")
      }
      IconButton(
        onClick = onOpenProfile,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("udhaar_profile_${item.customer.id}"),
      ) {
        Icon(Icons.Outlined.Person, contentDescription = "Open customer profile")
      }
    }
  }
}

@Composable
private fun CollectUdhaarDialog(
  item: UdhaarRecoveryCustomer,
  onDismiss: () -> Unit,
  onConfirm: (Long, PaymentMethodType, String?, String?) -> Unit,
) {
  var amountText by remember { mutableStateOf(MoneyFormatter.formatPaise(item.outstandingPaise, false).replace(",", "")) }
  var method by remember { mutableStateOf(PaymentMethodType.CASH) }
  var ref by remember { mutableStateOf("") }
  var notes by remember { mutableStateOf("") }
  var err by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Collect Udhaar") },
    text = {
      Column(
        modifier = Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
      ) {
        Text(
          "${item.customer.customerName} • Due: ${MoneyFormatter.formatPaise(item.outstandingPaise)}",
          style = MaterialTheme.typography.titleSmall,
        )
        DkdTextField(
          value = amountText,
          onValueChange = { amountText = it; err = null },
          label = "Amount Received (₹)",
          keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
          errorText = err,
          testTag = "collect_udhaar_amount_input",
        )
        PaymentMethodChipRow(
          selected = method,
          onSelect = { method = it },
          includeCredit = false,
        )
        DkdTextField(value = ref, onValueChange = { ref = it }, label = "UTR / Reference (Optional)")
        DkdTextField(value = notes, onValueChange = { notes = it }, label = "Notes (Optional)")
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val paise = MoneyFormatter.parseRupeesToPaise(amountText)
          if (paise == null || paise <= 0L) {
            err = "Enter a valid positive amount"
          } else {
            onConfirm(paise, method, ref, notes)
          }
        },
        modifier = Modifier.testTag("collect_udhaar_confirm_btn"),
      ) {
        Text("Record Payment")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
private fun ScheduleReminderDialog(
  item: UdhaarRecoveryCustomer,
  onDismiss: () -> Unit,
  onSchedule: (Long, ReminderChannel, String) -> Unit,
) {
  var plusDays by remember { mutableStateOf(1) }
  var channel by remember { mutableStateOf(ReminderChannel.NOTIFICATION) }
  var note by remember {
    mutableStateOf(
      "Friendly reminder for ${item.customer.customerName}: ${MoneyFormatter.formatPaise(item.outstandingPaise)} pending."
    )
  }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text("Schedule Follow-Up Reminder") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm)) {
        Text(item.customer.customerName, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          listOf(0 to "Today", 1 to "+1d", 3 to "+3d", 7 to "+7d", 15 to "+15d").forEach { (d, label) ->
            FilterChip(
              selected = plusDays == d,
              onClick = { plusDays = d },
              label = { Text(label) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            )
          }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          ReminderChannel.entries.forEach { ch ->
            FilterChip(
              selected = channel == ch,
              onClick = { channel = ch },
              label = { Text(ch.label.substringBefore(" ")) },
              modifier = Modifier.minimumInteractiveComponentSize(),
            )
          }
        }
        DkdTextField(
          value = note,
          onValueChange = { note = it },
          label = "Reminder Message",
          singleLine = false,
          testTag = "schedule_reminder_note_input",
        )
      }
    },
    confirmButton = {
      TextButton(
        onClick = {
          val targetMillis = DateTimeHelper.addDaysIst(System.currentTimeMillis(), plusDays)
          onSchedule(targetMillis, channel, note)
        },
        modifier = Modifier.testTag("schedule_reminder_confirm_btn"),
      ) {
        Text("Schedule")
      }
    },
    dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
  )
}

@Composable
fun UdhaarAnalyticsScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)
  val viewModel: UdhaarViewModel =
    viewModel(
      factory =
        UdhaarViewModel.Factory(
          container.udhaarAndReminderRepository,
          container.paymentRepository,
          container.customerRepository,
          container.localPreferences,
          container.settingsRepository,
          container.businessProfileRepository,
        )
    )
  LaunchedEffect(Unit) { viewModel.loadAnalytics() }
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  Column(modifier = Modifier.fillMaxSize().testTag("udhaar_analytics_screen")) {
    DkdTopBar(
      title = "Udhaar Recovery Analytics",
      subtitle = "Collection Rate & Ageing Breakdown",
      onNavigateBack = onNavigateBack,
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.widthIn(max = 840.dp)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
      ) {
        DateRangePresetBar(
          selectedPreset = uiState.analyticsPreset,
          customStartMillis = uiState.analyticsStartMillis,
          customEndMillis = uiState.analyticsEndMillis,
          onSelectPreset = { viewModel.setAnalyticsRange(it) },
          onCustomRangeApplied = { s, e ->
            viewModel.setAnalyticsRange(com.example.domain.models.DateRangePreset.CUSTOM, s, e)
          },
        )

        val a = uiState.analytics
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          KpiStatCard(
            title = "Recovered",
            value = MoneyFormatter.formatPaise(a?.totalRecoveredInPeriodPaise ?: 0L),
            subtitle = "Recovery rate: ${a?.recoveryRatePercent ?: 0}%",
            icon = Icons.Outlined.Payments,
            accentColor = semantic.success,
            modifier = Modifier.weight(1f),
          )
          KpiStatCard(
            title = "Credit Issued",
            value = MoneyFormatter.formatPaise(a?.totalCreditIssuedInPeriodPaise ?: 0L),
            subtitle = "Avg collect: ${a?.averageDaysToCollect ?: 0} days",
            icon = Icons.Outlined.Analytics,
            modifier = Modifier.weight(1f),
          )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          KpiStatCard(
            title = "Overdue Accounts",
            value = "${a?.activeOverdueCustomers ?: 0}",
            icon = Icons.Outlined.Person,
            accentColor = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
          )
          KpiStatCard(
            title = "Reminders Sent",
            value = "${a?.remindersTriggeredCount ?: 0}",
            icon = Icons.Outlined.NotificationsActive,
            modifier = Modifier.weight(1f),
          )
        }

        Text("Customer Ageing Buckets", style = MaterialTheme.typography.titleMedium)
        val buckets = a?.ageingBuckets.orEmpty()
        if (buckets.isEmpty()) {
          EmptyStatePanel(
            icon = Icons.Outlined.Analytics,
            title = "No Ageing Data",
            message = "No customers currently hold pending Udhaar balances.",
          )
        } else {
          buckets.forEach { b ->
            DkdSectionCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(b.customerName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                  text = MoneyFormatter.formatPaise(b.totalOutstandingPaise),
                  style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Spacer(modifier = Modifier.height(6.dp))
              HorizontalDivider(color = semantic.cardBorder)
              Spacer(modifier = Modifier.height(6.dp))
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                AgeChip("1-7d", b.bucket1To7Paise)
                AgeChip("8-15d", b.bucket8To15Paise)
                AgeChip("16-30d", b.bucket16To30Paise)
                AgeChip("30+d", b.bucket30PlusPaise)
                AgeChip("Not Due", b.notYetDuePaise)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun AgeChip(label: String, paise: Long) {
  Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, style = MaterialTheme.typography.labelSmall, color = LocalDkdSemanticColors.current.secondaryText)
    Text(
      text = MoneyFormatter.formatPaise(paise),
      style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
      fontWeight = FontWeight.SemiBold,
    )
  }
}
