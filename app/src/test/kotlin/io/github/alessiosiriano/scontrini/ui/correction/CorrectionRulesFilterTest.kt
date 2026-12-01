package io.github.alessiosiriano.scontrini.ui.correction

import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CorrectionRule
import kotlin.test.Test
import kotlin.test.assertEquals

class CorrectionRulesFilterTest {
    private val dairy = Category(1, "Latticini e uova", 0)
    private val milk = CorrectionRule("LATTE PS", listOf("Lidl"), "Latte parzialmente scremato", dairy, 1)
    private val coffee = CorrectionRule("CAFFE QUALITA ROSSA", listOf("Coop", null), "Caffè Qualità Rossa", null, 2)
    private val rules = listOf(milk, coffee)

    @Test
    fun `a blank search keeps every rule`() {
        assertEquals(rules, rules.matching("  "))
    }

    @Test
    fun `search looks in printed text, name, category and store, ignoring case and accents`() {
        assertEquals(listOf(milk), rules.matching("latte ps"))
        assertEquals(listOf(coffee), rules.matching("caffe"))
        assertEquals(listOf(milk), rules.matching("LATTICINI"))
        assertEquals(listOf(coffee), rules.matching("coop"))
        assertEquals(emptyList(), rules.matching("pane"))
    }
}
