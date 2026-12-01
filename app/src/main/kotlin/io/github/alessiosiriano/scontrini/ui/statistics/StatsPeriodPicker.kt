package io.github.alessiosiriano.scontrini.ui.statistics

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.statistics.PeriodKind
import io.github.alessiosiriano.scontrini.core.statistics.StatsPeriod
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The quick choices of the period (scelta C1), a "Scegli date…" choice that opens a calendar for any first and last
 * day (richiesta di Alessio), and arrows that move the period back or forward by its own length.
 */
@Composable
fun StatsPeriodPicker(
    period: StatsPeriod,
    today: LocalDate,
    onSelect: (StatsPeriod) -> Unit,
    onShift: (Int) -> Unit,
) {
    var choosingDates by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            quickChoices(today).forEach { (labelRes, choice) ->
                FilterChip(
                    selected = period == choice,
                    onClick = { onSelect(choice) },
                    label = { Text(stringResource(labelRes)) },
                )
            }
            FilterChip(
                selected = period.kind == PeriodKind.CUSTOM,
                onClick = { choosingDates = true },
                label = { Text(stringResource(R.string.stats_period_custom)) },
            )
        }
        PeriodLine(period = period, today = today, onShift = onShift)
    }
    if (choosingDates) {
        DateRangeDialog(
            period = period,
            onDismiss = { choosingDates = false },
            onConfirm = { from, to ->
                choosingDates = false
                onSelect(StatsPeriod.custom(from, to))
            },
        )
    }
}

private fun quickChoices(today: LocalDate): List<Pair<Int, StatsPeriod>> =
    listOf(
        R.string.stats_period_this_month to StatsPeriod.thisMonth(today),
        R.string.stats_period_last_month to StatsPeriod.lastMonth(today),
        R.string.stats_period_three_months to StatsPeriod.lastThreeMonths(today),
        R.string.stats_period_this_year to StatsPeriod.thisYear(today),
        R.string.stats_period_twelve_months to StatsPeriod.lastTwelveMonths(today),
        R.string.stats_period_all to StatsPeriod.ALL,
    )

/** "◀ Novembre 2026 ▶": the arrows are there only for periods that can move; never past the current period. */
@Composable
private fun PeriodLine(
    period: StatsPeriod,
    today: LocalDate,
    onShift: (Int) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (period.canShift) {
            IconButton(onClick = { onShift(-1) }) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.stats_previous),
                )
            }
        }
        Text(
            text = period.label(),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f).padding(vertical = 8.dp).semantics { heading() },
        )
        if (period.canShift) {
            val nextStart = period.shifted(1).start
            IconButton(onClick = { onShift(1) }, enabled = nextStart != null && !nextStart.isAfter(today)) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.stats_next),
                    modifier = Modifier.rotate(HALF_TURN_DEGREES),
                )
            }
        }
    }
}

/** A calendar to pick the first and the last day; one day only is fine too. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRangeDialog(
    period: StatsPeriod,
    onDismiss: () -> Unit,
    onConfirm: (LocalDate, LocalDate) -> Unit,
) {
    val state =
        rememberDateRangePickerState(
            initialSelectedStartDateMillis = period.start?.toPickerMillis(),
            initialSelectedEndDateMillis = period.end?.toPickerMillis(),
        )
    val start = state.selectedStartDateMillis
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    if (start != null) {
                        val from = start.toPickerDate()
                        onConfirm(from, state.selectedEndDateMillis?.toPickerDate() ?: from)
                    }
                },
                enabled = start != null,
            ) { Text(stringResource(R.string.stats_date_picker_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    text = stringResource(R.string.stats_date_picker_title),
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
            modifier = Modifier.height(DATE_PICKER_HEIGHT),
        )
    }
}

// The calendar works with midnight UTC of each day, whatever the phone's time zone.
private fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toPickerDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

private const val HALF_TURN_DEGREES = 180f
private val DATE_PICKER_HEIGHT = 500.dp
