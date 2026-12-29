package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import kotlin.math.abs

/**
 * Turns the item section of a receipt into [ParsedItem]s.
 *
 * Handles the layouts seen on Italian receipts:
 * - name and price on one line, optionally with the VAT rate or letter ("LATTE 1,29 B", "PANE 4% 0,99");
 * - name on one line and VAT rate with price on the next (long names on Lidl receipts);
 * - quantity details on their own line, before or after the item ("2 x 1,50", "Cad 2,99 Pz. 2");
 * - quantity and price on one line, with the name on the next ("6 x 1,59 9,54" then "VINO ROSSO", Conad),
 *   optionally followed by the list price and discount in brackets ("(13,74 - sc. 4,20)");
 * - discounts as a separate negative line, which are attached to the item above. A discount larger than that
 *   item, or printed before any item, is a discount on the whole receipt (e.g. a voucher).
 */
internal class ItemReader {
    private val items = mutableListOf<ParsedItem>()
    private val receiptDiscounts = mutableListOf<EuroAmount>()
    private var unreadableReceiptDiscounts = 0
    private var pendingDescription: String? = null
    private var pendingQuantity: Quantity? = null

    /** A "6 x 1,59 9,54" line waiting for the name printed below it. */
    private var pendingPricedQuantity: PricedQuantity? = null

    fun read(lines: List<String>): ItemSection {
        DepartmentLine.drop(SlippedAmounts.putBack(lines.filterNot(LineKind::isNoise))).forEach(::readLine)
        flushPricedQuantity(name = null)
        return ItemSection(items.toList(), receiptDiscounts.toList(), unreadableReceiptDiscounts)
    }

    private fun readLine(line: String) {
        val priced = PricedLine.of(line)
        val pricedQuantity = QuantityLine.parseWithPrice(line)
        val listPrice = ListPriceLine.parse(line)
        val waiting = pendingPricedQuantity != null
        val name = priced.description.takeIf { !priced.hasPrice && it.isNotEmpty() && isName(line) }
        if (waiting) flushPricedQuantity(name)
        when {
            waiting && name != null -> {
                // The line was the name of the waiting item, already added.
            }

            pricedQuantity != null -> {
                pendingPricedQuantity = pricedQuantity.copy(fallbackName = pendingDescription)
                pendingDescription = null
            }

            listPrice != null -> {
                applyListPrice(listPrice)
            }

            else -> {
                readOtherLine(line, priced)
            }
        }
    }

    private fun readOtherLine(
        line: String,
        priced: PricedLine,
    ) {
        val quantity = QuantityLine.parse(line)
        if (quantity != null) {
            attachQuantity(quantity)
            return
        }
        when {
            !priced.hasPrice -> {
                pendingDescription =
                    priced.description.takeIf { it.isNotEmpty() && !LineKind.isDiscount(line) }
            }

            (priced.price?.cents ?: 0) < 0 || LineKind.isDiscount(line) -> {
                attachDiscount(priced.price)
            }

            else -> {
                addItem(priced)
            }
        }
    }

    /**
     * Turns a waiting "6 x 1,59 9,54" line into an item, named by the line below (Conad prints the name after the
     * quantity) or else by the line above. Without any name the item keeps the quantity as its name, so that its
     * price is never lost.
     */
    private fun flushPricedQuantity(name: String?) {
        val pending = pendingPricedQuantity ?: return
        pendingPricedQuantity = null
        val description = name ?: pending.fallbackName ?: pending.text
        items += ParsedItem(description, pending.price, pending.quantity.takeIf { it.total() == pending.price })
    }

    /** "(13,74 - sc. 4,20)": the item above cost 13,74 before a 4,20 discount, which its printed price includes. */
    private fun applyListPrice(listPrice: ListPrice) {
        val last = items.lastOrNull() ?: return
        if (last.discounts.isEmpty() && last.price == listPrice.full - listPrice.discount) {
            items[items.lastIndex] = last.copy(price = listPrice.full, discounts = listOf(-listPrice.discount))
        }
    }

