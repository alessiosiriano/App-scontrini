package io.github.alessiosiriano.scontrini.data.db

import androidx.annotation.StringRes
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory

/** Names of the starting categories, from the app's resources. Used once, when the categories are created. */
@Suppress("CyclomaticComplexMethod") // One branch per category: the compiler checks that none is missing.
@StringRes
fun DefaultCategory.nameRes(): Int =
    when (this) {
        DefaultCategory.FRUIT_VEGETABLES -> R.string.category_fruit_vegetables
        DefaultCategory.MEAT -> R.string.category_meat
        DefaultCategory.FISH -> R.string.category_fish
        DefaultCategory.COLD_CUTS -> R.string.category_cold_cuts
        DefaultCategory.DAIRY_EGGS -> R.string.category_dairy_eggs
        DefaultCategory.BREAD_PASTA_RICE -> R.string.category_bread_pasta_rice
        DefaultCategory.PANTRY -> R.string.category_pantry
        DefaultCategory.BREAKFAST_SWEETS -> R.string.category_breakfast_sweets
        DefaultCategory.FROZEN -> R.string.category_frozen
        DefaultCategory.WATER_SOFT_DRINKS -> R.string.category_water_soft_drinks
        DefaultCategory.ALCOHOL -> R.string.category_alcohol
        DefaultCategory.HOUSEHOLD -> R.string.category_household
        DefaultCategory.PERSONAL_CARE -> R.string.category_personal_care
        DefaultCategory.PETS -> R.string.category_pets
        DefaultCategory.OTHER -> R.string.category_other
    }
