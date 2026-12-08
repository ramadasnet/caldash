package net.ramadas.caldash.data.tasks

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.TaskListInfo
import net.ramadas.caldash.data.TaskSourceType
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit

class GoogleTasksSource(private val http: OkHttpClient, private val json: Json) {

    class AuthException : IOException("Google authorization expired")

    @Serializable
    private data class ListsResponse(val items: List<ApiList> = emptyList(), val nextPageToken: String? = null)

    @Serializable
    private data class ApiList(val id: String, val title: String = "")

    @Serializable
    private data class TasksResponse(val items: List<ApiTask> = emptyList(), val nextPageToken: String? = null)

    @Serializable
    private data class ApiTask(
        val id: String,
        val title: String? = null,
        val notes: String? = null,
        val status: String? = null,
        val due: String? = null,
        val completed: String? = null,
        val deleted: Boolean = false,
        val hidden: Boolean = false,
        val position: String? = null,
        val parent: String? = null,
    )

    suspend fun lists(token: String, account: String): List<TaskListInfo> = withContext(Dispatchers.IO) {
        val out = mutableListOf<TaskListInfo>()
        var page: String? = null
        do {
            val url = "$BASE/users/@me/lists".toHttpUrl().newBuilder()
                .addQueryParameter("maxResults", "100")
                .apply { page?.let { addQueryParameter("pageToken", it) } }
                .build()
            val resp = json.decodeFromString<ListsResponse>(get(url.toString(), token))
            resp.items.forEach { out += TaskListInfo(PREFIX + it.id, it.title, account, TaskSourceType.GOOGLE, null) }
            page = resp.nextPageToken
        } while (page != null)
        out
    }

    suspend fun tasks(token: String, list: TaskListInfo): List<TaskItem> = withContext(Dispatchers.IO) {
        val listId = list.id.removePrefix(PREFIX)
        val out = mutableListOf<Pair<String, TaskItem>>()
        var page: String? = null
        val completedMin = Instant.now().minus(2, ChronoUnit.DAYS)
        do {
            val url = "$BASE/lists/$listId/tasks".toHttpUrl().newBuilder()
                .addQueryParameter("maxResults", "100")
                .addQueryParameter("showCompleted", "true")
                .addQueryParameter("showHidden", "true")
                .apply { page?.let { addQueryParameter("pageToken", it) } }
                .build()
            val resp = json.decodeFromString<TasksResponse>(get(url.toString(), token))
            resp.items.filter { !it.deleted && !it.title.isNullOrBlank() }.forEach { t ->
                val done = t.status == "completed"
                val completedAt = t.completed?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() }
                // Keep recently completed tasks visible so they can be reverted.
                if (done && (completedAt == null || completedAt.isBefore(completedMin))) return@forEach
                out += (t.position ?: "") to TaskItem(
                    key = "${list.id}/${t.id}",
                    listId = list.id,
                    listTitle = list.title,
                    rawId = t.id,
                    title = t.title.orEmpty().trim(),
                    notes = t.notes?.trim()?.takeIf { it.isNotEmpty() },
                    due = t.due?.let { parseDue(it) },
                    completed = done,
                    completedAt = completedAt,
                    color = list.color,
                )
            }
            page = resp.nextPageToken
        } while (page != null)
        out.sortedBy { it.first }.map { it.second }
    }

    /** Every task in [list] (including completed and hidden ones), as cleanup candidates. */
    suspend fun cleanupCandidates(token: String, list: TaskListInfo): List<TaskCleanup.Candidate> = withContext(Dispatchers.IO) {
        val listId = list.id.removePrefix(PREFIX)
        val out = mutableListOf<TaskCleanup.Candidate>()
        var page: String? = null
        do {
            val url = "$BASE/lists/$listId/tasks".toHttpUrl().newBuilder()
                .addQueryParameter("maxResults", "100")
                .addQueryParameter("showCompleted", "true")
                .addQueryParameter("showHidden", "true")
                .apply { page?.let { addQueryParameter("pageToken", it) } }
                .build()
            val resp = json.decodeFromString<TasksResponse>(get(url.toString(), token))
            resp.items.filter { !it.deleted }.forEach { t ->
                out += TaskCleanup.Candidate(
                    id = t.id, parentId = t.parent, completed = t.status == "completed", hasDue = t.due != null,
                    completedAt = t.completed?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() },
                )
            }
            page = resp.nextPageToken
        } while (page != null)
        out
    }

    suspend fun delete(token: String, list: TaskListInfo, taskId: String) = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("$BASE/lists/${list.id.removePrefix(PREFIX)}/tasks/$taskId")
            .header("Authorization", "Bearer $token")
            .delete()
            .build()
        http.newCall(req).execute().use { r ->
            if (r.code == 401) throw AuthException()
            // 404: already gone, which is the goal.
            if (!r.isSuccessful && r.code != 404) throw IOException("Google Tasks delete failed: ${r.code}")
        }
    }

    suspend fun setCompleted(token: String, task: TaskItem, completed: Boolean) = withContext(Dispatchers.IO) {
        val listId = task.listId.removePrefix(PREFIX)
        val body = if (completed) """{"status":"completed"}""" else """{"status":"needsAction","completed":null}"""
        val req = Request.Builder()
            .url("$BASE/lists/$listId/tasks/${task.rawId}")
            .header("Authorization", "Bearer $token")
            .patch(body.toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(req).execute().use { r ->
            if (r.code == 401) throw AuthException()
            if (!r.isSuccessful) throw IOException("Google Tasks update failed: ${r.code}")
        }
    }

    private fun get(url: String, token: String): String {
        val req = Request.Builder().url(url).header("Authorization", "Bearer $token").build()
        http.newCall(req).execute().use { r ->
            if (r.code == 401) throw AuthException()
            if (!r.isSuccessful) throw IOException("Google Tasks request failed: ${r.code}")
            return r.body.string()
        }
    }

    companion object {
        const val PREFIX = "g:"
        private const val BASE = "https://tasks.googleapis.com/tasks/v1"

        /** Google Tasks stores due dates as RFC 3339 midnight UTC; only the date part is meaningful. */
        fun parseDue(value: String): LocalDate? =
            runCatching { LocalDate.parse(value.take(10)) }.getOrNull()
    }
}
