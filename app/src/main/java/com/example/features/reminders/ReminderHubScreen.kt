package com.example.features.reminders

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.utils.DateTimeHelper
import com.example.core.utils.MoneyFormatter
import com.example.domain.models.PaymentReminder
import com.example.domain.models.ReminderChannel
import com.example.domain.models.ReminderStatus
import com.example.features.udhaar.UdhaarViewModel
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.components.EmptyStatePanel
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun ReminderHubScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)
  val context = LocalContext.current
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

  var selectedTab by remember { mutableIntStateOf(0) }

  Column(modifier = Modifier.fillMaxSize().testTag("reminder_hub_screen")) {
    DkdTopBar(
      title = "Smart Payment Reminders",
      subtitle = "Follow-Up Queue, History & Quiet Hours",
      onNavigateBack = onNavigateBack,
    )

    TabRow(selectedTabIndex = selectedTab) {
      Tab(
        selected = selectedTab == 0,
        onClick = { selectedTab = 0 },
        text = { Text("Scheduled (${uiState.scheduledReminders.size})") },
        modifier = Modifier.testTag("reminders_tab_scheduled"),
      )
      Tab(
        selected = selectedTab == 1,
        onClick = { selectedTab = 1 },
        text = { Text("History") },
        modifier = Modifier.testTag("reminders_tab_history"),
      )
      Tab(
        selected = selectedTab == 2,
        onClick = { selectedTab = 2 },
        text = { Text("Schedule & Rules") },
        modifier = Modifier.testTag("reminders_tab_settings"),
      )
    }

    if (!uiState.statusMessage.isNullOrBlank()) {
      Box(modifier = Modifier.padding(horizontal = AppDimensions.SpaceMd, vertical = 6.dp)) {
        DkdStatusBadge(
          text = uiState.statusMessage!!,
          containerColor = semantic.successContainer,
          contentColor = semantic.success,
        )
      }
    }
    if (!uiState.errorMessage.isNullOrBlank()) {
      Box(modifier = Modifier.padding(horizontal = AppDimensions.SpaceMd, vertical = 6.dp)) {
        DkdStatusBadge(
          text = uiState.errorMessage!!,
          containerColor = MaterialTheme.colorScheme.errorContainer,
          contentColor = MaterialTheme.colorScheme.error,
        )
      }
    }

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      when (selectedTab) {
        0 -> {
          LazyColumn(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            contentPadding = PaddingValues(AppDimensions.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
          ) {
            item {
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0 to "Today", 7 to "This Week", 30 to "Next 30 Days").forEach { (days, label) ->
                  FilterChip(
                    selected = uiState.scheduledRangeDays == days,
                    onClick = { viewModel.setScheduledRangeDays(days) },
                    label = { Text(label) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("rem_range_${days}d"),
                  )
                }
              }
            }
            if (uiState.scheduledReminders.isEmpty()) {
              item {
                EmptyStatePanel(
                  icon = Icons.Outlined.NotificationsActive,
                  title = "No Scheduled Reminders",
                  message = "Credit invoices automatically generate Day ${uiState.prefs.reminderScheduleDaysCsv} follow-ups when finalized.",
                )
              }
            } else {
              items(uiState.scheduledReminders, key = { it.id }) { rem ->
                ScheduledReminderCard(
                  reminder = rem,
                  onSnooze1Day = { viewModel.snoozeReminder(rem, 1) },
                  onSnooze3Days = { viewModel.snoozeReminder(rem, 3) },
                  onCancel = { viewModel.cancelReminder(rem.id) },
                  onSendWhatsApp = {
                    val msg =
                      rem.message
                        ?: "Reminder for ${rem.customerName}: ${MoneyFormatter.formatPaise(rem.outstandingPaise)} pending."
                    viewModel.logExternalMessage(
                      customerId = rem.customerId,
                      invoiceId = rem.invoiceId,
                      channel = ReminderChannel.WHATSAPP,
                      message = msg,
                      status = ReminderStatus.SENT_THROUGH_USER_ACTION,
                    )
                    context.startActivity(
                      container.pdfAndPrintService.buildWhatsAppMessageIntent(
                        phoneNumber = rem.customerPhone,
                        message = msg,
                        preferWhatsAppBusiness = uiState.preferWhatsAppBusiness,
                      )
                    )
                  },
                )
              }
            }
          }
        }

        1 -> {
          LazyColumn(
            modifier = Modifier.widthIn(max = 840.dp).fillMaxSize(),
            contentPadding = PaddingValues(AppDimensions.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
          ) {
            item {
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                FilterChip(
                  selected = uiState.historyStatusFilter == null,
                  onClick = { viewModel.setHistoryStatusFilter(null) },
                  label = { Text("All") },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                )
                listOf(
                  ReminderStatus.OPENED,
                  ReminderStatus.SENT_THROUGH_USER_ACTION,
                  ReminderStatus.COMPLETED,
                  ReminderStatus.CANCELLED,
                  ReminderStatus.FAILED,
                ).forEach { st ->
                  FilterChip(
                    selected = uiState.historyStatusFilter == st,
                    onClick = { viewModel.setHistoryStatusFilter(st) },
                    label = { Text(st.label) },
                    modifier = Modifier.minimumInteractiveComponentSize(),
                  )
                }
              }
            }
            if (uiState.reminderHistory.isEmpty()) {
              item {
                EmptyStatePanel(
                  icon = Icons.Outlined.NotificationsActive,
                  title = "No Reminder History",
                  message = "Reminder triggers, WhatsApp/SMS opens, and completed payouts will be logged here.",
                )
              }
            } else {
              items(uiState.reminderHistory, key = { it.id }) { rem ->
                DkdSectionCard {
                  Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(rem.customerName.ifBlank { "Customer #${rem.customerId}" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    DkdStatusBadge(text = rem.status.label)
                  }
                  Spacer(modifier = Modifier.height(4.dp))
                  Text(
                    text = "${rem.channel.label} • ${rem.reminderType} • ${DateTimeHelper.formatDateTimeIst(rem.scheduledAtMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = semantic.secondaryText,
                  )
                  if (!rem.message.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(rem.message, style = MaterialTheme.typography.bodySmall)
                  }
                }
              }
            }
          }
        }

        2 -> {
          var daysCsv by remember(uiState.prefs.reminderScheduleDaysCsv) {
            mutableStateOf(uiState.prefs.reminderScheduleDaysCsv)
          }
          var quietStart by remember(uiState.prefs.reminderQuietHoursStart) {
            mutableStateOf(uiState.prefs.reminderQuietHoursStart.toString())
          }
          var quietEnd by remember(uiState.prefs.reminderQuietHoursEnd) {
            mutableStateOf(uiState.prefs.reminderQuietHoursEnd.toString())
          }
          var threshold by remember(uiState.prefs.highOutstandingThresholdPaise) {
            mutableStateOf((uiState.prefs.highOutstandingThresholdPaise / 100L).toString())
          }
          var pauseAll by remember(uiState.prefs.pauseAllReminders) {
            mutableStateOf(uiState.prefs.pauseAllReminders)
          }

          Column(
            modifier =
              Modifier.widthIn(max = AppDimensions.MaxContentWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(AppDimensions.SpaceMd),
            verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
          ) {
            DkdSectionCard {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(modifier = Modifier.weight(1f)) {
                  Text("Pause All Payment Reminders", style = MaterialTheme.typography.titleMedium)
                  Text(
                    "Temporarily halt all scheduled notifications globally",
                    style = MaterialTheme.typography.bodySmall,
                    color = semantic.secondaryText,
                  )
                }
                Switch(
                  checked = pauseAll,
                  onCheckedChange = {
                    pauseAll = it
                    viewModel.setAllRemindersPaused(it)
                  },
                  modifier = Modifier.testTag("switch_pause_all_reminders"),
                )
              }
            }

            DkdSectionCard {
              Text("Follow-Up Cadence & Quiet Hours", style = MaterialTheme.typography.titleMedium)
              Spacer(modifier = Modifier.height(8.dp))
              DkdTextField(
                value = daysCsv,
                onValueChange = { daysCsv = it },
                label = "Follow-Up Intervals (Days After Due, Comma-Separated)",
                placeholder = "1,3,7,15,30",
                testTag = "reminder_days_csv_input",
              )
              Spacer(modifier = Modifier.height(8.dp))
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DkdTextField(
                  value = quietStart,
                  onValueChange = { if (it.all { c -> c.isDigit() }) quietStart = it },
                  label = "Quiet Start Hour (0-23)",
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f),
                )
                DkdTextField(
                  value = quietEnd,
                  onValueChange = { if (it.all { c -> c.isDigit() }) quietEnd = it },
                  label = "Quiet End Hour (0-23)",
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.weight(1f),
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              DkdTextField(
                value = threshold,
                onValueChange = { threshold = it },
                label = "High Outstanding Priority Threshold (₹)",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                testTag = "high_udhaar_threshold_input",
              )
              Spacer(modifier = Modifier.height(12.dp))
              DkdPrimaryButton(
                text = "Save Reminder Rules",
                onClick = {
                  viewModel.saveReminderSettings(
                    scheduleDaysCsv = daysCsv,
                    quietStartHour = quietStart.toIntOrNull() ?: 21,
                    quietEndHour = quietEnd.toIntOrNull() ?: 8,
                    highThresholdRupees = threshold,
                    pauseAll = pauseAll,
                  )
                },
                testTag = "save_reminder_rules_btn",
              )
            }

            if (uiState.excludedOrPausedCustomers.isNotEmpty()) {
              DkdSectionCard {
                Text("Paused / Excluded Customers", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                uiState.excludedOrPausedCustomers.forEach { c ->
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    Text(c.customerName, style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { viewModel.clearCustomerExclusion(c.id) }) { Text("Resume") }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ScheduledReminderCard(
  reminder: PaymentReminder,
  onSnooze1Day: () -> Unit,
  onSnooze3Days: () -> Unit,
  onCancel: () -> Unit,
  onSendWhatsApp: () -> Unit,
) {
  val semantic = LocalDkdSemanticColors.current
  DkdSectionCard {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(reminder.customerName.ifBlank { "Customer #${reminder.customerId}" }, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        Text(
          text = "${reminder.reminderType} • ${DateTimeHelper.formatDateTimeIst(reminder.scheduledAtMillis)}",
          style = MaterialTheme.typography.labelSmall,
          color = semantic.secondaryText,
        )
      }
      Text(
        text = MoneyFormatter.formatPaise(reminder.outstandingPaise),
        style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.Bold,
      )
    }
    if (!reminder.message.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(4.dp))
      Text(reminder.message, style = MaterialTheme.typography.bodySmall)
    }
    Spacer(modifier = Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        TextButton(onClick = onSnooze1Day, modifier = Modifier.testTag("snooze_1d_${reminder.id}")) { Text("+1d") }
        TextButton(onClick = onSnooze3Days) { Text("+3d") }
        TextButton(onClick = onCancel, modifier = Modifier.testTag("cancel_rem_${reminder.id}")) {
          Text("Cancel", color = MaterialTheme.colorScheme.error)
        }
      }
      TextButton(onClick = onSendWhatsApp, modifier = Modifier.testTag("send_rem_wa_${reminder.id}")) {
        Text("Send WhatsApp")
      }
    }
  }
}
