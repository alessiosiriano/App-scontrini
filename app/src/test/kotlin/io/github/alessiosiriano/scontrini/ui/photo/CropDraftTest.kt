package io.github.alessiosiriano.scontrini.ui.photo

import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CropDraftTest {
    @Test
    fun `dragging a box squeezed to the minimum against an edge never crashes`() {
        val draft = CropDraft(0f, 0f, 1f, 1f)
        draft.drag(Handle.TOP_LEFT, 0f, 0.37f)
        draft.drag(Handle.BOTTOM_RIGHT, 0f, -1f)
        draft.drag(Handle.MOVE, 0f, -1f)

        draft.drag(Handle.TOP_LEFT, 0.1f, 0.1f)
        draft.drag(Handle.TOP_RIGHT, -0.1f, -0.1f)

        assertNotNull(draft.toCrop())
    }

    @Test
    fun `random drags keep the box inside the photo`() {
        val random = Random(42)
        repeat(200) {
            val draft = CropDraft(0.02f, 0.03f, 0.08f, 0.99f)
            repeat(30) {
                val handle = Handle.entries[random.nextInt(Handle.entries.size)]
                draft.drag(handle, random.nextFloat() * 2 - 1, random.nextFloat() * 2 - 1)
                assertTrue(draft.left >= 0f && draft.top >= 0f && draft.right <= 1f && draft.bottom <= 1f)
                assertTrue(draft.right > draft.left && draft.bottom > draft.top)
            }
        }
    }
}
