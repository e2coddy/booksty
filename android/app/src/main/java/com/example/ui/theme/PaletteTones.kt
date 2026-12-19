package com.example.ui.theme

import kotlin.math.roundToInt

/** Single source of tonal colors for all eleven palettes, independent of Compose. */
internal class PaletteTones(private val seed: Long, private val dark: Boolean) {
    private fun mix(color: Long, target: Long, amount: Double): Long {
        var result = 0xFF000000L
        for (shift in listOf(16, 8, 0)) {
            val a = (color shr shift and 255).toDouble()
            val b = (target shr shift and 255).toDouble()
            result = result or ((a + (b - a) * amount).roundToInt().coerceIn(0, 255).toLong() shl shift)
        }
        return result
    }
    private val black = 0xFF000000L
    private val white = 0xFFFFFFFFL
    private fun tint(amount: Double) = mix(seed, if (dark) black else white, amount)
    private fun shade(amount: Double) = mix(seed, black, amount)
    val primary = if (dark) mix(seed, white, .12) else shade(.56)
    val onPrimary = if (dark) shade(.90) else white
    val primaryContainer = tint(if (dark) .63 else .48)
    val onPrimaryContainer = if (dark) mix(seed, white, .80) else shade(.78)
    val secondary = if (dark) mix(seed, white, .20) else shade(.60)
    val secondaryContainer = tint(if (dark) .73 else .72)
    val onSecondaryContainer = if (dark) mix(seed, white, .87) else shade(.83)
    val tertiary = if (dark) mix(seed, white, .27) else shade(.53)
    val tertiaryContainer = tint(if (dark) .68 else .65)
    val background = tint(if (dark) .90 else .94)
    val surface = tint(if (dark) .86 else .96)
    val onSurface = if (dark) mix(seed, white, .88) else shade(.85)
    val surfaceVariant = tint(if (dark) .72 else .78)
    val onSurfaceVariant = if (dark) mix(seed, white, .52) else shade(.65)
    val outline = if (dark) mix(seed, black, .29) else shade(.42)
    val outlineVariant = tint(if (dark) .63 else .50)
    val surfaceDim = tint(if (dark) .92 else .74)
    val surfaceBright = tint(if (dark) .64 else .97)
    val surfaceContainerLowest = tint(if (dark) .95 else 1.0)
    val surfaceContainerLow = tint(if (dark) .83 else .91)
    val surfaceContainer = tint(if (dark) .79 else .86)
    val surfaceContainerHigh = tint(if (dark) .75 else .81)
    val surfaceContainerHighest = tint(if (dark) .70 else .75)
    val inverseSurface = if (dark) mix(seed, white, .85) else shade(.82)
    val inverseOnSurface = if (dark) shade(.85) else mix(seed, white, .90)
    val inversePrimary = if (dark) shade(.56) else mix(seed, white, .18)
}
