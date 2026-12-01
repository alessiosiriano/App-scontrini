package io.github.alessiosiriano.scontrini.lab

/** What the model proposes for one receipt line. */
data class Suggestion(
    /** Readable product name, or null when the answer had none. */
    val name: String?,
    /** One of the user's categories, or null when the answer named none of them. */
    val category: String?,
)

/** The text sent to the model and how its answer is read. Pure Kotlin, tested. */
object LabPrompt {
    private const val MAX_NAME_LENGTH = 60

    fun build(
        line: String,
        store: String?,
        categories: List<String>,
    ): String =
        buildString {
            appendLine("Correggi una riga di uno scontrino di un supermercato italiano, letta da un OCR che a volte")
            appendLine("sbaglia le lettere. Scrivi il nome del prodotto per esteso, correggendo le lettere sbagliate")
            appendLine("e sciogliendo le abbreviazioni, senza inventare marche o prodotti che la riga non dice.")
            appendLine("Scegli la categoria solo da questo elenco: ${categories.joinToString("; ")}.")
            appendLine("Rispondi con una sola riga nel formato: NOME | CATEGORIA")
            appendLine()
            appendLine("Riga: LAT.PS GRAN 1L")
            appendLine("Latte parzialmente scremato Granarolo 1 L | ${categories.example(DAIRY)}")
            appendLine("Riga: MOZZARFLLA S.LUCIA 125G")
            appendLine("Mozzarella Santa Lucia 125 g | ${categories.example(DAIRY)}")
            appendLine("Riga: DET.PIATTI SVELTO")
            appendLine("Detersivo piatti Svelto | ${categories.example(HOUSEHOLD)}")
            appendLine()
            if (store != null) appendLine("Negozio: $store")
            append("Riga: ").append(line.trim())
        }

    /**
     * Reads the first "NAME | CATEGORY" line of [answer]. A category not in [categories] (ignoring case) is dropped,
     * so the model can never invent one; an over-long or empty name is dropped too. Null when nothing is usable.
     */
    fun parse(
        answer: String,
        categories: List<String>,
    ): Suggestion? {
        val line = answer.lineSequence().map { it.trim() }.firstOrNull { '|' in it } ?: return null
        val name =
            line
                .substringBefore('|')
                .removePrefix("Riga:")
                .trim()
                .trim('"', '*')
                .takeIf { it.isNotEmpty() && it.length <= MAX_NAME_LENGTH }
        val categoryText =
            line
                .substringAfter('|')
                .trim()
                .trim('"', '*', '.')
        val category = categories.firstOrNull { it.equals(categoryText, ignoreCase = true) }
        return if (name == null && category == null) null else Suggestion(name, category)
    }

    /**
     * Whether a line is worth sending to the model: the dictionary found no category, or the text looks abbreviated
     * or misread (a dot inside a word, or a word of three letters or more without vowels).
     */
    fun isDoubtful(
        line: String,
        hasCategory: Boolean,
    ): Boolean {
        if (!hasCategory) return true
        val words = line.split(' ').filter { it.isNotBlank() }
        return words.any { word ->
            val letters = word.filter { it.isLetter() }
            '.' in word ||
                (letters.length >= MIN_WORD && letters.none { it.uppercaseChar() in VOWELS })
        }
    }

    private const val MIN_WORD = 3
    private const val VOWELS = "AEIOUÀÈÉÌÒÙ"

    // Positions in the user's list of categories (same order as DefaultCategory).
    private const val DAIRY = 4
    private const val HOUSEHOLD = 11

    private fun List<String>.example(index: Int): String = getOrNull(index) ?: last()
}
