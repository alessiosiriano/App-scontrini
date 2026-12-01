package io.github.alessiosiriano.scontrini.core.statistics

import io.github.alessiosiriano.scontrini.core.EuroAmount
import java.time.LocalDate

/** How the prices of a product are compared. */
enum class PriceUnit {
    /** Price of one piece. */
    PIECE,

    /** Price of one kilogram, for products sold by weight. */
    KILOGRAM,
}

/** The price of a product on one receipt. */
data class PricePoint(
    val receiptId: Long,
    val date: LocalDate,
    val store: String?,
    /** Price of one piece or one kilogram (see [PriceHistory.unit]), after the discounts of the lines. */
    val unitPrice: EuroAmount,
    /** Pieces bought on this receipt; for a product sold by weight, 0 (see [grams]). */
    val pieces: Int,
    /** Weight bought on this receipt, for a product sold by weight; otherwise 0. */
    val grams: Int,
    /** Whether a discount lowered the price. */
    val discounted: Boolean,
)

/** How the price of one product changed over every saved receipt. */
data class PriceHistory(
    val unit: PriceUnit,
    /** Newest first. Empty when no price could be compared. */
    val points: List<PricePoint>,
    /**
     * Purchases (receipts) left out: price or discount not readable, or sold the other way (by the piece instead of
     * by weight, or the opposite) than most purchases, so the prices cannot be compared.
     */
    val leftOut: Int,
) {
    val latest: PricePoint? get() = points.firstOrNull()

    /** The cheapest purchase; on equal prices the most recent one. */
    val lowest: PricePoint? get() = points.minByOrNull { it.unitPrice }

    val highest: PricePoint? get() = points.maxByOrNull { it.unitPrice }

    /** Average of the prices (already rounded to the cent), each purchase counting once, rounded to the cent. */
    val average: EuroAmount?
        get() =
            if (points.isEmpty()) {
                null
            } else {
                EuroAmount(roundedDivision(points.sumOf { it.unitPrice.cents }, points.size.toLong()))
            }
}

/**
 * Price history of the product with key [product] (see [productKeyOf]) over [receipts], ignoring any period. On one
 * receipt the lines of the same product count together: what was paid divided by the pieces or the weight bought.
 */
internal fun priceHistoryOf(
    receipts: List<SpendingReceipt>,
    product: String,
): PriceHistory {
    val purchases =
        receipts
            .sortedWith(compareByDescending<SpendingReceipt> { it.date }.thenByDescending { it.id })
            .mapNotNull { receipt ->
                val lines = receipt.items.filter { productKeyOf(it.name) == product }
                if (lines.isEmpty()) null else receipt to lines
            }
    val unit = unitOf(purchases.map { (_, lines) -> lines })
    val points =
        purchases.mapNotNull { (receipt, lines) -> pointOf(receipt, lines.filter { it.comparableAs(unit) }, unit) }
    return PriceHistory(unit, points, leftOut = purchases.size - points.size)
}

/**
 * The way most purchases were sold (by the piece or by weight), so that one misread quantity line does not decide
 * for the whole product; on a tie the most recent purchase decides. [purchases] must be newest first.
 */
private fun unitOf(purchases: List<List<SpendingItem>>): PriceUnit {
    val units = purchases.mapNotNull { lines -> lines.firstNotNullOfOrNull { it.readableUnit() } }
    val byKilogram = units.count { it == PriceUnit.KILOGRAM }
    val byPiece = units.size - byKilogram
    return when {
        byKilogram > byPiece -> PriceUnit.KILOGRAM
        byPiece > byKilogram -> PriceUnit.PIECE
        else -> units.firstOrNull() ?: PriceUnit.PIECE
    }
}

private fun SpendingItem.comparableAs(unit: PriceUnit): Boolean = readableUnit() == unit

/** How the price of the line can be compared, or null when it cannot (price or a discount not read, no quantity). */
private fun SpendingItem.readableUnit(): PriceUnit? =
    when {
        paid == null || unreadableDiscount -> null
        weightGrams == null -> PriceUnit.PIECE.takeIf { pieces > 0 }
        weightGrams > 0 -> PriceUnit.KILOGRAM
        else -> null
    }

private fun pointOf(
    receipt: SpendingReceipt,
    lines: List<SpendingItem>,
    unit: PriceUnit,
): PricePoint? {
    if (lines.isEmpty()) return null
    val paid = lines.sumOf { it.paid?.cents ?: 0L }
    val pieces = if (unit == PriceUnit.PIECE) lines.sumOf { it.pieces } else 0
    val grams = if (unit == PriceUnit.KILOGRAM) lines.sumOf { it.weightGrams ?: 0 } else 0
    val unitPrice =
        when (unit) {
            PriceUnit.PIECE -> roundedDivision(paid, pieces.toLong())
            PriceUnit.KILOGRAM -> roundedDivision(paid * GRAMS_PER_KG, grams.toLong())
        }
    return PricePoint(
        receiptId = receipt.id,
        date = receipt.date,
        store = receipt.store,
        unitPrice = EuroAmount(unitPrice),
        pieces = pieces,
        grams = grams,
        discounted = lines.any { it.discounted },
    )
}

/** [dividend] / [divisor] rounded half away from zero; [divisor] must be positive. */
private fun roundedDivision(
    dividend: Long,
    divisor: Long,
): Long {
    val half = divisor / 2
    return if (dividend >= 0) (dividend + half) / divisor else -((-dividend + half) / divisor)
}

private const val GRAMS_PER_KG = 1000L
