package com.pokerlanka.mixflix.core.sync

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeTest {

    private fun p(id: String, name: String, createdAt: Long = 0L, hasData: Boolean = true) =
        MergeProfile(id, name, createdAt, hasData)

    @Test
    fun `first device keeps all its profiles`() {
        val plan = SyncMerge.planProfiles(listOf(p("a", "Gayan"), p("b", "Kids", hasData = false)), emptyList(), 5)
        assertEquals(mapOf("a" to "a", "b" to "b"), plan.target)
        assertTrue(plan.dropped.isEmpty())
    }

    @Test
    fun `a profile with the same name joins the account's profile`() {
        val plan = SyncMerge.planProfiles(
            local = listOf(p("tv1", " gayan ")),
            cloud = listOf(p("c1", "Gayan"), p("c2", "Amma")),
            maxProfiles = 5
        )
        assertEquals(mapOf("tv1" to "c1"), plan.target)
    }

    @Test
    fun `a fresh device's empty profile is dropped`() {
        val plan = SyncMerge.planProfiles(
            local = listOf(p("tv1", "Me", hasData = false)),
            cloud = listOf(p("c1", "Gayan")),
            maxProfiles = 5
        )
        assertTrue(plan.target.isEmpty())
        assertEquals(setOf("tv1"), plan.dropped)
    }

    @Test
    fun `a profile with lists is added while there is room`() {
        val plan = SyncMerge.planProfiles(
            local = listOf(p("tv1", "Thaththa")),
            cloud = listOf(p("c1", "Gayan")),
            maxProfiles = 5
        )
        assertEquals(mapOf("tv1" to "tv1"), plan.target)
    }

    @Test
    fun `with no room, lists go to the account's oldest profile`() {
        val cloud = listOf(p("c3", "C", 30), p("c1", "A", 10), p("c2", "B", 20))
        val plan = SyncMerge.planProfiles(
            local = listOf(p("x", "X", 1), p("y", "Y", 2)),
            cloud = cloud,
            maxProfiles = 4
        )
        // x takes the last free place; y has none left.
        assertEquals(mapOf("x" to "x", "y" to "c1"), plan.target)
    }

    @Test
    fun `a device connected before keeps its ids`() {
        val plan = SyncMerge.planProfiles(
            local = listOf(p("c1", "Renamed here")),
            cloud = listOf(p("c1", "Gayan")),
            maxProfiles = 5
        )
        assertEquals(mapOf("c1" to "c1"), plan.target)
    }

    @Test
    fun `every local profile is placed or dropped`() {
        val local = listOf(p("a", "Gayan"), p("b", "New", hasData = false), p("c", "Other"))
        val plan = SyncMerge.planProfiles(local, listOf(p("c1", "Gayan")), 5)
        assertEquals(local.map { it.id }.toSet(), plan.target.keys + plan.dropped)
    }

    @Test
    fun `last change wins, and an equal time changes nothing`() {
        assertTrue(SyncMerge.isNewer(2, null))
        assertTrue(SyncMerge.isNewer(2, 1))
        assertFalse(SyncMerge.isNewer(2, 2))
        assertFalse(SyncMerge.isNewer(1, 2))
    }
}
