package com.versesaver.app.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.versesaver.app.data.UndoBar

/** A short, light tap for moments that finish something: prayed, answered, saved. */
fun View.confirmTap() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY)
}

/** The same, from Compose: `val tap = rememberConfirmTap(); ... tap()`. */
@Composable
fun rememberConfirmTap(): () -> Unit {
    val view = LocalView.current
    return remember(view) { { view.confirmTap() } }
}

/** "Prayer deleted  Undo" at the bottom of every screen, for a few seconds after a delete. */
@Composable
fun UndoSnackbarHost(modifier: Modifier = Modifier) {
    val host = remember { SnackbarHostState() }
    val current by UndoBar.current.collectAsStateWithLifecycle()
    LaunchedEffect(current) {
        val deleted = current ?: return@LaunchedEffect
        val result = host.showSnackbar(deleted.label, actionLabel = "Undo", duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) deleted.restore()
        UndoBar.clear(deleted)
    }
    // Sits above the + button that list screens have in the corner, so it never covers it.
    SnackbarHost(host, modifier.navigationBarsPadding().imePadding().padding(start = 12.dp, end = 12.dp, bottom = 88.dp)) { data ->
        androidx.compose.material3.Snackbar(
            data,
            shape = CardShape,
            actionColor = MaterialTheme.colorScheme.inverseOnSurface
        )
    }
}

/**
 * A list row you can swipe: right to pin or unpin, left to delete (Undo brings it back).
 * The same two actions are also offered to TalkBack, since a swipe can't be found by touch alone.
 */
@Composable
fun SwipeRow(
    pinned: Boolean,
    onTogglePin: () -> Unit,
    onDelete: () -> Unit,
    content: @Composable () -> Unit
) {
    val pin by rememberUpdatedState(onTogglePin)
    val delete by rememberUpdatedState(onDelete)
    val tap = rememberConfirmTap()
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> { tap(); pin(); false } // springs back
                SwipeToDismissBoxValue.EndToStart -> { tap(); delete(); true } // stays gone
                SwipeToDismissBoxValue.Settled -> true
            }
        },
        positionalThreshold = { it * 0.35f }
    )
    val pinLabel = if (pinned) "Unpin" else "Pin"
    SwipeToDismissBox(
        state = state,
        modifier = Modifier
            .clip(CardShape)
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction(pinLabel) { pin(); true },
                    CustomAccessibilityAction("Delete") { delete(); true }
                )
            },
        backgroundContent = {
            val toDelete = state.dismissDirection == SwipeToDismissBoxValue.EndToStart
            val toPin = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Row(
                Modifier.fillMaxSize()
                    .background(
                        when {
                            toDelete -> MaterialTheme.colorScheme.error
                            toPin -> com.versesaver.app.ui.theme.accentText()
                            else -> MaterialTheme.colorScheme.background
                        }
                    )
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (toDelete) Arrangement.End else Arrangement.Start
            ) {
                if (toDelete || toPin) Text(
                    if (toDelete) "Delete" else pinLabel,
                    color = if (toDelete) MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.background,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    ) { content() }
}

/** Puts the Undo bar over a screen's content. */
@Composable
fun WithUndoBar(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        content()
        UndoSnackbarHost(Modifier.align(Alignment.BottomCenter))
    }
}
