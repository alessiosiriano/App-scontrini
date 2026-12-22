package io.github.alessiosiriano.scontrini.ui.category

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.alessiosiriano.scontrini.R

/** The emoji suited to shopping, by kind, and a field for any other one from the phone's keyboard. */
@Composable
internal fun EmojiPicker(
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(CELL_SIZE),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier,
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { KeyboardField(onSelect) }
        EmojiGroup.entries.forEach { group ->
            item(key = group.name, span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(group.title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = 12.dp).semantics { heading() },
                )
            }
            items(group.emoji, key = { "${group.name}-$it" }) { emoji ->
                EmojiCell(emoji, selected = emoji == selected, onClick = { onSelect(emoji) })
            }
        }
    }
}

@Composable
private fun EmojiCell(
    emoji: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    val chosen =
        Modifier
            .background(MaterialTheme.colorScheme.primaryContainer, shape)
            .border(2.dp, MaterialTheme.colorScheme.primary, shape)
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .sizeIn(minHeight = CELL_SIZE)
                .then(if (selected) chosen else Modifier)
                .clip(shape)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
    ) {
        Text(text = emoji, fontSize = 28.sp, lineHeight = 36.sp, maxLines = 1)
    }
}

/** Takes the emoji as soon as it is typed; letters alone show what is expected. */
@Composable
private fun KeyboardField(onSelect: (String) -> Unit) {
    var typed by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(
        value = typed,
        onValueChange = {
            typed = it
            lastEmoji(it)?.let(onSelect)
        },
        label = { Text(stringResource(R.string.category_emoji_keyboard)) },
        supportingText = { Text(stringResource(R.string.category_emoji_keyboard_hint)) },
        isError = typed.isNotBlank() && lastEmoji(typed) == null,
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

private val CELL_SIZE = 52.dp
