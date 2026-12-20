package com.graphium.tasks.ui

import android.content.Intent
import android.provider.Settings as SystemSettings
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.graphium.tasks.data.Accent
import com.graphium.tasks.data.CornerStyle
import com.graphium.tasks.data.Density
import com.graphium.tasks.data.FontChoice
import com.graphium.tasks.data.GroupBy
import com.graphium.tasks.data.Settings
import com.graphium.tasks.data.SortBy
import com.graphium.tasks.data.StartTab
import com.graphium.tasks.data.SwipeAction
import com.graphium.tasks.data.TextSize
import com.graphium.tasks.data.ThemeMode
import com.graphium.tasks.logic.Format
import com.graphium.tasks.model.Db
import com.graphium.tasks.system.Notifications

/** Things only the activity can do: pickers, permissions and authentication. */
interface HostActions {
    fun exportJson()
    fun exportCsv()
    fun exportIcs()
    fun importJson()
    fun attach()
    fun requestNotifications()
    fun setAppLock(enabled: Boolean)
}

@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp), content = content)
}

@Composable
fun SettingsPage(app: AppState, db: Db, host: HostActions) {
    val context = LocalContext.current
    val s = LocalSettings.current
    fun set(change: (Settings) -> Settings) = app.prefs.update(change)

    PageColumn("Settings", { app.page = null }) {
        SectionTitle("Appearance")
        Card {
            PillGroup("Theme", ThemeMode.entries, s.theme, { it.label }) { v -> set { it.copy(theme = v) } }
            PillGroup("Font", FontChoice.entries, s.font, { it.label }) { v -> set { it.copy(font = v) } }
            PillGroup("Text size", TextSize.entries, s.textSize, { it.label }) { v -> set { it.copy(textSize = v) } }
            PillGroup("Corners", CornerStyle.entries, s.corners, { it.label }) { v -> set { it.copy(corners = v) } }
            PillGroup("Row spacing", Density.entries, s.density, { it.label }) { v -> set { it.copy(density = v) } }
        }
        Group {
            SwitchItem("Dynamic wallpaper colour", "Off uses the accent below", s.dynamicColor, 0, 1) { v ->
                set { it.copy(dynamicColor = v) }
            }
        }
        if (!s.dynamicColor) {
            Card {
                Text("Accent · ${s.accent.label}", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Accent.entries.forEach { accent ->
                        Swatch(Color(accent.light), accent == s.accent, accent.label) { set { it.copy(accent = accent) } }
                    }
                }
            }
        }

        SectionTitle("Tasks")
        Group {
            ChoiceItem("Open the app on", StartTab.entries, s.startTab, { it.label }, 0, 8) { v -> set { it.copy(startTab = v) } }
            ChoiceItem("Default list", db.lists.map { it.id }, s.defaultListId, { db.list(it).name }, 1, 8) { v ->
                set { it.copy(defaultListId = v) }
            }
            SwitchItem("New tasks are due today", null, s.defaultDueToday, 2, 8) { v -> set { it.copy(defaultDueToday = v) } }
            ChoiceItem("Sort by", SortBy.entries, s.sortBy, { it.label }, 3, 8) { v -> set { it.copy(sortBy = v) } }
            ChoiceItem("Group by", GroupBy.entries, s.groupBy, { it.label }, 4, 8) { v -> set { it.copy(groupBy = v) } }
            SwitchItem("Show completed tasks", null, s.showCompleted, 5, 8) { v -> set { it.copy(showCompleted = v) } }
            SwitchItem("Week starts on Monday", "Off starts on Sunday", s.mondayFirst, 6, 8) { v -> set { it.copy(mondayFirst = v) } }
            ChoiceItem("Time format", listOf(0, 12, 24), s.clock, { if (it == 0) "System" else "$it-hour" }, 7, 8) { v ->
                set { it.copy(clock = v) }
            }
        }

        SectionTitle("Gestures")
        Group {
            ChoiceItem("Swipe right", SwipeAction.entries, s.swipeRight, { it.label }, 0, 4) { v -> set { it.copy(swipeRight = v) } }
            ChoiceItem("Swipe left", SwipeAction.entries, s.swipeLeft, { it.label }, 1, 4) { v -> set { it.copy(swipeLeft = v) } }
            SwitchItem("Vibrate on completion", null, s.haptics, 2, 4) { v -> set { it.copy(haptics = v) } }
            SwitchItem("Confirm before swipe delete", null, s.confirmDelete, 3, 4) { v -> set { it.copy(confirmDelete = v) } }
        }

        SectionTitle("Reminders")
        Group {
            val allowed = Notifications.manager(context).areNotificationsEnabled()
            Item("Notifications", if (allowed) "Allowed" else "Off. Tap to allow.", index = 0, count = 8, onClick = {
                if (allowed) {
                    context.startActivity(
                        Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                } else {
                    host.requestNotifications()
                }
            })
            ChoiceItem("Default reminder", listOf(-1, 0, 5, 10, 30, 60, 1440), s.defaultReminder, ::reminderLabel, 1, 8) { v ->
                set { it.copy(defaultReminder = v) }
            }
            TimeItem("Reminder time for all-day tasks", s.allDayMinute, 2, 8) { v -> set { it.copy(allDayMinute = v) } }
            ChoiceItem("Snooze length", listOf(5, 10, 15, 30, 60, 180), s.snoozeMinutes, { Format.duration(it) }, 3, 8) { v ->
                set { it.copy(snoozeMinutes = v) }
            }
            SwitchItem("Persistent reminders", "Stay until done or snoozed", s.persistentReminders, 4, 8) { v ->
                set { it.copy(persistentReminders = v) }
            }
            SwitchItem("Daily summary", "What is due, once a day", s.dailySummary, 5, 8) { v -> set { it.copy(dailySummary = v) } }
            TimeItem("Summary time", s.summaryMinute, 6, 8) { v -> set { it.copy(summaryMinute = v) } }
            Item("Sound and vibration", "Set per channel in system settings", index = 7, count = 8, onClick = {
                context.startActivity(
                    Intent(SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(SystemSettings.EXTRA_APP_PACKAGE, context.packageName),
                )
            })
        }

        SectionTitle("Focus timer")
        Card {
            Stepper("Focus", s.focusMinutes, 5..120, 5, Format::duration) { v -> set { it.copy(focusMinutes = v) } }
            Stepper("Short break", s.shortBreak, 1..30, 1, Format::duration) { v -> set { it.copy(shortBreak = v) } }
            Stepper("Long break", s.longBreak, 5..60, 5, Format::duration) { v -> set { it.copy(longBreak = v) } }
        }
        Group {
            SwitchItem("Start breaks automatically", null, s.autoStartBreak, 0, 2) { v -> set { it.copy(autoStartBreak = v) } }
            SwitchItem("Keep screen on while running", null, s.keepScreenOn, 1, 2) { v -> set { it.copy(keepScreenOn = v) } }
        }

        SectionTitle("Privacy")
        Group {
            SwitchItem("App lock", "Fingerprint, face or screen lock", s.appLock, 0, 2) { host.setAppLock(it) }
            SwitchItem("Hide task text outside the app", "Notifications and widget", s.privateNotifications, 1, 2) { v ->
                set { it.copy(privateNotifications = v) }
            }
        }

        SectionTitle("Data")
        Group {
            Item("Back up", "Save everything to a file (not encrypted)", index = 0, count = 5, onClick = host::exportJson)
            Item("Restore", "Merge a backup into your tasks", index = 1, count = 5, onClick = host::importJson)
            Item("Export CSV", "For spreadsheets", index = 2, count = 5, onClick = host::exportCsv)
            Item("Export iCalendar", "For calendar apps", index = 3, count = 5, onClick = host::exportIcs)
            ChoiceItem("Keep trash for", listOf(7, 30, 90, 0), s.trashDays, { if (it == 0) "Forever" else "$it days" }, 4, 5) { v ->
                set { it.copy(trashDays = v) }
            }
        }

        SectionTitle("About")
        val version = context.packageManager.getPackageInfo(context.packageName, 0).versionName
        Item("Tasks $version", "Works offline. No network permission, your tasks stay on this device.")
        Spacer(Modifier.height(16.dp))
    }
}
