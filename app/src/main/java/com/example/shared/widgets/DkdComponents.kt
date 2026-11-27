package com.example.shared.widgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DkdTopBar(
  title: String,
  subtitle: String? = null,
  onNavigateBack: (() -> Unit)? = null,
  actions: @Composable () -> Unit = {},
) {
  Column {
    TopAppBar(
      title = {
        Column {
          Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!subtitle.isNullOrBlank()) {
            Text(
              text = subtitle,
              style = MaterialTheme.typography.bodySmall,
              color = LocalDkdSemanticColors.current.secondaryText,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      },
      navigationIcon = {
        if (onNavigateBack != null) {
          IconButton(
            onClick = onNavigateBack,
            modifier = Modifier.minimumInteractiveComponentSize().testTag("top_bar_back_button"),
          ) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.ArrowBack,
              contentDescription = "Navigate back",
            )
          }
        }
      },
      actions = { actions() },
      colors =
        TopAppBarDefaults.topAppBarColors(
          containerColor = MaterialTheme.colorScheme.surface,
          titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
    HorizontalDivider(
      thickness = AppDimensions.CardStrokeWidth,
      color = LocalDkdSemanticColors.current.cardBorder,
    )
  }
}

@Composable
fun DkdSectionCard(
  modifier: Modifier = Modifier,
  containerColor: Color = MaterialTheme.colorScheme.surface,
  contentPadding: PaddingValues = PaddingValues(AppDimensions.SpaceMd),
  content: @Composable ColumnScope.() -> Unit,
) {
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = MaterialTheme.shapes.medium,
    color = containerColor,
    border = BorderStroke(AppDimensions.CardStrokeWidth, LocalDkdSemanticColors.current.cardBorder),
  ) {
    Column(modifier = Modifier.padding(contentPadding), content = content)
  }
}

@Composable
fun DkdPrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  testTag: String? = null,
) {
  Button(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(AppDimensions.ButtonCornerRadius),
    colors =
      ButtonDefaults.buttonColors(
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
      ),
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(min = AppDimensions.ButtonHeight)
        .minimumInteractiveComponentSize()
        .let { if (testTag != null) it.testTag(testTag) else it },
  ) {
    Text(text = text, style = MaterialTheme.typography.labelLarge)
  }
}

@Composable
fun DkdOutlinedButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  testTag: String? = null,
) {
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(AppDimensions.ButtonCornerRadius),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(min = AppDimensions.MinTouchTarget)
        .minimumInteractiveComponentSize()
        .let { if (testTag != null) it.testTag(testTag) else it },
  ) {
    Text(text = text, style = MaterialTheme.typography.labelLarge)
  }
}

@Composable
fun DkdTextField(
  value: String,
  onValueChange: (String) -> Unit,
  label: String,
  modifier: Modifier = Modifier,
  placeholder: String = "",
  errorText: String? = null,
  supportingText: String? = null,
  singleLine: Boolean = true,
  minLines: Int = 1,
  keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
  testTag: String? = null,
) {
  Column(modifier = modifier.fillMaxWidth()) {
    OutlinedTextField(
      value = value,
      onValueChange = onValueChange,
      label = { Text(label) },
      placeholder =
        if (placeholder.isNotEmpty()) {
          { Text(placeholder) }
        } else {
          null
        },
      isError = errorText != null,
      singleLine = singleLine,
      minLines = minLines,
      keyboardOptions = keyboardOptions,
      shape = RoundedCornerShape(AppDimensions.InputCornerRadius),
      colors =
        OutlinedTextFieldDefaults.colors(
          focusedBorderColor = MaterialTheme.colorScheme.primary,
          unfocusedBorderColor = LocalDkdSemanticColors.current.cardBorder,
          focusedLabelColor = MaterialTheme.colorScheme.primary,
        ),
      modifier =
        Modifier.fillMaxWidth().let { if (testTag != null) it.testTag(testTag) else it },
    )
    val message = errorText ?: supportingText
    if (!message.isNullOrBlank()) {
      Spacer(modifier = Modifier.height(AppDimensions.SpaceXxs))
      Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color =
          if (errorText != null) MaterialTheme.colorScheme.error
          else LocalDkdSemanticColors.current.secondaryText,
        modifier = Modifier.padding(horizontal = AppDimensions.SpaceXxs),
      )
    }
  }
}

@Composable
fun DkdStatusBadge(
  text: String,
  icon: ImageVector? = null,
  containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
  contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(AppDimensions.BadgeCornerRadius),
    color = containerColor,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (icon != null) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = contentColor,
          modifier = Modifier.size(14.dp),
        )
      }
      Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = contentColor,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}

@Composable
fun ModulePlaceholderContent(
  moduleTitle: String,
  moduleSubtitle: String,
  stageLabel: String,
  icon: ImageVector,
  plannedCapabilities: List<String>,
  provisionedSchemaTables: List<String>,
  modifier: Modifier = Modifier,
) {
  val semantic = LocalDkdSemanticColors.current
  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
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
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
        ) {
          Box(
            modifier =
              Modifier.size(48.dp)
                .background(
                  color = MaterialTheme.colorScheme.primaryContainer,
                  shape = RoundedCornerShape(12.dp),
                ),
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = icon,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(26.dp),
            )
          }
          Column(modifier = Modifier.weight(1f)) {
            Text(text = moduleTitle, style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
              text = moduleSubtitle,
              style = MaterialTheme.typography.bodyMedium,
              color = semantic.secondaryText,
            )
          }
        }
        Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))
        Row(horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs)) {
          DkdStatusBadge(
            text = stageLabel,
            icon = Icons.Outlined.Schedule,
            containerColor = semantic.warningContainer,
            contentColor = MaterialTheme.colorScheme.onSurface,
          )
          DkdStatusBadge(
            text = "Offline Ready",
            icon = Icons.Outlined.Lock,
            containerColor = semantic.successContainer,
            contentColor = semantic.success,
          )
        }
      }

      DkdSectionCard {
        Text(
          text = "Planned in Upcoming Stages",
          style = MaterialTheme.typography.titleMedium,
        )
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        plannedCapabilities.forEach { capability ->
          Row(
            modifier = Modifier.padding(vertical = 5.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceXs),
          ) {
            Icon(
              imageVector = Icons.Outlined.CheckCircle,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(18.dp).padding(top = 2.dp),
            )
            Text(
              text = capability,
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
        }
      }

      DkdSectionCard(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)) {
        Text(
          text = "SQLite Schema Prepared (Stage 1)",
          style = MaterialTheme.typography.titleSmall,
        )
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        Text(
          text =
            "The following local SQLite tables are already versioned and indexed for this module:",
          style = MaterialTheme.typography.bodySmall,
          color = semantic.secondaryText,
        )
        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))
        Text(
          text = provisionedSchemaTables.joinToString("  •  "),
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }
  }
}
