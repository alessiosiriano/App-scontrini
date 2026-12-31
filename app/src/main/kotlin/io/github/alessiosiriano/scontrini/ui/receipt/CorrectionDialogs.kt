package io.github.alessiosiriano.scontrini.ui.receipt

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.core.receipt.Quantity
import io.github.alessiosiriano.scontrini.core.receipt.storeKey
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptLine
import io.github.alessiosiriano.scontrini.ui.category.CategoryTile
import io.github.alessiosiriano.scontrini.ui.common.UserInput

/**
 * Correction of one product (scelta E1), or a new product when [line] is null. Name and category are remembered for
 * the same product on other receipts; the form says so.
 */
@Composable
fun ItemEditDialog(
    line: ReceiptLine?,
    categories: List<Category>,
    onSave: (ItemDraft) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val form = rememberItemForm(line)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (line == null) R.string.edit_item_add_title else R.string.edit_item_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ItemFormFields(form, line, categories)
                if (onDelete != null) {
                    OutlinedButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.edit_item_delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            val draft = form.draft(isNew = line == null)
            TextButton(enabled = draft != null, onClick = { draft?.let(onSave) }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** The texts of the item form, kept across rotation. */
private class ItemForm(
    val name: MutableState<String>,
    val price: MutableState<String>,
    val discount: MutableState<String>,
    val pieces: MutableState<String>,
    val categoryId: MutableState<Long?>,
    val choosingCategory: MutableState<Boolean>,
) {
    val priceError: Boolean get() = price.value.isNotBlank() && UserInput.amount(price.value) == null
    val discountError: Boolean get() = discount.value.isNotBlank() && UserInput.discount(discount.value) == null
    val piecesError: Boolean get() = pieces.value.isNotBlank() && UserInput.pieces(pieces.value) == null

    /** The checked values, or null while something is invalid (a new item also needs a name). */
    fun draft(isNew: Boolean): ItemDraft? {
        val invalidAmount = priceError || discountError || piecesError
        if (invalidAmount || (isNew && name.value.isBlank())) return null
        return ItemDraft(
            name = name.value,
            price = UserInput.amount(price.value),
            discount = UserInput.discount(discount.value) ?: EuroAmount.ZERO,
            pieces = UserInput.pieces(pieces.value),
            categoryId = categoryId.value,
        )
    }
}

@Composable
private fun rememberItemForm(line: ReceiptLine?): ItemForm {
    val item = line?.item
    val discountCents = item?.discounts?.sumOf { it.cents } ?: 0L
    return ItemForm(
        name = rememberSaveable { mutableStateOf(line?.name.orEmpty()) },
        price = rememberSaveable { mutableStateOf(item?.price?.toString().orEmpty()) },
        discount =
            rememberSaveable {
                mutableStateOf(if (discountCents == 0L) "" else EuroAmount(-discountCents).toString())
            },
        pieces = rememberSaveable { mutableStateOf((item?.quantity as? Quantity.Pieces)?.count?.toString().orEmpty()) },
        categoryId = rememberSaveable { mutableStateOf(line?.category?.id) },
        choosingCategory = rememberSaveable { mutableStateOf(false) },
    )
}

@Composable
private fun ItemFormFields(
    form: ItemForm,
    line: ReceiptLine?,
    categories: List<Category>,
) {
    line?.let {
        Text(
            text = stringResource(R.string.item_printed_as, it.item.description),
            style = MaterialTheme.typography.bodySmall,
        )
    }
    OutlinedTextField(
        value = form.name.value,
        onValueChange = { form.name.value = it },
        label = { Text(stringResource(R.string.edit_item_name)) },
        isError = line == null && form.name.value.isBlank(),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
    CategoryField(
        categories = categories,
        selectedId = form.categoryId.value,
        choosing = form.choosingCategory.value,
        onToggle = { form.choosingCategory.value = !form.choosingCategory.value },
        onSelect = {
            form.categoryId.value = it
            form.choosingCategory.value = false
        },
    )
    AmountField(form.price.value, { form.price.value = it }, R.string.edit_item_price, form.priceError)
    AmountField(form.discount.value, { form.discount.value = it }, R.string.edit_item_discount, form.discountError)
    if (line?.item?.quantity !is Quantity.Weight) {
        OutlinedTextField(
            value = form.pieces.value,
            onValueChange = { form.pieces.value = it },
            label = { Text(stringResource(R.string.edit_item_pieces)) },
            isError = form.piecesError,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
    }
    Text(
        text = stringResource(R.string.edit_item_learning_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Store, date and total of the receipt. Leaving a field empty brings back what was read from the text. The category
 * belongs to the store named in the form, on all its receipts: [storeCategories] holds those already chosen.
 */
@Composable
fun HeaderEditDialog(
    content: ParsedReceipt,
    categories: List<Category>,
    storeCategories: Map<String, Long>,
    onSave: (HeaderEdit) -> Unit,
    onDismiss: () -> Unit,
) {
    var store by rememberSaveable { mutableStateOf(content.store.orEmpty()) }
    var date by rememberSaveable { mutableStateOf(content.date?.let(UserInput::formatDate).orEmpty()) }
    var total by rememberSaveable { mutableStateOf(content.total?.toString().orEmpty()) }
    var newCategory by rememberSaveable { mutableStateOf<Long?>(null) }
    var categoryChanged by rememberSaveable { mutableStateOf(false) }
    val savedCategory = categoryOfStore(store, content.store, storeCategories)
    val dateValue = if (date.isBlank()) null else UserInput.date(date)
    val totalValue = if (total.isBlank()) null else UserInput.amount(total)
    val dateError = date.isNotBlank() && dateValue == null
    val totalError = total.isNotBlank() && totalValue == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_header_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PlainField(store, { store = it }, R.string.edit_header_store)
                if (store.isNotBlank()) {
                    StoreCategoryField(
                        categories = categories,
                        selectedId = if (categoryChanged) newCategory else savedCategory,
                        onSelect = {
                            newCategory = it
                            categoryChanged = true
                        },
                    )
                }
                PlainField(date, { date = it }, R.string.edit_header_date, dateError)
                AmountField(total, { total = it }, R.string.edit_header_total, totalError)
                Text(
                    text = stringResource(R.string.edit_header_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = !dateError && !totalError,
                onClick = {
                    val chosen = if (categoryChanged) newCategory else savedCategory
                    val category = StoreCategoryEdit(chosen).takeIf { chosen != storeCategories[storeKey(store)] }
                    onSave(HeaderEdit(store.ifBlank { null }, dateValue, totalValue, category))
                },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** The category of a whole store, "Nessuna" for most of them. */
@Composable
internal fun StoreCategoryField(
    categories: List<Category>,
    selectedId: Long?,
    onSelect: (Long?) -> Unit,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    val select = { id: Long? ->
        choosing = false
        onSelect(id)
    }
    CategoryField(
        categories = categories,
        selectedId = selectedId,
        choosing = choosing,
        onToggle = { choosing = !choosing },
        onSelect = select,
        label = R.string.edit_header_store_category,
        onSelectNone = { select(null) },
    )
    Text(
        text = stringResource(R.string.edit_header_store_category_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Asked before reading the text again of a receipt whose products were corrected. */
@Composable
fun RereadCorrectedDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reread_corrected_title)) },
        text = { Text(stringResource(R.string.reread_corrected_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.reread_corrected_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
internal fun CategoryField(
    categories: List<Category>,
    selectedId: Long?,
    choosing: Boolean,
    onToggle: () -> Unit,
    onSelect: (Long) -> Unit,
    @StringRes label: Int = R.string.edit_item_category,
    /** Offers "Nessuna" as the first choice. */
    onSelectNone: (() -> Unit)? = null,
) {
    val selected = categories.firstOrNull { it.id == selectedId }
    val none = if (onSelectNone == null) R.string.item_category_unassigned else R.string.edit_category_none
    OutlinedButton(onClick = onToggle, modifier = Modifier.fillMaxWidth()) {
        CategoryTile(selected?.style, size = 28.dp)
        Text(
            stringResource(label, selected?.name ?: stringResource(none)),
            modifier = Modifier.padding(start = 8.dp),
        )
    }
    if (choosing) {
        Column {
            onSelectNone?.let { ChoiceRow(selected == null, it) { Text(stringResource(none)) } }
            categories.forEach { category ->
                ChoiceRow(category.id == selectedId, { onSelect(category.id) }) {
                    CategoryTile(category.style, modifier = Modifier.padding(end = 8.dp), size = 32.dp)
                    Text(category.name)
                }
            }
        }
    }
}

/** One choice of a list, all of it tappable; [content] says what it is. */
@Composable
private fun ChoiceRow(
    selected: Boolean,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(vertical = 4.dp),
    ) {
        RadioButton(selected = selected, onClick = null, modifier = Modifier.padding(end = 8.dp))
        content()
    }
}

@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes label: Int,
    isError: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        isError = isError,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

@Composable
private fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    @StringRes label: Int,
    isError: Boolean,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        isError = isError,
        supportingText = if (isError) ({ Text(stringResource(R.string.edit_amount_invalid)) }) else null,
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}
