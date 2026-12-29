package io.github.alessiosiriano.scontrini.ui.receipt

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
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

/** "Togli le righe ripetute", asked twice: without a photo to read again there is no way back. */
@Composable
internal fun RemoveRepeatsButton(onRemove: () -> Unit) {
    var asking by rememberSaveable { mutableStateOf(false) }
    WarningButton(R.string.check_repeats_remove, onClick = { asking = true })
    if (asking) {
        AlertDialog(
            onDismissRequest = { asking = false },
            title = { Text(stringResource(R.string.check_repeats_remove)) },
            text = { Text(stringResource(R.string.check_repeats_message)) },
            confirmButton = {
                TextButton(onClick = {
                    asking = false
                    onRemove()
                }) { Text(stringResource(R.string.check_repeats_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { asking = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
