package com.example

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.auth.LocalAccountManager
import com.example.i18n.AppLanguage
import com.example.i18n.AppLanguageManager
import com.example.notifications.MessageNotificationManager
import com.example.security.GuestSessionController
import com.google.firebase.FirebaseApp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun resetEnvironmentBeforeLaunch() {
        val context = RuntimeEnvironment.getApplication()
        FirebaseApp.getApps(context).toList().forEach { app ->
            runCatching { app.delete() }
        }
        GuestSessionController.endAndWipeGuestSession(context)
        LocalAccountManager.resetForTest(context)
        MessageNotificationManager.resetForTest(context)
        AppLanguageManager.resetForTest(context)
        Shadows.shadowOf(context).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        val context = RuntimeEnvironment.getApplication()
        GuestSessionController.endAndWipeGuestSession(context)
        LocalAccountManager.resetForTest(context)
        MessageNotificationManager.resetForTest(context)
        AppLanguageManager.resetForTest(context)
    }

    private fun dismissFirstLaunchLanguageDialogInSpanish() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("first_launch_language_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("lang_es_button").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun mainActivity_firstLaunchPromptsForLanguage_andSwitchesToEnglishCleanly() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("first_launch_language_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("lang_en_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        val appContext = ApplicationProvider.getApplicationContext<Context>()
        assertEquals(AppLanguage.EN, AppLanguageManager.languageFlow(appContext).value)
        assertTrue(AppLanguageManager.hasSelectedLanguageFlow(appContext).value)
        composeRule.onNodeWithTag("first_launch_language_dialog").assertDoesNotExist()
        composeRule.onNodeWithTag("auth_lang_es").performClick()
        composeRule.waitForIdle()
        assertEquals(AppLanguage.ES, AppLanguageManager.languageFlow(appContext).value)
    }

    @Test
    fun mainActivity_showsNamePasswordAndGuestWithoutGoogle_andSupportsGuestReels() {
        dismissFirstLaunchLanguageDialogInSpanish()
        assertNotNull(composeRule.activity)

        composeRule.onNodeWithTag("google_sign_in_button").assertDoesNotExist()
        composeRule.onNodeWithTag("account_name_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_password_input").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("account_submit_button").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("guest_mode_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_reels").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_reels").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun mainActivity_santaElenaStudyMode_requiresCampusAndSignsInWithNameOnly() {
        dismissFirstLaunchLanguageDialogInSpanish()

        composeRule.onNodeWithTag("mode_santa_elena_chip").performScrollTo().performClick()
        composeRule.waitForIdle()

        // Without selecting a campus, entering name & clicking submit shows campus error
        composeRule.onNodeWithTag("study_name_input").performScrollTo().performTextInput("Valentina")
        composeRule.onNodeWithTag("study_submit_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertNull(LocalAccountManager.activeSessionFlow(RuntimeEnvironment.getApplication()).value)

        // Select Sede Lagomar and submit without password
        composeRule.onNodeWithTag("campus_lagomar_chip").performScrollTo().performClick()
        composeRule.onNodeWithTag("study_submit_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        val active = LocalAccountManager.activeSessionFlow(RuntimeEnvironment.getApplication()).value
        assertNotNull(active)
        assertEquals(LocalAccountManager.ACCOUNT_KIND_SANTA_ELENA_STUDY, active!!.accountKind)
        assertEquals("lagomar", active.campusId)
        composeRule.onNodeWithTag("santa_elena_study_banner").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_teachers_chip").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithText("Maestra Carolina · Lengua y Comunicación")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Maestra Carolina · Lengua y Comunicación").assertIsDisplayed()
    }

    @Test
    fun mainActivity_registerNameAndPasswordAccount_logsInAndSignsOutCleanly() {
        dismissFirstLaunchLanguageDialogInSpanish()
        composeRule.onNodeWithTag("mode_register_chip").performScrollTo().performClick()
        composeRule.onNodeWithTag("account_name_input").performScrollTo().performTextInput("Facundo")
        composeRule.onNodeWithTag("account_password_input").performScrollTo().performTextInput("ClaveSegura2026")
        composeRule.onNodeWithTag("account_submit_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_chats").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_security").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("sign_out_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("account_submit_button").performScrollTo().assertIsDisplayed()
        assertNull(LocalAccountManager.activeSessionFlow(RuntimeEnvironment.getApplication()).value)
    }

    @Test
    fun mainActivity_securityPanelPushNotificationsToggleUpdatesPreference() {
        dismissFirstLaunchLanguageDialogInSpanish()
        composeRule.onNodeWithTag("mode_register_chip").performScrollTo().performClick()
        composeRule.onNodeWithTag("account_name_input").performScrollTo().performTextInput("NotifUser")
        composeRule.onNodeWithTag("account_password_input").performScrollTo().performTextInput("ClaveSegura2026")
        composeRule.onNodeWithTag("account_submit_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        val account = LocalAccountManager.activeSessionFlow(RuntimeEnvironment.getApplication()).value
        assertNotNull(account)
        val uid = account!!.uid

        composeRule.onNodeWithTag("nav_tab_security").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("push_notifications_switch")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsOn()
        composeRule.onNodeWithTag("test_push_notification_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsEnabled()

        composeRule.onNodeWithTag("push_notifications_switch").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("push_notifications_switch").assertIsOff()
        composeRule.onNodeWithTag("test_push_notification_button").assertIsNotEnabled()
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        assertFalse(MessageNotificationManager.isEnabled(appContext, uid, isGuestMode = false))

        composeRule.onNodeWithTag("push_notifications_switch").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("push_notifications_switch").assertIsOn()
        composeRule.onNodeWithTag("test_push_notification_button").assertIsEnabled()
        assertTrue(MessageNotificationManager.isEnabled(appContext, uid, isGuestMode = false))

        composeRule.onNodeWithTag("test_push_notification_button").performClick()
        composeRule.waitForIdle()

        val notificationManager =
            appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertTrue(Shadows.shadowOf(notificationManager).allNotifications.isNotEmpty())
    }
}
