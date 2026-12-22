package io.github.alessiosiriano.scontrini.ui.home

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.purchaseDate
import io.github.alessiosiriano.scontrini.domain.statistics.spentAmount
import java.time.YearMonth
import java.time.ZoneId

/** The receipts of one month in Home, with what was spent: the same total as in the statistics. */
data class ReceiptMonth(
    val month: YearMonth,
    val total: EuroAmount,
    val receipts: List<Receipt>,
)

/** Receipts already ordered by purchase date, split by month in the same order. */
fun List<Receipt>.byMonth(zone: ZoneId = ZoneId.systemDefault()): List<ReceiptMonth> =
    groupBy { YearMonth.from(it.purchaseDate(zone)) }.map { (month, receipts) ->
        ReceiptMonth(month, receipts.mapNotNull { it.spentAmount() }.fold(EuroAmount.ZERO, EuroAmount::plus), receipts)
    }
