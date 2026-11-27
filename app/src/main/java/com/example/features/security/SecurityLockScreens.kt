package com.example.features.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Backspace
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.core.constants.AppConstants
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.shared.widgets.DkdTextField
import com.example.shared.widgets.DkdTopBar
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun SecurityLockGate(
  container: AppContainer,
  content: @Composable () -> Unit,
) {
  val viewModel: SecurityViewModel =
    viewModel(
      factory =
        SecurityViewModel.Factory(
          appContext = container.appContext,
          localPreferences = container.localPreferences,
          securityManager = container.appSecurityManager,
          settingsRepository = container.settingsRepository,
        )
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      when (event) {
        Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
        Lifecycle.Event.ON_START -> viewModel.onAppForegrounded()
        else -> Unit
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  Box(modifier = Modifier.fillMaxSize()) {
    content()
    if (uiState.isLocked) {
      PinLockOverlay(uiState = uiState, viewModel = viewModel)
    }
  }
}

@Composable
private fun PinLockOverlay(
  uiState: SecurityUiState,
  viewModel: SecurityViewModel,
) {
  val context = LocalContext.current
  val semantic = LocalDkdSemanticColors.current
  var showRecoveryDialog by remember { mutableStateOf(false) }

  Surface(
    modifier = Modifier.fillMaxSize().testTag("pin_lock_overlay"),
    color = MaterialTheme.colorScheme.background,
  ) {
    Column(
      modifier =
        Modifier.fillMaxSize()
          .statusBarsPadding()
          .padding(AppDimensions.SpaceLg),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Box(
        modifier =
          Modifier.size(64.dp)
            .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.Outlined.Lock,
          contentDescription = "Locked",
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(32.dp),
        )
      }
      Spacer(modifier = Modifier.height(AppDimensions.SpaceMd))
      Text(AppConstants.APP_NAME, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
      Text(
        text = "Enter your PIN to access billing & ledgers",
        style = MaterialTheme.typography.bodySmall,
        color = semantic.secondaryText,
      )
      Spacer(modifier = Modifier.height(AppDimensions.SpaceLg))

      // PIN Dots
      Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        for (i in 0 until 6) {
          val filled = i < uiState.pinInput.length
          Surface(
            modifier = Modifier.size(16.dp),
            shape = CircleShape,
            color = if (filled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
          ) {}
        }
      }

      if (!uiState.errorMessage.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
        Text(
          text = uiState.errorMessage,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.error,
        )
      }

      Spacer(modifier = Modifier.height(AppDimensions.SpaceLg))

      // Keypad
      val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
      Column(
        modifier = Modifier.widthIn(max = 280.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        rows.forEach { rowDigits ->
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            rowDigits.forEach { digit ->
              KeypadButton(
                label = digit,
                onClick = { viewModel.appendDigit(digit) },
                modifier = Modifier.weight(1f).testTag("pin_key_$digit"),
              )
            }
          }
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (uiState.prefs.biometricEnabled && uiState.canUseBiometrics && context is FragmentActivity) {
            IconButton(
              onClick = { viewModel.triggerBiometricUnlock(context) },
              modifier = Modifier.weight(1f).height(56.dp).testTag("pin_biometric_btn"),
            ) {
              Icon(Icons.Outlined.Fingerprint, contentDescription = "Biometric unlock", tint = MaterialTheme.colorScheme.primary)
            }
          } else {
            Spacer(modifier = Modifier.weight(1f))
          }
          KeypadButton(
            label = "0",
            onClick = { viewModel.appendDigit("0") },
            modifier = Modifier.weight(1f).testTag("pin_key_0"),
          )
          IconButton(
            onClick = { viewModel.backspace() },
            modifier = Modifier.weight(1f).height(56.dp).testTag("pin_backspace_btn"),
          ) {
            Icon(Icons.AutoMirrored.Outlined.Backspace, contentDescription = "Backspace")
          }
        }
      }

      Spacer(modifier = Modifier.height(AppDimensions.SpaceMd))
      Box(modifier = Modifier.widthIn(max = 280.dp)) {
        DkdPrimaryButton(
          text = "Unlock",
          onClick = { viewModel.submitUnlockPin() },
          enabled = uiState.pinInput.length >= 4 && !uiState.isBusy,
          testTag = "pin_unlock_submit_btn",
        )
      }
      Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
      TextButton(
        onClick = { showRecoveryDialog = true },
        modifier = Modifier.testTag("forgot_pin_recovery_btn"),
      ) {
        Text("Forgot PIN? Use Recovery Key")
      }
    }
  }

  if (showRecoveryDialog) {
    var recoveryKey by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showRecoveryDialog = false },
      title = { Text("Reset PIN with Recovery Key") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm)) {
          DkdTextField(
            value = recoveryKey,
            onValueChange = { recoveryKey = it },
            label = "12-Character Recovery Key",
            placeholder = "XXXX-XXXX-XXXX",
            testTag = "recovery_key_input",
          )
          DkdTextField(
            value = newPin,
            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) newPin = it },
            label = "New 4-6 Digit PIN",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            testTag = "recovery_new_pin_input",
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.resetPinWithRecoveryKey(recoveryKey, newPin) {
              showRecoveryDialog = false
            }
          },
          modifier = Modifier.testTag("recovery_reset_submit_btn"),
        ) {
          Text("Reset & Unlock")
        }
      },
      dismissButton = {
        TextButton(onClick = { showRecoveryDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
private fun KeypadButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    onClick = onClick,
    modifier = modifier.height(56.dp).minimumInteractiveComponentSize(),
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surface,
    border = BorderStroke(1.dp, LocalDkdSemanticColors.current.cardBorder),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Text(
        text = label,
        style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
        fontWeight = FontWeight.Bold,
      )
    }
  }
}

