package com.example.domain.usecases

import com.example.core.constants.AppConstants
import com.example.core.errors.AppError
import com.example.core.errors.AppResult
import com.example.core.utils.Validators
import com.example.domain.models.BusinessProfile
import com.example.domain.repositories.BusinessProfileRepository
import kotlinx.coroutines.flow.Flow

class ObserveBusinessProfileUseCase(
  private val repository: BusinessProfileRepository,
) {
  operator fun invoke(): Flow<BusinessProfile?> = repository.observeProfile()
}

data class BusinessProfileInput(
  val businessName: String,
  val ownerName: String,
  val phone: String,
  val address: String,
  val isGstRegistered: Boolean,
  val gstin: String,
  val email: String,
)

class SaveBusinessProfileUseCase(
  private val repository: BusinessProfileRepository,
) {
  suspend operator fun invoke(input: BusinessProfileInput): AppResult<Unit> {
    Validators.validateBusinessName(input.businessName)?.let {
      return AppResult.Failure(AppError.ValidationError(it, field = "businessName"))
    }
    Validators.validateOwnerName(input.ownerName)?.let {
      return AppResult.Failure(AppError.ValidationError(it, field = "ownerName"))
    }
    Validators.validatePhone(input.phone)?.let {
      return AppResult.Failure(AppError.ValidationError(it, field = "phone"))
    }
    Validators.validateAddress(input.address)?.let {
      return AppResult.Failure(AppError.ValidationError(it, field = "address"))
    }
    Validators.validateOptionalGstin(input.gstin, input.isGstRegistered)?.let {
      return AppResult.Failure(AppError.ValidationError(it, field = "gstin"))
    }
    Validators.validateOptionalEmail(input.email)?.let {
      return AppResult.Failure(AppError.ValidationError(it, field = "email"))
    }

    val now = System.currentTimeMillis()
    val normalizedPhone =
      input.phone.filter { it.isDigit() }.let {
        if (it.length == 12 && it.startsWith("91")) it.drop(2) else it
      }

    val profile =
      BusinessProfile(
        id = AppConstants.SINGLE_BUSINESS_ID,
        businessName = input.businessName.trim(),
        ownerName = input.ownerName.trim(),
        phone = normalizedPhone,
        address = input.address.trim(),
        isGstRegistered = input.isGstRegistered,
        gstin = if (input.isGstRegistered) input.gstin.trim().uppercase().ifEmpty { null } else null,
        email = input.email.trim().ifEmpty { null },
        createdAtMillis = now,
        updatedAtMillis = now,
      )

    return repository.saveProfile(profile)
  }
}
