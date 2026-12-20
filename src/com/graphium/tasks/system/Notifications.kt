package com.graphium.tasks.system

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.graphium.tasks.MainActivity
import com.graphium.tasks.R
import com.graphium.tasks.data.Prefs
import com.graphium.tasks.logic.Format
import com.graphium.tasks.model.Task

object Notifications {
    const val TAG_TASK = "task"
    private const val REMINDERS = "reminders"
    private const val SUMMARY = "summary"
    private const val FOCUS = "focus"

    fun manager(context: Context): NotificationManager = context.getSystemService(NotificationManager::class.java)

    fun createChannels(context: Context) {
        manager(context).createNotificationChannels(
            listOf(
                NotificationChannel(REMINDERS, "Task reminders", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(SUMMARY, "Daily summary", NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(FOCUS, "Focus timer", NotificationManager.IMPORTANCE_HIGH),
            ),
        )
    }

    fun open(context: Context, action: String, id: Long = 0L): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(action)
            .putExtra(MainActivity.EXTRA_ID, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return PendingIntent.getActivity(
            context, (action + id).hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun builder(context: Context, channel: String) = Notification.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat_task)
        .setAutoCancel(true)

    fun reminder(context: Context, task: Task) {
        val settings = Prefs.get(context).value
        val hide = settings.privateNotifications
        val due = Format.due(context, task, settings.clock).orEmpty()
        fun action(label: String, action: String) = Notification.Action.Builder(
            null, label, TaskReceiver.pending(context, action, task.id),
        ).build()
        val notification = builder(context, REMINDERS)
            .setContentTitle(if (hide) "Task reminder" else task.title)
            .setContentText(if (hide) "Open Tasks to see it" else due)
            .setContentIntent(open(context, MainActivity.ACTION_OPEN, task.id))
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setOngoing(settings.persistentReminders)
            .addAction(action("Done", TaskReceiver.DONE))
            .addAction(action("Snooze ${settings.snoozeMinutes} min", TaskReceiver.SNOOZE))
            .build()
        manager(context).notify(TAG_TASK, task.id.hashCode(), notification)
    }

    fun cancel(context: Context, id: Long) = manager(context).cancel(TAG_TASK, id.hashCode())

    fun summary(context: Context, today: Int, overdue: Int) {
        val text = "$today due today" + if (overdue > 0) " · $overdue overdue" else ""
        manager(context).notify(
            1,
            builder(context, SUMMARY)
                .setContentTitle("Your day")
                .setContentText(text)
                .setContentIntent(open(context, MainActivity.ACTION_TODAY))
                .build(),
        )
    }

    fun focus(context: Context, title: String, text: String, endAt: Long?) {
        val builder = builder(context, FOCUS)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open(context, MainActivity.ACTION_FOCUS))
        if (endAt != null) {
            builder.setWhen(endAt).setUsesChronometer(true).setChronometerCountDown(true)
                .setOngoing(true).setOnlyAlertOnce(true).setAutoCancel(false)
        }
        // The running countdown and the "finished" alert use different ids, so the alert makes a sound.
        manager(context).notify(if (endAt != null) 2 else 3, builder.build())
    }

    fun cancelFocus(context: Context) = manager(context).cancel(2)
}
