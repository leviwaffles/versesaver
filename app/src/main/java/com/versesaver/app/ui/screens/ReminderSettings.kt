package com.versesaver.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.versesaver.app.data.SettingsRepository
import com.versesaver.app.reminders.Reminders
import com.versesaver.app.ui.NotesViewModel
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.FieldButton
import com.versesaver.app.ui.components.OptionChip
import com.versesaver.app.ui.components.SwitchRow
import com.versesaver.app.ui.components.accentTextButtonColors
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

/** "8:00 AM" for minutes after midnight. */
private fun timeLabel(minutes: Int): String =
    LocalTime.of(minutes / 60, minutes % 60).format(DateTimeFormatter.ofPattern("h:mm a"))

/**
 * Asks for notification permission (Android 13+) only when a reminder is being turned on.
 * [then] gets true when reminders can be shown.
 */
@Composable
private fun rememberNotificationAsk(then: (Boolean) -> Unit): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> then(granted) }
    return {
        val needs = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (needs) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else then(true)
    }
}

/** Settings > Daily prayers: how many, which categories, pinned every day, and an optional reminder. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DailyPrayerSettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { SettingsRepository(context.applicationContext) }
    val notesVm: NotesViewModel = viewModel()
    val s by repo.daily.collectAsState(initial = null)
    val categories by notesVm.prayerCategories.collectAsStateWithLifecycle()
    var pickTime by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val d = s ?: return

    fun save(next: SettingsRepository.DailySettings) = scope.launch {
        repo.setDaily(next)
        Reminders.sync(context.applicationContext)
    }
    val ask = rememberNotificationAsk { ok -> denied = !ok; save(d.copy(reminderOn = ok)) }

    Text("Daily prayers", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    Text(
        "A few prayers are picked for Today each morning: the ones you've prayed least recently first. Answered prayers are left out.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(12.dp))
    Text("${d.count} ${if (d.count == 1) "prayer" else "prayers"} a day", style = MaterialTheme.typography.bodyMedium)
    Slider(
        value = d.count.toFloat(), onValueChange = { save(d.copy(count = it.toInt())) },
        valueRange = 1f..15f, steps = 13,
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = MaterialTheme.colorScheme.outline,
            activeTickColor = MaterialTheme.colorScheme.onPrimary, inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    )
    SwitchRow("Include pinned prayers every day", d.includePinned) { save(d.copy(includePinned = it)) }
    val cats = categories.orEmpty()
    if (cats.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Text("Categories", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        cats.forEach { c ->
            val on = d.categoryIds == null || c.id in d.categoryIds
            Row(
                Modifier.fillMaxWidth().clickable {
                    val current = d.categoryIds ?: cats.map { it.id }.toSet()
                    val next = if (on) current - c.id else current + c.id
                    save(d.copy(categoryIds = if (next.size == cats.size) null else next))
                },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = on, onCheckedChange = null, colors = CheckboxDefaults.colors(checkedColor = MaterialTheme.colorScheme.secondary, checkmarkColor = MaterialTheme.colorScheme.onSecondary))
                Spacer(Modifier.width(8.dp))
                Text(c.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 10.dp))
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    SwitchRow("Reminder", d.reminderOn) { on -> if (on) ask() else save(d.copy(reminderOn = false)) }
    if (d.reminderOn) {
        FieldButton("Time", timeLabel(d.reminderMinutes), { pickTime = true }, Modifier.fillMaxWidth())
    }
    if (denied) {
        Text(
            "Notifications are off for Verse Saver, so the reminder can't be shown. You can allow them in the phone's settings.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (pickTime) TimeDialog(d.reminderMinutes, onPick = { save(d.copy(reminderMinutes = it)) }, onDismiss = { pickTime = false })
}

/** Settings > Last Sunday: an optional weekly notification with a line from the latest sermon note. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LastSundaySettings() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { SettingsRepository(context.applicationContext) }
    val s by repo.lastSunday.collectAsState(initial = null)
    var pickTime by remember { mutableStateOf(false) }
    var denied by remember { mutableStateOf(false) }
    val l = s ?: return

    fun save(next: SettingsRepository.LastSundaySettings) = scope.launch {
        repo.setLastSunday(next)
        Reminders.sync(context.applicationContext)
    }
    val ask = rememberNotificationAsk { ok -> denied = !ok; save(l.copy(notifyOn = ok)) }

    Text("Last Sunday", style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(8.dp))
    Text(
        "During the week the start screen shows a line from your latest sermon note. You can also get it as a notification.",
        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(8.dp))
    SwitchRow("Weekly notification", l.notifyOn) { on -> if (on) ask() else save(l.copy(notifyOn = false)) }
    if (l.notifyOn) {
        Spacer(Modifier.height(8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..7).forEach { dow ->
                OptionChip(DayOfWeek.of(dow).getDisplayName(TextStyle.SHORT, Locale.getDefault()), dow == l.dayOfWeek) { save(l.copy(dayOfWeek = dow)) }
            }
        }
        Spacer(Modifier.height(8.dp))
        FieldButton("Time", timeLabel(l.minutes), { pickTime = true }, Modifier.fillMaxWidth())
    }
    if (denied) {
        Text(
            "Notifications are off for Verse Saver, so this can't be shown. You can allow them in the phone's settings.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (pickTime) TimeDialog(l.minutes, onPick = { save(l.copy(minutes = it)) }, onDismiss = { pickTime = false })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(minutes: Int, onPick: (Int) -> Unit, onDismiss: () -> Unit) {
    val state = rememberTimePickerState(initialHour = minutes / 60, initialMinute = minutes % 60, is24Hour = false)
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = CardShape,
        containerColor = MaterialTheme.colorScheme.background,
        text = {
            TimePicker(
                state = state,
                colors = TimePickerDefaults.colors(
                    selectorColor = MaterialTheme.colorScheme.primary,
                    timeSelectorSelectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    periodSelectorSelectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                )
            )
        },
        confirmButton = {
            TextButton(colors = accentTextButtonColors(), onClick = { onPick(state.hour * 60 + state.minute); onDismiss() }) { Text("OK") }
        },
        dismissButton = { TextButton(colors = accentTextButtonColors(), onClick = onDismiss) { Text("Cancel") } }
    )
}
