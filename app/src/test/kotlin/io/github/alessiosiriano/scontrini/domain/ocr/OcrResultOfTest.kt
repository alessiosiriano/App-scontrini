package io.github.alessiosiriano.scontrini.domain.ocr

import kotlin.test.Test
import kotlin.test.assertEquals

class OcrResultOfTest {
    @Test
    fun `a photo that cannot be opened is reported as unreadable`() {
        assertEquals(OcrResult.Failed(OcrFailure.IMAGE_UNREADABLE), ocrResultOf(imageLoaded = false, lines = null))
    }

    @Test
    fun `an engine failure is reported as such`() {
        assertEquals(OcrResult.Failed(OcrFailure.ENGINE_ERROR), ocrResultOf(imageLoaded = true, lines = null))
    }

    @Test
    fun `a photo without text is reported as nothing found`() {
        assertEquals(OcrResult.NothingFound, ocrResultOf(imageLoaded = true, lines = emptyList()))
    }

    @Test
    fun `the lines are returned when text was found`() {
        assertEquals(
            OcrResult.Success(listOf("PANE 1,00")),
            ocrResultOf(imageLoaded = true, lines = listOf("PANE 1,00")),
        )
    }
}
