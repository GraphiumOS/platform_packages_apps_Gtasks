package com.graphium.tasks.logic

import com.graphium.tasks.data.GroupBy
import com.graphium.tasks.data.SortBy
import com.graphium.tasks.model.Db
import com.graphium.tasks.model.Task
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

enum class SmartView(val label: String) {
    ALL("All"), TODAY("Today"), UPCOMING("Upcoming"), OVERDUE("Overdue"),
    STARRED("Starred"), NODATE("No date"), DONE("Completed"),
}

data class Filter(
    val view: SmartView = SmartView.ALL,
    val listId: Long? = null,
    val tag: String? = null,
    val query: String = "",
)

object Views {
    fun filter(db: Db, f: Filter, showCompleted: Boolean, today: LocalDate = LocalDate.now()): List<Task> {
        val day = today.toEpochDay()
        val archived = db.lists.filter { it.archived }.map { it.id }.toSet()
        val query = f.query.trim()
        return db.live.filter { t ->
            val due = t.dueDay
            val inView = when (f.view) {
                SmartView.ALL -> true
                SmartView.TODAY -> due != null && (due == day || (due < day && !t.done))
                SmartView.UPCOMING -> due != null && due > day
                SmartView.OVERDUE -> t.isOverdue()
                SmartView.STARRED -> t.starred
                SmartView.NODATE -> due == null
                SmartView.DONE -> t.done
            }
            inView &&
                (f.view == SmartView.DONE || showCompleted || !t.done || query.isNotEmpty()) &&
                (if (f.listId != null) t.listId == f.listId else t.listId !in archived) &&
                (f.tag == null || f.tag in t.tags) &&
                (query.isEmpty() || matches(t, query))
        }
    }

    private fun matches(t: Task, q: String) =
        t.title.contains(q, true) || t.notes.contains(q, true) ||
            t.tags.any { it.contains(q, true) } || t.subtasks.any { it.title.contains(q, true) }

    fun sort(tasks: List<Task>, by: SortBy): List<Task> {
        val order: Comparator<Task> = when (by) {
            SortBy.DUE -> compareBy<Task>({ it.dueDay ?: Long.MAX_VALUE }, { it.dueMinute ?: 1440 })
                .thenByDescending { it.priority.ordinal }
            SortBy.PRIORITY -> compareByDescending<Task> { it.priority.ordinal }.thenBy { it.dueDay ?: Long.MAX_VALUE }
            SortBy.TITLE -> compareBy { it.title.lowercase() }
            SortBy.CREATED -> compareByDescending { it.createdAt }
            SortBy.MANUAL -> compareBy { it.order }
        }
        return tasks.sortedWith(compareBy<Task> { it.done }.then(order))
    }

    /** Sections in display order; a single unnamed section when not grouping. */
    fun group(db: Db, tasks: List<Task>, by: GroupBy, today: LocalDate = LocalDate.now()): List<Pair<String, List<Task>>> {
        if (tasks.isEmpty()) return emptyList()
        val day = today.toEpochDay()
        return when (by) {
            GroupBy.NONE -> listOf("" to tasks)
            GroupBy.LIST -> db.lists.map { l -> l.name to tasks.filter { it.listId == l.id } }
            GroupBy.PRIORITY -> tasks.groupBy { it.priority }.toList()
                .sortedByDescending { it.first.ordinal }.map { "${it.first.label} priority" to it.second }
            GroupBy.DATE -> {
                fun bucket(t: Task): Int {
                    val due = t.dueDay
                    return when {
                        t.done -> 5
                        due == null -> 4
                        due < day -> 0
                        due == day -> 1
                        due == day + 1 -> 2
                        else -> 3
                    }
                }
                val names = listOf("Overdue", "Today", "Tomorrow", "Later", "No date", "Completed")
                val buckets = tasks.groupBy(::bucket)
                names.indices.map { names[it] to buckets[it].orEmpty() }
            }
        }.filter { it.second.isNotEmpty() }
    }

    data class Stats(
        val open: Int,
        val overdue: Int,
        val doneToday: Int,
        val doneTotal: Int,
        val streak: Int,
        /** Oldest first, seven entries ending today. */
        val week: List<Pair<LocalDate, Int>>,
        val focusToday: Int,
        val focusTotal: Int,
    )

    fun stats(db: Db, today: LocalDate = LocalDate.now()): Stats {
        val zone = ZoneId.systemDefault()
        fun dayOf(millis: Long) = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        val done = db.live.mapNotNull { it.completedAt }.map(::dayOf)
        val byDay = done.groupingBy { it }.eachCount()
        // Today only breaks the streak once it is over.
        var cursor = if (today in byDay) today else today.minusDays(1)
        var streak = 0
        while (cursor in byDay) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return Stats(
            open = db.live.count { !it.done },
            overdue = db.live.count { it.isOverdue() },
            doneToday = byDay[today] ?: 0,
            doneTotal = done.size,
            streak = streak,
            week = (6L downTo 0L).map { today.minusDays(it) }.map { it to (byDay[it] ?: 0) },
            focusToday = db.sessions.filter { dayOf(it.endedAt) == today }.sumOf { it.minutes },
            focusTotal = db.sessions.sumOf { it.minutes },
        )
    }
}
