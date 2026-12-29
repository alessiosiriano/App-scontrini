package io.github.alessiosiriano.scontrini.ui.receipt

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.ui.theme.LocalStateColors

/** A button on the amber card of a receipt to check. */
@Composable
internal fun WarningButton(
    @StringRes text: Int,
    onClick: () -> Unit,
) {
    val color = LocalStateColors.current.onWarning
    OutlinedButton(
        onClick = onClick,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        border = BorderStroke(1.dp, color),
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(text)) }
}
