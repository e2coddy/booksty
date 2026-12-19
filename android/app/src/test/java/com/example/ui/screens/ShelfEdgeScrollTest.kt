package com.example.ui.screens

import org.junit.Assert.*
import org.junit.Test

class ShelfEdgeScrollTest {
    @Test fun scrollsOnlyNearEdges() {
        assertEquals(0f,shelfEdgeScrollSpeed(300f,0f,600f,88f),.001f)
        assertTrue(shelfEdgeScrollSpeed(5f,0f,600f,88f)<0f)
        assertTrue(shelfEdgeScrollSpeed(595f,0f,600f,88f)>0f)
    }
    @Test fun edgeIsFasterThanNearZoneBoundary() {
        assertTrue(-shelfEdgeScrollSpeed(5f,0f,600f,88f)>-shelfEdgeScrollSpeed(65f,0f,600f,88f))
        assertEquals(0f,shelfEdgeScrollSpeed(Float.NaN,0f,600f,88f),.001f)
        assertEquals(0f,shelfEdgeScrollSpeed(20f,600f,600f,88f),.001f)
    }
    @Test fun appliesToNestedSmallViewports() {
        assertTrue(shelfEdgeScrollSpeed(421f,400f,600f,88f)<0f)
        assertTrue(shelfEdgeScrollSpeed(579f,400f,600f,88f)>0f)
    }
}
