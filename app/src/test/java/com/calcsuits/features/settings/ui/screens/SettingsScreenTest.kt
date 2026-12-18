package com.calcsuits.features.settings.ui.screens

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.calcsuits.R
import com.calcsuits.data.local.datastore.AppSettings
import com.calcsuits.ui.theme.CalcSuitsTheme
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun privacyPolicyButtonOpensDialogAndViewFullPolicyOpensUrl() {
        val openedUris = mutableListOf<String>()
        val fakeUriHandler = object : UriHandler {
            override fun openUri(uri: String) {
                openedUris.add(uri)
            }
        }

        composeTestRule.setContent {
            CalcSuitsTheme {
                CompositionLocalProvider(LocalUriHandler provides fakeUriHandler) {
                    SettingsScreen(
                        settings = AppSettings(),
                        onMenuClick = {},
                        onThemeModeChange = {},
                        onUseOledBlackChange = {},
                        onUseRadiansChange = {},
                        onDecimalPrecisionChange = {},
                        onHapticChange = {},
                        onClearHistory = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        // Dialog is not shown initially
        composeTestRule.onNodeWithTag("settings_about_privacy_dialog_body").assertDoesNotExist()

        // Tap "Privacy policy" in About section -> opens summary dialog (does not open URL directly)
        composeTestRule.onNodeWithTag("settings_about_privacy_button")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue("Tapping Privacy policy should open the dialog first, not the URL directly", openedUris.isEmpty())

        composeTestRule.onNodeWithTag("settings_about_privacy_dialog_title")
            .assertIsDisplayed()
            .assertTextEquals("Privacy policy")
        composeTestRule.onNodeWithTag("settings_about_privacy_dialog_body")
            .assertIsDisplayed()
            .assertTextContains("ExchangeRate-API", substring = true)
            .assertTextContains("Hugging Face", substring = true)
        composeTestRule.onNodeWithTag("settings_about_privacy_full_button")
            .assertIsDisplayed()
            .assertTextEquals("View full policy")
        composeTestRule.onNodeWithTag("settings_about_privacy_close_button")
            .assertIsDisplayed()
            .assertTextEquals("Close")

        // Tap "View full policy" -> opens PRIVACY.md URL in browser
        composeTestRule.onNodeWithTag("settings_about_privacy_full_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(
            listOf("https://github.com/victorlpz3293/CalcSuits/blob/main/PRIVACY.md"),
            openedUris
        )

        // Tap "Close" -> dismisses dialog
        composeTestRule.onNodeWithTag("settings_about_privacy_close_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("settings_about_privacy_dialog_body").assertDoesNotExist()
    }

    @Test
    fun privacyPolicyDialogStringsExistInSpanishAndEnglish() {
        val baseContext = ApplicationProvider.getApplicationContext<Context>()

        val esContext = baseContext.createConfigurationContext(
            Configuration(baseContext.resources.configuration).apply {
                setLocale(Locale.forLanguageTag("es"))
            }
        )
        assertEquals("Política de privacidad", esContext.getString(R.string.settings_about_privacy_button))
        assertEquals("Ver política completa", esContext.getString(R.string.settings_about_view_full_privacy))
        assertEquals("Cerrar", esContext.getString(R.string.settings_about_close))
        val esBody = esContext.getString(R.string.settings_about_privacy_dialog_body)
        assertTrue(esBody.contains("CalcSuits no recopila, envía ni vende datos personales."))
        assertTrue(esBody.contains("ExchangeRate-API"))
        assertTrue(esBody.contains("Hugging Face"))
        assertTrue(esBody.contains("Puedes borrar tu historial en Ajustes o desinstalando la app."))

        val enContext = baseContext.createConfigurationContext(
            Configuration(baseContext.resources.configuration).apply {
                setLocale(Locale.ENGLISH)
            }
        )
        assertEquals("Privacy policy", enContext.getString(R.string.settings_about_privacy_button))
        assertEquals("View full policy", enContext.getString(R.string.settings_about_view_full_privacy))
        assertEquals("Close", enContext.getString(R.string.settings_about_close))
        val enBody = enContext.getString(R.string.settings_about_privacy_dialog_body)
        assertTrue(enBody.contains("CalcSuits does not collect, transmit, or sell personal data."))
        assertTrue(enBody.contains("ExchangeRate-API"))
        assertTrue(enBody.contains("Hugging Face"))
        assertTrue(enBody.contains("You can delete your history in Settings or by uninstalling the app."))
    }
}
