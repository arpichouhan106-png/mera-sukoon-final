package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class AntakshariReminderSlot(
    val id: String,
    val requestCode: Int,
    val hourOfDay: Int,
    val minute: Int,
    val title: String,
    val message: String
)

/**
 * Kept as a safe no-op compatibility shim so any previously enqueued WorkManager jobs
 * from older app builds cannot emit duplicate Antakshari notifications after upgrade.
 */
class AntakshariReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        // Legacy WorkManager jobs are superseded by AlarmManager + AntakshariReminderReceiver.
        return Result.success()
    }

    companion object {
        const val KEY_SLOT_ID = "slot_id"
        const val KEY_TITLE = "title"
        const val KEY_MESSAGE = "message"
    }
}

class AntakshariReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val appContext = context.applicationContext
        val slotId = intent?.getStringExtra(AntakshariReminderScheduler.EXTRA_SLOT_ID).orEmpty()
        val slot = AntakshariReminderScheduler.findSlotById(slotId) ?: return

        val dateKey = AntakshariReminderScheduler.buildDailyShownKey(slot.id)
        if (AntakshariReminderScheduler.markShownIfNotAlready(appContext, slot.id, dateKey)) {
            SukoonNotificationHelper.showAntakshariReminderNotification(
                context = appContext,
                slotId = slot.id,
                title = slot.title,
                body = slot.message
            )
        }

        // Always reschedule this specific slot strictly for the next calendar day.
        AntakshariReminderScheduler.scheduleSingleSlot(
            context = appContext,
            slot = slot,
            forceNextDay = true
        )
    }
}

object AntakshariReminderScheduler {
    const val GUPSHUP_ROOM_ID = "room_gupshup"
    const val GUPSHUP_ROOM_TITLE = "GupShup Room"

    const val EXTRA_SLOT_ID = "extra_antakshari_slot_id"

    private const val PREFS_NAME = "antakshari_reminder_prefs"
    private const val KEY_LAST_SHOWN_PREFIX = "last_shown_"
    private const val WORK_TAG = "antakshari_reminder"

    private val legacyWorkNames = listOf(
        "antakshari_daily_reminder_afternoon_2pm",
        "antakshari_daily_reminder_afternoon_230pm",
        "antakshari_daily_reminder_evening_630pm",
        "antakshari_daily_reminder_night_9pm"
    )

    val dailySlots: List<AntakshariReminderSlot> = listOf(
        AntakshariReminderSlot(
            id = "afternoon_230pm",
            requestCode = 230,
            hourOfDay = 14,
            minute = 30,
            title = "🎤 दोपहर की अंताक्षरी महफ़िल",
            message = "🎤 दोपहर की अंताक्षरी महफ़िल शुरू हो गई है! आ जाओ GupShup Room में, 10 सेकंड में गाना गाओ और बनो Live Winner 🏆"
        ),
        AntakshariReminderSlot(
            id = "evening_630pm",
            requestCode = 630,
            hourOfDay = 18,
            minute = 30,
            title = "☕ शाम की लाइव अंताक्षरी",
            message = "☕ शाम की चाय के साथ लाइव अंताक्षरी शुरू! जल्दी जुड़ें GupShup Room में 🎶"
        ),
        AntakshariReminderSlot(
            id = "night_9pm",
            requestCode = 900,
            hourOfDay = 21,
            minute = 0,
            title = "🌙 रात की खास अंताक्षरी महफ़िल",
            message = "🌙 रात की खास अंताक्षरी महफ़िल शुरू हो गई है! सभी दोस्त रूम में आ चुके हैं, आप भी जुड़ें 🏆"
        )
    )

    fun findSlotById(slotId: String): AntakshariReminderSlot? =
        dailySlots.firstOrNull { it.id == slotId }

    fun buildDailyShownKey(slotId: String, nowMs: Long = System.currentTimeMillis()): String {
        val dateStr = SimpleDateFormat("yyyyMMdd", Locale.US).format(Date(nowMs))
        return "${slotId}_$dateStr"
    }

    internal fun hasShownToday(context: Context, slotId: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dateKey = buildDailyShownKey(slotId, nowMs)
        return prefs.getBoolean(dateKey, false) || prefs.getString("$KEY_LAST_SHOWN_PREFIX$slotId", null) == dateKey
    }

    internal fun markShownIfNotAlready(context: Context, slotId: String, dateKey: String): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastShownKey = "$KEY_LAST_SHOWN_PREFIX$slotId"
        if (prefs.getBoolean(dateKey, false) || prefs.getString(lastShownKey, null) == dateKey) {
            return false
        }
        val editor = prefs.edit()
            .putBoolean(dateKey, true)
            .putString(lastShownKey, dateKey)
        // Clean up older boolean keys for this slot so SharedPreferences stays tiny
        val slotPrefix = "${slotId}_"
        prefs.all.keys
            .filter { it.startsWith(slotPrefix) && it != dateKey }
            .forEach { editor.remove(it) }
        return editor.commit()
    }

    fun scheduleDailyReminders(context: Context) {
        val appContext = context.applicationContext
        cancelLegacyWorkManagerJobs(appContext)
        dailySlots.forEach { slot ->
            scheduleSingleSlot(context = appContext, slot = slot, forceNextDay = false)
        }
    }

    fun scheduleSingleSlot(
        context: Context,
        slot: AntakshariReminderSlot,
        forceNextDay: Boolean = false
    ) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pendingIntent = buildPendingIntent(appContext, slot)

        // Cancel any previously scheduled alarm with this fixed request code first.
        runCatching { alarmManager.cancel(pendingIntent) }

        val nowMs = System.currentTimeMillis()
        val alreadyShownToday = hasShownToday(appContext, slot.id, nowMs)
        val triggerAtMs = computeNextTriggerAtMs(
            nowMs = nowMs,
            hourOfDay = slot.hourOfDay,
            minute = slot.minute,
            forceNextDay = forceNextDay || alreadyShownToday
        )

        runCatching {
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMs,
                pendingIntent
            )
        }.onFailure {
            runCatching {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMs,
                    pendingIntent
                )
            }
        }
    }

    internal fun computeNextTriggerAtMs(
        nowMs: Long,
        hourOfDay: Int,
        minute: Int,
        forceNextDay: Boolean = false
    ): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (forceNextDay || calendar.timeInMillis <= nowMs) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        // Final safety guard in case of unusual clock transitions
        while (calendar.timeInMillis <= nowMs) {
            calendar.add(Calendar.DAY_OF_YEAR, 1)
        }
        return calendar.timeInMillis
    }

    private fun buildPendingIntent(
        context: Context,
        slot: AntakshariReminderSlot
    ): PendingIntent {
        val intent = Intent(context, AntakshariReminderReceiver::class.java).apply {
            action = "com.aistudio.merasukoon.chatdost.ANTAKSHARI_REMINDER_${slot.requestCode}"
            putExtra(EXTRA_SLOT_ID, slot.id)
        }
        return PendingIntent.getBroadcast(
            context,
            slot.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelLegacyWorkManagerJobs(appContext: Context) {
        runCatching {
            val workManager = WorkManager.getInstance(appContext)
            workManager.cancelAllWorkByTag(WORK_TAG)
            legacyWorkNames.forEach { name ->
                workManager.cancelUniqueWork(name)
            }
        }
    }
}
