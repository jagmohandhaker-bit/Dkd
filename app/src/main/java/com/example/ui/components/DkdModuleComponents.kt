package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.utils.DateTimeHelper
import com.example.domain.models.DateRangePreset
import com.example.domain.models.PaymentMethodType
import com.example.shared.widgets.DkdOutlinedButton
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdTextField
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors
import com.example.ui.theme.MonoFontFamily
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun KpiStatCard(
  title: String,
  value: String,
  icon: ImageVector,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  containerColor: Color = MaterialTheme.colorScheme.surface,
  testTag: String? = null,
  onClick: (() -> Unit)? = null,
) {
  val semantic = LocalDkdSemanticColors.current
  val cardModifier =
    modifier.let { if (testTag != null) it.testTag(testTag) else it }
  val content: @Composable () -> Unit = {
    Column(modifier = Modifier.padding(AppDimensions.SpaceSm)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.labelMedium,
          color = semantic.secondaryText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = accentColor,
          modifier = Modifier.size(18.dp),
        )
      }
      Spacer(modifier = Modifier.height(6.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleLarge.copy(fontFamily = MonoFontFamily),
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (!subtitle.isNullOrBlank()) {
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = semantic.secondaryText,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }

  if (onClick != null) {
    Surface(
      onClick = onClick,
      modifier = cardModifier.fillMaxWidth().minimumInteractiveComponentSize(),
      shape = MaterialTheme.shapes.medium,
      color = containerColor,
      border = BorderStroke(AppDimensions.CardStrokeWidth, semantic.cardBorder),
    ) {
      content()
    }
  } else {
    Surface(
      modifier = cardModifier.fillMaxWidth(),
      shape = MaterialTheme.shapes.medium,
      color = containerColor,
      border = BorderStroke(AppDimensions.CardStrokeWidth, semantic.cardBorder),
    ) {
      content()
    }
  }
}

@Composable
fun DkdSearchBar(
  query: String,
  onQueryChange: (String) -> Unit,
  placeholder: String,
  modifier: Modifier = Modifier,
  testTag: String = "search_input",
  trailingAction: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
  ) {
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChange,
      placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
      leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Search") },
      trailingIcon = {
        if (query.isNotEmpty()) {
          IconButton(
            onClick = { onQueryChange("") },
            modifier = Modifier.minimumInteractiveComponentSize(),
          ) {
            Icon(Icons.Outlined.Clear, contentDescription = "Clear search")
          }
        }
      },
      singleLine = true,
      shape = RoundedCornerShape(AppDimensions.InputCornerRadius),
      modifier = Modifier.weight(1f).testTag(testTag),
    )
    if (trailingAction != null) {
      trailingAction()
    }
  }
}

