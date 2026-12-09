package net.ramadas.caldash.ui.views

import java.time.Instant

/** Column placement for overlapping timed events within one day. */
data class Placement<T>(val item: T, val column: Int, val columns: Int)

object TimelineLayout {
    /**
     * Groups transitively overlapping events into clusters and assigns each event the first
     * free column in its cluster; all events in a cluster share the cluster's column count.
     */
    fun <T> place(items: List<T>, start: (T) -> Instant, end: (T) -> Instant): List<Placement<T>> {
        val sorted = items.sortedWith(compareBy<T>({ start(it) }, { end(it) }))
        val result = mutableListOf<Placement<T>>()
        var cluster = mutableListOf<Pair<T, Int>>()
        var columnEnds = mutableListOf<Instant>()
        var clusterEnd: Instant? = null

        fun flush() {
            val n = columnEnds.size
            cluster.forEach { (item, col) -> result += Placement(item, col, n) }
            cluster = mutableListOf(); columnEnds = mutableListOf(); clusterEnd = null
        }

        for (item in sorted) {
            val s = start(item)
            val e = maxOf(end(item), s.plusSeconds(60))
            if (clusterEnd != null && !s.isBefore(clusterEnd)) flush()
            val col = columnEnds.indexOfFirst { !s.isBefore(it) }.let { if (it == -1) columnEnds.size else it }
            if (col == columnEnds.size) columnEnds += e else columnEnds[col] = e
            cluster += item to col
            clusterEnd = clusterEnd?.let { maxOf(it, e) } ?: e
        }
        flush()
        return result
    }
}
