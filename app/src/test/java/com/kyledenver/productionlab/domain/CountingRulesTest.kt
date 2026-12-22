package com.kyledenver.productionlab.domain

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CountingRulesTest {

    private var nextId = 1L
    private fun crate(size: Int) = CountEntry(nextId++, size, true)
    private fun loose(pieces: Int) = CountEntry(nextId++, pieces, false)
    private fun List<CountEntry>.undo(): List<CountEntry> {
        val last = CountingRules.lastUndoable(this) ?: return this
        return this + CountEntry(nextId++, -last.pieces, last.isCrate, last.id)
    }

    @Test fun `percent matches the example from work`() {
        assertEquals(34, CountingRules.percent(8_160, 24_000))
        assertEquals(99, CountingRules.percent(23_999, 24_000))
        assertEquals(100, CountingRules.percent(24_000, 24_000))
        assertEquals(100, CountingRules.percent(25_000, 24_000))
        assertEquals(0, CountingRules.percent(10, 0))
    }

    @Test fun `crates left rounds up`() {
        assertEquals(161, CountingRules.progress(4_002, emptyList(), 25).cratesLeft)
        assertEquals(7, CountingRules.progress(2_000, emptyList(), 300).cratesLeft)
        assertEquals(5, CountingRules.progress(2_000, emptyList(), 400).cratesLeft)
    }

    @Test fun `a partly filled crate counts as one`() {
        assertEquals(2, CountingRules.progress(15, listOf(loose(15)), 10).cratesUsed)
    }

    @Test fun `crates left is unknown until the size is set`() {
        val result = CountingRules.progress(500, listOf(loose(20)), null)
        assertNull(result.cratesLeft)
        assertEquals(20, result.done)
        assertEquals(1, result.cratesUsed)
    }

    @Test fun `mixed crate sizes and undo`() {
        var entries = List(6) { crate(300) } + crate(400)
        assertEquals(2_200, CountingRules.progress(5_200, entries, 300).done)
        entries = entries.undo().undo()
        val result = CountingRules.progress(5_200, entries, 300)
        assertEquals(1_500, result.done)
        assertEquals(5, result.cratesUsed)
        assertEquals(9, entries.size)
    }

    @Test fun `nothing to undo leaves the history alone`() {
        assertNull(CountingRules.lastUndoable(emptyList()))
        assertNull(CountingRules.lastUndoable(listOf(crate(25)).undo()))
    }

    @Test fun `random shifts always add up`() {
        val random = Random(2026)
        repeat(20_000) {
            val size = random.nextInt(1, 401)
            val forecast = random.nextInt(0, 9_000)
            val expected = ArrayDeque<Pair<Int, Boolean>>()
            var entries = emptyList<CountEntry>()
            repeat(random.nextInt(0, 25)) {
                when (random.nextInt(4)) {
                    0, 1 -> { entries = entries + crate(size); expected.addLast(size to true) }
                    2 -> random.nextInt(1, 120).let { entries = entries + loose(it); expected.addLast(it to false) }
                    else -> { entries = entries.undo(); expected.removeLastOrNull() }
                }
            }
            val result = CountingRules.progress(forecast, entries, size)
            val looseLeft = expected.filterNot { it.second }.sumOf { it.first }
            assertEquals(expected.sumOf { it.first }, result.done)
            assertEquals(expected.count { it.second } + CountingRules.ceilDiv(looseLeft, size), result.cratesUsed)
            // Enough crates for what is left, and not one crate more.
            val room = CountingRules.ceilDiv(looseLeft, size) * size - looseLeft
            val left = result.cratesLeft!!
            assertTrue(left * size + room >= result.remaining)
            assertTrue(left == 0 || (left - 1) * size + room < result.remaining)
        }
    }
}
