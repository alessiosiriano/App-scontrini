package io.github.alessiosiriano.scontrini.domain.category

/** A spending category, as named, ordered and coloured by the user. */
data class Category(
    val id: Long,
    val name: String,
    val position: Int,
    val style: CategoryStyle = CategoryStyle.fallback(id),
)
