package com.graphium.tasks.logic

import com.graphium.tasks.model.Priority
import com.graphium.tasks.model.Repeat
import com.graphium.tasks.model.RepeatUnit
import com.graphium.tasks.model.Task
import com.graphium.tasks.model.TaskList
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/**
 * Turns "Pay rent tomorrow 5pm #home @Work !high every month" into a task.
 * Anything that is not recognised stays in the title.
 */
object QuickAdd {
    private val days = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
    private val months = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    private const val DAY = "(mon|monday|tue|tuesday|wed|wednesday|thu|thursday|fri|friday|sat|saturday|sun|sunday)"
    private const val MONTH = "(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*"

    private fun rx(body: String) = Regex("(?<=^|\\s)(?:$body)(?=\\s|$)", RegexOption.IGNORE_CASE)

    fun parse(input: String, base: Task, lists: List<TaskList>, now: LocalDateTime = LocalDateTime.now()): Task {
        var text = input.trim()
        var task = base
        val today = now.toLocalDate()
        var date: LocalDate? = null
        var minute: Int? = null

        /** Removes the first match that [use] accepts. */
        fun take(regex: Regex, use: (List<String>) -> Boolean) {
            val match = regex.find(text) ?: return
            if (use(match.groupValues)) text = text.removeRange(match.range)
        }

        val tags = rx("#([\\p{L}\\p{N}_-]+)").findAll(text).map { it.groupValues[1] }.toList()
        if (tags.isNotEmpty()) {
            text = text.replace(rx("#[\\p{L}\\p{N}_-]+"), "")
            task = task.copy(tags = (task.tags + tags).distinct())
        }
        take(rx("@([\\p{L}\\p{N}_-]+)")) { g ->
            val list = lists.firstOrNull { it.name.replace(" ", "").equals(g[1], ignoreCase = true) }
            if (list != null) task = task.copy(listId = list.id)
            list != null
        }
        take(rx("!(high|medium|med|low|1|2|3)")) { g ->
            val p = when (g[1].lowercase()) {
                "high", "1" -> Priority.HIGH
                "medium", "med", "2" -> Priority.MEDIUM
                else -> Priority.LOW
            }
            task = task.copy(priority = p)
            true
        }

        take(rx("every\\s+(?:(\\d{1,3})\\s+)?(day|week|month|year)s?|(daily|weekly|monthly|yearly)")) { g ->
            val word = g[2].ifEmpty { g[3] }.lowercase()
            val unit = when (word) {
                "day", "daily" -> RepeatUnit.DAY
                "week", "weekly" -> RepeatUnit.WEEK
                "month", "monthly" -> RepeatUnit.MONTH
                else -> RepeatUnit.YEAR
            }
            task = task.copy(repeat = Repeat(unit, g[1].toIntOrNull()?.coerceAtLeast(1) ?: 1))
            true
        }
        take(rx("every\\s+$DAY")) { g ->
            val index = days.indexOf(g[1].take(3).lowercase())
            task = task.copy(repeat = Repeat(RepeatUnit.WEEK, weekdays = 1 shl index))
            date = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.of(index + 1)))
            true
        }

        take(rx("today|tonight|tomorrow|next\\s+week|next\\s+month")) { g ->
            val word = g[0].lowercase()
            date = when {
                word == "tomorrow" -> today.plusDays(1)
                word.endsWith("week") -> today.plusWeeks(1)
                word.endsWith("month") -> today.plusMonths(1)
                else -> today
            }
            if (word == "tonight") minute = 20 * 60
            true
        }
        take(rx("in\\s+(\\d{1,3})\\s+(day|week|month)s?")) { g ->
            val n = g[1].toLong()
            date = when (g[2].lowercase()) {
                "day" -> today.plusDays(n)
                "week" -> today.plusWeeks(n)
                else -> today.plusMonths(n)
            }
            true
        }
        take(rx("(\\d{4})-(\\d{2})-(\\d{2})")) { g ->
            val d = dateOrNull(g[1].toInt(), g[2].toInt(), g[3].toInt())
            if (d != null) date = d
            d != null
        }
        fun monthDay(day: Int, name: String): Boolean {
            val month = months.indexOf(name.lowercase()) + 1
            var d = dateOrNull(today.year, month, day) ?: return false
            if (d.isBefore(today)) d = d.plusYears(1)
            date = d
            return true
        }
        take(rx("(\\d{1,2})(?:st|nd|rd|th)?\\s+$MONTH")) { g -> monthDay(g[1].toInt(), g[2]) }
        take(rx("$MONTH\\s+(\\d{1,2})(?:st|nd|rd|th)?")) { g -> monthDay(g[2].toInt(), g[1]) }
        // Short forms need "on" or "next": "Sun cream" or "wed planner" are not dates.
        take(rx("(?:(?:on|next)\\s+$DAY|(monday|tuesday|wednesday|thursday|friday|saturday|sunday))")) { g ->
            val name = g[1].ifEmpty { g[2] }.take(3).lowercase()
            date = today.with(TemporalAdjusters.next(DayOfWeek.of(days.indexOf(name) + 1)))
            true
        }

        take(rx("(?:at\\s+)?(\\d{1,2})(?::([0-5]\\d))?\\s*(am|pm)")) { g ->
            val h = g[1].toInt()
            if (h in 1..12) minute = (h % 12 + if (g[3].equals("pm", true)) 12 else 0) * 60 + (g[2].toIntOrNull() ?: 0)
            h in 1..12
        }
        take(rx("(?:at\\s+)?([01]?\\d|2[0-3]):([0-5]\\d)")) { g ->
            minute = g[1].toInt() * 60 + g[2].toInt()
            true
        }

        var day = date
        val time = minute
        if (day == null && time != null) {
            day = if (time <= now.hour * 60 + now.minute) today.plusDays(1) else today
        }
        if (day != null) task = task.copy(dueDay = day.toEpochDay(), dueMinute = time)
        if (task.repeat.unit != RepeatUnit.NONE) {
            val anchor = task.dueDate ?: today
            task = task.copy(dueDay = anchor.toEpochDay(), repeat = task.repeat.copy(anchorDay = anchor.dayOfMonth))
        }
        return task.copy(title = text.replace(Regex("\\s+"), " ").trim())
    }

    private fun dateOrNull(y: Int, m: Int, d: Int): LocalDate? =
        try { LocalDate.of(y, m, d) } catch (e: DateTimeException) { null }
}
