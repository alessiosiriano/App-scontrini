package io.github.alessiosiriano.scontrini.ui.home

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.alessiosiriano.scontrini.R

/** The screens reached from the side menu, with the colour of their icon (0xRRGGBB). */
enum class HomeSection(
    @param:DrawableRes val icon: Int,
    @param:StringRes val label: Int,
    val color: Int,
    /** A line above it: it starts a new group. */
    val startsGroup: Boolean = false,
) {
    STATISTICS(R.drawable.ic_chart, R.string.stats_open, BLUE),
    CATEGORIES(R.drawable.ic_category, R.string.categories_open, PURPLE, startsGroup = true),
    CORRECTIONS(R.drawable.ic_edit, R.string.corrections_open, OCHRE),
    MANAGE(R.drawable.ic_checklist, R.string.manage_open, INDIGO),
    BACKUP(R.drawable.ic_backup, R.string.backup_open, TEAL, startsGroup = true),
    GUIDE(R.drawable.ic_guide, R.string.guide_open, GREEN),
}

private const val BLUE = 0x2F74C0
private const val PURPLE = 0x8A5BB5
private const val OCHRE = 0xB97A10
private const val INDIGO = 0x5561C9
private const val TEAL = 0x16858A
private const val GREEN = 0x3B8E3F
