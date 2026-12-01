package io.github.alessiosiriano.scontrini.ui.statistics

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.statistics.PriceHistory
import io.github.alessiosiriano.scontrini.core.statistics.PricePoint
import io.github.alessiosiriano.scontrini.core.statistics.PriceUnit
import io.github.alessiosiriano.scontrini.ui.common.euro
import io.github.alessiosiriano.scontrini.ui.common.kilos
import io.github.alessiosiriano.scontrini.ui.common.toDisplayDate
import java.time.format.DateTimeFormatter

/**
 * "Prezzo nel tempo" of a product (scelta B1): latest, lowest, average and highest price, a bar per purchase and the
 * list of purchases, over every saved receipt.
 */
fun LazyListScope.priceItems(
    history: PriceHistory,
    onOpenReceipt: (Long) -> Unit,
) {
    item {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.stats_prices_heading),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.stats_prices_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
    if (history.points.isEmpty()) {
        item { Text(stringResource(R.string.stats_prices_empty), style = MaterialTheme.typography.bodyLarge) }
    } else {
        item { PriceSummaryCard(history) }
        item { PriceChart(history = history, onOpenReceipt = onOpenReceipt) }
    }
    if (history.leftOut > 0) {
        item {
            Text(
                text = pluralStringResource(R.plurals.stats_prices_left_out, history.leftOut, history.leftOut),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
    if (history.points.isNotEmpty()) {
        item {
            Text(
                text = stringResource(R.string.stats_prices_purchases),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
        }
        items(history.points, key = { "price-${it.receiptId}" }) { point ->
            PurchaseRow(point = point, unit = history.unit, onClick = { onOpenReceipt(point.receiptId) })
            HorizontalDivider()
        }
    }
}

@Composable
private fun PriceSummaryCard(history: PriceHistory) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val unitLabel =
                when (history.unit) {
                    PriceUnit.PIECE -> R.string.stats_prices_per_piece
                    PriceUnit.KILOGRAM -> R.string.stats_prices_per_kg
                }
            Text(stringResource(unitLabel), style = MaterialTheme.typography.bodySmall)
            history.latest?.let { SummaryLine(R.string.stats_prices_latest, it, history.unit) }
            history.lowest?.let { SummaryLine(R.string.stats_prices_lowest, it, history.unit) }
            history.highest?.let { SummaryLine(R.string.stats_prices_highest, it, history.unit) }
            history.average?.let {
                Text(
                    text =
                        stringResource(
                            R.string.stats_prices_line,
                            stringResource(R.string.stats_prices_average),
                            unitPrice(euro(it), history.unit),
                        ),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        }
    }
}

@Composable
private fun SummaryLine(
    @StringRes label: Int,
    point: PricePoint,
    unit: PriceUnit,
) {
    Column(modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Text(
            text =
                stringResource(
                    R.string.stats_prices_line,
                    stringResource(label),
                    unitPrice(euro(point.unitPrice), unit),
                ),
            style = MaterialTheme.typography.titleSmall,
        )
        Text(text = where(point), style = MaterialTheme.typography.bodySmall)
    }
}

/**
 * One vertical bar per purchase, oldest on the left, scrolled to the most recent. The bars start from zero, so the
 * price written on top of each bar tells the small differences. A tap opens the receipt.
 */
@Composable
private fun PriceChart(
    history: PriceHistory,
    onOpenReceipt: (Long) -> Unit,
) {
    val highest = history.highest?.unitPrice?.cents ?: return
    val lowest = history.lowest?.unitPrice
    Row(
        // Reverse scrolling starts from the end: the most recent purchases are visible first.
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), reverseScrolling = true),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        history.points.asReversed().forEach { point ->
            val fraction = if (highest <= 0) 0f else (point.unitPrice.cents.toFloat() / highest).coerceIn(0f, 1f)
            val price = euro(point.unitPrice)
            val isLowest = point.unitPrice == lowest
            val described =
                stringResource(
                    R.string.stats_prices_bar_description,
                    point.date.toDisplayDate(),
                    point.store ?: stringResource(R.string.stats_store_unknown),
                    unitPrice(price, history.unit),
                )
            val description =
                if (isLowest) {
                    stringResource(R.string.stats_bar_detail, described, stringResource(R.string.stats_prices_lowest))
                } else {
                    described
                }
            Column(
                modifier =
                    Modifier
                        .width(PRICE_BAR_SLOT)
                        .clickable(onClickLabel = stringResource(R.string.receipt_open), role = Role.Button) {
                            onOpenReceipt(point.receiptId)
                        }.semantics(mergeDescendants = true) { contentDescription = description },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(text = point.unitPrice.toString(), style = MaterialTheme.typography.labelSmall, maxLines = 1)
                Box(modifier = Modifier.height(PRICE_CHART_HEIGHT), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        modifier =
                            Modifier
                                .width(PRICE_BAR_WIDTH)
                                .height(PRICE_CHART_HEIGHT * fraction)
                                .clip(RoundedCornerShape(topStart = BAR_RADIUS, topEnd = BAR_RADIUS))
                                .background(
                                    if (isLowest) {
                                        MaterialTheme.colorScheme.tertiary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                ),
                    )
                }
                Text(text = point.date.format(SHORT_DATE), style = MaterialTheme.typography.labelSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun PurchaseRow(
    point: PricePoint,
    unit: PriceUnit,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.receipt_open), role = Role.Button, onClick = onClick)
                .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = point.date.toDisplayDate(), style = MaterialTheme.typography.titleSmall)
            Text(
                text = point.store ?: stringResource(R.string.stats_store_unknown),
                style = MaterialTheme.typography.bodyMedium,
            )
            val bought =
                when (unit) {
                    PriceUnit.PIECE -> pluralStringResource(R.plurals.stats_prices_pieces, point.pieces, point.pieces)
                    PriceUnit.KILOGRAM -> stringResource(R.string.stats_prices_weight, kilos(point.grams))
                }
            val text =
                if (point.discounted) {
                    stringResource(R.string.stats_bar_detail, bought, stringResource(R.string.stats_prices_discounted))
                } else {
                    bought
                }
            Text(text = text, style = MaterialTheme.typography.bodySmall)
        }
        Text(text = unitPrice(euro(point.unitPrice), unit), style = MaterialTheme.typography.titleSmall)
    }
}

/** "1,29 €" for a piece, "2,49 €/kg" by weight. */
@Composable
private fun unitPrice(
    price: String,
    unit: PriceUnit,
): String =
    when (unit) {
        PriceUnit.PIECE -> price
        PriceUnit.KILOGRAM -> stringResource(R.string.stats_price_per_kg, price)
    }

@Composable
private fun where(point: PricePoint): String =
    stringResource(
        R.string.stats_prices_where,
        point.store ?: stringResource(R.string.stats_store_unknown),
        point.date.toDisplayDate(),
    )

private val SHORT_DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yy")
private val PRICE_BAR_SLOT = 52.dp
private val PRICE_BAR_WIDTH = 24.dp
private val PRICE_CHART_HEIGHT = 120.dp
private val BAR_RADIUS = 4.dp
