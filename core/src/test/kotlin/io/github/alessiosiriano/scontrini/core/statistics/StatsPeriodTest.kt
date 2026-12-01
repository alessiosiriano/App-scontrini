package io.github.alessiosiriano.scontrini.core.statistics

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StatsPeriodTest {
    private val today = LocalDate.of(2026, 11, 26)

    @Test
    fun `quick choices cover whole months`() {
        assertEquals(day(2026, 11, 1) to day(2026, 11, 30), StatsPeriod.thisMonth(today).ends())
        assertEquals(day(2026, 10, 1) to day(2026, 10, 31), StatsPeriod.lastMonth(today).ends())
        assertEquals(day(2026, 9, 1) to day(2026, 11, 30), StatsPeriod.lastThreeMonths(today).ends())
        assertEquals(day(2026, 1, 1) to day(2026, 12, 31), StatsPeriod.thisYear(today).ends())
        assertEquals(day(2025, 12, 1) to day(2026, 11, 30), StatsPeriod.lastTwelveMonths(today).ends())
    }

    @Test
    fun `last month in January is December of the year before`() {
        assertEquals(day(2025, 12, 1) to day(2025, 12, 31), StatsPeriod.lastMonth(day(2026, 1, 15)).ends())
    }

    @Test
    fun `both ends are included`() {
        val period = StatsPeriod.thisMonth(today)
        assertTrue(day(2026, 11, 1) in period)
        assertTrue(day(2026, 11, 30) in period)
        assertFalse(day(2026, 10, 31) in period)
        assertFalse(day(2026, 12, 1) in period)
        assertTrue(day(1999, 1, 1) in StatsPeriod.ALL)
    }

    @Test
    fun `arrows move by the length of the period`() {
        assertEquals(StatsPeriod.lastMonth(today), StatsPeriod.thisMonth(today).shifted(-1))
        // February has 28 days: the end follows the month, not the day of the month.
        assertEquals(day(2027, 2, 1) to day(2027, 2, 28), StatsPeriod.thisMonth(today).shifted(3).ends())
        assertEquals(day(2026, 6, 1) to day(2026, 8, 31), StatsPeriod.lastThreeMonths(today).shifted(-1).ends())
        assertEquals(day(2025, 1, 1) to day(2025, 12, 31), StatsPeriod.thisYear(today).shifted(-1).ends())
        assertEquals(PeriodKind.YEAR, StatsPeriod.thisYear(today).shifted(-1).kind)
    }

    @Test
    fun `all and chosen dates do not move`() {
        val custom = StatsPeriod.custom(day(2026, 3, 5), day(2026, 4, 2))
        assertFalse(custom.canShift)
        assertEquals(custom, custom.shifted(-1))
        assertFalse(StatsPeriod.ALL.canShift)
        assertEquals(StatsPeriod.ALL, StatsPeriod.ALL.shifted(1))
    }

    @Test
    fun `chosen dates in the wrong order are swapped`() {
        assertEquals(day(2026, 3, 5) to day(2026, 4, 2), StatsPeriod.custom(day(2026, 4, 2), day(2026, 3, 5)).ends())
    }

    private fun StatsPeriod.ends() = start to end

    private fun day(
        year: Int,
        month: Int,
        day: Int,
    ) = LocalDate.of(year, month, day)
}
