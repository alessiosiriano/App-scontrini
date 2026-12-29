package io.github.alessiosiriano.scontrini.core.receipt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PieceMergerTest {
    @Test
    fun `one piece is kept as it is`() {
        assertEquals(listOf("LIDL", "PANE 1,20"), PieceMerger.merge(listOf(listOf("LIDL", "", "PANE 1,20"))))
    }

    @Test
    fun `rows repeated where two pieces meet are kept once`() {
        val upper = listOf("LIDL", "PANE 1,20", "LATTE 1,29", "MELE 2,10")
        val lower = listOf("LATTE 1,29", "MELE 2,10", "TOTALE 4,59")
        assertEquals(listOf("LIDL", "PANE 1,20", "LATTE 1,29", "MELE 2,10", "TOTALE 4,59"), merge(upper, lower))
    }

    @Test
    fun `small reading differences still count as the same row`() {
        val upper = listOf("LIDL", "PASSATA POMODORO 0,89", "YOGURT GRECO 1,49")
        val lower = listOf("PASSATA P0MODORO 0,89", "yogurt  greco 1,49", "TOTALE 2,38")
        assertEquals(listOf("LIDL", "PASSATA POMODORO 0,89", "YOGURT GRECO 1,49", "TOTALE 2,38"), merge(upper, lower))
    }

    @Test
    fun `a row cut at the edge of a photo is left out`() {
        val upper = listOf("LIDL", "PANE 1,20", "LATTE 1,29", "MELE 2,10", "BANAN")
        val lower = listOf("ATTE 1,29", "MELE 2,10", "BANANE 1,50", "TOTALE 6,09")
        // Two rows match once the half rows are left out: "LATTE" in the upper piece, "BANAN" cut at its bottom.
        assertEquals(
            listOf("LIDL", "PANE 1,20", "LATTE 1,29", "MELE 2,10", "BANANE 1,50", "TOTALE 6,09"),
            merge(upper, lower),
        )
    }

    @Test
    fun `several spoiled rows at both edges are left out when the total confirms it`() {
        // The paper bent at the bottom of the first photo and the top of the second: rows glued, cut or moved.
        val upper =
            listOf(
                "LIDL",
                "PANE 4,00% 1,20",
                "LATTE 4,00% 1,29",
                "MELE 4,00% 2,10",
                "PERE 4,00% 1,80 1,50",
                "UVA 4,00%",
                "0,99",
            )
        val lower =
            listOf(
                "ATTE 1,29 MEL",
                "4,00% 2,10",
                "PANE 4,00% 1,20",
                "LATTE 4,00% 1,29",
                "MELE 4,00% 2,10",
                "PERE 4,00% 1,80",
                "UVA 4,00% 1,50",
                "TOTALE 7,89",
            )
        assertEquals(
            listOf(
                "LIDL",
                "PANE 4,00% 1,20",
                "LATTE 4,00% 1,29",
                "MELE 4,00% 2,10",
                "PERE 4,00% 1,80",
                "UVA 4,00% 1,50",
                "TOTALE 7,89",
            ),
            merge(upper, lower),
        )
    }

    @Test
    fun `pieces without common rows are put one after the other`() {
        val upper = listOf("LIDL", "PANE 1,20")
        val lower = listOf("MELE 2,10", "TOTALE 3,30")
        assertEquals(listOf("LIDL", "PANE 1,20", "MELE 2,10", "TOTALE 3,30"), merge(upper, lower))
    }

    @Test
    fun `a single common row next to a cut row is not taken for an overlap`() {
        val upper = listOf("LIDL", "PANE 1,20", "SUBTOTALE 1,20", "xx")
        val lower = listOf("SUBTOTALE 1,20", "MELE 2,10")
        assertEquals(upper + lower, merge(upper, lower))
    }

    @Test
    fun `three pieces are joined in order and empty ones are skipped`() {
        val pieces =
            listOf(
                listOf("COOP", "PANE 1,20"),
                emptyList(),
                listOf("PANE 1,20", "LATTE 1,29"),
                listOf("LATTE 1,29", "TOTALE 2,49"),
            )
        assertEquals(listOf("COOP", "PANE 1,20", "LATTE 1,29", "TOTALE 2,49"), PieceMerger.merge(pieces))
    }

    @Test
    fun `prices find the seam when the bottom of a photo moved them to the wrong names`() {
        val upper = listOf("COOP", "PANE 1,20", "LATTE 1,29", "UOVA", "MELE 2,99", "PERE 2,10")
        val lower = listOf("ATTE 1,29", "UOVA 2,99", "MELE 2,10", "PERE 1,50", "TOTALE 9,08")
        // The rows from "LATTE" down are taken from the lower photo, where each name has its price.
        assertEquals(
            listOf("COOP", "PANE 1,20", "ATTE 1,29", "UOVA 2,99", "MELE 2,10", "PERE 1,50", "TOTALE 9,08"),
            merge(upper, lower),
        )
    }

    @Test
    fun `the total decides when a row seen in both photos was bought twice`() {
        // Two passate bought, the photos do not overlap: joining on the common row would lose one.
        val upper = listOf("COOP", "PANE 1,20", "PASSATA 0,85")
        val lower = listOf("PASSATA 0,85", "TOTALE 2,90")
        assertEquals(upper + lower, merge(upper, lower))
    }

    @Test
    fun `without a total equal prices alone do not join two photos`() {
        val upper = listOf("COOP", "PANE 1,20", "LATTE 0,85", "UOVA 0,85")
        val lower = listOf("BURRO 0,85", "MIELE 0,85")
        assertEquals(upper + lower, merge(upper, lower))
    }

    @Test
    fun `a name above a price alone is kept once`() {
        val upper = listOf("COOP", "PANE", "1,20", "LATTE", "0,85")
        val lower = listOf("PANF", "1,20", "LATTF", "0,85", "TOTALE 2,05")
        assertEquals(listOf("COOP", "PANF", "1,20", "LATTF", "0,85", "TOTALE 2,05"), merge(upper, lower))
    }

    @Test
    fun `the overlap is taken from the upper photo when the top of the lower one is garbled`() {
        val upper = listOf("COOP", "PANE 1,20", "LATTE 1,29", "UOVA 2,99", "MELE 2,10.")
        val lower = listOf("PANE LATTE 1,29", "2,99", "UOVA MELE 2,10 RD", "PERE 1,50", "TOTALE 9,08")
        assertEquals(
            listOf("COOP", "PANE 1,20", "LATTE 1,29", "UOVA 2,99", "MELE 2,10.", "PERE 1,50", "TOTALE 9,08"),
            merge(upper, lower),
        )
    }

    private fun merge(
        upper: List<String>,
        lower: List<String>,
    ) = PieceMerger.merge(listOf(upper, lower))

    @Test
    fun `many equal prices join two photos also without a total`() {
        val rows = listOf("A 1,10", "B 2,20", "C 3,30", "D 4,40", "E 5,50", "F 6,60")
        val lower = listOf("aa 1,10", "bb 2,20", "cc 3,30", "dd 4,40", "ee 5,50", "ff 6,60", "G 7,70")
        val joined = PieceMerger.join(listOf(listOf("LIDL", "PANE 0,90") + rows, lower))
        assertEquals(listOf("LIDL", "PANE 0,90") + lower, joined.lines)
        assertNull(joined.withoutRepeats)
    }

    @Test
    fun `a few equal prices without a total leave the choice to the user`() {
        val upper = listOf("LIDL", "PANE 0,90", "LATTE 1,29", "MELE 2,10")
        val lower = listOf("LAIIF 1,29", "NEIF 2,10", "UVA 3,00")
        val joined = PieceMerger.join(listOf(upper, lower))
        assertEquals(upper + lower, joined.lines)
        assertEquals(listOf("LIDL", "PANE 0,90", "LAIIF 1,29", "NEIF 2,10", "UVA 3,00"), joined.withoutRepeats)
    }

    @Test
    fun `no doubt when the total is there or nothing is in common`() {
        val upper = listOf("LIDL", "PANE 0,90", "LATTE 1,29", "MELE 2,10")
        assertNull(PieceMerger.join(listOf(upper, listOf("LAIIF 1,29", "NEIF 2,10", "TOTALE 4,29"))).withoutRepeats)
        assertNull(PieceMerger.join(listOf(upper, listOf("UVA 3,00", "PERE 1,80"))).withoutRepeats)
    }

    @Test
    fun `rows repeated more than twenty times over are found`() {
        val common = (10..45).map { "PRODOTTO NUMERO $it" }
        assertEquals(listOf("LIDL") + common + "FINE", merge(listOf("LIDL") + common, common + "FINE"))
    }
}
