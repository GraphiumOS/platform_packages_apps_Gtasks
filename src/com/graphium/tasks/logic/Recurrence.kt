package com.graphium.tasks.logic

import com.graphium.tasks.model.Repeat
import com.graphium.tasks.model.RepeatUnit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

object Recurrence {
    /** The date of the next occurrence, or null if the series does not continue. */
    fun next(repeat: Repeat, due: LocalDate?, completed: LocalDate): LocalDate? {
        if (repeat.unit == RepeatUnit.NONE) return null
        val base = if (repeat.fromCompletion || due == null) completed else due
        var date = step(repeat, base)
        // An overdue series skips the missed dates instead of creating another overdue task.
        while (date.isBefore(completed)) date = step(repeat, date)
        val until = repeat.until
        return if (until != null && date.toEpochDay() > until) null else date
    }

    private fun step(repeat: Repeat, from: LocalDate): LocalDate {
        val n = repeat.interval.coerceAtLeast(1).toLong()
        return when (repeat.unit) {
            RepeatUnit.NONE, RepeatUnit.DAY -> from.plusDays(n)
            RepeatUnit.WEEK -> nextWeekly(repeat, from, n)
            RepeatUnit.MONTH -> anchored(from.plusMonths(n), repeat.anchorDay)
            RepeatUnit.YEAR -> anchored(from.plusYears(n), repeat.anchorDay)
        }
    }

    private fun anchored(date: LocalDate, anchorDay: Int): LocalDate =
        if (anchorDay <= 0) date else date.withDayOfMonth(minOf(anchorDay, date.lengthOfMonth()))

    private fun nextWeekly(repeat: Repeat, from: LocalDate, n: Long): LocalDate {
        if (repeat.weekdays and 0x7F == 0) return from.plusWeeks(n)
        fun selected(d: DayOfWeek) = repeat.weekdays and (1 shl (d.value - 1)) != 0
        var date = from.plusDays(1)
        while (date.dayOfWeek != DayOfWeek.MONDAY) {
            if (selected(date.dayOfWeek)) return date
            date = date.plusDays(1)
        }
        date = from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(n)
        while (!selected(date.dayOfWeek)) date = date.plusDays(1)
        return date
    }
}
