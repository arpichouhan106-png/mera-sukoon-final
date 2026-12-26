package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.ThemePreferences
import com.example.ui.chat.triggerStrongHeartbeatVibration

sealed interface NotificationDeepLink {
    data class PrivateChat(
        val chatId: String,
        val friendId: String,
        val friendName: String,
        val friendAvatarIndex: Long,
        val friendUniqueId: String
    ) : NotificationDeepLink

    data object FollowRequests : NotificationDeepLink
    data object NotificationsCenter : NotificationDeepLink
    data object GupShupRoom : NotificationDeepLink
}

object SukoonNotificationHelper {
    const val CHANNEL_ID = "mera_sukoon_messages_v2"
    const val CHANNEL_NAME = "Mera Sukoon Messages & Requests"

    private const val EXTRA_NOTIF_TYPE = "sukoon_notif_type"
    private const val EXTRA_CHAT_ID = "sukoon_chat_id"
    private const val EXTRA_FRIEND_ID = "sukoon_friend_id"
    private const val EXTRA_FRIEND_NAME = "sukoon_friend_name"
    private const val EXTRA_FRIEND_AVATAR = "sukoon_friend_avatar"
    private const val EXTRA_FRIEND_UNIQUE = "sukoon_friend_unique"

    private const val TYPE_PRIVATE_CHAT = "PRIVATE_CHAT"
    private const val TYPE_FOLLOW_REQUEST = "FOLLOW_REQUEST"
    private const val TYPE_NOTIFICATIONS_CENTER = "NOTIFICATIONS_CENTER"
    const val TYPE_GUPSHUP_ROOM = "GUPSHUP_ROOM"
    private const val TYPE_INCOMING_CALL = "INCOMING_CALL"
    private const val EXTRA_CALL_ID = "sukoon_call_id"

    const val CHANNEL_ID_ANTAKSHARI = "mera_sukoon_antakshari_v1"
    const val CHANNEL_NAME_ANTAKSHARI = "Daily Antakshari Reminders"
    const val CHANNEL_ID_CALLS = "mera_sukoon_calls_v1"
    const val CHANNEL_NAME_CALLS = "Incoming Audio & Video Calls"

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appContext = context.applicationContext
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant real-time personal chat messages, voice notes, and follow request alerts."
                enableVibration(true)
                enableLights(true)
                vibrationPattern = longArrayOf(0L, 140L, 100L, 220L)
                setSound(soundUri, audioAttrs)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    const val CHANNEL_ID_ALERTS = "mera_sukoon_alerts_v2"
    const val CHANNEL_NAME_ALERTS = "Mera Sukoon Alerts"

