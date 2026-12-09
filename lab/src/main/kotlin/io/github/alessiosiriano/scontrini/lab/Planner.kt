package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.Categorizer
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import io.github.alessiosiriano.scontrini.core.category.ProductRule

/** A line the model is asked about, with everything the app knows today and the candidates it offers. */
data class LineTask(
    val line: RealLine,
    /** What the receipts app would show today, without the user's own choice on this product. */
    val todayCategory: UserCategory?,
    val todayName: String?,
    /** Name of the category the user chose on this line, if any. */
    val ownCategoryName: String?,
    val askCategory: Boolean,
    val askName: Boolean,
    /** Names the user gave to similar products: the model may pick one of them. */
    val nameCandidates: List<String>,
    val categoryExamples: List<Example>,
    val nameExamples: List<Example>,
) {
    /** The user sorted this line: the model's answer can be checked against it. */
    val hasUserAnswer: Boolean get() = line.ownName != null || line.ownCategoryId != null
}

/**
 * Chooses the lines the model would work on in the receipts app: those the app cannot sort today (category "Da
 * assegnare", or an abbreviated name never corrected).
 *
 * Lines the user sorted are replayed as if the user had never touched that product ("leave one out"): the app's
 * answer is computed without the user's corrections of that exact text, the model answers, and its answer is
 * compared with what the user chose. Lines the user never sorted are asked as they are, for the user to judge.
 */
object Planner {
    private const val MAX_CANDIDATES = 5
    private const val MAX_EXAMPLES = 3
    private const val PREFIX = 3
    private const val MIN_WORD = 3
    private const val VOWELS = "AEIOU"

    fun plan(data: UserData): List<LineTask> {
        val everything = Categorizer(data.rules)
        return data.lines
            .filter { ProductKey.of(it.printed).value.isNotEmpty() }
            // One task per product and store: the user's own answer wins over a line left to the app.
            .sortedByDescending { it.ownName != null || it.ownCategoryId != null }
            .distinctBy { ProductKey.of(it.printed) to it.store?.lowercase() }
            .mapNotNull { line -> task(line, data, everything) }
    }

    private fun task(
        line: RealLine,
        data: UserData,
        everything: Categorizer,
    ): LineTask? {
        val key = ProductKey.of(line.printed)
        val sorted = line.ownName != null || line.ownCategoryId != null
        val rules = if (sorted) data.rules.filter { it.key != key } else data.rules
        val categorizer = if (sorted) Categorizer(rules) else everything
        val classification = categorizer.classify(line.printed, line.store)
        val today = data.categoryOf(classification.category)
        val askCategory = today == null
        val askName = classification.name == null && looksAbbreviated(line.printed)
        if (!askCategory && !askName) return null
        val similar = rules.map { it to similarity(it.key, key) }.filter { it.second > 0 }
        return LineTask(
            line = line,
            todayCategory = today,
            todayName = classification.name,
            ownCategoryName = data.category(line.ownCategoryId)?.name,
            askCategory = askCategory,
            askName = askName,
            nameCandidates =
                similar
                    .filter { it.first.name != null }
                    .ranked()
                    .mapNotNull { it.name }
                    .distinct()
                    .take(MAX_CANDIDATES),
            categoryExamples =
                similar
                    .ranked()
                    .mapNotNull { rule -> data.category(rule.categoryId)?.let { Example(rule.key.value, it.name) } }
                    .take(MAX_EXAMPLES),
            nameExamples = nameExamples(similar, rules),
        )
    }

    /** Names of similar products first; the newest names fill up, to show how the user writes them. */
    private fun nameExamples(
        similar: List<Pair<ProductRule, Int>>,
        rules: List<ProductRule>,
    ): List<Example> {
        val close = similar.ranked()
        val newest = rules.sortedByDescending { it.updatedAtEpochMs }
        return (close + newest)
            .distinctBy { it.key }
            .mapNotNull { rule -> rule.name?.let { Example(rule.key.value, it) } }
            .take(MAX_EXAMPLES)
    }

    private fun List<Pair<ProductRule, Int>>.ranked(): List<ProductRule> =
        sortedWith(
            compareByDescending<Pair<ProductRule, Int>> { it.second }.thenByDescending { it.first.updatedAtEpochMs },
        ).map { it.first }

    /** How many words of [line] start like a word of [other] (first three letters), ignoring short words. */
    fun similarity(
        other: ProductKey,
        line: ProductKey,
    ): Int {
        val starts =
            other.words
                .filter { it.length >= MIN_WORD }
                .map { it.take(PREFIX) }
                .toSet()
        return line.words.count { it.length >= MIN_WORD && it.take(PREFIX) in starts }
    }

    /** A dot inside a word ("MOZZ.FDL") or a word of three letters or more without vowels ("PZZ"). */
    fun looksAbbreviated(printed: String): Boolean {
        val trimmed = printed.trim()
        if (ABBREVIATION_DOT.containsMatchIn(trimmed)) return true
        return trimmed.split(' ').any { word ->
            val letters = word.filter { it.isLetter() }.uppercase()
            letters.length >= MIN_WORD && letters.none { it in VOWELS }
        }
    }

    private val ABBREVIATION_DOT = Regex("[A-Za-z]\\.[A-Za-z]|[A-Za-z]\\.(\\s|$)")
}
