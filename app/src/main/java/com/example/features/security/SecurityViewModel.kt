package com.example.features.security

import android.content.Context
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppResult
import com.example.core.security.AppSecurityManager
import com.example.core.storage.AppPreferencesState
import com.example.core.storage.LocalPreferencesDataSource
import com.example.domain.repositories.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SecurityUiState(
  val prefs: AppPreferencesState = AppPreferencesState(),
  val isLocked: Boolean = false,
  val hideProfitOnHome: Boolean = false,
  val pinInput: String = "",
  val errorMessage: String? = null,
  val statusMessage: String? = null,
  val generatedRecoveryKey: String? = null,
  val isBusy: Boolean = false,
  val canUseBiometrics: Boolean = false,
)

class SecurityViewModel(
  private val appContext: Context,
  private val localPreferences: LocalPreferencesDataSource,
  private val securityManager: AppSecurityManager,
  private val settingsRepository: SettingsRepository,
) : ViewModel() {

  private val _uiState = MutableStateFlow(SecurityUiState())
  val uiState: StateFlow<SecurityUiState> = _uiState.asStateFlow()

  private var lastBackgroundedAtMillis: Long = 0L
  private var initialLockEvaluated: Boolean = false

  init {
    _uiState.update { it.copy(canUseBiometrics = securityManager.canUseBiometrics(appContext)) }
    viewModelScope.launch {
      localPreferences.preferencesFlow.collectLatest { prefs ->
        _uiState.update { state ->
          val shouldLockInitial =
            if (!initialLockEvaluated) {
              initialLockEvaluated = true
              prefs.pinLockEnabled && prefs.isPinConfigured
            } else {
              state.isLocked && prefs.pinLockEnabled
            }
          state.copy(prefs = prefs, isLocked = shouldLockInitial)
        }
      }
    }
    refreshAppSettings()
  }

  fun refreshAppSettings() {
    viewModelScope.launch {
      val hideRes = settingsRepository.getAppSetting("sec.mask_profit_on_home")
      val hideProfit = (hideRes as? AppResult.Success)?.data == "true"
      _uiState.update { it.copy(hideProfitOnHome = hideProfit) }
    }
  }

  fun onAppBackgrounded() {
    lastBackgroundedAtMillis = System.currentTimeMillis()
  }

  fun onAppForegrounded() {
    val prefs = _uiState.value.prefs
    if (!prefs.pinLockEnabled || !prefs.isPinConfigured || !prefs.lockOnResumeEnabled) return
    if (lastBackgroundedAtMillis <= 0L) return
    val elapsedMs = System.currentTimeMillis() - lastBackgroundedAtMillis
    val timeoutMs = prefs.autoLockTimeoutMinutes.coerceAtLeast(0) * 60_000L
    if (elapsedMs >= timeoutMs) {
      _uiState.update { it.copy(isLocked = true, pinInput = "", errorMessage = null) }
    }
  }

  fun appendDigit(digit: String) {
    if (_uiState.value.pinInput.length >= 6) return
    val updated = _uiState.value.pinInput + digit
    _uiState.update { it.copy(pinInput = updated, errorMessage = null) }
  }

  fun backspace() {
    _uiState.update {
      it.copy(pinInput = it.pinInput.dropLast(1), errorMessage = null)
    }
  }

  fun submitUnlockPin() {
    val pin = _uiState.value.pinInput
    if (pin.length < 4) {
      _uiState.update { it.copy(errorMessage = "Enter your 4 to 6 digit PIN") }
      return
    }
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null) }
      val ok = securityManager.verifyPin(pin)
      if (ok) {
        _uiState.update { it.copy(isBusy = false, isLocked = false, pinInput = "", errorMessage = null) }
      } else {
        _uiState.update { it.copy(isBusy = false, pinInput = "", errorMessage = "Incorrect PIN. Try again.") }
      }
    }
  }

  fun triggerBiometricUnlock(activity: FragmentActivity) {
    securityManager.showBiometricPrompt(
      activity = activity,
      onSuccess = {
        _uiState.update { it.copy(isLocked = false, pinInput = "", errorMessage = null) }
      },
      onError = { msg ->
        _uiState.update { it.copy(errorMessage = msg) }
      },
    )
  }

  fun configureNewPin(pin: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
      when (val res = securityManager.configureNewPin(pin)) {
        is AppResult.Success -> {
          settingsRepository.setAppSetting("sec.pin_lock_enabled", "true")
          _uiState.update {
            it.copy(
              isBusy = false,
              generatedRecoveryKey = res.data,
              statusMessage = "PIN lock enabled. Save your recovery key safely!",
            )
          }
        }
        is AppResult.Failure ->
          _uiState.update { it.copy(isBusy = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun changePin(currentPin: String, newPin: String) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
      when (val res = securityManager.changePin(currentPin, newPin)) {
        is AppResult.Success ->
          _uiState.update { it.copy(isBusy = false, statusMessage = "PIN updated successfully") }
        is AppResult.Failure ->
          _uiState.update { it.copy(isBusy = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun resetPinWithRecoveryKey(recoveryKey: String, newPin: String, onDone: () -> Unit = {}) {
    viewModelScope.launch {
      _uiState.update { it.copy(isBusy = true, errorMessage = null, statusMessage = null) }
      when (val res = securityManager.resetPinWithRecoveryKey(recoveryKey, newPin)) {
        is AppResult.Success -> {
          _uiState.update {
            it.copy(
              isBusy = false,
              isLocked = false,
              pinInput = "",
              statusMessage = "PIN reset and unlocked",
            )
          }
          onDone()
        }
        is AppResult.Failure ->
          _uiState.update { it.copy(isBusy = false, errorMessage = res.error.userMessage) }
      }
    }
  }

  fun setPinLockEnabled(enabled: Boolean) {
    viewModelScope.launch {
      when (val res = securityManager.setPinEnabled(enabled)) {
        is AppResult.Success -> {
          settingsRepository.setAppSetting("sec.pin_lock_enabled", enabled.toString())
          _uiState.update {
            it.copy(statusMessage = if (enabled) "PIN lock enabled" else "PIN lock disabled", errorMessage = null)
          }
        }
        is AppResult.Failure ->
          _uiState.update { it.copy(errorMessage = res.error.userMessage) }
      }
    }
  }

  fun setBiometricEnabled(enabled: Boolean) {
    viewModelScope.launch {
      localPreferences.setBiometricEnabled(enabled)
      settingsRepository.setAppSetting("sec.biometric_unlock", enabled.toString())
    }
  }

  fun setLockOnResume(enabled: Boolean) {
    viewModelScope.launch {
      localPreferences.setLockOnResumeEnabled(enabled)
      settingsRepository.setAppSetting("sec.lock_on_resume", enabled.toString())
    }
  }

  fun setAutoLockMinutes(minutes: Int) {
    viewModelScope.launch {
      localPreferences.setAutoLockTimeoutMinutes(minutes)
      settingsRepository.setAppSetting("sec.auto_lock_minutes", minutes.toString())
    }
  }

  fun setHideProfitOnHome(hide: Boolean) {
    viewModelScope.launch {
      settingsRepository.setAppSetting("sec.mask_profit_on_home", hide.toString())
      _uiState.update { it.copy(hideProfitOnHome = hide) }
    }
  }

  fun dismissRecoveryKey() {
    _uiState.update { it.copy(generatedRecoveryKey = null) }
  }

  fun clearMessages() {
    _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
  }

  class Factory(
    private val appContext: Context,
    private val localPreferences: LocalPreferencesDataSource,
    private val securityManager: AppSecurityManager,
    private val settingsRepository: SettingsRepository,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return SecurityViewModel(appContext, localPreferences, securityManager, settingsRepository) as T
    }
  }
}
