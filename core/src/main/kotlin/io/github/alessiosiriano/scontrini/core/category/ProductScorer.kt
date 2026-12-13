package io.github.alessiosiriano.scontrini.core.category

import kotlin.math.ln

internal const val MIN_LONG_TOKEN = 3
internal const val MIN_SKELETON = 3
internal const val VOWELS = "AEIOU"

private const val MAX_SKIP = 2
private const val RARE_IN_NAMES = 10
private const val LONG_SINGLE = 5
private const val UNMATCHED_COST = 1.0
private const val SHORT_UNMATCHED_COST = 0.3
private const val MIN_LOOSE = 5
private const val SKIP_COST = 0.4
private const val EXACT_BONUS = 0.15
private const val TAIL_COST = 0.03
private const val MAX_TAIL = 10
private const val POPULARITY = 0.05
private const val MORE_WORDS = 1
private const val EXTRA_COST = 1.5
private const val LOOSE_COST = 0.3

/** A word of a name held by at most this many names, next to a far more common spelling, is a typo ("grigliatp"). */
private const val RARE_SPELLING = 2
private const val COMMON_SPELLING = 20
private const val MIN_RESPELL = 5
private const val JOINING_EXTRA_COST = 0.1
private const val MAX_EXTRA = 1

/** A word printed on the line but missing from a product's name may be left out only if names seldom hold it. */
private const val EXTRA_MAX_IN_NAMES = 300
private val QUANTITY = Regex("[0-9]+(?:G|GR|KG|ML|CL|L|LT|PZ|X)")
internal val JOINING =
    setOf("DI", "DA", "DEL", "DELLA", "DELLE", "DEI", "AL", "ALLA", "ALLE", "AI", "A", "E", "CON", "IN", "IL", "LA")

/**
 * A product that fits a line: its readable name (worked out only when asked), its category, its score, and whether
 * printed words are missing.
 */
internal class Scored(
    private val readableName: Lazy<String>,
    val category: DefaultCategory?,
    val score: Double,
    val gaps: Boolean,
    /** A word of the line was left out of the product. */
    val extra: Boolean = false,
) {
    val name: String by readableName
}

/**
 * Scores how well a product of [ProductCatalog] fits the words of a receipt line. [nameCounts] and [brandCounts] say
 * how many names and brands of the catalog hold each plain word.
 */
