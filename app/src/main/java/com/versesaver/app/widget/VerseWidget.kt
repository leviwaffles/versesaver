package com.versesaver.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.versesaver.app.MainActivity
import com.versesaver.app.R
import com.versesaver.app.data.AppDatabase
import com.versesaver.app.data.LauncherAccent
import com.versesaver.app.data.SettingsRepository
import com.versesaver.app.data.VerseOfDay
import com.versesaver.app.reminders.Reminders
import com.versesaver.app.share.CardLook
import com.versesaver.app.share.CardSize
import com.versesaver.app.share.CardStyle
import com.versesaver.app.share.ShareSetups
import com.versesaver.app.share.ShareVerse
import com.versesaver.app.share.VerseImage
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The home screen widget: the verse for today as a card, in plain Paper or Night or one of the saved setups. */
class VerseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = run(context) { c -> ids.forEach { VerseWidgets.update(c, it) }; VerseWidgets.scheduleMidnight(c) }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = run(context) { VerseWidgets.update(it, id) }
    override fun onDeleted(context: Context, ids: IntArray) = ids.forEach { VerseWidgets.forget(context, it) }

    private fun run(context: Context, work: suspend (Context) -> Unit) {
        val pending = goAsync()
        val app = context.applicationContext
        VerseWidgets.scope.launch { try { work(app) } catch (e: Exception) { } finally { pending.finish() } }
    }
}

object VerseWidgets {
    const val AUTO = "auto"   // Paper by day, Night with the phone's dark mode
    const val PAPER = "paper"
    const val NIGHT = "night"
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private fun prefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)
    /** [AUTO], [PAPER], [NIGHT] or a setup's id. */
    fun choice(c: Context, id: Int): String = prefs(c).getString("look$id", AUTO) ?: AUTO
    fun choose(c: Context, id: Int, choice: String) = prefs(c).edit().putString("look$id", choice).apply()
    fun forget(c: Context, id: Int) = prefs(c).edit().remove("look$id").apply()

    private fun ids(c: Context): IntArray = AppWidgetManager.getInstance(c).getAppWidgetIds(ComponentName(c, VerseWidget::class.java))

    /** Redraws every widget, if there are any (after leaving the app, and at midnight). */
    fun refresh(context: Context) {
        val c = context.applicationContext
        try { if (ids(c).isEmpty()) return } catch (e: Exception) { return }
        scope.launch { updateAll(c) }
    }

    suspend fun updateAll(c: Context) { ids(c).forEach { try { update(c, it) } catch (e: Exception) { } } }

    suspend fun update(c: Context, id: Int) {
        val manager = AppWidgetManager.getInstance(c)
        val verse = VerseOfDay.pick(AppDatabase.get(c).extrasDao().allVerses().sortedBy { it.id }, LocalDate.now().toEpochDay())
        val shown = if (verse != null) ShareVerse(verse.reference, verse.text, verse.translation) else VerseOfDay.WELCOME
        val settings = SettingsRepository(c)
        val accent = ((if (settings.matchLauncher.first()) LauncherAccent.refresh(c) else null) ?: settings.accentColor.first()).toArgb()
        val wh = pixels(c, manager.getAppWidgetOptions(id))
        val pick = choice(c, id)
        val setup = if (pick in listOf(AUTO, PAPER, NIGHT)) null else ShareSetups.all(c).firstOrNull { it.id == pick }
        val bitmap = if (setup != null) {
            val style = runCatching { CardStyle.valueOf(setup.prefs.style) }.getOrDefault(CardStyle.PAPER)
            val picture = if (style == CardStyle.ART || style == CardStyle.PHOTO) ShareSetups.loadPicture(c, setup.id) else null
            // The museum's credit is too small to read here; it's on the cards that are sent.
            VerseImage.render(c, shown, style, CardSize.SQUARE, setup.prefs.showTranslation, false, accent, look = CardLook.fromJson(setup.prefs.look).copy(artCredit = ""), photo = picture, art = picture, exact = wh)
        } else {
            val dark = pick == NIGHT || (pick == AUTO && c.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
            VerseImage.render(c, shown, if (dark) CardStyle.NIGHT else CardStyle.PAPER, CardSize.SQUARE, true, false, accent, look = CardLook(margin = 0.06f), exact = wh)
        }
        val views = RemoteViews(c.packageName, R.layout.widget_verse).apply {
            setImageViewBitmap(R.id.widget_image, bitmap)
            setContentDescription(R.id.widget_image, "${shown.text} ${shown.reference}")
            val open = Intent(c, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                if (verse != null) { putExtra(Reminders.EXTRA_OPEN, Reminders.OPEN_VERSE); putExtra(Reminders.EXTRA_VERSE_ID, verse.id) }
            }
            setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(c, 9000 + id, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        manager.updateAppWidget(id, views)
    }

    /** The widget's size upright, in pixels, kept small enough for the launcher to accept. */
    private fun pixels(c: Context, o: Bundle): Pair<Int, Int> {
        val d = c.resources.displayMetrics.density
        val w = max(110, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300)) * d
        val h = max(60, o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 150)) * d
        val k = min(1f, 1080f / max(w, h))
        return (w * k).roundToInt() to (h * k).roundToInt()
    }

    /** The next redraw, just after midnight, when the verse changes. */
    fun scheduleMidnight(c: Context) {
        val now = LocalDateTime.now()
        val wait = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay().plusMinutes(1)).toMillis()
        WorkManager.getInstance(c).enqueueUniqueWork(
            "widget-midnight", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<MidnightWorker>().setInitialDelay(wait, TimeUnit.MILLISECONDS).build()
        )
    }

    class MidnightWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
        override suspend fun doWork(): Result {
            updateAll(applicationContext)
            if (ids(applicationContext).isNotEmpty()) scheduleMidnight(applicationContext)
            return Result.success()
        }
    }
}