    private fun addItem(priced: PricedLine) {
        val description = priced.description.ifEmpty { pendingDescription.orEmpty() }
        val quantity = pendingQuantity?.takeIf { priced.price == it.total() }
        pendingDescription = null
        pendingQuantity = null
        // An unrecognised quantity line ("N.2 X 1,41") is not a product: counting it would count the item twice.
        if (description.isEmpty() || QuantityLine.isQuantityShape(description)) return
        items += ParsedItem(description, priced.price, quantity)
    }

    private fun attachDiscount(amount: EuroAmount?) {
        pendingDescription = null
        val last = items.lastOrNull()
        // Some receipts print discounts without the minus sign ("Buono Sconto 3,00").
        val discount = amount?.let { EuroAmount(-abs(it.cents)) }
        when {
            last == null || exceedsWhatIsLeft(last, discount) -> {
                if (discount == null) unreadableReceiptDiscounts++ else receiptDiscounts += discount
            }

            discount == null -> {
                items[items.lastIndex] = last.copy(unreadableDiscounts = last.unreadableDiscounts + 1)
            }

            else -> {
                items[items.lastIndex] = last.copy(discounts = last.discounts + discount)
            }
        }
    }

    /** A discount larger than what is left to pay for the item cannot be the item's own: it is a voucher. */
    private fun exceedsWhatIsLeft(
        item: ParsedItem,
        discount: EuroAmount?,
    ): Boolean {
        val left = item.paid ?: return false
        return discount != null && -discount.cents > left.cents
    }

    /**
     * Quantity lines printed after the item (Lidl) describe the item above when their total matches its price;
     * otherwise they describe the next item (as on receipts that print "2 x 1,50" before the name).
     */
    private fun attachQuantity(quantity: Quantity) {
        val last = items.lastOrNull()
        if (last != null && pendingDescription == null && last.describedBy(quantity)) {
            items[items.lastIndex] = last.copy(quantity = quantity)
        } else {
            pendingQuantity = quantity
        }
    }

    private fun ParsedItem.describedBy(quantity: Quantity): Boolean = this.quantity == null && price == quantity.total()
}

/** A line without a price that can be a product name: not a discount, quantity or list price line. */
private fun isName(line: String): Boolean =
    !LineKind.isDiscount(line) &&
        QuantityLine.parse(line) == null &&
        ListPriceLine.parse(line) == null &&
        !QuantityLine.isQuantityShape(line)

internal fun Quantity.total(): EuroAmount =
    when (this) {
        is Quantity.Pieces -> EuroAmount(unitPrice.cents * count)

        // Weighed items are rounded to the cent by the till.
        is Quantity.Weight -> EuroAmount(Math.round(pricePerKg.cents * grams / GRAMS_PER_KG))
    }

private const val GRAMS_PER_KG = 1000.0

internal data class PricedQuantity(
    val quantity: Quantity,
    val price: EuroAmount,
    /** The quantity part of the line as printed ("6 x 1,59"). */
    val text: String,
    val fallbackName: String? = null,
)

internal data class ListPrice(
    val full: EuroAmount,
    val discount: EuroAmount,
)

private operator fun EuroAmount.unaryMinus(): EuroAmount = EuroAmount(-cents)

/** Parses "(13,74 - sc. 4,20)": list price and discount of the item above. */
internal object ListPriceLine {
    private val PATTERN =
        Regex("""^\(\s*(\d{1,4}[,.]\d{2})\s*-\s*SC\.?\s*(\d{1,4}[,.]\d{2})\s*\)$""", RegexOption.IGNORE_CASE)

    fun parse(line: String): ListPrice? {
        val (full, discount) = PATTERN.matchEntire(line)?.destructured ?: return null
        val fullPrice = EuroAmount.parse(full)
        val discountAmount = EuroAmount.parse(discount)
        return if (fullPrice != null && discountAmount != null) ListPrice(fullPrice, discountAmount) else null
    }
}

