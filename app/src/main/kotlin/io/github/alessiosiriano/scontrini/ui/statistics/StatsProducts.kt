package io.github.alessiosiriano.scontrini.ui.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.statistics.Bar
import io.github.alessiosiriano.scontrini.core.statistics.Product
import io.github.alessiosiriano.scontrini.core.statistics.SpendingSummary

/** Products by amount or by pieces bought: the first ten, or all of them. */
@Composable
fun ProductsSection(
    summary: SpendingSummary,
    onOpen: (Product) -> Unit,
) {
    var byCount by rememberSaveable { mutableStateOf(false) }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val products = if (byCount) summary.productsByCount else summary.productsByAmount
    if (products.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(R.string.stats_products)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = !byCount,
                onClick = { byCount = false },
                label = { Text(stringResource(R.string.stats_products_by_amount)) },
            )
            FilterChip(
                selected = byCount,
                onClick = { byCount = true },
                label = { Text(stringResource(R.string.stats_products_by_count)) },
            )
        }
        val shown = if (showAll) products else products.take(FIRST_PRODUCTS)
        ProductBars(products = shown, byCount = byCount, onOpen = onOpen)
        if (products.size > FIRST_PRODUCTS) {
            TextButton(onClick = { showAll = !showAll }) {
                Text(stringResource(if (showAll) R.string.stats_show_less else R.string.stats_show_all))
            }
        }
    }
}

/** Bars of products: by amount the bar follows the euro, by count it follows the pieces bought. */
@Composable
fun ProductBars(
    products: List<Bar<Product>>,
    byCount: Boolean,
    onOpen: (Product) -> Unit,
) {
    val largest =
        if (byCount) {
            EuroAmount(products.maxOfOrNull { it.count.toLong() } ?: 0L)
        } else {
            products.maxOfOrNull { it.amount } ?: EuroAmount.ZERO
        }
    products.forEach { bar ->
        HorizontalBar(
            label = bar.key.name,
            amount = bar.amount,
            largest = largest,
            detail = pluralStringResource(R.plurals.stats_times, bar.count, bar.count),
            onClick = { onOpen(bar.key) },
            onClickLabel = stringResource(R.string.stats_open_detail),
            barAmount = if (byCount) EuroAmount(bar.count.toLong()) else bar.amount,
        )
    }
}

private const val FIRST_PRODUCTS = 10
