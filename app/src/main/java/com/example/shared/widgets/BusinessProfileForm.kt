package com.example.shared.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors

data class BusinessFormState(
  val businessName: String = "",
  val ownerName: String = "",
  val phone: String = "",
  val address: String = "",
  val isGstRegistered: Boolean = false,
  val gstin: String = "",
  val email: String = "",
  val businessNameError: String? = null,
  val ownerNameError: String? = null,
  val phoneError: String? = null,
  val addressError: String? = null,
  val gstinError: String? = null,
  val emailError: String? = null,
  val generalError: String? = null,
  val isSaving: Boolean = false,
)

@Composable
fun BusinessProfileForm(
  state: BusinessFormState,
  submitLabel: String,
  onBusinessNameChange: (String) -> Unit,
  onOwnerNameChange: (String) -> Unit,
  onPhoneChange: (String) -> Unit,
  onAddressChange: (String) -> Unit,
  onGstRegisteredChange: (Boolean) -> Unit,
  onGstinChange: (String) -> Unit,
  onEmailChange: (String) -> Unit,
  onSubmit: () -> Unit,
  onSkipOptional: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalDkdSemanticColors.current

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceMd),
  ) {
    DkdSectionCard {
      Text(text = "Business Identity", style = MaterialTheme.typography.titleMedium)
      Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))

      DkdTextField(
        value = state.businessName,
        onValueChange = onBusinessNameChange,
        label = "Business Name *",
        placeholder = "e.g. Dhaked Traders",
        errorText = state.businessNameError,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        testTag = "input_business_name",
      )
      Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))

      DkdTextField(
        value = state.ownerName,
        onValueChange = onOwnerNameChange,
        label = "Owner Name *",
        placeholder = "e.g. Jagmohan Dhaked",
        errorText = state.ownerNameError,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        testTag = "input_owner_name",
      )
      Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))

      DkdTextField(
        value = state.phone,
        onValueChange = onPhoneChange,
        label = "Phone Number *",
        placeholder = "10-digit mobile number",
        errorText = state.phoneError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        testTag = "input_phone",
      )
      Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))

      DkdTextField(
        value = state.address,
        onValueChange = onAddressChange,
        label = "Business Address *",
        placeholder = "Shop No, Market, City, State, PIN",
        errorText = state.addressError,
        singleLine = false,
        minLines = 2,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        testTag = "input_address",
      )
    }

    DkdSectionCard {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = "GST Registration", style = MaterialTheme.typography.titleMedium)
          Text(
            text = "Enable if your business files GST returns",
            style = MaterialTheme.typography.bodySmall,
            color = semantic.secondaryText,
          )
        }
        Switch(
          checked = state.isGstRegistered,
          onCheckedChange = onGstRegisteredChange,
          colors =
            SwitchDefaults.colors(
              checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
              checkedTrackColor = MaterialTheme.colorScheme.primary,
            ),
          modifier = Modifier.testTag("switch_gst_registered"),
        )
      }

      if (state.isGstRegistered) {
        Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
        DkdTextField(
          value = state.gstin,
          onValueChange = { onGstinChange(it.uppercase()) },
          label = "GSTIN (Optional)",
          placeholder = "e.g. 27ABCDE1234F1Z5",
          supportingText = "Optional now — you can add or update GSTIN later",
          errorText = state.gstinError,
          keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
          testTag = "input_gstin",
        )
      }

      Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
      DkdTextField(
        value = state.email,
        onValueChange = onEmailChange,
        label = "Email Address (Optional)",
        placeholder = "billing@yourbusiness.in",
        supportingText = "Optional — printed on invoices if provided",
        errorText = state.emailError,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        testTag = "input_email",
      )
    }

    if (!state.generalError.isNullOrBlank()) {
      Text(
        text = state.generalError,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.testTag("business_form_error"),
      )
    }

    DkdPrimaryButton(
      text = if (state.isSaving) "Saving..." else submitLabel,
      onClick = onSubmit,
      enabled = !state.isSaving,
      testTag = "submit_business_profile_button",
    )

    if (onSkipOptional != null) {
      DkdOutlinedButton(
        text = "Clear Optional Fields & Save",
        onClick = onSkipOptional,
        enabled = !state.isSaving,
        testTag = "skip_optional_fields_button",
      )
    }
  }
}
