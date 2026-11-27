package com.example.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.DkdBillingApp
import com.example.core.logging.AppLogger
import com.example.domain.models.ReminderStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class PaymentReminderReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    if (intent?.action != PaymentReminderScheduler.ACTION_TRIGGER_REMINDER) return
    val reminderId = intent.getLongExtra(PaymentReminderScheduler.EXTRA_REMINDER_ID, -1L)
    if (reminderId <= 0L) return

    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val app = context.applicationContext as? DkdBillingApp ?: return@launch
        val db = app.container.database
        val prefs = app.container.localPreferences.getCurrentPreferences()
        val scheduler = PaymentReminderScheduler(context)

        val reminder = db.reminderDao().getReminderById(reminderId) ?: return@launch
        if (reminder.status != ReminderStatus.SCHEDULED.name || reminder.isPaused || prefs.pauseAllReminders) {
          return@launch
        }

        val customer = db.partyDao().getCustomerById(reminder.customerId)
        val now = System.currentTimeMillis()
        if (customer == null || customer.excludedFromReminders || customer.remindersPaused || customer.currentBalancePaise <= 0L) {
          db.reminderDao().updateReminderStatus(
            reminderId = reminder.id,
            newStatus = ReminderStatus.CANCELLED.name,
            completedAt = now,
            updatedAt = now,
          )
          return@launch
        }

        if (scheduler.isInsideQuietHours(prefs.reminderQuietHoursStart, prefs.reminderQuietHoursEnd, now)) {
          val deferredMillis = scheduler.nextActiveTimeAfterQuietHours(prefs.reminderQuietHoursEnd, now)
          db.reminderDao().rescheduleReminder(reminder.id, deferredMillis, now)
          scheduler.scheduleReminderAlarm(reminder.id, customer.id, deferredMillis)
          return@launch
        }

        val shown =
          scheduler.showLocalReminderNotification(
            reminderId = reminder.id,
            customerId = customer.id,
            customerName = customer.customerName,
            outstandingPaise = customer.currentBalancePaise,
            message = reminder.message,
          )
        if (shown) {
          db.reminderDao().updateReminderStatus(
            reminderId = reminder.id,
            newStatus = ReminderStatus.COMPLETED.name,
            completedAt = now,
            updatedAt = now,
          )
        }
      } catch (t: Throwable) {
        AppLogger.e("ReminderReceiver", "Error processing reminder broadcast", t)
      } finally {
        pendingResult.finish()
      }
    }
  }
}
