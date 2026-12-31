package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount

/**
 * Reads store, date, total and purchased items from the OCR text of an Italian supermarket receipt
 * ("documento commerciale"). Pure Kotlin and deterministic, so every real receipt in the test corpus pins its
 * behaviour.
 *
 * The receipt is read in three parts: the header (store, address, VAT number) up to the column titles, the item
 * lines, and the footer from the first total line on (totals, payment, date).
 */
object ReceiptParser {
    fun parse(text: String): ParsedReceipt = BrokenColumn.repair(parseAsRead(text))

    /** [parse] without repairing the names: enough, and much quicker, where only the amounts matter. */
    internal fun parseAsRead(text: String): ParsedReceipt {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        return WeighedRows.read(lines) ?: parseItemized(lines)
    }

    /** Only what names the shop: much quicker than [parse], for looking at every saved receipt. */
    fun header(text: String): ReceiptHeader {
        val header = headerLines(text.lines().map { it.trim() }.filter { it.isNotEmpty() })
        return ReceiptHeader(StoreFinder.find(header), VatNumber.find(header), ShopTitle.find(header))
    }

    /** The lines above the column titles or, when those could not be read, above the first price. */
    internal fun headerLines(lines: List<String>): List<String> {
        val end =
            lines.indexOfFirst(LineKind::isItemsHeader).takeIf { it >= 0 }
                ?: lines.indexOfFirst { PRICE.containsMatchIn(it) }.takeIf { it >= 0 }
                ?: lines.size
        return lines.take(minOf(end, MAX_HEADER_LINES))
    }

    /** "1,20", not part of a date or a phone number ("20.12.2026"). */
    private val PRICE = Regex("""(?<![\d.,])\d{1,4}\s?[.,]\s?\d{2}(?![\d.,/-])""")
    private const val MAX_HEADER_LINES = 15

    private fun parseItemized(lines: List<String>): ParsedReceipt {
        val itemsStart = lines.indexOfFirst(LineKind::isItemsHeader).let { if (it < 0) 0 else it + 1 }
        val footerStart =
            (itemsStart until lines.size).firstOrNull { LineKind.isFooterStart(lines[it]) } ?: lines.size
        val header = lines.subList(0, itemsStart)
        val footer = lines.subList(footerStart, lines.size)
        // The purchase date is printed in the footer or header; dates among the items are expiry dates.
        val (date, time) = DateFinder.find(footer + header + lines.subList(itemsStart, footerStart)) ?: (null to null)
        val section = ItemReader().read(lines.subList(itemsStart, footerStart))
        val total = findTotal(footer, lines.subList(0, footerStart))
        val vouchers = findVouchers(footer)
        // Its word being unreadable, the total was read as a product.
        val closing = if (total == null && vouchers.isEmpty()) section.closingAmount() else null
        return ParsedReceipt(
            store = StoreFinder.find(headerLines(lines)),
            date = date,
            time = time,
            total = total ?: closing,
            items = if (closing == null) section.items else section.items.dropLast(1),
            receiptDiscounts = section.receiptDiscounts + vouchers,
            unreadableReceiptDiscounts = section.unreadableReceiptDiscounts,
        )
    }

    /**
     * The amount of the last item when it is what all the others add up to: that is the total. With only two others
     * it could be a chance, so its text must not look like a name.
     */
    private fun ItemSection.closingAmount(): EuroAmount? {
        val last = items.lastOrNull()?.takeIf { it.discounts.isEmpty() && it.quantity == null } ?: return null
        val above = copy(items = items.dropLast(1))
        val enough = above.items.size >= if (WORD.containsMatchIn(last.description)) MIN_ABOVE_NAME else MIN_ABOVE
        val readable = unreadableReceiptDiscounts == 0 && items.all { it.price != null && it.unreadableDiscounts == 0 }
        val sum = (above.items.mapNotNull { it.paid } + receiptDiscounts).sumOf { it.cents }
        return last.price?.takeIf { enough && readable && it.cents == sum }
    }

    private val WORD = Regex("""\p{L}{4}""")
    private const val MIN_ABOVE = 2
    private const val MIN_ABOVE_NAME = 3

