package com.example.ui.components

import com.example.data.model.PetCatalog
import com.example.data.model.PetMood
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun DragonPetOrb(
    stageIndex: Int,
    equipped: List<String>,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    speciesId: String = "lavender",
    mood: PetMood? = null,
    transparent: Boolean = false
) {
    val species = PetCatalog.speciesFor(speciesId)
    val transition = rememberInfiniteTransition(label = "dragon_float")
    val floatOffsetY by transition.animateFloat(
        initialValue = 0f,
        targetValue = -8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1750, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dragon_y"
    )
    val floatRotation by transition.animateFloat(
        initialValue = -1.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1750, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dragon_rot"
    )

    val blink by transition.animateFloat(initialValue=1f,targetValue=1f,animationSpec=infiniteRepeatable(keyframes { durationMillis=4600; 1f at 0; 1f at 4200; 0.05f at 4310; 1f at 4450; 1f at 4600 }),label="blink")
    val expression = mood ?: PetMood.HAPPY
    val bounce by animateFloatAsState(if(expression==PetMood.LOVED || expression==PetMood.SURPRISED) 1.09f else 1f, tween(220), label="reaction")
    val orbBrush = if (isDarkTheme) {
        Brush.radialGradient(
            colors = listOf(Color(0xFF514362), Color(0xFF342B43))
        )
    } else {
        Brush.radialGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0xFFF5EFFF), Color(0xFFE9E0F8))
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .then(if(transparent) Modifier else Modifier.background(orbBrush))
            .padding(8.dp)
            .semantics { contentDescription = if (stageIndex == 0) "Яйцо: ${species.name}" else species.name },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "✦",
            color = Color(0xFF9B83D5),
            fontSize = 20.sp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .offset(x = 18.dp, y = 16.dp)
        )
        Text(
            text = "✧",
            color = Color(0xFF9B83D5),
            fontSize = 20.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = (-16).dp, y = (-18).dp)
        )

        Canvas(
            modifier = Modifier
                .size(210.dp)
                .fillMaxSize()
                .graphicsLayer {
                    translationY = if(expression==PetMood.SLEEPING) floatOffsetY*.15f else if(expression==PetMood.HAPPY || expression==PetMood.LOVED) floatOffsetY else floatOffsetY*.4f
                    translationX = if(expression==PetMood.ANGRY) floatRotation*3 else 0f
                    rotationZ = when(expression) { PetMood.ANGRY -> floatRotation*3; PetMood.SLEEPING -> -12f; PetMood.SAD,PetMood.LONELY,PetMood.CRYING,PetMood.WAITING -> -4f; else -> floatRotation }
                    scaleX = bounce * (1f + floatRotation*.008f)
                    scaleY = bounce * (1f - floatRotation*.012f)
                }
        ) {
            val scaleFactor = (0.85f + (stageIndex.coerceIn(0, 13) * 0.02f)).coerceAtMost(1.11f)

            val unit = minOf(size.width, size.height) / 320f
            scale(
                scaleX = scaleFactor,
                scaleY = scaleFactor,
                pivot = Offset(160f * unit, 168f * unit)
            ) {
                if (stageIndex == 0) drawDragonEgg(unit, Color(species.color)) else if (species.id == "lavender") drawDragonLayers(unit = unit, stageIndex = stageIndex, equipped = equipped, mood=expression, blink=blink) else drawMythicalPet(unit, stageIndex, equipped, species.id, Color(species.color),expression,blink,floatRotation/1.6f)
                drawGiftGear(unit, equipped)
                if(stageIndex==0) mood?.let { drawMood(unit, it) }
            }
        }
    }
}

