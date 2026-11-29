package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.google.firebase.FirebaseApp
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityLaunchTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Before
    fun clearFirebaseInstancesBeforeLaunch() {
        val context = RuntimeEnvironment.getApplication()
        FirebaseApp.getApps(context).toList().forEach { app ->
            runCatching { app.delete() }
        }
    }

    @After
    fun tearDown() {
        val context = RuntimeEnvironment.getApplication()
        com.example.security.GuestSessionController.endAndWipeGuestSession(context)
    }

    @Test
    fun mainActivity_opensCleanlyToAuthScreen_andCanEnterGuestModeAndReels() {
        composeRule.waitForIdle()
        assertNotNull(composeRule.activity)
        composeRule.onNodeWithTag("google_sign_in_button")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("guest_mode_button")
            .performScrollTo()
            .assertIsDisplayed()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_reels").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_reels").performClick()
        composeRule.waitForIdle()
    }
}
