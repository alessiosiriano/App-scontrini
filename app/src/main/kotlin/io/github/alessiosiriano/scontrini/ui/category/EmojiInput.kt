package io.github.alessiosiriano.scontrini.ui.category

/**
 * The last emoji typed in [text], or null when there is none. One emoji can be several characters (a flag, a family, a
 * skin tone): they are kept together. Letters and digits are not emoji.
 */
fun lastEmoji(text: String): String? =
    ONE_VISIBLE_CHARACTER.findAll(text).map { it.value }.lastOrNull { it.length <= MAX_LENGTH && it.isEmoji() }

private fun String.isEmoji(): Boolean {
    val points = codePoints().toArray()
    return points.any { point -> point == EMOJI_LOOK || point == KEYCAP || EMOJI_BLOCKS.any { point in it } }
}

private val ONE_VISIBLE_CHARACTER = Regex("\\X")

/** Shows the character before it as an emoji instead of plain text. */
private const val EMOJI_LOOK = 0xFE0F
private const val KEYCAP = 0x20E3

/** Unicode blocks of pictures: watches and arrows of the media keys, symbols, and all the newer emoji. */
private val EMOJI_BLOCKS = listOf(0x231A..0x23FF, 0x2600..0x27BF, 0x2B05..0x2B55, 0x1F000..0x1FAFF)

/** The longest emoji (families, flags of regions) stay well below. */
private const val MAX_LENGTH = 32
