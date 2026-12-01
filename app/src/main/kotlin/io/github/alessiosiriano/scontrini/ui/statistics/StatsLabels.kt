package io.github.alessiosiriano.scontrini.ui.statistics

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.statistics.PeriodKind
import io.github.alessiosiriano.scontrini.core.statistics.StatsPeriod
import io.github.alessiosiriano.scontrini.ui.common.toDisplayDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Novembre 2026", in the phone's language. */
fun YearMonth.toMonthYearLabel(locale: Locale): String =
    DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(this).capitalized(locale)

/** "nov", under a month bar. */
fun YearMonth.toShortMonthLabel(locale: Locale): String = DateTimeFormatter.ofPattern("LLL", locale).format(this)

/** What the period covers: "Novembre 2026", "2026", "Set 2026 – nov 2026", "5 mar 2026 – 2 apr 2026". */
@Composable
fun StatsPeriod.label(): String {
    // Read from the configuration, so that the label follows a change of the phone's language.
    val locale = LocalConfiguration.current.locales[0]
    val first = start
    val last = end
    return when {
        first == null || last == null -> {
            stringResource(R.string.stats_period_all_label)
        }

        kind == PeriodKind.MONTH -> {
            YearMonth.from(first).toMonthYearLabel(locale)
        }

        kind == PeriodKind.YEAR -> {
            first.year.toString()
        }

        kind == PeriodKind.CUSTOM -> {
            stringResource(R.string.stats_period_range, first.toDisplayDate(), last.toDisplayDate())
        }

        else -> {
            val pattern = DateTimeFormatter.ofPattern("LLL yyyy", locale)
            stringResource(R.string.stats_period_range, pattern.format(first).capitalized(locale), pattern.format(last))
        }
    }
}

private fun String.capitalized(locale: Locale): String = replaceFirstChar { it.titlecase(locale) }
