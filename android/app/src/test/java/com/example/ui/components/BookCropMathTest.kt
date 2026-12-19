package com.example.ui.components

import org.junit.Assert.*
import org.junit.Test

class BookCropMathTest {
    @Test fun spineStartsNarrowAndCentered() {
        val c = startingCrop(BookPhotoMode.SPINE)
        assertTrue(c.valid())
        assertTrue(c.right - c.left < .30f)
        assertEquals(.5f, (c.left+c.right)/2f, .0001f)
        assertEquals(.5f, (c.top+c.bottom)/2f, .0001f)
    }

    @Test fun movingCropNeverLeaksOutsideImage() {
        val c = startingCrop(BookPhotoMode.SPINE)
        val right = moveCrop(c,CropDrag.MOVE, 10f, 10f)
        assertTrue(right.valid())
        assertEquals(1f, right.right, .0001f)
        assertEquals(1f, right.bottom, .0001f)
        val left = moveCrop(c,CropDrag.MOVE,-10f,-10f)
        assertTrue(left.valid())
        assertEquals(0f, left.left, .0001f)
        assertEquals(0f, left.top, .0001f)
    }

    @Test fun handlesKeepMinimumSize() {
        var c = startingCrop(BookPhotoMode.SPINE)
        c=moveCrop(c,CropDrag.RIGHT,-100f,0f)
        assertTrue(c.valid())
        assertTrue(c.right-c.left>=.044f)
        c=moveCrop(c,CropDrag.BOTTOM,0f,-100f)
        assertTrue(c.valid())
        assertTrue(c.bottom-c.top>=.099f)
    }

    @Test fun edgesAllowOffCenterSpine() {
        val c=startingCrop(BookPhotoMode.SPINE)
        val offcenter=moveCrop(c,CropDrag.MOVE,-.20f,0f)
        assertTrue(offcenter.valid())
        assertEquals(c.left-.20f,offcenter.left,.0001f)
    }
}
