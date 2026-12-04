package com.versesaver.app.data

import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.flow.first

/**
 * Today's prayer list. It is picked once per day and saved, so it doesn't reshuffle when the app
 * is reopened: pinned prayers (when that's on) plus the prayers prayed least recently, never-prayed
 * ones first. Answered prayers are never picked.
 */
object DailyPrayers {

    fun today(): Long = LocalDate.now().toEpochDay()

    /** Today's picked prayer ids, picking them first if today hasn't been picked yet. */
    suspend fun ensurePick(context: Context, day: Long = today()): List<Long> {
        val settings = SettingsRepository(context)
        val saved = settings.dailyPick.first()
        val open = AppDatabase.get(context).extrasDao().openPrayers().associateBy { it.id }
        if (saved != null && saved.day == day) {
            // Answered or deleted since this morning: they drop out.
            return saved.ids.filter { it in open }
        }
        val ids = choose(context, day, emptySet(), extra = 0)
        settings.setDailyPick(SettingsRepository.DailyPick(day, ids))
        return ids
    }

    /** Adds the next prayer in the rotation to today's list ("Pray another"). Returns false if none is left. */
    suspend fun addAnother(context: Context, day: Long = today()): Boolean {
        val settings = SettingsRepository(context)
        val current = ensurePick(context, day)
        val next = choose(context, day, current.toSet(), extra = 1, onlyExtra = true)
        if (next.isEmpty()) return false
        settings.setDailyPick(SettingsRepository.DailyPick(day, current + next))
        return true
    }

    /** Picks prayers for [day]: pinned (if on) + [count] others, least recently prayed first. */
    private suspend fun choose(context: Context, day: Long, exclude: Set<Long>, extra: Int, onlyExtra: Boolean = false): List<Long> {
        val s = SettingsRepository(context).daily.first()
        val x = AppDatabase.get(context).extrasDao()
        val stats = x.prayerStats().associateBy { it.prayerId }
        val open = x.openPrayers().filter { it.id !in exclude }
            .filter { s.categoryIds == null || it.categoryId in s.categoryIds }
        val pinned = if (s.includePinned && !onlyExtra) open.filter { it.pinned } else emptyList()
        val rest = open.filter { it !in pinned }
            .sortedWith(
                compareBy<PrayerItem>({ stats[it.id]?.lastDay != null }, { stats[it.id]?.lastDay ?: Long.MIN_VALUE }, { it.createdAt }, { it.id })
            )
        val take = if (onlyExtra) extra else s.count
        return (pinned + rest.take(take)).map { it.id }
    }
}
