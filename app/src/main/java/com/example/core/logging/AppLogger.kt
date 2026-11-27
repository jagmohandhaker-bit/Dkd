package com.example.core.logging

import android.util.Log
import com.example.BuildConfig

/**
 * Debug-only diagnostic logger that strips common sensitive financial or personal identifiers.
 */
object AppLogger {
  private const val TAG_PREFIX = "DKDBilling"

  private val sensitivePattern =
    Regex("(gstin|phone|email|pin|amount|paise|total|balance)=[^,\\s)]+", RegexOption.IGNORE_CASE)

  fun d(tag: String, message: String) {
    if (BuildConfig.DEBUG) {
      Log.d("$TAG_PREFIX:$tag", sanitize(message))
    }
  }

  fun w(tag: String, message: String, throwable: Throwable? = null) {
    if (BuildConfig.DEBUG) {
      Log.w("$TAG_PREFIX:$tag", sanitize(message), throwable)
    }
  }

  fun e(tag: String, message: String, throwable: Throwable? = null) {
    if (BuildConfig.DEBUG) {
      Log.e("$TAG_PREFIX:$tag", sanitize(message), throwable)
    }
  }

  fun sanitize(message: String): String {
    return sensitivePattern.replace(message) { match ->
      val key = match.groupValues[1]
      "$key=[REDACTED]"
    }
  }
}
