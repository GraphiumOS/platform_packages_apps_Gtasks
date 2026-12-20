package com.graphium.tasks.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import com.graphium.tasks.data.Prefs
import com.graphium.tasks.data.StartTab
import com.graphium.tasks.data.TaskStore
import com.graphium.tasks.logic.Filter
import com.graphium.tasks.model.Db
import com.graphium.tasks.model.Task

enum class Tab(val label: String) { TASKS("Tasks"), CALENDAR("Calendar"), BOARD("Board"), FOCUS("Focus"), MORE("More") }

enum class Page(val label: String) { SETTINGS("Settings"), INSIGHTS("Insights"), LISTS("Lists & tags"), TEMPLATES("Templates"), TRASH("Trash") }

data class Notice(val text: String, val undo: Db? = null)

/** Screen state that must survive rotation and the app lock. */
class AppState(app: Application) : AndroidViewModel(app) {
    val store = TaskStore.get(app)
    val prefs = Prefs.get(app)

    var tab by mutableStateOf(
        when (prefs.value.startTab) {
            StartTab.TASKS -> Tab.TASKS
            StartTab.CALENDAR -> Tab.CALENDAR
            StartTab.BOARD -> Tab.BOARD
            StartTab.FOCUS -> Tab.FOCUS
        },
    )
    var page by mutableStateOf<Page?>(null)
    var filter by mutableStateOf(Filter())
    var selection by mutableStateOf(emptySet<Long>())
    var draft by mutableStateOf<Task?>(null)
    var draftOriginal: Task? = null
    var quickAdd by mutableStateOf<String?>(null)
    /** Extra fields for quick add, such as the day picked in the calendar. */
    var quickBase by mutableStateOf<Task?>(null)
    var notice by mutableStateOf<Notice?>(null)

    fun newTask(): Task {
        val s = prefs.value
        val db = store.db.value
        val listId = filter.listId ?: s.defaultListId
        return Task(
            listId = if (db.lists.any { it.id == listId }) listId else 1L,
            dueDay = if (s.defaultDueToday) java.time.LocalDate.now().toEpochDay() else null,
            reminder = s.defaultReminder.takeIf { it >= 0 },
        )
    }

    fun openQuickAdd(text: String = "", base: Task? = null) {
        quickBase = base ?: newTask()
        quickAdd = text
    }

    fun edit(task: Task) {
        draftOriginal = task
        draft = task
    }

    fun closeEditor() {
        draft = null
        draftOriginal = null
    }

    fun changed(text: String, before: Db) {
        notice = Notice(text, before)
    }
}
