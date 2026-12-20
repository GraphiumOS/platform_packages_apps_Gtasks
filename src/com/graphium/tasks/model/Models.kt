package com.graphium.tasks.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.random.Random

fun newId(): Long = Random.nextLong(1L, Long.MAX_VALUE)

enum class Priority(val label: String) { NONE("None"), LOW("Low"), MEDIUM("Medium"), HIGH("High") }

enum class Status(val label: String) { TODO("To do"), DOING("In progress"), DONE("Done") }

enum class RepeatUnit(val label: String) { NONE("Never"), DAY("Daily"), WEEK("Weekly"), MONTH("Monthly"), YEAR("Yearly") }

data class Repeat(
    val unit: RepeatUnit = RepeatUnit.NONE,
    val interval: Int = 1,
    /** Bit 0 = Monday ... bit 6 = Sunday. Only used by weekly repeats. */
    val weekdays: Int = 0,
    /** Day of month the series started on, so that 31 Jan does not drift to the 28th. */
    val anchorDay: Int = 0,
    val fromCompletion: Boolean = false,
    val until: Long? = null,
)

data class Subtask(val id: Long = newId(), val title: String, val done: Boolean = false)

data class Attachment(val name: String, val uri: String)

data class Task(
    val id: Long = newId(),
    val title: String = "",
    val notes: String = "",
    val listId: Long = TaskList.INBOX,
    val tags: List<String> = emptyList(),
    val priority: Priority = Priority.NONE,
    val status: Status = Status.TODO,
    /** Epoch day. */
    val dueDay: Long? = null,
    /** Minutes after midnight; only meaningful together with dueDay. */
    val dueMinute: Int? = null,
    /** Minutes before the due time, or null for no reminder. */
    val reminder: Int? = null,
    val repeat: Repeat = Repeat(),
    val subtasks: List<Subtask> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val starred: Boolean = false,
    val estimateMinutes: Int = 0,
    val focusMinutes: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val completedAt: Long? = null,
    val deletedAt: Long? = null,
    val order: Long = System.currentTimeMillis(),
    /** The next occurrence created when this repeating task was completed. */
    val spawnedId: Long? = null,
) {
    val done: Boolean get() = status == Status.DONE
    val dueDate: LocalDate? get() = dueDay?.let { LocalDate.ofEpochDay(it) }
    val dueTime: LocalTime? get() = dueMinute?.let { LocalTime.of(it / 60, it % 60) }

    fun isOverdue(now: LocalDateTime = LocalDateTime.now()): Boolean {
        val date = dueDate ?: return false
        if (done) return false
        val time = dueTime ?: return date.isBefore(now.toLocalDate())
        return date.atTime(time).isBefore(now)
    }
}

data class TaskList(
    val id: Long = newId(),
    val name: String,
    val color: Int,
    val archived: Boolean = false,
) {
    companion object {
        const val INBOX = 1L
        val COLORS = listOf(
            0xFF2B5CE6.toInt(), 0xFF0EA5E9.toInt(), 0xFF10B981.toInt(), 0xFFF59E0B.toInt(),
            0xFFE11D48.toInt(), 0xFF8B5CF6.toInt(), 0xFF64748B.toInt(), 0xFFEA580C.toInt(),
        )
    }
}

data class FocusSession(val endedAt: Long, val minutes: Int, val taskId: Long?)

data class Db(
    val tasks: List<Task> = emptyList(),
    val lists: List<TaskList> = listOf(TaskList(TaskList.INBOX, "Inbox", TaskList.COLORS[0])),
    val templates: List<Task> = emptyList(),
    val sessions: List<FocusSession> = emptyList(),
) {
    val live: List<Task> get() = tasks.filter { it.deletedAt == null }
    val trash: List<Task> get() = tasks.filter { it.deletedAt != null }
    fun task(id: Long): Task? = tasks.firstOrNull { it.id == id }
    fun list(id: Long): TaskList = lists.firstOrNull { it.id == id } ?: lists.first()
    val allTags: List<String> get() = live.flatMap { it.tags }.distinct().sorted()
}
