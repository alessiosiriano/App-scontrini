package io.github.alessiosiriano.scontrini.core.ocr

import io.github.alessiosiriano.scontrini.core.ocr.TiltedFragment.Point
import kotlin.test.Test
import kotlin.test.assertEquals

class TiltedFragmentTest {
    /** A fragment printed upright at ([left], [top]), then photographed turned by [quarterTurns] clockwise. */
    private fun fragment(
        text: String,
        left: Double,
        top: Double,
        quarterTurns: Int,
        width: Double = 100.0,
    ): TiltedFragment {
        val height = 20.0
        val corners =
            listOf(
                Point(left, top),
                Point(left + width, top),
                Point(left + width, top + height),
                Point(left, top + height),
            )
        return TiltedFragment(text, corners.map { it.turned(quarterTurns) })
    }

    /** Clockwise by quarter turns in a picture 1000 pixels wide and high. */
    private fun Point.turned(quarterTurns: Int): Point =
        (0 until quarterTurns).fold(this) { point, _ -> Point(SIZE - point.y, point.x) }

    private fun receipt(quarterTurns: Int) =
        listOf(
            fragment("LATTE PS 1L", left = 10.0, top = 100.0, quarterTurns),
            fragment("PANE COMUNE", left = 10.0, top = 130.0, quarterTurns),
            fragment("TONNO", left = 10.0, top = 160.0, quarterTurns),
            fragment("1,29", left = 400.0, top = 101.0, quarterTurns, width = 40.0),
            fragment("2,10", left = 400.0, top = 131.0, quarterTurns, width = 40.0),
            fragment("3,99", left = 400.0, top = 161.0, quarterTurns, width = 40.0),
        )

    private val expected = listOf("LATTE PS 1L 1,29", "PANE COMUNE 2,10", "TONNO 3,99")

    @Test
    fun `an upright photo is read as before`() {
        assertEquals(expected, ReceiptLineAssembler.assemble(TiltedFragment.upright(receipt(quarterTurns = 0))))
    }

    @Test
    fun `a photo taken sideways is turned upright before rebuilding the rows`() {
        assertEquals(expected, ReceiptLineAssembler.assemble(TiltedFragment.upright(receipt(quarterTurns = 1))))
        assertEquals(expected, ReceiptLineAssembler.assemble(TiltedFragment.upright(receipt(quarterTurns = 3))))
    }

    @Test
    fun `a photo upside down is read the right way round`() {
        assertEquals(expected, ReceiptLineAssembler.assemble(TiltedFragment.upright(receipt(quarterTurns = 2))))
    }

    @Test
    fun `a few sideways lines do not turn an upright receipt`() {
        val margin = listOf(fragment("NOTA", 10.0, 600.0, quarterTurns = 1), fragment("A MANO", 10.0, 700.0, 1))

        val latte = TiltedFragment.upright(receipt(quarterTurns = 0) + margin).first()

        // Not turned at all: the box keeps its printed size.
        assertEquals(100 to 20, (latte.right - latte.left) to (latte.bottom - latte.top))
    }

    private companion object {
        const val SIZE = 1000.0
    }
}
