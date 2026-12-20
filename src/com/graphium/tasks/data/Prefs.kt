package com.graphium.tasks.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark"), AMOLED("AMOLED") }

enum class Accent(val label: String, val light: Long, val dark: Long) {
    SKY("Sky", 0xFF006494, 0xFF38BDF8),
    INDIGO("Indigo", 0xFF2B5CE6, 0xFF8FAAFF),
    MINT("Mint", 0xFF047857, 0xFF34D399),
    ROSE("Rose", 0xFFBE123C, 0xFFFB7185),
    AMBER("Amber", 0xFF9A5B00, 0xFFFBBF24),
    VIOLET("Violet", 0xFF6D28D9, 0xFFC4B5FD),
    GRAPHITE("Graphite", 0xFF334155, 0xFFCBD5E1),
}

enum class FontChoice(val label: String) { GRAPHIUM("Graphium"), SYSTEM("System"), MONO("Mono"), SERIF("Serif") }
enum class CornerStyle(val label: String, val scale: Float) { SHARP("Sharp", 0.3f), SOFT("Soft", 0.65f), ROUND("Round", 1f) }
enum class TextSize(val label: String, val scale: Float) { SMALL("Small", 0.9f), NORMAL("Normal", 1f), LARGE("Large", 1.15f) }
enum class Density(val label: String) { COMPACT("Compact"), COMFORT("Comfortable") }
enum class SwipeAction(val label: String) { COMPLETE("Complete"), DELETE("Delete"), TOMORROW("Tomorrow"), STAR("Star"), NONE("Nothing") }
enum class SortBy(val label: String) { DUE("Due date"), PRIORITY("Priority"), TITLE("Title"), CREATED("Newest"), MANUAL("Manual") }
enum class GroupBy(val label: String) { NONE("None"), DATE("Date"), LIST("List"), PRIORITY("Priority") }
enum class StartTab(val label: String) { TASKS("Tasks"), CALENDAR("Calendar"), BOARD("Board"), FOCUS("Focus") }

data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val accent: Accent = Accent.SKY,
    val font: FontChoice = FontChoice.GRAPHIUM,
    val corners: CornerStyle = CornerStyle.ROUND,
    val textSize: TextSize = TextSize.NORMAL,
    val density: Density = Density.COMFORT,
    val startTab: StartTab = StartTab.TASKS,
    val swipeRight: SwipeAction = SwipeAction.COMPLETE,
    val swipeLeft: SwipeAction = SwipeAction.DELETE,
    val sortBy: SortBy = SortBy.DUE,
    val groupBy: GroupBy = GroupBy.DATE,
    val showCompleted: Boolean = false,
    val haptics: Boolean = true,
    val confirmDelete: Boolean = false,
    /** 0 = follow the system, otherwise 12 or 24. */
    val clock: Int = 0,
    val mondayFirst: Boolean = true,
    val defaultListId: Long = 1L,
    val defaultDueToday: Boolean = false,
    /** -1 = no reminder. */
    val defaultReminder: Int = 0,
    val allDayMinute: Int = 9 * 60,
    val snoozeMinutes: Int = 10,
    val persistentReminders: Boolean = false,
    val dailySummary: Boolean = false,
    val summaryMinute: Int = 8 * 60,
    val focusMinutes: Int = 25,
    val shortBreak: Int = 5,
    val longBreak: Int = 15,
    val autoStartBreak: Boolean = false,
    val keepScreenOn: Boolean = true,
    val appLock: Boolean = false,
    val privateNotifications: Boolean = false,
    val trashDays: Int = 30,
)

/** Settings are deliberately not part of backups, so importing cannot turn off the app lock. */
class Prefs private constructor(context: Context) {
    private val store = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val state = MutableStateFlow(read())
    val flow: StateFlow<Settings> = state
    val value: Settings get() = state.value

    var onChanged: () -> Unit = {}

    private inline fun <reified E : Enum<E>> enum(key: String, fallback: E): E =
        enumValues<E>().firstOrNull { it.name == store.getString(key, null) } ?: fallback

