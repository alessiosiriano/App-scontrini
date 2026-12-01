package io.github.alessiosiriano.scontrini.ui.receipt

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.core.receipt.Quantity
import io.github.alessiosiriano.scontrini.core.receipt.SumCheck
import io.github.alessiosiriano.scontrini.domain.receipt.CategorySource
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptLine
import io.github.alessiosiriano.scontrini.ui.common.euro
import io.github.alessiosiriano.scontrini.ui.common.kilos
import io.github.alessiosiriano.scontrini.ui.common.toDisplayDate
import io.github.alessiosiriano.scontrini.ui.common.toDisplayDateTime
import java.time.LocalDateTime
import kotlin.math.abs

/**
 * Store, date and total, the result of the sum check, then the items with quantities, discounts and categories. A
 * tap on an item opens its correction.
 */
@Composable
fun ReceiptDetailsSection(
    receipt: ReceiptDetails,
    actions: CorrectionActions,
) {
    val details = receipt.content
    HeaderBlock(details, actions.onEditHeader)
    SumCheckCard(details, receipt.checked)
    if (receipt.sumCheck != SumCheck.Matches) {
        OutlinedButton(onClick = { actions.onSetChecked(!receipt.checked) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (receipt.checked) R.string.check_uncheck_action else R.string.check_checked_action))
        }
    }
    ItemsBlock(receipt, actions)
    OutlinedButton(onClick = actions.onAddItem, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.edit_item_add_title))
    }
}

@Composable
private fun HeaderBlock(
    details: ParsedReceipt,
    onEditHeader: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = details.store ?: stringResource(R.string.details_store_unknown),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() },
        )
        val date = details.date
        Text(
            text =
                when {
                    date == null -> stringResource(R.string.details_date_unknown)
                    details.time == null -> date.toDisplayDate()
                    else -> LocalDateTime.of(date, details.time).toDisplayDateTime()
                },
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            text =
                details.total?.let { stringResource(R.string.details_total, euro(it)) }
                    ?: stringResource(R.string.details_total_unknown),
            style = MaterialTheme.typography.titleMedium,
        )
        TextButton(onClick = onEditHeader) { Text(stringResource(R.string.edit_header_action)) }
    }
}

@Composable
private fun ItemsBlock(
    receipt: ReceiptDetails,
    actions: CorrectionActions,
) {
    val details = receipt.content
    if (details.items.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = pluralStringResource(R.plurals.details_items_title, details.items.size, details.items.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.edit_item_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            receipt.lines.forEachIndexed { index, line ->
                if (index > 0) HorizontalDivider()
                ItemRow(line, onClick = { actions.onEditItem(index) })
            }
            details.receiptDiscounts.forEach { discount ->
                HorizontalDivider()
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.details_receipt_discount),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = euro(discount),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun SumCheckCard(
    details: ParsedReceipt,
    checked: Boolean,
) {
    val check = details.sumCheck
    val ok = check == SumCheck.Matches
    val colors =
        if (ok || checked) {
            CardDefaults.cardColors()
        } else {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        }
    Card(colors = colors, modifier = Modifier.fillMaxWidth()) {
        // Announced when a reading finishes, instead of the whole receipt.
        Column(
            modifier = Modifier.padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text =
                    stringResource(
                        when {
                            ok -> R.string.check_ok_title
                            checked -> R.string.check_checked_title
                            else -> R.string.check_to_review_title
                        },
                    ),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(text = sumCheckMessage(check, details.itemsSum), style = MaterialTheme.typography.bodyMedium)
            if (check is SumCheck.Differs && check.unreadableAmounts > 0) {
                Text(
                    text =
                        pluralStringResource(
                            R.plurals.check_unreadable_prices,
                            check.unreadableAmounts,
                            check.unreadableAmounts,
                        ),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun sumCheckMessage(
    check: SumCheck,
    itemsSum: EuroAmount,
): String =
    when (check) {
        SumCheck.Matches -> {
            stringResource(R.string.check_ok_message)
        }

        is SumCheck.Differs -> {
            val cents = check.difference.cents
            when {
                cents == 0L -> stringResource(R.string.check_sum_matches_partially, euro(itemsSum))
                cents > 0 -> stringResource(R.string.check_missing_amount, euro(itemsSum), euro(EuroAmount(cents)))
                else -> stringResource(R.string.check_extra_amount, euro(itemsSum), euro(EuroAmount(abs(cents))))
            }
        }

        SumCheck.MissingTotal -> {
            stringResource(R.string.check_total_missing, euro(itemsSum))
        }

        SumCheck.NoItems -> {
            stringResource(R.string.check_no_items)
        }
    }

@Composable
private fun ItemRow(
    line: ReceiptLine,
    onClick: () -> Unit,
) {
    val item = line.item
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.edit_item_title), onClick = onClick)
                .padding(vertical = 4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
            Text(text = line.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                text = item.paid?.let { euro(it) } ?: stringResource(R.string.item_price_unknown),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.End,
            )
        }
        if (line.name != item.description) Detail(stringResource(R.string.item_printed_as, item.description))
        CategoryLabel(line)
        item.quantity?.let { Detail(quantityText(it)) }
        val price = item.price
        if (item.discounts.isNotEmpty() && price != null) {
            Detail(stringResource(R.string.item_full_price, euro(price)))
        }
        item.discounts.forEach { Detail(stringResource(R.string.item_discount, euro(it))) }
        repeat(item.unreadableDiscounts) { Detail(stringResource(R.string.item_discount_unknown)) }
    }
}

/** The category, or "Da assegnare"; a guess of the dictionary is marked as such. */
@Composable
private fun CategoryLabel(line: ReceiptLine) {
    val category = line.category
    val text =
        when {
            category == null -> {
                stringResource(R.string.item_category_unassigned)
            }

            line.categorySource == CategorySource.SUGGESTED -> {
                stringResource(
                    R.string.item_category_suggested,
                    category.name,
                )
            }

            else -> {
                category.name
            }
        }
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = if (category == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun Detail(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun quantityText(quantity: Quantity): String =
    when (quantity) {
        is Quantity.Pieces -> {
            stringResource(R.string.item_pieces, quantity.count, euro(quantity.unitPrice))
        }

        is Quantity.Weight -> {
            stringResource(R.string.item_weight, kilos(quantity.grams), euro(quantity.pricePerKg))
        }
    }
