package com.graphium.tasks.system

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.graphium.tasks.MainActivity
import com.graphium.tasks.data.TaskStore
import java.time.LocalDate

/** Shows how many tasks are due and opens quick add. */
class TasksTileService : TileService() {
    override fun onStartListening() {
        val tile = qsTile ?: return
        val today = LocalDate.now().toEpochDay()
        val due = TaskStore.get(this).db.value.live.count { !it.done && (it.dueDay ?: Long.MAX_VALUE) <= today }
        tile.label = "New task"
        tile.subtitle = if (due == 0) "Nothing due" else "$due due"
        tile.state = if (due == 0) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        tile.updateTile()
    }

    override fun onClick() {
        if (isLocked) unlockAndRun { openQuickAdd() } else openQuickAdd()
    }

    @Suppress("DEPRECATION")
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private fun openQuickAdd() {
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(Notifications.open(this, MainActivity.ACTION_NEW))
        } else {
            startActivityAndCollapse(
                Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_NEW)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}
