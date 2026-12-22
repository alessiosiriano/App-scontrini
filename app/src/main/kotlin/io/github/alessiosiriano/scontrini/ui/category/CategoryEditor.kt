package io.github.alessiosiriano.scontrini.ui.category

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle

private enum class EditorPage(
    @param:StringRes val title: Int?,
) {
    MAIN(null),
    EMOJI(R.string.category_emoji_title),
    COLOR(R.string.category_color_title),
}

/** Name, emoji and colour of a category; [initial] is null for a new one, which starts with [newStyle]. */
@Composable
internal fun CategoryEditor(
    initial: Category?,
    newStyle: CategoryStyle,
    onSave: (String, CategoryStyle) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val start = initial?.style ?: newStyle
    var page by rememberSaveable { mutableStateOf(EditorPage.MAIN) }
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var emoji by rememberSaveable { mutableStateOf(start.emoji) }
    var color by rememberSaveable { mutableIntStateOf(start.color) }
    val back = { if (page == EditorPage.MAIN) onClose() else page = EditorPage.MAIN }
    BackHandler(onBack = back)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            val main = if (initial == null) R.string.categories_add else R.string.categories_edit
            EditorTopBar(title = page.title ?: main, onBack = back)
        },
    ) { innerPadding ->
        val pageModifier = Modifier.fillMaxSize().padding(innerPadding).imePadding()
        val style = CategoryStyle(emoji, color)
        when (page) {
            EditorPage.MAIN -> {
                EditorForm(
                    name = name,
                    style = style,
                    onName = { name = it },
                    onColor = { color = it },
                    onOpenPage = { page = it },
                    onSave = { onSave(name, style) },
                    onDelete = onDelete.takeIf { initial != null },
                    modifier = pageModifier,
                )
            }

            EditorPage.EMOJI -> {
                EmojiPicker(
                    selected = emoji,
                    onSelect = {
                        emoji = it
                        page = EditorPage.MAIN
                    },
                    modifier = pageModifier,
                )
            }

            EditorPage.COLOR -> {
                ColorPicker(
                    name = name,
                    initial = style,
                    onSelect = {
                        color = it
                        page = EditorPage.MAIN
                    },
                    modifier = pageModifier,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditorTopBar(
    @StringRes title: Int,
    onBack: () -> Unit,
) {
    TopAppBar(
        title = { Text(stringResource(title)) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
    )
}

@Composable
private fun EditorForm(
    name: String,
    style: CategoryStyle,
    onName: (String) -> Unit,
    onColor: (Int) -> Unit,
    onOpenPage: (EditorPage) -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CategoryTile(style, size = 72.dp)
            OutlinedButton(onClick = { onOpenPage(EditorPage.EMOJI) }) {
                Text(stringResource(R.string.category_emoji_change))
            }
        }
        OutlinedTextField(
            value = name,
            onValueChange = onName,
            label = { Text(stringResource(R.string.edit_item_name)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(stringResource(R.string.category_color_title), style = MaterialTheme.typography.titleMedium)
        PaletteChoice(selected = style.color, onSelect = onColor)
        OutlinedButton(onClick = { onOpenPage(EditorPage.COLOR) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.category_color_other))
        }
        Button(onClick = onSave, enabled = name.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.action_save))
        }
        if (onDelete != null) {
            OutlinedButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.categories_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
