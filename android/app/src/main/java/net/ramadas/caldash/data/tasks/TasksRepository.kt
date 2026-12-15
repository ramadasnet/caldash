package net.ramadas.caldash.data.tasks

import android.content.Context
import android.content.pm.PackageManager
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.billing.limitedTo
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.TaskListInfo
import net.ramadas.caldash.data.TaskSourceType

enum class GoogleTasksStatus { DISCONNECTED, CONNECTED, NEEDS_CONSENT, ERROR }

data class TasksState(
    val availableLists: List<TaskListInfo> = emptyList(),
    val items: List<TaskItem> = emptyList(),
    val google: GoogleTasksStatus = GoogleTasksStatus.DISCONNECTED,
    val openTasksAvailable: Boolean = false,
    val openTasksPermission: Boolean = false,
) {
    /** True when Google Tasks is linked ([googleAccount]) or OpenTasks / Tasks.org is installed and readable. */
    fun hasSource(googleAccount: String?): Boolean = googleAccount != null || (openTasksAvailable && openTasksPermission)

    fun allowedLists(selected: Set<String>, ent: Entitlement): Set<String> =
        selected.filter { id -> availableLists.any { it.id == id } }.toSet().limitedTo(ent, Entitlement.FREE_TASK_LISTS)
}

private const val TAG = "CaldashTasks"

class TasksRepository(
    private val context: Context,
    private val auth: GoogleTasksAuth,
    private val google: GoogleTasksSource,
    private val openTasks: OpenTasksSource,
) {
    private val _state = MutableStateFlow(TasksState())
    val state: StateFlow<TasksState> = _state.asStateFlow()
    private val mutex = Mutex()
    @Volatile private var googleAccount: String? = null

    fun openTasksChanges(): Flow<Unit> = openTasks.changes()

    fun openTasksInstalled(): Boolean = OpenTasksSource.AUTHORITIES.any {
        context.packageManager.resolveContentProvider(it, 0) != null
    }

    fun hasOpenTasksPermission(): Boolean = OpenTasksSource.PERMISSIONS.any {
        it.endsWith("READ_TASKS") && ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * Reloads lists and items. [selected] limits which lists' items are fetched;
     * [googleAccount] is the linked Google account, or null when none is linked.
     */
    suspend fun refresh(selected: Set<String>, googleAccount: String?): TasksState = mutex.withLock {
        this.googleAccount = googleAccount
        val googleConnected = googleAccount != null
        val lists = mutableListOf<TaskListInfo>()
        val items = mutableListOf<TaskItem>()
        var googleStatus = GoogleTasksStatus.DISCONNECTED

        fun keepCachedGoogle() {
            val cachedLists = _state.value.availableLists.filter { it.source == TaskSourceType.GOOGLE && it.account == googleAccount }
            val cachedIds = cachedLists.mapTo(mutableSetOf()) { it.id }
            lists += cachedLists
            items += _state.value.items.filter { it.listId in cachedIds && it.listId in selected }
        }

        if (googleConnected) {
            when (val r = auth.authorize(googleAccount)) {
                is GoogleTasksAuth.Result.Token -> try {
                    val gLists = google.lists(r.accessToken, googleAccount.orEmpty())
                    val gItems = gLists.filter { it.id in selected }.flatMap { google.tasks(r.accessToken, it) }
                    lists += gLists
                    items += gItems
                    googleStatus = GoogleTasksStatus.CONNECTED
                } catch (e: GoogleTasksSource.AuthException) {
                    Log.w(TAG, "Google Tasks authorization rejected", e)
                    googleStatus = GoogleTasksStatus.NEEDS_CONSENT
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Google Tasks refresh failed", e)
                    googleStatus = GoogleTasksStatus.ERROR
                    // Keep the last known Google data for this account while offline.
                    keepCachedGoogle()
                }
                is GoogleTasksAuth.Result.NeedsUserConsent -> {
                    Log.w(TAG, "Google Tasks needs user consent")
                    googleStatus = GoogleTasksStatus.NEEDS_CONSENT
                }
                is GoogleTasksAuth.Result.Failed -> {
                    Log.w(TAG, "Google authorization failed", r.error)
                    googleStatus = GoogleTasksStatus.ERROR
                    keepCachedGoogle()
                }
            }
        }

        val otPermission = hasOpenTasksPermission()
        if (otPermission) {
            val otLists = openTasks.lists()
            lists += otLists
            items += openTasks.tasks(otLists.filter { it.id in selected })
        }

        val next = TasksState(
            availableLists = lists,
            items = items,
            google = googleStatus,
            openTasksAvailable = openTasksInstalled(),
            openTasksPermission = otPermission,
        )
        _state.value = next
        next
    }

    suspend fun setCompleted(task: TaskItem, completed: Boolean): Boolean {
        // Optimistic update for a snappy UI.
        _state.update { s ->
            s.copy(items = s.items.map { if (it.key == task.key) it.copy(completed = completed) else it })
        }
        val ok = runCatching {
            if (task.listId.startsWith(GoogleTasksSource.PREFIX)) {
                val r = auth.authorize(googleAccount) as? GoogleTasksAuth.Result.Token ?: error("Not authorized")
                google.setCompleted(r.accessToken, task, completed)
            } else {
                openTasks.setCompleted(task, completed)
            }
        }.onFailure { Log.w(TAG, "Could not update task", it) }.isSuccess
        if (!ok) {
            _state.update { s ->
                s.copy(items = s.items.map { if (it.key == task.key) it.copy(completed = task.completed) else it })
            }
        }
        return ok
    }

    private var lastCleanup: Pair<String, Long>? = null

    /**
     * Permanently deletes completed tasks without a due date that were completed more than
     * [maxAgeDays] ago, in [lists] only. Runs at most once an hour for the same configuration.
     */
    suspend fun cleanupCompleted(lists: List<TaskListInfo>, maxAgeDays: Int) {
        val config = "${lists.map { it.id }.sorted()}|$maxAgeDays"
        val now = System.currentTimeMillis()
        lastCleanup?.let { (c, at) -> if (c == config && now - at < 3_600_000L) return }
        val cutoff = Instant.now().minus(Duration.ofDays(maxAgeDays.toLong()))
        val deleted = mutableSetOf<String>()
        var token: String? = null
        for (list in lists) {
            try {
                if (list.source == TaskSourceType.GOOGLE) {
                    val t = token ?: (auth.authorize(googleAccount) as? GoogleTasksAuth.Result.Token)?.accessToken ?: continue
                    token = t
                    TaskCleanup.deletable(google.cleanupCandidates(t, list), cutoff).forEach { id ->
                        google.delete(t, list, id)
                        deleted += "${list.id}/$id"
                    }
                } else {
                    TaskCleanup.deletable(openTasks.cleanupCandidates(list), cutoff).forEach { id ->
                        openTasks.delete(list, id)
                        deleted += "${list.id}/$id"
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Task cleanup failed for a list", e)
            }
        }
        lastCleanup = config to now
        if (deleted.isNotEmpty()) {
            Log.i(TAG, "Auto-deleted ${deleted.size} completed task(s)")
            _state.update { st -> st.copy(items = st.items.filterNot { it.key in deleted }) }
        }
    }

    fun clearGoogle() {
        _state.update { s ->
            s.copy(
                availableLists = s.availableLists.filter { it.source != TaskSourceType.GOOGLE },
                items = s.items.filter { !it.listId.startsWith(GoogleTasksSource.PREFIX) },
                google = GoogleTasksStatus.DISCONNECTED,
            )
        }
    }
}