internal class ProductScorer(
    private val nameCounts: Map<String, Int>,
    private val brandCounts: Map<String, Int>,
) {
    /** How the words of a line fall on the words of a product. */
    private class Alignment {
        var position = 0
        var brandUsed = false
        var brandFirst = false
        var lineBrand: String? = null
        var nameMatched = 0
        var joiningMatched = 0
        var shortUnmatched = 0
        var skipped = 0
        var exact = 0

        /** Words read with one letter wrong ("FILETTO" for "filetti"): a whole word fitting is better. */
        var loose = 0
        var firstName = -1
        var lastName = -1
        var longest = 0

        /** Words of the line in no word of the product: small joining words, or one word names seldom hold. */
        var extra = 0
        var joiningExtra = 0

        /** The brand word the previous token was put on, or -1: a brand printed whole spans several tokens. */
        var lastBrand = -1

        /**
         * Whether enough of the line fits: two words of the name, or one with a joining word read in place ("FIOR DI"
         * cut before "latte"), or one strong word alone.
         */
        fun enough(): Boolean {
            val words = nameMatched - joiningMatched
            return words >= 2 || (words == 1 && extra == 0 && (joiningMatched > 0 || (lineBrand == null && strong())))
        }

        /** One word of the name is enough only when it is whole, a long start ("PAGNOTT"), or comes with the brand. */
        private fun strong(): Boolean = exact > 0 || longest >= LONG_SINGLE || brandUsed

        /** Words placed, less what the way they were placed costs. */
        fun points(): Double =
            nameMatched + (if (brandUsed) 1 else 0) - (if (lineBrand != null) UNMATCHED_COST else 0.0) -
                SHORT_UNMATCHED_COST * shortUnmatched - SKIP_COST * skipped + EXACT_BONUS * exact -
                EXTRA_COST * extra - JOINING_EXTRA_COST * joiningExtra - LOOSE_COST * loose
    }

    /**
     * How well [entry] fits [tokens]: every token should be a word of the name, in order, or of the brand, anywhere.
     * Words of the name skipped between them cost (the receipt prints them all), small joining words do not. Only the
     * first word may fit nothing, when it may be a brand the databases do not know ("R CONSILIA MAISENZA RIS").
     * [cut] says the line fills the receipt's name field, so words may be missing at its end.
     */
    fun score(
        entry: ProductCatalog.Entry,
        tokens: List<NameExpander.Token>,
        cut: Boolean,
        unknown: Set<String> = emptySet(),
    ): Scored? {
        val at = Alignment()
        val fitted =
            tokens.withIndex().all { (index, token) ->
                val brandBefore = at.lastBrand
                val placed =
                    continuesBrand(entry, token.text, at) ||
                        onName(entry, token.text, at) ||
                        onBrand(entry, token, last = index == tokens.lastIndex, at) ||
                        unplaced(token, first = index == 0, token.text in unknown, at)
                // A brand printed whole stays together: any other word ends it.
                if (at.lastBrand == brandBefore) at.lastBrand = -1
                placed
            }
        if (!fitted || !at.enough() || at.shortUnmatched * 2 >= tokens.size) return null
        val tail = entry.nameWords.size - at.lastName - 1
        val score = at.points() - TAIL_COST * minOf(tail, MAX_TAIL) + POPULARITY * ln(entry.count.toDouble())
        val name = lazy { readable(entry, at, if (cut) MORE_WORDS else 0) }
        return Scored(name, entry.category, score / tokens.size, at.skipped > 0, at.extra > 0)
    }

    /**
     * Puts [text] on the next word of the name it stands for, or reads it as the end of the word just read, printed
     * apart ("TORT.INI"). False when neither.
     */
    private fun onName(
        entry: ProductCatalog.Entry,
        text: String,
        at: Alignment,
    ): Boolean {
        val ahead = nextFitting(entry, at.position, text)
        if (ahead != null) {
            at.skipped += (at.position until ahead).count { entry.nameWords[it].plain !in JOINING }
            if (entry.nameWords[ahead].plain == text) at.exact++
            if (!fits(text, entry.nameWords[ahead].plain)) at.loose++
            if (text in JOINING) at.joiningMatched++
            if (at.firstName < 0) at.firstName = ahead
            at.lastName = ahead
            at.position = ahead + 1
            at.nameMatched++
            at.longest = maxOf(at.longest, text.length)
        }
        val previous = entry.nameWords.getOrNull(at.lastName)?.plain
        val tail = previous != null && text.length > 1 && previous.length > text.length && previous.endsWith(text)
        return ahead != null || tail
    }

    /**
     * Puts [token] on a word of the brand. A brand is read only whole, or shortened with a dot or at the end: "FIORI"
     * is not "Fiorital"; never from an initial ("G.CUB").
     */
    private fun onBrand(
        entry: ProductCatalog.Entry,
        token: NameExpander.Token,
        last: Boolean,
        at: Alignment,
    ): Boolean {
        val text = token.text
        val loose = token.shortened || last
        val brand =
            if (at.brandUsed || text.length == 1) {
                null
            } else {
                entry.brandWords.indexOfFirst { it.plain == text || (loose && fits(text, it.plain)) }.takeIf { it >= 0 }
            }
        if (brand != null) {
            if (!at.brandUsed) at.brandFirst = at.nameMatched == 0
            at.brandUsed = true
            at.lastBrand = brand
            if (entry.brandWords[brand].plain == text) at.exact++
        }
        return brand != null
    }

    /** "MULINO BIANCO": [text] is the next word of the brand the previous token began. */
    private fun continuesBrand(
        entry: ProductCatalog.Entry,
        text: String,
        at: Alignment,
    ): Boolean {
        val next = at.lastBrand + 1
        val continues = at.lastBrand >= 0 && next < entry.brandWords.size && entry.brandWords[next].plain == text
        if (continues) at.lastBrand = next
        return continues
    }

    /**
     * Whether [token], which fits no word of the product, may stay out of it: a short leftover, an unknown brand, a
     * joining word, or one word that names seldom hold.
     */
    private fun unplaced(
        token: NameExpander.Token,
        first: Boolean,
        unknown: Boolean,
        at: Alignment,
    ): Boolean =
        when {
            token.text.length < MIN_LONG_TOKEN -> {
                at.shortUnmatched++
                true
            }

            first && looksLikeBrand(token.text) -> {
                at.lineBrand = token.text
                true
            }

            // "SALE FINO IODATO CON": a joining word the name does not have.
            token.text in JOINING -> {
                at.joiningExtra++
                true
            }

            // "VALDO PROSECCO MARCA": a word the product's name leaves out, but not one that names another
            // product ("LENTICCHIE PANE GIGANTI" is not lentils).
            !first && at.extra < MAX_EXTRA && mayLeaveOut(token.text, unknown) -> {
                at.extra++
                true
            }

            else -> {
                false
            }
        }

    /**
     * A whole word that names seldom hold ("MARCA", "UHT"), or a word the catalog cannot read at all. Not the start
     * of a known word ("SUPERFI" may be what tells "superfino" from "carnaroli").
     */
    private fun mayLeaveOut(
        text: String,
        unknown: Boolean,
    ): Boolean {
        val inNames = nameCounts[text]
        return if (inNames != null) inNames < EXTRA_MAX_IN_NAMES else text !in brandCounts && unknown
    }

    /** A word seldom in names, or as often in brands: "CONSILIA" may be a brand, "PANE" is not. */
    private fun looksLikeBrand(text: String): Boolean {
        val inNames = nameCounts[text] ?: 0
        return inNames < RARE_IN_NAMES || (brandCounts[text] ?: 0) * 2 >= inNames
    }

    /**
     * The first word of the name from [position] on that [token] stands for, skipping at most [MAX_SKIP] words that
     * are not small joining words.
     */
    private fun nextFitting(
        entry: ProductCatalog.Entry,
        position: Int,
        token: String,
    ): Int? {
        var skipped = 0
        var found: Int? = null
        var index = position
        while (found == null && index < entry.nameWords.size && skipped <= MAX_SKIP) {
            val word = entry.nameWords[index].plain
            if (fits(token, word) || looselyFits(token, word)) found = index
            if (word !in JOINING) skipped++
            index++
        }
        return found
    }

    /**
     * The name from its first word on the line to its last one and [moreWords] more, without weights; the brand where
     * the line has it, the database's or the line's own.
     */
    private fun readable(
        entry: ProductCatalog.Entry,
        at: Alignment,
        moreWords: Int,
    ): String {
        val end = endOfName(entry, at.firstName, at.lastName, moreWords)
        val name =
            entry.name
                .substring(entry.nameWords[at.firstName].start, entry.nameWords[end].end)
                .let(::tidyCase)
                .let { respelled(it, nameCounts) }
                .let(::sentenceCase)
        val brand =
            when {
                at.brandUsed -> tidyCase(entry.brand.substringBefore(',').trim())
                else -> at.lineBrand.orEmpty().lowercase()
            }
        val joined =
            when {
                brand.isEmpty() -> name
                at.brandFirst || at.lineBrand != null -> "$brand ${name.replaceFirstChar { it.lowercase() }}"
                else -> "$name $brand"
            }
        return joined.replaceFirstChar { it.uppercase() }
    }

    /** The last word to show: small joining words and [moreWords] more the receipt had no room for, up to a weight. */
    private fun endOfName(
        entry: ProductCatalog.Entry,
        firstName: Int,
        lastName: Int,
        moreWords: Int,
    ): Int {
        var end = lastName
        var more = 0
        while (end + 1 < entry.nameWords.size && more <= moreWords) {
            val next = entry.nameWords[end + 1].plain
            val joining = next in JOINING
            val weight = QUANTITY.matches(next) || next.none(Char::isLetter)
            if (weight || (!joining && more == moreWords)) break
            if (!joining) more++
            end++
        }
        while (end > lastName && entry.nameWords[end].plain in JOINING) end--
        // Nor a single letter left before a number ("Spaghetti n.5" -> "Spaghetti"; "Vitamina C" stays).
        while (end > firstName && entry.nameWords[end].plain.length == 1 &&
            entry.nameWords
                .getOrNull(end + 1)
                ?.plain
                ?.any(Char::isDigit) == true
        ) {
            end--
        }
        return end
    }
}

