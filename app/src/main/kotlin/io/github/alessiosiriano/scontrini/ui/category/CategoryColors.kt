package io.github.alessiosiriano.scontrini.ui.category

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The shades a category's colour is shown in. The user may pick any colour, also one that would be unreadable as text:
 * each shade keeps the hue and is made darker or lighter just enough. Colours are 0xRRGGBB.
 */
data class CategoryColors(
    /** Behind the emoji. */
    val tile: Int,
    /** The category's name, readable on the screen, on cards and on [tile]. */
    val text: Int,
    /** Bars in the charts. */
    val bar: Int,
)

fun categoryColors(
    color: Int,
    dark: Boolean,
): CategoryColors {
    val surface = if (dark) DARK_CARD else LIGHT_CARD
    val tile = blend(color, surface, if (dark) DARK_TILE_SHARE else LIGHT_TILE_SHARE)
    val towards = if (dark) WHITE else BLACK
    return CategoryColors(
        tile = tile,
        text = readable(color, towards, listOf(surface, tile), TEXT_CONTRAST),
        bar = readable(color, towards, listOf(surface), BAR_CONTRAST),
    )
}

/** [color] moved [towards] black or white until its contrast with every background is at least [contrast]. */
private fun readable(
    color: Int,
    towards: Int,
    backgrounds: List<Int>,
    contrast: Double,
): Int =
    (0..STEPS)
        .map { step -> blend(towards, color, step.toDouble() / STEPS) }
        .firstOrNull { shade -> backgrounds.all { contrastRatio(shade, it) >= contrast } }
        ?: towards

/** [share] of [top] over [bottom]. */
private fun blend(
    top: Int,
    bottom: Int,
    share: Double,
): Int =
    CHANNELS.fold(0) { mixed, shift ->
        val value = channel(top, shift) * share + channel(bottom, shift) * (1 - share)
        mixed or (value.roundToInt() shl shift)
    }

/** Contrast between two colours, from 1 to 21, as the accessibility guidelines (WCAG) define it. */
internal fun contrastRatio(
    first: Int,
    second: Int,
): Double {
    val lighter = maxOf(luminance(first), luminance(second))
    val darker = minOf(luminance(first), luminance(second))
    return (lighter + CONTRAST_OFFSET) / (darker + CONTRAST_OFFSET)
}

private fun luminance(color: Int): Double =
    CHANNELS.zip(CHANNEL_WEIGHTS).sumOf { (shift, weight) ->
        val value = channel(color, shift) / MAX_CHANNEL
        weight *
            if (value <= LINEAR_LIMIT) value / LINEAR_DIVISOR else ((value + GAMMA_OFFSET) / GAMMA_SCALE).pow(GAMMA)
    }

private fun channel(
    color: Int,
    shift: Int,
): Int = (color shr shift) and CHANNEL_MASK

private const val WHITE = 0xFFFFFF
private const val BLACK = 0x000000

/** The colours of cards in the two themes (surfaceContainer): the hardest background of each to read on. */
private const val LIGHT_CARD = 0xF5F5F6
private const val DARK_CARD = 0x1D1D20
private const val LIGHT_TILE_SHARE = 0.14
private const val DARK_TILE_SHARE = 0.28
private const val TEXT_CONTRAST = 4.5
private const val BAR_CONTRAST = 3.0
private const val STEPS = 50

private const val CHANNEL_MASK = 0xFF
private const val MAX_CHANNEL = 255.0
private val CHANNELS = listOf(16, 8, 0)

/** Constants of the sRGB relative luminance. */
private val CHANNEL_WEIGHTS = listOf(0.2126, 0.7152, 0.0722)
private const val LINEAR_LIMIT = 0.04045
private const val LINEAR_DIVISOR = 12.92
private const val GAMMA_OFFSET = 0.055
private const val GAMMA_SCALE = 1.055
private const val GAMMA = 2.4
private const val CONTRAST_OFFSET = 0.05
