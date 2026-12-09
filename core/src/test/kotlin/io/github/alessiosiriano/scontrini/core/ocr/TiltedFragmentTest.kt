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

    /** A fragment along a printed row that slopes by [slope] (pixels down per pixel right) from x = 290. */
    private fun sloping(
        text: String,
        rowTop: Double,
        left: Double,
        width: Double,
        slope: Double,
    ): TiltedFragment {
        val height = 22.0

        fun at(x: Double) = rowTop + (x - 290.0) * slope
        return TiltedFragment(
            text,
            listOf(
                Point(left, at(left)),
                Point(left + width, at(left + width)),
                Point(left + width, at(left + width) + height),
                Point(left, at(left) + height),
            ),
        )
    }

    /** Rows 31 pixels apart, as on a receipt photographed from a phone, each with name, VAT and price fragments. */
    private fun curved(slopeOfRow: (Int) -> Double): List<TiltedFragment> =
        listOf(
            "BISCOTTI FROLLINI" to "2,99",
            "SCONTO PROMO" to "-1,00",
            "GUANTI CUCINA" to "1,49",
            "CIOCCOLATO FONDENTE" to "2,99",
            "CIOCCOLATO FONDENTE" to "2,99",
            "2 PEZZI" to "-0,98",
        ).flatMapIndexed { row, (name, price) ->
            val top = 800.0 + row * 31.0
            val slope = slopeOfRow(row)
            listOf(
                sloping(name, top, left = 290.0, width = 290.0, slope),
                sloping("10,00%", top, left = 630.0, width = 70.0, slope),
                sloping(price, top, left = 820.0, width = 60.0, slope),
            )
        }

    private val curvedRows =
        listOf(
            "BISCOTTI FROLLINI 10,00% 2,99",
            "SCONTO PROMO 10,00% -1,00",
            "GUANTI CUCINA 10,00% 1,49",
            "CIOCCOLATO FONDENTE 10,00% 2,99",
            "CIOCCOLATO FONDENTE 10,00% 2,99",
            "2 PEZZI 10,00% -0,98",
        )

    @Test
    fun `on a curved receipt each price stays on the row of its name`() {
        // The price at the right edge sits more than a row lower than the start of its name.
        val lines = ReceiptLineAssembler.assemble(TiltedFragment.upright(curved { 0.086 }))

        assertEquals(curvedRows, lines)
    }

    @Test
    fun `a receipt folded halfway follows the slope of each part`() {
        val lines = ReceiptLineAssembler.assemble(TiltedFragment.upright(curved { row -> if (row < 3) 0.0 else 0.09 }))

        assertEquals(curvedRows, lines)
    }

    @Test
    fun `a receipt folded the other way follows the slope of each part`() {
        val sloped = ReceiptLineAssembler.assemble(TiltedFragment.upright(curved { row -> if (row < 3) 0.09 else 0.0 }))
        val rising =
            ReceiptLineAssembler.assemble(
                TiltedFragment.upright(
                    curved { row ->
                        if (row <
                            3
                        ) {
                            0.0
                        } else {
                            -0.09
                        }
                    },
                ),
            )

        assertEquals(curvedRows, sloped)
        assertEquals(curvedRows, rising)
    }

    @Test
    fun `the last prices keep the slope of the receipt even far from any name`() {
        val steep = ReceiptLineAssembler.assemble(TiltedFragment.upright(curved { 0.15 }))

        assertEquals(curvedRows, steep)
    }

    @Test
    fun `a speck far to the left does not move the rows apart`() {
        val speck =
            TiltedFragment(
                ".",
                listOf(Point(-500.0, 850.0), Point(-480.0, 850.0), Point(-480.0, 870.0), Point(-500.0, 870.0)),
            )
        val lines = ReceiptLineAssembler.assemble(TiltedFragment.upright(curved { row -> 0.03 + row * 0.012 } + speck))

        assertEquals(curvedRows, lines.map { it.removePrefix(". ") })
    }

    @Test
    fun `text running across the receipt does not glue rows together`() {
        // The edge of another receipt, printed sideways and standing next to these rows.
        val edge =
            TiltedFragment(
                "CARTA TERMICA LOTTO 12",
                listOf(Point(80.0, 1000.0), Point(80.0, 700.0), Point(102.0, 700.0), Point(102.0, 1000.0)),
            )

        val lines = ReceiptLineAssembler.assemble(TiltedFragment.upright(curved { 0.086 } + edge))

        assertEquals(curvedRows, lines)
    }

    private companion object {
        const val SIZE = 1000.0
    }
}
