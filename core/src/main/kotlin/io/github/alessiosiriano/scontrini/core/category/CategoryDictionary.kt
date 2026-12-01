package io.github.alessiosiriano.scontrini.core.category

/**
 * First guess of a product's category from the words on the receipt, used until the user corrects it.
 *
 * The entries live in the resource file `scontrini-category-dictionary.txt`, one section per
 * [DefaultCategory.key]. Each entry is a word stem ("MOZZ" matches "MOZZARELLA" and "MOZZ.FDL") or a phrase of
 * stems on consecutive words ("CARTA IGIEN"). An entry ending with `=` must be the whole word ("TE=" is tea, not
 * "TERMOS"). Entries starting with `*` win wherever they appear ("PISELLI SURG." is frozen, "BOCCONCINI GATTO" is
 * pet food); otherwise the first word that matches decides, because Italian product names start with the product
 * ("PASSATA DI POMODORO" is pantry, not vegetables). Brands (`~`) count only when no product word is known. On
 * the same word the longest entry wins ("PANETTONE" over "PANE").
 */
object CategoryDictionary {
    // Absolute path: the class may be renamed by the APK optimizer, the resource file is not.
    private const val RESOURCE = "/scontrini-category-dictionary.txt"

    private val entries: List<Entry> = load()
    private val anywhereEntries = entries.filter { it.kind == Kind.ANYWHERE }
    private val productEntries = entries.filter { it.kind == Kind.PRODUCT }
    private val brandEntries = entries.filter { it.kind == Kind.BRAND }

    /** Every dictionary entry with its category, for tests that check the dictionary itself. */
    internal val allEntries: List<Pair<String, DefaultCategory>> = entries.map { it.text to it.category }

    private fun load(): List<Entry> {
        val text =
            checkNotNull(CategoryDictionary::class.java.getResource(RESOURCE)) { "Missing $RESOURCE" }.readText()
        var category: DefaultCategory? = null
        val result = mutableListOf<Entry>()
        text.lineSequence().map(String::trim).filter { it.isNotEmpty() && !it.startsWith('#') }.forEach { line ->
            if (line.startsWith('[')) {
                val key = line.removeSurrounding("[", "]")
                category = checkNotNull(DefaultCategory.ofKey(key)) { "Unknown category '$key' in $RESOURCE" }
            } else {
                val current = checkNotNull(category) { "Entries before the first category in $RESOURCE" }
                line.split(',').map(String::trim).filter(String::isNotEmpty).forEach {
                    result += Entry.parse(it, current)
                }
            }
        }
        return result
    }

    /** The category the words of [key] suggest, or `null` when no word is known. */
    fun categoryOf(key: ProductKey): DefaultCategory? =
        productCategoryOf(key) ?: bestAt(key.words, brandEntries, firstOnly = true)

    /** Like [categoryOf], from the words that name a product only: brands are left out. */
    fun productCategoryOf(key: ProductKey): DefaultCategory? {
        val words = key.words
        return bestAt(words, anywhereEntries, firstOnly = false)
            ?: bestAt(words, productEntries, firstOnly = true)
    }

    /**
     * With [firstOnly], the longest entry at the first word position where any entry matches; otherwise the longest
     * entry anywhere.
     */
    private fun bestAt(
        words: List<String>,
        candidates: List<Entry>,
        firstOnly: Boolean,
    ): DefaultCategory? {
        var best: Entry? = null
        for (position in words.indices) {
            val atPosition = candidates.filter { it.matchesAt(words, position) }.maxByOrNull { it.length }
            if (atPosition != null && (best == null || atPosition.length > best.length)) best = atPosition
            if (firstOnly && best != null) break
        }
        return best?.category
    }

    private class Entry(
        val text: String,
        val category: DefaultCategory,
        val kind: Kind,
        private val stems: List<Stem>,
    ) {
        /** Letters matched: longer entries are more specific. */
        val length: Int = stems.sumOf { it.text.length }

        fun matchesAt(
            words: List<String>,
            position: Int,
        ): Boolean =
            position + stems.size <= words.size &&
                stems.withIndex().all { (offset, stem) -> stem.matches(words[position + offset]) }

        companion object {
            fun parse(
                text: String,
                category: DefaultCategory,
            ): Entry {
                val kind =
                    when (text.first()) {
                        '*' -> Kind.ANYWHERE
                        '~' -> Kind.BRAND
                        else -> Kind.PRODUCT
                    }
                val stems = text.trimStart('*', '~').split(' ').map(Stem::parse)
                return Entry(text, category, kind, stems)
            }
        }
    }

    private enum class Kind {
        /** Decides wherever it appears in the name. */
        ANYWHERE,

        /** Decides when it is the first known word. */
        PRODUCT,

        /** A brand: decides only when no product word is known ("BARILLA PESTO" is pantry). */
        BRAND,
    }

    private class Stem(
        val text: String,
        private val wholeWord: Boolean,
    ) {
        fun matches(word: String): Boolean = if (wholeWord) word == text else word.startsWith(text)

        companion object {
            fun parse(text: String): Stem = Stem(text.removeSuffix("="), wholeWord = text.endsWith('='))
        }
    }
}
