package com.example.data.reader

/** Fractional coordinates make ink independent from the absolute device resolution. */
data class InkPoint(val x: Float, val y: Float)
data class InkStroke(val color: Int, val width: Float, val points: List<InkPoint>)

/** Erase only intersecting strokes, preserving the rest of the annotations. */
fun eraseInkStrokes(strokes: List<InkStroke>, eraserPath: List<InkPoint>, radius: Float = 0.035f): List<InkStroke> {
    if (eraserPath.isEmpty()) return strokes
    val radiusSquared = radius * radius
    return strokes.filterNot { stroke ->
        stroke.points.any { point -> eraserPath.any { eraser ->
            val dx = (point.x - eraser.x)
            val dy = (point.y - eraser.y)
            dx * dx + dy * dy <= radiusSquared
        } }
    }
}
