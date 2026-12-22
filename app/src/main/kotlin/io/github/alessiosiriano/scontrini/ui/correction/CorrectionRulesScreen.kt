package io.github.alessiosiriano.scontrini.ui.correction

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import io.github.alessiosiriano.scontrini.domain.category.CorrectionRule
import io.github.alessiosiriano.scontrini.ui.category.CategoryTile

@Composable
fun CorrectionRulesScreen(
    viewModel: CorrectionRulesViewModel,
    onBack: () -> Unit,
) {
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val query by viewModel.query.collectAsStateWithLifecycle()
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
    // The printed text of the correction being changed or forgotten, or null.
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var forgetting by rememberSaveable { mutableStateOf<String?>(null) }
    RulesContent(
        rules = rules,
        query = query,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onSearch = viewModel::search,
        onEdit = { editing = it.printed },
        onForget = { forgetting = it.printed },
    )
    val list = rules.orEmpty()
    list.firstOrNull { it.printed == editing }?.let { rule ->
        EditDialog(
            rule = rule,
            categories = categories,
            onSave = { name, categoryId ->
                viewModel.update(rule.printed, name, categoryId)
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
    list.firstOrNull { it.printed == forgetting }?.let { rule ->
        AlertDialog(
            onDismissRequest = { forgetting = null },
            title = { Text(stringResource(R.string.corrections_forget_title)) },
            text = { Text(stringResource(R.string.corrections_forget_message, rule.name ?: rule.printed)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.forget(rule.printed)
                    forgetting = null
                }) { Text(stringResource(R.string.corrections_forget)) }
            },
            dismissButton = {
                TextButton(onClick = { forgetting = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** In the dialog: "Nessuna, decide l'app" instead of a category. */
private const val NO_CATEGORY = -1L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RulesContent(
    rules: List<CorrectionRule>?,
    query: String,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onSearch: (String) -> Unit,
    onEdit: (CorrectionRule) -> Unit,
    onForget: (CorrectionRule) -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.corrections_title)) },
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
        if (rules == null) {
            CircularProgressIndicator(modifier = Modifier.padding(innerPadding).padding(24.dp))
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item { Text(stringResource(R.string.corrections_hint), style = MaterialTheme.typography.bodyMedium) }
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = onSearch,
                    label = { Text(stringResource(R.string.corrections_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (rules.isEmpty()) {
                val empty = if (query.isBlank()) R.string.corrections_empty else R.string.corrections_no_match
                item { Text(stringResource(empty), style = MaterialTheme.typography.bodyLarge) }
            }
            items(rules, key = { it.printed }) { rule ->
                RuleRow(rule = rule, onEdit = { onEdit(rule) }, onForget = { onForget(rule) })
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun RuleRow(
    rule: CorrectionRule,
    onEdit: () -> Unit,
    onForget: () -> Unit,
) {
    val title = rule.name ?: rule.printed
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            // Without a category the app decides: nothing to show.
            rule.category?.let { CategoryTile(it.style) }
            Column(
                modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge)
                if (rule.name != null) {
                    Text(
                        text = stringResource(R.string.corrections_printed, rule.printed),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Text(
                    text =
                        rule.category?.let { stringResource(R.string.corrections_category, it.name) }
                            ?: stringResource(R.string.corrections_category_none),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(text = storesText(rule.stores), style = MaterialTheme.typography.bodySmall)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val editLabel = stringResource(R.string.corrections_edit_of, title)
            val forgetLabel = stringResource(R.string.corrections_forget_of, title)
            TextButton(onClick = onEdit, modifier = Modifier.semantics { contentDescription = editLabel }) {
                Text(stringResource(R.string.corrections_edit))
            }
            TextButton(onClick = onForget, modifier = Modifier.semantics { contentDescription = forgetLabel }) {
                Text(stringResource(R.string.corrections_forget))
            }
        }
    }
}

/** "Negozi: Lidl, Coop", with "non riconosciuto" for a store that was not recognised. */
@Composable
private fun storesText(stores: List<String?>): String {
    val unknown = stringResource(R.string.corrections_store_unknown)
    val names = stores.joinToString(", ") { it ?: unknown }
    return pluralStringResource(R.plurals.corrections_stores, stores.size, names)
}

/** Name (blank: the printed text) and category ("Nessuna": the app decides) of one correction. */
@Composable
private fun EditDialog(
    rule: CorrectionRule,
    categories: List<Category>,
    onSave: (name: String?, categoryId: Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(rule.name.orEmpty()) }
    var category by rememberSaveable { mutableLongStateOf(rule.category?.id ?: NO_CATEGORY) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.corrections_edit_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.corrections_printed, rule.printed),
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.edit_item_name)) },
                    supportingText = { Text(stringResource(R.string.corrections_edit_name_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(modifier = Modifier.selectableGroup()) {
                    CategoryOption(
                        label = stringResource(R.string.corrections_category_none_option),
                        selected = category == NO_CATEGORY,
                        onSelect = { category = NO_CATEGORY },
                    )
                    categories.forEach { option ->
                        CategoryOption(
                            label = option.name,
                            style = option.style,
                            selected = category == option.id,
                            onSelect = { category = option.id },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim().ifEmpty { null }, category.takeIf { it != NO_CATEGORY }) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
private fun CategoryOption(
    label: String,
    selected: Boolean,
    onSelect: () -> Unit,
    style: CategoryStyle? = null,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
                .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null)
        style?.let { CategoryTile(it, modifier = Modifier.padding(start = 8.dp), size = 32.dp) }
        Text(text = label, modifier = Modifier.padding(start = 8.dp))
    }
}