@Composable
fun DateRangePresetBar(
  selectedPreset: DateRangePreset,
  customStartMillis: Long,
  customEndMillis: Long,
  onSelectPreset: (DateRangePreset) -> Unit,
  onCustomRangeApplied: (Long, Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var showCustomDialog by remember { mutableStateOf(false) }

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
    ) {
      DateRangePreset.entries.forEach { preset ->
        val selected = selectedPreset == preset
        FilterChip(
          selected = selected,
          onClick = {
            if (preset == DateRangePreset.CUSTOM) {
              showCustomDialog = true
            } else {
              onSelectPreset(preset)
            }
          },
          label = { Text(preset.label) },
          colors =
            FilterChipDefaults.filterChipColors(
              selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
              selectedLabelColor = MaterialTheme.colorScheme.primary,
            ),
          modifier = Modifier.minimumInteractiveComponentSize().testTag("date_preset_${preset.name.lowercase()}"),
        )
      }
    }
    if (selectedPreset == DateRangePreset.CUSTOM) {
      Text(
        text = "Custom: ${DateTimeHelper.formatDateIst(customStartMillis)} – ${DateTimeHelper.formatDateIst(customEndMillis)}",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
      )
    }
  }

  if (showCustomDialog) {
    val sdf = remember {
      SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = DateTimeHelper.istTimeZone }
    }
    var fromStr by remember { mutableStateOf(sdf.format(customStartMillis)) }
    var toStr by remember { mutableStateOf(sdf.format(customEndMillis)) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
      onDismissRequest = { showCustomDialog = false },
      title = { Text("Custom Date Range (IST)") },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm)) {
          DkdTextField(
            value = fromStr,
            onValueChange = { fromStr = it; errorMsg = null },
            label = "From Date (YYYY-MM-DD)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            testTag = "custom_date_from_input",
          )
          DkdTextField(
            value = toStr,
            onValueChange = { toStr = it; errorMsg = null },
            label = "To Date (YYYY-MM-DD)",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
            errorText = errorMsg,
            testTag = "custom_date_to_input",
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val s = runCatching { sdf.parse(fromStr.trim())?.time }.getOrNull()
            val e = runCatching { sdf.parse(toStr.trim())?.time }.getOrNull()
            if (s == null || e == null || e < s) {
              errorMsg = "Enter valid YYYY-MM-DD dates with To >= From"
            } else {
              onCustomRangeApplied(DateTimeHelper.startOfDayIst(s), DateTimeHelper.endOfDayIst(e))
              showCustomDialog = false
            }
          },
          modifier = Modifier.testTag("apply_custom_date_btn"),
        ) {
          Text("Apply")
        }
      },
      dismissButton = {
        TextButton(onClick = { showCustomDialog = false }) { Text("Cancel") }
      },
    )
  }
}

@Composable
fun PaymentMethodChipRow(
  selected: PaymentMethodType,
  onSelect: (PaymentMethodType) -> Unit,
  includeCredit: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val methods =
    remember(includeCredit) {
      if (includeCredit) PaymentMethodType.entries
      else PaymentMethodType.entries.filter { it != PaymentMethodType.CREDIT }
    }
  Row(
    modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
  ) {
    methods.forEach { method ->
      FilterChip(
        selected = selected == method,
        onClick = { onSelect(method) },
        label = { Text(method.displayName) },
        colors =
          FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.primary,
          ),
        modifier = Modifier.minimumInteractiveComponentSize().testTag("pay_method_${method.code.lowercase()}"),
      )
    }
  }
}

@Composable
fun EmptyStatePanel(
  icon: ImageVector,
  title: String,
  message: String,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalDkdSemanticColors.current
  DkdSectionCard(modifier = modifier, contentPadding = PaddingValues(AppDimensions.SpaceLg)) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
    ) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(40.dp),
      )
      Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = semantic.secondaryText,
      )
      if (!actionLabel.isNullOrBlank() && onAction != null) {
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        Box(modifier = Modifier.fillMaxWidth(0.7f)) {
          DkdPrimaryButton(text = actionLabel, onClick = onAction, testTag = "empty_state_action_btn")
        }
      }
    }
  }
}

@Composable
fun ConfirmationDialog(
  title: String,
  message: String,
  confirmLabel: String = "Confirm",
  dismissLabel: String = "Cancel",
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(message) },
    confirmButton = {
      TextButton(onClick = onConfirm, modifier = Modifier.testTag("confirm_dialog_yes_btn")) {
        Text(confirmLabel)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss, modifier = Modifier.testTag("confirm_dialog_no_btn")) {
        Text(dismissLabel)
      }
    },
  )
}

@Composable
fun ReasonPromptDialog(
  title: String,
  label: String,
  initialValue: String = "",
  confirmLabel: String = "Submit",
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var reason by remember { mutableStateOf(initialValue) }
  var error by remember { mutableStateOf<String?>(null) }

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = {
      DkdTextField(
        value = reason,
        onValueChange = { reason = it; error = null },
        label = label,
        errorText = error,
        testTag = "reason_dialog_input",
      )
    },
    confirmButton = {
      TextButton(
        onClick = {
          if (reason.isBlank()) error = "Please enter a reason"
          else onConfirm(reason.trim())
        },
        modifier = Modifier.testTag("reason_dialog_submit_btn"),
      ) {
        Text(confirmLabel)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text("Cancel") }
    },
  )
}
