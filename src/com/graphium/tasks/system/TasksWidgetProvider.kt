package com.graphium.tasks.system

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.graphium.tasks.MainActivity
import com.graphium.tasks.R
import com.graphium.tasks.WidgetClickActivity
import com.graphium.tasks.data.Prefs
import com.graphium.tasks.data.SortBy
import com.graphium.tasks.data.TaskStore
import com.graphium.tasks.logic.Format
import com.graphium.tasks.logic.Views

class TasksWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = update(context)

    companion object {
        fun update(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, TasksWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val settings = Prefs.get(context).value
            val db = TaskStore.get(context).db.value
            val open = Views.sort(db.live.filter { !it.done }, SortBy.DUE)
            val views = RemoteViews(context.packageName, R.layout.widget_tasks)
            val hidden = settings.appLock || settings.privateNotifications
            views.setTextViewText(R.id.widget_title, "Tasks · ${open.size} open")
            views.setOnClickPendingIntent(R.id.widget_title, Notifications.open(context, MainActivity.ACTION_TODAY))
            views.setOnClickPendingIntent(R.id.widget_add, Notifications.open(context, MainActivity.ACTION_NEW))

            val template = PendingIntent.getActivity(
                context, 0, Intent(context, WidgetClickActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            views.setPendingIntentTemplate(R.id.widget_list, template)

            val items = RemoteViews.RemoteCollectionItems.Builder().setViewTypeCount(1).setHasStableIds(true)
            if (!hidden) {
                open.take(30).forEach { task ->
                    val row = RemoteViews(context.packageName, R.layout.widget_task_row)
                    row.setTextViewText(R.id.row_title, task.title)
                    row.setTextViewText(R.id.row_due, Format.due(context, task, settings.clock) ?: db.list(task.listId).name)
                    row.setOnClickFillInIntent(
                        R.id.row_check,
                        Intent().putExtra(WidgetClickActivity.EXTRA_DONE, true).putExtra(MainActivity.EXTRA_ID, task.id),
                    )
                    row.setOnClickFillInIntent(R.id.row_root, Intent().putExtra(MainActivity.EXTRA_ID, task.id))
                    items.addItem(task.id, row)
                }
            }
            views.setRemoteAdapter(R.id.widget_list, items.build())
            manager.updateAppWidget(ids, views)
        }
    }
}
