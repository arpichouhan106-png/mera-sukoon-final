package com.example.notifications

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import java.util.Calendar
import java.util.concurrent.TimeUnit

data class AntakshariReminderSlot(
    val id: String,
    val hourOfDay: Int,
    val minute: Int,
    val title: String,
    val message: String
)

class AntakshariReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        val slotId = inputData.getString(KEY_SLOT_ID).orEmpty().ifBlank { "default" }
        val title = inputData.getString(KEY_TITLE).orEmpty().ifBlank { "🎶 Mera Sukoon Antakshari" }
        val body = inputData.getString(KEY_MESSAGE).orEmpty()
        if (body.isNotBlank()) {
            SukoonNotificationHelper.showAntakshariReminderNotification(
                context = applicationContext,
                slotId = slotId,
                title = title,
                body = body
            )
        }
        return Result.success()
    }

    companion object {
        const val KEY_SLOT_ID = "slot_id"
        const val KEY_TITLE = "title"
        const val KEY_MESSAGE = "message"
    }
}

object AntakshariReminderScheduler {
    const val GUPSHUP_ROOM_ID = "room_gupshup"
    const val GUPSHUP_ROOM_TITLE = "GupShup Room"

    private const val WORK_PREFIX = "antakshari_daily_reminder_"

    private val dailySlots = listOf(
        AntakshariReminderSlot(
            id = "afternoon_2pm",
            hourOfDay = 14,
            minute = 0,
            title = "🎤 दोपहर की अंताक्षरी महफ़िल",
            message = "🎤 दोपहर की अंताक्षरी महफ़िल शुरू हो गई है! आ जाओ GupShup Room में, 10 सेकंड में गाना गाओ और बनो Live Winner 🏆"
        ),
        AntakshariReminderSlot(
            id = "evening_630pm",
            hourOfDay = 18,
            minute = 30,
            title = "☕ शाम की लाइव अंताक्षरी",
            message = "☕ शाम की चाय के साथ लाइव अंताक्षरी शुरू! जल्दी जुड़ें GupShup Room में 🎶"
        ),
        AntakshariReminderSlot(
            id = "night_9pm",
            hourOfDay = 21,
            minute = 0,
            title = "🌙 रात की खास अंताक्षरी महफ़िल",
            message = "🌙 रात की खास अंताक्षरी महफ़िल शुरू हो गई है! सभी दोस्त रूम में आ चुके हैं, आप भी जुड़ें 🏆"
        )
    )

    fun scheduleDailyReminders(context: Context) {
        val appContext = context.applicationContext
        val workManager = runCatching { WorkManager.getInstance(appContext) }.getOrNull() ?: return
        val now = Calendar.getInstance()

        dailySlots.forEach { slot ->
            val initialDelayMs = computeDelayUntilNextOccurrenceMs(now, slot.hourOfDay, slot.minute)
            val data = Data.Builder()
                .putString(AntakshariReminderWorker.KEY_SLOT_ID, slot.id)
                .putString(AntakshariReminderWorker.KEY_TITLE, slot.title)
                .putString(AntakshariReminderWorker.KEY_MESSAGE, slot.message)
                .build()

            val request = PeriodicWorkRequestBuilder<AntakshariReminderWorker>(
                repeatInterval = 24L,
                repeatIntervalTimeUnit = TimeUnit.HOURS
            )
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .setInputData(data)
                .addTag("antakshari_reminder")
                .build()

            workManager.enqueueUniquePeriodicWork(
                "$WORK_PREFIX${slot.id}",
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }

    private fun computeDelayUntilNextOccurrenceMs(
        now: Calendar,
        hourOfDay: Int,
        minute: Int
    ): Long {
        val target = (now.clone() as Calendar).apply {
            set(Calendar.HOUR_OF_DAY, hourOfDay)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= now.timeInMillis) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
    }
}
