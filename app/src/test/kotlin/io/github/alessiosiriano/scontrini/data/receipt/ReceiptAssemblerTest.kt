package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.receipt.SumCheck
import io.github.alessiosiriano.scontrini.data.db.CategoryDefaultEntity
import io.github.alessiosiriano.scontrini.data.db.CategoryEntity
import io.github.alessiosiriano.scontrini.data.db.ProductRuleEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptItemEntity
import io.github.alessiosiriano.scontrini.domain.receipt.CategorySource
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReceiptAssemblerTest {
    private val dairy = CategoryEntity(5, "Latticini e uova", 4)
    private val bread = CategoryEntity(6, "Pane, pasta e riso", 5)
    private val mine = CategoryEntity(20, "Colazione bimbi", 15)
    private val categories = listOf(dairy, bread, mine)
    private val defaults =
        listOf(
            CategoryDefaultEntity(DefaultCategory.DAIRY_EGGS.key, dairy.id),
            CategoryDefaultEntity(DefaultCategory.BREAD_PASTA_RICE.key, bread.id),
        )

    private val text = "LIDL ITALIA\nDESCRIZIONE\nLATTE 1,29\nPANE 1,20\nXYZ 0,50\nTOTALE 2,99"

    private val receipt =
        ReceiptEntity(
            id = 1,
            createdAtEpochMs = 0,
            photoFileName = null,
            readingStatus = "READ",
            ocrText = text,
            failureReason = null,
        )

    private fun details(
        row: ReceiptEntity,
        items: List<ReceiptItemEntity> = emptyList(),
        rules: List<ProductRuleEntity> = emptyList(),
    ): ReceiptDetails = checkNotNull(row.toReceipt(items, CategoryContext(categories, defaults, rules)) { it }.details)

    @Test
    fun `items read from the text get the dictionary's category`() {
        val details = details(receipt)

        assertEquals(listOf("LATTE", "PANE", "XYZ"), details.lines.map { it.name })
        assertEquals(listOf(dairy.id, bread.id, null), details.lines.map { it.category?.id })
        assertEquals(CategorySource.SUGGESTED, details.lines[0].categorySource)
        assertNull(details.lines[2].categorySource)
        assertEquals(SumCheck.Matches, details.sumCheck)
        assertFalse(details.needsReview)
    }

    @Test
    fun `a learned correction applies to a receipt never corrected`() {
        val rule = ProductRuleEntity(1, "XYZ", "Lidl", "Yogurt alla frutta", mine.id, 10)

        val line = details(receipt, rules = listOf(rule)).lines[2]

        assertEquals("Yogurt alla frutta", line.name)
        assertEquals(mine.id, line.category?.id)
        assertEquals(CategorySource.LEARNED, line.categorySource)
    }

    @Test
    fun `a correction pointing to a deleted category falls back to the dictionary`() {
        val rule = ProductRuleEntity(1, "LATTE", null, null, categoryId = 99, updatedAtEpochMs = 10)

        val line = details(receipt, rules = listOf(rule)).lines[0]

        assertEquals(dairy.id, line.category?.id)
        assertEquals(CategorySource.SUGGESTED, line.categorySource)
    }

    @Test
    fun `corrected items replace the text and keep their own category`() {
        val items =
            listOf(
                ReceiptItemEntity(
                    1,
                    1,
                    position = 1,
                    printedText = "PANE",
                    name = null,
                    priceCents = 120,
                    categoryId = null,
                ),
                ReceiptItemEntity(
                    2,
                    1,
                    position = 0,
                    printedText = "LATTE",
                    name = "Latte intero",
                    priceCents = 139,
                    categoryId = mine.id,
                ),
            )
        val rule = ProductRuleEntity(1, "LATTE", null, null, bread.id, 10)

        val details = details(receipt.copy(itemsEdited = true), items, listOf(rule))

        assertTrue(details.itemsEdited)
        assertEquals(listOf("Latte intero", "PANE"), details.lines.map { it.name })
        assertEquals(mine.id, details.lines[0].category?.id)
        assertEquals(CategorySource.OWN, details.lines[0].categorySource)
        assertEquals(EuroAmount(259), details.content.itemsSum)
        assertEquals(SumCheck.Differs(EuroAmount(40), 0), details.sumCheck)
        assertTrue(details.needsReview)
    }

    @Test
    fun `store, date and total typed by the user win and a checked receipt is not to review`() {
        val details =
            details(
                receipt.copy(
                    storeOverride = "Conad",
                    dateOverride = "2026-11-20",
                    totalOverrideCents = 500,
                    checked = true,
                ),
            )

        assertEquals("Conad", details.content.store)
        assertEquals(LocalDate.of(2026, 11, 20), details.content.date)
        assertEquals(EuroAmount(500), details.content.total)
        assertFalse(details.needsReview)
    }

    @Test
    fun `no details without text or corrections`() {
        val row = receipt.copy(readingStatus = "PENDING", ocrText = null)

        assertNull(row.toReceipt(emptyList(), CategoryContext.EMPTY) { it }.details)
    }
}
