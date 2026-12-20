package com.graphium.tasks

import android.app.Application
import com.graphium.tasks.data.Prefs
import com.graphium.tasks.data.TaskStore
import com.graphium.tasks.system.Notifications
import com.graphium.tasks.system.Sync

class TasksApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        val store = TaskStore.get(this)
        store.purgeTrash(Prefs.get(this).value.trashDays)
        store.onChanged = { Sync.refresh(this) }
        Sync.refresh(this)
    }
}
