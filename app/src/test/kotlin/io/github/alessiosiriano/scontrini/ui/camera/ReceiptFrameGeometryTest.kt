package io.github.alessiosiriano.scontrini.ui.camera

import io.github.alessiosiriano.scontrini.domain.receipt.PhotoSize
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ReceiptFrameGeometryTest {
    @Test
    fun `in portrait the frame becomes a crop with a small margin`() {
        val crop = assertNotNull(ReceiptFrameGeometry.crop(1000f, 2000f))
        assertEquals(0.07f, crop.left, TOLERANCE)
        assertEquals(0.02f, crop.top, TOLERANCE)
        assertEquals(0.93f, crop.right, TOLERANCE)
        assertEquals(0.98f, crop.bottom, TOLERANCE)
    }

    @Test
    fun `in landscape the frame stays receipt-shaped and centred`() {
        val frame = ReceiptFrameGeometry.frame(2000f, 1000f)
        assertEquals(900f, frame.height, TOLERANCE)
        assertEquals(562.5f, frame.width, TOLERANCE)
        val crop = assertNotNull(ReceiptFrameGeometry.crop(2000f, 1000f))
        assertEquals(1f - crop.right, crop.left, TOLERANCE)
    }

    @Test
    fun `a photo turned from the preview swaps the crop axes`() {
        val portrait = assertNotNull(ReceiptFrameGeometry.crop(1000f, 2000f))
        assertEquals(portrait, ReceiptFrameGeometry.cropForPhoto(1000, 2000, PhotoSize(3000, 4000)))
        val turned = assertNotNull(ReceiptFrameGeometry.cropForPhoto(1000, 2000, PhotoSize(4000, 3000)))
        assertEquals(portrait.top, turned.left, TOLERANCE)
        assertEquals(portrait.left, turned.top, TOLERANCE)
        assertEquals(portrait.bottom, turned.right, TOLERANCE)
        assertEquals(portrait.right, turned.bottom, TOLERANCE)
    }

    @Test
    fun `nearly square pictures or an unknown size get no crop`() {
        assertNull(ReceiptFrameGeometry.cropForPhoto(1000, 1050, PhotoSize(3000, 4000)))
        assertNull(ReceiptFrameGeometry.cropForPhoto(1000, 2000, PhotoSize(3000, 3100)))
        assertNull(ReceiptFrameGeometry.cropForPhoto(1000, 2000, null))
    }

    @Test
    fun `no crop before the preview has a size`() {
        assertNull(ReceiptFrameGeometry.crop(0f, 0f))
    }

    private companion object {
        const val TOLERANCE = 0.0001f
    }
}
