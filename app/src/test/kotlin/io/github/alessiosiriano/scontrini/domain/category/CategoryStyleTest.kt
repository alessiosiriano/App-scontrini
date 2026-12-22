package io.github.alessiosiriano.scontrini.domain.category

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CategoryStyleTest {
    @Test
    fun `every starting category has its own emoji and colour`() {
        val styles = DefaultCategory.entries.map { CategoryStyle.of(it) }

        assertEquals(styles.size, styles.map { it.emoji }.toSet().size)
        assertEquals(styles.size, styles.map { it.color }.toSet().size)
        assertTrue(styles.all { it.color in 0..0xFFFFFF })
    }

    @Test
    fun `a category without a look always gets the same one`() {
        assertEquals(CategoryStyle.fallback(30), CategoryStyle.fallback(30))
        assertEquals(CategoryStyle.PALETTE[30 % CategoryStyle.PALETTE.size], CategoryStyle.fallback(30).color)
    }

    @Test
    fun `a new category is offered a colour not used yet`() {
        val used = CategoryStyle.PALETTE.take(2).map { CategoryStyle("🍎", it) }

        assertEquals(CategoryStyle.PALETTE[0], CategoryStyle.forNew(emptyList()).color)
        assertEquals(CategoryStyle.PALETTE[2], CategoryStyle.forNew(used).color)
        // All taken: any of them.
        val all = CategoryStyle.PALETTE.map { CategoryStyle("🍎", it) }
        assertTrue(CategoryStyle.forNew(all).color in CategoryStyle.PALETTE)
    }
}
