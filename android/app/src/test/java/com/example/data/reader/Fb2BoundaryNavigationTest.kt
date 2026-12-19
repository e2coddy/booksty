package com.example.data.reader

import org.junit.Assert.*
import org.junit.Test

class Fb2BoundaryNavigationTest {
    @Test fun movesToNextPageOnlyAfterOverscrollThreshold() {
        val navigator = Fb2BoundaryNavigation(64f)
        assertNull(navigator.consume(-30f, atTop = false, atBottom = true, pageIndex = 5, pageCount = 100))
        assertEquals(6, navigator.consume(-35f, atTop = false, atBottom = true, pageIndex = 5, pageCount = 100))
    }
    @Test fun movesBackFromBeginningOfPage() {
        val navigator = Fb2BoundaryNavigation(64f)
        assertEquals(4, navigator.consume(80f, atTop = true, atBottom = false, pageIndex = 5, pageCount = 100))
    }
    @Test fun doesNotMoveDuringOrdinaryScrolling() {
        val navigator = Fb2BoundaryNavigation(64f)
        assertNull(navigator.consume(-200f, atTop = false, atBottom = false, pageIndex = 5, pageCount = 100))
        assertNull(navigator.consume(200f, atTop = false, atBottom = false, pageIndex = 5, pageCount = 100))
    }
    @Test fun neverMovesPastFirstOrLastPage() {
        val navigator = Fb2BoundaryNavigation(64f)
        assertNull(navigator.consume(100f, atTop = true, atBottom = false, pageIndex = 0, pageCount = 100))
        assertNull(navigator.consume(-100f, atTop = false, atBottom = true, pageIndex = 99, pageCount = 100))
    }
    @Test fun directionChangeResetsPartialSwipe() {
        val navigator = Fb2BoundaryNavigation(64f)
        assertNull(navigator.consume(-45f, atTop = false, atBottom = true, pageIndex = 5, pageCount = 100))
        assertNull(navigator.consume(30f, atTop = true, atBottom = false, pageIndex = 5, pageCount = 100))
        assertNull(navigator.consume(-45f, atTop = false, atBottom = true, pageIndex = 5, pageCount = 100))
    }
}
