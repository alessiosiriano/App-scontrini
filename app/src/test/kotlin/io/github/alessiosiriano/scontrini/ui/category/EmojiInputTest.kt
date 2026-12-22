package io.github.alessiosiriano.scontrini.ui.category

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EmojiInputTest {
    @Test
    fun `letters, digits and signs are not emoji`() {
        listOf("", "  ", "pane", "1,29 €", "è #1 *").forEach { assertNull(lastEmoji(it), it) }
    }

    @Test
    fun `the last emoji typed is taken`() {
        assertEquals("🍎", lastEmoji("🍎"))
        assertEquals("🐟", lastEmoji("mele 🍎 e 🐟!"))
    }

    @Test
    fun `an emoji made of several characters stays whole`() {
        // Italian flag, family, skin tone, a sign shown as an emoji, a keycap.
        val composed = listOf("🇮🇹", "👨‍👩‍👧", "👍🏽", "❄️", "1️⃣")
        composed.forEach { assertEquals(it, lastEmoji("a$it"), it) }
    }

    @Test
    fun `every emoji offered is accepted and appears once in its group`() {
        EmojiGroup.entries.forEach { group ->
            assertEquals(group.emoji.size, group.emoji.toSet().size, group.name)
            group.emoji.forEach { assertEquals(it, lastEmoji(it), it) }
        }
    }
}
