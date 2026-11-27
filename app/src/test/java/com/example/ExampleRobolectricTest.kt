package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.util.UUID
import com.example.app.AppContainer
import com.example.app.navigation.AppRoutes
import com.example.app.navigation.DkdBillingRoot
import com.example.core.constants.AppConstants
import com.example.core.errors.AppResult
import com.example.data.database.DkdDatabase
import com.example.domain.models.ThemeMode
import com.example.domain.usecases.BusinessProfileInput
import com.example.ui.theme.DkdBillingTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createComposeRule()

  private lateinit var context: Context
  private lateinit var container: AppContainer

  @Before
  fun setUp() {
    context = ApplicationProvider.getApplicationContext()
    val testPrefsFile = File(context.cacheDir, "test_prefs_${UUID.randomUUID()}.preferences_pb")
    val testDataStore = PreferenceDataStoreFactory.create { testPrefsFile }
    container = AppContainer(context, inMemoryDatabase = true, testDataStore = testDataStore)
  }

  @After
  fun tearDown() {
    container.database.close()
  }

  @Test
  fun `application initialization configures DKD Billing identity and local directories`() {
    assertEquals("DKD Billing", context.getString(R.string.app_name))
    assertEquals("com.dkdbilling.app", context.packageName)
    assertTrue(container.localPreferences.getDefaultBackupDirectory().exists())
  }

  @Test
  fun `database initialization provisions all 47 tables with foreign keys enabled`() = runBlocking {
    val diagnostics = container.businessProfileRepository.getDatabaseDiagnostics()
    assertTrue(diagnostics is AppResult.Success)
    val data = (diagnostics as AppResult.Success).data
    assertEquals(AppConstants.DATABASE_VERSION, data.databaseVersion)
    assertEquals(AppConstants.PLANNED_TABLE_COUNT, data.tableCount)
    assertFalse(data.hasBusinessProfile)

    val cursor = container.database.openHelper.writableDatabase.query("PRAGMA foreign_keys;")
    assertTrue(cursor.moveToFirst())
    assertEquals(1, cursor.getInt(0))
    cursor.close()
  }

  @Test
  fun `database migration registry contains non-destructive v1 to v3 migrations`() {
    assertNotNull(DkdDatabase.ALL_MIGRATIONS)
    assertEquals(2, DkdDatabase.ALL_MIGRATIONS.size)
  }

  @Test
  fun `local settings and theme mode persist across reads`() = runBlocking {
    val initialPrefs = container.localPreferences.getCurrentPreferences()
    assertTrue(initialPrefs.isFirstLaunch)
    assertFalse(initialPrefs.isOnboardingCompleted)
    assertEquals(ThemeMode.SYSTEM, initialPrefs.themeMode)

    assertTrue(container.localPreferences.setThemeMode(ThemeMode.DARK) is AppResult.Success)
    assertTrue(container.localPreferences.markOnboardingCompleted() is AppResult.Success)

    val updated = container.localPreferences.getCurrentPreferences()
    assertEquals(ThemeMode.DARK, updated.themeMode)
    assertFalse(updated.isFirstLaunch)
    assertTrue(updated.isOnboardingCompleted)
  }

  @Test
  fun `business profile persists in SQLite single-business record and creates audit log`() =
    runBlocking {
      val saveResult =
        container.saveBusinessProfileUseCase(
          BusinessProfileInput(
            businessName = "DKD Retail",
            ownerName = "Jagmohan Dhaked",
            phone = "9876543210",
            address = "14 MG Road, Jaipur, Rajasthan",
            isGstRegistered = true,
            gstin = "08ABCDE1234F1Z5",
            email = "desk@dkdretail.in",
          )
        )
      assertTrue(saveResult is AppResult.Success)

      val profileResult = container.businessProfileRepository.getProfileOnce()
      assertTrue(profileResult is AppResult.Success)
      val profile = (profileResult as AppResult.Success).data
      assertNotNull(profile)
      assertEquals("DKD Retail", profile!!.businessName)
      assertEquals("08ABCDE1234F1Z5", profile.gstin)

      val logs = container.database.auditLogDao().observeRecentLogs(5).first()
      assertEquals(1, logs.size)
      assertEquals("CREATE_BUSINESS_PROFILE", logs.first().operationType)
    }

  @Test
  fun `onboarding to business setup to home and bottom navigation routes work end to end`() {
    composeTestRule.setContent {
      DkdBillingTheme(themeMode = ThemeMode.LIGHT) {
        DkdBillingRoot(container = container, startDestination = AppRoutes.ONBOARDING)
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("onboarding_screen").assertIsDisplayed()
    composeTestRule.onNodeWithTag("onboarding_continue_button").performScrollTo().performClick()

    composeTestRule.mainClock.advanceTimeBy(1000)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("business_setup_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("input_business_name").performScrollTo().performTextInput("Dhaked Hardware")
    composeTestRule.onNodeWithTag("input_owner_name").performScrollTo().performTextInput("Jagmohan Dhaked")
    composeTestRule.onNodeWithTag("input_phone").performScrollTo().performTextInput("9876543210")
    composeTestRule.onNodeWithTag("input_address").performScrollTo().performTextInput("Station Road, Kota, RJ")
    composeTestRule
      .onNodeWithTag("submit_business_profile_button")
      .performScrollTo()
      .performClick()

    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithTag("home_dashboard_screen").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.mainClock.advanceTimeBy(1000)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("home_dashboard_screen").assertIsDisplayed()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodesWithText("Dhaked Hardware").fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onAllNodesWithText("Dhaked Hardware")[0].assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_billing").performClick()
    composeTestRule.mainClock.advanceTimeBy(1000)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("billing_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_inventory").performClick()
    composeTestRule.mainClock.advanceTimeBy(1000)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("inventory_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_reports").performClick()
    composeTestRule.mainClock.advanceTimeBy(1000)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("reports_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("nav_more").performClick()
    composeTestRule.mainClock.advanceTimeBy(1000)
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("more_settings_screen").assertIsDisplayed()

    composeTestRule.onNodeWithTag("theme_option_dark").performScrollTo().performClick()
    composeTestRule.waitForIdle()
    composeTestRule.waitUntil(timeoutMillis = 5000) {
      composeTestRule.onAllNodes(hasTestTag("theme_option_dark") and isSelected()).fetchSemanticsNodes().isNotEmpty()
    }
    composeTestRule.onNodeWithTag("theme_option_dark").assertIsSelected()

    val updatedTheme = runBlocking { container.localPreferences.getCurrentPreferences().themeMode }
    assertEquals(ThemeMode.DARK, updatedTheme)
  }
}
