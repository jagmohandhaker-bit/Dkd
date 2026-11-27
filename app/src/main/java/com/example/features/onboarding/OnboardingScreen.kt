package com.example.features.onboarding

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.constants.AppConstants
import com.example.shared.widgets.DkdPrimaryButton
import com.example.shared.widgets.DkdSectionCard
import com.example.shared.widgets.DkdStatusBadge
import com.example.ui.theme.AppDimensions
import com.example.ui.theme.LocalDkdSemanticColors

@Composable
fun OnboardingScreen(
  onContinueToBusinessSetup: () -> Unit,
) {
  val semantic = LocalDkdSemanticColors.current

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .safeDrawingPadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    Column(
      modifier =
        Modifier.widthIn(max = AppDimensions.MaxContentWidth)
          .fillMaxSize()
          .verticalScroll(rememberScrollState())
          .padding(AppDimensions.SpaceLg)
          .testTag("onboarding_screen"),
      verticalArrangement = Arrangement.SpaceBetween,
    ) {
      Column {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
        ) {
          Image(
            painter = painterResource(id = R.drawable.dkd_icon_clean),
            contentDescription = AppConstants.APP_NAME,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)),
          )
          Column {
            Text(text = AppConstants.APP_NAME, style = MaterialTheme.typography.titleLarge)
            Text(
              text = AppConstants.APP_TAGLINE,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.primary,
            )
          }
        }

        Spacer(modifier = Modifier.height(AppDimensions.SpaceLg))

        DkdStatusBadge(
          text = "100% Offline • Single Business",
          icon = Icons.Outlined.Lock,
          containerColor = semantic.successContainer,
          contentColor = semantic.success,
        )

        Spacer(modifier = Modifier.height(AppDimensions.SpaceMd))

        Text(
          text = "Built for Indian Business Accounting",
          style = MaterialTheme.typography.headlineMedium,
        )

        Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))

        Text(
          text =
            "Set up your local business profile once. All ledgers, inventory, and invoices remain strictly on your device with zero internet dependency.",
          style = MaterialTheme.typography.bodyLarge,
          color = semantic.secondaryText,
        )

        Spacer(modifier = Modifier.height(AppDimensions.SpaceLg))

        OnboardingFeatureItem(
          icon = Icons.Outlined.Lock,
          title = "Private & Fully Offline",
          description =
            "No cloud accounts, no mandatory sign-in, and no network permissions. Your business data never leaves your phone.",
        )

        Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))

        OnboardingFeatureItem(
          icon = Icons.Outlined.AccountBalanceWallet,
          title = "Exact INR (₹) Paise Precision",
          description =
            "Financial columns are stored in integer paise and formatted for Indian currency and Asia/Kolkata (IST) time.",
        )

        Spacer(modifier = Modifier.height(AppDimensions.SpaceSm))

        OnboardingFeatureItem(
          icon = Icons.AutoMirrored.Outlined.ReceiptLong,
          title = "GST & Non-GST Ready",
          description =
            "Supports GST-registered and unregistered businesses with an editable profile at any time.",
        )
      }

      Column(
        modifier = Modifier.fillMaxWidth().padding(top = AppDimensions.SpaceLg),
        horizontalAlignment = Alignment.CenterHorizontally,
      ) {
        DkdPrimaryButton(
          text = "Set Up Your Business",
          onClick = onContinueToBusinessSetup,
          testTag = "onboarding_continue_button",
        )
        Spacer(modifier = Modifier.height(AppDimensions.SpaceMd))
        Text(
          text = AppConstants.DEVELOPER_CREDIT,
          style = MaterialTheme.typography.bodySmall,
          color = semantic.secondaryText,
        )
      }
    }
  }
}

@Composable
private fun OnboardingFeatureItem(
  icon: ImageVector,
  title: String,
  description: String,
) {
  val semantic = LocalDkdSemanticColors.current
  DkdSectionCard {
    Row(
      horizontalArrangement = Arrangement.spacedBy(AppDimensions.SpaceSm),
      verticalAlignment = Alignment.Top,
    ) {
      Box(
        modifier =
          Modifier.size(40.dp)
            .background(
              color = MaterialTheme.colorScheme.primaryContainer,
              shape = RoundedCornerShape(10.dp),
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(22.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodyMedium,
          color = semantic.secondaryText,
        )
      }
    }
  }
}
