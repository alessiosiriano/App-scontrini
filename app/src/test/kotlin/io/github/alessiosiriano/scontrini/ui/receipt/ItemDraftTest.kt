package io.github.alessiosiriano.scontrini.ui.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.Quantity
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.receipt.CategorySource
import io.github.alessiosiriano.scontrini.domain.receipt.LearnedCorrection
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ItemDraftTest {
    private val dairy = Category(5, "Latticini e uova", 4)
    private val other = Category(15, "Altro", 14)
    private val line =
        ReceiptLine(ParsedItem("MOZZ FDL", EuroAmount(99)), "MOZZ FDL", dairy, CategorySource.SUGGESTED)

    private fun draft(
        name: String = "MOZZ FDL",
        price: EuroAmount? = EuroAmount(99),
        categoryId: Long? = dairy.id,
        pieces: Int? = null,
    ) = ItemDraft(name, price, EuroAmount.ZERO, pieces, categoryId)

    @Test
    fun `changing only the price learns nothing and keeps following the dictionary`() {
        val (edit, learn) = checkNotNull(draft(price = EuroAmount(105)).correctionOf(line))

        assertEquals(EuroAmount(105), edit.item.price)
        assertEquals("MOZZ FDL", edit.item.description)
        assertNull(edit.name)
        assertNull(edit.categoryId)
        assertNull(learn)
    }

    @Test
    fun `a new name and category belong to the line and are learned`() {
        val (edit, learn) = checkNotNull(draft(name = " Mozzarella ", categoryId = other.id).correctionOf(line))

        assertEquals("Mozzarella", edit.name)
        assertEquals(other.id, edit.categoryId)
        assertEquals(LearnedCorrection("Mozzarella", other.id), learn)
    }

    @Test
    fun `a category the user chose before stays when other fields change`() {
        val own = line.copy(category = other, categorySource = CategorySource.OWN)

        val (edit, learn) = checkNotNull(draft(categoryId = other.id, price = EuroAmount(50)).correctionOf(own))

        assertEquals(other.id, edit.categoryId)
        assertNull(learn)
    }

    @Test
    fun `a new item is named by what the user typed`() {
        val (edit, learn) = checkNotNull(draft(name = "Pane", categoryId = null, pieces = 2).correctionOf(null))

        assertEquals("Pane", edit.item.description)
        assertNull(edit.name)
        assertEquals(Quantity.Pieces(2, EuroAmount(49)), edit.item.quantity)
        assertNull(learn)
        assertNull(draft(name = "  ").correctionOf(null))
    }

    @Test
    fun `a suggested name left alone is not learned`() {
        val suggested = line.copy(name = "Mozzarella fior di latte", nameSuggested = true)

        val (edit, learn) =
            checkNotNull(
                draft(name = "Mozzarella fior di latte", price = EuroAmount(105)).correctionOf(suggested),
            )

        assertNull(edit.name)
        assertNull(learn)
    }

    @Test
    fun `typing the printed text over a suggested name rejects the suggestion`() {
        val suggested = line.copy(name = "Mozzarella fior di latte", nameSuggested = true)

        val (edit, learn) = checkNotNull(draft(name = "MOZZ FDL").correctionOf(suggested))

        assertEquals("MOZZ FDL", edit.name)
        assertEquals(LearnedCorrection("MOZZ FDL", null), learn)
    }
}
