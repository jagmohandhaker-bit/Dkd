package com.example.features.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.storage.LocalPreferencesDataSource
import com.example.domain.repositories.BusinessProfileRepository
import com.example.domain.usecases.BusinessProfileInput
import com.example.domain.usecases.SaveBusinessProfileUseCase
import com.example.shared.widgets.BusinessFormState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BusinessProfileViewModel(
  private val repository: BusinessProfileRepository,
  private val saveBusinessProfileUseCase: SaveBusinessProfileUseCase,
  private val localPreferences: LocalPreferencesDataSource,
  private val loadExistingOnInit: Boolean,
) : ViewModel() {

  private val _formState = MutableStateFlow(BusinessFormState())
  val formState: StateFlow<BusinessFormState> = _formState.asStateFlow()

  private val _saveCompleted = MutableStateFlow(false)
  val saveCompleted: StateFlow<Boolean> = _saveCompleted.asStateFlow()

  init {
    if (loadExistingOnInit) {
      loadExistingProfile()
    }
  }

  private fun loadExistingProfile() {
    viewModelScope.launch {
      when (val result = repository.getProfileOnce()) {
        is AppResult.Success -> {
          result.data?.let { profile ->
            _formState.update {
              it.copy(
                businessName = profile.businessName,
                ownerName = profile.ownerName,
                phone = profile.phone,
                address = profile.address,
                isGstRegistered = profile.isGstRegistered,
                gstin = profile.gstin.orEmpty(),
                email = profile.email.orEmpty(),
              )
            }
          }
        }
        is AppResult.Failure -> {
          _formState.update { it.copy(generalError = result.error.userMessage) }
        }
      }
    }
  }

  fun onBusinessNameChange(value: String) {
    _formState.update { it.copy(businessName = value, businessNameError = null, generalError = null) }
  }

  fun onOwnerNameChange(value: String) {
    _formState.update { it.copy(ownerName = value, ownerNameError = null, generalError = null) }
  }

  fun onPhoneChange(value: String) {
    _formState.update { it.copy(phone = value, phoneError = null, generalError = null) }
  }

  fun onAddressChange(value: String) {
    _formState.update { it.copy(address = value, addressError = null, generalError = null) }
  }

  fun onGstRegisteredChange(value: Boolean) {
    _formState.update {
      it.copy(
        isGstRegistered = value,
        gstin = if (value) it.gstin else "",
        gstinError = null,
        generalError = null,
      )
    }
  }

  fun onGstinChange(value: String) {
    _formState.update { it.copy(gstin = value, gstinError = null, generalError = null) }
  }

  fun onEmailChange(value: String) {
    _formState.update { it.copy(email = value, emailError = null, generalError = null) }
  }

  fun submit(skipOptionalFields: Boolean = false) {
    val current = _formState.value
    if (current.isSaving) return

    viewModelScope.launch {
      _formState.update { it.copy(isSaving = true, generalError = null) }
      val input =
        BusinessProfileInput(
          businessName = current.businessName,
          ownerName = current.ownerName,
          phone = current.phone,
          address = current.address,
          isGstRegistered = current.isGstRegistered,
          gstin = if (skipOptionalFields) "" else current.gstin,
          email = if (skipOptionalFields) "" else current.email,
        )

      when (val result = saveBusinessProfileUseCase(input)) {
        is AppResult.Success -> {
          localPreferences.markOnboardingCompleted()
          _formState.update { it.copy(isSaving = false) }
          _saveCompleted.value = true
        }
        is AppResult.Failure -> {
          applyValidationOrGeneralError(result.error)
        }
      }
    }
  }

  fun consumeSaveCompleted() {
    _saveCompleted.value = false
  }

  private fun applyValidationOrGeneralError(error: AppError) {
    _formState.update { state ->
      if (error is AppError.ValidationError) {
        when (error.field) {
          "businessName" -> state.copy(isSaving = false, businessNameError = error.userMessage)
          "ownerName" -> state.copy(isSaving = false, ownerNameError = error.userMessage)
          "phone" -> state.copy(isSaving = false, phoneError = error.userMessage)
          "address" -> state.copy(isSaving = false, addressError = error.userMessage)
          "gstin" -> state.copy(isSaving = false, gstinError = error.userMessage)
          "email" -> state.copy(isSaving = false, emailError = error.userMessage)
          else -> state.copy(isSaving = false, generalError = error.userMessage)
        }
      } else {
        state.copy(isSaving = false, generalError = error.userMessage)
      }
    }
  }

  class Factory(
    private val repository: BusinessProfileRepository,
    private val saveBusinessProfileUseCase: SaveBusinessProfileUseCase,
    private val localPreferences: LocalPreferencesDataSource,
    private val loadExistingOnInit: Boolean,
  ) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
      return BusinessProfileViewModel(
        repository = repository,
        saveBusinessProfileUseCase = saveBusinessProfileUseCase,
        localPreferences = localPreferences,
        loadExistingOnInit = loadExistingOnInit,
      ) as T
    }
  }
}
