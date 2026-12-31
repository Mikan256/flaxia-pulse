package io.github.mikan256.flaxiapulse.ui.scheduled

import io.github.mikan256.flaxiapulse.data.api.Post
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduledSortTest {
    @Test
    fun sortsScheduledPostsByScheduledAtAscending() {
        val later = Post(id = "p3", scheduledAt = "2026-01-03T09:00:00.000Z")
        val earliest = Post(id = "p1", scheduledAt = "2026-01-01T09:00:00.000Z")
        val middle = Post(id = "p2", scheduledAt = "2026-01-02T09:00:00.000Z")

        val sorted = sortScheduledPosts(listOf(later, earliest, middle))

        assertEquals(listOf("p1", "p2", "p3"), sorted.map { it.id })
    }

    @Test
    fun preservesRelativeOrderForEqualScheduledAt() {
        val first = Post(id = "a", scheduledAt = "2026-01-02T09:00:00.000Z")
        val second = Post(id = "b", scheduledAt = "2026-01-02T09:00:00.000Z")
        val earlier = Post(id = "c", scheduledAt = "2026-01-01T09:00:00.000Z")

        val sorted = sortScheduledPosts(listOf(first, second, earlier))

        assertEquals(listOf("c", "a", "b"), sorted.map { it.id })
    }

    @Test
    fun putsMissingScheduledAtLast() {
        val withTime = Post(id = "p1", scheduledAt = "2026-01-01T09:00:00.000Z")
        val blank = Post(id = "p2", scheduledAt = "")
        val missing = Post(id = "p3", scheduledAt = null)

        val sorted = sortScheduledPosts(listOf(missing, blank, withTime))

        assertEquals("p1", sorted.first().id)
        assertEquals(setOf("p2", "p3"), sorted.drop(1).map { it.id }.toSet())
    }
}
