package com.example.domain.models

enum class ThemeMode(val storageValue: String, val label: String) {
  SYSTEM("system", "System Default"),
  LIGHT("light", "Light Mode"),
  DARK("dark", "Dark Mode");

  companion object {
    fun fromStorage(value: String?): ThemeMode {
      return entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
  }
}