    /**
     * The amount next to TOTALE. When OCR misreads it ("19,60" for 19,68), the amount paid outvotes it, but only
     * when "Importo pagato" agrees with the subtotal or the electronic payment and the printed total matches none
     * of them. Cash and voucher lines never vote: they can include change or cover only part of the total.
     */
    private fun findTotal(
        footer: List<String>,
        before: List<String>,
    ): EuroAmount? {
        val paid = footer.witness(LineKind::isAmountPaid)
        val others = listOfNotNull(footer.witness(LineKind::isSubtotal), footer.witness(LineKind::isCardPayment))
        val totalRow = footer.indexOfFirst(LineKind::isTotal)
        // Only a SUBTOTALE right above the total: with a discount in between, it is not the amount to pay.
        val subtotalAbove =
            (before + footer.take(maxOf(totalRow, 0)))
                .lastOrNull()
                ?.takeIf(LineKind::isSubtotal)
                ?.let { PricedLine.of(it).price }
        // A TOTALE in the middle of a line (another receipt glued before it) is trusted only when a witness confirms
        // it: it could be "RISPARMIO TOTALE" or the other receipt's total.
        val printed =
            footer.getOrNull(totalRow)?.let {
                totalOf(it, listOfNotNull(paid, footer.witness(LineKind::isCardPayment), subtotalAbove))
            }
                ?: footer
                    .filter(LineKind::containsTotal)
                    .mapNotNull { PricedLine.of(it).price }
                    .firstOrNull { it == paid || it in others }
        val overridden = printed == null || (printed != paid && printed !in others)
        return if (overridden && paid != null && paid in others) paid else printed
    }

    /**
     * Vouchers printed after the subtotal and before the total ("BUONO SCONTO 10% ... 59,56 -5,96"): the amount
     * with a minus sign on the line, the last one if the OCR glued several lines together.
     */
    private fun findVouchers(footer: List<String>): List<EuroAmount> {
        // Up to the total, or else up to the payment: a "BUONI PASTO" used to pay is not a discount.
        val ends: List<(String) -> Boolean> =
            listOf(LineKind::isTotal, LineKind::containsTotal, LineKind::isAmountPaid, LineKind::isCardPayment)
        val end = ends.map { kind -> footer.indexOfFirst(kind) }.firstOrNull { it >= 0 } ?: 0
        return footer
            .subList(0, end)
            .filter(::isVoucher)
            .mapNotNull { line ->
                NEGATIVE_AMOUNT
                    .findAll(line)
                    .lastOrNull()
                    ?.value
                    ?.let(EuroAmount::parse)
            }
    }

    private val NEGATIVE_AMOUNT = Regex("""-\s?\d{1,4}\s?[,.]\s?\d{2}(?!\d)""")

    /**
     * The amount on the TOTALE line. On a tilted photo the next row's amount can end up on it too ("TOTALE
     * COMPLESSIVO 12,18 1,38", with the VAT below): then the one agreeing with a witness wins, the amount paid first,
     * then the card payment, then the subtotal just above.
     */
    private fun totalOf(
        line: String,
        witnesses: List<EuroAmount>,
    ): EuroAmount? {
        val amounts = AMOUNT.findAll(line).mapNotNull { EuroAmount.parse(it.value) }.toList()
        val agreed = witnesses.takeIf { amounts.size > 1 }?.firstOrNull { it in amounts }
        return agreed ?: PricedLine.of(line).price
    }

    private val AMOUNT = Regex("""(?<![\d,.])-?\d{1,6}\s?[,.]\s?\d{2}(?![\d%])""")

    private fun List<String>.witness(kind: (String) -> Boolean): EuroAmount? =
        firstOrNull(kind)?.let { PricedLine.of(it).price }
}

/** Classifies receipt lines by their keywords, tolerating OCR mistakes. */
internal object LineKind {
    private val VAT_LEGEND = Regex("""^[A-Z0-9]\s*[:=]\s*IVA\b""", RegexOption.IGNORE_CASE)

    fun isItemsHeader(line: String): Boolean {
        val words = OcrText.words(line)
        return words.any { OcrText.looksLike(it, "DESCRIZIONE") } || words == listOf("EURO")
    }

    /** "TOTALE" or "TOTALE COMPLESSIVO", but not partial totals such as "TOTALE SCONTI" or "TOTALE IVA". */
    fun isTotal(line: String): Boolean =
        totalAt(OcrText.words(line), 0) || reads(line, "TOTALE") ||
            // "SUBTOTALE COMPLESSIVO" is only a few letters away.
            (reads(line, "TOTALECOMPLESSIVO") && OcrText.words(line).first().take(SUB.length) != SUB)

    /**
     * TOTALE anywhere in a footer line. Needed when another receipt in the photo is glued to the start of the line
     * ("Gi Italia S.r.l. ... TOTALE COMPLESSIVO 19,60"); only used after [isTotal] found nothing.
     */
    fun containsTotal(line: String): Boolean {
        val words = OcrText.words(line)
        return words.indices.any { totalAt(words, it) }
    }

