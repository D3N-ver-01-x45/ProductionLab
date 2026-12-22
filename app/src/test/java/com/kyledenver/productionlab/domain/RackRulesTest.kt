package com.kyledenver.productionlab.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RackRulesTest {

    private fun check(left: Int, vararg screens: Int, coated: Int = 0) = RackRules.status(left, screens.toList(), coated, 0)

    @Test fun `uneven screens use their own average`() {
        val screens = List(9) { 20 } + List(4) { 18 } + List(5) { 17 } + List(4) { 16 } + List(2) { 12 }
        val rack = RackRules.status(1_224, screens, 0, 0)
        assertEquals(425, rack.goodOnRack)
        assertEquals(799, rack.toCook)
        assertEquals(18, rack.perScreen)
        assertEquals(46, rack.screensToFry)
    }

    @Test fun `screens are rounded up, but an exact fit is not`() {
        assertEquals(2, check(60, 20).screensToFry)
        assertEquals(3, check(61, 20).screensToFry)
    }

    @Test fun `enough on the rack means nothing to cook`() {
        assertEquals(0, check(30, 20, 20).toCook)
        assertEquals(0, check(30, 20, 20).screensToFry)
    }

    @Test fun `no number is given before a check or without a good piece`() {
        assertNull(check(500).toCook)
        assertEquals(500, check(500, 0).toCook)
        assertNull(check(500, 0).screensToFry)
    }

    @Test fun `coating more than was counted never makes the rack negative`() {
        assertEquals(0, check(500, 20, coated = 50).goodOnRack)
        assertEquals(500, check(500, 20, coated = 50).toCook)
    }
}
