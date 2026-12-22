package io.github.alessiosiriano.scontrini.domain.category

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory

/** How a category looks everywhere in the app: an emoji of the phone and a colour (0xRRGGBB, no transparency). */
data class CategoryStyle(
    val emoji: String,
    val color: Int,
) {
    companion object {
        /** The ready-made colours offered first; any other one can be picked too. */
        val PALETTE =
            listOf(
                0xC8452F,
                0xD9437B,
                0x8A5BB5,
                0x5561C9,
                0x2F74C0,
                0x16858A,
                0x3B8E3F,
                0x8A9A1F,
                0xB97A10,
                0xD9711C,
                0x8B5E3C,
                0x6B7280,
            )

        private const val PLAIN_EMOJI = "🏷️"

        /** For a category of the user's own that has no look yet: a label, in a colour that depends on its [id]. */
        fun fallback(id: Long): CategoryStyle =
            CategoryStyle(PLAIN_EMOJI, PALETTE[Math.floorMod(id, PALETTE.size.toLong()).toInt()])

        /** Proposed for a new category: the first ready-made colour that no other category has. */
        fun forNew(others: List<CategoryStyle>): CategoryStyle {
            val used = others.map { it.color }.toSet()
            return CategoryStyle(
                PLAIN_EMOJI,
                PALETTE.firstOrNull { it !in used } ?: PALETTE[others.size % PALETTE.size],
            )
        }

        private val STARTING =
            mapOf(
                DefaultCategory.FRUIT_VEGETABLES to CategoryStyle("🍎", 0x3B8E3F),
                DefaultCategory.MEAT to CategoryStyle("🥩", 0xC8452F),
                DefaultCategory.FISH to CategoryStyle("🐟", 0x5561C9),
                DefaultCategory.COLD_CUTS to CategoryStyle("🥓", 0xD9437B),
                DefaultCategory.DAIRY_EGGS to CategoryStyle("🧀", 0x2F74C0),
                DefaultCategory.BREAD_PASTA_RICE to CategoryStyle("🍞", 0xB97A10),
                DefaultCategory.PANTRY to CategoryStyle("🥫", 0x8A5BB5),
                DefaultCategory.BREAKFAST_SWEETS to CategoryStyle("🍪", 0x8B5E3C),
                DefaultCategory.FROZEN to CategoryStyle("❄️", 0x4FA3C7),
                DefaultCategory.WATER_SOFT_DRINKS to CategoryStyle("💧", 0x1E9BD7),
                DefaultCategory.ALCOHOL to CategoryStyle("🍷", 0x8E2B5A),
                DefaultCategory.HOUSEHOLD to CategoryStyle("🧽", 0x16858A),
                DefaultCategory.PERSONAL_CARE to CategoryStyle("🧴", 0xB565A7),
                DefaultCategory.PETS to CategoryStyle("🐶", 0x8A9A1F),
                DefaultCategory.OTHER to CategoryStyle("🛒", 0x6B7280),
            )

        /** The look the starting categories are given. */
        fun of(category: DefaultCategory): CategoryStyle = STARTING.getValue(category)
    }
}
