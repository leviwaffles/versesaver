package com.versesaver.app.data

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.versesaver.app.ui.theme.DefaultAccent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Saves the accent color and the landing-page quick notes so they survive restarts. */
class SettingsRepository(private val context: Context) {
    // New key name on purpose: the old pink "primary color" setting is retired and ignored.
    private val accentKey = intPreferencesKey("accent_color")
    private val landingKey = stringPreferencesKey("landing_notes_html")
    // Old on/off switch (before 2.18). No longer read; "appearance" replaced it.
    private val darkKey = booleanPreferencesKey("dark_mode")
    private val appearanceKey = stringPreferencesKey("appearance")
    private val toolbarKey = stringPreferencesKey("typing_toolbar")
    private val matchLauncherKey = booleanPreferencesKey("match_launcher_accent")
    private val secondaryKey = intPreferencesKey("secondary_accent_color")
    private val translationKey = stringPreferencesKey("bible_translation")
    private val apiKeyKey = stringPreferencesKey("api_bible_key")
    private val apiBiblesKey = stringPreferencesKey("api_bible_bibles")
    private val yvKeyKey = stringPreferencesKey("youversion_key")
    private val yvNivKey = booleanPreferencesKey("youversion_niv")
    private val installIdKey = stringPreferencesKey("install_id")

    val accentColor: Flow<Color> = context.settingsStore.data.map { prefs ->
        prefs[accentKey]?.let { Color(it) } ?: DefaultAccent
    }

    suspend fun setAccentColor(color: Color) {
        context.settingsStore.edit { it[accentKey] = color.toArgb() }
    }

    suspend fun resetAccentColor() {
        context.settingsStore.edit { it.remove(accentKey) }
    }

    /** true (default) = use Themed Launcher's accent when it's available, instead of the picked one. */
    val matchLauncher: Flow<Boolean> = context.settingsStore.data.map { it[matchLauncherKey] ?: true }

    suspend fun setMatchLauncher(enabled: Boolean) {
        context.settingsStore.edit { it[matchLauncherKey] = enabled }
    }

    /** Secondary accent for highlights; null = same as the main accent. */
    val secondaryAccent: Flow<Color?> = context.settingsStore.data.map { prefs -> prefs[secondaryKey]?.let { Color(it) } }

    suspend fun setSecondaryAccent(color: Color?) {
        context.settingsStore.edit { if (color == null) it.remove(secondaryKey) else it[secondaryKey] = color.toArgb() }
    }

    /** Translation used to look verses up (stars in notes, "Fill verse"). */
    val translation: Flow<String> = context.settingsStore.data.map { it[translationKey] ?: DEFAULT_TRANSLATION }

    suspend fun setTranslation(id: String) {
        context.settingsStore.edit { it[translationKey] = id }
    }

    /** Your API.Bible key ("" = none). Kept only in this app's private settings. */
    val apiBibleKey: Flow<String> = context.settingsStore.data.map { it[apiKeyKey] ?: "" }

    suspend fun setApiBibleKey(key: String) {
        context.settingsStore.edit { it[apiKeyKey] = key.trim() }
    }

