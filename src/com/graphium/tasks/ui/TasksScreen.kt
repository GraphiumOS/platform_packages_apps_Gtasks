package com.graphium.tasks.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.graphium.tasks.data.Density
import com.graphium.tasks.data.GroupBy
import com.graphium.tasks.data.SortBy
import com.graphium.tasks.data.SwipeAction
import com.graphium.tasks.logic.Filter
import com.graphium.tasks.logic.Format
import com.graphium.tasks.logic.SmartView
import com.graphium.tasks.logic.Views
import com.graphium.tasks.model.Db
import com.graphium.tasks.model.Priority
import com.graphium.tasks.model.RepeatUnit
import com.graphium.tasks.model.Status
import com.graphium.tasks.model.Task
import java.time.LocalDate

fun priorityColor(priority: Priority): Color? = when (priority) {
    Priority.NONE -> null
    Priority.LOW -> Color(0xFF0EA5E9)
    Priority.MEDIUM -> Color(0xFFF59E0B)
    Priority.HIGH -> Color(0xFFE11D48)
}

@Composable
fun TasksScreen(app: AppState, db: Db) {
    val settings = LocalSettings.current
    val filter = app.filter
    var searching by remember { mutableStateOf(filter.query.isNotEmpty()) }
    var sortDialog by remember { mutableStateOf(false) }
    var groupDialog by remember { mutableStateOf(false) }
    val tasks = Views.sort(Views.filter(db, filter, settings.showCompleted), settings.sortBy)
    val groupBy = if (settings.sortBy == SortBy.MANUAL) GroupBy.NONE else settings.groupBy
    val sections = Views.group(db, tasks, groupBy)
    val title = filter.tag?.let { "#$it" } ?: filter.listId?.let { db.list(it).name } ?: filter.view.label

    Column(Modifier.fillMaxSize()) {
        if (app.selection.isEmpty()) {
            Header(title) {
                CircleButton(Icons.Rounded.Search, "Search") {
                    searching = !searching
                    if (!searching) app.filter = filter.copy(query = "")
                }
                CircleButton(Icons.Rounded.SwapVert, "Sort") { sortDialog = true }
                CircleButton(Icons.Rounded.Layers, "Group") { groupDialog = true }
            }
        } else {
            SelectionBar(app, db, tasks)
        }
        if (searching) {
            OutlinedTextField(
                value = filter.query,
                onValueChange = { app.filter = filter.copy(query = it) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                placeholder = { Text("Search titles, notes, tags, subtasks") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                shape = CircleShape,
                singleLine = true,
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SmartView.entries.forEach { view ->
                Pill(view.label, filter.view == view && filter.listId == null && filter.tag == null) {
                    app.filter = Filter(view = view, query = filter.query)
                }
            }
            db.lists.filter { !it.archived }.forEach { list ->
                Pill(list.name, filter.listId == list.id) { app.filter = Filter(listId = list.id, query = filter.query) }
            }
            db.allTags.forEach { tag ->
                Pill("#$tag", filter.tag == tag) { app.filter = Filter(tag = tag, query = filter.query) }
            }
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 180.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            if (sections.isEmpty()) item { EmptyState("Nothing here. Tap + to add a task.") }
            sections.forEach { (name, section) ->
                if (name.isNotEmpty()) item(key = "header:$name") { SectionTitle("$name · ${section.size}") }
                itemsIndexed(section, key = { _, t -> t.id }) { index, task ->
                    SwipeRow(app, task) { TaskRow(app, db, task, index, section.size) }
                }
            }
        }
    }
    if (sortDialog) {
        ChoiceDialog("Sort by", SortBy.entries, settings.sortBy, { it.label }, { sortDialog = false }) { choice ->
            app.prefs.update { it.copy(sortBy = choice) }
            sortDialog = false
        }
    }
    if (groupDialog) {
        ChoiceDialog("Group by", GroupBy.entries, settings.groupBy, { it.label }, { groupDialog = false }) { choice ->
            app.prefs.update { it.copy(groupBy = choice) }
            groupDialog = false
        }
    }
}

@Composable
private fun SelectionBar(app: AppState, db: Db, shown: List<Task>) {
    val ids = app.selection
    var moving by remember { mutableStateOf(false) }
    val manual = LocalSettings.current.sortBy == SortBy.MANUAL

    fun apply(text: String, change: () -> Db) {
        app.changed(text, change())
        app.selection = emptySet()
    }

    fun shift(delta: Int) {
        val index = shown.indexOfFirst { it.id == ids.single() }
        val other = shown.getOrNull(index + delta) ?: return
        if (index >= 0) app.store.swapOrder(shown[index], other)
    }

    Header("${ids.size} selected") {
        if (manual && ids.size == 1) {
            CircleButton(Icons.Rounded.KeyboardArrowUp, "Move up") { shift(-1) }
            CircleButton(Icons.Rounded.KeyboardArrowDown, "Move down") { shift(1) }
        }
        CircleButton(Icons.Rounded.Check, "Complete") { apply("Completed") { app.store.setStatus(ids, Status.DONE) } }
        CircleButton(Icons.Rounded.Event, "Due tomorrow") {
            apply("Moved to tomorrow") { app.store.postpone(ids, LocalDate.now().plusDays(1)) }
        }
        CircleButton(Icons.Rounded.DriveFileMove, "Move to list") { moving = true }
        CircleButton(Icons.Rounded.DeleteOutline, "Delete") { apply("Moved to trash") { app.store.trash(ids) } }
        CircleButton(Icons.Rounded.Close, "Cancel") { app.selection = emptySet() }
    }
    if (moving) {
        ChoiceDialog("Move to", db.lists, null, { it.name }, { moving = false }) { list ->
            moving = false
            apply("Moved to ${list.name}") { app.store.move(ids, list.id) }
        }
    }
}

private fun swipeIcon(action: SwipeAction) = when (action) {
    SwipeAction.COMPLETE -> Icons.Rounded.Check
    SwipeAction.DELETE -> Icons.Rounded.DeleteOutline
    SwipeAction.TOMORROW -> Icons.Rounded.Event
    SwipeAction.STAR -> Icons.Rounded.Star
    SwipeAction.NONE -> Icons.Rounded.Close
}

@Composable
private fun SwipeRow(app: AppState, task: Task, content: @Composable () -> Unit) {
    val settings = LocalSettings.current
    val state = rememberSwipeToDismissBoxState()
    var confirm by remember { mutableStateOf(false) }

    fun delete() = app.changed("Moved to trash", app.store.trash(setOf(task.id)))

    val currentSettings by rememberUpdatedState(settings)
    val currentTask by rememberUpdatedState(task)

    LaunchedEffect(state) {
        snapshotFlow { state.currentValue }.collect { value ->
            val action = when (value) {
                SwipeToDismissBoxValue.StartToEnd -> currentSettings.swipeRight
                SwipeToDismissBoxValue.EndToStart -> currentSettings.swipeLeft
                SwipeToDismissBoxValue.Settled -> return@collect
            }
            // Reset before acting: a row restored by undo must not come back already swiped.
            state.snapTo(SwipeToDismissBoxValue.Settled)
            val t = currentTask
            when (action) {
                SwipeAction.COMPLETE -> app.changed(if (t.done) "Reopened" else "Completed", app.store.toggleDone(t.id))
                SwipeAction.DELETE -> if (currentSettings.confirmDelete) confirm = true else delete()
                SwipeAction.TOMORROW -> app.changed(
                    "Moved to tomorrow",
                    app.store.postpone(setOf(t.id), LocalDate.now().plusDays(1)),
                )
                SwipeAction.STAR -> app.store.save(t.copy(starred = !t.starred))
                SwipeAction.NONE -> {}
            }
        }
    }
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = settings.swipeRight != SwipeAction.NONE,
        enableDismissFromEndToStart = settings.swipeLeft != SwipeAction.NONE,
        backgroundContent = {
            val right = state.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            if (state.dismissDirection != SwipeToDismissBoxValue.Settled) {
                Box(
                    Modifier.fillMaxSize().clip(MaterialTheme.shapes.small)
                        .background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 24.dp),
                    contentAlignment = if (right) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    Icon(swipeIcon(if (right) settings.swipeRight else settings.swipeLeft), null)
                }
            }
        },
    ) { content() }
    if (confirm) {
        ConfirmDialog("Move \"${task.title}\" to trash?", "Delete", { confirm = false }) {
            confirm = false
            delete()
        }
    }
}

@Composable
fun CheckCircle(task: Task, onClick: () -> Unit) {
    val color = priorityColor(task.priority) ?: MaterialTheme.colorScheme.outline
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(
            onClickLabel = if (task.done) "Reopen" else "Complete",
            onClick = onClick,
        ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(24.dp).clip(CircleShape)
                .background(if (task.done) MaterialTheme.colorScheme.primary else color.copy(alpha = 0.12f))
                .border(2.dp, if (task.done) MaterialTheme.colorScheme.primary else color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (task.done) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
        }
    }
}

@Composable
fun TaskRow(app: AppState, db: Db, task: Task, index: Int, count: Int) {
    val settings = LocalSettings.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val selected = task.id in app.selection
    val shape = segmentedShape(index, count)

    fun toggleSelect() {
        app.selection = if (selected) app.selection - task.id else app.selection + task.id
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainer,
            )
            .combinedClickable(
                onClick = { if (app.selection.isEmpty()) app.edit(task) else toggleSelect() },
                onLongClick = { toggleSelect() },
            )
            .padding(horizontal = 6.dp, vertical = if (settings.density == Density.COMPACT) 2.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckCircle(task) {
            if (settings.haptics) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            app.changed(if (task.done) "Reopened" else "Completed", app.store.toggleDone(task.id))
        }
        Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            Text(
                task.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (task.done) TextDecoration.LineThrough else null,
                color = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            val meta = listOfNotNull(
                Format.due(context, task, settings.clock),
                Format.repeat(task.repeat).takeIf { task.repeat.unit != RepeatUnit.NONE },
                task.subtasks.takeIf { it.isNotEmpty() }?.let { s -> "${s.count { it.done }}/${s.size} steps" },
                "${task.attachments.size} files".takeIf { task.attachments.isNotEmpty() },
                task.tags.joinToString(" ") { "#$it" }.takeIf { task.tags.isNotEmpty() },
                Status.DOING.label.takeIf { task.status == Status.DOING },
            ).joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Dot(db.list(task.listId).color)
                Text(
                    meta.ifEmpty { db.list(task.listId).name },
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (task.isOverdue()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        IconButton(onClick = { app.store.save(task.copy(starred = !task.starred)) }) {
            Icon(
                if (task.starred) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                if (task.starred) "Unstar" else "Star",
                tint = if (task.starred) Color(0xFFF59E0B) else MaterialTheme.colorScheme.outline,
            )
        }
    }
}
