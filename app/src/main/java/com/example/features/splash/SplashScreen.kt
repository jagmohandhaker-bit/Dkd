package com.example.features.splash

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.app.AppContainer
import com.example.core.constants.AppConstants
import com.example.core.errors.AppResult
import com.example.ui.theme.AppColors
import com.example.ui.theme.AppDimensions
import kotlinx.coroutines.async
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
  container: AppContainer,
  onNavigateToOnboarding: () -> Unit,
  onNavigateToHome: () -> Unit,
) {
  LaunchedEffect(Unit) {
    val minBrandDisplay = async { delay(650L) }
    val prefs = container.localPreferences.getCurrentPreferences()
    val profileResult = container.businessProfileRepository.getProfileOnce()
    val hasProfile = profileResult is AppResult.Success && profileResult.data != null
    minBrandDisplay.await()

    if (prefs.isOnboardingCompleted && hasProfile) {
      onNavigateToHome()
    } else {
      onNavigateToOnboarding()
    }
  }

  Box(
    modifier =
      Modifier.fillMaxSize()
        .background(AppColors.DarkBackground)
        .safeDrawingPadding()
        .padding(AppDimensions.SpaceLg)
        .testTag("splash_screen"),
  ) {
    Column(
      modifier = Modifier.align(Alignment.Center),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Surface(
        modifier = Modifier.size(96.dp),
        shape = RoundedCornerShape(22.dp),
        color = AppColors.DarkSurface,
      ) {
        Image(
          painter = painterResource(id = R.drawable.dkd_icon_clean),
          contentDescription = AppConstants.APP_NAME,
          modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(22.dp)),
        )
      }

      Spacer(modifier = Modifier.height(AppDimensions.SpaceLg))

      Text(
        text = AppConstants.APP_NAME,
        style = MaterialTheme.typography.displaySmall,
        color = AppColors.White,
        fontWeight = FontWeight.Bold,
      )

      Spacer(modifier = Modifier.height(AppDimensions.SpaceXs))

      Text(
        text = AppConstants.APP_TAGLINE,
        style = MaterialTheme.typography.titleMedium,
        color = AppColors.Primary,
      )
    }

    Column(
      modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = AppDimensions.SpaceMd),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = AppConstants.DEVELOPER_CREDIT,
        style = MaterialTheme.typography.labelLarge,
        color = AppColors.DarkSecondaryText,
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = "Offline Business Ledger • India",
        style = MaterialTheme.typography.bodySmall,
        color = AppColors.SecondaryText,
      )
    }
  }
}
