package com.graphium.tasks.ui

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graphium.tasks.logic.Format
import com.graphium.tasks.logic.Views
import com.graphium.tasks.model.Db
import com.graphium.tasks.system.Focus
import com.graphium.tasks.system.Phase
import kotlinx.coroutines.delay

@Composable
fun FocusScreen(app: AppState, db: Db) {
    val context = LocalContext.current
    val settings = LocalSettings.current
    val state by Focus.state(context).collectAsStateWithLifecycle()
    var left by remember { mutableStateOf(Focus.left(context, state)) }
    var picking by remember { mutableStateOf(false) }

    LaunchedEffect(state, settings.focusMinutes, settings.shortBreak, settings.longBreak) {
        left = Focus.left(context, state)
        while (state.running) {
            delay(250)
            left = Focus.left(context, state)
            if (left == 0L) Focus.finishIfDue(context)
        }
    }
    val keepOn = settings.keepScreenOn && state.running
    DisposableEffect(keepOn) {
        val window = (context as? Activity)?.window
        if (keepOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val total = Focus.length(context, state.phase).coerceAtLeast(1L)
    val task = state.taskId?.let { db.task(it) }?.takeIf { !it.done && it.deletedAt == null }
    val stats = Views.stats(db)

    Column(Modifier.fillMaxSize()) {
        Header("Focus")
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 180.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Phase.entries.forEach { Pill(it.label, state.phase == it) { Focus.choose(context, it) } }
            }
            Box(contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { (left.toFloat() / total).coerceIn(0f, 1f) },
                    modifier = Modifier.size(260.dp),
                    strokeWidth = 14.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
                val seconds = (left + 999) / 1000
                Text("%02d:%02d".format(seconds / 60, seconds % 60), style = MaterialTheme.typography.displayLarge)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircleButton(Icons.Rounded.RestartAlt, "Reset") { Focus.reset(context) }
                Button(
                    onClick = { if (state.running) Focus.pause(context) else Focus.start(context) },
                    modifier = Modifier.padding(horizontal = 16.dp).height(64.dp).width(160.dp),
                ) {
                    Icon(if (state.running) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                    Text(if (state.running) "Pause" else "Start", Modifier.padding(start = 8.dp))
                }
                CircleButton(Icons.Rounded.SkipNext, "Skip") {
                    Focus.choose(context, if (state.phase == Phase.WORK) Phase.SHORT else Phase.WORK)
                }
            }
            Item("Working on", task?.title ?: "No task selected", Icons.Rounded.TaskAlt, onClick = { picking = true })
            Card {
                Text("Today: ${Format.duration(stats.focusToday)} focused", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Rounds finished: ${state.rounds} · every 4th is followed by a long break",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
    if (picking) {
        val options = listOf(0L) + db.live.filter { !it.done }.map { it.id }
        ChoiceDialog("Focus on", options, state.taskId ?: 0L, { db.task(it)?.title ?: "No task" }, { picking = false }) {
            picking = false
            Focus.setTask(context, it.takeIf { id -> id != 0L })
        }
    }
}
