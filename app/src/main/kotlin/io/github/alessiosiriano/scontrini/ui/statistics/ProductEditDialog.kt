package io.github.alessiosiriano.scontrini.ui.statistics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.ui.receipt.CategoryField

/** Name and category of a product, from the statistics (scelta B1): they change on every receipt. */
@Composable
fun ProductEditDialog(
    edit: ProductEdit,
    categories: List<Category>,
    onSave: (name: String, categoryId: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable(edit.product.key) { mutableStateOf(edit.product.name) }
    var categoryId by rememberSaveable(edit.product.key) { mutableStateOf(edit.categoryId) }
    var choosing by rememberSaveable(edit.product.key) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_item_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.edit_item_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                CategoryField(
                    categories = categories,
                    selectedId = categoryId,
                    choosing = choosing,
                    onToggle = { choosing = !choosing },
                    onSelect = {
                        categoryId = it
                        choosing = false
                    },
                )
                Text(
                    text = stringResource(R.string.stats_product_edit_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name, categoryId) }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/**
 * Shows the form to correct a product (scelta B1) when it is open; returns where the message goes if the correction
 * could not be saved.
 */
@Composable
internal fun productCorrectionMessages(
    productCorrection: ProductCorrectionViewModel,
    viewModel: StatisticsViewModel,
): SnackbarHostState {
    val snackbarHostState = remember { SnackbarHostState() }
    val editing by productCorrection.editing.collectAsStateWithLifecycle()
    val categories by productCorrection.categories.collectAsStateWithLifecycle()
    val saveFailed by productCorrection.saveFailed.collectAsStateWithLifecycle()
    val saveFailedText = stringResource(R.string.receipt_save_failed)
    LaunchedEffect(saveFailed) {
        if (saveFailed) {
            snackbarHostState.showSnackbar(saveFailedText)
            productCorrection.saveFailedShown()
        }
    }
    editing?.let { edit ->
        ProductEditDialog(
            edit = edit,
            categories = categories,
            onSave = { name, categoryId ->
                productCorrection.save(name, categoryId) { viewModel.productRenamed(edit.product, it) }
            },
            onDismiss = productCorrection::dismiss,
        )
    }
    return snackbarHostState
}