    /** Translations you added from API.Bible (e.g. NIV). */
    val apiBibles: Flow<List<Translation>> = context.settingsStore.data.map { prefs ->
        val json = prefs[apiBiblesKey] ?: return@map emptyList()
        try {
            val arr = org.json.JSONArray(json)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                Translation(o.getString("abbr"), o.getString("name"), o.getString("id"))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** YouVersion key, NIV on/off, and this install's random id (YouVersion asks apps to send one). */
    data class YouVersionSettings(val key: String, val niv: Boolean, val installId: String)

    val youVersion: Flow<YouVersionSettings> = context.settingsStore.data.map { prefs ->
        YouVersionSettings(prefs[yvKeyKey] ?: "", prefs[yvNivKey] ?: false, prefs[installIdKey] ?: "")
    }

    suspend fun setYouVersion(key: String, niv: Boolean) {
        context.settingsStore.edit {
            it[yvKeyKey] = key.trim()
            it[yvNivKey] = niv
            if (it[installIdKey].isNullOrEmpty()) it[installIdKey] = java.util.UUID.randomUUID().toString()
        }
    }

    /** This install's random id, made the first time it's needed. */
    suspend fun installId(): String {
        var id = ""
        context.settingsStore.edit {
            id = it[installIdKey] ?: java.util.UUID.randomUUID().toString().also { new -> it[installIdKey] = new }
        }
        return id
    }

    suspend fun setApiBibles(list: List<Translation>) {
        val arr = org.json.JSONArray()
        list.forEach { t ->
            arr.put(org.json.JSONObject().put("abbr", t.id).put("name", t.name).put("id", t.apiBibleId))
        }
        context.settingsStore.edit { it[apiBiblesKey] = arr.toString() }
    }

    /** "system" (follow the phone, the default), "light" or "dark". */
    val appearance: Flow<String> = context.settingsStore.data.map { it[appearanceKey] ?: "system" }

    suspend fun setAppearance(value: String) {
        context.settingsStore.edit { it[appearanceKey] = value }
    }

    /** The bar above the keyboard: "all" (every tool, the default) or "smart" (tools for where the cursor is). */
    val toolbarStyle: Flow<String> = context.settingsStore.data.map { it[toolbarKey] ?: "all" }

    suspend fun setToolbarStyle(value: String) {
        context.settingsStore.edit { it[toolbarKey] = value }
    }

    /** Rich-text (HTML) content of the landing page box. */
    val landingHtml: Flow<String> = context.settingsStore.data.map { it[landingKey] ?: "" }

    suspend fun setLandingHtml(html: String) {
        context.settingsStore.edit { it[landingKey] = html }
    }

    // ----- Daily prayers -----
    private val dailyCountKey = intPreferencesKey("daily_count")
    private val dailyCatsKey = stringPreferencesKey("daily_categories") // "" or missing = all
    private val dailyPinnedKey = booleanPreferencesKey("daily_include_pinned")
    private val dailyRemindKey = booleanPreferencesKey("daily_reminder_on")
    private val dailyRemindAtKey = intPreferencesKey("daily_reminder_minutes")
    private val dailyPickDayKey = longPreferencesKey("daily_pick_day")
    private val dailyPickIdsKey = stringPreferencesKey("daily_pick_ids")

    /** [categoryIds] null = every category. Reminder time is minutes after midnight. */
    data class DailySettings(
        val count: Int = 5,
        val categoryIds: Set<Long>? = null,
        val includePinned: Boolean = true,
        val reminderOn: Boolean = false,
        val reminderMinutes: Int = 8 * 60
    )

    val daily: Flow<DailySettings> = context.settingsStore.data.map { p ->
        DailySettings(
            count = p[dailyCountKey] ?: 5,
            categoryIds = p[dailyCatsKey]?.takeIf { it.isNotBlank() }?.split(",")?.mapNotNull { it.toLongOrNull() }?.toSet(),
            includePinned = p[dailyPinnedKey] ?: true,
            reminderOn = p[dailyRemindKey] ?: false,
            reminderMinutes = p[dailyRemindAtKey] ?: 8 * 60
        )
    }

    suspend fun setDaily(s: DailySettings) {
        context.settingsStore.edit {
            it[dailyCountKey] = s.count.coerceIn(1, 15)
            it[dailyCatsKey] = s.categoryIds?.joinToString(",") ?: ""
            it[dailyPinnedKey] = s.includePinned
            it[dailyRemindKey] = s.reminderOn
            it[dailyRemindAtKey] = s.reminderMinutes
        }
    }

    /** Today's picked prayers: chosen once per day and kept, so the list doesn't reshuffle. */
    data class DailyPick(val day: Long, val ids: List<Long>)

    val dailyPick: Flow<DailyPick?> = context.settingsStore.data.map { p ->
        val day = p[dailyPickDayKey] ?: return@map null
        DailyPick(day, p[dailyPickIdsKey].orEmpty().split(",").mapNotNull { it.toLongOrNull() })
    }

    suspend fun setDailyPick(pick: DailyPick) {
        context.settingsStore.edit {
            it[dailyPickDayKey] = pick.day
            it[dailyPickIdsKey] = pick.ids.joinToString(",")
        }
    }

    // ----- Last Sunday -----
    private val lsNotifyKey = booleanPreferencesKey("last_sunday_notify")
    private val lsDayKey = intPreferencesKey("last_sunday_day")          // 1 = Monday ... 7 = Sunday
    private val lsAtKey = intPreferencesKey("last_sunday_minutes")
    private val lsHiddenKey = longPreferencesKey("last_sunday_hidden_note")

    data class LastSundaySettings(
        val notifyOn: Boolean = false,
        val dayOfWeek: Int = 3,           // Wednesday
        val minutes: Int = 19 * 60,       // 7:00 PM
        val hiddenNoteId: Long = 0
    )

    val lastSunday: Flow<LastSundaySettings> = context.settingsStore.data.map { p ->
        LastSundaySettings(p[lsNotifyKey] ?: false, p[lsDayKey] ?: 3, p[lsAtKey] ?: 19 * 60, p[lsHiddenKey] ?: 0)
    }

    suspend fun setLastSunday(s: LastSundaySettings) {
        context.settingsStore.edit {
            it[lsNotifyKey] = s.notifyOn
            it[lsDayKey] = s.dayOfWeek.coerceIn(1, 7)
            it[lsAtKey] = s.minutes
            it[lsHiddenKey] = s.hiddenNoteId
        }
    }

    // ----- Backups -----
    private val lastBackupKey = longPreferencesKey("last_backup_millis")
    val lastBackup: Flow<Long?> = context.settingsStore.data.map { it[lastBackupKey] }
    suspend fun setLastBackup(millis: Long) { context.settingsStore.edit { it[lastBackupKey] = millis } }

    // ----- Share-as-image defaults -----
    private val shareStyleKey = stringPreferencesKey("share_style")
    private val shareSizeKey = stringPreferencesKey("share_size")
    private val shareTrKey = booleanPreferencesKey("share_show_translation")
    private val shareMarkKey = booleanPreferencesKey("share_show_mark")
    private val shareLookKey = stringPreferencesKey("share_look")

    /** [look] is the background and text settings as JSON (see share/CardLook). */
    data class SharePrefs(
        val style: String = "PAPER", val size: String = "SQUARE", val showTranslation: Boolean = true,
        val showMark: Boolean = false, val look: String = ""
    )

    val sharePrefs: Flow<SharePrefs> = context.settingsStore.data.map { p ->
        SharePrefs(p[shareStyleKey] ?: "PAPER", p[shareSizeKey] ?: "SQUARE", p[shareTrKey] ?: true, p[shareMarkKey] ?: false, p[shareLookKey] ?: "")
    }

    suspend fun setSharePrefs(s: SharePrefs) {
        context.settingsStore.edit {
            it[shareStyleKey] = s.style; it[shareSizeKey] = s.size
            it[shareTrKey] = s.showTranslation; it[shareMarkKey] = s.showMark
            it[shareLookKey] = s.look
        }
    }

    // ----- Settings in a backup (never the API keys) -----
    private val backupInts = listOf(accentKey, secondaryKey, dailyCountKey, dailyRemindAtKey, lsDayKey, lsAtKey)
    private val backupBools = listOf(matchLauncherKey, darkKey, dailyPinnedKey, dailyRemindKey, lsNotifyKey)
    private val backupStrings = listOf(translationKey, dailyCatsKey, appearanceKey, toolbarKey)

    suspend fun exportSettings(): org.json.JSONObject {
        val p = context.settingsStore.data.first()
        val o = org.json.JSONObject()
        backupInts.forEach { k -> p[k]?.let { o.put(k.name, it) } }
        backupBools.forEach { k -> p[k]?.let { o.put(k.name, it) } }
        backupStrings.forEach { k -> p[k]?.let { o.put(k.name, it) } }
        return o
    }

    /** Restores settings saved by [exportSettings]. Unknown or missing ones are left as they are. */
    suspend fun importSettings(o: org.json.JSONObject) {
        context.settingsStore.edit { p ->
            backupInts.forEach { k -> if (o.has(k.name)) p[k] = o.getInt(k.name) }
            backupBools.forEach { k -> if (o.has(k.name)) p[k] = o.getBoolean(k.name) }
            backupStrings.forEach { k -> if (o.has(k.name)) p[k] = o.getString(k.name) }
        }
    }

    /** The landing text box, for backups. */
    suspend fun landingHtmlNow(): String = landingHtml.first()
}
