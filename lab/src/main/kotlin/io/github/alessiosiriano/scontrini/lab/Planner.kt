package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.Categorizer
import io.github.alessiosiriano.scontrini.core.category.CategoryChoice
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
        val sortedKeys =
            data.lines
                .filter { it.isSorted }
                .map { ProductKey.of(it.printed) }
                .toSet()
        return data.lines
            .filter { ProductKey.of(it.printed).value.isNotEmpty() }
            .filter { it.isSorted || ProductKey.of(it.printed) !in sortedKeys }
            // One task per product (and store, for lines to judge): a product the user sorted is only asked as sorted,
            // and counts once in the score even when bought at two stores.
            .distinctBy { ProductKey.of(it.printed) to if (it.isSorted) null else it.store?.lowercase() }
            .mapNotNull { line -> task(line, data, everything) }
    }

    private fun task(
        line: RealLine,
        data: UserData,
        everything: Categorizer,
    ): LineTask? {
        val key = ProductKey.of(line.printed)
        val sorted = line.isSorted
        // The receipts app finds a correction also on the same text read a little differently: all of them go.
        val rules = if (sorted) data.rules.filterNot { sameProduct(it, line) } else data.rules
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
                    // Only names the line could be an abbreviation of: a small model picks a wrong product otherwise.
                    .filter { NameCheck.isConsistent(line.printed, it) }
                    .take(MAX_CANDIDATES),
            categoryExamples =
                similar
                    .ranked()
                    .mapNotNull { rule -> data.category(rule.categoryId)?.let { Example(rule.key.value, it.name) } }
                    .take(MAX_EXAMPLES),
            nameExamples = nameExamples(similar),
        )
    }

    /**
     * Names the user gave to similar products, when they really spell out the receipt's text. Unrelated examples are
     * left out: in the Laboratorio 2 test a small model copied them instead of reading the line.
     */
    private fun nameExamples(similar: List<Pair<ProductRule, Int>>): List<Example> =
        similar
            .ranked()
            .distinctBy { it.key }
            .mapNotNull { rule -> rule.name?.let { Example(rule.key.value, it) } }
            .filter { NameCheck.words(it.answer) != NameCheck.words(it.printed) }
            // Saved texts read digits as letters ("125G" is "I SG"): short words are left out of the check.
            .filter {
                NameCheck.isConsistent(
                    it.printed
                        .split(' ')
                        .filter { word ->
                            word.length > 2
                        }.joinToString(" "),
                    it.answer,
                )
            }.take(MAX_EXAMPLES)

    private fun List<Pair<ProductRule, Int>>.ranked(): List<ProductRule> =
        sortedWith(
            compareByDescending<Pair<ProductRule, Int>> { it.second }.thenByDescending { it.first.updatedAtEpochMs },
        ).map { it.first }

    /** Whether the receipts app would apply [rule] to [line]: same text, or the same text read differently. */
    private fun sameProduct(
        rule: ProductRule,
        line: RealLine,
    ): Boolean {
        if (rule.key == ProductKey.of(line.printed)) return true
        val found = Categorizer(listOf(rule)).classify(line.printed, line.store)
        return found.name != null || found.category is CategoryChoice.Learned
    }

    private val RealLine.isSorted: Boolean get() = ownName != null || ownCategoryId != null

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
