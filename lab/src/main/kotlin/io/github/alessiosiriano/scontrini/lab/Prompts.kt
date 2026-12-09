package io.github.alessiosiriano.scontrini.lab

/** One question for the model: the text, and the only answers the model is allowed to give. */
data class Question(
    val text: String,
    /** A regular expression the whole answer must match (the engine enforces it while the model writes). */
    val answerPattern: String,
    val maxAnswerTokens: Int,
)

/** A product line already sorted by the user, shown to the model as an example. */
data class Example(
    val printed: String,
    val answer: String,
)

/**
 * The questions sent to the model and how its answers are read. The model never writes a category: it picks a number
 * from the user's own list, and it picks a known product by number before it may write a name. Pure Kotlin, tested.
 */
object Prompts {
    private const val NUMBER_PATTERN = "[0-9]{1,2}"
    private const val NUMBER_TOKENS = 4
    private const val NAME_PATTERN = "[^\\n\"]{1,60}"
    private const val NAME_TOKENS = 40
    private const val MAX_NAME_LENGTH = 60

    private const val INTRO =
        "Lavori sugli scontrini dei supermercati italiani. Le righe sono abbreviate e a volte lette male da un " +
            "lettore automatico (lettere scambiate, per esempio F al posto di E, 0 al posto di O)."

    fun category(
        printed: String,
        store: String?,
        categories: List<String>,
        examples: List<Example>,
    ): Question =
        Question(
            text =
                buildString {
                    appendLine(INTRO)
                    appendLine()
                    appendLine("Riga dello scontrino: \"${printed.trim()}\"")
                    if (store != null) appendLine("Negozio: $store")
                    appendExamples("Prodotti simili già sistemati dall'utente:", examples)
                    appendLine()
                    appendLine("In quale categoria va questo prodotto? Rispondi solo con il numero.")
                    categories.forEachIndexed { index, name -> appendLine("${index + 1}. $name") }
                    append("0. Non lo so")
                },
            answerPattern = NUMBER_PATTERN,
            maxAnswerTokens = NUMBER_TOKENS,
        )

    fun chooseName(
        printed: String,
        store: String?,
        candidates: List<String>,
    ): Question =
        Question(
            text =
                buildString {
                    appendLine(INTRO)
                    appendLine()
                    appendLine("Riga dello scontrino: \"${printed.trim()}\"")
                    if (store != null) appendLine("Negozio: $store")
                    appendLine()
                    appendLine("Quale di questi prodotti è lo stesso della riga? Rispondi solo con il numero.")
                    candidates.forEachIndexed { index, name -> appendLine("${index + 1}. $name") }
                    append("0. Nessuno di questi")
                },
            answerPattern = NUMBER_PATTERN,
            maxAnswerTokens = NUMBER_TOKENS,
        )

    fun writeName(
        printed: String,
        store: String?,
        examples: List<Example>,
    ): Question =
        Question(
            text =
                buildString {
                    appendLine(INTRO)
                    appendLine()
                    appendLine("Riga dello scontrino: \"${printed.trim()}\"")
                    if (store != null) appendLine("Negozio: $store")
                    appendExamples("Come l'utente ha scritto altri prodotti:", examples)
                    appendLine()
                    appendLine(
                        "Scrivi il nome del prodotto per esteso, in italiano, sciogliendo le abbreviazioni e " +
                            "correggendo le lettere lette male. Non aggiungere marche, gusti o parole che la riga " +
                            "non contiene. Rispondi solo con il nome.",
                    )
                },
            answerPattern = NAME_PATTERN,
            maxAnswerTokens = NAME_TOKENS,
        )

    /** The number picked from a list of [size] entries, or null for "0", an unreadable or out-of-range answer. */
    fun number(
        answer: String,
        size: Int,
    ): Int? =
        NUMBER
            .find(answer)
            ?.value
            ?.toIntOrNull()
            ?.takeIf { it in 1..size }

    /** The written name, or null when the answer has none. */
    fun name(answer: String): String? =
        answer
            .lineSequence()
            .map {
                it
                    .trim()
                    .replace(LABEL, "")
                    .trim('"', '*', '.')
                    .trim()
            }.firstOrNull { it.isNotEmpty() }
            ?.takeIf { it.length <= MAX_NAME_LENGTH }

    private fun StringBuilder.appendExamples(
        title: String,
        examples: List<Example>,
    ) {
        if (examples.isEmpty()) return
        appendLine(title)
        examples.forEach { appendLine("- \"${it.printed}\" → ${it.answer}") }
    }

    private val NUMBER = Regex("[0-9]+")

    /** "Nome: Mozzarella" written when the answer is not bound to the format. */
    private val LABEL = Regex("^\\p{L}+:\\s*")
}
