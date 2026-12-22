package io.github.alessiosiriano.scontrini.ui.manage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import java.time.LocalDate
import java.time.ZoneId

/** Chooses many receipts at once by age, store and state (scelta E1); the button says how many they are. */
@Composable
internal fun QuickChoiceDialog(
    receipts: List<Receipt>,
    today: LocalDate,
    zone: ZoneId,
    onChoose: (QuickChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    var months by rememberSaveable { mutableStateOf<Int?>(null) }
    var store by rememberSaveable { mutableStateOf<String?>(null) }
    var inOrderOnly by rememberSaveable { mutableStateOf(true) }
    val choice = QuickChoice(months, store, inOrderOnly)
    val count = receipts.matching(choice, today, zone).size
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.manage_quick)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Choices(
                    title = stringResource(R.string.manage_quick_age),
                    any = stringResource(R.string.manage_quick_any_age),
                    options = QuickChoice.MONTHS_CHOICES,
                    selected = months,
                    label = { pluralStringResource(R.plurals.space_months, it, it) },
                    onSelect = { months = it },
                )
                Choices(
                    title = stringResource(R.string.manage_quick_store),
                    any = stringResource(R.string.manage_quick_any_store),
                    options = receipts.stores(),
                    selected = store,
                    label = { it },
                    onSelect = { store = it },
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = inOrderOnly, role = Role.Checkbox, onValueChange = { inOrderOnly = it })
                            .padding(vertical = 8.dp),
                ) {
                    Checkbox(checked = inOrderOnly, onCheckedChange = null)
                    Text(stringResource(R.string.manage_quick_in_order), modifier = Modifier.padding(start = 8.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onChoose(choice) }, enabled = count > 0) {
                Text(pluralStringResource(R.plurals.manage_quick_choose, count, count))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** One of [options], or [any] of them (null). */
@Composable
private fun <T : Any> Choices(
    title: String,
    any: String,
    options: List<T>,
    selected: T?,
    label: @Composable (T) -> String,
    onSelect: (T?) -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
        FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text(any) })
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
            )
        }
    }
}
