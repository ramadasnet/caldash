package net.ramadas.caldash

import net.ramadas.caldash.billing.Entitlement
import net.ramadas.caldash.data.TaskItem
import net.ramadas.caldash.data.TaskListInfo
import net.ramadas.caldash.data.TaskSourceType
import net.ramadas.caldash.data.tasks.TaskSnapshot
import net.ramadas.caldash.data.tasks.TaskSources
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TaskSourcesTest {
    private val local = "ot:org.dmfs.tasks:3"
    private val google = "g:abc"

    private fun list(id: String) = TaskListInfo(
        id = id, title = id, account = "me", color = null,
        source = if (TaskSources.isGoogle(id)) TaskSourceType.GOOGLE else TaskSourceType.OPEN_TASKS,
    )

    private fun task(listId: String) = TaskItem(
        key = "$listId/1", listId = listId, listTitle = listId, rawId = "1", title = "Task", notes = null,
        due = LocalDate.of(2026, 12, 1), completed = false, completedAt = null, color = null,
    )

    @Test
    fun onlyLocalListsSkipGoogleEvenWhenLinked() {
        assertFalse(TaskSources.needsGoogle(setOf(local), googleAccount = "me@example.com"))
        assertTrue(TaskSources.needsLocal(setOf(local)))
    }

    @Test
    fun googleIsAskedOnlyWhenLinkedAndAGoogleListIsSelected() {
        assertTrue(TaskSources.needsGoogle(setOf(google), googleAccount = "me@example.com"))
        assertFalse(TaskSources.needsGoogle(setOf(google), googleAccount = null))
        assertFalse(TaskSources.needsLocal(setOf(google)))
        assertFalse(TaskSources.needsGoogle(emptySet(), googleAccount = "me@example.com"))
        assertFalse(TaskSources.needsLocal(emptySet()))
    }

    @Test
    fun mixedSelectionAsksBothSources() {
        val selected = setOf(local, google)
        assertTrue(TaskSources.needsGoogle(selected, googleAccount = "me@example.com"))
        assertTrue(TaskSources.needsLocal(selected))
    }

    @Test
    fun snapshotsCombineAndKeepOnlyAvailableSelectedLists() {
        val combined = TaskSnapshot(listOf(list(local)), listOf(task(local))) + TaskSnapshot(listOf(list(google)), listOf(task(google)))
        assertEquals(listOf(local, google), combined.lists.map { it.id })
        assertEquals(listOf(local, google), combined.items.map { it.listId })
        val pro = Entitlement(purchased = true, trialEndsAt = Instant.EPOCH, now = Instant.EPOCH)
        assertEquals(setOf(local, google), combined.allowedLists(setOf(local, google, "g:gone"), pro))
        // Without Google (skipped or unavailable), local lists are still allowed.
        assertEquals(setOf(local), TaskSnapshot(listOf(list(local))).allowedLists(setOf(local, google), pro))
    }
}
