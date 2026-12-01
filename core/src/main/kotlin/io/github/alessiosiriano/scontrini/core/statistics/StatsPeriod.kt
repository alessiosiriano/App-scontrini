package io.github.alessiosiriano.scontrini.core.statistics

import java.time.LocalDate
import java.time.YearMonth

private const val QUARTER_MONTHS = 3
private const val YEAR_MONTHS = 12

/** What kind of period the user picked; month-based kinds can be moved back and forth with the arrows. */
enum class PeriodKind(
    /** Length in months for the kinds the arrows move, null for the others. */
    val months: Int?,
) {
    MONTH(1),
    THREE_MONTHS(QUARTER_MONTHS),
    YEAR(YEAR_MONTHS),
    TWELVE_MONTHS(YEAR_MONTHS),
    ALL(null),
    CUSTOM(null),
}

/**
 * The days the statistics cover, both ends included. [start] and [end] are null only for [PeriodKind.ALL]. Build it
 * with the functions of the companion object, which keep the two ends consistent with [kind].
 */
data class StatsPeriod(
    val kind: PeriodKind,
    val start: LocalDate?,
    val end: LocalDate?,
) {
    operator fun contains(date: LocalDate): Boolean =
        (start == null || !date.isBefore(start)) && (end == null || !date.isAfter(end))

    /** True when the arrows can move this period: every kind except "Tutto" and dates chosen by the user. */
    val canShift: Boolean get() = kind.months != null

    /** The same kind of period [steps] lengths later (earlier when negative), e.g. the month before. */
    fun shifted(steps: Int): StatsPeriod {
        val months = kind.months
        val first = start
        if (months == null || first == null) return this
        val newStart = first.plusMonths(months.toLong() * steps)
        return StatsPeriod(kind, newStart, newStart.plusMonths(months.toLong()).minusDays(1))
    }

    companion object {
        fun month(month: YearMonth): StatsPeriod = StatsPeriod(PeriodKind.MONTH, month.atDay(1), month.atEndOfMonth())

        fun thisMonth(today: LocalDate): StatsPeriod = month(YearMonth.from(today))

        fun lastMonth(today: LocalDate): StatsPeriod = month(YearMonth.from(today).minusMonths(1))

        /** This month and the two before it. */
        fun lastThreeMonths(today: LocalDate): StatsPeriod = lastMonths(PeriodKind.THREE_MONTHS, today)

        /** From January 1st to December 31st of this year. */
        fun thisYear(today: LocalDate): StatsPeriod =
            StatsPeriod(PeriodKind.YEAR, today.withDayOfYear(1), today.withDayOfYear(today.lengthOfYear()))

        /** This month and the eleven before it. */
        fun lastTwelveMonths(today: LocalDate): StatsPeriod = lastMonths(PeriodKind.TWELVE_MONTHS, today)

        val ALL: StatsPeriod = StatsPeriod(PeriodKind.ALL, null, null)

        /** Days chosen by the user; the two ends are swapped if given in the wrong order. */
        fun custom(
            from: LocalDate,
            to: LocalDate,
        ): StatsPeriod =
            if (from.isAfter(to)) StatsPeriod(PeriodKind.CUSTOM, to, from) else StatsPeriod(PeriodKind.CUSTOM, from, to)

        private fun lastMonths(
            kind: PeriodKind,
            today: LocalDate,
        ): StatsPeriod {
            val last = YearMonth.from(today)
            val first = last.minusMonths(requireNotNull(kind.months).toLong() - 1)
            return StatsPeriod(kind, first.atDay(1), last.atEndOfMonth())
        }
    }
}
