package io.github.alessiosiriano.scontrini.core.category

/**
 * The categories the app starts with, chosen by the product owner (see DECISIONI.md). The user can rename or delete
 * them in the app, so a category is identified in the database by its id; [key] only links the built-in dictionary
 * to the category it fills. Keys are stored in the database: never rename one.
 */
enum class DefaultCategory(
    val key: String,
) {
    FRUIT_VEGETABLES("fruit_vegetables"),
    MEAT("meat"),
    FISH("fish"),
    COLD_CUTS("cold_cuts"),
    DAIRY_EGGS("dairy_eggs"),
    BREAD_PASTA_RICE("bread_pasta_rice"),
    PANTRY("pantry"),
    BREAKFAST_SWEETS("breakfast_sweets"),
    FROZEN("frozen"),
    WATER_SOFT_DRINKS("water_soft_drinks"),
    ALCOHOL("alcohol"),
    HOUSEHOLD("household"),
    PERSONAL_CARE("personal_care"),
    PETS("pets"),
    OTHER("other"),
    ;

    companion object {
        fun ofKey(key: String): DefaultCategory? = entries.firstOrNull { it.key == key }
    }
}
