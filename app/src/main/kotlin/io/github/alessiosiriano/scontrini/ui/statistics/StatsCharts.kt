package io.github.alessiosiriano.scontrini.ui.statistics

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.statistics.Bar
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import io.github.alessiosiriano.scontrini.ui.category.CategoryTile
import io.github.alessiosiriano.scontrini.ui.category.colors
import io.github.alessiosiriano.scontrini.ui.category.toColor
import io.github.alessiosiriano.scontrini.ui.common.euro
import io.github.alessiosiriano.scontrini.ui.theme.LocalStateColors
import java.time.Month
import java.time.YearMonth

/**
 * One horizontal bar: name and amount on the first row, the bar below (as long as [barAmount] compared with
 * [largest]) and [detail] under it. The whole row is one button for screen readers.
 */
@Composable
fun HorizontalBar(
    label: String,
    amount: EuroAmount,
    largest: EuroAmount,
    detail: String,
    onClick: () -> Unit,
    onClickLabel: String,
    /** What the bar's length follows, when not [amount] (e.g. pieces bought). */
    barAmount: EuroAmount = amount,
    look: BarLook = BarLook.Plain,
) {
    val style = (look as? BarLook.OfCategory)?.style
    val color =
        when {
            look == BarLook.Plain -> MaterialTheme.colorScheme.primary
            style == null -> LocalStateColors.current.warningDot
            else -> style.colors().bar.toColor()
        }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = onClickLabel, onClick = onClick)
                .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (look is BarLook.OfCategory) CategoryTile(style, size = 32.dp)
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Text(text = euro(amount), style = MaterialTheme.typography.titleSmall)
        }
        BarTrack(fraction = fractionOf(barAmount, largest), color = color)
        Text(text = detail, style = MaterialTheme.typography.bodySmall)
    }
}

/** The look of a horizontal bar: neutral, or with the emoji and the colour of a category. */
sealed interface BarLook {
    data object Plain : BarLook

    data class OfCategory(
        /** null: "Da assegnare". */
        val style: CategoryStyle?,
    ) : BarLook
}

@Composable
private fun BarTrack(
    fraction: Float,
    color: Color,
) {
    Box(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(BAR_THICKNESS)
                .clip(RoundedCornerShape(BAR_RADIUS))
                .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (fraction > 0f) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(BAR_RADIUS))
                        .background(color),
            )
        }
    }
}

/**
 * Vertical bars, one per month, scrolled to the most recent month. The year is written under January and under the
 * first month shown. A tap on a month shows that month only.
 */
@Composable
fun MonthChart(
    months: List<Bar<YearMonth>>,
    onSelect: (YearMonth) -> Unit,
) {
    val largest = months.maxOfOrNull { it.amount } ?: EuroAmount.ZERO
    Row(
        // Reverse scrolling starts from the end: the most recent months are visible first.
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState(), reverseScrolling = true),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        months.forEachIndexed { index, bar ->
            MonthBar(
                bar = bar,
                fraction = fractionOf(bar.amount, largest),
                showYear = index == 0 || bar.key.month == Month.JANUARY,
                latest = index == months.lastIndex,
                onClick = { onSelect(bar.key) },
            )
        }
    }
}

@Composable
private fun MonthBar(
    bar: Bar<YearMonth>,
    fraction: Float,
    showYear: Boolean,
    /** The last month stands out; the others are grey. */
    latest: Boolean,
    onClick: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val name = bar.key.toMonthYearLabel(locale)
    val description = stringResource(R.string.stats_bar_description, name, euro(bar.amount))
    Column(
        modifier =
            Modifier
                .width(MONTH_WIDTH)
                .clickable(onClickLabel = stringResource(R.string.stats_select_month), onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = stringResource(R.string.stats_month_amount, roundedEuros(bar.amount)),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
        )
        Box(modifier = Modifier.height(MONTH_CHART_HEIGHT), contentAlignment = Alignment.BottomCenter) {
            Box(
                modifier =
                    Modifier
                        .width(MONTH_BAR_WIDTH)
                        .height(MONTH_CHART_HEIGHT * fraction)
                        .clip(RoundedCornerShape(topStart = BAR_RADIUS, topEnd = BAR_RADIUS))
                        .background(
                            if (latest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                        ),
            )
        }
        Text(text = bar.key.toShortMonthLabel(locale), style = MaterialTheme.typography.labelMedium, maxLines = 1)
        // Always one line, empty when there is no year: every column keeps the same height with large fonts too.
        Text(
            text = if (showYear) bar.key.year.toString() else "",
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

/** Whole euros, rounded to the nearest: 99,99 € is 100. */
private fun roundedEuros(amount: EuroAmount): Long = Math.round(amount.cents / CENTS_PER_EURO)

/** Length of a bar from 0 to 1; negative amounts (only vouchers) and an empty chart give no bar. */
private fun fractionOf(
    amount: EuroAmount,
    largest: EuroAmount,
): Float =
    if (largest.cents <= 0 || amount.cents <= 0) {
        0f
    } else {
        (amount.cents.toDouble() / largest.cents).toFloat().coerceIn(0f, 1f)
    }

private const val CENTS_PER_EURO = 100.0
private val BAR_THICKNESS = 10.dp
private val BAR_RADIUS = 4.dp
private val MONTH_WIDTH = 44.dp
private val MONTH_BAR_WIDTH = 24.dp
private val MONTH_CHART_HEIGHT = 120.dp
