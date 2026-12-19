package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.PetitFormalScriptFontFamily

@Composable
fun BrandHeader(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val logoColor = MaterialTheme.colorScheme.primary
    val scriptColor = MaterialTheme.colorScheme.primary
    val subtitleColor = MaterialTheme.colorScheme.onSurface
    val glowTop = MaterialTheme.colorScheme.primaryContainer

    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    colors = listOf(glowTop.copy(alpha = 0.72f), Color.Transparent)
                )
            )
            .padding(top = 10.dp, bottom = 12.dp)
    ) {
        LavenderSprigArt(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 8.dp, y = 10.dp)
                .size(width = 86.dp, height = 165.dp),
            alpha = if (isDarkTheme) 0.55f else 0.85f
        )

        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(end = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("theme_toggle_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = if (isDarkTheme) "Включить светлую тему" else "Включить тёмную тему",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Настройки и данные",
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 28.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            OpenBookEmblem(
                strokeColor = logoColor,
                modifier = Modifier.size(width = 80.dp, height = 48.dp)
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.app_name),
                fontFamily = PetitFormalScriptFontFamily,
                fontSize = 50.sp,
                lineHeight = 56.sp,
                letterSpacing = (-1.5).sp,
                color = scriptColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.brand_subtitle),
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp
                ),
                color = subtitleColor
            )
        }
    }
}

@Composable
private fun OpenBookEmblem(
    strokeColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val sx = size.width / 100f
        val sy = size.height / 58f
        val stroke = Stroke(
            width = 3.2f * minOf(sx, sy),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        val leftPage = Path().apply {
            moveTo(8f * sx, 9f * sy)
            cubicTo(24f * sx, 4f * sy, 38f * sx, 7f * sy, 50f * sx, 17f * sy)
            lineTo(50f * sx, 51f * sy)
            cubicTo(36f * sx, 41f * sy, 22f * sx, 39f * sy, 8f * sx, 44f * sy)
            close()
        }
        val rightPage = Path().apply {
            moveTo(92f * sx, 9f * sy)
            cubicTo(76f * sx, 4f * sy, 62f * sx, 7f * sy, 50f * sx, 17f * sy)
            lineTo(50f * sx, 51f * sy)
            cubicTo(64f * sx, 41f * sy, 78f * sx, 39f * sy, 92f * sx, 44f * sy)
            close()
        }

        drawPath(leftPage, color = strokeColor, style = stroke)
        drawPath(rightPage, color = strokeColor, style = stroke)
        drawLine(
            color = strokeColor,
            start = Offset(50f * sx, 17f * sy),
            end = Offset(50f * sx, 51f * sy),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

@Composable
private fun LavenderSprigArt(
    modifier: Modifier = Modifier,
    alpha: Float = 0.85f
) {
    val stemColor = MaterialTheme.colorScheme.secondary
    val petalColor = MaterialTheme.colorScheme.primary
    val budColor = MaterialTheme.colorScheme.tertiary
    Canvas(modifier = modifier) {
        val sx = size.width / 90f
        val sy = size.height / 190f

        val stem = Path().apply {
            moveTo(15f * sx, 180f * sy)
            cubicTo(42f * sx, 135f * sy, 34f * sx, 90f * sy, 70f * sx, 12f * sy)
        }
        drawPath(
            path = stem,
            color = stemColor.copy(alpha = alpha),
            style = Stroke(width = 2.4f * sx, cap = StrokeCap.Round)
        )

        data class Petal(val cx: Float, val cy: Float, val rx: Float, val ry: Float, val angle: Float)
        val petals = listOf(
            Petal(48f, 44f, 7f, 18f, 42f),
            Petal(66f, 29f, 7f, 17f, -35f),
            Petal(35f, 77f, 7f, 18f, 48f),
            Petal(61f, 66f, 7f, 18f, -38f),
            Petal(24f, 112f, 7f, 17f, 52f),
            Petal(51f, 102f, 7f, 18f, -38f),
            Petal(15f, 146f, 7f, 16f, 54f)
        )
        petals.forEach { p ->
            rotate(degrees = p.angle, pivot = Offset(p.cx * sx, p.cy * sy)) {
                drawOval(
                    color = petalColor.copy(alpha = alpha),
                    topLeft = Offset((p.cx - p.rx) * sx, (p.cy - p.ry) * sy),
                    size = Size(p.rx * 2f * sx, p.ry * 2f * sy)
                )
            }
        }

        drawCircle(budColor.copy(alpha = alpha), radius = 5f * sx, center = Offset(70f * sx, 12f * sy))
        drawCircle(budColor.copy(alpha = alpha), radius = 4f * sx, center = Offset(77f * sx, 24f * sy))
        drawCircle(budColor.copy(alpha = alpha), radius = 4f * sx, center = Offset(62f * sx, 18f * sy))
    }
}
