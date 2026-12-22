package io.github.alessiosiriano.scontrini.ui.category

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle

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
    // The category being changed, NO_CATEGORY, or ADDING for a new one.
    var editing by rememberSaveable { mutableLongStateOf(NO_CATEGORY) }
    var deleting by rememberSaveable { mutableLongStateOf(NO_CATEGORY) }
    // Kept while the editor covers the list, to come back to the same place.
    val listState = rememberLazyListState()
    val list = categories.orEmpty()
    val category = list.firstOrNull { it.id == editing }
    if (editing == ADDING || category != null) {
        CategoryEditor(
            initial = category,
            newStyle = CategoryStyle.forNew(list.map { it.style }),
            onSave = { name, style ->
                if (category == null) viewModel.add(name, style) else viewModel.update(category.id, name, style)
                editing = NO_CATEGORY
            },
            onDelete = { deleting = editing },
            onClose = { editing = NO_CATEGORY },
        )
    } else {
        CategoriesContent(
            categories = categories,
            listState = listState,
            snackbarHostState = snackbarHostState,
            onBack = onBack,
            onAdd = { editing = ADDING },
            onEdit = { editing = it.id },
            onMove = { moved, up -> if (up) viewModel.moveUp(moved.id) else viewModel.moveDown(moved.id) },
        )
    }
    list.firstOrNull { it.id == deleting }?.let { toDelete ->
        DeleteDialog(
            category = toDelete,
            others = list.filter { it.id != toDelete.id },
            onDelete = { moveTo ->
                viewModel.delete(toDelete.id, moveTo)
                deleting = NO_CATEGORY
                editing = NO_CATEGORY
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
    listState: LazyListState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Category) -> Unit,
    onMove: (Category, up: Boolean) -> Unit,
) {
    var reordering by rememberSaveable { mutableStateOf(false) }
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
                actions = {
                    TextButton(onClick = { reordering = !reordering }) {
                        Text(
                            stringResource(
                                if (reordering) R.string.categories_reordered else R.string.categories_reorder,
                            ),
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
            state = listState,
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(stringResource(R.string.categories_hint), style = MaterialTheme.typography.bodyMedium)
            }
            itemsIndexed(categories, key = { _, category -> category.id }) { index, category ->
                if (reordering) {
                    MovableRow(
                        category = category,
                        canMoveUp = index > 0,
                        canMoveDown = index < categories.lastIndex,
                        onMove = { up -> onMove(category, up) },
                    )
                } else {
                    CategoryRow(category = category, onClick = { onEdit(category) })
                }
                HorizontalDivider()
            }
            item { AddAndCredit(onAdd) }
        }
    }
}

@Composable
private fun AddAndCredit(onAdd: () -> Unit) {
    Column(modifier = Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth()) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.categories_add), modifier = Modifier.padding(start = 8.dp))
        }
        // Attribution required by the Open Database License of the product databases (DECISIONI.md).
        Text(
            text = stringResource(R.string.categories_open_data_credit),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CategoryRow(
    category: Category,
    onClick: () -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.categories_edit), onClick = onClick)
                .padding(vertical = 8.dp),
    ) {
        CategoryTile(category.style)
        Text(category.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Icon(
            painter = painterResource(R.drawable.ic_forward),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MovableRow(
    category: Category,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMove: (up: Boolean) -> Unit,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        CategoryTile(category.style)
        Text(category.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = { onMove(true) }, enabled = canMoveUp) {
            Icon(
                painter = painterResource(R.drawable.ic_up),
                contentDescription = stringResource(R.string.categories_up, category.name),
            )
        }
        IconButton(onClick = { onMove(false) }, enabled = canMoveDown) {
            Icon(
                painter = painterResource(R.drawable.ic_down),
                contentDescription = stringResource(R.string.categories_down, category.name),
            )
        }
    }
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
                        CategoryTile(other.style, modifier = Modifier.padding(start = 8.dp), size = 32.dp)
                        Text(text = other.name, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = target != NO_CATEGORY,
                onClick = { onDelete(target) },
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) {
                Text(stringResource(R.string.categories_delete))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