/** Parses quantity detail lines. */
internal object QuantityLine {
    private const val PRICE = """(\d{1,4})\s?[,.]\s?(\d{2})"""

    // "Cad 2,99 Pz. 2" (Lidl).
    private val PIECES_AFTER = Regex("""^(?:CAD\.?\s*)?$PRICE\s*PZ\.?\s*(\d{1,3})$""", RegexOption.IGNORE_CASE)

    // "2 x 1,50", "2 X 1,50" or "N.2 X 1,50".
    private val PIECES_BEFORE = Regex("""^(?:N\.?\s*)?(\d{1,3})\s*[xX]\s*$PRICE$""", RegexOption.IGNORE_CASE)

    // "0,550 kg x 2,49 €/kg".
    private val WEIGHT =
        Regex(
            """^(?:KG\s*)?(\d{1,2}[,.]\d{3})\s*(?:KG)?\s*[xX]\s*$PRICE\s*(?:€|EUR)?\s*(?:/\s*KG)?$""",
            RegexOption.IGNORE_CASE,
        )

    /** A VAT letter after the unit price ("2 x 1,41 B") does not change the quantity. */
    private val TRAILING_VAT_LETTER = Regex("""\s+[A-Z]$""")

    /** What is left of a quantity line that was not recognised once its price is taken away ("N.2 X", "KG 0,5"). */
    private val QUANTITY_SHAPE =
        Regex("""^(?:N\.?\s*)?\d{1,3}\s*[xX]$|^KG\b.*|^\d+[,.]\d{3}\s*KG\b.*""", RegexOption.IGNORE_CASE)

    // "6 x 1,59 9,54": quantity, unit price and line price, with the name on the next line (Conad).
    private val PIECES_WITH_PRICE =
        Regex("""^(?:N\.?\s*)?(\d{1,3})\s*[xX]\s*$PRICE\s+(\d{1,4}[,.]\d{2})$""", RegexOption.IGNORE_CASE)

    fun parseWithPrice(line: String): PricedQuantity? {
        val match = PIECES_WITH_PRICE.matchEntire(line) ?: return null
        val (count, euros, cents) = match.destructured
        val quantity = pieces(count, euros, cents)
        val price = EuroAmount.parse(match.groupValues.last())
        val text = line.substring(0, match.groups[match.groupValues.lastIndex]!!.range.first).trim()
        return if (quantity != null && price != null) PricedQuantity(quantity, price, text) else null
    }

    fun isQuantityShape(description: String): Boolean = QUANTITY_SHAPE.matches(description)

    fun parse(rawLine: String): Quantity? {
        val line = rawLine.replace(TRAILING_VAT_LETTER, "")
        return parseExact(line)
    }

    private fun parseExact(line: String): Quantity? =
        PIECES_AFTER.matchEntire(line)?.destructured?.let { (euros, cents, count) -> pieces(count, euros, cents) }
            ?: PIECES_BEFORE.matchEntire(line)?.destructured?.let { (count, euros, cents) ->
                pieces(count, euros, cents)
            }
            ?: WEIGHT.matchEntire(line)?.destructured?.let { (kilos, euros, cents) -> weight(kilos, euros, cents) }

    private fun weight(
        kilos: String,
        euros: String,
        cents: String,
    ): Quantity? {
        val price = OcrText.amount(negative = false, euros, cents) ?: return null
        // "0,550" kg: three decimals, so dropping the separator gives grams.
        return Quantity.Weight(kilos.filter(Char::isDigit).toInt(), price)
    }

    private fun pieces(
        count: String,
        euros: String,
        cents: String,
    ): Quantity? {
        val price = OcrText.amount(negative = false, euros, cents) ?: return null
        val pieces = count.toInt()
        return if (pieces > 0) Quantity.Pieces(pieces, price) else null
    }
}

/** The items of a receipt and the discounts that apply to the whole receipt. */
internal data class ItemSection(
    val items: List<ParsedItem>,
    val receiptDiscounts: List<EuroAmount>,
    val unreadableReceiptDiscounts: Int,
)
