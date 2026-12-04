package com.versesaver.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.CategoryWithCount
import com.versesaver.app.data.PrayerItem
import com.versesaver.app.ui.NotesViewModel
import com.versesaver.app.ui.components.AccentFab
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.CardShape
import com.versesaver.app.ui.components.CategoryCard
import com.versesaver.app.ui.components.ConfirmDialog
import com.versesaver.app.ui.components.NameDialog
import com.versesaver.app.ui.components.PrayerCard
import com.versesaver.app.ui.components.SoftCard
import com.versesaver.app.ui.components.VerseRefLine
import com.versesaver.app.ui.components.accentTextButtonColors
import com.versesaver.app.ui.components.formatDay
import com.versesaver.app.ui.theme.accentTint
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Prayer Topics: Today's prayers, then Pinned, then your categories; answered prayers on their own tab. */
@Composable
fun PrayersScreen(
    notesVm: NotesViewModel,
    onBack: () -> Unit,
    onOpenCategory: (Long) -> Unit,
    onOpenPrayer: (Long) -> Unit,
    onNewPrayer: () -> Unit
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    // Pick today's prayers (and roll over after midnight) whenever the screen shows.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { notesVm.refreshToday() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(title = "Prayer Topics", onBack = onBack) },
        floatingActionButton = { if (tab == 0) AccentFab("Add prayer", onNewPrayer) }
    ) { padding ->
        Column(Modifier.padding(padding)) {
            TabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.background) {
                Tab(selected = tab == 0, onClick = { tab = 0 }, modifier = Modifier.background(if (tab == 0) accentTint(0.12f) else Color.Transparent), text = { Text("Prayers", softWrap = false) })
                Tab(selected = tab == 1, onClick = { tab = 1 }, modifier = Modifier.background(if (tab == 1) accentTint(0.12f) else Color.Transparent), text = { Text("Answered", softWrap = false) })
            }
            if (tab == 0) PrayersTab(notesVm, onOpenCategory, onOpenPrayer) else AnsweredTab(notesVm, onOpenPrayer)
        }
    }
}

@Composable
private fun PrayersTab(notesVm: NotesViewModel, onOpenCategory: (Long) -> Unit, onOpenPrayer: (Long) -> Unit) {
    val pinnedState by notesVm.pinnedPrayers.collectAsStateWithLifecycle()
    val categoriesState by notesVm.prayerCategories.collectAsStateWithLifecycle()
    val today by notesVm.today.collectAsStateWithLifecycle()
    var showNewCategory by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<CategoryWithCount?>(null) }
    var deleting by remember { mutableStateOf<CategoryWithCount?>(null) }
    var noneLeft by remember { mutableStateOf(false) }

    val pinned = pinnedState?.filter { it.answeredEpochDay == null }
    val categories = categoriesState
    if (pinned == null || categories == null) {
        Box(Modifier.fillMaxSize())
        return
    }
    LazyColumn(
        modifier = Modifier.padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp)
    ) {
        // ---- Today: a few prayers picked for today, above everything ----
        val t = today
        item(key = "today-head") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Today", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                if (t != null && t.prayers.isNotEmpty()) {
                    Text(
                        "${t.prayers.count { it.id in t.prayed }} / ${t.prayers.size} prayed",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        if (t == null || t.prayers.isEmpty()) {
            item(key = "today-empty") { Muted("Add prayers to a category and a few will be picked for you each day.") }
        } else {
            items(t.prayers, key = { "t${it.id}" }) { prayer ->
                TodayRow(
                    prayer = prayer,
                    prayed = prayer.id in t.prayed,
                    onToggle = { notesVm.setPrayed(prayer.id, prayer.id !in t.prayed) },
                    onOpen = { onOpenPrayer(prayer.id) }
                )
            }
            item(key = "today-more") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(colors = accentTextButtonColors(), onClick = { notesVm.prayAnother { noneLeft = !it } }) { Text("Pray another") }
                    if (noneLeft) Muted("That's every prayer for today.")
                }
            }
        }

        // ---- Pinned ----
        item(key = "pinned-head") { Text("Pinned", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 8.dp)) }
        if (pinned.isEmpty()) {
            item(key = "pinned-empty") { Muted("Nothing pinned yet. Pin a prayer to keep it here.") }
        } else {
            items(pinned, key = { "p${it.id}" }) { prayer ->
                PrayerCard(
                    title = prayer.title,
                    subtitle = prayer.categoryName,
                    bodyHtml = prayer.body,
                    pinned = true,
                    onClick = { onOpenPrayer(prayer.id) },
                    onTogglePin = { notesVm.setPrayerPinned(prayer.id, false) }
                )
            }
        }

        // ---- Categories ----
        item(key = "cat-head") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                // A + rather than "New category", so the heading still fits on one line with large text.
                Text("Categories", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                androidx.compose.material3.IconButton(onClick = { showNewCategory = true }) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.Default.Add, contentDescription = "New category",
                        tint = com.versesaver.app.ui.theme.accentText()
                    )
                }
            }
        }
        if (categories.isEmpty()) {
            item(key = "cat-empty") { Muted("No categories yet. Create your first one.") }
        } else {
            items(categories, key = { "c${it.id}" }) { category ->
                CategoryCard(
                    name = category.name,
                    countLabel = "${category.itemCount} ${if (category.itemCount == 1) "prayer" else "prayers"}",
                    onClick = { onOpenCategory(category.id) },
                    onRename = { renaming = category },
                    onDelete = { deleting = category },
                    pinned = category.pinned,
                    onTogglePin = { notesVm.setPrayerCategoryPinned(category.id, !category.pinned) }
                )
            }
        }
    }

    if (showNewCategory) {
        NameDialog("New category", "", "Create", label = "Category name",
            onConfirm = { notesVm.addPrayerCategory(it); showNewCategory = false },
            onDismiss = { showNewCategory = false })
    }
    renaming?.let { category ->
        NameDialog("Rename category", category.name, "Save", label = "Category name",
            onConfirm = { notesVm.renamePrayerCategory(category.id, it); renaming = null },
            onDismiss = { renaming = null })
    }
    deleting?.let { category ->
        ConfirmDialog(
            title = "Delete category?",
            message = "\"${category.name}\" and the ${category.itemCount} prayer(s) inside it will be permanently deleted.",
            confirmLabel = "Delete",
            onConfirm = { notesVm.deletePrayerCategory(category.id); deleting = null },
            onDismiss = { deleting = null }
        )
    }
}

