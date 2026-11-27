package com.example.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.constants.AppConstants
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.logging.AppLogger
import com.example.domain.models.ThemeMode
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dkdDataStore: DataStore<Preferences> by preferencesDataStore(
  name = "dkd_billing_preferences"
)

data class AppPreferencesState(
  val isFirstLaunch: Boolean = true,
  val isOnboardingCompleted: Boolean = false,
  val themeMode: ThemeMode = ThemeMode.SYSTEM,
  val pinLockEnabled: Boolean = false,
  val isPinConfigured: Boolean = false,
  val pinHash: String = "",
  val pinSalt: String = "",
  val recoveryHash: String = "",
  val recoverySalt: String = "",
  val biometricEnabled: Boolean = false,
  val lockOnResumeEnabled: Boolean = true,
  val autoLockTimeoutMinutes: Int = 1,
  val backupDirectoryPath: String = "",
  val autoBackupEnabled: Boolean = false,
  val dailyUdhaarTargetPaise: Long = 0L,
  val highOutstandingThresholdPaise: Long = AppConstants.DEFAULT_HIGH_OUTSTANDING_THRESHOLD_PAISE,
  val reminderScheduleDaysCsv: String = "1,3,7,15,30",
  val reminderQuietHoursStart: Int = 21,
  val reminderQuietHoursEnd: Int = 8,
  val pauseAllReminders: Boolean = false,
  val lastPrinterAddress: String = "",
  val lastPrinterName: String = "",
)

/**
 * Local storage service dedicated to application settings, onboarding state,
 * security credentials, theme selection, and directory paths. Financial records live strictly in SQLite.
 */
