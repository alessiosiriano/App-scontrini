package io.github.alessiosiriano.scontrini.ui.category

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import io.github.alessiosiriano.scontrini.ui.theme.LocalStateColors

/**
 * The emoji of a category on its colour; null is "Da assegnare". Always next to the category's name, so screen
 * readers skip it.
 */
@Composable
fun CategoryTile(
    style: CategoryStyle?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
) {
    val background = if (style == null) LocalStateColors.current.warning else style.colors().tile.toColor()
    // As large as the tile, also when the user enlarges the text: it is a picture.
    val emojiSize = with(LocalDensity.current) { (size * EMOJI_SHARE).toSp() }
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            modifier
                .size(size)
                .background(background, RoundedCornerShape(size * CORNER_SHARE))
                .clearAndSetSemantics {},
    ) {
        Text(
            text = style?.emoji ?: "?",
            color = LocalStateColors.current.onWarning,
            fontSize = emojiSize,
            lineHeight = emojiSize,
            maxLines = 1,
        )
    }
}

/** The shades of this category's colour in the current theme. */
@Composable
fun CategoryStyle.colors(): CategoryColors {
    val dark = LocalStateColors.current.dark
    return remember(color, dark) { categoryColors(color, dark) }
}

/** The colour of a category's name, or of "Da assegnare" (null). */
@Composable
fun categoryTextColor(style: CategoryStyle?): Color = style?.colors()?.text?.toColor() ?: unassignedColor()

@Composable
@ReadOnlyComposable
private fun unassignedColor(): Color = LocalStateColors.current.onWarning

/** 0xRRGGBB as an opaque colour. */
fun Int.toColor(): Color = Color(this or OPAQUE)

private const val OPAQUE = 0xFF shl 24
private const val EMOJI_SHARE = 0.55f
private const val CORNER_SHARE = 0.3f
