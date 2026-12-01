package io.github.alessiosiriano.scontrini.core.statistics

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import java.time.YearMonth

/** What was spent in a period, ready for the charts. Every list is sorted from the largest amount down. */
data class SpendingSummary(
    val period: StatsPeriod,
    /** Sum of the receipts' amounts. */
    val total: EuroAmount,
    /** Receipts in the period, including those without a readable amount. */
    val receiptCount: Int,
    /** Every month of the period in calendar order, months without receipts included (amount zero). */
    val months: List<Bar<YearMonth>>,
    /** Count: product lines. The key is null for "Da assegnare". */
    val categories: List<Bar<CategoryRef?>>,
    /** Discounts on whole receipts (vouchers): they belong to no category. Negative or zero. */
    val receiptDiscounts: EuroAmount,
    /** Count: receipts. The key is null for receipts whose store was not recognised. */
    val stores: List<Bar<String?>>,
    /** Count: pieces bought. */
    val productsByAmount: List<Bar<Product>>,
    /** Same products as [productsByAmount], sorted by pieces bought, then by amount. */
    val productsByCount: List<Bar<Product>>,
    /** Receipts "Da controllare" or not read, newest first. */
    val toCheck: List<ReceiptEntry>,
) {
    val isEmpty: Boolean get() = receiptCount == 0
}

/**
 * Spending statistics over the saved receipts. Pure computation, no Android: the app builds the [receipts] and calls
 * this off the main thread.
 */
class SpendingStatistics(
    private val receipts: List<SpendingReceipt>,
) {
    fun summary(period: StatsPeriod): SpendingSummary {
        val inPeriod = receiptsIn(period)
        val items = inPeriod.flatMap { it.items }
        val products = products(inPeriod)
        return SpendingSummary(
            period = period,
            total = inPeriod.mapNotNull { it.amount }.sum(),
            receiptCount = inPeriod.size,
            months = months(period, inPeriod),
            categories =
                items
                    .groupBy { it.category }
                    .map { (category, lines) -> Bar(category, lines.mapNotNull { it.paid }.sum(), lines.size) }
                    .sortedByAmount(),
            receiptDiscounts = inPeriod.map { it.receiptDiscounts }.sum(),
            stores =
                inPeriod
                    .groupBy { it.store }
                    .map { (store, list) -> Bar(store, list.mapNotNull { it.amount }.sum(), list.size) }
                    .sortedByAmount(),
            productsByAmount = products.sortedByAmount(),
            productsByCount =
                products.sortedWith(
                    compareByDescending<Bar<Product>> { it.count }
                        .thenByDescending { it.amount }
                        .thenBy { it.key.name },
                ),
            toCheck = inPeriod.filter { it.needsReview }.map { it.entry() },
        )
    }

    /** Products of one category in the period ([category] null: "Da assegnare"), largest amount first. */
    fun productsIn(
        period: StatsPeriod,
        category: CategoryRef?,
    ): List<Bar<Product>> {
        val categoryId = category?.id
        val filtered =
            receiptsIn(period).map { receipt ->
                receipt.copy(items = receipt.items.filter { it.category?.id == categoryId })
            }
        return products(filtered).sortedByAmount()
    }

    /** Receipts of one store in the period ([store] null: not recognised), newest first. */
    fun receiptsAt(
        period: StatsPeriod,
        store: String?,
    ): List<ReceiptEntry> = receiptsIn(period).filter { it.store == store }.map { it.entry() }

    /** How the price of [product] (a key of [productKeyOf]) changed over every receipt, whatever the period. */
    fun priceHistory(product: String): PriceHistory = priceHistoryOf(receipts, product)

    /** Receipts in [period], newest first (the same day: the one saved last first). */
    private fun receiptsIn(period: StatsPeriod): List<SpendingReceipt> =
        receipts
            .filter { it.date in period }
            .sortedWith(compareByDescending<SpendingReceipt> { it.date }.thenByDescending { it.id })

    private fun months(
        period: StatsPeriod,
        inPeriod: List<SpendingReceipt>,
    ): List<Bar<YearMonth>> {
        val first = period.start?.let(YearMonth::from) ?: inPeriod.minOfOrNull { YearMonth.from(it.date) }
        val last = period.end?.let(YearMonth::from) ?: inPeriod.maxOfOrNull { YearMonth.from(it.date) }
        if (first == null || last == null) return emptyList()
        val byMonth = inPeriod.groupBy { YearMonth.from(it.date) }
        return generateSequence(first) { it.plusMonths(1) }
            .takeWhile { !it.isAfter(last) }
            .map { month ->
                val list = byMonth[month].orEmpty()
                Bar(month, list.mapNotNull { it.amount }.sum(), list.size)
            }.toList()
    }

    /** Lines grouped by product; [receipts] must be newest first, so that the newest name is shown. */
    private fun products(receipts: List<SpendingReceipt>): List<Bar<Product>> =
        receipts
            .flatMap { it.items }
            .groupBy { productKeyOf(it.name) }
            .map { (key, lines) ->
                Bar(Product(key, lines.first().name), lines.mapNotNull { it.paid }.sum(), lines.sumOf { it.pieces })
            }

    private fun SpendingReceipt.entry() = ReceiptEntry(id, date, store, amount)

    private fun <K> List<Bar<K>>.sortedByAmount(): List<Bar<K>> =
        sortedWith(compareByDescending<Bar<K>> { it.amount }.thenByDescending { it.count })

    private fun List<EuroAmount>.sum(): EuroAmount = fold(EuroAmount.ZERO, EuroAmount::plus)
}

/**
 * What makes two lines the same product: "Mozzarella 125g" and "MOZZARELLA 125G" are one product. Falls back to the
 * name in upper case for names without letters or digits.
 */
fun productKeyOf(name: String): String = ProductKey.of(name).value.ifEmpty { name.trim().uppercase() }
