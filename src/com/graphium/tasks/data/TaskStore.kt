package com.graphium.tasks.data

import android.content.Context
import android.util.AtomicFile
import android.util.Log
import com.graphium.tasks.logic.Recurrence
import com.graphium.tasks.model.Db
import com.graphium.tasks.model.FocusSession
import com.graphium.tasks.model.Status
import com.graphium.tasks.model.Task
import com.graphium.tasks.model.TaskList
import com.graphium.tasks.model.newId
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** All data, held in memory and written atomically to one JSON file. */
class TaskStore private constructor(context: Context) {
    private val path = File(context.filesDir, "tasks.json")
    private val file = AtomicFile(path)
    private val state = MutableStateFlow(load())
    val db: StateFlow<Db> = state

    var onChanged: () -> Unit = {}

    private fun load(): Db {
        if (!path.exists()) return Db()
        return try {
            dbFromJson(file.readFully().decodeToString())
        } catch (e: Exception) {
            // Keep the unreadable file so nothing is lost when the next save happens.
            Log.e("Gtasks", "Cannot read tasks.json", e)
            path.copyTo(File(path.parentFile, "tasks.corrupt-${System.currentTimeMillis()}.json"))
            Db()
        }
    }

    /** Applies [change], saves, and returns the previous state for undo. */
    @Synchronized
    fun update(change: (Db) -> Db): Db {
        val before = state.value
        val after = change(before)
        if (after == before) return before
        val out = file.startWrite()
        try {
            out.write(after.toJsonString().toByteArray())
            file.finishWrite(out)
        } catch (e: Exception) {
            file.failWrite(out)
            throw e
        }
        state.value = after
        onChanged()
        return before
    }

    fun restoreSnapshot(snapshot: Db) = update { snapshot }

    fun save(task: Task) = update { db ->
        if (db.tasks.any { it.id == task.id }) {
            db.copy(tasks = db.tasks.map { if (it.id == task.id) task else it })
        } else {
            db.copy(tasks = db.tasks + task)
        }
    }

    private fun mapTasks(ids: Set<Long>, f: (Task) -> Task) =
        update { db -> db.copy(tasks = db.tasks.map { if (it.id in ids) f(it) else it }) }

    fun setStatus(ids: Set<Long>, status: Status): Db = update { db ->
        var tasks = db.tasks
        for (id in ids) tasks = withStatus(tasks, id, status)
        db.copy(tasks = tasks)
    }

    private fun withStatus(tasks: List<Task>, id: Long, status: Status): List<Task> {
        val task = tasks.firstOrNull { it.id == id } ?: return tasks
        if (task.status == status) return tasks
        if (status == Status.DONE) {
            val today = LocalDate.now()
            val nextDue = Recurrence.next(task.repeat, task.dueDate, today)
            val spawned = nextDue?.let {
                task.copy(
                    id = newId(),
                    dueDay = it.toEpochDay(),
                    status = Status.TODO,
                    completedAt = null,
                    spawnedId = null,
                    focusMinutes = 0,
                    createdAt = System.currentTimeMillis(),
                    subtasks = task.subtasks.map { s -> s.copy(done = false) },
                )
            }
            val done = task.copy(status = status, completedAt = System.currentTimeMillis(), spawnedId = spawned?.id)
            return tasks.map { if (it.id == id) done else it } + listOfNotNull(spawned)
        }
        // Reopening: remove the next occurrence again if it has not been worked on.
        val spawned = tasks.firstOrNull { it.id == task.spawnedId && it.status == Status.TODO }
        val reopened = task.copy(status = status, completedAt = null, spawnedId = null)
        return tasks.filter { it.id != spawned?.id }.map { if (it.id == id) reopened else it }
    }

    fun toggleDone(id: Long): Db {
        val done = db.value.task(id)?.done ?: return db.value
        return setStatus(setOf(id), if (done) Status.TODO else Status.DONE)
    }

    fun trash(ids: Set<Long>) = mapTasks(ids) { it.copy(deletedAt = System.currentTimeMillis()) }
    fun restore(ids: Set<Long>) = mapTasks(ids) { it.copy(deletedAt = null) }
    fun purge(ids: Set<Long>) = update { db -> db.copy(tasks = db.tasks.filter { it.id !in ids }) }
    fun move(ids: Set<Long>, listId: Long) = mapTasks(ids) { it.copy(listId = listId) }
    fun postpone(ids: Set<Long>, day: LocalDate) = mapTasks(ids) { it.copy(dueDay = day.toEpochDay()) }

    fun purgeTrash(days: Int) {
        if (days <= 0) return
        val limit = System.currentTimeMillis() - days * 86_400_000L
        update { db -> db.copy(tasks = db.tasks.filter { it.deletedAt == null || it.deletedAt > limit }) }
    }

    /** Swaps the manual sort position of two tasks. */
    fun swapOrder(a: Task, b: Task) = update { db ->
        db.copy(
            tasks = db.tasks.map {
                when (it.id) {
                    a.id -> it.copy(order = b.order)
                    b.id -> it.copy(order = a.order)
                    else -> it
                }
            },
        )
    }

    fun saveList(list: TaskList) = update { db ->
        if (db.lists.any { it.id == list.id }) {
            db.copy(lists = db.lists.map { if (it.id == list.id) list else it })
        } else {
            db.copy(lists = db.lists + list)
        }
    }

    fun deleteList(id: Long) {
        if (id == TaskList.INBOX) return
        update { db ->
            db.copy(
                lists = db.lists.filter { it.id != id },
                tasks = db.tasks.map { if (it.listId == id) it.copy(listId = TaskList.INBOX) else it },
            )
        }
    }

    fun saveTemplate(task: Task) = update { db ->
        val template = task.copy(id = newId(), dueDay = null, status = Status.TODO, completedAt = null, spawnedId = null, focusMinutes = 0)
        db.copy(templates = db.templates + template)
    }

    fun deleteTemplate(id: Long) = update { db -> db.copy(templates = db.templates.filter { it.id != id }) }

    fun addSession(minutes: Int, taskId: Long?) = update { db ->
        db.copy(
            sessions = db.sessions + FocusSession(System.currentTimeMillis(), minutes, taskId),
            tasks = db.tasks.map { if (it.id == taskId) it.copy(focusMinutes = it.focusMinutes + minutes) else it },
        )
    }

    /** Adds the backup to what is here; entries with the same id are taken from the backup. */
    fun merge(other: Db) = update { db ->
        db.copy(
            tasks = (other.tasks + db.tasks).distinctBy { it.id },
            lists = (other.lists + db.lists).distinctBy { it.id },
            templates = (other.templates + db.templates).distinctBy { it.id },
            sessions = (other.sessions + db.sessions).distinct(),
        )
    }

    companion object {
        @Volatile private var instance: TaskStore? = null
        fun get(context: Context): TaskStore = instance ?: synchronized(this) {
            instance ?: TaskStore(context.applicationContext).also { instance = it }
        }
    }
}