class LocalPreferencesDataSource(
  private val context: Context,
  injectedDataStore: DataStore<Preferences>? = null,
) {
  private val dataStore: DataStore<Preferences> = injectedDataStore ?: context.dkdDataStore

  private object Keys {
    val IS_FIRST_LAUNCH = booleanPreferencesKey("is_first_launch")
    val IS_ONBOARDING_COMPLETED = booleanPreferencesKey("is_onboarding_completed")
    val THEME_MODE = stringPreferencesKey("theme_mode")
    val PIN_LOCK_ENABLED = booleanPreferencesKey("pin_lock_enabled")
    val PIN_HASH = stringPreferencesKey("pin_hash")
    val PIN_SALT = stringPreferencesKey("pin_salt")
    val RECOVERY_HASH = stringPreferencesKey("recovery_hash")
    val RECOVERY_SALT = stringPreferencesKey("recovery_salt")
    val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
    val LOCK_ON_RESUME = booleanPreferencesKey("lock_on_resume")
    val AUTO_LOCK_TIMEOUT_MINUTES = intPreferencesKey("auto_lock_timeout_minutes")
    val BACKUP_DIRECTORY_PATH = stringPreferencesKey("backup_directory_path")
    val AUTO_BACKUP_ENABLED = booleanPreferencesKey("auto_backup_enabled")
    val DAILY_UDHAAR_TARGET_PAISE = longPreferencesKey("daily_udhaar_target_paise")
    val HIGH_OUTSTANDING_THRESHOLD_PAISE = longPreferencesKey("high_outstanding_threshold_paise")
    val REMINDER_SCHEDULE_DAYS = stringPreferencesKey("reminder_schedule_days")
    val REMINDER_QUIET_START = intPreferencesKey("reminder_quiet_start")
    val REMINDER_QUIET_END = intPreferencesKey("reminder_quiet_end")
    val PAUSE_ALL_REMINDERS = booleanPreferencesKey("pause_all_reminders")
    val LAST_PRINTER_ADDRESS = stringPreferencesKey("last_printer_address")
    val LAST_PRINTER_NAME = stringPreferencesKey("last_printer_name")
  }

  val preferencesFlow: Flow<AppPreferencesState> =
    dataStore.data
      .catch { exception ->
        if (exception is IOException) {
          AppLogger.e(TAG, "Error reading DataStore preferences", exception)
          emit(emptyPreferences())
        } else {
          throw exception
        }
      }
      .map { prefs ->
        val pinHash = prefs[Keys.PIN_HASH].orEmpty()
        val pinSalt = prefs[Keys.PIN_SALT].orEmpty()
        AppPreferencesState(
          isFirstLaunch = prefs[Keys.IS_FIRST_LAUNCH] ?: true,
          isOnboardingCompleted = prefs[Keys.IS_ONBOARDING_COMPLETED] ?: false,
          themeMode = ThemeMode.fromStorage(prefs[Keys.THEME_MODE]),
          pinLockEnabled = prefs[Keys.PIN_LOCK_ENABLED] ?: false,
          isPinConfigured = pinHash.isNotEmpty() && pinSalt.isNotEmpty(),
          pinHash = pinHash,
          pinSalt = pinSalt,
          recoveryHash = prefs[Keys.RECOVERY_HASH].orEmpty(),
          recoverySalt = prefs[Keys.RECOVERY_SALT].orEmpty(),
          biometricEnabled = prefs[Keys.BIOMETRIC_ENABLED] ?: false,
          lockOnResumeEnabled = prefs[Keys.LOCK_ON_RESUME] ?: true,
          autoLockTimeoutMinutes = prefs[Keys.AUTO_LOCK_TIMEOUT_MINUTES] ?: 1,
          backupDirectoryPath =
            prefs[Keys.BACKUP_DIRECTORY_PATH] ?: getDefaultBackupDirectory().absolutePath,
          autoBackupEnabled = prefs[Keys.AUTO_BACKUP_ENABLED] ?: false,
          dailyUdhaarTargetPaise = prefs[Keys.DAILY_UDHAAR_TARGET_PAISE] ?: 0L,
          highOutstandingThresholdPaise =
            prefs[Keys.HIGH_OUTSTANDING_THRESHOLD_PAISE]
              ?: AppConstants.DEFAULT_HIGH_OUTSTANDING_THRESHOLD_PAISE,
          reminderScheduleDaysCsv = prefs[Keys.REMINDER_SCHEDULE_DAYS] ?: "1,3,7,15,30",
          reminderQuietHoursStart = prefs[Keys.REMINDER_QUIET_START] ?: 21,
          reminderQuietHoursEnd = prefs[Keys.REMINDER_QUIET_END] ?: 8,
          pauseAllReminders = prefs[Keys.PAUSE_ALL_REMINDERS] ?: false,
          lastPrinterAddress = prefs[Keys.LAST_PRINTER_ADDRESS].orEmpty(),
          lastPrinterName = prefs[Keys.LAST_PRINTER_NAME].orEmpty(),
        )
      }

  suspend fun getCurrentPreferences(): AppPreferencesState = preferencesFlow.first()

  suspend fun setThemeMode(mode: ThemeMode): AppResult<Unit> =
    updateSafely { prefs -> prefs[Keys.THEME_MODE] = mode.storageValue }

  suspend fun markOnboardingCompleted(): AppResult<Unit> =
    updateSafely { prefs ->
      prefs[Keys.IS_FIRST_LAUNCH] = false
      prefs[Keys.IS_ONBOARDING_COMPLETED] = true
    }

  suspend fun savePinCredentials(
    hashBase64: String,
    saltBase64: String,
    enabled: Boolean,
    recoveryHashBase64: String? = null,
    recoverySaltBase64: String? = null,
  ): AppResult<Unit> =
    updateSafely { prefs ->
      prefs[Keys.PIN_HASH] = hashBase64
      prefs[Keys.PIN_SALT] = saltBase64
      prefs[Keys.PIN_LOCK_ENABLED] = enabled
      if (recoveryHashBase64 != null && recoverySaltBase64 != null) {
        prefs[Keys.RECOVERY_HASH] = recoveryHashBase64
        prefs[Keys.RECOVERY_SALT] = recoverySaltBase64
      }
    }

  suspend fun setPinLockEnabled(enabled: Boolean): AppResult<Unit> =
    updateSafely { prefs -> prefs[Keys.PIN_LOCK_ENABLED] = enabled }

  suspend fun setBiometricEnabled(enabled: Boolean): AppResult<Unit> =
    updateSafely { prefs -> prefs[Keys.BIOMETRIC_ENABLED] = enabled }

  suspend fun setLockOnResumeEnabled(enabled: Boolean): AppResult<Unit> =
    updateSafely { prefs -> prefs[Keys.LOCK_ON_RESUME] = enabled }

  suspend fun setAutoLockTimeoutMinutes(minutes: Int): AppResult<Unit> =
    updateSafely { prefs -> prefs[Keys.AUTO_LOCK_TIMEOUT_MINUTES] = minutes.coerceIn(0, 60) }

  suspend fun setAutoBackupEnabled(enabled: Boolean): AppResult<Unit> =
    updateSafely { prefs -> prefs[Keys.AUTO_BACKUP_ENABLED] = enabled }

  suspend fun setDailyUdhaarTarget(targetPaise: Long): AppResult<Unit> =
    updateSafely { prefs -> prefs[Keys.DAILY_UDHAAR_TARGET_PAISE] = targetPaise.coerceAtLeast(0L) }

  suspend fun setHighOutstandingThreshold(thresholdPaise: Long): AppResult<Unit> =
    updateSafely { prefs ->
      prefs[Keys.HIGH_OUTSTANDING_THRESHOLD_PAISE] = thresholdPaise.coerceAtLeast(1000L)
    }

  suspend fun setReminderSettings(
    scheduleDaysCsv: String,
    quietStartHour: Int,
    quietEndHour: Int,
    pauseAll: Boolean,
  ): AppResult<Unit> =
    updateSafely { prefs ->
      prefs[Keys.REMINDER_SCHEDULE_DAYS] = scheduleDaysCsv
      prefs[Keys.REMINDER_QUIET_START] = quietStartHour.coerceIn(0, 23)
      prefs[Keys.REMINDER_QUIET_END] = quietEndHour.coerceIn(0, 23)
      prefs[Keys.PAUSE_ALL_REMINDERS] = pauseAll
    }

  suspend fun setLastPrinter(address: String, name: String): AppResult<Unit> =
    updateSafely { prefs ->
      prefs[Keys.LAST_PRINTER_ADDRESS] = address
      prefs[Keys.LAST_PRINTER_NAME] = name
    }

  suspend fun getDatabaseFilePath(): String =
    context.getDatabasePath(AppConstants.DATABASE_NAME).absolutePath

  fun getDefaultBackupDirectory(): File = File(context.filesDir, "dkd_backups")

  fun getExportDirectory(): File = File(context.filesDir, "dkd_exports")

  fun getPdfDirectory(): File = File(context.filesDir, "dkd_pdfs")

  fun getImagesDirectory(): File = File(context.filesDir, "dkd_images")

  fun ensureLocalDirectories(): AppResult<File> {
    return try {
      listOf(
        getDefaultBackupDirectory(),
        getExportDirectory(),
        getPdfDirectory(),
        getImagesDirectory(),
      ).forEach { dir ->
        if (!dir.exists()) {
          dir.mkdirs()
        }
      }
      AppResult.Success(getDefaultBackupDirectory())
    } catch (t: Throwable) {
      AppLogger.e(TAG, "Failed to initialize local app directories", t)
      AppResult.Failure(AppError.StorageError(cause = t))
    }
  }

  private suspend fun updateSafely(
    transform: (androidx.datastore.preferences.core.MutablePreferences) -> Unit
  ): AppResult<Unit> {
    return try {
      dataStore.edit { prefs -> transform(prefs) }
      AppResult.Success(Unit)
    } catch (t: Throwable) {
      AppLogger.e(TAG, "Failed to update local preferences", t)
      AppResult.Failure(AppError.StorageError(cause = t))
    }
  }

  companion object {
    private const val TAG = "LocalPrefs"
  }
}
