package com.example.core.utils

object Validators {
  private val gstinRegex =
    Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z]{1}[1-9A-Z]{1}Z[0-9A-Z]{1}$")
  private val emailRegex =
    Regex("^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")
  private val phoneDigitsRegex = Regex("^[6-9][0-9]{9}$")

  fun validateBusinessName(name: String): String? {
    val trimmed = name.trim()
    return when {
      trimmed.isEmpty() -> "Business name is required"
      trimmed.length < 2 -> "Enter at least 2 characters"
      else -> null
    }
  }

  fun validateOwnerName(name: String): String? {
    val trimmed = name.trim()
    return when {
      trimmed.isEmpty() -> "Owner name is required"
      trimmed.length < 2 -> "Enter at least 2 characters"
      else -> null
    }
  }

  fun validatePhone(phone: String): String? {
    val digits = phone.filter { it.isDigit() }.let {
      if (it.length == 12 && it.startsWith("91")) it.drop(2) else it
    }
    return when {
      digits.isEmpty() -> "Phone number is required"
      !phoneDigitsRegex.matches(digits) -> "Enter a valid 10-digit Indian mobile number"
      else -> null
    }
  }

  fun validateAddress(address: String): String? {
    val trimmed = address.trim()
    return when {
      trimmed.isEmpty() -> "Business address is required"
      trimmed.length < 5 -> "Enter a complete business address"
      else -> null
    }
  }

  fun validateOptionalGstin(gstin: String, isGstRegistered: Boolean): String? {
    val normalized = gstin.trim().uppercase()
    if (normalized.isEmpty()) {
      return null
    }
    if (!isGstRegistered) {
      return "Enable GST Registered status or clear GSTIN"
    }
    return if (!gstinRegex.matches(normalized)) {
      "Enter a valid 15-character GSTIN (e.g. 27ABCDE1234F1Z5)"
    } else {
      null
    }
  }

  fun validateOptionalEmail(email: String): String? {
    val trimmed = email.trim()
    if (trimmed.isEmpty()) return null
    return if (!emailRegex.matches(trimmed)) {
      "Enter a valid email address"
    } else {
      null
    }
  }
}