/** One of today's prayers: tap the circle (or swipe right) to mark it prayed, tap the rest to open it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TodayRow(prayer: PrayerItem, prayed: Boolean, onToggle: () -> Unit, onOpen: () -> Unit) {
    // A light tap when you mark it prayed (not when you take it back).
    val tap = com.versesaver.app.ui.components.rememberConfirmTap()
    // The swipe state keeps its first rule, so it reads the latest values through these.
    val toggleNow by androidx.compose.runtime.rememberUpdatedState({ if (!prayed) tap(); onToggle() })
    val onToggle = { toggleNow() }
    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value == SwipeToDismissBoxValue.StartToEnd) onToggle()
        false // always springs back; the circle shows the result
    })
    SwipeToDismissBox(
        state = swipe,
        enableDismissFromEndToStart = false,
        backgroundContent = {
            Box(
                Modifier.fillMaxSize().clip(CardShape).background(accentTint(0.25f)).padding(start = 20.dp),
                contentAlignment = Alignment.CenterStart
            ) { Text(if (prayed) "Not yet" else "Prayed", style = MaterialTheme.typography.labelLarge, color = com.versesaver.app.ui.theme.accentText()) }
        }
    ) {
        SoftCard(onClick = onOpen) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PrayedCircle(prayed, onToggle)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        prayer.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        color = if (prayed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground
                    )
                    Text(prayer.categoryName, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** A circle that fills with the accent and a check, with a soft spring, when prayed. */
@Composable
private fun PrayedCircle(prayed: Boolean, onToggle: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val fill by animateColorAsState(if (prayed) accent else Color.Transparent, label = "fill")
    val pop by animateFloatAsState(if (prayed) 1f else 0.4f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "pop")
    Box(
        Modifier.size(30.dp).clip(CircleShape).background(fill).border(2.dp, accent, CircleShape).clickable(onClick = onToggle),
        contentAlignment = Alignment.Center
    ) {
        if (prayed) Icon(Icons.Default.Check, contentDescription = "Prayed", tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp).scale(pop))
    }
}

/** Answered prayers, newest first, grouped by month. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AnsweredTab(notesVm: NotesViewModel, onOpenPrayer: (Long) -> Unit) {
    val answered by notesVm.answered.collectAsStateWithLifecycle()
    val stats by notesVm.prayerStats.collectAsStateWithLifecycle()
    val list = answered ?: return
    if (list.isEmpty()) {
        Column(Modifier.padding(20.dp)) {
            Muted("No answered prayers yet. Open a prayer and tap Mark answered when it's answered.")
        }
        return
    }
    val month = DateTimeFormatter.ofPattern("MMMM yyyy")
    val groups = list.groupBy { LocalDate.ofEpochDay(it.answeredEpochDay!!).withDayOfMonth(1) }
    LazyColumn(contentPadding = PaddingValues(bottom = 32.dp)) {
        groups.forEach { (first, prayers) ->
            stickyHeader(key = "m$first") {
                Text(
                    first.format(month),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
            items(prayers, key = { "a${it.id}" }) { p ->
                AnsweredCard(p, stats[p.id]?.times ?: 0, onOpen = { onOpenPrayer(p.id) })
            }
        }
    }
}

@Composable
private fun AnsweredCard(p: PrayerItem, timesPrayed: Int, onOpen: () -> Unit) {
    val answeredDay = p.answeredEpochDay ?: return
    Box(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        SoftCard(onClick = onOpen) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(p.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(4.dp))
            Text(
                buildString {
                    append("Answered ").append(formatDay(answeredDay))
                    prayedFor(p.createdAt, answeredDay)?.let { append(" · Prayed for ").append(it) }
                    if (timesPrayed > 0) append(" · ").append(timesPrayed).append(if (timesPrayed == 1) " time" else " times")
                },
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (p.answerNote.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(p.answerNote, style = MaterialTheme.typography.bodyMedium)
            }
            if (p.verseRef.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                VerseRefLine(p.verseRef)
            }
        }
    }
}

/** "3 months", "2 weeks", "5 days" between when a prayer was added and when it was answered. */
fun prayedFor(createdAtMillis: Long, answeredDay: Long): String? {
    if (createdAtMillis <= 0) return null
    val start = java.time.Instant.ofEpochMilli(createdAtMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val end = LocalDate.ofEpochDay(answeredDay)
    val days = ChronoUnit.DAYS.between(start, end)
    if (days < 0) return null
    fun plural(n: Long, unit: String) = "$n $unit${if (n == 1L) "" else "s"}"
    return when {
        days < 1 -> "less than a day"
        days < 14 -> plural(days, "day")
        days < 60 -> plural(days / 7, "week")
        days < 730 -> plural(ChronoUnit.MONTHS.between(start, end).coerceAtLeast(1), "month")
        else -> plural(ChronoUnit.YEARS.between(start, end), "year")
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
