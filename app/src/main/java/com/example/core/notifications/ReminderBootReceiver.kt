package com.example.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.DkdBillingApp
import com.example.core.logging.AppLogger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderBootReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent?) {
    val action = intent?.action ?: return
    if (
      action != Intent.ACTION_BOOT_COMPLETED &&
        action != Intent.ACTION_MY_PACKAGE_REPLACED &&
        action != Intent.ACTION_TIMEZONE_CHANGED
    ) {
      return
    }
    val pendingResult = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        val app = context.applicationContext as? DkdBillingApp ?: return@launch
        PaymentReminderScheduler(context).rescheduleAllActiveReminders(app.container.database)
      } catch (t: Throwable) {
        AppLogger.e("ReminderBootReceiver", "Error restoring reminders on $action", t)
      } finally {
        pendingResult.finish()
      }
    }
  }
}
