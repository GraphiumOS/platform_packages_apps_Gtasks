package com.graphium.tasks.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.graphium.tasks.logic.Filter
import com.graphium.tasks.logic.Format
import com.graphium.tasks.logic.Views
import com.graphium.tasks.model.Db
import com.graphium.tasks.model.Priority
import com.graphium.tasks.model.Task
import com.graphium.tasks.model.TaskList
import com.graphium.tasks.model.newId
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun PageColumn(title: String, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Header(title) { if (onBack != null) CircleButton(Icons.Rounded.ArrowBack, "Back", onBack) }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
            content = content,
        )
    }
}

@Composable
fun MoreScreen(app: AppState, db: Db) {
    PageColumn("More", null) {
        val count = Page.entries.size
        Page.entries.forEachIndexed { index, page ->
            val (icon, subtitle) = when (page) {
                Page.SETTINGS -> Icons.Rounded.Tune to "Theme, reminders, gestures, privacy, backup"
                Page.INSIGHTS -> Icons.Rounded.Insights to "Streak, weekly progress, focus time"
                Page.LISTS -> Icons.Rounded.FolderOpen to "${db.lists.size} lists · ${db.allTags.size} tags"
                Page.TEMPLATES -> Icons.Rounded.BookmarkAdd to "${db.templates.size} saved"
                Page.TRASH -> Icons.Rounded.DeleteOutline to "${db.trash.size} items"
            }
            Item(page.label, subtitle, icon, index, count, { app.page = page })
        }
    }
}

