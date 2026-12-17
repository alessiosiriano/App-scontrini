package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.core.category.ShippedRecognizer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The catalog of real products and the classifier shipped with the app ([ShippedRecognizer]). Loading them takes a
 * while on a phone, so they are loaded once at start ([load]) and used only when [ready]: until then receipts are
 * shown at once with the other guesses, and are rebuilt with names and categories from the catalog when it is ready.
 */
internal object ProductRecognition {
    private val loaded = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = loaded.asStateFlow()

    /** Blocks for the whole load: call it off the main thread. */
    fun load() {
        try {
            ShippedRecognizer.warmUp()
            loaded.value = true
        } catch (_: OutOfMemoryError) {
            // A phone short of memory keeps working as before, without the catalog.
        }
    }
}
