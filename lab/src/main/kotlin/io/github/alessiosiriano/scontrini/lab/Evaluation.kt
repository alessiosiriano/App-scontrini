package io.github.alessiosiriano.scontrini.lab

import java.text.Normalizer

/** Something that answers a [Question]: the language model, or a fake one in tests. Blocks while it works. */
fun interface Answerer {
    fun answer(question: Question): String
}

/** How the model's answer compares with what the user chose. */
enum class Verdict {
    /** Same as the user's choice. */
    RIGHT,

    /** Different from the user's choice. */
    WRONG,

    /** The model said it does not know (or its name was thrown away): the line stays as today. */
    NO_ANSWER,

    /** The user never sorted this line: the user judges. */
    TO_JUDGE,
}

/** Who wrote a name with the trained models. */
enum class NameSource { CATALOG_SURE, CATALOG, MODEL, EXPANDER }

/** What the model proposed for one line. */
data class TaskResult(
    val task: LineTask,
    /** The category picked by the model, or null for "non lo so" / not asked. */
    val category: UserCategory?,
    /** A name picked among the user's names of similar products. */
    val chosenName: String?,
    /** A name written by the model that passed [NameCheck]. */
    val writtenName: String?,
    /** A name written by the model and thrown away by [NameCheck]. */
    val rejectedName: String?,
    /** The model's answers as written, for lines that look wrong. */
    val rawAnswers: List<String>,
    val millis: Long,
    /** The classifier's best category and its probability, also when too unsure to count. */
    val guess: String? = null,
    /** Who wrote [writtenName], with the trained models. */
    val nameSource: NameSource? = null,
    /** The product catalog's best product, also when not used for the name. */
    val catalogGuess: String? = null,
) {
    val name: String? get() = chosenName ?: writtenName

    val categoryVerdict: Verdict?
        get() {
            if (!task.askCategory) return null
            val own = task.line.ownCategoryId
            return when {
                category == null -> Verdict.NO_ANSWER
                own == null -> Verdict.TO_JUDGE
                category.id == own -> Verdict.RIGHT
                else -> Verdict.WRONG
            }
        }

    val nameVerdict: Verdict?
        get() {
            if (!task.askName) return null
            val own = task.line.ownName
            val proposed = name
            return when {
                proposed == null -> Verdict.NO_ANSWER
                own == null -> Verdict.TO_JUDGE
                sameName(proposed, own) -> Verdict.RIGHT
                else -> Verdict.WRONG
            }
        }
}

/** Asks the model about one line: category first, then a known name, then a written one. */
fun LineTask.ask(
    model: Answerer,
    data: UserData,
    clock: () -> Long,
): TaskResult {
    val start = clock()
    val raw = mutableListOf<String>()

    fun ask(question: Question): String = model.answer(question).also(raw::add)

    val names = data.categories.map { it.name }
    val category =
        if (askCategory) {
            val answer = ask(Prompts.category(line.printed, line.store, names, categoryExamples))
            Prompts.number(answer, names.size)?.let { data.categories[it - 1] }
        } else {
            null
        }
    var chosen: String? = null
    var written: String? = null
    var rejected: String? = null
    if (askName) {
        if (nameCandidates.isNotEmpty()) {
            val answer = ask(Prompts.chooseName(line.printed, line.store, nameCandidates))
            chosen = Prompts.number(answer, nameCandidates.size)?.let { nameCandidates[it - 1] }
        }
        if (chosen == null) {
            val name = Prompts.name(ask(Prompts.writeName(line.printed, line.store, nameExamples)))
            // A copy of the line teaches nothing: it is no name.
            val usable = name?.takeUnless { plain(it) == plain(line.printed) }
            if (usable != null && NameCheck.isConsistent(line.printed, usable)) written = usable else rejected = usable
        }
    }
    return TaskResult(this, category, chosen, written, rejected, raw, clock() - start)
}

/** Totals shown at the top of the lab screen. */
data class Score(
    val categoryRight: Int,
    val categoryWrong: Int,
    val categoryNoAnswer: Int,
    val categoryToJudge: Int,
    val nameRight: Int,
    val nameWrong: Int,
    val nameNoAnswer: Int,
    val nameToJudge: Int,
    val namesRejected: Int,
) {
    companion object {
        fun of(results: List<TaskResult>): Score {
            val categories = results.mapNotNull { it.categoryVerdict }
            val names = results.mapNotNull { it.nameVerdict }
            return Score(
                categoryRight = categories.count { it == Verdict.RIGHT },
                categoryWrong = categories.count { it == Verdict.WRONG },
                categoryNoAnswer = categories.count { it == Verdict.NO_ANSWER },
                categoryToJudge = categories.count { it == Verdict.TO_JUDGE },
                nameRight = names.count { it == Verdict.RIGHT },
                nameWrong = names.count { it == Verdict.WRONG },
                nameNoAnswer = names.count { it == Verdict.NO_ANSWER },
                nameToJudge = names.count { it == Verdict.TO_JUDGE },
                namesRejected = results.count { it.rejectedName != null },
            )
        }
    }
}

/** Same name ignoring case, accents, punctuation, and a typo (none in short names, two in long ones). */
fun sameName(
    a: String,
    b: String,
): Boolean {
    val x = plain(a)
    val y = plain(b)
    val shorter = minOf(x.length, y.length)
    val tolerance =
        when {
            shorter >= LONG_NAME -> 2

            shorter >= MEDIUM_NAME -> 1

            // "Uova" and "Uva" are different products.
            else -> 0
        }
    return x == y || editDistance(x, y) <= tolerance
}

private const val LONG_NAME = 10
private const val MEDIUM_NAME = 5

private fun plain(text: String): String =
    Normalizer
        .normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .uppercase()
        .replace(Regex("[^A-Z0-9]+"), " ")
        .trim()

private fun editDistance(
    a: String,
    b: String,
): Int {
    var previous = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val current = IntArray(b.length + 1)
        current[0] = i
        for (j in 1..b.length) {
            val cost = if (a[i - 1] == b[j - 1]) 0 else 1
            current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
        }
        previous = current
    }
    return previous[b.length]
}
