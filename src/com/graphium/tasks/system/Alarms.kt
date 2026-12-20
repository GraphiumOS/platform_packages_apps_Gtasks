package com.graphium.tasks.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import com.graphium.tasks.data.Prefs
import com.graphium.tasks.data.TaskStore
import com.graphium.tasks.model.Task
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

object Alarms {
    private const val MAX = 200

    private fun state(context: Context) = context.getSharedPreferences("alarms", Context.MODE_PRIVATE)

    fun set(context: Context, at: Long, intent: PendingIntent) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        if (alarms.canScheduleExactAlarms()) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    fun cancel(context: Context, intent: PendingIntent) =
        context.getSystemService(AlarmManager::class.java).cancel(intent)

    private fun millis(date: LocalDate, minute: Int): Long =
        date.atTime(LocalTime.of(minute / 60, minute % 60)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun trigger(task: Task, allDayMinute: Int): Long? {
        val date = task.dueDate ?: return null
        val before = task.reminder?.takeIf { it >= 0 } ?: return null
        return millis(date, task.dueMinute ?: allDayMinute) - before * 60_000L
    }

    fun snooze(context: Context, id: Long) {
        val until = System.currentTimeMillis() + Prefs.get(context).value.snoozeMinutes * 60_000L
        state(context).edit().putLong("snooze:$id", until).apply()
        sync(context)
    }

    fun fired(context: Context, id: Long) {
        state(context).edit().remove("snooze:$id").apply()
    }

    /** Makes the scheduled alarms match the tasks. */
    fun sync(context: Context) {
        val settings = Prefs.get(context).value
        val state = state(context)
        val now = System.currentTimeMillis()
        val open = TaskStore.get(context).db.value.live.filter { !it.done }
        val desired = open.mapNotNull { t ->
            val snoozed = state.getLong("snooze:${t.id}", 0L).takeIf { it > now }
            val at = snoozed ?: trigger(t, settings.allDayMinute)?.takeIf { it > now }
            at?.let { t.id to it }
        }.sortedBy { it.second }.take(MAX)

        val ids = desired.map { it.first.toString() }.toSet()
        for (old in state.getStringSet("scheduled", emptySet()).orEmpty() - ids) {
            cancel(context, TaskReceiver.pending(context, TaskReceiver.REMIND, old.toLong()))
        }
        for ((id, at) in desired) set(context, at, TaskReceiver.pending(context, TaskReceiver.REMIND, id))
        state.edit().putStringSet("scheduled", ids).apply()

        val summary = TaskReceiver.pending(context, TaskReceiver.SUMMARY, 0L)
        if (settings.dailySummary) {
            var at = millis(LocalDate.now(), settings.summaryMinute)
            if (at <= now) at = millis(LocalDate.now().plusDays(1), settings.summaryMinute)
            set(context, at, summary)
        } else {
            cancel(context, summary)
        }

        // Remove reminders for tasks that are finished or gone.
        val openIds = open.map { it.id.hashCode() }.toSet()
        val manager = Notifications.manager(context)
        for (n in manager.activeNotifications) {
            if (n.tag == Notifications.TAG_TASK && n.id !in openIds) manager.cancel(n.tag, n.id)
        }
    }

    /** After a reboot, shows reminders that came due while the device was off (last 24 hours). */
    fun catchUp(context: Context) {
        val settings = Prefs.get(context).value
        val now = System.currentTimeMillis()
        TaskStore.get(context).db.value.live.filter { !it.done }.forEach { t ->
            val at = trigger(t, settings.allDayMinute) ?: return@forEach
            if (at in (now - 86_400_000L)..now) Notifications.reminder(context, t)
        }
    }
}
