package com.graphium.tasks.system

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.graphium.tasks.data.TaskStore
import com.graphium.tasks.model.Status
import java.time.LocalDate

class TaskReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.data?.lastPathSegment?.toLongOrNull() ?: 0L
        val store = TaskStore.get(context)
        when (intent.action) {
            REMIND -> {
                Alarms.fired(context, id)
                val task = store.db.value.task(id)
                if (task != null && !task.done && task.deletedAt == null) Notifications.reminder(context, task)
            }
            DONE -> {
                Notifications.cancel(context, id)
                store.setStatus(setOf(id), Status.DONE)
            }
            SNOOZE -> {
                Notifications.cancel(context, id)
                Alarms.snooze(context, id)
            }
            SUMMARY -> {
                val today = LocalDate.now().toEpochDay()
                val open = store.db.value.live.filter { !it.done }
                val due = open.count { it.dueDay == today }
                val overdue = open.count { it.isOverdue() }
                if (due + overdue > 0) Notifications.summary(context, due, overdue)
                Alarms.sync(context)
            }
            FOCUS_END -> Focus.finishIfDue(context)
            Intent.ACTION_BOOT_COMPLETED -> {
                Alarms.catchUp(context)
                Sync.refresh(context)
                Focus.restore(context)
            }
            Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                Sync.refresh(context)
                Focus.restore(context)
            }
        }
    }

    companion object {
        const val REMIND = "com.graphium.tasks.REMIND"
        const val DONE = "com.graphium.tasks.DONE"
        const val SNOOZE = "com.graphium.tasks.SNOOZE"
        const val SUMMARY = "com.graphium.tasks.SUMMARY"
        const val FOCUS_END = "com.graphium.tasks.FOCUS_END"

        fun pending(context: Context, action: String, id: Long): PendingIntent {
            val intent = Intent(context, TaskReceiver::class.java).setAction(action)
                .setData(Uri.parse("gtasks://task/$id"))
            return PendingIntent.getBroadcast(
                context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
