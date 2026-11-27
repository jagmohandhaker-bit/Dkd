package com.example.data.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.database.entities.PaymentReminderEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
  @Insert(onConflict = OnConflictStrategy.ABORT)
  suspend fun insertReminder(reminder: PaymentReminderEntity): Long

  @Update suspend fun updateReminder(reminder: PaymentReminderEntity)

  @Query("SELECT * FROM payment_reminders WHERE id = :id LIMIT 1")
  suspend fun getReminderById(id: Long): PaymentReminderEntity?

  @Query("SELECT * FROM payment_reminders WHERE idempotency_key = :key LIMIT 1")
  suspend fun findByIdempotencyKey(key: String): PaymentReminderEntity?

  @Query(
    """
    SELECT * FROM payment_reminders
    WHERE (:customerId IS NULL OR customer_id = :customerId)
      AND (:status IS NULL OR status = :status)
    ORDER BY scheduled_at DESC, id DESC
    LIMIT :limit OFFSET :offset
    """
  )
  suspend fun searchRemindersPaged(
    customerId: Long?,
    status: String?,
    limit: Int,
    offset: Int,
  ): List<PaymentReminderEntity>

  @Query(
    """
    SELECT COUNT(*) FROM payment_reminders
    WHERE (:customerId IS NULL OR customer_id = :customerId)
      AND (:status IS NULL OR status = :status)
    """
  )
  suspend fun countReminders(customerId: Long?, status: String?): Int

  @Query(
    """
    SELECT * FROM payment_reminders
    WHERE status = 'SCHEDULED' AND is_paused = 0
    ORDER BY scheduled_at ASC
    """
  )
  suspend fun getAllActiveScheduledReminders(): List<PaymentReminderEntity>

  @Query(
    """
    SELECT * FROM payment_reminders
    WHERE status = 'SCHEDULED' AND is_paused = 0 AND scheduled_at BETWEEN :startMillis AND :endMillis
    ORDER BY scheduled_at ASC
    """
  )
  suspend fun getScheduledRemindersInRange(startMillis: Long, endMillis: Long): List<PaymentReminderEntity>

  @Query(
    """
    SELECT COUNT(*) FROM payment_reminders
    WHERE status = 'SCHEDULED' AND is_paused = 0 AND scheduled_at BETWEEN :startMillis AND :endMillis
    """
  )
  suspend fun countScheduledRemindersInRange(startMillis: Long, endMillis: Long): Int

  @Query(
    """
    SELECT * FROM payment_reminders
    WHERE customer_id = :customerId
    ORDER BY scheduled_at DESC, id DESC
    LIMIT 1
    """
  )
  suspend fun getLatestReminderForCustomer(customerId: Long): PaymentReminderEntity?

  @Query(
    """
    UPDATE payment_reminders
    SET status = :newStatus, completed_at = :completedAt, updated_at = :updatedAt
    WHERE id = :reminderId
    """
  )
  suspend fun updateReminderStatus(
    reminderId: Long,
    newStatus: String,
    completedAt: Long?,
    updatedAt: Long,
  )

  @Query(
    """
    UPDATE payment_reminders
    SET scheduled_at = :newScheduledAt, next_reminder_at = :newScheduledAt, updated_at = :updatedAt
    WHERE id = :reminderId AND status = 'SCHEDULED'
    """
  )
  suspend fun rescheduleReminder(reminderId: Long, newScheduledAt: Long, updatedAt: Long)

  @Query(
    """
    UPDATE payment_reminders
    SET status = 'CANCELLED', completed_at = :nowMillis, updated_at = :nowMillis
    WHERE customer_id = :customerId AND status IN ('SCHEDULED', 'PAUSED')
    """
  )
  suspend fun cancelPendingRemindersForCustomer(customerId: Long, nowMillis: Long)

  @Query(
    """
    UPDATE payment_reminders
    SET status = 'CANCELLED', completed_at = :nowMillis, updated_at = :nowMillis
    WHERE invoice_id = :invoiceId AND status IN ('SCHEDULED', 'PAUSED')
    """
  )
  suspend fun cancelPendingRemindersForInvoice(invoiceId: Long, nowMillis: Long)

  @Query(
    """
    UPDATE payment_reminders
    SET is_paused = :paused,
        status = CASE WHEN :paused = 1 AND status = 'SCHEDULED' THEN 'PAUSED' WHEN :paused = 0 AND status = 'PAUSED' THEN 'SCHEDULED' ELSE status END,
        updated_at = :nowMillis
    WHERE customer_id = :customerId AND status IN ('SCHEDULED', 'PAUSED')
    """
  )
  suspend fun setRemindersPausedForCustomer(customerId: Long, paused: Boolean, nowMillis: Long)

  @Query(
    """
    UPDATE payment_reminders
    SET is_paused = :paused,
        status = CASE WHEN :paused = 1 AND status = 'SCHEDULED' THEN 'PAUSED' WHEN :paused = 0 AND status = 'PAUSED' THEN 'SCHEDULED' ELSE status END,
        updated_at = :nowMillis
    WHERE status IN ('SCHEDULED', 'PAUSED')
    """
  )
  suspend fun setAllRemindersPaused(paused: Boolean, nowMillis: Long)

  @Query("SELECT * FROM payment_reminders ORDER BY scheduled_at DESC, id DESC LIMIT 100")
  fun observeRecentReminders(): Flow<List<PaymentReminderEntity>>
}