/** A word of the line stands for a word of a name when it is the word, its start, or its consonants. */
internal fun fits(
    token: String,
    word: String,
): Boolean =
    word.startsWith(token) ||
        (
            token.length >= MIN_SKELETON &&
                token.none { it in VOWELS } &&
                word.first() == token.first() &&
                consonants(word).startsWith(token)
        )

/** A long word misread by one letter ("RUIUTIL" for "RIUTIL..."): the start of the word, one edit away. */
private fun looselyFits(
    token: String,
    word: String,
): Boolean =
    token.length >= MIN_LOOSE &&
        word.first() == token.first() &&
        (-1..1).any { delta ->
            val length = token.length + delta
            length <= word.length && oneEdit(token, word.substring(0, length))
        }

private fun oneEdit(
    first: String,
    second: String,
): Boolean {
    val (short, long) = if (first.length <= second.length) first to second else second to first
    var i = 0
    while (i < short.length && short[i] == long[i]) i++
    return when {
        long.length - short.length > 1 -> false
        i == short.length -> true
        short.length == long.length -> short.substring(i + 1) == long.substring(i + 1)
        else -> short.substring(i) == long.substring(i + 1)
    }
}

/** [text] with words the databases misspelled put right: "grigliatp" -> "grigliato". */
internal fun respelled(
    text: String,
    nameCounts: Map<String, Int>,
): String =
    WORD_IN_TEXT.replace(text) { found ->
        val word = found.value
        val plain = NameExpander.plain(word)
        val own = nameCounts[plain] ?: 0
        val better =
            if (word.length >= MIN_RESPELL && own <= RARE_SPELLING) {
                oneEditAway(plain).maxByOrNull { nameCounts[it] ?: 0 }?.takeIf {
                    (nameCounts[it] ?: 0) >= maxOf(COMMON_SPELLING, COMMON_SPELLING * own)
                }
            } else {
                null
            }
        when {
            better == null -> word
            word.first().isUpperCase() -> better.lowercase().replaceFirstChar { it.uppercase() }
            else -> better.lowercase()
        }
    }

