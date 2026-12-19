package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import com.example.data.reader.InkPoint
import com.example.data.reader.InkStroke

/** Ink is rendered in a separate layer tied to each stable FB2 fragment. */
@Composable
fun Fb2InkLayer(
    pageIndex: Int,
    strokes: List<InkStroke>,
    editing: Boolean,
    eraser: Boolean,
    color: Int,
    modifier: Modifier = Modifier,
    onStroke: (InkStroke) -> Unit,
    onErase: (List<InkPoint>) -> Unit
) {
    var inProgress by remember(pageIndex) { mutableStateOf<InkStroke?>(null) }
    val gesture = if (!editing) Modifier else Modifier.pointerInput(pageIndex, eraser, color) {
        fun normalized(point: Offset): InkPoint = InkPoint(
            (point.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f),
            (point.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
        )
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            val positions = mutableListOf(normalized(down.position))
            if (!eraser) inProgress = InkStroke(color, 0.006f, positions.toList())
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) {
                    change.consume()
                    if (eraser) onErase(positions)
                    else onStroke(InkStroke(color, 0.006f, positions.toList()))
                    break
                }
                val point = normalized(change.position)
                if (positions.lastOrNull() != point) positions.add(point)
                if (!eraser) inProgress = InkStroke(color, 0.006f, positions.toList())
                change.consume()
            }
            inProgress = null
        }
    }
    Canvas(modifier.then(gesture)) {
        (strokes + listOfNotNull(inProgress)).forEach { stroke ->
            val ink = Color(stroke.color)
            if (stroke.points.size == 1) {
                val pt = stroke.points.first()
                drawCircle(ink, radius = (size.width * stroke.width / 2f).coerceAtLeast(1f),
                    center = Offset(pt.x * size.width, pt.y * size.height))
            } else {
                val path = Path()
                stroke.points.forEachIndexed { index, point ->
                    val x = point.x * size.width
                    val y = point.y * size.height
                    if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, ink, style = Stroke(width = (stroke.width * size.width).coerceAtLeast(1.5f),
                    cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

