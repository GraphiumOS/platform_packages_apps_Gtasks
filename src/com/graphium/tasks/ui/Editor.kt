package com.graphium.tasks.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import com.graphium.tasks.logic.Format
import com.graphium.tasks.model.Db
import com.graphium.tasks.model.Priority
import com.graphium.tasks.model.Repeat
import com.graphium.tasks.model.RepeatUnit
import com.graphium.tasks.model.Status
import com.graphium.tasks.model.Subtask
import com.graphium.tasks.model.Task
import com.graphium.tasks.model.newId
import com.graphium.tasks.system.Focus
import java.time.LocalDate

private val REMINDERS = listOf(-1, 0, 5, 10, 15, 30, 60, 120, 1440, 2880, 10080)

fun reminderLabel(minutes: Int) = Format.reminder(minutes.takeIf { it >= 0 })

private fun shareText(task: Task): String = buildString {
    append(task.title)
    task.dueDate?.let { append("\nDue $it ${task.dueTime ?: ""}") }
    if (task.notes.isNotBlank()) append("\n\n${task.notes}")
    task.subtasks.forEach { append("\n${if (it.done) "[x]" else "[ ]"} ${it.title}") }
}

@Composable
fun Editor(app: AppState, db: Db, task: Task, onAttach: () -> Unit) {
    val context = LocalContext.current
    val settings = LocalSettings.current
    var dateDialog by remember { mutableStateOf(false) }
    var timeDialog by remember { mutableStateOf(false) }
    var untilDialog by remember { mutableStateOf(false) }
    var discard by remember { mutableStateOf(false) }
    var newStep by remember { mutableStateOf("") }
    var newTag by remember { mutableStateOf("") }
    val exists = db.task(task.id) != null

    fun set(t: Task) {
        app.draft = t
    }

    fun close() {
        if (task != app.draftOriginal) discard = true else app.closeEditor()
    }

    /** The draft including anything still sitting in the "add" fields. */
    fun complete(): Task {
        var t = task.copy(title = task.title.trim())
        if (newStep.isNotBlank()) t = t.copy(subtasks = t.subtasks + Subtask(title = newStep.trim()))
        val tag = newTag.trim().removePrefix("#")
        if (tag.isNotEmpty()) t = t.copy(tags = (t.tags + tag).distinct())
        if (t.repeat.unit != RepeatUnit.NONE) {
            val anchor = t.dueDate ?: LocalDate.now()
            t = t.copy(dueDay = anchor.toEpochDay(), repeat = t.repeat.copy(anchorDay = anchor.dayOfMonth))
        }
        if (t.dueDay == null) t = t.copy(dueMinute = null)
        return t
    }

    fun save() {
        val t = complete()
        val wanted = t.status
        val previous = db.task(t.id)?.status ?: Status.TODO
        // Saved with the old status first, so that completing also creates the next repeat.
        app.store.save(t.copy(status = previous))
        app.store.setStatus(setOf(t.id), wanted)
        app.closeEditor()
    }

    BackHandler { close() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Header(if (exists) "Edit task" else "New task") {
                CircleButton(Icons.Rounded.Close, "Close") { close() }
                Button(onClick = { save() }, enabled = task.title.isNotBlank(), modifier = Modifier.padding(start = 8.dp)) {
                    Text("Save")
                }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    task.title, { set(task.copy(title = it)) }, Modifier.fillMaxWidth(),
                    label = { Text("Title") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                OutlinedTextField(
                    task.notes, { set(task.copy(notes = it)) }, Modifier.fillMaxWidth(),
                    label = { Text("Notes") }, minLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Card {
                    PillGroup("Priority", Priority.entries, task.priority, { it.label }) { set(task.copy(priority = it)) }
                    PillGroup("Status", Status.entries, task.status, { it.label }) { set(task.copy(status = it)) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    ChoiceItem("List", db.lists.map { it.id }, task.listId, { db.list(it).name }, 0, 4) {
                        set(task.copy(listId = it))
                    }
                    Item("Due date", task.dueDate?.let { Format.date(it) } ?: "None", Icons.Rounded.Event, 1, 4, { dateDialog = true })
                    Item(
                        "Due time",
                        task.dueMinute?.let { Format.time(context, it, settings.clock) } ?: "All day",
                        Icons.Rounded.Schedule, 2, 4, { timeDialog = true },
                    )
                    ChoiceItem("Reminder", REMINDERS, task.reminder ?: -1, ::reminderLabel, 3, 4) {
                        set(task.copy(reminder = it.takeIf { m -> m >= 0 }))
                    }
                }
                RepeatCard(task.repeat, { set(task.copy(repeat = it)) }) { untilDialog = true }
                Card {
                    Text("Steps", style = MaterialTheme.typography.titleSmall)
                    task.subtasks.forEachIndexed { index, step ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(step.done, { done ->
                                set(task.copy(subtasks = task.subtasks.map { if (it.id == step.id) it.copy(done = done) else it }))
                            })
                            Text(step.title, Modifier.weight(1f))
                            if (index > 0) {
                                IconButton(onClick = {
                                    val list = task.subtasks.toMutableList()
                                    list.add(index - 1, list.removeAt(index))
                                    set(task.copy(subtasks = list))
                                }) { Icon(Icons.Rounded.KeyboardArrowUp, "Move up") }
                            }
                            IconButton(onClick = { set(task.copy(subtasks = task.subtasks.filter { it.id != step.id })) }) {
                                Icon(Icons.Rounded.Close, "Remove step")
                            }
                        }
                    }
                    fun addStep() {
                        if (newStep.isBlank()) return
                        set(task.copy(subtasks = task.subtasks + Subtask(title = newStep.trim())))
                        newStep = ""
                    }
                    OutlinedTextField(
                        newStep, { newStep = it }, Modifier.fillMaxWidth(), placeholder = { Text("Add a step") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { addStep() }),
                        trailingIcon = { IconButton(onClick = { addStep() }) { Icon(Icons.Rounded.Add, "Add step") } },
                    )
                }
                Card {
                    Text("Tags", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (task.tags + db.allTags).distinct().forEach { tag ->
                            Pill("#$tag", tag in task.tags) {
                                set(task.copy(tags = if (tag in task.tags) task.tags - tag else task.tags + tag))
                            }
                        }
                    }
                    OutlinedTextField(
                        newTag, { newTag = it.replace(" ", "") }, Modifier.fillMaxWidth(),
                        placeholder = { Text("New tag") }, singleLine = true,
                    )
                }
                Card {
                    Text("Attachments", style = MaterialTheme.typography.titleSmall)
                    task.attachments.forEach { file ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TextButton(modifier = Modifier.weight(1f), onClick = {
                                val view = Intent(Intent.ACTION_VIEW)
                                    .setDataAndType(Uri.parse(file.uri), context.contentResolver.getType(Uri.parse(file.uri)))
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                runCatching { context.startActivity(view) }
                                    .onFailure { app.notice = Notice("Cannot open this file") }
                            }) { Text(file.name) }
                            IconButton(onClick = { set(task.copy(attachments = task.attachments - file)) }) {
                                Icon(Icons.Rounded.Close, "Remove attachment")
                            }
                        }
                    }
                    FilledTonalButton(onClick = onAttach) { Text("Attach a file") }
                }
                Card {
                    Stepper("Estimate", task.estimateMinutes, 0..6000, 15, { if (it == 0) "None" else Format.duration(it) }) {
                        set(task.copy(estimateMinutes = it))
                    }
                    if (task.focusMinutes > 0) Text("Focused so far: ${Format.duration(task.focusMinutes)}")
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Starred", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        Switch(task.starred, { set(task.copy(starred = it)) })
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Item("Share", null, Icons.Rounded.Share, 0, if (exists) 5 else 2, {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, shareText(complete()))
                        context.startActivity(Intent.createChooser(send, "Share task"))
                    })
                    Item("Save as template", null, Icons.Rounded.BookmarkAdd, 1, if (exists) 5 else 2, {
                        app.store.saveTemplate(complete())
                        app.notice = Notice("Template saved")
                    })
                    if (exists) {
                        Item("Focus on this task", null, Icons.Rounded.Timer, 2, 5, {
                            save()
                            Focus.setTask(context, task.id)
                            app.page = null
                            app.tab = Tab.FOCUS
                        })
                        Item("Duplicate", null, Icons.Rounded.ContentCopy, 3, 5, {
                            app.store.save(
                                complete().copy(
                                    id = newId(), status = Status.TODO, completedAt = null, spawnedId = null,
                                    focusMinutes = 0, createdAt = System.currentTimeMillis(), order = System.currentTimeMillis(),
                                ),
                            )
                            app.closeEditor()
                        })
                        Item("Move to trash", null, Icons.Rounded.DeleteOutline, 4, 5, {
                            app.changed("Moved to trash", app.store.trash(setOf(task.id)))
                            app.closeEditor()
                        })
                    }
                }
            }
        }
    }

    if (dateDialog) {
        DateDialog(task.dueDay, { dateDialog = false }) {
            dateDialog = false
            set(if (it == null) task.copy(dueDay = null, dueMinute = null, repeat = Repeat()) else task.copy(dueDay = it))
        }
    }
    if (timeDialog) {
        TimeDialog(task.dueMinute ?: settings.allDayMinute, { timeDialog = false }) {
            timeDialog = false
            set(task.copy(dueMinute = it, dueDay = task.dueDay ?: it?.let { LocalDate.now().toEpochDay() }))
        }
    }
    if (untilDialog) {
        DateDialog(task.repeat.until, { untilDialog = false }) {
            untilDialog = false
            set(task.copy(repeat = task.repeat.copy(until = it)))
        }
    }
    if (discard) {
        ConfirmDialog("Discard your changes?", "Discard", { discard = false }) {
            discard = false
            app.closeEditor()
        }
    }
}

@Composable
private fun RepeatCard(repeat: Repeat, onChange: (Repeat) -> Unit, onPickEnd: () -> Unit) {
    Card {
        PillGroup("Repeat", RepeatUnit.entries, repeat.unit, { it.label }) { onChange(repeat.copy(unit = it)) }
        if (repeat.unit == RepeatUnit.NONE) return@Card
        Stepper("Every", repeat.interval, 1..99) { onChange(repeat.copy(interval = it)) }
        if (repeat.unit == RepeatUnit.WEEK) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEachIndexed { i, day ->
                    Pill(day, repeat.weekdays and (1 shl i) != 0) { onChange(repeat.copy(weekdays = repeat.weekdays xor (1 shl i))) }
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Count from completion date", Modifier.weight(1f))
            Switch(repeat.fromCompletion, { onChange(repeat.copy(fromCompletion = it)) })
        }
        TextButton(onClick = onPickEnd) {
            Text(repeat.until?.let { "Ends ${Format.date(LocalDate.ofEpochDay(it))}" } ?: "Set an end date")
        }
    }
}
