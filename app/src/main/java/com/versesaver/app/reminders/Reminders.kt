package com.versesaver.app.reminders

import android.Manifest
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
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.versesaver.app.MainActivity
import com.versesaver.app.R
import com.versesaver.app.data.AppDatabase
import com.versesaver.app.data.DailyPrayers
import com.versesaver.app.data.LastSunday
import com.versesaver.app.data.SettingsRepository
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first

/**
 * Optional reminders: today's prayers (daily) and a line from last Sunday's note (weekly).
 * Each is a one-time WorkManager job for the next reminder time that schedules the next one when
 * it runs. Nothing is posted (and nothing crashes) when notifications aren't allowed.
 */
object Reminders {
    const val CHANNEL = "reminders"
    private const val DAILY_WORK = "daily-prayers-reminder"
    private const val SUNDAY_WORK = "last-sunday-reminder"
    private const val DAILY_ID = 101
    private const val SUNDAY_ID = 102

    /** Extras on the activity intent that a notification opens. */
    const val EXTRA_OPEN = "open"
    const val OPEN_TODAY = "today"
    const val OPEN_NOTE = "note"
    const val OPEN_VERSE = "verse"
    const val EXTRA_VERSE_ID = "verseId"
    const val EXTRA_NOTE_ID = "noteId"
    const val EXTRA_FIND = "find"
    const val EXTRA_HIT = "hit"

    fun createChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Daily prayers and a look back at Sunday's sermon"
            }
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    fun canNotify(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Schedules (or cancels) both reminders to match the current settings. Safe to call any time. */
    suspend fun sync(context: Context) {
        val settings = SettingsRepository(context)
        val daily = settings.daily.first()
        val sunday = settings.lastSunday.first()
        val wm = WorkManager.getInstance(context)
        if (daily.reminderOn) scheduleNext<DailyPrayerWorker>(context, DAILY_WORK, nextDaily(daily.reminderMinutes))
        else wm.cancelUniqueWork(DAILY_WORK)
        if (sunday.notifyOn) scheduleNext<LastSundayWorker>(context, SUNDAY_WORK, nextWeekly(sunday.dayOfWeek, sunday.minutes))
        else wm.cancelUniqueWork(SUNDAY_WORK)
    }

    private inline fun <reified W : androidx.work.ListenableWorker> scheduleNext(context: Context, name: String, at: LocalDateTime) {
        val delay = java.time.Duration.between(LocalDateTime.now(), at).toMillis().coerceAtLeast(0)
        val request = OneTimeWorkRequestBuilder<W>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, ExistingWorkPolicy.REPLACE, request)
    }

    /** The next time today or tomorrow at [minutes] after midnight. */
    fun nextDaily(minutes: Int, now: LocalDateTime = LocalDateTime.now()): LocalDateTime {
        val today = now.toLocalDate().atStartOfDay().plusMinutes(minutes.toLong())
        return if (today.isAfter(now.plusSeconds(30))) today else today.plusDays(1)
    }

    /** The next [dayOfWeek] (1 = Monday) at [minutes] after midnight. */
    fun nextWeekly(dayOfWeek: Int, minutes: Int, now: LocalDateTime = LocalDateTime.now()): LocalDateTime {
        val day = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.of(dayOfWeek)))
        val at = day.atStartOfDay().plusMinutes(minutes.toLong())
        return if (at.isAfter(now.plusSeconds(30))) at else at.plusWeeks(1)
    }

    private fun openIntent(context: Context, requestCode: Int, fill: Intent.() -> Unit): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            fill()
        }
        return PendingIntent.getActivity(context, requestCode, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    @android.annotation.SuppressLint("MissingPermission") // checked by canNotify
    private fun post(context: Context, id: Int, title: String, text: String, intent: PendingIntent) {
        if (!canNotify(context)) return
        createChannel(context)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_verse)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        try { NotificationManagerCompat.from(context).notify(id, n) } catch (e: SecurityException) { }
    }

    /** "Today's prayers · 5 to pray", opening Today. */
    class DailyPrayerWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val ctx = applicationContext
            try {
                val ids = DailyPrayers.ensurePick(ctx)
                val prayed = AppDatabase.get(ctx).extrasDao().observePrayedOn(DailyPrayers.today()).first().toSet()
                val left = ids.count { it !in prayed }
                if (left > 0) {
                    post(ctx, DAILY_ID, "Today's prayers", "Today's prayers · $left to pray",
                        openIntent(ctx, DAILY_ID) { putExtra(EXTRA_OPEN, OPEN_TODAY) })
                }
            } finally {
                sync(ctx) // the next one
            }
            return Result.success()
        }
    }

    /** "From Sunday: ..." with the day's highlight line, opening the note at that line. */
    class LastSundayWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            val ctx = applicationContext
            try {
                val today = LocalDate.now().toEpochDay()
                val (from, to) = LastSunday.window(today)
                val note = AppDatabase.get(ctx).extrasDao().observeRecentNote(from, to).first()
                val h = note?.let { LastSunday.highlight(it, today) }
                if (h != null) {
                    post(ctx, SUNDAY_ID, h.noteTitle, "From Sunday: ${h.text}",
                        openIntent(ctx, SUNDAY_ID) {
                            putExtra(EXTRA_OPEN, OPEN_NOTE); putExtra(EXTRA_NOTE_ID, h.noteId)
                            putExtra(EXTRA_FIND, h.find); putExtra(EXTRA_HIT, h.hit)
                        })
                }
            } finally {
                sync(ctx)
            }
            return Result.success()
        }
    }
}
