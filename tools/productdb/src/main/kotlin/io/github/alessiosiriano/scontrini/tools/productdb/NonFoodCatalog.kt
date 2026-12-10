package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import kotlin.random.Random

/**
 * Made-up names of non-food products, from the lists in `non-food-products.txt`: one type, sometimes a detail,
 * sometimes a brand. They stand in for the household and personal care products the open databases lack.
 */
class NonFoodCatalog private constructor(
    val sections: Map<DefaultCategory, Section>,
) {
    class Section(
        val types: List<String>,
        val details: List<String>,
        val brands: List<String>,
    )

    /** [perType] products for every type of every category, each with a fixed [random] mix of detail and brand. */
    fun products(
        random: Random,
        perType: Int = DEFAULT_PER_TYPE,
    ): List<Product> =
        sections.flatMap { (category, section) ->
            section.types.flatMap { type ->
                List(perType) {
                    val detail = section.details.sometimes(random, DETAIL)
                    val brand = section.brands.sometimes(random, BRAND).orEmpty()
                    Product(listOfNotNull(type, detail).joinToString(" "), brand, category)
                }
            }
        }

    companion object {
        const val RESOURCE = "/non-food-products.txt"
        private const val DEFAULT_PER_TYPE = 30
        private const val DETAIL = 0.6
        private const val BRAND = 0.6
        private val KEYS = setOf("types", "details", "brands")

        fun load(): NonFoodCatalog =
            parse(checkNotNull(NonFoodCatalog::class.java.getResource(RESOURCE)) { RESOURCE }.readText())

        fun parse(text: String): NonFoodCatalog {
            val sections = mutableMapOf<DefaultCategory, MutableMap<String, List<String>>>()
            var current: MutableMap<String, List<String>>? = null
            text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { line ->
                if (line.startsWith("[")) {
                    require(line.endsWith("]")) { "Bad section: $line" }
                    val key = line.removeSurrounding("[", "]")
                    val category = requireNotNull(DefaultCategory.ofKey(key)) { "Unknown category $key" }
                    current = sections.getOrPut(category) { mutableMapOf() }
                } else {
                    require(':' in line) { "Bad line: $line" }
                    val (name, values) = line.split(':', limit = 2)
                    require(name.trim() in KEYS) { "Unknown list ${name.trim()}" }
                    requireNotNull(current) { "Entries before a category: $line" }[name.trim()] =
                        values.split(',').map { it.trim() }.filter { it.isNotEmpty() }
                }
            }
            require(sections.values.all { !it["types"].isNullOrEmpty() }) { "A category without types" }
            return NonFoodCatalog(
                sections.mapValues { (_, lists) ->
                    Section(lists["types"].orEmpty(), lists["details"].orEmpty(), lists["brands"].orEmpty())
                },
            )
        }
    }
}

/** One entry at random, with the given chance; never one from an empty list. */
private fun List<String>.sometimes(
    random: Random,
    chance: Double,
): String? = if (isNotEmpty() && random.nextDouble() < chance) random(random) else null
