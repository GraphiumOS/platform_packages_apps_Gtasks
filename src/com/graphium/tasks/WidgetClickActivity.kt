package com.graphium.tasks

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import com.graphium.tasks.data.TaskStore
import com.graphium.tasks.model.Status

/** Invisible target for taps on widget rows. */
class WidgetClickActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra(MainActivity.EXTRA_ID, 0L)
        if (intent.getBooleanExtra(EXTRA_DONE, false)) {
            TaskStore.get(this).setStatus(setOf(id), Status.DONE)
        } else {
            startActivity(
                Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN)
                    .putExtra(MainActivity.EXTRA_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
        finish()
    }

    companion object {
        const val EXTRA_DONE = "done"
    }
}
