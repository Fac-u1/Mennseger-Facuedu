package com.example.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

object MessageNotificationManager {
    const val CHANNEL_ID = "facuedu_messages_channel"
    const val EXTRA_CHAT_ID = "extra_chat_id"
    private const val PREFS_NAME = "facuedu_notification_prefs"
    private const val KEY_PREFIX = "push_enabled_"

    private val lock = Any()
    private val guestRamPrefs = ConcurrentHashMap<String, Boolean>()
    private val prefFlows = ConcurrentHashMap<String, MutableStateFlow<Boolean>>()

    fun observeEnabled(
        context: Context,
        uid: String,
        isGuestMode: Boolean
    ): StateFlow<Boolean> {
        val flow = prefFlows.getOrPut(uid) {
            MutableStateFlow(isEnabled(context, uid, isGuestMode))
        }
        flow.value = isEnabled(context, uid, isGuestMode)
        return flow.asStateFlow()
    }

    fun isEnabled(context: Context, uid: String, isGuestMode: Boolean): Boolean {
        if (isGuestMode) {
            return guestRamPrefs[uid] ?: true
        }
        val appContext = context.applicationContext ?: context
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean("$KEY_PREFIX$uid", true)
    }

    fun setEnabled(
        context: Context,
        uid: String,
        isGuestMode: Boolean,
        enabled: Boolean
    ) {
        synchronized(lock) {
            if (isGuestMode) {
                guestRamPrefs[uid] = enabled
            } else {
                val appContext = context.applicationContext ?: context
                appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean("$KEY_PREFIX$uid", enabled)
                    .apply()
            }
            prefFlows.getOrPut(uid) { MutableStateFlow(enabled) }.value = enabled
        }
    }

    fun clearGuestPreference(uid: String) {
        guestRamPrefs.remove(uid)
        prefFlows.remove(uid)
    }

    fun hasSystemPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appContext = context.applicationContext ?: context
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Mensajes nuevos E2EE",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Alertas de mensajes nuevos cifrados en Facuedu.uy Mennseger"
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun notifyNewMessage(
        context: Context,
        uid: String,
        isGuestMode: Boolean,
        senderName: String,
        messagePreview: String,
        chatId: String
    ): Boolean {
        if (!isEnabled(context, uid, isGuestMode)) return false
        if (!hasSystemPermission(context)) return false

        val appContext = context.applicationContext ?: context
        ensureChannel(appContext)

        val safeSender = senderName.replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
            .trim()
            .ifBlank { "Facuedu.uy Mennseger" }
            .take(64)
        val safePreview = messagePreview.replace(Regex("[\\u0000-\\u001F\\u007F]"), " ")
            .trim()
            .ifBlank { "Tenés un mensaje nuevo cifrado E2EE." }
            .take(140)

        val launchIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CHAT_ID, chatId)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            chatId.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Nuevo mensaje · $safeSender")
            .setContentText(safePreview)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(appContext).notify(chatId.hashCode(), notification)
            true
        }.getOrDefault(false)
    }

    internal fun resetForTest(context: Context) {
        val appContext = context.applicationContext ?: context
        guestRamPrefs.clear()
        prefFlows.clear()
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }
}
