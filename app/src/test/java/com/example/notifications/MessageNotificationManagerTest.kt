package com.example.notifications

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MessageNotificationManagerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        MessageNotificationManager.resetForTest(context)
        Shadows.shadowOf(RuntimeEnvironment.getApplication())
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    }

    @After
    fun tearDown() {
        MessageNotificationManager.resetForTest(context)
    }

    @Test
    fun savedAccountPreferencePersistsPerUid() {
        val uidA = "user_alpha"
        val uidB = "user_beta"

        assertTrue(MessageNotificationManager.isEnabled(context, uidA, isGuestMode = false))
        assertTrue(MessageNotificationManager.isEnabled(context, uidB, isGuestMode = false))

        MessageNotificationManager.setEnabled(context, uidA, isGuestMode = false, enabled = false)

        assertFalse(MessageNotificationManager.isEnabled(context, uidA, isGuestMode = false))
        assertTrue(MessageNotificationManager.isEnabled(context, uidB, isGuestMode = false))
        assertFalse(MessageNotificationManager.observeEnabled(context, uidA, isGuestMode = false).value)
    }

    @Test
    fun guestPreferenceStaysInRamOnlyAndClearsOnWipe() {
        val guestUid = "guest_ram_01"

        MessageNotificationManager.setEnabled(context, guestUid, isGuestMode = true, enabled = false)
        assertFalse(MessageNotificationManager.isEnabled(context, guestUid, isGuestMode = true))

        val prefs = context.getSharedPreferences("facuedu_notification_prefs", Context.MODE_PRIVATE)
        assertFalse(prefs.contains("push_enabled_$guestUid"))

        MessageNotificationManager.clearGuestPreference(guestUid)
        assertTrue(MessageNotificationManager.isEnabled(context, guestUid, isGuestMode = true))
    }

    @Test
    fun notifyNewMessageRespectsToggleAndSystemPermission() {
        val uid = "user_notify"
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val posted = MessageNotificationManager.notifyNewMessage(
            context = context,
            uid = uid,
            isGuestMode = false,
            senderName = "Facundo",
            messagePreview = "Hola desde Android",
            chatId = "chat_1"
        )
        assertTrue(posted)
        assertEquals(1, Shadows.shadowOf(notificationManager).allNotifications.size)

        MessageNotificationManager.setEnabled(context, uid, isGuestMode = false, enabled = false)
        val blockedByPref = MessageNotificationManager.notifyNewMessage(
            context = context,
            uid = uid,
            isGuestMode = false,
            senderName = "Facundo",
            messagePreview = "No debería sonar",
            chatId = "chat_2"
        )
        assertFalse(blockedByPref)

        MessageNotificationManager.setEnabled(context, uid, isGuestMode = false, enabled = true)
        Shadows.shadowOf(RuntimeEnvironment.getApplication())
            .denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val blockedByPermission = MessageNotificationManager.notifyNewMessage(
            context = context,
            uid = uid,
            isGuestMode = false,
            senderName = "Facundo",
            messagePreview = "Sin permiso",
            chatId = "chat_3"
        )
        assertFalse(blockedByPermission)
    }
}
