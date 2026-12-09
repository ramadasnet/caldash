package net.ramadas.caldash.data.tasks

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.TaskListInfo
import net.ramadas.caldash.data.TaskSourceType
import net.ramadas.caldash.data.observeChanges
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Reads tasks from OpenTasks-compatible content providers (OpenTasks, Tasks.org).
 * Those apps can sync Google Tasks, CalDAV and others onto the device.
 */
class OpenTasksSource(private val context: Context) {
    private val resolver = context.contentResolver

    private fun installedAuthorities(): List<String> = AUTHORITIES.filter {
        context.packageManager.resolveContentProvider(it, 0) != null
    }

    fun changes(): Flow<Unit> = merge(*installedAuthorities().map { resolver.observeChanges(Uri.parse("content://$it")) }.toTypedArray())

    suspend fun lists(): List<TaskListInfo> = withContext(Dispatchers.IO) {
        installedAuthorities().flatMap { authority ->
            runCatching {
                val out = mutableListOf<TaskListInfo>()
                resolver.query(
                    Uri.parse("content://$authority/tasklists"),
                    arrayOf("_id", "list_name", "list_color", "account_name"),
                    null, null, "list_name ASC",
                )?.use { c ->
                    while (c.moveToNext()) {
                        out += TaskListInfo(
                            id = "$PREFIX$authority:${c.getLong(0)}",
                            title = c.getString(1).orEmpty(),
                            account = c.getString(3).orEmpty(),
                            source = TaskSourceType.OPEN_TASKS,
                            color = if (c.isNull(2)) null else c.getInt(2) or 0xFF000000.toInt(),
                        )
                    }
                }
                out
            }.getOrDefault(emptyList())
        }
    }

    suspend fun tasks(lists: List<TaskListInfo>): List<TaskItem> = withContext(Dispatchers.IO) {
        lists.groupBy { authorityOf(it.id) }.flatMap { (authority, group) ->
            val byLocalId = group.associateBy { localId(it.id) }
            val cutoff = Instant.now().minusSeconds(2 * 24 * 3600).toEpochMilli()
            runCatching {
                val out = mutableListOf<TaskItem>()
                resolver.query(
                    Uri.parse("content://$authority/tasks"),
                    arrayOf("_id", "list_id", "title", "description", "due", "is_allday", "tz", "status", "completed"),
                    "list_id IN (${byLocalId.keys.joinToString(",")}) AND (status IS NULL OR status < 2 OR completed >= ?)",
                    arrayOf(cutoff.toString()),
                    "due IS NULL, due ASC, title ASC",
                )?.use { c ->
                    while (c.moveToNext()) {
                        val list = byLocalId[c.getLong(1)] ?: continue
                        val status = if (c.isNull(7)) 0 else c.getInt(7)
                        if (status == STATUS_CANCELLED) continue
                        val due = if (c.isNull(4)) null else dueDate(c.getLong(4), c.getInt(5) == 1, c.getString(6))
                        out += TaskItem(
                            key = "${list.id}/${c.getLong(0)}",
                            listId = list.id,
                            listTitle = list.title,
                            rawId = c.getLong(0).toString(),
                            title = c.getString(2).orEmpty().trim(),
                            notes = c.getString(3)?.trim()?.takeIf { it.isNotEmpty() },
                            due = due,
                            completed = status == STATUS_COMPLETED,
                            completedAt = if (c.isNull(8)) null else Instant.ofEpochMilli(c.getLong(8)),
                            color = list.color,
                        )
                    }
                }
                out.filter { it.title.isNotEmpty() }
            }.getOrDefault(emptyList())
        }
    }

    suspend fun cleanupCandidates(list: TaskListInfo): List<TaskCleanup.Candidate> = withContext(Dispatchers.IO) {
        val out = mutableListOf<TaskCleanup.Candidate>()
        runCatching {
            resolver.query(
                Uri.parse("content://${authorityOf(list.id)}/tasks"),
                arrayOf("_id", "parent_id", "status", "due", "completed"),
                "list_id = ?", arrayOf(localId(list.id).toString()), null,
            )?.use { c ->
                while (c.moveToNext()) {
                    out += TaskCleanup.Candidate(
                        id = c.getLong(0).toString(),
                        parentId = if (c.isNull(1)) null else c.getLong(1).toString(),
                        completed = !c.isNull(2) && c.getInt(2) == STATUS_COMPLETED,
                        hasDue = !c.isNull(3),
                        completedAt = if (c.isNull(4)) null else Instant.ofEpochMilli(c.getLong(4)),
                    )
                }
            }
        }
        out
    }

    suspend fun delete(list: TaskListInfo, taskId: String) = withContext(Dispatchers.IO) {
        resolver.delete(Uri.parse("content://${authorityOf(list.id)}/tasks/$taskId"), null, null)
    }

    suspend fun setCompleted(task: TaskItem, completed: Boolean) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("status", if (completed) STATUS_COMPLETED else STATUS_NEEDS_ACTION)
            if (completed) put("completed", System.currentTimeMillis()) else putNull("completed")
            if (!completed) putNull("percent_complete")
        }
        val uri = Uri.parse("content://${authorityOf(task.listId)}/tasks/${task.rawId}")
        resolver.update(uri, values, null, null)
    }

    @Suppress("UNUSED_PARAMETER")
    private fun dueDate(millis: Long, allDay: Boolean, tz: String?): LocalDate =
        Instant.ofEpochMilli(millis).atZone(if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()).toLocalDate()

    companion object {
        const val PREFIX = "ot:"
        val AUTHORITIES = listOf("org.dmfs.tasks", "org.tasks.opentasks")
        val PERMISSIONS = arrayOf(
            "org.dmfs.permission.READ_TASKS", "org.dmfs.permission.WRITE_TASKS",
            "org.tasks.permission.READ_TASKS", "org.tasks.permission.WRITE_TASKS",
        )
        private const val STATUS_NEEDS_ACTION = 0
        private const val STATUS_COMPLETED = 2
        private const val STATUS_CANCELLED = 3

        fun authorityOf(listId: String) = listId.removePrefix(PREFIX).substringBeforeLast(':')
        fun localId(listId: String) = listId.substringAfterLast(':').toLong()
    }
}
