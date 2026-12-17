package io.github.alessiosiriano.scontrini.core.category

import java.util.concurrent.ConcurrentHashMap

/**
 * The [LineRecognizer] made of the catalog, classifier and expander shipped with the app, shared by every
 * [Categorizer]. What it says about a line depends only on the line's text, so each text is recognised once per run of
 * the app: receipts are rebuilt every time a correction changes, and that must not repeat the catalog search.
 */
object ShippedRecognizer {
    private val recognizer by lazy {
        LineRecognizer(CategoryModel.shipped, NameExpander.shipped, ProductCatalog.shipped)
    }
    private val cache = ConcurrentHashMap<String, Recognition>()

    /** Loads the catalog and the models (a second or more on a phone), to be called early off the main thread. */
    fun warmUp() {
        recognize(WARM_UP_LINE)
    }

    fun recognize(printed: String): Recognition = cache.getOrPut(printed) { recognizer.recognize(printed) }

    private const val WARM_UP_LINE = "PANE"
}
