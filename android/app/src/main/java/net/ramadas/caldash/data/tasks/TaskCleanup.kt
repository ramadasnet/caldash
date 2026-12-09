package net.ramadas.caldash.data.tasks

import java.time.Instant

/** Decides which completed tasks may be auto-deleted. */
object TaskCleanup {

    data class Candidate(
        val id: String,
        val parentId: String?,
        val completed: Boolean,
        val hasDue: Boolean,
        val completedAt: Instant?,
    )

    /**
     * Completed tasks without a due date, completed before [cutoff]. A task is kept when any
     * of its subtasks is kept, so deleting never removes open or recent work. Children come
     * before their parents in the result.
     */
    fun deletable(tasks: List<Candidate>, cutoff: Instant): List<String> {
        val byId = tasks.associateBy { it.id }
        val eligible = tasks.filter { it.completed && !it.hasDue && it.completedAt != null && it.completedAt.isBefore(cutoff) }
            .map { it.id }.toMutableSet()
        // Walk up from every kept task and protect all of its ancestors.
        tasks.filter { it.id !in eligible }.forEach { kept ->
            var parent = kept.parentId
            val seen = mutableSetOf<String>()
            while (parent != null && seen.add(parent)) {
                eligible -= parent
                parent = byId[parent]?.parentId
            }
        }
        fun depth(id: String): Int {
            var d = 0
            var p = byId[id]?.parentId
            val seen = mutableSetOf<String>()
            while (p != null && seen.add(p)) { d++; p = byId[p]?.parentId }
            return d
        }
        return eligible.sortedByDescending(::depth)
    }
}
