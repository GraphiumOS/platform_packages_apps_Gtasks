package com.graphium.tasks.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.graphium.tasks.data.SortBy
import com.graphium.tasks.logic.Format
import com.graphium.tasks.logic.Views
import com.graphium.tasks.model.Db
import com.graphium.tasks.model.Priority
import com.graphium.tasks.model.Status
import com.graphium.tasks.model.Task
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarScreen(app: AppState, db: Db) {
    val settings = LocalSettings.current
    val today = LocalDate.now()
    var selectedDay by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    val selected = LocalDate.ofEpochDay(selectedDay)
    val month = YearMonth.from(selected)
    val byDay = db.live.filter { it.dueDay != null }.groupBy { it.dueDay }
    val first = if (settings.mondayFirst) DayOfWeek.MONDAY else DayOfWeek.SUNDAY
    val offset = (month.atDay(1).dayOfWeek.value - first.value + 7) % 7
    val dayTasks = Views.sort(byDay[selectedDay].orEmpty(), SortBy.DUE)

    Column(Modifier.fillMaxSize()) {
        Header(month.format(DateTimeFormatter.ofPattern("MMMM yyyy"))) {
            CircleButton(Icons.Rounded.ChevronLeft, "Previous month") { selectedDay = selected.minusMonths(1).toEpochDay() }
            CircleButton(Icons.Rounded.Today, "Today") { selectedDay = today.toEpochDay() }
            CircleButton(Icons.Rounded.ChevronRight, "Next month") { selectedDay = selected.plusMonths(1).toEpochDay() }
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 180.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            item {
                Card {
                    Column {
                        Row {
                            (0L..6L).forEach {
                                Text(
                                    first.plus(it).getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                                    Modifier.weight(1f),
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val cells = List(offset) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
                        cells.chunked(7).forEach { week ->
                            Row {
                                for (i in 0..6) {
                                    val date = week.getOrNull(i)
                                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp)) {
                                        if (date != null) {
                                            DayCell(date, date == selected, date == today, byDay[date.toEpochDay()].orEmpty()) {
                                                selectedDay = date.toEpochDay()
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { SectionTitle(Format.date(selected)) }
                    TextButton(onClick = { app.openQuickAdd(base = app.newTask().copy(dueDay = selectedDay)) }) {
                        Text("Add on this day")
                    }
                }
            }
            if (dayTasks.isEmpty()) item { EmptyState("No tasks on this day") }
            itemsIndexed(dayTasks, key = { _, t -> t.id }) { index, task ->
                TaskRow(app, db, task, index, dayTasks.size)
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, selected: Boolean, today: Boolean, tasks: List<Task>, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().clip(CircleShape)
            .background(if (selected) colors.primary else if (today) colors.primaryContainer else Color.Transparent)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            "${date.dayOfMonth}",
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) colors.onPrimary else colors.onSurface,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            tasks.filter { !it.done }.take(3).forEach { _ ->
                Box(Modifier.size(4.dp).clip(CircleShape).background(if (selected) colors.onPrimary else colors.primary))
            }
        }
    }
}

@Composable
fun BoardScreen(app: AppState, db: Db) {
    var matrix by rememberSaveable { mutableStateOf(false) }
    val showCompleted = LocalSettings.current.showCompleted
    val archived = db.lists.filter { it.archived }.map { it.id }.toSet()
    val tasks = Views.sort(db.live.filter { it.listId !in archived }, SortBy.DUE)

    Column(Modifier.fillMaxSize()) {
        Header(if (matrix) "Priority matrix" else "Board") {
            Pill("Kanban", !matrix) { matrix = false }
            Pill("Matrix", matrix, Modifier.padding(start = 6.dp)) { matrix = true }
        }
        if (matrix) {
            Matrix(app, tasks.filter { !it.done })
        } else {
            // Finished cards stay on the board for a week unless completed tasks are always shown.
            val weekAgo = System.currentTimeMillis() - 7 * 86_400_000L
            Row(
                Modifier.fillMaxSize().horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Status.entries.forEach { status ->
                    val column = tasks.filter {
                        it.status == status && (showCompleted || !it.done || (it.completedAt ?: 0L) > weekAgo)
                    }
                    Column(
                        Modifier.width(264.dp).fillMaxHeight().clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow).padding(10.dp),
                    ) {
                        SectionTitle("${status.label} · ${column.size}")
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 170.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(column, key = { it.id }) { BoardCard(app, db, it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BoardCard(app: AppState, db: Db, task: Task) {
    fun move(delta: Int) {
        val status = Status.entries.getOrNull(task.status.ordinal + delta) ?: return
        app.changed("Moved to ${status.label}", app.store.setStatus(setOf(task.id), status))
    }
    Column(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable { app.edit(task) }.padding(12.dp),
    ) {
        Text(task.title, style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(db.list(task.listId).color)
            Text(
                task.dueDate?.let { Format.date(it) } ?: db.list(task.listId).name,
                Modifier.weight(1f).padding(start = 5.dp),
                style = MaterialTheme.typography.bodySmall,
                color = priorityColor(task.priority) ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (task.status != Status.TODO) {
                IconButton(onClick = { move(-1) }) { Icon(Icons.Rounded.ChevronLeft, "Move back") }
            }
            if (task.status != Status.DONE) {
                IconButton(onClick = { move(1) }) { Icon(Icons.Rounded.ChevronRight, "Move forward") }
            }
        }
    }
}

/** Eisenhower matrix: urgent means due by tomorrow, important means starred or medium priority and up. */
@Composable
private fun Matrix(app: AppState, tasks: List<Task>) {
    val tomorrow = LocalDate.now().toEpochDay() + 1
    fun urgent(t: Task) = t.dueDay != null && t.dueDay <= tomorrow
    fun important(t: Task) = t.starred || t.priority >= Priority.MEDIUM
    val quadrants = listOf(
        "Do first" to tasks.filter { urgent(it) && important(it) },
        "Schedule" to tasks.filter { !urgent(it) && important(it) },
        "Delegate" to tasks.filter { urgent(it) && !important(it) },
        "Later" to tasks.filter { !urgent(it) && !important(it) },
    )
    Column(
        Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        quadrants.chunked(2).forEach { pair ->
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (name, list) ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainer).padding(10.dp),
                    ) {
                        Text("$name · ${list.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        LazyColumn {
                            items(list, key = { it.id }) { task ->
                                Text(
                                    task.title,
                                    Modifier.fillMaxWidth().clickable { app.edit(task) }.padding(vertical = 7.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
