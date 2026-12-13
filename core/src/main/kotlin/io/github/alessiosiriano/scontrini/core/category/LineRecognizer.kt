package io.github.alessiosiriano.scontrini.core.category

/**
 * Names and categorises a receipt line the user never corrected, only from data: the product the [catalog] of real
 * products recognises, the words of the [expander], the [classifier] trained on real product names. No language
 * model. Measured on the real lines of the private archive (see DECISIONI.md, 2026-12-13).
 *
 * The category, first that applies:
 * 1. the category of a product the catalog is sure of, with no product of another category close;
 * 2. the category of a product the catalog found, when the classifier's first guess is the same (two independent
 *    readings agreeing);
 * 3. the classifier's guess, when it is at least [CLASSIFIER_SURE] likely;
 * 4. none ("Da assegnare").
 */
class LineRecognizer(
    private val classifier: CategoryModel?,
    private val expander: NameExpander?,
    private val catalog: ProductCatalog?,
) {
    fun recognize(printed: String): Recognition {
        val product = catalog?.match(printed)
        val guess = classifier?.predict(ProductKey.of(printed))
        val agreeing = product?.category?.takeIf { it == guess?.category }
        val category =
            when {
                product?.categorySure == true && product.category != null -> {
                    product.category to
                        CategorySource.CATALOG_SURE
                }

                agreeing != null -> {
                    agreeing to CategorySource.AGREEMENT
                }

                guess != null && guess.probability >= CLASSIFIER_SURE -> {
                    guess.category to CategorySource.CLASSIFIER
                }

                else -> {
                    null
                }
            }
        // Only a line as long as the receipt's name field may end with a cut word.
        val cut = printed.trim().length >= CUT_LENGTH
        val expanded by lazy {
            expander
                ?.expand(
                    printed,
                )?.let { if (cut) withoutCutTail(it) else it }
                ?.ifBlank { null }
        }
        val name =
            when {
                product != null -> product.name to (if (product.sure) NameSource.CATALOG_SURE else NameSource.CATALOG)
                expanded != null -> expanded to NameSource.EXPANDER
                else -> null
            }
        return Recognition(
            name = name?.first,
            nameSource = name?.second,
            category = category?.first,
            categorySource = category?.second,
            product = product,
            guess = guess,
        )
    }

    /**
     * Without a last word of two letters, or of three that names seldom hold: what remains of a word the receipt cut
     * ("Divella ditalini pat", "Pomodorini ff") on a line that fills the receipt's name field. "Uova bio" keeps
     * "bio"; a name of one word keeps it.
     */
    private fun withoutCutTail(name: String): String {
        val words = name.split(' ')
        val last = words.last()
        val short =
            last.length < MAX_CUT_TAIL ||
                (last.length == MAX_CUT_TAIL && (expander?.namesWith(last) ?: 0) < COMMON_TAIL)
        return if (words.size > 1 && short) words.dropLast(1).joinToString(" ") else name
    }

    companion object {
        /** Below this probability the classifier's guess alone is not enough. */
        const val CLASSIFIER_SURE = 0.8f
        private const val MAX_CUT_TAIL = 3
        private const val COMMON_TAIL = 50
        private const val CUT_LENGTH = 18
    }
}

/** Where a recognised name comes from. */
enum class NameSource { CATALOG_SURE, CATALOG, EXPANDER }

/** Where a recognised category comes from. */
enum class CategorySource { CATALOG_SURE, AGREEMENT, CLASSIFIER }

/** What [LineRecognizer] read on a line: null name or category when it could not tell. */
data class Recognition(
    val name: String?,
    val nameSource: NameSource?,
    val category: DefaultCategory?,
    val categorySource: CategorySource?,
    /** The product the catalog recognised, also when it gave neither name nor category. */
    val product: ProductCatalog.Match?,
    /** The classifier's first guess, also when too unsure to count. */
    val guess: CategoryModel.Prediction?,
)
