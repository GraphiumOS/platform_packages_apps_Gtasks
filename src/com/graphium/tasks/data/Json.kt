package com.graphium.tasks.data

import com.graphium.tasks.model.Attachment
import com.graphium.tasks.model.Db
import com.graphium.tasks.model.FocusSession
import com.graphium.tasks.model.Priority
import com.graphium.tasks.model.Repeat
import com.graphium.tasks.model.RepeatUnit
import com.graphium.tasks.model.Status
import com.graphium.tasks.model.Subtask
import com.graphium.tasks.model.Task
import com.graphium.tasks.model.TaskList
import org.json.JSONArray
import org.json.JSONObject

private const val FORMAT = 1

private fun <T> JSONArray?.map(f: (JSONObject) -> T): List<T> =
    if (this == null) emptyList() else (0 until length()).map { f(getJSONObject(it)) }

private fun <T> List<T>.json(f: (T) -> Any): JSONArray = JSONArray().also { a -> forEach { a.put(f(it)) } }

private fun JSONObject.longOrNull(key: String): Long? = if (isNull(key)) null else getLong(key)
private fun JSONObject.intOrNull(key: String): Int? = if (isNull(key)) null else getInt(key)

private inline fun <reified E : Enum<E>> JSONObject.enum(key: String, fallback: E): E =
    enumValues<E>().firstOrNull { it.name == optString(key) } ?: fallback

private fun Task.toJson(): JSONObject = JSONObject()
    .put("id", id).put("title", title).put("notes", notes).put("listId", listId)
    .put("tags", JSONArray(tags)).put("priority", priority.name).put("status", status.name)
    .put("dueDay", dueDay).put("dueMinute", dueMinute).put("reminder", reminder)
    .put(
        "repeat",
        JSONObject().put("unit", repeat.unit.name).put("interval", repeat.interval)
            .put("weekdays", repeat.weekdays).put("anchorDay", repeat.anchorDay)
            .put("fromCompletion", repeat.fromCompletion).put("until", repeat.until),
    )
    .put("subtasks", subtasks.json { JSONObject().put("id", it.id).put("title", it.title).put("done", it.done) })
    .put("attachments", attachments.json { JSONObject().put("name", it.name).put("uri", it.uri) })
    .put("starred", starred).put("estimate", estimateMinutes).put("focus", focusMinutes)
    .put("createdAt", createdAt).put("completedAt", completedAt).put("deletedAt", deletedAt)
    .put("order", order).put("spawnedId", spawnedId)

private fun taskFromJson(o: JSONObject): Task {
    val r = o.optJSONObject("repeat") ?: JSONObject()
    val tags = o.optJSONArray("tags")
    return Task(
        id = o.getLong("id"),
        title = o.optString("title"),
        notes = o.optString("notes"),
        listId = o.optLong("listId", TaskList.INBOX),
        tags = if (tags == null) emptyList() else (0 until tags.length()).map { tags.getString(it) },
        priority = o.enum("priority", Priority.NONE),
        status = o.enum("status", Status.TODO),
        dueDay = o.longOrNull("dueDay"),
        dueMinute = o.intOrNull("dueMinute")?.coerceIn(0, 1439),
        reminder = o.intOrNull("reminder"),
        repeat = Repeat(
            unit = r.enum("unit", RepeatUnit.NONE),
            interval = r.optInt("interval", 1).coerceIn(1, 999),
            weekdays = r.optInt("weekdays"),
            anchorDay = r.optInt("anchorDay"),
            fromCompletion = r.optBoolean("fromCompletion"),
            until = r.longOrNull("until"),
        ),
        subtasks = o.optJSONArray("subtasks").map {
            Subtask(it.getLong("id"), it.optString("title"), it.optBoolean("done"))
        },
        attachments = o.optJSONArray("attachments").map { Attachment(it.optString("name"), it.optString("uri")) },
        starred = o.optBoolean("starred"),
        estimateMinutes = o.optInt("estimate"),
        focusMinutes = o.optInt("focus"),
        createdAt = o.optLong("createdAt"),
        completedAt = o.longOrNull("completedAt"),
        deletedAt = o.longOrNull("deletedAt"),
        order = o.optLong("order"),
        spawnedId = o.longOrNull("spawnedId"),
    )
}

fun Db.toJsonString(): String = JSONObject()
    .put("format", FORMAT)
    .put("tasks", tasks.json { it.toJson() })
    .put("templates", templates.json { it.toJson() })
    .put("lists", lists.json { JSONObject().put("id", it.id).put("name", it.name).put("color", it.color).put("archived", it.archived) })
    .put("sessions", sessions.json { JSONObject().put("endedAt", it.endedAt).put("minutes", it.minutes).put("taskId", it.taskId) })
    .toString()

/** Throws on anything that is not a Graphium Tasks file. */
fun dbFromJson(text: String): Db {
    val o = JSONObject(text)
    require(o.getInt("format") == FORMAT) { "Unsupported backup format" }
    val lists = o.optJSONArray("lists").map {
        TaskList(it.getLong("id"), it.optString("name"), it.optInt("color", TaskList.COLORS[0]), it.optBoolean("archived"))
    }
    return Db(
        tasks = o.getJSONArray("tasks").map(::taskFromJson),
        lists = if (lists.any { it.id == TaskList.INBOX }) lists else Db().lists + lists,
        templates = o.optJSONArray("templates").map(::taskFromJson),
        sessions = o.optJSONArray("sessions").map {
            FocusSession(it.getLong("endedAt"), it.getInt("minutes"), it.longOrNull("taskId"))
        },
    )
}
