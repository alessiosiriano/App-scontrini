package io.github.alessiosiriano.scontrini.ui.statistics

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.statistics.Product
import io.github.alessiosiriano.scontrini.core.statistics.ReceiptEntry
import io.github.alessiosiriano.scontrini.core.statistics.StatsPeriod
import io.github.alessiosiriano.scontrini.ui.common.euro
import io.github.alessiosiriano.scontrini.ui.common.toDisplayDate

/** What a bar contains: products of a category or receipts of a store in the period, or the prices of a product. */
fun LazyListScope.detailItems(
    content: DetailContent,
    period: StatsPeriod,
    onOpenReceipt: (Long) -> Unit,
    onOpenProduct: (Product) -> Unit,
    onEditProduct: (Product) -> Unit,
) {
    when (content) {
        is DetailContent.Products -> {
            periodHeader(period, R.string.stats_detail_products_hint)
            if (content.products.isEmpty()) {
                item { Text(stringResource(R.string.stats_detail_empty), style = MaterialTheme.typography.bodyLarge) }
            } else {
                item {
                    Column { ProductBars(products = content.products, byCount = false, onOpen = onOpenProduct) }
                }
            }
        }

        is DetailContent.Receipts -> {
            periodHeader(period, R.string.stats_detail_receipts_hint)
            if (content.receipts.isEmpty()) {
                item { Text(stringResource(R.string.stats_detail_empty), style = MaterialTheme.typography.bodyLarge) }
            }
            items(content.receipts, key = { "receipt-${it.id}" }) { entry ->
                ReceiptEntryRow(entry = entry, onClick = { onOpenReceipt(entry.id) })
                HorizontalDivider()
            }
        }

        is DetailContent.Prices -> {
            (content.detail as? StatsDetail.OfProduct)?.let { open ->
                item {
                    OutlinedButton(onClick = { onEditProduct(open.product) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.stats_product_edit))
                    }
                }
            }
            priceItems(history = content.history, onOpenReceipt = onOpenReceipt)
        }
    }
}

/** The period shown and what the detail lists. */
private fun LazyListScope.periodHeader(
    period: StatsPeriod,
    @StringRes hint: Int,
) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = period.label(),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ReceiptEntryRow(
    entry: ReceiptEntry,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.receipt_open), onClick = onClick)
                .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = entry.date.toDisplayDate(), style = MaterialTheme.typography.titleSmall)
            Text(
                text = entry.store ?: stringResource(R.string.stats_store_unknown),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        Text(
            text = entry.amount?.let { euro(it) } ?: stringResource(R.string.stats_amount_unknown),
            style = MaterialTheme.typography.titleSmall,
        )
    }
}

/** Title of the detail screen: the category, store or product tapped. */
@Composable
fun StatsDetail.title(): String =
    when (this) {
        is StatsDetail.OfCategory -> category?.name ?: stringResource(R.string.item_category_unassigned)
        is StatsDetail.OfStore -> store ?: stringResource(R.string.stats_store_unknown)
        is StatsDetail.OfProduct -> product.name
        StatsDetail.ToCheck -> stringResource(R.string.stats_to_check_title)
    }
