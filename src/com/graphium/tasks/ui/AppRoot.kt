package com.graphium.tasks.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graphium.tasks.logic.Format
import com.graphium.tasks.logic.QuickAdd
import com.graphium.tasks.model.Db
import com.graphium.tasks.model.Priority
import com.graphium.tasks.model.RepeatUnit

private fun tabIcon(tab: Tab) = when (tab) {
    Tab.TASKS -> Icons.Rounded.TaskAlt
    Tab.CALENDAR -> Icons.Rounded.CalendarMonth
    Tab.BOARD -> Icons.Rounded.Dashboard
    Tab.FOCUS -> Icons.Rounded.Timer
    Tab.MORE -> Icons.Rounded.MoreHoriz
}

@Composable
fun AppRoot(app: AppState, host: HostActions) {
    val db by app.store.db.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(app.notice) {
        val notice = app.notice ?: return@LaunchedEffect
        val result = snackbar.showSnackbar(
            message = notice.text,
            actionLabel = if (notice.undo != null) "Undo" else null,
            duration = SnackbarDuration.Short,
        )
        if (result == SnackbarResult.ActionPerformed) notice.undo?.let { app.store.restoreSnapshot(it) }
        app.notice = null
    }
    BackHandler(app.page != null || app.selection.isNotEmpty() || app.tab != Tab.TASKS) {
        when {
            app.selection.isNotEmpty() -> app.selection = emptySet()
            app.page != null -> app.page = null
            else -> app.tab = Tab.TASKS
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                when (app.page) {
                    Page.SETTINGS -> SettingsPage(app, db, host)
                    Page.INSIGHTS -> InsightsPage(app, db)
                    Page.LISTS -> ListsPage(app, db)
                    Page.TEMPLATES -> TemplatesPage(app, db)
                    Page.TRASH -> TrashPage(app, db)
                    null -> when (app.tab) {
                        Tab.TASKS -> TasksScreen(app, db)
                        Tab.CALENDAR -> CalendarScreen(app, db)
                        Tab.BOARD -> BoardScreen(app, db)
                        Tab.FOCUS -> FocusScreen(app, db)
                        Tab.MORE -> MoreScreen(app, db)
                    }
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SnackbarHost(snackbar)
                if (app.page == null && (app.tab == Tab.TASKS || app.tab == Tab.CALENDAR)) {
                    FloatingActionButton(onClick = { app.openQuickAdd() }, shape = MaterialTheme.shapes.medium) {
                        Icon(Icons.Rounded.Add, "New task")
                    }
                }
                NavPill(app)
            }
            app.draft?.let { Editor(app, db, it, host::attach) }
        }
    }
    app.quickAdd?.let { QuickAddSheet(app, db, it) }
}

@Composable
private fun NavPill(app: AppState) {
    Row(
        Modifier.fillMaxWidth().clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.97f))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { tab ->
            val selected = tab == app.tab
            val tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                Modifier.clip(CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                    .clickable {
                        app.tab = tab
                        app.page = null
                        app.selection = emptySet()
                    }
                    .padding(horizontal = 13.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(tabIcon(tab), tab.label, Modifier.size(22.dp), tint = tint)
                if (selected) Text(tab.label, style = MaterialTheme.typography.labelLarge, color = tint, maxLines = 1)
            }
        }
    }
}

@Composable
private fun QuickAddSheet(app: AppState, db: Db, text: String) {
    val context = LocalContext.current
    val settings = LocalSettings.current
    val focus = remember { FocusRequester() }
    val parsed = QuickAdd.parse(text, app.quickBase ?: app.newTask(), db.lists)

    fun close() {
        app.quickAdd = null
        app.quickBase = null
    }

    fun add() {
        if (parsed.title.isBlank()) return
        app.store.save(parsed)
        app.notice = Notice("Added to ${db.list(parsed.listId).name}")
        close()
    }

    ModalBottomSheet(onDismissRequest = { close() }, containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).imePadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                text, { app.quickAdd = it }, Modifier.fillMaxWidth().focusRequester(focus),
                placeholder = { Text("Pay rent tomorrow 5pm #home !high") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { add() }),
            )
            val preview = listOfNotNull(
                db.list(parsed.listId).name,
                Format.due(context, parsed, settings.clock),
                Format.repeat(parsed.repeat).takeIf { parsed.repeat.unit != RepeatUnit.NONE },
                "${parsed.priority.label} priority".takeIf { parsed.priority != Priority.NONE },
                parsed.tags.joinToString(" ") { "#$it" }.takeIf { parsed.tags.isNotEmpty() },
            ).joinToString(" · ")
            Text(preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            Text(
                "Type a date, time, #tag, @list, !high or \"every week\".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (db.templates.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    db.templates.forEach { template ->
                        Pill(template.title, false) {
                            close()
                            app.edit(fromTemplate(app, template))
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    val base = app.quickBase ?: app.newTask()
                    close()
                    app.edit(parsed)
                    if (text.isNotBlank()) app.draftOriginal = base
                }) { Text("More options") }
                Button(onClick = { add() }, enabled = parsed.title.isNotBlank()) { Text("Add") }
            }
        }
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

@Composable
fun LockScreen(onUnlock: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(Icons.Rounded.Lock, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
            Text("Tasks is locked", Modifier.padding(16.dp), style = MaterialTheme.typography.headlineSmall)
            Button(onClick = onUnlock) { Text("Unlock") }
        }
    }
}
