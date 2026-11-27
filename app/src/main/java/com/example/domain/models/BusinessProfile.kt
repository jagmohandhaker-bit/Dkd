package com.example.domain.models

import com.example.core.constants.AppConstants

data class BusinessProfile(
  val id: Long = AppConstants.SINGLE_BUSINESS_ID,
  val businessName: String,
  val ownerName: String,
  val phone: String,
  val address: String,
  val isGstRegistered: Boolean,
  val gstin: String?,
  val email: String?,
  val logoUri: String? = null,
  val currencyCode: String = AppConstants.DEFAULT_CURRENCY_CODE,
  val currencySymbol: String = AppConstants.DEFAULT_CURRENCY_SYMBOL,
  val country: String = AppConstants.DEFAULT_COUNTRY,
  val timezone: String = AppConstants.DEFAULT_TIMEZONE,
  val createdAtMillis: Long,
  val updatedAtMillis: Long,
)
