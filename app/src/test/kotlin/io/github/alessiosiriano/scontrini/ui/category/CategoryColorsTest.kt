package io.github.alessiosiriano.scontrini.ui.category

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CategoryColorsTest {
    private val lightBackgrounds = listOf(0xFFFFFF, 0xF5F5F6)
    private val darkBackgrounds = listOf(0x111113, 0x1D1D20)

    /** Every 51st level of red, green and blue: 216 colours over the whole range, white and black included. */
    private val anyColor =
        (0..5).flatMap { red ->
            (0..5).flatMap { green ->
                (0..5).map { blue ->
                    (red * 51 shl 16) or (green * 51 shl 8) or
                        blue * 51
                }
            }
        }

    @Test
    fun `contrast follows the accessibility guidelines`() {
        assertEquals(21.0, contrastRatio(0x000000, 0xFFFFFF), 0.01)
        assertEquals(1.0, contrastRatio(0x123456, 0x123456), 0.01)
        // A known value: #767676 is the lightest grey readable on white.
        assertEquals(4.54, contrastRatio(0x767676, 0xFFFFFF), 0.01)
    }

    @Test
    fun `any colour gives a name that can be read and a bar that can be seen`() {
        val all = anyColor + CategoryStyle.PALETTE + DefaultCategory.entries.map { CategoryStyle.of(it).color }
        for (dark in listOf(false, true)) {
            val backgrounds = if (dark) darkBackgrounds else lightBackgrounds
            for (color in all) {
                val shades = categoryColors(color, dark)
                val what = "colour ${color.toString(16)}, dark $dark"
                (backgrounds + shades.tile).forEach { assertTrue(contrastRatio(shades.text, it) >= 4.5, what) }
                backgrounds.forEach { assertTrue(contrastRatio(shades.bar, it) >= 3.0, what) }
            }
        }
    }

    @Test
    fun `a colour that is already readable is not changed`() {
        assertEquals(0x8E2B5A, categoryColors(0x8E2B5A, dark = false).text)
        assertEquals(0x8E2B5A, categoryColors(0x8E2B5A, dark = false).bar)
    }
}