    fun ensureAlertsNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appContext = context.applicationContext
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID_ALERTS) != null) return

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID_ALERTS,
                CHANNEL_NAME_ALERTS,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Instant alerts for story likes, replies, post likes, and follow requests."
                enableVibration(true)
                enableLights(true)
                vibrationPattern = longArrayOf(0L, 140L, 100L, 220L)
                setSound(soundUri, audioAttrs)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    const val CHANNEL_ID_HOST_SERVICE = "mera_sukoon_host_service"
    const val CHANNEL_NAME_HOST_SERVICE = "Official Host Background Status"
    const val CHANNEL_ID_OWNER_ESCALATIONS = "mera_sukoon_owner_escalations_v2"
    const val CHANNEL_NAME_OWNER_ESCALATIONS = "Urgent Listener Escalations"
    const val OWNER_ESCALATION_VIBRATION_MS = 400L

    private val escalationDedupLock = Any()

    fun ensureHostServiceChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appContext = context.applicationContext
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID_HOST_SERVICE) != null) return

            val channel = NotificationChannel(
                CHANNEL_ID_HOST_SERVICE,
                CHANNEL_NAME_HOST_SERVICE,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Low-profile status notification showing Mera Sukoon Host alert monitoring is active."
                enableVibration(false)
                setSound(null, null)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun ensureOwnerEscalationsChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appContext = context.applicationContext
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID_OWNER_ESCALATIONS) != null) return

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID_OWNER_ESCALATIONS,
                CHANNEL_NAME_OWNER_ESCALATIONS,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Immediate sound and vibration alerts when a Listener chat escalates after 20 seconds."
                enableVibration(true)
                enableLights(true)
                vibrationPattern = longArrayOf(0L, OWNER_ESCALATION_VIBRATION_MS, 180L, OWNER_ESCALATION_VIBRATION_MS, 180L, 350L)
                setSound(soundUri, audioAttrs)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun buildHostServiceNotification(context: Context): android.app.Notification {
        val appContext = context.applicationContext
        ensureHostServiceChannel(appContext)
        val openAppIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIF_TYPE, TYPE_NOTIFICATIONS_CENTER)
        }
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            "owner_host_service".hashCode(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val iconRes = resolveNotificationIconRes(appContext)
        return NotificationCompat.Builder(appContext, CHANNEL_ID_HOST_SERVICE)
            .setSmallIcon(iconRes)
            .setContentTitle("Mera Sukoon Host Active")
            .setContentText("Monitoring 20-second Listener escalations")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .build()
    }

    fun showOwnerEscalationNotification(
        context: Context,
        ownerUid: String,
        escalationId: String,
        title: String,
        body: String
    ): Boolean {
        if (escalationId.isBlank()) return false
        val appContext = context.applicationContext
        if (!hasNotificationPermission(appContext)) return false
        val prefs = ThemePreferences(appContext)
        val bucketKey = "${ownerUid.ifBlank { "owner" }}_esc"
        synchronized(escalationDedupLock) {
            val alerted = prefs.getAlertedNotificationIds(bucketKey)
            if (escalationId in alerted) return false
            prefs.markNotificationAlerted(bucketKey, escalationId)
        }
        ensureOwnerEscalationsChannel(appContext)

        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIF_TYPE, TYPE_NOTIFICATIONS_CENTER)
        }
        val requestCode = ("owner_esc_$escalationId").hashCode()
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val iconRes = resolveNotificationIconRes(appContext)
        val largeBitmap = runCatching { BitmapFactory.decodeResource(appContext.resources, iconRes) }.getOrNull()

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID_OWNER_ESCALATIONS)
            .setSmallIcon(iconRes)
            .apply { if (largeBitmap != null) setLargeIcon(largeBitmap) }
            .setContentTitle(title.ifBlank { "🔔 Urgent Listener Escalation (20s)" })
            .setContentText(body.ifBlank { "A user needs Official Host attention right now." })
            .setStyle(NotificationCompat.BigTextStyle().bigText(body.ifBlank { "A user needs Official Host attention right now." }))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(soundUri)
            .setVibrate(longArrayOf(0L, OWNER_ESCALATION_VIBRATION_MS, 180L, OWNER_ESCALATION_VIBRATION_MS, 180L, 350L))
            .setDefaults(NotificationCompat.DEFAULT_LIGHTS)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            triggerStrongHeartbeatVibration(appContext)
            NotificationManagerCompat.from(appContext).notify(requestCode, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun parseDeepLink(intent: Intent?): NotificationDeepLink? {
        if (intent == null) return null
        return when (intent.getStringExtra(EXTRA_NOTIF_TYPE)) {
            TYPE_PRIVATE_CHAT -> {
                val chatId = intent.getStringExtra(EXTRA_CHAT_ID).orEmpty()
                val friendId = intent.getStringExtra(EXTRA_FRIEND_ID).orEmpty()
                if (chatId.isBlank() || friendId.isBlank()) return null
                NotificationDeepLink.PrivateChat(
                    chatId = chatId,
                    friendId = friendId,
                    friendName = intent.getStringExtra(EXTRA_FRIEND_NAME).orEmpty().ifBlank { "Dost" },
                    friendAvatarIndex = intent.getLongExtra(EXTRA_FRIEND_AVATAR, 0L),
                    friendUniqueId = intent.getStringExtra(EXTRA_FRIEND_UNIQUE).orEmpty().ifBlank { "#SUK0000" }
                )
            }
            TYPE_FOLLOW_REQUEST -> NotificationDeepLink.FollowRequests
            TYPE_NOTIFICATIONS_CENTER -> NotificationDeepLink.NotificationsCenter
            TYPE_GUPSHUP_ROOM -> NotificationDeepLink.GupShupRoom
            else -> null
        }
    }

    fun clearDeepLinkExtras(intent: Intent?) {
        intent?.removeExtra(EXTRA_NOTIF_TYPE)
        intent?.removeExtra(EXTRA_CHAT_ID)
        intent?.removeExtra(EXTRA_FRIEND_ID)
        intent?.removeExtra(EXTRA_FRIEND_NAME)
        intent?.removeExtra(EXTRA_FRIEND_AVATAR)
        intent?.removeExtra(EXTRA_FRIEND_UNIQUE)
    }

    private fun resolveNotificationIconRes(context: Context): Int {
        val customLogoId = context.resources.getIdentifier("app_logo", "drawable", context.packageName)
        return if (customLogoId != 0) customLogoId else R.mipmap.ic_launcher
    }

    fun showPrivateMessageNotification(
        context: Context,
        chatId: String,
        friendId: String,
        senderName: String,
        senderUniqueId: String,
        friendAvatarIndex: Long,
        rawPreview: String
    ) {
        val appContext = context.applicationContext
        if (!ThemePreferences(appContext).isNotificationsEnabledNow()) return
        if (!hasNotificationPermission(appContext)) return
        ensureNotificationChannel(appContext)

        val preview = when {
            rawPreview.startsWith("🎤 Voice message", ignoreCase = true) ||
                rawPreview.contains("Voice message", ignoreCase = true) && rawPreview.contains("🎤") -> {
                "New Voice Message 🎙️"
            }
            else -> rawPreview.ifBlank { "Naya message aaya hai 💬" }
        }

        val title = if (senderUniqueId.isNotBlank()) "$senderName ($senderUniqueId)" else senderName.ifBlank { "Dost" }
        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIF_TYPE, TYPE_PRIVATE_CHAT)
            putExtra(EXTRA_CHAT_ID, chatId)
            putExtra(EXTRA_FRIEND_ID, friendId)
            putExtra(EXTRA_FRIEND_NAME, senderName.ifBlank { "Dost" })
            putExtra(EXTRA_FRIEND_AVATAR, friendAvatarIndex)
            putExtra(EXTRA_FRIEND_UNIQUE, senderUniqueId)
        }
        val requestCode = ("chat_$chatId").hashCode()
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val iconRes = resolveNotificationIconRes(appContext)
        val largeBitmap = runCatching { BitmapFactory.decodeResource(appContext.resources, iconRes) }.getOrNull()

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(iconRes)
            .apply { if (largeBitmap != null) setLargeIcon(largeBitmap) }
            .setContentTitle(title)
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(preview))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setContentIntent(pendingIntent)
            .build()

        try {
            triggerStrongHeartbeatVibration(appContext)
            NotificationManagerCompat.from(appContext).notify(requestCode, notification)
        } catch (_: SecurityException) {
            // Ignored gracefully if permission was revoked at runtime
        }
    }

    fun showFollowRequestNotification(
        context: Context,
        pairId: String,
        requesterName: String,
        requesterUniqueId: String
    ) {
        val appContext = context.applicationContext
        if (!ThemePreferences(appContext).isNotificationsEnabledNow()) return
        if (!hasNotificationPermission(appContext)) return
        ensureNotificationChannel(appContext)

        val title = if (requesterUniqueId.isNotBlank()) {
            "$requesterName ($requesterUniqueId)"
        } else {
            requesterName.ifBlank { "New Dost" }
        }
        val preview = "Sent you a Follow Request 💚"

        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIF_TYPE, TYPE_FOLLOW_REQUEST)
        }
        val requestCode = ("req_$pairId").hashCode()
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val iconRes = resolveNotificationIconRes(appContext)
        val largeBitmap = runCatching { BitmapFactory.decodeResource(appContext.resources, iconRes) }.getOrNull()

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(iconRes)
            .apply { if (largeBitmap != null) setLargeIcon(largeBitmap) }
            .setContentTitle(title)
            .setContentText(preview)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            triggerStrongHeartbeatVibration(appContext)
            NotificationManagerCompat.from(appContext).notify(requestCode, notification)
        } catch (_: SecurityException) {
            // Ignored gracefully if permission was revoked at runtime
        }
    }

    fun showGeneralAlertNotification(
        context: Context,
        notifId: String,
        title: String,
        body: String
    ) {
        val appContext = context.applicationContext
        if (!ThemePreferences(appContext).isNotificationsEnabledNow()) return
        if (!hasNotificationPermission(appContext)) return
        ensureAlertsNotificationChannel(appContext)

        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIF_TYPE, TYPE_NOTIFICATIONS_CENTER)
        }
        val requestCode = notifId.hashCode()
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val iconRes = resolveNotificationIconRes(appContext)
        val largeBitmap = runCatching { BitmapFactory.decodeResource(appContext.resources, iconRes) }.getOrNull()

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID_ALERTS)
            .setSmallIcon(iconRes)
            .apply { if (largeBitmap != null) setLargeIcon(largeBitmap) }
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            triggerStrongHeartbeatVibration(appContext)
            NotificationManagerCompat.from(appContext).notify(requestCode, notification)
        } catch (_: SecurityException) {
            // Ignored gracefully
        }
    }

    fun ensureAntakshariChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appContext = context.applicationContext
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID_ANTAKSHARI) != null) return

            val soundUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID_ANTAKSHARI,
                CHANNEL_NAME_ANTAKSHARI,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Daily reminders for live Antakshari rounds in GupShup Room."
                enableVibration(true)
                enableLights(true)
                vibrationPattern = longArrayOf(0L, 120L, 80L, 160L)
                setSound(soundUri, audioAttrs)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun showAntakshariReminderNotification(
        context: Context,
        slotId: String,
        title: String,
        body: String
    ) {
        val appContext = context.applicationContext
        if (!ThemePreferences(appContext).isNotificationsEnabledNow()) return
        if (!hasNotificationPermission(appContext)) return
        ensureAntakshariChannel(appContext)

        val tapIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIF_TYPE, TYPE_GUPSHUP_ROOM)
        }
        val requestCode = ("antakshari_$slotId").hashCode()
        val pendingIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val iconRes = resolveNotificationIconRes(appContext)
        val largeBitmap = runCatching { BitmapFactory.decodeResource(appContext.resources, iconRes) }.getOrNull()

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID_ANTAKSHARI)
            .setSmallIcon(iconRes)
            .apply { if (largeBitmap != null) setLargeIcon(largeBitmap) }
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(requestCode, notification)
        } catch (_: SecurityException) {
            // Ignored gracefully if permission was revoked at runtime
        }
    }

    fun ensureCallsNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val appContext = context.applicationContext
            val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (manager.getNotificationChannel(CHANNEL_ID_CALLS) != null) return

            val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val channel = NotificationChannel(
                CHANNEL_ID_CALLS,
                CHANNEL_NAME_CALLS,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time incoming 1-to-1 audio and video calls."
                enableVibration(true)
                enableLights(true)
                vibrationPattern = longArrayOf(0L, 600L, 400L, 600L, 400L, 600L)
                setSound(ringtoneUri, audioAttrs)
                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun showIncomingCallNotification(
        context: Context,
        callId: String,
        callerName: String,
        callType: String
    ) {
        if (callId.isBlank()) return
        val appContext = context.applicationContext
        if (!hasNotificationPermission(appContext)) return
        ensureCallsNotificationChannel(appContext)

        val fullScreenIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_NOTIF_TYPE, TYPE_INCOMING_CALL)
            putExtra(EXTRA_CALL_ID, callId)
        }
        val requestCode = ("incoming_call_$callId").hashCode()
        val fullScreenPendingIntent = PendingIntent.getActivity(
            appContext,
            requestCode,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isVideo = callType == "video"
        val title = callerName.ifBlank { "Dost" }
        val body = if (isVideo) "Incoming Video Call..." else "Incoming Audio Call..."
        val ringtoneUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val iconRes = resolveNotificationIconRes(appContext)
        val largeBitmap = runCatching { BitmapFactory.decodeResource(appContext.resources, iconRes) }.getOrNull()

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID_CALLS)
            .setSmallIcon(iconRes)
            .apply { if (largeBitmap != null) setLargeIcon(largeBitmap) }
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSound(ringtoneUri)
            .setVibrate(longArrayOf(0L, 600L, 400L, 600L, 400L, 600L))
            .setOngoing(true)
            .setAutoCancel(true)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .build()

        try {
            NotificationManagerCompat.from(appContext).notify(requestCode, notification)
        } catch (_: SecurityException) {
            // Ignored gracefully if permission was revoked at runtime
        }
    }

    fun dismissIncomingCallNotification(context: Context, callId: String) {
        if (callId.isBlank()) return
        runCatching {
            NotificationManagerCompat.from(context.applicationContext)
                .cancel(("incoming_call_$callId").hashCode())
        }
    }
}

