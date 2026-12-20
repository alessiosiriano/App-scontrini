package io.github.alessiosiriano.scontrini.ui.statistics

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.core.statistics.Product
import io.github.alessiosiriano.scontrini.core.statistics.productKeyOf
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.receipt.CategorySource
import io.github.alessiosiriano.scontrini.domain.receipt.LearnedCorrection
import io.github.alessiosiriano.scontrini.domain.receipt.ProductLine
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptLine
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProductCorrectionTest {
    private val dairy = Category(3, "Latticini e uova", 0)
    private val other = Category(9, "Altro", 1)
    private val mozzarella = Product(productKeyOf("Mozzarella"), "Mozzarella")

    @Test
    fun `finds every line of the product, with the category of the latest purchase`() {
        val receipts =
            listOf(
                receipt(2, line("MOZZ.FDL", "Mozzarella", dairy), line("PANE", "Pane", null)),
                receipt(1, line("LATTE", "Latte", null), line("MOZZ FDL", "Mozzarella", other)),
            )

        val edit = receipts.productEdit(mozzarella)

        assertEquals(dairy.id, edit?.categoryId)
        assertEquals(true, edit?.mixedCategories)
        // Choosing the latest category again moves the older lines too.
        assertEquals(LearnedCorrection(null, dairy.id), edit?.correctionOf("Mozzarella", dairy.id))
        assertEquals(listOf(ProductLine(2, 0, "MOZZ.FDL"), ProductLine(1, 1, "MOZZ FDL")), edit?.lines)
    }

    @Test
    fun `a product no longer on any receipt cannot be edited`() {
        assertNull(listOf(receipt(1, line("PANE", "Pane", null))).productEdit(mozzarella))
    }

    @Test
    fun `only what changed is saved`() {
        val edit = ProductEdit(mozzarella, dairy.id, listOf(ProductLine(1, 0, "MOZZ FDL")))

        assertNull(edit.correctionOf("  Mozzarella ", dairy.id))
        assertNull(edit.correctionOf("", null))
        assertEquals(
            LearnedCorrection("Mozzarella di bufala", null),
            edit.correctionOf("Mozzarella di bufala", dairy.id),
        )
        assertEquals(LearnedCorrection(null, other.id), edit.correctionOf("Mozzarella", other.id))
    }

    private fun line(
        printed: String,
        name: String,
        category: Category?,
    ) = ReceiptLine(ParsedItem(printed, EuroAmount(100)), name, category, category?.let { CategorySource.LEARNED })

    private fun receipt(
        id: Long,
        vararg lines: ReceiptLine,
    ): Receipt {
        val content = ParsedReceipt("Coop", null, null, null, lines.map { it.item })
        return Receipt(
            id = id,
            createdAt = Instant.parse("2026-12-20T10:00:00Z"),
            photoUri = null,
            reading = ReceiptReading.Read(listOf("COOP")),
            details = ReceiptDetails(content, lines.toList(), itemsEdited = false, checked = false),
        )
    }
}
