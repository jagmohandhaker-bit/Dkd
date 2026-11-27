package com.example.features.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.app.AppContainer
import com.example.features.onboarding.BusinessProfileViewModel
import com.example.shared.widgets.BusinessProfileForm
import com.example.shared.widgets.DkdTopBar
import com.example.ui.theme.AppDimensions

@Composable
fun EditBusinessProfileScreen(
  container: AppContainer,
  onNavigateBack: () -> Unit,
) {
  BackHandler(onBack = onNavigateBack)

  val viewModel: BusinessProfileViewModel =
    viewModel(
      factory =
        BusinessProfileViewModel.Factory(
          repository = container.businessProfileRepository,
          saveBusinessProfileUseCase = container.saveBusinessProfileUseCase,
          localPreferences = container.localPreferences,
          loadExistingOnInit = true,
        )
    )
  val formState by viewModel.formState.collectAsStateWithLifecycle()
  val saveCompleted by viewModel.saveCompleted.collectAsStateWithLifecycle()

  LaunchedEffect(saveCompleted) {
    if (saveCompleted) {
      viewModel.consumeSaveCompleted()
      onNavigateBack()
    }
  }

  Scaffold(
    topBar = {
      DkdTopBar(
        title = "Edit Business Profile",
        subtitle = "Single business SQLite record",
        onNavigateBack = onNavigateBack,
      )
    },
    containerColor = MaterialTheme.colorScheme.background,
  ) { innerPadding ->
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(innerPadding)
          .background(MaterialTheme.colorScheme.background)
          .testTag("edit_business_profile_screen"),
      contentAlignment = Alignment.TopCenter,
    ) {
      Column(
        modifier =
          Modifier.widthIn(max = AppDimensions.MaxContentWidth)
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(AppDimensions.SpaceMd),
      ) {
        BusinessProfileForm(
          state = formState,
          submitLabel = "Save Changes",
          onBusinessNameChange = viewModel::onBusinessNameChange,
          onOwnerNameChange = viewModel::onOwnerNameChange,
          onPhoneChange = viewModel::onPhoneChange,
          onAddressChange = viewModel::onAddressChange,
          onGstRegisteredChange = viewModel::onGstRegisteredChange,
          onGstinChange = viewModel::onGstinChange,
          onEmailChange = viewModel::onEmailChange,
          onSubmit = { viewModel.submit(skipOptionalFields = false) },
        )
        Spacer(modifier = Modifier.height(AppDimensions.SpaceLg))
      }
    }
  }
}
