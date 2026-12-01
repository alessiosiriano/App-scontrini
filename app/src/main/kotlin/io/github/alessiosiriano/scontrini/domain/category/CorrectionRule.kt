package io.github.alessiosiriano.scontrini.domain.category

import kotlinx.coroutines.flow.Flow

/**
 * What the app learned from the user's corrections of one printed text, in every store ("Gestione correzioni",
 * scelta C1). The corrections of the same text in different stores are shown and changed together, because each of
 * them also applies in the other stores.
 */
data class CorrectionRule(
    /** The printed text the correction applies to, as the app compares it (upper case, no punctuation). */
    val printed: String,
    /** Stores where the corrections were made; null for a store that was not recognised. */
    val stores: List<String?>,
    /** The name to show (from the most recent correction with one), or null when only the category was changed. */
    val name: String?,
    /** The category to use (from the most recent correction with one), or null when only the name was changed. */
    val category: Category?,
    val updatedAtEpochMs: Long,
)

/** The learned corrections: the user can see them, change them or forget them. */
interface CorrectionRuleRepository {
    /** One entry per printed text, the most recently corrected first, updated whenever one changes. */
    fun observeRules(): Flow<List<CorrectionRule>>

    /**
     * Sets what is remembered for [printed] in every store. A blank [name] or a null [categoryId] stop remembering
     * that part; with neither left the corrections are forgotten. Nothing changes when both are as before.
     */
    suspend fun update(
        printed: String,
        name: String?,
        categoryId: Long?,
    )

    /**
     * Forgets the corrections of [printed] in every store. A similar printed text with one different letter may still
     * have its own correction, which then applies.
     */
    suspend fun forget(printed: String)
}
