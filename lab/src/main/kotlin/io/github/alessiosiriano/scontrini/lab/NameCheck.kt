package io.github.alessiosiriano.scontrini.lab

import java.text.Normalizer

/**
 * Whether a name written by the model is a plausible reading of a receipt line, so that an invented product is
 * thrown away. Every word of the line must be the start of a word of the name, read as an abbreviation
 * ("LENT" -> "Lenticchie", "PS" -> "parzialmente scremato", "FDL" -> "fior di latte"), its numbers must be in the
 * name, and every longer word of the name must come from a word of the line.
 */
object NameCheck {
    fun isConsistent(
        printed: String,
        name: String,
    ): Boolean {
        val lineWords = words(printed)
        val nameWords = words(name)
        val letterWords = lineWords.map { word -> word.filter { it.isLetter() } }.filter { it.isNotEmpty() }
        val plausible =
            nameWords.isNotEmpty() &&
                letterWords.isNotEmpty() &&
                nameWords.size <= letterWords.size * MAX_WORDS_PER_ABBREVIATION + EXTRA_WORDS &&
                numbersKept(lineWords, nameWords)
        return plausible && everyWordExplained(letterWords, nameWords)
    }

    /** Each word of the line stands for words of the name, and each longer word of the name comes from one. */
    private fun everyWordExplained(
        letterWords: List<String>,
        nameWords: List<String>,
    ): Boolean {
        val covered = BooleanArray(nameWords.size)
        for (word in letterWords) {
            val span = abbreviationSpan(word, nameWords)
            // A single letter ("S." for "Santa") is too short to prove anything: it may stand for no word at all.
            if (span == null && word.length >= MIN_LETTERS) return false
            span?.forEach { covered[it] = true }
        }
        // Digits and short joining words ("di", "al", "e") may appear without a word of the line behind them.
        return nameWords.indices.all { index ->
            covered[index] || nameWords[index].count { it.isLetter() } <= SHORT_WORD
        }
    }

    /** Upper case words without accents or punctuation. */
    fun words(text: String): List<String> =
        Normalizer
            .normalize(text, Normalizer.Form.NFD)
            .replace(COMBINING_MARKS, "")
            .uppercase()
            .split(SEPARATORS)
            .filter { it.isNotEmpty() }

    /** The name words [abbreviation] stands for, or null when it stands for none. */
    private fun abbreviationSpan(
        abbreviation: String,
        nameWords: List<String>,
    ): IntRange? {
        for (start in nameWords.indices) {
            if (!nameWords[start].startsWith(abbreviation.first())) continue
            var end = start
            var joined = nameWords[start]
            while (true) {
                if (isSubsequence(abbreviation, joined)) return start..end
                if (end + 1 >= nameWords.size || end - start + 1 >= MAX_WORDS_PER_ABBREVIATION) break
                end++
                joined += nameWords[end]
            }
        }
        return null
    }

    /** Letters of [short] in order inside [long]; one letter may be missing in longer words (misread by the OCR). */
    private fun isSubsequence(
        short: String,
        long: String,
    ): Boolean {
        var allowedMisses = if (short.length >= TOLERANT_LENGTH) 1 else 0
        var position = 0
        for (letter in short) {
            val found = long.indexOf(letter, position)
            if (found < 0) {
                if (allowedMisses == 0) return false
                allowedMisses--
            } else {
                position = found + 1
            }
        }
        return true
    }

    private fun numbersKept(
        lineWords: List<String>,
        nameWords: List<String>,
    ): Boolean {
        val nameDigits = nameWords.joinToString(" ") { word -> word.filter { it.isDigit() } }
        return lineWords
            .map { word -> word.filter { it.isDigit() } }
            .filter { it.isNotEmpty() }
            .all { it in nameDigits }
    }

    private const val MIN_LETTERS = 2
    private const val SHORT_WORD = 3
    private const val TOLERANT_LENGTH = 5
    private const val MAX_WORDS_PER_ABBREVIATION = 3
    private const val EXTRA_WORDS = 2
    private val SEPARATORS = Regex("[^A-Z0-9]+")
    private val COMBINING_MARKS = Regex("\\p{Mn}+")
}