@Composable
fun DragonPetMiniOrb(
    stageIndex: Int,
    equipped: List<String>,
    isDarkTheme: Boolean,
    modifier: Modifier = Modifier,
    speciesId: String = "lavender"
) {
    val species = PetCatalog.speciesFor(speciesId)
    val transition = rememberInfiniteTransition(label = "mini_dragon_float")
    val floatOffsetY by transition.animateFloat(
        initialValue = 0f,
        targetValue = -3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1750, easing = EaseInOutSine),
            repeatMode = RepeatMode.Reverse
        ),
        label = "mini_dragon_y"
    )

    val orbBrush = if (isDarkTheme) {
        Brush.radialGradient(
            colors = listOf(Color(0xFF514362), Color(0xFF342B43))
        )
    } else {
        Brush.radialGradient(
            colors = listOf(Color(0xFFFFFFFF), Color(0xFFF3EBFF), Color(0xFFE7DCF8))
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(orbBrush)
            .padding(4.dp)
            .semantics { contentDescription = if (stageIndex == 0) "Яйцо: ${species.name}" else species.name },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationY = floatOffsetY
                }
        ) {
            val unit = minOf(size.width, size.height) / 320f
            scale(
                scaleX = 1.0f,
                scaleY = 1.0f,
                pivot = Offset(160f * unit, 160f * unit)
            ) {
                if (stageIndex == 0) drawDragonEgg(unit, Color(species.color)) else if (species.id == "lavender") drawDragonLayers(unit = unit, stageIndex = stageIndex, equipped = equipped) else drawMythicalPet(unit, stageIndex, equipped, species.id, Color(species.color))
                drawGiftGear(unit, equipped)
            }
        }
    }
}

private fun DrawScope.drawDragonEgg(unit: Float, tint: Color = Color(0xFFB49AD9)) {
    fun p(x: Float, y: Float) = Offset(x * unit, y * unit)
    drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFFE7D3FF).copy(alpha = 0.7f), Color.Transparent), center = p(160f, 165f), radius = 145f * unit),
        radius = 145f * unit, center = p(160f, 165f)
    )
    val shell = Path().apply {
        moveTo(160f * unit, 42f * unit)
        cubicTo(116f * unit, 42f * unit, 72f * unit, 139f * unit, 72f * unit, 204f * unit)
        cubicTo(72f * unit, 255f * unit, 109f * unit, 280f * unit, 160f * unit, 280f * unit)
        cubicTo(211f * unit, 280f * unit, 248f * unit, 255f * unit, 248f * unit, 204f * unit)
        cubicTo(248f * unit, 139f * unit, 204f * unit, 42f * unit, 160f * unit, 42f * unit)
        close()
    }
    drawPath(shell, brush = Brush.linearGradient(listOf(Color(0xFFF9F0FF), tint.copy(alpha = 0.8f), tint), start = p(95f, 70f), end = p(235f, 270f)))
    drawPath(shell, color = tint, style = Stroke(width = 5f * unit))
    drawOval(Color.White.copy(alpha = 0.45f), topLeft = p(111f, 100f), size = Size(22f * unit, 62f * unit))
    for ((x, y, r) in listOf(Triple(171f, 105f, 12f), Triple(199f, 180f, 17f), Triple(130f, 218f, 13f))) {
        val star = Path().apply {
            moveTo(x * unit, (y-r) * unit)
            lineTo((x+r*0.3f)*unit, (y-r*0.3f)*unit)
            lineTo((x+r)*unit, y*unit)
            lineTo((x+r*0.3f)*unit, (y+r*0.3f)*unit)
            lineTo(x*unit, (y+r)*unit)
            lineTo((x-r*0.3f)*unit, (y+r*0.3f)*unit)
            lineTo((x-r)*unit, y*unit)
            lineTo((x-r*0.3f)*unit, (y-r*0.3f)*unit)
            close()
        }
        drawPath(star, Color(0xFFF5D78D))
    }
}

