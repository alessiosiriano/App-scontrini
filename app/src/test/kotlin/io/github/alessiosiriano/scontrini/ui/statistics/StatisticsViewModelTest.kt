package io.github.alessiosiriano.scontrini.ui.statistics

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.core.statistics.StatsPeriod
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptLine
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.testing.FakeReceiptRepository
import io.github.alessiosiriano.scontrini.testing.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class StatisticsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val today = LocalDate.of(2026, 11, 26)

    @Test
    fun `starts with this month and follows the chosen period`() =
        runTest {
            val viewModel =
                viewModel(receipt(1, LocalDate.of(2026, 11, 3), 1000), receipt(2, LocalDate.of(2026, 10, 3), 500))
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }

            assertEquals(
                EuroAmount(1000),
                viewModel.state
                    .filterNotNull()
                    .first()
                    .summary.total,
            )

            viewModel.shiftPeriod(-1)
            assertEquals(StatsPeriod.lastMonth(today), viewModel.period.value)
            assertEquals(
                EuroAmount(500),
                viewModel.state.value
                    ?.summary
                    ?.total,
            )

            viewModel.selectPeriod(StatsPeriod.ALL)
            assertEquals(
                EuroAmount(1500),
                viewModel.state.value
                    ?.summary
                    ?.total,
            )

            viewModel.selectMonth(YearMonth.of(2026, 11))
            assertEquals(StatsPeriod.thisMonth(today), viewModel.period.value)
        }

    @Test
    fun `details open on top of each other and close one at a time`() =
        runTest {
            val viewModel =
                viewModel(receipt(1, LocalDate.of(2026, 11, 3), 1000), receipt(2, LocalDate.of(2026, 9, 3), 900))
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.state.collect {} }
            val product =
                viewModel.state
                    .filterNotNull()
                    .first()
                    .summary.productsByAmount
                    .single()
                    .key

            viewModel.openDetail(StatsDetail.OfStore("Coop"))
            viewModel.openDetail(StatsDetail.OfProduct(product))
            // The prices of a product cover every receipt, not only the period shown (this month).
            val prices = assertIs<DetailContent.Prices>(viewModel.state.value?.detail)
            assertEquals(listOf(1L, 2L), prices.history.points.map { it.receiptId })
            assertEquals(EuroAmount(1000), prices.history.latest?.unitPrice)

            viewModel.closeDetail()
            assertEquals(
                StatsDetail.OfStore("Coop"),
                viewModel.state.value
                    ?.detail
                    ?.detail,
            )
            viewModel.closeDetail()
            assertNull(viewModel.state.value?.detail)
        }

    private fun TestScope.viewModel(vararg receipts: Receipt) =
        StatisticsViewModel(
            FakeReceiptRepository(receipts.toList()),
            clock = { today },
            zone = { ZoneOffset.UTC },
            computeDispatcher = UnconfinedTestDispatcher(testScheduler),
        )

    private fun receipt(
        id: Long,
        date: LocalDate,
        cents: Long,
    ): Receipt {
        val item = ParsedItem("PANE", EuroAmount(cents))
        val content = ParsedReceipt("Coop", date, null, EuroAmount(cents), listOf(item))
        return Receipt(
            id = id,
            createdAt = Instant.parse("2026-11-26T10:00:00Z"),
            photoUri = null,
            reading = ReceiptReading.Read(listOf("COOP")),
            details = ReceiptDetails(content, listOf(ReceiptLine(item, "Pane", null, null)), false, false),
        )
    }
}