/** Every word one letter changed, added or taken away from [plain] (capitals without accents). */
private fun oneEditAway(plain: String): Sequence<String> =
    sequence {
        for (i in plain.indices) yield(plain.removeRange(i, i + 1))
        for (i in 0..plain.length) {
            for (letter in 'A'..'Z') {
                yield(plain.substring(0, i) + letter + plain.substring(i))
                if (i < plain.length && plain[i] != letter) {
                    yield(plain.substring(0, i) + letter + plain.substring(i + 1))
                }
            }
        }
    }

internal fun consonants(word: String): String = word.filter { it !in VOWELS }

/**
 * Lower case for a name written all in capitals; "FRoSTA" (capitals with a stray small letter, as some brands write
 * themselves) becomes "Frosta". "McVitie's" and "UHT" stay.
 */
private fun tidyCase(text: String): String =
    if (text.none { it.isLowerCase() }) {
        text.lowercase()
    } else {
        WORD_IN_TEXT.replace(text) { found ->
            val word = found.value
            val shouting =
                word.length > 2 && word.count { it.isUpperCase() } > word.count { it.isLowerCase() } &&
                    word.any { it.isLowerCase() }
            if (shouting) word.lowercase().replaceFirstChar { it.uppercase() } else word
        }
    }

private val WORD_IN_TEXT = Regex("\\p{L}+")

/** "Pane Bianco a Fette" -> "Pane bianco a fette": words in title case after the first; "UHT" stays. */
private fun sentenceCase(text: String): String =
    text
        .split(' ')
        .mapIndexed { index, word ->
            val title = word.length > 1 && word[0].isUpperCase() && word.drop(1).none { it.isUpperCase() }
            if (index > 0 && title) word.lowercase() else word
        }.joinToString(" ")
