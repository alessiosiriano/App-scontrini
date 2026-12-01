package io.github.alessiosiriano.scontrini.domain.receipt

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoFrameTest {
    @Test
    fun `four turns bring the photo and its crop back where they were`() {
        val frame = PhotoFrame(0, Crop(0.1f, 0.2f, 0.6f, 0.9f))

        val turned = frame.turnedClockwise()
        assertEquals(1, turned.quarterTurns)
        // The left strip of the photo becomes its top strip.
        assertCrop(Crop(0.1f, 0.1f, 0.8f, 0.6f), turned.crop)

        val back = turned.turnedClockwise().turnedClockwise().turnedClockwise()
        assertEquals(0, back.quarterTurns)
        assertCrop(frame.crop, back.crop)
    }

    private fun assertCrop(
        expected: Crop?,
        actual: Crop?,
    ) {
        val e = checkNotNull(expected)
        val a = checkNotNull(actual)
        listOf(e.left to a.left, e.top to a.top, e.right to a.right, e.bottom to a.bottom).forEach { (x, y) ->
            assertEquals(x, y, TOLERANCE)
        }
    }

    private companion object {
        const val TOLERANCE = 1e-5f
    }

    @Test
    fun `a crop dragged out of order or outside the photo is put right`() {
        assertEquals(Crop(0f, 0.2f, 0.5f, 1f), Crop.of(0.5f, 1.4f, -0.3f, 0.2f))
        assertNull(Crop.of(0.5f, 0.5f, 0.52f, 0.9f))
    }

    @Test
    fun `only real values are accepted`() {
        assertFailsWith<IllegalArgumentException> { PhotoFrame(4) }
        assertFailsWith<IllegalArgumentException> { Crop(0.5f, 0f, 0.4f, 1f) }
        assertTrue(PhotoFrame.NONE.isNone)
    }
}
