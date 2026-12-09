package io.github.alessiosiriano.scontrini.ui.category

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.category.Category

@Composable
fun CategoriesScreen(
    viewModel: CategoriesViewModel,
    onBack: () -> Unit,
) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val saveFailedText = stringResource(R.string.receipt_save_failed)
    LaunchedEffect(saveFailed) {
        if (saveFailed) {
            snackbarHostState.showSnackbar(saveFailedText)
            viewModel.saveFailedShown()
        }
    }
    // The category being renamed or deleted, or NO_CATEGORY; ADDING for a new one.
    var renaming by rememberSaveable { mutableLongStateOf(NO_CATEGORY) }
    var deleting by rememberSaveable { mutableLongStateOf(NO_CATEGORY) }
    CategoriesContent(
        categories = categories,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onAdd = { renaming = ADDING },
        onRename = { renaming = it.id },
        onDelete = { deleting = it.id },
        onMoveUp = { viewModel.moveUp(it.id) },
        onMoveDown = { viewModel.moveDown(it.id) },
    )
    val list = categories.orEmpty()
    if (renaming != NO_CATEGORY) {
        val category = list.firstOrNull { it.id == renaming }
        NameDialog(
            initial = category?.name.orEmpty(),
            title = if (category == null) R.string.categories_add else R.string.categories_rename,
            onSave = { name ->
                if (category == null) viewModel.add(name) else viewModel.rename(category.id, name)
                renaming = NO_CATEGORY
            },
            onDismiss = { renaming = NO_CATEGORY },
        )
    }
    list.firstOrNull { it.id == deleting }?.let { category ->
        DeleteDialog(
            category = category,
            others = list.filter { it.id != category.id },
            onDelete = { moveTo ->
                viewModel.delete(category.id, moveTo)
                deleting = NO_CATEGORY
            },
            onDismiss = { deleting = NO_CATEGORY },
        )
    }
}

private const val NO_CATEGORY = -1L
private const val ADDING = -2L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoriesContent(
    categories: List<Category>?,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onRename: (Category) -> Unit,
    onDelete: (Category) -> Unit,
    onMoveUp: (Category) -> Unit,
    onMoveDown: (Category) -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.categories_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        if (categories == null) {
            CircularProgressIndicator(modifier = Modifier.padding(innerPadding).padding(24.dp))
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(stringResource(R.string.categories_hint), style = MaterialTheme.typography.bodyMedium)
            }
            item {
                Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.categories_add))
                }
            }
            itemsIndexed(categories, key = { _, category -> category.id }) { index, category ->
                CategoryRow(
                    category = category,
                    canMoveUp = index > 0,
                    canMoveDown = index < categories.lastIndex,
                    onRename = { onRename(category) },
                    onDelete = { onDelete(category) },
                    onMoveUp = { onMoveUp(category) },
                    onMoveDown = { onMoveDown(category) },
                )
                HorizontalDivider()
            }
            item {
                // Attribution required by the Open Database License of the product databases (DECISIONI.md).
                Text(
                    text = stringResource(R.string.categories_open_data_credit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun CategoryRow(
    category: Category,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(text = category.name, style = MaterialTheme.typography.bodyLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onRename) { Text(stringResource(R.string.categories_rename)) }
            TextButton(onClick = onDelete) { Text(stringResource(R.string.categories_delete)) }
            TextButton(onClick = onMoveUp, enabled = canMoveUp) { Text(stringResource(R.string.categories_up)) }
            TextButton(onClick = onMoveDown, enabled = canMoveDown) { Text(stringResource(R.string.categories_down)) }
        }
    }
}

@Composable
private fun NameDialog(
    initial: String,
    title: Int,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.edit_item_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(name) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Deleting always asks where its products go, so that none is left without a category. */
@Composable
private fun DeleteDialog(
    category: Category,
    others: List<Category>,
    onDelete: (moveTo: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    var target by rememberSaveable { mutableLongStateOf(NO_CATEGORY) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.categories_delete_title, category.name)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.categories_delete_message))
                others.forEach { other ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .selectable(
                                    selected = other.id == target,
                                    role = Role.RadioButton,
                                    onClick = { target = other.id },
                                ).padding(vertical = 4.dp),
                    ) {
                        RadioButton(selected = other.id == target, onClick = null)
                        Text(text = other.name, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = target != NO_CATEGORY, onClick = { onDelete(target) }) {
                Text(stringResource(R.string.categories_delete))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
