package com.example.ui.components

/** A narrow guide is used for spines; covers get a wider guide. */
internal enum class BookPhotoMode { SPINE, COVER }

internal data class CropBounds(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    fun valid(): Boolean = left >= 0f && top >= 0f && right <= 1f && bottom <= 1f && right > left && bottom > top
}

internal fun startingCrop(mode: BookPhotoMode) = if (mode == BookPhotoMode.SPINE)
    CropBounds(.39f, .075f, .61f, .925f)
else CropBounds(.075f, .085f, .925f, .915f)

internal enum class CropDrag { MOVE, LEFT, RIGHT, TOP, BOTTOM, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

/** Pure geometry: no camera side effects; safe to unit-test. */
internal fun moveCrop(c: CropBounds, mode: CropDrag, dx: Float, dy: Float): CropBounds {
    val minW = .045f
    val minH = .10f
    return when (mode) {
        CropDrag.MOVE -> {
            val x = dx.coerceIn(-c.left, 1f - c.right)
            val y = dy.coerceIn(-c.top, 1f - c.bottom)
            CropBounds(c.left + x, c.top + y, c.right + x, c.bottom + y)
        }
        else -> {
            val l = if (mode in listOf(CropDrag.LEFT, CropDrag.TOP_LEFT, CropDrag.BOTTOM_LEFT))
                (c.left + dx).coerceIn(0f, c.right - minW) else c.left
            val r = if (mode in listOf(CropDrag.RIGHT, CropDrag.TOP_RIGHT, CropDrag.BOTTOM_RIGHT))
                (c.right + dx).coerceIn(l + minW, 1f) else c.right
            val t = if (mode in listOf(CropDrag.TOP, CropDrag.TOP_LEFT, CropDrag.TOP_RIGHT))
                (c.top + dy).coerceIn(0f, c.bottom - minH) else c.top
            val b = if (mode in listOf(CropDrag.BOTTOM, CropDrag.BOTTOM_LEFT, CropDrag.BOTTOM_RIGHT))
                (c.bottom + dy).coerceIn(t + minH, 1f) else c.bottom
            CropBounds(l, t, r, b)
        }
    }
}