@Composable
fun InsightsPage(app: AppState, db: Db) {
    val stats = Views.stats(db)
    PageColumn("Insights", { app.page = null }) {
        val tiles = listOf(
            "Open" to "${stats.open}", "Overdue" to "${stats.overdue}",
            "Done today" to "${stats.doneToday}", "Done in total" to "${stats.doneTotal}",
            "Day streak" to "${stats.streak}", "Focus today" to Format.duration(stats.focusToday),
        )
        tiles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 5.dp)) {
                pair.forEach { (label, value) ->
                    Card(Modifier.weight(1f)) {
                        Column {
                            Text(value, style = MaterialTheme.typography.displaySmall)
                            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        SectionTitle("Completed, last 7 days")
        Card {
            val max = stats.week.maxOf { it.second }.coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().height(160.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                stats.week.forEach { (date, done) ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text("$done", style = MaterialTheme.typography.labelSmall)
                        Box(
                            Modifier.fillMaxWidth().height((110 * done / max + 4).dp).clip(MaterialTheme.shapes.extraSmall)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                        Text(
                            date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                            style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            Text("Total focus time: ${Format.duration(stats.focusTotal)}", style = MaterialTheme.typography.bodySmall)
        }
        SectionTitle("Progress by list")
        Card {
            db.lists.forEach { list ->
                val tasks = db.live.filter { it.listId == list.id }
                val done = tasks.count { it.done }
                Column {
                    Text("${list.name} · $done of ${tasks.size}", style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(
                        progress = { if (tasks.isEmpty()) 0f else done.toFloat() / tasks.size },
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        color = Color(list.color),
                    )
                }
            }
        }
        SectionTitle("Open by priority")
        Card {
            Priority.entries.reversed().forEach { p ->
                Text("${p.label}: ${db.live.count { !it.done && it.priority == p }}", color = priorityColor(p) ?: MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

@Composable
fun ListsPage(app: AppState, db: Db) {
    var editing by remember { mutableStateOf<TaskList?>(null) }
    var deleting by remember { mutableStateOf<TaskList?>(null) }

    fun show(filter: Filter) {
        app.filter = filter
        app.page = null
        app.tab = Tab.TASKS
    }

    PageColumn("Lists & tags", { app.page = null }) {
        db.lists.forEachIndexed { index, list ->
            val open = db.live.count { it.listId == list.id && !it.done }
            Item(
                list.name,
                "$open open" + if (list.archived) " · archived" else "",
                index = index,
                count = db.lists.size,
                onClick = { show(Filter(listId = list.id)) },
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Dot(list.color, 14)
                    IconButton(onClick = { editing = list }) { Icon(Icons.Rounded.Edit, "Edit list") }
                    if (list.id != TaskList.INBOX) {
                        IconButton(onClick = { app.store.saveList(list.copy(archived = !list.archived)) }) {
                            Icon(
                                if (list.archived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                                if (list.archived) "Unarchive" else "Archive",
                            )
                        }
                        IconButton(onClick = { deleting = list }) { Icon(Icons.Rounded.DeleteOutline, "Delete list") }
                    }
                }
            }
        }
        FilledTonalButton(
            onClick = { editing = TaskList(newId(), "", TaskList.COLORS[db.lists.size % TaskList.COLORS.size]) },
            modifier = Modifier.padding(top = 8.dp),
        ) { Text("New list") }
        SectionTitle("Tags")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            db.allTags.forEach { tag -> Pill("#$tag", false) { show(Filter(tag = tag)) } }
        }
    }

    editing?.let { list ->
        var name by remember(list.id) { mutableStateOf(list.name) }
        var color by remember(list.id) { mutableStateOf(list.color) }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("List") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Name") }, singleLine = true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        TaskList.COLORS.forEachIndexed { i, c -> Swatch(Color(c), c == color, "Colour ${i + 1}") { color = c } }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    app.store.saveList(list.copy(name = name.trim(), color = color))
                    editing = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } },
        )
    }
    deleting?.let { list ->
        ConfirmDialog("Delete \"${list.name}\"? Its tasks move to Inbox.", "Delete", { deleting = null }) {
            app.store.deleteList(list.id)
            if (app.filter.listId == list.id) app.filter = Filter()
            deleting = null
        }
    }
}

@Composable
fun TemplatesPage(app: AppState, db: Db) {
    PageColumn("Templates", { app.page = null }) {
        if (db.templates.isEmpty()) EmptyState("Use \"Save as template\" on a task.")
        db.templates.forEachIndexed { index, template ->
            Item(
                template.title,
                "${template.subtasks.size} steps",
                index = index,
                count = db.templates.size,
                onClick = { app.edit(fromTemplate(app, template)) },
            ) {
                IconButton(onClick = { app.changed("Template deleted", app.store.deleteTemplate(template.id)) }) {
                    Icon(Icons.Rounded.DeleteOutline, "Delete template")
                }
            }
        }
    }
}

fun fromTemplate(app: AppState, template: Task): Task {
    val now = System.currentTimeMillis()
    return template.copy(
        id = newId(),
        createdAt = now,
        order = now,
        dueDay = app.newTask().dueDay,
        subtasks = template.subtasks.map { it.copy(id = newId(), done = false) },
    )
}

@Composable
fun TrashPage(app: AppState, db: Db) {
    var emptying by remember { mutableStateOf(false) }
    val trash = db.trash.sortedByDescending { it.deletedAt }
    PageColumn("Trash", { app.page = null }) {
        if (trash.isEmpty()) {
            EmptyState("Trash is empty")
        } else {
            FilledTonalButton(onClick = { emptying = true }, modifier = Modifier.padding(bottom = 8.dp)) { Text("Empty trash") }
        }
        trash.forEachIndexed { index, task ->
            Item(task.title, db.list(task.listId).name, index = index, count = trash.size) {
                Row {
                    IconButton(onClick = { app.store.restore(setOf(task.id)) }) { Icon(Icons.Rounded.Restore, "Restore") }
                    IconButton(onClick = { app.changed("Deleted", app.store.purge(setOf(task.id))) }) {
                        Icon(Icons.Rounded.DeleteForever, "Delete forever")
                    }
                }
            }
        }
    }
    if (emptying) {
        ConfirmDialog("Permanently delete ${trash.size} tasks?", "Delete", { emptying = false }) {
            app.store.purge(trash.map { it.id }.toSet())
            emptying = false
        }
    }
}