    private fun totalAt(
        words: List<String>,
        index: Int,
    ): Boolean {
        val word = words.getOrNull(index) ?: return false
        val qualifier = words.getOrNull(index + 1)
        return OcrText.looksLike(word, "TOTALE") &&
            PARTIAL_TOTALS.none { qualifier != null && OcrText.looksLike(qualifier, it) }
    }

    fun isSubtotal(line: String): Boolean =
        OcrText.words(line).firstOrNull()?.let { first -> SUBTOTALS.any { OcrText.looksLike(first, it) } } == true ||
            reads(line, "SUBTOTALE")

    /** "Importo pagato". */
    fun isAmountPaid(line: String): Boolean = containsPair(line, "IMPORTO", "PAGATO") || reads(line, "IMPORTOPAGATO")

    /** "Pagamento elettronico": usually the whole amount due (it only confirms "Importo pagato", never votes alone). */
    fun isCardPayment(line: String): Boolean =
        containsPair(line, "PAGAMENTO", "ELETTRONICO") ||
            (reads(line, "PAGAMENTOELETTRONICO") && "NON" !in OcrText.words(line))

    fun isFooterStart(line: String): Boolean {
        val first = OcrText.words(line).firstOrNull() ?: return false
        return VAT_LEGEND.containsMatchIn(line) ||
            FOOTER_KEYWORDS.any { OcrText.looksLike(first, it) } ||
            first in PAYMENT_WORDS ||
            FOOTER_KINDS.any { kind -> kind(line) }
    }

    /**
     * Loyalty points, card numbers and item counts printed among the items. Matched exactly on the first word,
     * because similar words are real products ("PUNTE DI ASPARAGI", "ARTICOLO REGALO").
     */
    fun isNoise(line: String): Boolean {
        val words = OcrText.words(line)
        val first = words.firstOrNull()
        // "TOT. ALTRI SCONTI 4,20": a summary, printed without a minus, of discounts already shown under each item.
        val discountSummary =
            first in DISCOUNT_SUMMARY_FIRST_WORDS && words.any { it in DISCOUNT_WORDS } && !line.contains('-')
        return first in NOISE_FIRST_WORDS || discountSummary
    }

    /** "SCONTO", "SCONTI" or "BUONO SCONTO", matched exactly: "CONTO" is not a discount. */
    fun isDiscount(line: String): Boolean = OcrText.words(line).any { it in DISCOUNT_WORDS }

    /** Long words that no product starts with: one OCR mistake is tolerated. */
    private val FOOTER_KEYWORDS = listOf("TOTALE", "TOTAL", "SUBTOTALE", "SUBTOTAL", "IMPORTO", "PAGAMENTO")

    private val FOOTER_KINDS: List<(String) -> Boolean> =
        listOf(::isTotal, ::isSubtotal, ::isAmountPaid, ::isCardPayment)

    /** Matched exactly: words one letter away are products ("PESTO" and "TESTO" for "RESTO"). */
    private val PAYMENT_WORDS = setOf("CONTANTE", "CONTANTI", "RESTO", "BANCOMAT")
    private const val SUB = "SUB"
    private val SUBTOTALS = listOf("SUBTOTALE", "SUBTOTAL")
    private val PARTIAL_TOTALS = listOf("SCONTI", "SCONTO", "RISPARMIO", "RISPARMI", "IVA", "PUNTI")
    private val NOISE_FIRST_WORDS = setOf("PUNTI", "TESSERA", "ARTICOLI")
    private val DISCOUNT_SUMMARY_FIRST_WORDS = setOf("TOT", "TOTALE")
    private val DISCOUNT_WORDS = setOf("SCONTO", "SCONTI")
}

/** Two consecutive words anywhere in the line, each allowed one OCR mistake. */
private fun containsPair(
    line: String,
    first: String,
    second: String,
): Boolean =
    OcrText.words(line).zipWithNext().any { (a, b) -> OcrText.looksLike(a, first) && OcrText.looksLike(b, second) }

/** "BUONO SCONTO" or "BUONO": a voucher on the whole receipt. */
private fun isVoucher(line: String): Boolean = OcrText.words(line).any { OcrText.looksLike(it, "BUONO") }

/**
 * The whole line up to its price is [phrase] (written without spaces), with one letter in [LETTERS_PER_MISTAKE]
 * wrong. A printer with a dead column spoils the same place of every line and splits its words ("SUBT JTALE",
 * "TOTA.E OMPLESSTVO", "Paga nento elettronico"), so that no single word can be recognised any more.
 */
private fun reads(
    line: String,
    phrase: String,
): Boolean {
    val letters = OcrText.words(PricedLine.of(line).description).joinToString("")
    return OcrText.editDistance(letters, phrase) <= phrase.length / LETTERS_PER_MISTAKE
}

private const val LETTERS_PER_MISTAKE = 4
