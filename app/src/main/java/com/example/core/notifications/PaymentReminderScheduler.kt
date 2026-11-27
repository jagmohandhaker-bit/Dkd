package com.example.core.notifications

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.core.constants.AppConstants
import com.example.core.logging.AppLogger
import com.example.core.utils.MoneyFormatter
import com.example.data.database.DkdDatabase
import java.util.Calendar
import java.util.TimeZone

class PaymentReminderScheduler(private val context: Context) {
  fun ensureNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
      if (manager != null) {
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            "Payment & Udhaar Reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
          ).apply {
            description = "Offline scheduled payment follow-ups and collection reminders"
          }
        manager.createNotificationChannel(channel)
      }
    }
  }

  fun scheduleReminderAlarm(
    reminderId: Long,
    customerId: Long,
    scheduledAtMillis: Long,
  ) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val pendingIntent = buildPendingIntent(reminderId, customerId)
    val triggerAt = maxOf(scheduledAtMillis, System.currentTimeMillis() + 1000L)
    try {
      alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
    } catch (t: Throwable) {
      AppLogger.e(TAG, "Unable to schedule reminder alarm $reminderId", t)
    }
  }

  fun cancelReminderAlarm(reminderId: Long, customerId: Long) {
    val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
    val intent =
      Intent(context, PaymentReminderReceiver::class.java).apply {
        action = ACTION_TRIGGER_REMINDER
        putExtra(EXTRA_REMINDER_ID, reminderId)
        putExtra(EXTRA_CUSTOMER_ID, customerId)
      }
    val flags =
      PendingIntent.FLAG_NO_CREATE or
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0
    val existing = PendingIntent.getBroadcast(context, reminderId.toInt(), intent, flags)
    if (existing != null) {
      alarmManager.cancel(existing)
      existing.cancel()
    }
  }

  suspend fun rescheduleAllActiveReminders(database: DkdDatabase) {
    val active = database.reminderDao().getAllActiveScheduledReminders()
    active.forEach { reminder ->
      scheduleReminderAlarm(
        reminderId = reminder.id,
        customerId = reminder.customerId,
        scheduledAtMillis = reminder.scheduledAt,
      )
    }
    AppLogger.d(TAG, "Rescheduled ${active.size} active payment reminders")
  }

  fun showLocalReminderNotification(
    reminderId: Long,
    customerId: Long,
    customerName: String,
    outstandingPaise: Long,
    message: String?,
  ): Boolean {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      val granted =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      if (!granted) {
        AppLogger.d(TAG, "POST_NOTIFICATIONS permission not granted; skipping notification")
        return false
      }
    }
    ensureNotificationChannel()

    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        putExtra(EXTRA_CUSTOMER_ID, customerId)
        putExtra(EXTRA_REMINDER_ID, reminderId)
      }
    val contentIntent =
      PendingIntent.getActivity(
        context,
        reminderId.toInt(),
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0,
      )

    val formattedDue = MoneyFormatter.formatPaise(outstandingPaise)
    val body =
      message?.takeIf { it.isNotBlank() }
        ?: "Follow up with $customerName for pending Udhaar of $formattedDue."

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle("Payment Reminder: $customerName ($formattedDue)")
        .setContentText(body)
        .setStyle(NotificationCompat.BigTextStyle().bigText(body))
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .setContentIntent(contentIntent)
        .build()

    NotificationManagerCompat.from(context).notify(reminderId.toInt(), notification)
    return true
  }

  fun isInsideQuietHours(quietStartHour: Int, quietEndHour: Int, nowMillis: Long): Boolean {
    val cal =
      Calendar.getInstance(TimeZone.getTimeZone(AppConstants.DEFAULT_TIMEZONE)).apply {
        timeInMillis = nowMillis
      }
    val hour = cal.get(Calendar.HOUR_OF_DAY)
    return if (quietStartHour < quietEndHour) {
      hour in quietStartHour until quietEndHour
    } else if (quietStartHour > quietEndHour) {
      hour >= quietStartHour || hour < quietEndHour
    } else {
      false
    }
  }

  fun nextActiveTimeAfterQuietHours(quietEndHour: Int, nowMillis: Long): Long {
    val cal =
      Calendar.getInstance(TimeZone.getTimeZone(AppConstants.DEFAULT_TIMEZONE)).apply {
        timeInMillis = nowMillis
      }
    val currentHour = cal.get(Calendar.HOUR_OF_DAY)
    if (currentHour >= quietEndHour) {
      cal.add(Calendar.DAY_OF_MONTH, 1)
    }
    cal.set(Calendar.HOUR_OF_DAY, quietEndHour)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
  }

  private fun buildPendingIntent(reminderId: Long, customerId: Long): PendingIntent {
    val intent =
      Intent(context, PaymentReminderReceiver::class.java).apply {
        action = ACTION_TRIGGER_REMINDER
        putExtra(EXTRA_REMINDER_ID, reminderId)
        putExtra(EXTRA_CUSTOMER_ID, customerId)
      }
    return PendingIntent.getBroadcast(
      context,
      reminderId.toInt(),
      intent,
      PendingIntent.FLAG_UPDATE_CURRENT or
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0,
    )
  }

  companion object {
    private const val TAG = "ReminderScheduler"
    const val CHANNEL_ID = "dkd_udhaar_reminders"
    const val ACTION_TRIGGER_REMINDER = "com.dkdbilling.app.ACTION_TRIGGER_REMINDER"
    const val EXTRA_REMINDER_ID = "extra_reminder_id"
    const val EXTRA_CUSTOMER_ID = "extra_customer_id"
  }
}