private fun DrawScope.drawDragonLayers(
    unit: Float,
    stageIndex: Int,
    equipped: List<String>,
    mood: PetMood = PetMood.HAPPY,
    blink: Float = 1f
) {
    if (stageIndex == 0) {
        drawDragonEgg(unit)
        return
    }
    fun p(x: Float, y: Float) = Offset(x * unit, y * unit)
    val outlineColor = Color(0xFF8064BD)
    val hornOutline = Color(0xFF8B6BB7)
    val stroke5 = Stroke(width = 5f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val stroke4 = Stroke(width = 4f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
    val stroke3 = Stroke(width = 3f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)

    if (stageIndex >= 9 || equipped.contains("stars")) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(0xFFE7D3FF).copy(alpha = if (equipped.contains("stars")) 0.55f else 0.30f),
                    Color.Transparent
                ),
                center = p(160f, 168f),
                radius = 138f * unit
            ),
            radius = 138f * unit,
            center = p(160f, 168f)
        )
    }

    if (equipped.contains("stars")) {
        drawCircle(
            color = Color(0xFFF3CE74).copy(alpha = 0.65f),
            radius = 118f * unit,
            center = p(160f, 162f),
            style = Stroke(width = 2.5f * unit)
        )
        listOf(
            p(54f, 92f) to 5.5f,
            p(268f, 96f) to 5.5f,
            p(42f, 206f) to 4.5f,
            p(278f, 204f) to 4.5f,
            p(160f, 34f) to 5.0f
        ).forEach { (center, radius) ->
            drawCircle(Color(0xFFF4CF78), radius = radius * unit, center = center)
            drawCircle(Color(0xFFFFFFFF), radius = (radius * 0.45f) * unit, center = center)
        }
    }

    if (equipped.contains("cape")) {
        val cape = Path().apply {
            moveTo(116f * unit, 212f * unit)
            cubicTo(74f * unit, 224f * unit, 66f * unit, 266f * unit, 82f * unit, 286f * unit)
            quadraticTo(160f * unit, 298f * unit, 238f * unit, 286f * unit)
            cubicTo(254f * unit, 266f * unit, 246f * unit, 224f * unit, 204f * unit, 212f * unit)
            close()
        }
        drawPath(cape, color = Color(0xFF7D55B8))
        drawPath(cape, color = Color(0xFF5D3B91), style = stroke4)
        val capeTrim = Path().apply {
            moveTo(90f * unit, 276f * unit)
            quadraticTo(160f * unit, 288f * unit, 230f * unit, 276f * unit)
        }
        drawPath(capeTrim, color = Color(0xFFF4CF78), style = stroke3)
    }

    if (equipped.contains("wings")) {
        val leftWing = Path().apply {
            moveTo(104f * unit, 155f * unit)
            cubicTo(44f * unit, 83f * unit, 19f * unit, 112f * unit, 47f * unit, 184f * unit)
            cubicTo(61f * unit, 218f * unit, 86f * unit, 226f * unit, 119f * unit, 200f * unit)
        }
        val rightWing = Path().apply {
            moveTo(216f * unit, 155f * unit)
            cubicTo(276f * unit, 83f * unit, 301f * unit, 112f * unit, 273f * unit, 184f * unit)
            cubicTo(259f * unit, 218f * unit, 234f * unit, 226f * unit, 201f * unit, 200f * unit)
        }
        drawPath(leftWing, color = Color(0xFFB99BE9))
        drawPath(leftWing, color = outlineColor, style = stroke5)
        drawPath(rightWing, color = Color(0xFFB99BE9))
        drawPath(rightWing, color = outlineColor, style = stroke5)
        drawLine(Color(0xFFE9DDFF), p(65f, 151f), p(107f, 180f), strokeWidth = 5f * unit, cap = StrokeCap.Round)
        drawLine(Color(0xFFE9DDFF), p(255f, 151f), p(213f, 180f), strokeWidth = 5f * unit, cap = StrokeCap.Round)
    }

    val leftFoot = Path().apply {
        moveTo(119f * unit, 220f * unit)
        cubicTo(82f * unit, 245f * unit, 67f * unit, 273f * unit, 88f * unit, 281f * unit)
        quadraticTo(116f * unit, 289f * unit, 141f * unit, 249f * unit)
    }
    val rightFoot = Path().apply {
        moveTo(201f * unit, 220f * unit)
        cubicTo(238f * unit, 245f * unit, 251f * unit, 273f * unit, 230f * unit, 281f * unit)
        quadraticTo(202f * unit, 289f * unit, 177f * unit, 249f * unit)
    }
    drawPath(leftFoot, color = Color(0xFFAD91DC))
    drawPath(leftFoot, color = outlineColor, style = stroke5)
    drawPath(rightFoot, color = Color(0xFFAD91DC))
    drawPath(rightFoot, color = outlineColor, style = stroke5)

    drawOval(
        color = Color(0xFFC7AFEA),
        topLeft = p(98f, 144f),
        size = Size(124f * unit, 134f * unit)
    )
    drawOval(
        color = outlineColor,
        topLeft = p(98f, 144f),
        size = Size(124f * unit, 134f * unit),
        style = stroke5
    )
    drawOval(
        color = Color(0xFFEEE2FB),
        topLeft = p(124f, 171f),
        size = Size(72f * unit, 94f * unit)
    )

    val leftArm = Path().apply {
        moveTo(112f * unit, 194f * unit)
        quadraticTo(77f * unit, 204f * unit, 81f * unit, 233f * unit)
        quadraticTo(100f * unit, 236f * unit, 118f * unit, 219f * unit)
    }
    val rightArm = Path().apply {
        moveTo(208f * unit, 194f * unit)
        quadraticTo(243f * unit, 204f * unit, 239f * unit, 233f * unit)
        quadraticTo(220f * unit, 236f * unit, 202f * unit, 219f * unit)
    }
    drawPath(leftArm, color = Color(0xFFB99BE4))
    drawPath(leftArm, color = outlineColor, style = stroke5)
    drawPath(rightArm, color = Color(0xFFB99BE4))
    drawPath(rightArm, color = outlineColor, style = stroke5)

    val leftEar = Path().apply {
        moveTo(116f * unit, 133f * unit)
        quadraticTo(101f * unit, 103f * unit, 113f * unit, 83f * unit)
        quadraticTo(127f * unit, 92f * unit, 136f * unit, 113f * unit)
    }
    val rightEar = Path().apply {
        moveTo(204f * unit, 133f * unit)
        quadraticTo(219f * unit, 103f * unit, 207f * unit, 83f * unit)
        quadraticTo(193f * unit, 92f * unit, 184f * unit, 113f * unit)
    }
    drawPath(leftEar, color = Color(0xFFC7AFEA))
    drawPath(leftEar, color = outlineColor, style = stroke5)
    drawPath(rightEar, color = Color(0xFFC7AFEA))
    drawPath(rightEar, color = outlineColor, style = stroke5)

    when {
        stageIndex >= 8 -> {
            val lHorn = Path().apply {
                moveTo(118f * unit, 110f * unit)
                cubicTo(82f * unit, 100f * unit, 78f * unit, 66f * unit, 94f * unit, 58f * unit)
                quadraticTo(104f * unit, 82f * unit, 122f * unit, 84f * unit)
            }
            val rHorn = Path().apply {
                moveTo(202f * unit, 110f * unit)
                cubicTo(238f * unit, 100f * unit, 242f * unit, 66f * unit, 226f * unit, 58f * unit)
                quadraticTo(216f * unit, 82f * unit, 198f * unit, 84f * unit)
            }
            val hornFill = if (stageIndex >= 11) Color(0xFFF3D598) else Color(0xFFE7C5F2)
            drawPath(lHorn, color = hornFill)
            drawPath(lHorn, color = hornOutline, style = stroke5)
            drawPath(rHorn, color = hornFill)
            drawPath(rHorn, color = hornOutline, style = stroke5)
        }
        stageIndex >= 5 -> {
            val lHorn = Path().apply {
                moveTo(119f * unit, 111f * unit)
                quadraticTo(89f * unit, 104f * unit, 91f * unit, 76f * unit)
                quadraticTo(105f * unit, 89f * unit, 120f * unit, 84f * unit)
            }
            val rHorn = Path().apply {
                moveTo(201f * unit, 111f * unit)
                quadraticTo(231f * unit, 104f * unit, 229f * unit, 76f * unit)
                quadraticTo(215f * unit, 89f * unit, 200f * unit, 84f * unit)
            }
            drawPath(lHorn, color = Color(0xFFE7C5F2))
            drawPath(lHorn, color = hornOutline, style = stroke5)
            drawPath(rHorn, color = Color(0xFFE7C5F2))
            drawPath(rHorn, color = hornOutline, style = stroke5)
        }
        stageIndex >= 2 -> {
            val lHorn = Path().apply {
                moveTo(120f * unit, 112f * unit)
                quadraticTo(102f * unit, 98f * unit, 108f * unit, 81f * unit)
                quadraticTo(122f * unit, 89f * unit, 127f * unit, 100f * unit)
            }
            val rHorn = Path().apply {
                moveTo(200f * unit, 112f * unit)
                quadraticTo(218f * unit, 98f * unit, 212f * unit, 81f * unit)
                quadraticTo(198f * unit, 89f * unit, 193f * unit, 100f * unit)
            }
            drawPath(lHorn, color = Color(0xFFE7C5F2))
            drawPath(lHorn, color = hornOutline, style = stroke5)
            drawPath(rHorn, color = Color(0xFFE7C5F2))
            drawPath(rHorn, color = hornOutline, style = stroke5)
        }
        else -> {
            val lHorn = Path().apply {
                moveTo(121f * unit, 116f * unit)
                quadraticTo(109f * unit, 107f * unit, 113f * unit, 96f * unit)
                quadraticTo(123f * unit, 101f * unit, 127f * unit, 109f * unit)
            }
            val rHorn = Path().apply {
                moveTo(199f * unit, 116f * unit)
                quadraticTo(211f * unit, 107f * unit, 207f * unit, 96f * unit)
                quadraticTo(197f * unit, 101f * unit, 193f * unit, 109f * unit)
            }
            drawPath(lHorn, color = Color(0xFFE7C5F2))
            drawPath(lHorn, color = hornOutline, style = stroke4)
            drawPath(rHorn, color = Color(0xFFE7C5F2))
            drawPath(rHorn, color = hornOutline, style = stroke4)
        }
    }

    drawOval(
        color = Color(0xFFD6C2F0),
        topLeft = p(95f, 95f),
        size = Size(130f * unit, 116f * unit)
    )
    drawOval(
        color = outlineColor,
        topLeft = p(95f, 95f),
        size = Size(130f * unit, 116f * unit),
        style = stroke5
    )

    drawOval(Color(0xFFF1D9E8), topLeft = p(138f, 166f), size = Size(44f * unit, 26f * unit))
    drawPetFace(unit,126f,194f,159f,178f,mood,blink,Color(0xFF49385F))

    drawCircle(Color(0xFFE8A6C6).copy(alpha = 0.75f), radius = 10f * unit, center = p(105f, 181f))
    drawCircle(Color(0xFFE8A6C6).copy(alpha = 0.75f), radius = 10f * unit, center = p(215f, 181f))

    val crest = Path().apply {
        moveTo(144f * unit, 100f * unit)
        lineTo(160f * unit, 89f * unit)
        lineTo(176f * unit, 100f * unit)
    }
    drawPath(crest, color = Color(0xFFA78BD4), style = stroke5)

    if (stageIndex >= 10) {
        drawCircle(Color(0xFFF4CF78), radius = 4.5f * unit, center = p(160f, 114f))
        drawCircle(outlineColor, radius = 4.5f * unit, center = p(160f, 114f), style = Stroke(width = 2f * unit))
    }

    val bottomLine = Path().apply {
        moveTo(138f * unit, 271f * unit)
        quadraticTo(160f * unit, 281f * unit, 182f * unit, 271f * unit)
    }
    drawPath(bottomLine, color = outlineColor, style = stroke5)

    if (equipped.contains("scarf")) {
        val scarfTail = Path().apply {
            moveTo(176f * unit, 210f * unit)
            lineTo(194f * unit, 242f * unit)
            lineTo(176f * unit, 248f * unit)
            lineTo(166f * unit, 215f * unit)
            close()
        }
        drawPath(scarfTail, color = Color(0xFFB69AE8))
        drawPath(scarfTail, color = Color(0xFF7554B5), style = stroke3)

        val scarfWrap = Path().apply {
            moveTo(118f * unit, 196f * unit)
            quadraticTo(160f * unit, 216f * unit, 202f * unit, 196f * unit)
            lineTo(197f * unit, 214f * unit)
            quadraticTo(160f * unit, 231f * unit, 123f * unit, 214f * unit)
            close()
        }
        drawPath(scarfWrap, color = Color(0xFF9C79D6))
        drawPath(scarfWrap, color = Color(0xFF7554B5), style = stroke3)

        val scarfHighlight = Path().apply {
            moveTo(127f * unit, 204f * unit)
            quadraticTo(156f * unit, 215f * unit, 183f * unit, 205f * unit)
        }
        drawPath(scarfHighlight, color = Color(0xFFE8DCFF), style = stroke3)

        drawOval(
            color = Color(0xFFA987DF),
            topLeft = p(169f, 206f),
            size = Size(16f * unit, 13f * unit)
        )
        drawOval(
            color = Color(0xFF7554B5),
            topLeft = p(169f, 206f),
            size = Size(16f * unit, 13f * unit),
            style = stroke3
        )
    }

    if (equipped.contains("book")) {
        drawRoundRect(
            color = Color(0xFF8F6BC8),
            topLeft = p(122f, 228f),
            size = Size(76f * unit, 44f * unit),
            cornerRadius = CornerRadius(6f * unit, 6f * unit)
        )
        drawRoundRect(
            color = Color(0xFF5D408F),
            topLeft = p(122f, 228f),
            size = Size(76f * unit, 44f * unit),
            cornerRadius = CornerRadius(6f * unit, 6f * unit),
            style = stroke3
        )
        drawRoundRect(
            color = Color(0xFFFFFBF4),
            topLeft = p(128f, 232f),
            size = Size(30f * unit, 34f * unit),
            cornerRadius = CornerRadius(3f * unit, 3f * unit)
        )
        drawRoundRect(
            color = Color(0xFFFFFBF4),
            topLeft = p(162f, 232f),
            size = Size(30f * unit, 34f * unit),
            cornerRadius = CornerRadius(3f * unit, 3f * unit)
        )
        drawLine(Color(0xFFBBA3E3), p(133f, 241f), p(152f, 241f), strokeWidth = 2f * unit, cap = StrokeCap.Round)
        drawLine(Color(0xFFBBA3E3), p(133f, 249f), p(150f, 249f), strokeWidth = 2f * unit, cap = StrokeCap.Round)
        drawLine(Color(0xFFBBA3E3), p(168f, 241f), p(186f, 241f), strokeWidth = 2f * unit, cap = StrokeCap.Round)
        drawLine(Color(0xFFBBA3E3), p(168f, 249f), p(184f, 249f), strokeWidth = 2f * unit, cap = StrokeCap.Round)
    }

    if (equipped.contains("glasses")) {
        val frameColor = Color(0xFF5D477E)
        drawCircle(frameColor, radius = 17f * unit, center = p(126f, 157f), style = stroke5)
        drawCircle(frameColor, radius = 17f * unit, center = p(194f, 157f), style = stroke5)
        val bridge = Path().apply {
            moveTo(143f * unit, 156f * unit)
            quadraticTo(160f * unit, 147f * unit, 177f * unit, 156f * unit)
        }
        drawPath(bridge, color = frameColor, style = stroke5)
        drawLine(frameColor, p(109f, 153f), p(99f, 148f), strokeWidth = 5f * unit, cap = StrokeCap.Round)
        drawLine(frameColor, p(211f, 153f), p(221f, 148f), strokeWidth = 5f * unit, cap = StrokeCap.Round)
    }

    if (equipped.contains("garland")) {
        val vine = Path().apply {
            moveTo(116f * unit, 102f * unit)
            quadraticTo(160f * unit, 114f * unit, 204f * unit, 102f * unit)
        }
        drawPath(vine, color = Color(0xFF6B9E78), style = stroke4)
        listOf(
            p(126f, 103f) to Color(0xFFF3B5D0),
            p(148f, 107f) to Color(0xFFE7D2FF),
            p(172f, 107f) to Color(0xFFF3B5D0),
            p(194f, 103f) to Color(0xFFE7D2FF)
        ).forEach { (center, petalColor) ->
            drawCircle(petalColor, radius = 8f * unit, center = center)
            drawCircle(Color(0xFFF4CF78), radius = 3.2f * unit, center = center)
        }
    }

    if (equipped.contains("crown")) {
        val crownOutline = Color(0xFFB88737)
        val crownBody = Path().apply {
            moveTo(126f * unit, 78f * unit)
            lineTo(118f * unit, 53f * unit)
            lineTo(140f * unit, 68f * unit)
            lineTo(160f * unit, 37f * unit)
            lineTo(180f * unit, 68f * unit)
            lineTo(202f * unit, 53f * unit)
            lineTo(194f * unit, 78f * unit)
            close()
        }
        drawPath(crownBody, color = Color(0xFFF4CF78))
        drawPath(crownBody, color = crownOutline, style = stroke4)

        drawRect(
            color = Color(0xFFE9B958),
            topLeft = p(126f, 78f),
            size = Size(68f * unit, 10f * unit)
        )
        drawRect(
            color = crownOutline,
            topLeft = p(126f, 78f),
            size = Size(68f * unit, 10f * unit),
            style = stroke3
        )
        drawCircle(Color(0xFFA88AE0), radius = 5f * unit, center = p(160f, 66f))
    }
    if ("crystal" in equipped) {
        val gem = Path().apply { moveTo(160f*unit, 205f*unit); lineTo(172f*unit, 219f*unit); lineTo(160f*unit, 235f*unit); lineTo(148f*unit, 219f*unit); close() }
        drawPath(gem, Color(0xFF70D9EA)); drawPath(gem, Color(0xFF417EAC), style = stroke3)
    }
    if ("moon" in equipped) {
        drawCircle(Color(0xFFF4CF78), 12f*unit, p(245f, 90f))
        drawCircle(Color(0xFFB9A2E5), 9f*unit, p(250f, 86f))
    }
    if ("halo" in equipped) {
        drawOval(Color(0xFFF4CF78), topLeft = p(125f, 20f), size = Size(70f*unit, 15f*unit), style = stroke3)
    }
    if ("constellation" in equipped) {
        val points = listOf(p(48f, 65f), p(68f, 38f), p(95f, 52f), p(112f, 24f))
        points.zipWithNext().forEach { (a,b) -> drawLine(Color(0xFFB9A2E5), a,b, strokeWidth = 2f*unit) }
        points.forEach { drawCircle(Color(0xFFF4CF78), 4f*unit, it) }
    }
    if ("legend" in equipped) {
        drawCircle(Color(0xFFF4CF78), 15f*unit, p(250f, 235f))
        drawCircle(Color(0xFFB88737), 10f*unit, p(250f, 235f), style = stroke3)
    }

}

