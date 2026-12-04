package com.versesaver.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.PrayerCategory
import com.versesaver.app.data.PrayerItem
import com.versesaver.app.ui.NotesViewModel
import com.versesaver.app.ui.components.AccentFab
import com.versesaver.app.ui.components.AppTopBar
import com.versesaver.app.ui.components.EmptyState
import com.versesaver.app.ui.components.PrayerCard

/** Prayers inside one category. Pin or unpin any of them right from the card. */
@Composable
fun PrayerCategoryScreen(
    notesVm: NotesViewModel,
    categoryId: Long,
    onBack: () -> Unit,
    onOpenPrayer: (Long) -> Unit,
    onNewPrayer: () -> Unit
) {
    val categoryFlow = remember(categoryId) { notesVm.prayerCategory(categoryId) }
    val prayersFlow = remember(categoryId) { notesVm.prayersIn(categoryId) }
    val category: PrayerCategory? by categoryFlow.collectAsStateWithLifecycle(initialValue = null)
    val prayers: List<PrayerItem>? by prayersFlow.collectAsStateWithLifecycle(initialValue = null)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(title = category?.name ?: "", onBack = onBack) },
        floatingActionButton = { AccentFab("Add prayer", onNewPrayer) }
    ) { padding ->
        val list = prayers
        Box(Modifier.padding(padding).padding(horizontal = 20.dp)) {
            when {
                list == null -> Box(Modifier.fillMaxSize())
                list.isEmpty() -> EmptyState(
                    message = "No prayers in this category yet.",
                    buttonLabel = "Add a prayer",
                    onClick = onNewPrayer,
                    verse = com.versesaver.app.ui.components.EmptyVerses.prayers
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 16.dp, bottom = 96.dp)
                ) {
                    items(list, key = { it.id }) { prayer ->
                        com.versesaver.app.ui.components.SwipeRow(
                            pinned = prayer.pinned,
                            onTogglePin = { notesVm.setPrayerPinned(prayer.id, !prayer.pinned) },
                            onDelete = { notesVm.deletePrayer(prayer.id) }
                        ) {
                        PrayerCard(
                            title = prayer.title,
                            subtitle = null,
                            bodyHtml = prayer.body,
                            pinned = prayer.pinned,
                            onClick = { onOpenPrayer(prayer.id) },
                            onTogglePin = { notesVm.setPrayerPinned(prayer.id, !prayer.pinned) },
                            answeredEpochDay = prayer.answeredEpochDay
                        )
                        }
                    }
                }
            }
        }
    }
}
