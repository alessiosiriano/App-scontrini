package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount

/**
 * Department lines some stores print before a group of items ("MACELLERIA 15,93-", "GASTRONOMIA - 1,39" on Pewex):
 * the department and what its items below cost in total. They are not items and not discounts: counting them would
 * count the items twice, or take them off.
 *
 * Told apart from a discount by what they lack and what they have: no VAT rate and no discount word, like a real
 * item line has, and a dash next to the amount. With the dash after the amount ("15,93-") that is enough; with the
 * dash only before it ("GASTRONOMIA - 1,39"), the items right below must add up to that amount: one item, or a few
 * ("GASTRONOMIA- 6,69" over 3,70 and 2,99).
 */
internal object DepartmentLine {
    private const val AMOUNT = """\d{1,4}\s?[,.]\s?\d{2}"""

    /** "NAME 15,93-" or "NAME - 6,86 -": dash after the amount. */
    private val DASH_AFTER = Regex("""^(.*\p{L}.*?)\s*-?\s*($AMOUNT)\s*-$""")

    /** "NAME - 1,39": dash before the amount only. */
    private val DASH_BEFORE = Regex("""^(.*\p{L}.*?)\s*-\s*($AMOUNT)$""")

    /** [lines] without the department lines. */
    fun drop(lines: List<String>): List<String> =
        lines.filterIndexed { index, line ->
            // The items below, with their discounts; a price may be on the line after its name ("1,49").
            val below = lines.drop(index + 1).take(LOOK_AHEAD).mapNotNull { PricedLine.of(it).price }
            !isDepartment(line, below)
        }

    /** Words of lines that take money off, even without a VAT rate: never a department. */
    private val NOT_DEPARTMENTS = setOf("BUONO", "BUONI", "RESO", "VUOTO", "PATTO", "PROMO", "CAUZIONE", "COUPON")

    /** Enough rows for a few items, each with a discount below. */
    private const val LOOK_AHEAD = 8

    private fun isDepartment(
        line: String,
        below: List<EuroAmount>,
    ): Boolean {
        val candidate =
            '%' !in line && !LineKind.isDiscount(line) && OcrText.words(line).none { it in NOT_DEPARTMENTS }
        val amount =
            DASH_BEFORE
                .matchEntire(line)
                ?.groupValues
                ?.get(2)
                ?.let(EuroAmount::parse)
        return candidate && (DASH_AFTER.matches(line) || (amount != null && addsUpTo(amount, below)))
    }

    /** True when the first amounts of [below], starting with a positive price, add up to [amount]. */
    private fun addsUpTo(
        amount: EuroAmount,
        below: List<EuroAmount>,
    ): Boolean =
        below.firstOrNull()?.let { it.cents > 0 } == true &&
            below.runningFold(EuroAmount.ZERO, EuroAmount::plus).drop(1).any { it == amount }
}
