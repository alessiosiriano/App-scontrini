package io.github.alessiosiriano.scontrini.domain.category

/** A spending category, as named and ordered by the user. */
data class Category(
    val id: Long,
    val name: String,
    val position: Int,
)
