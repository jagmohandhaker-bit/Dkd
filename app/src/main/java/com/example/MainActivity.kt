package com.example

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.app.navigation.DkdBillingRoot
import com.example.core.storage.AppPreferencesState
import com.example.ui.theme.DkdBillingTheme

class MainActivity : FragmentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    val appContainer = (application as DkdBillingApp).container

    setContent {
      val prefsState by
        appContainer.localPreferences.preferencesFlow.collectAsStateWithLifecycle(
          initialValue = AppPreferencesState()
        )
      DkdBillingTheme(themeMode = prefsState.themeMode) {
        DkdBillingRoot(container = appContainer)
      }
    }
  }
}
