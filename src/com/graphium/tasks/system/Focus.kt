package com.graphium.tasks.system

import android.content.Context
import com.graphium.tasks.data.Prefs
import com.graphium.tasks.data.TaskStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Phase(val label: String) { WORK("Focus"), SHORT("Short break"), LONG("Long break") }

data class FocusState(
    val phase: Phase = Phase.WORK,
    /** Wall-clock end while running, otherwise 0. */
    val endAt: Long = 0L,
    /** Time left while paused, or 0 if the phase has not been started. */
    val pausedLeft: Long = 0L,
    val taskId: Long? = null,
    val rounds: Int = 0,
) {
    val running: Boolean get() = endAt > 0L
}

/** Pomodoro timer. The end time is stored, so it survives the app being closed. */
object Focus {
    private var flow: MutableStateFlow<FocusState>? = null

    private fun prefs(context: Context) = context.getSharedPreferences("focus", Context.MODE_PRIVATE)

    @Synchronized
    private fun mutable(context: Context): MutableStateFlow<FocusState> = flow ?: run {
        val p = prefs(context)
        MutableStateFlow(
            FocusState(
                phase = Phase.entries.getOrElse(p.getInt("phase", 0)) { Phase.WORK },
                endAt = p.getLong("endAt", 0L),
                pausedLeft = p.getLong("left", 0L),
                taskId = p.getLong("task", 0L).takeIf { it != 0L },
                rounds = p.getInt("rounds", 0),
            ),
        ).also { flow = it }
    }

    fun state(context: Context): StateFlow<FocusState> = mutable(context)

    private fun set(context: Context, s: FocusState) {
        prefs(context).edit().putInt("phase", s.phase.ordinal).putLong("endAt", s.endAt)
            .putLong("left", s.pausedLeft).putLong("task", s.taskId ?: 0L).putInt("rounds", s.rounds).apply()
        mutable(context).value = s
        val end = TaskReceiver.pending(context, TaskReceiver.FOCUS_END, 0L)
        if (s.running) {
            Alarms.set(context, s.endAt, end)
            Notifications.focus(context, s.phase.label, "Timer running", s.endAt)
        } else {
            Alarms.cancel(context, end)
            Notifications.cancelFocus(context)
        }
    }

    fun length(context: Context, phase: Phase): Long {
        val s = Prefs.get(context).value
        val minutes = when (phase) {
            Phase.WORK -> s.focusMinutes
            Phase.SHORT -> s.shortBreak
            Phase.LONG -> s.longBreak
        }
        return minutes * 60_000L
    }

    fun left(context: Context, s: FocusState): Long = when {
        s.running -> (s.endAt - System.currentTimeMillis()).coerceAtLeast(0L)
        s.pausedLeft > 0L -> s.pausedLeft
        else -> length(context, s.phase)
    }

    fun start(context: Context) {
        val s = mutable(context).value
        if (!s.running) set(context, s.copy(endAt = System.currentTimeMillis() + left(context, s), pausedLeft = 0L))
    }

    fun pause(context: Context) {
        val s = mutable(context).value
        if (s.running) set(context, s.copy(endAt = 0L, pausedLeft = left(context, s).coerceAtLeast(1L)))
    }

    fun choose(context: Context, phase: Phase) =
        set(context, mutable(context).value.copy(phase = phase, endAt = 0L, pausedLeft = 0L))

    fun reset(context: Context) = choose(context, mutable(context).value.phase)

    fun setTask(context: Context, id: Long?) = set(context, mutable(context).value.copy(taskId = id))

    /** Alarms do not survive a reboot or an app update. */
    fun restore(context: Context) {
        val s = mutable(context).value
        if (!s.running) return
        if (System.currentTimeMillis() >= s.endAt) finishIfDue(context) else set(context, s)
    }

    /** Called by the alarm and by the screen; only the first call after the end does anything. */
    @Synchronized
    fun finishIfDue(context: Context) {
        val s = mutable(context).value
        if (!s.running || System.currentTimeMillis() < s.endAt - 500L) return
        var rounds = s.rounds
        val next = if (s.phase == Phase.WORK) {
            rounds++
            TaskStore.get(context).addSession(Prefs.get(context).value.focusMinutes, s.taskId)
            if (rounds % 4 == 0) Phase.LONG else Phase.SHORT
        } else {
            Phase.WORK
        }
        set(context, s.copy(phase = next, endAt = 0L, pausedLeft = 0L, rounds = rounds))
        Notifications.focus(context, "${s.phase.label} finished", "Next: ${next.label}", null)
        if (next != Phase.WORK && Prefs.get(context).value.autoStartBreak) start(context)
    }
}