    private fun read(): Settings {
        val d = Settings()
        fun b(k: String, v: Boolean) = store.getBoolean(k, v)
        fun i(k: String, v: Int) = store.getInt(k, v)
        return Settings(
            theme = enum("theme", d.theme),
            dynamicColor = b("dynamicColor", d.dynamicColor),
            accent = enum("accent", d.accent),
            font = enum("font", d.font),
            corners = enum("corners", d.corners),
            textSize = enum("textSize", d.textSize),
            density = enum("density", d.density),
            startTab = enum("startTab", d.startTab),
            swipeRight = enum("swipeRight", d.swipeRight),
            swipeLeft = enum("swipeLeft", d.swipeLeft),
            sortBy = enum("sortBy", d.sortBy),
            groupBy = enum("groupBy", d.groupBy),
            showCompleted = b("showCompleted", d.showCompleted),
            haptics = b("haptics", d.haptics),
            confirmDelete = b("confirmDelete", d.confirmDelete),
            clock = i("clock", d.clock),
            mondayFirst = b("mondayFirst", d.mondayFirst),
            defaultListId = store.getLong("defaultListId", d.defaultListId),
            defaultDueToday = b("defaultDueToday", d.defaultDueToday),
            defaultReminder = i("defaultReminder", d.defaultReminder),
            allDayMinute = i("allDayMinute", d.allDayMinute),
            snoozeMinutes = i("snoozeMinutes", d.snoozeMinutes),
            persistentReminders = b("persistentReminders", d.persistentReminders),
            dailySummary = b("dailySummary", d.dailySummary),
            summaryMinute = i("summaryMinute", d.summaryMinute),
            focusMinutes = i("focusMinutes", d.focusMinutes),
            shortBreak = i("shortBreak", d.shortBreak),
            longBreak = i("longBreak", d.longBreak),
            autoStartBreak = b("autoStartBreak", d.autoStartBreak),
            keepScreenOn = b("keepScreenOn", d.keepScreenOn),
            appLock = b("appLock", d.appLock),
            privateNotifications = b("privateNotifications", d.privateNotifications),
            trashDays = i("trashDays", d.trashDays),
        )
    }

    fun update(change: (Settings) -> Settings) {
        val s = change(state.value)
        store.edit()
            .putString("theme", s.theme.name).putBoolean("dynamicColor", s.dynamicColor)
            .putString("accent", s.accent.name).putString("font", s.font.name)
            .putString("corners", s.corners.name).putString("textSize", s.textSize.name)
            .putString("density", s.density.name).putString("startTab", s.startTab.name)
            .putString("swipeRight", s.swipeRight.name).putString("swipeLeft", s.swipeLeft.name)
            .putString("sortBy", s.sortBy.name).putString("groupBy", s.groupBy.name)
            .putBoolean("showCompleted", s.showCompleted).putBoolean("haptics", s.haptics)
            .putBoolean("confirmDelete", s.confirmDelete).putInt("clock", s.clock)
            .putBoolean("mondayFirst", s.mondayFirst).putLong("defaultListId", s.defaultListId)
            .putBoolean("defaultDueToday", s.defaultDueToday).putInt("defaultReminder", s.defaultReminder)
            .putInt("allDayMinute", s.allDayMinute).putInt("snoozeMinutes", s.snoozeMinutes)
            .putBoolean("persistentReminders", s.persistentReminders).putBoolean("dailySummary", s.dailySummary)
            .putInt("summaryMinute", s.summaryMinute).putInt("focusMinutes", s.focusMinutes)
            .putInt("shortBreak", s.shortBreak).putInt("longBreak", s.longBreak)
            .putBoolean("autoStartBreak", s.autoStartBreak).putBoolean("keepScreenOn", s.keepScreenOn)
            .putBoolean("appLock", s.appLock).putBoolean("privateNotifications", s.privateNotifications)
            .putInt("trashDays", s.trashDays)
            .apply()
        state.value = s
        onChanged()
    }

    companion object {
        @Volatile private var instance: Prefs? = null
        fun get(context: Context): Prefs = instance ?: synchronized(this) {
            instance ?: Prefs(context.applicationContext).also { instance = it }
        }
    }
}