// Render the same artwork off-screen for RemoteViews, without a Compose host.
internal fun petWidgetBitmap(pet: com.example.data.model.PetState, showAccessories: Boolean, mood: PetMood = PetMood.HAPPY): android.graphics.Bitmap {
    val bitmap = android.graphics.Bitmap.createBitmap(320, 320, android.graphics.Bitmap.Config.ARGB_8888)
    val species = PetCatalog.speciesFor(pet.speciesId)
    val stage = PetCatalog.stageForXp(pet.xp).index
    val gear = if (showAccessories) pet.equipped else emptyList()
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(
        androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr,
        androidx.compose.ui.graphics.Canvas(bitmap.asImageBitmap()), Size(320f, 320f)
    ) {
        if (stage == 0) drawDragonEgg(1f, Color(species.color))
        else if (species.id == "lavender") drawDragonLayers(1f, stage, gear,mood)
        else drawMythicalPet(1f, stage, gear, species.id, Color(species.color),mood)
        drawGiftGear(1f, gear)
        if(stage==0) drawMood(1f, mood)
    }
    return bitmap
}

private fun DrawScope.drawGiftGear(u: Float, gear: List<String>) {
    if ("friendship_star" in gear) {
        val star = Path().apply { for (i in 0 until 10) { val a = i * Math.PI / 5 - Math.PI / 2; val radius = if (i % 2 == 0) 18 else 8; val x = (260 + kotlin.math.cos(a)*radius).toFloat()*u; val y = (78 + kotlin.math.sin(a)*radius).toFloat()*u; if(i==0) moveTo(x,y) else lineTo(x,y) }; close() }
        drawPath(star, Color(0xFFFFD76A))
    }
    if ("constellation_ribbon" in gear) {
        val ribbon = Path().apply { moveTo(65*u,100*u); lineTo(30*u,80*u); lineTo(35*u,120*u); lineTo(65*u,105*u); lineTo(95*u,120*u); lineTo(100*u,80*u); close() }
        drawPath(ribbon, Color(0xFF9678DA)); drawCircle(Color(0xFFF8E4FF),6*u,Offset(65*u,102*u))
    }
    if ("unity_pendant" in gear) {
        drawCircle(Color(0xFFE5C8FF), 15*u, Offset(160*u,245*u)); drawCircle(Color(0xFF8055B7),10*u,Offset(160*u,245*u))
    }
}

