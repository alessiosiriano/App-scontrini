package io.github.alessiosiriano.scontrini.ui.common

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.ui.theme.LocalStateColors

/** A short state in colour, always with its text: "Da controllare", "La somma torna". */
@Composable
fun StatusPill(
    text: String,
    @DrawableRes icon: Int,
    background: Color,
    foreground: Color,
    modifier: Modifier = Modifier,
) {
    Surface(color = background, contentColor = foreground, shape = RoundedCornerShape(8.dp), modifier = modifier) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        ) {
            Icon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.size(16.dp))
            Text(text = text, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
fun WarningPill(
    text: String,
    modifier: Modifier = Modifier,
) {
    val colors = LocalStateColors.current
    StatusPill(text, R.drawable.ic_warning, colors.warning, colors.onWarning, modifier)
}

/** On every receipt whose sum does not match. */
@Composable
fun ToReviewPill(modifier: Modifier = Modifier) {
    WarningPill(stringResource(R.string.check_to_review_title), modifier)
}
