package io.github.alessiosiriano.scontrini.core.ocr

import io.github.alessiosiriano.scontrini.core.ocr.TiltedFragment.Point
import kotlin.test.Test
import kotlin.test.assertEquals

class ReadingDetailsTest {
    @Test
    fun `what is written is read back`() {
        val fragments =
            listOf(
                TiltedFragment(
                    "LATTE PS 1L",
                    listOf(Point(10.0, 100.0), Point(110.0, 102.0), Point(110.0, 122.0), Point(10.0, 120.0)),
                ),
                TiltedFragment(
                    "1,29",
                    listOf(Point(400.0, 101.0), Point(440.0, 101.0), Point(440.0, 121.0), Point(400.0, 121.0)),
                ),
            )

        assertEquals(fragments, ReadingDetails.read(ReadingDetails.write(fragments)))
    }

    @Test
    fun `tabs and line breaks in the text do not break the file`() {
        val corners = listOf(Point(0.0, 0.0), Point(10.0, 0.0), Point(10.0, 5.0), Point(0.0, 5.0))

        val read = ReadingDetails.read(ReadingDetails.write(listOf(TiltedFragment("A\tB\nC", corners))))

        assertEquals(listOf("A B C"), read.map { it.text })
    }

    @Test
    fun `damaged lines are skipped`() {
        assertEquals(emptyList(), ReadingDetails.read("1 2 3\tTESTO\nnon valido\n"))
    }
}
