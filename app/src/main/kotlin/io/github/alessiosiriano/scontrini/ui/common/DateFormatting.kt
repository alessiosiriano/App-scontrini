package io.github.alessiosiriano.scontrini.ui.common

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * Date and time in the phone's language and time zone, e.g. "23 nov 2026, 21:40". The formatter is built on
 * each call so that a change of language or time zone shows at once.
 */
fun Instant.toDisplayDateTime(zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(atZone(zone))

/** A date printed on a receipt, e.g. "2 nov 2026". */
fun LocalDate.toDisplayDate(): String = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).format(this)

/** A date and time printed on a receipt, e.g. "2 nov 2026, 13:18" (no time zone: it is the shop's local time). */
fun LocalDateTime.toDisplayDateTime(): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).format(this)