private fun DrawScope.drawMood(u: Float, mood: PetMood) {
    val center = Offset(270*u,46*u)
    val ink = when(mood) { PetMood.ANGRY -> Color(0xFFB64055); PetMood.HAPPY,PetMood.LOVED -> Color(0xFFD85689); else -> Color(0xFF5385B5) }
    drawCircle(Color(0xFFF8F2FF), 31*u, center)
    drawCircle(ink, 31*u, center, style=Stroke(2*u))
    fun line(x:Float,y:Float,a:Float,b:Float)=drawLine(ink,Offset(x*u,y*u),Offset(a*u,b*u),4*u,StrokeCap.Round)
    when(mood) {
        PetMood.HAPPY, PetMood.LOVED -> {
            val heart=Path().apply { moveTo(270*u,62*u); cubicTo(230*u,35*u,261*u,21*u,270*u,39*u); cubicTo(285*u,20*u,306*u,37*u,270*u,62*u); close() }; drawPath(heart,ink)
        }
        PetMood.SLEEPING -> { line(258f,34f,281f,34f); line(281f,34f,258f,56f); line(258f,56f,281f,56f) }
        PetMood.ANGRY -> { line(257f,34f,265f,40f);line(283f,34f,275f,40f);line(260f,56f,280f,56f) }
        PetMood.SURPRISED -> { line(270f,29f,270f,47f); drawCircle(ink,3*u,Offset(270*u,57*u)) }
        PetMood.CRYING -> { for(x in listOf(258f,282f)) { val tear=Path().apply { moveTo(x*u,30*u); quadraticBezierTo((x-17)*u,60*u,x*u,64*u); quadraticBezierTo((x+17)*u,60*u,x*u,30*u); close() }; drawPath(tear,ink) } }
        else -> { drawCircle(ink,3*u,Offset(258*u,39*u)); drawCircle(ink,3*u,Offset(282*u,39*u)); drawArc(ink,200f,140f,false,Offset(258*u,49*u),Size(24*u,14*u),style=Stroke(3*u)) }
    }
}
