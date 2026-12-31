package io.github.alessiosiriano.scontrini.ui.receipt

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CategoryOfStoreTest {
    private val saved = mapOf("pachino" to 1L)

    @Test
    fun `a store renamed keeps its category, another store does not take it`() {
        assertEquals(1, categoryOfStore("PACHINO ", "Pachino", saved))
        assertEquals(1, categoryOfStore("Frutteria Pachino", "Pachino", saved))
        assertNull(categoryOfStore("Conad", "Pachino", saved))
        assertNull(categoryOfStore("", "Pachino", saved))
        assertNull(categoryOfStore("Conad", null, saved))
    }
}
