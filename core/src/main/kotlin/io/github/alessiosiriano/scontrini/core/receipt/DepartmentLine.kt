package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount

/**
 * Department lines some stores print before a group of items ("MACELLERIA 15,93-", "GASTRONOMIA - 1,39" on Pewex):
 * the department and what its items below cost in total. They are not items and not discounts: counting them would
 * count the items twice, or take them off.
 *
 * Told apart from a discount by what they lack and what they have: no VAT rate and no discount word, like a real
 * item line has, and a dash next to the amount. With the dash after the amount ("15,93-") that is enough; with the
 * dash only before it ("GASTRONOMIA - 1,39"), the item right below must cost the same amount (its price may be
 * printed on the line after its name).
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
            // The item below may have its price on the line after its name ("R ORTOPRONTO 4,00%" then "1,49").
            val below = lines.drop(index + 1).take(LOOK_AHEAD).firstNotNullOfOrNull { PricedLine.of(it).price }
            !isDepartment(line, below)
        }

    private const val LOOK_AHEAD = 2

    private fun isDepartment(
        line: String,
        below: EuroAmount?,
    ): Boolean {
        val candidate = '%' !in line && !LineKind.isDiscount(line)
        val amount =
            DASH_BEFORE
                .matchEntire(line)
                ?.groupValues
                ?.get(2)
                ?.let(EuroAmount::parse)
        val nextPrice = below?.takeIf { it.cents > 0 }
        return candidate && (DASH_AFTER.matches(line) || (amount != null && amount == nextPrice))
    }
}
