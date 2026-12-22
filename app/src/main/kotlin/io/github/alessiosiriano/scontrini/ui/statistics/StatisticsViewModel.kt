package io.github.alessiosiriano.scontrini.ui.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.core.statistics.Bar
import io.github.alessiosiriano.scontrini.core.statistics.CategoryRef
import io.github.alessiosiriano.scontrini.core.statistics.PriceHistory
import io.github.alessiosiriano.scontrini.core.statistics.Product
import io.github.alessiosiriano.scontrini.core.statistics.ReceiptEntry
import io.github.alessiosiriano.scontrini.core.statistics.SpendingStatistics
import io.github.alessiosiriano.scontrini.core.statistics.SpendingSummary
import io.github.alessiosiriano.scontrini.core.statistics.StatsPeriod
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import io.github.alessiosiriano.scontrini.domain.statistics.toSpending
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** What a tap on a bar opens. */
sealed interface StatsDetail {
    data class OfCategory(
        /** null: "Da assegnare". */
        val category: CategoryRef?,
    ) : StatsDetail

    data class OfStore(
        /** null: store not recognised. */
        val store: String?,
    ) : StatsDetail

    data class OfProduct(
        val product: Product,
    ) : StatsDetail

    /** Receipts "Da controllare" or not read. */
    data object ToCheck : StatsDetail
}

/** The content of a detail: the products of a category, a list of receipts, or the prices of a product. */
sealed interface DetailContent {
    val detail: StatsDetail

    data class Products(
        override val detail: StatsDetail,
        val products: List<Bar<Product>>,
    ) : DetailContent

    data class Receipts(
        override val detail: StatsDetail,
        val receipts: List<ReceiptEntry>,
    ) : DetailContent

    /** How the price of a product changed, over every receipt (scelta B1). */
    data class Prices(
        override val detail: StatsDetail,
        val history: PriceHistory,
    ) : DetailContent
}

data class StatisticsState(
    val summary: SpendingSummary,
    /** The detail shown on top of the charts, or null. */
    val detail: DetailContent?,
    /** How each category that was spent on looks, by its id. */
    val styles: Map<Long, CategoryStyle> = emptyMap(),
)

/**
 * Spending statistics of the saved receipts. They are computed again, off the main thread, whenever a receipt
 * changes or the user picks another period.
 */
class StatisticsViewModel(
    repository: ReceiptRepository,
    private val clock: () -> LocalDate = LocalDate::now,
    zone: () -> ZoneId = ZoneId::systemDefault,
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val _period = MutableStateFlow(StatsPeriod.thisMonth(clock()))
    val period: StateFlow<StatsPeriod> = _period.asStateFlow()

    /** Details opened one on top of the other (a category, then one of its products); the last one is shown. */
    private val details = MutableStateFlow<List<StatsDetail>>(emptyList())

    /** null while the receipts are being loaded. */
    val state: StateFlow<StatisticsState?> =
        combine(
            repository.observeReceipts().map { receipts ->
                val currentZone = zone()
                SpendingStatistics(receipts.map { it.toSpending(currentZone) }) to receipts.categoryStyles()
            },
            _period,
            details,
        ) { (statistics, styles), period, open ->
            val detail = open.lastOrNull()?.let { statistics.content(period, it) }
            StatisticsState(statistics.summary(period), detail, styles)
        }.flowOn(computeDispatcher)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    /** Today, for the quick choices of the period. */
    fun today(): LocalDate = clock()

    fun selectPeriod(period: StatsPeriod) {
        _period.value = period
    }

    /** Moves the period back (negative) or forward by its own length. */
    fun shiftPeriod(steps: Int) {
        _period.value = _period.value.shifted(steps)
    }

    /** A tap on a month bar shows that month. */
    fun selectMonth(month: YearMonth) {
        _period.value = StatsPeriod.month(month)
    }

    fun openDetail(open: StatsDetail) {
        details.value += open
    }

    /** After a product was renamed, its open page follows it under the new name. */
    fun productRenamed(
        old: Product,
        renamed: Product,
    ) {
        val renamedPage = StatsDetail.OfProduct(renamed)
        details.value =
            details.value.map { open ->
                val sameProduct = open is StatsDetail.OfProduct && open.product.key == old.key
                if (sameProduct) renamedPage else open
            }
    }

    /** Goes back to the previous detail, or to the charts. */
    fun closeDetail() {
        details.value = details.value.dropLast(1)
    }

    private fun List<Receipt>.categoryStyles(): Map<Long, CategoryStyle> =
        asSequence()
            .flatMap { it.details?.lines.orEmpty() }
            .mapNotNull { it.category }
            .associate { it.id to it.style }

    private fun SpendingStatistics.content(
        period: StatsPeriod,
        open: StatsDetail,
    ): DetailContent =
        when (open) {
            is StatsDetail.OfCategory -> DetailContent.Products(open, productsIn(period, open.category))
            is StatsDetail.OfStore -> DetailContent.Receipts(open, receiptsAt(period, open.store))
            is StatsDetail.OfProduct -> DetailContent.Prices(open, priceHistory(open.product.key))
            StatsDetail.ToCheck -> DetailContent.Receipts(open, summary(period).toCheck)
        }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
