package com.example.ui.screens

/** Pixels per second, with sign indicating upward/downward scrolling. */
internal fun shelfEdgeScrollSpeed(
    pointer: Float,
    viewportStart: Float,
    viewportEnd: Float,
    activationPixels: Float,
    maximumPixelsPerSecond: Float = 1100f
): Float {
    if (!pointer.isFinite() || !viewportStart.isFinite() || !viewportEnd.isFinite() ||
        !activationPixels.isFinite() || !maximumPixelsPerSecond.isFinite() ||
        viewportEnd <= viewportStart || activationPixels <= 0f || maximumPixelsPerSecond <= 0f ||
        pointer < viewportStart - 32f || pointer > viewportEnd + 32f
    ) return 0f
    val zone = minOf(activationPixels, (viewportEnd - viewportStart) * .45f)
    val top = maxOf(0f, pointer - viewportStart)
    val bottom = maxOf(0f, viewportEnd - pointer)
    if (top >= zone && bottom >= zone) return 0f
    val nearTop = top < bottom
    val distance = if (nearTop) top else bottom
    val closeness = 1f - distance / zone
    return (if (nearTop) -1f else 1f) * maximumPixelsPerSecond * closeness * closeness
}
