package com.graphium.tasks.system

import android.content.ComponentName
import android.content.Context
import android.service.quicksettings.TileService
import com.graphium.tasks.data.Prefs

/** Brings everything outside the app's own screen up to date with the data. */
object Sync {
    fun refresh(context: Context) {
        val app = context.applicationContext
        Prefs.get(app).onChanged = { refresh(app) }
        Alarms.sync(app)
        TasksWidgetProvider.update(app)
        TileService.requestListeningState(app, ComponentName(app, TasksTileService::class.java))
    }
}
