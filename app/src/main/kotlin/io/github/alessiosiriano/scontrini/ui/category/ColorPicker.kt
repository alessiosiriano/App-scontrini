package io.github.alessiosiriano.scontrini.ui.category

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import io.github.alessiosiriano.scontrini.ui.theme.ScontriniTheme

/** The ready-made colours. */
@Composable
internal fun PaletteChoice(
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    val names = stringArrayResource(R.array.category_palette)
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.selectableGroup(),
    ) {
        CategoryStyle.PALETTE.forEachIndexed { index, color ->
            Box(
                contentAlignment = Alignment.Center,
                modifier =
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .selectable(
                            selected = color == selected,
                            role = Role.RadioButton,
                            onClick = { onSelect(color) },
                        ).semantics { contentDescription = names[index] }
                        .padding(4.dp)
                        .background(color.toColor(), CircleShape),
            ) {
                if (color == selected) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = Color.White)
                }
            }
        }
    }
}

/** Any colour: how strong and how light it is on the square, which one on the bar below. */
@Composable
internal fun ColorPicker(
    name: String,
    initial: CategoryStyle,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val start = remember { initial.color.toHsv() }
    var hue by rememberSaveable { mutableFloatStateOf(start[0]) }
    var saturation by rememberSaveable { mutableFloatStateOf(start[1]) }
    var brightness by rememberSaveable { mutableFloatStateOf(start[2]) }
    val color = Color.hsv(hue, saturation, brightness).toArgb() and RGB_MASK
    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.category_color_hint), style = MaterialTheme.typography.bodyMedium)
        val shades = stringResource(R.string.category_color_shades)
        Canvas(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .semantics { contentDescription = shades }
                    .onDragPosition { x, y ->
                        saturation = x
                        brightness = 1f - y
                    },
        ) {
            drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
            drawHandle(Offset(size.width * saturation, size.height * (1f - brightness)), color.toColor())
        }
        HueBar(hue = hue, onHue = { hue = it })
        val shown = CategoryStyle(initial.emoji, color)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            listOf(false, true).forEach { dark -> StylePreview(name, shown, dark, Modifier.weight(1f)) }
        }
        Text(
            text = stringResource(R.string.category_color_readable),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = { onSelect(color) }, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.category_color_use))
        }
    }
}

@Composable
private fun HueBar(
    hue: Float,
    onHue: (Float) -> Unit,
) {
    val hues = stringResource(R.string.category_color_hues)
    Canvas(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .semantics {
                    contentDescription = hues
                    // A screen reader moves it like any slider.
                    progressBarRangeInfo = ProgressBarRangeInfo(hue, 0f..MAX_HUE)
                    setProgress { target ->
                        onHue(target.coerceIn(0f, MAX_HUE))
                        true
                    }
                }.onDragPosition { x, _ -> onHue(x * MAX_HUE) },
    ) {
        drawRect(Brush.horizontalGradient(HUES))
        drawHandle(Offset(size.width * hue / MAX_HUE, center.y), Color.hsv(hue, 1f, 1f))
    }
}

/** The category as it will look with the light or the dark theme. */
@Composable
private fun StylePreview(
    name: String,
    style: CategoryStyle,
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    ScontriniTheme(darkTheme = dark) {
        val shape = RoundedCornerShape(16.dp)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = shape,
            modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text =
                        stringResource(
                            if (dark) R.string.category_preview_dark else R.string.category_preview_light,
                        ),
                    style = MaterialTheme.typography.labelMedium,
                )
                CategoryTile(style)
                Text(
                    text = name.ifBlank { stringResource(R.string.edit_item_name) },
                    style = MaterialTheme.typography.labelLarge,
                    color = categoryTextColor(style),
                )
            }
        }
    }
}

/**
 * Reports where the finger is, from 0 to 1 on each axis, from the first touch. The page does not scroll meanwhile.
 * [onPosition] is kept from the first composition: it may only write to remembered state.
 */
private fun Modifier.onDragPosition(onPosition: (x: Float, y: Float) -> Unit): Modifier =
    pointerInput(Unit) {
        val report = { at: Offset ->
            onPosition((at.x / size.width).coerceIn(0f, 1f), (at.y / size.height).coerceIn(0f, 1f))
        }
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            report(down.position)
            drag(down.id) { change ->
                change.consume()
                report(change.position)
            }
        }
    }

private fun DrawScope.drawHandle(
    center: Offset,
    color: Color,
) {
    val radius = 12.dp.toPx()
    // Kept inside, so that it is whole also at the edges.
    val inside =
        Offset(center.x.coerceIn(radius, size.width - radius), center.y.coerceIn(radius, size.height - radius))
    drawCircle(color, radius, inside)
    drawCircle(Color.Black, radius, inside, style = Stroke(4.dp.toPx()))
    drawCircle(Color.White, radius, inside, style = Stroke(2.dp.toPx()))
}

/** Hue (0-360), saturation and brightness (0-1) of a 0xRRGGBB colour. */
private fun Int.toHsv(): FloatArray = FloatArray(HSV_PARTS).also { android.graphics.Color.colorToHSV(this, it) }

private const val RGB_MASK = 0xFFFFFF
private const val HSV_PARTS = 3
private const val MAX_HUE = 360f
private const val HUE_STEP = 60
private val HUES = (0..MAX_HUE.toInt() step HUE_STEP).map { Color.hsv(it.toFloat(), 1f, 1f) }
