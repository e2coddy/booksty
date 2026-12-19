package com.example.ui.screens

import org.junit.Assert.*
import org.junit.Test

class BookSpineSizingTest {
    @Test fun matchingRatioPreservesNarrowCrop() {
        assertEquals(30f, photoSpineWidth(200,1000,150f)!!, .001f)
        assertEquals(45f, photoSpineWidth(300,1000,150f)!!, .001f)
    }
    @Test fun extremeRatiosStayWithinShelfBounds() {
        assertEquals(16f, photoSpineWidth(10,1000,150f)!!, .001f)
        assertEquals(80f, photoSpineWidth(1200,1000,150f)!!, .001f)
    }
    @Test fun invalidDimensionsUseFallbackBookWidth() {
        assertNull(photoSpineWidth(0,1000,150f))
        assertNull(photoSpineWidth(100,0,150f))
        assertNull(photoSpineWidth(100,100,Float.NaN))
    }
}
