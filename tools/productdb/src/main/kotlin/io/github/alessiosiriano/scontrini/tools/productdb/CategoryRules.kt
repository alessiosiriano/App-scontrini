package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory

/** The rules of `open-facts-categories.txt` for one section: the first rule matching a tag of a product wins. */
class CategoryRules(
    private val rules: List<Pair<Regex, DefaultCategory>>,
) {
    /** The app category of a product with these taxonomy tags, or `null` when no rule matches. */
    fun categoryOf(tags: List<String>): DefaultCategory? =
        rules.firstOrNull { (pattern, _) -> tags.any(pattern::matches) }?.second

    companion object {
        private const val RESOURCE = "/open-facts-categories.txt"

        /** The rules of every section of the shipped file, by section name. */
        fun load(): Map<String, CategoryRules> =
            parse(checkNotNull(CategoryRules::class.java.getResource(RESOURCE)) { "Missing $RESOURCE" }.readText())

        fun parse(text: String): Map<String, CategoryRules> {
            val sections = linkedMapOf<String, MutableList<Pair<Regex, DefaultCategory>>>()
            var current: MutableList<Pair<Regex, DefaultCategory>>? = null
            text.lineSequence().map(String::trim).filter { it.isNotEmpty() && !it.startsWith('#') }.forEach { line ->
                if (line.startsWith('[')) {
                    current = sections.getOrPut(line.removeSurrounding("[", "]")) { mutableListOf() }
                } else {
                    val (tag, key) = line.split(Regex("\\s+")).also { require(it.size == 2) { "Bad rule: $line" } }
                    val category = requireNotNull(DefaultCategory.ofKey(key)) { "Unknown category in: $line" }
                    checkNotNull(current) { "Rule before the first section: $line" } += globToRegex(tag) to category
                }
            }
            return sections.mapValues { CategoryRules(it.value) }
        }

        private fun globToRegex(glob: String): Regex = Regex(glob.split('*').joinToString(".*") { Regex.escape(it) })
    }
}
