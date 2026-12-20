package com.graphium.tasks.logic

import android.content.Context
import android.text.format.DateFormat
import com.graphium.tasks.model.Repeat
import com.graphium.tasks.model.RepeatUnit
import com.graphium.tasks.model.Task
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

object Format {
    fun time(context: Context, minute: Int, clock: Int): String {
        val h24 = if (clock == 0) DateFormat.is24HourFormat(context) else clock == 24
        return LocalTime.of(minute / 60, minute % 60).format(DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a"))
    }

    fun date(date: LocalDate, today: LocalDate = LocalDate.now()): String = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "EEE, d MMM" else "d MMM yyyy"))
    }

    fun due(context: Context, task: Task, clock: Int): String? {
        val d = task.dueDate ?: return null
        val t = task.dueMinute ?: return date(d)
        return date(d) + " · " + time(context, t, clock)
    }

    fun repeat(r: Repeat): String {
        if (r.unit == RepeatUnit.NONE) return "Never"
        if (r.interval <= 1) return r.unit.label
        val noun = listOf("", "days", "weeks", "months", "years")[r.unit.ordinal]
        return "Every ${r.interval} $noun"
    }

    fun reminder(minutes: Int?): String = when {
        minutes == null || minutes < 0 -> "None"
        minutes == 0 -> "At due time"
        minutes < 60 -> "$minutes min before"
        minutes < 1440 -> "${minutes / 60} h before"
        else -> "${minutes / 1440} d before"
    }

    fun duration(minutes: Int): String = when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}
