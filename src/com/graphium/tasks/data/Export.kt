package com.graphium.tasks.data

import com.graphium.tasks.model.Db
import com.graphium.tasks.model.RepeatUnit
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

object Export {
    fun csv(db: Db): String = buildString {
        appendLine("Title,List,Priority,Status,Due date,Due time,Tags,Notes")
        for (t in db.live) {
            val row = listOf(
                t.title, db.list(t.listId).name, t.priority.label, t.status.label,
                t.dueDate?.toString().orEmpty(), t.dueTime?.toString().orEmpty(),
                t.tags.joinToString(" "), t.notes,
            )
            appendLine(row.joinToString(",") { cell(it) })
        }
    }

    private fun cell(value: String): String {
        // Stop spreadsheets from running a cell as a formula.
        val safe = if (value.firstOrNull() in listOf('=', '+', '-', '@', '\t', '\r')) "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }

    private val day = DateTimeFormatter.ofPattern("yyyyMMdd")
    private val local = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
    private val utc = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC)

    /** iCalendar VTODO, readable by calendar and CalDAV clients. */
    fun ics(db: Db): String {
        val lines = mutableListOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//GraphiumOS//Tasks//EN")
        for (t in db.live) {
            lines += "BEGIN:VTODO"
            lines += "UID:${t.id}@com.graphium.tasks"
            lines += "DTSTAMP:${utc.format(Instant.ofEpochMilli(t.createdAt))}"
            lines += "SUMMARY:${text(t.title)}"
            if (t.notes.isNotBlank()) lines += "DESCRIPTION:${text(t.notes)}"
            t.dueDate?.let { d ->
                val time = t.dueTime
                lines += if (time == null) "DUE;VALUE=DATE:${day.format(d)}" else "DUE:${local.format(d.atTime(time))}"
            }
            if (t.priority.ordinal > 0) lines += "PRIORITY:${listOf(0, 9, 5, 1)[t.priority.ordinal]}"
            lines += "STATUS:" + listOf("NEEDS-ACTION", "IN-PROCESS", "COMPLETED")[t.status.ordinal]
            if (t.tags.isNotEmpty()) lines += "CATEGORIES:" + t.tags.joinToString(",") { text(it) }
            if (t.repeat.unit != RepeatUnit.NONE) {
                val freq = listOf("", "DAILY", "WEEKLY", "MONTHLY", "YEARLY")[t.repeat.unit.ordinal]
                lines += "RRULE:FREQ=$freq;INTERVAL=${t.repeat.interval}"
            }
            lines += "END:VTODO"
        }
        lines += "END:VCALENDAR"
        return lines.joinToString("\r\n", postfix = "\r\n")
    }

    private fun text(s: String) = s.replace("\\", "\\\\").replace("\r", "")
        .replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")
}