@Composable
fun SecuritySettingsScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  val viewModel: SecurityViewModel =
    viewModel(
      factory =
        SecurityViewModel.Factory(
          appContext = container.appContext,
          localPreferences = container.localPreferences,
          securityManager = container.appSecurityManager,
          settingsRepository = container.settingsRepository,
        )
    )
  val uiState by viewModel.uiState.collectAsStateWithLifecycle()
  val semantic = LocalDkdSemanticColors.current

  var showSetupPinDialog by remember { mutableStateOf(false) }
  var showChangePinDialog by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxSize().testTag("security_settings_screen")) {
    DkdTopBar(
      title = "Security & App Lock",
      subtitle = "PIN, Biometrics & Privacy",
      onNavigateBack = onNavigateBack,
    )

    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Column(
        modifier =
          Modifier.widthIn(max = AppDimensions.MaxContentWidth)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
        verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
      ) {
        if (!uiState.errorMessage.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.errorMessage!!,
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.error,
          )
        }
        if (!uiState.statusMessage.isNullOrBlank()) {
          DkdStatusBadge(
            text = uiState.statusMessage!!,
            containerColor = semantic.successContainer,
            contentColor = semantic.success,
          )
        }

        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("App PIN Lock", style = MaterialTheme.typography.titleMedium)
              Text(
                text =
                  if (uiState.prefs.isPinConfigured) "PIN configured with PBKDF2-SHA256 & Recovery Key"
                  else "Protect billing, Udhaar & financial reports with a 4-6 digit PIN",
                style = MaterialTheme.typography.bodySmall,
                color = semantic.secondaryText,
              )
            }
            Switch(
              checked = uiState.prefs.pinLockEnabled,
              onCheckedChange = { enabled ->
                if (enabled && !uiState.prefs.isPinConfigured) {
                  showSetupPinDialog = true
                } else {
                  viewModel.setPinLockEnabled(enabled)
                }
              },
              modifier = Modifier.testTag("switch_pin_lock"),
            )
          }
          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
            if (!uiState.prefs.isPinConfigured) {
              DkdPrimaryButton(
                text = "Set Up PIN",
                onClick = { showSetupPinDialog = true },
                testTag = "setup_pin_btn",
                modifier = Modifier.weight(1f),
              )
            } else {
              DkdOutlinedButton(
                text = "Change PIN",
                onClick = { showChangePinDialog = true },
                testTag = "change_pin_btn",
                modifier = Modifier.weight(1f),
              )
              DkdOutlinedButton(
                text = "Reset PIN & Key",
                onClick = { showSetupPinDialog = true },
                testTag = "reconfigure_pin_btn",
                modifier = Modifier.weight(1f),
              )
            }
          }
        }

        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Outlined.Fingerprint, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Column {
                Text("Biometric Unlock", style = MaterialTheme.typography.titleMedium)
                Text(
                  text = if (uiState.canUseBiometrics) "Use fingerprint or face credential" else "No biometric hardware enrolled on device",
                  style = MaterialTheme.typography.bodySmall,
                  color = semantic.secondaryText,
                )
              }
            }
            Switch(
              checked = uiState.prefs.biometricEnabled,
              enabled = uiState.canUseBiometrics && uiState.prefs.isPinConfigured,
              onCheckedChange = { viewModel.setBiometricEnabled(it) },
              modifier = Modifier.testTag("switch_biometric"),
            )
          }

          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text("Lock When Returning From Background", style = MaterialTheme.typography.titleSmall)
              Text("Re-verify PIN after background timeout", style = MaterialTheme.typography.bodySmall, color = semantic.secondaryText)
            }
            Switch(
              checked = uiState.prefs.lockOnResumeEnabled,
              enabled = uiState.prefs.pinLockEnabled,
              onCheckedChange = { viewModel.setLockOnResume(it) },
              modifier = Modifier.testTag("switch_lock_on_resume"),
            )
          }

          Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
          Text("Auto-Lock Timeout", style = MaterialTheme.typography.labelLarge)
          Row(
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            listOf(0, 1, 5, 15).forEach { mins ->
              FilterChip(
                selected = uiState.prefs.autoLockTimeoutMinutes == mins,
                onClick = { viewModel.setAutoLockMinutes(mins) },
                label = { Text(if (mins == 0) "Instant" else "${mins}m") },
                modifier = Modifier.minimumInteractiveComponentSize().testTag("timeout_${mins}m"),
              )
            }
          }
        }

        DkdSectionCard {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Outlined.VisibilityOff, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
              Column {
                Text("Mask Profit on Dashboard", style = MaterialTheme.typography.titleMedium)
                Text(
                  "Hide Today's Profit figure on Home screen for shop counter privacy",
                  style = MaterialTheme.typography.bodySmall,
                  color = semantic.secondaryText,
                )
              }
            }
            Switch(
              checked = uiState.hideProfitOnHome,
              onCheckedChange = { viewModel.setHideProfitOnHome(it) },
              modifier = Modifier.testTag("switch_mask_profit"),
            )
          }
        }
      }
    }
  }

  if (showSetupPinDialog) {
    var pin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    AlertDialog(
      onDismissRequest = { showSetupPinDialog = false },
      title = { Text("Configure App PIN") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm)) {
          DkdTextField(
            value = pin,
            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) { pin = it; err = null } },
            label = "Enter 4-6 Digit PIN",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            testTag = "setup_pin_input",
          )
          DkdTextField(
            value = confirmPin,
            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) { confirmPin = it; err = null } },
            label = "Confirm PIN",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            errorText = err,
            testTag = "setup_pin_confirm_input",
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            if (pin.length !in 4..6) err = "PIN must be 4 to 6 digits"
            else if (pin != confirmPin) err = "PINs do not match"
            else {
              viewModel.configureNewPin(pin)
              showSetupPinDialog = false
            }
          },
          modifier = Modifier.testTag("setup_pin_save_btn"),
        ) {
          Text("Save PIN")
        }
      },
      dismissButton = { TextButton(onClick = { showSetupPinDialog = false }) { Text("Cancel") } },
    )
  }

  if (showChangePinDialog) {
    var oldPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    AlertDialog(
      onDismissRequest = { showChangePinDialog = false },
      title = { Text("Change PIN") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm)) {
          DkdTextField(
            value = oldPin,
            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) oldPin = it },
            label = "Current PIN",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            testTag = "change_old_pin_input",
          )
          DkdTextField(
            value = newPin,
            onValueChange = { if (it.length <= 6 && it.all { c -> c.isDigit() }) newPin = it },
            label = "New 4-6 Digit PIN",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            testTag = "change_new_pin_input",
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            viewModel.changePin(oldPin, newPin)
            showChangePinDialog = false
          },
          modifier = Modifier.testTag("change_pin_save_btn"),
        ) {
          Text("Update")
        }
      },
      dismissButton = { TextButton(onClick = { showChangePinDialog = false }) { Text("Cancel") } },
    )
  }

  uiState.generatedRecoveryKey?.let { recKey ->
    AlertDialog(
      onDismissRequest = { viewModel.dismissRecoveryKey() },
      icon = { Icon(Icons.Outlined.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
      title = { Text("Save Your Recovery Key") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          Text("Write this down securely offline. You will need it if you ever forget your PIN:")
          Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = recKey,
              style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
              fontWeight = FontWeight.Bold,
              color = MaterialTheme.colorScheme.primary,
              modifier = Modifier.padding(12.dp).testTag("generated_recovery_key_text"),
            )
          }
        }
      },
      confirmButton = {
        TextButton(
          onClick = { viewModel.dismissRecoveryKey() },
          modifier = Modifier.testTag("dismiss_recovery_key_btn"),
        ) {
          Text("I Saved It")
        }
      },
    )
  }
}
