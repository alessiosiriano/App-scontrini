package io.github.alessiosiriano.scontrini.core.statistics

import io.github.alessiosiriano.scontrini.core.EuroAmount
import java.time.LocalDate
import java.time.YearMonth
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SpendingStatisticsTest {
    private val meat = CategoryRef(1, "Carne")
    private val fruit = CategoryRef(2, "Frutta e verdura")

    private val lidlOctober =
        SpendingReceipt(
            id = 1,
            date = LocalDate.of(2026, 10, 3),
            store = "Lidl",
            amount = euro(1000),
            items =
                listOf(
                    SpendingItem("Petto di pollo", meat, euro(600)),
                    SpendingItem("MELE", fruit, euro(400), pieces = 1),
                ),
        )
    private val coopNovember =
        SpendingReceipt(
            id = 2,
            date = LocalDate.of(2026, 11, 20),
            store = "Coop",
            amount = euro(1450),
            items =
                listOf(
                    SpendingItem("Mele", fruit, euro(300)),
                    SpendingItem("Yogurt", null, euro(250), pieces = 4),
                    SpendingItem("Bistecca", meat, euro(1000)),
                ),
            receiptDiscounts = euro(-100),
        )
    private val unreadNovember =
        SpendingReceipt(4, LocalDate.of(2026, 11, 21), null, amount = null, items = emptyList(), needsReview = true)
    private val lidlNovember =
        SpendingReceipt(
            id = 3,
            date = LocalDate.of(2026, 11, 2),
            store = "Lidl",
            amount = euro(500),
            items = listOf(SpendingItem("Bistecca", meat, euro(500)), SpendingItem("Pane", null, null)),
            needsReview = true,
        )

    private val statistics = SpendingStatistics(listOf(lidlOctober, coopNovember, unreadNovember, lidlNovember))
    private val november = StatsPeriod.month(YearMonth.of(2026, 11))

    @Test
    fun `total and count cover only the period`() {
        val summary = statistics.summary(november)
        assertEquals(euro(1950), summary.total)
        assertEquals(3, summary.receiptCount)
        assertEquals(euro(2950), statistics.summary(StatsPeriod.ALL).total)
    }

    @Test
    fun `categories add what was paid for their lines, unassigned included`() {
        val categories = statistics.summary(november).categories
        assertEquals(listOf(meat, fruit, null), categories.map { it.key })
        assertEquals(listOf(euro(1500), euro(300), euro(250)), categories.map { it.amount })
        // The unreadable price of "Pane" adds nothing but the line is counted.
        assertEquals(listOf(2, 1, 2), categories.map { it.count })
    }

    @Test
    fun `vouchers are kept apart from categories`() {
        assertEquals(euro(-100), statistics.summary(november).receiptDiscounts)
    }

    @Test
    fun `stores sum the receipts and count them`() {
        val stores = statistics.summary(StatsPeriod.ALL).stores
        assertEquals(listOf("Lidl", "Coop", null), stores.map { it.key })
        assertEquals(listOf(euro(1500), euro(1450), EuroAmount.ZERO), stores.map { it.amount })
        assertEquals(listOf(2, 1, 1), stores.map { it.count })
    }

    @Test
    fun `months of the period are all listed, empty ones too`() {
        val months = statistics.summary(StatsPeriod.lastThreeMonths(LocalDate.of(2026, 11, 26))).months
        val expected = listOf(YearMonth.of(2026, 9), YearMonth.of(2026, 10), YearMonth.of(2026, 11))
        assertEquals(expected, months.map { it.key })
        assertEquals(listOf(EuroAmount.ZERO, euro(1000), euro(1950)), months.map { it.amount })
    }

    @Test
    fun `all time goes from the first to the last receipt`() {
        val months = statistics.summary(StatsPeriod.ALL).months
        assertEquals(listOf(YearMonth.of(2026, 10), YearMonth.of(2026, 11)), months.map { it.key })
    }

    @Test
    fun `same product with different case is one product, with the newest name`() {
        val products = statistics.summary(StatsPeriod.ALL).productsByAmount
        val apples = products.single { it.key.name.equals("mele", ignoreCase = true) }
        assertEquals("Mele", apples.key.name)
        assertEquals(euro(700), apples.amount)
        assertEquals(2, apples.count)
        assertEquals("Bistecca", products.first().key.name)
    }

    @Test
    fun `products by count follow the pieces bought`() {
        val products = statistics.summary(StatsPeriod.ALL).productsByCount
        assertEquals("Yogurt", products.first().key.name)
        assertEquals(4, products.first().count)
    }

    @Test
    fun `receipts to check are listed newest first`() {
        assertEquals(listOf(4L, 3L), statistics.summary(november).toCheck.map { it.id })
        assertTrue(statistics.summary(StatsPeriod.month(YearMonth.of(2026, 10))).toCheck.isEmpty())
    }

    @Test
    fun `an empty period has no bars`() {
        val summary = statistics.summary(StatsPeriod.month(YearMonth.of(2025, 1)))
        assertTrue(summary.isEmpty)
        assertEquals(EuroAmount.ZERO, summary.total)
        assertTrue(summary.categories.isEmpty())
        assertEquals(1, summary.months.size)
        assertTrue(SpendingStatistics(emptyList()).summary(StatsPeriod.ALL).months.isEmpty())
    }

    @Test
    fun `details of a category list its products`() {
        val products = statistics.productsIn(november, meat)
        assertEquals(listOf("Bistecca"), products.map { it.key.name })
        assertEquals(euro(1500), products.single().amount)
        assertEquals(listOf("Yogurt", "Pane"), statistics.productsIn(november, null).map { it.key.name })
    }

    @Test
    fun `details of a store list its receipts`() {
        assertEquals(listOf(3L, 1L), statistics.receiptsAt(StatsPeriod.ALL, "Lidl").map { it.id })
        assertEquals(listOf(4L), statistics.receiptsAt(StatsPeriod.ALL, null).map { it.id })
    }

    private fun euro(cents: Long) = EuroAmount(cents)
}
