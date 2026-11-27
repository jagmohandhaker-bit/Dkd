package com.example

import android.app.Application
import com.example.app.AppContainer
import com.example.core.logging.AppLogger

class DkdBillingApp : Application() {
  lateinit var container: AppContainer
    private set

  override fun onCreate() {
    super.onCreate()
    container = AppContainer(this)
    AppLogger.d("App", "DKD Billing initialized (offline-first mode)")
  }
}
