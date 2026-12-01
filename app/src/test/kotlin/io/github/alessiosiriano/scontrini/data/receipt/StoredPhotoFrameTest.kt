package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.domain.receipt.Crop
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import org.junit.Test
import kotlin.test.assertEquals

class StoredPhotoFrameTest {
    @Test
    fun `a frame is read back as it was saved`() {
        val frame = PhotoFrame(3, Crop(0.125f, 0.25f, 0.75f, 0.875f))

        val stored = StoredPhotoFrame.write(frame)

        assertEquals("0.12500,0.25000,0.75000,0.87500", stored.crop)
        assertEquals(frame, StoredPhotoFrame.read(stored.quarterTurns, stored.crop))
        assertEquals(StoredPhotoFrame(0, null), StoredPhotoFrame.write(PhotoFrame.NONE))
    }

    @Test
    fun `a damaged value shows the whole photo instead of crashing`() {
        assertEquals(PhotoFrame.NONE, StoredPhotoFrame.read(0, "abc"))
        assertEquals(PhotoFrame.NONE, StoredPhotoFrame.read(0, "0.1,0.2,0.3"))
        assertEquals(PhotoFrame.NONE, StoredPhotoFrame.read(0, "0,0,1,1"))
        assertEquals(PhotoFrame(1), StoredPhotoFrame.read(5, null))
    }
}
