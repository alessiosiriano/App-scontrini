package io.github.alessiosiriano.scontrini.ui.photo

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.receipt.Crop

private const val DIM_ALPHA = 0.55f

/** Smallest crop the handles allow, as a fraction of each side. */
private const val MIN_SIDE = 2 * Crop.MIN_SIZE

/** What a drag moves: one corner, or the whole rectangle when it starts inside it. */
internal enum class Handle { TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT, MOVE }

/** The crop being edited, as fractions of the turned photo. */
internal class CropDraft(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
) {
    var left by mutableFloatStateOf(left)
    var top by mutableFloatStateOf(top)
    var right by mutableFloatStateOf(right)
    var bottom by mutableFloatStateOf(bottom)

    fun reset() {
        left = 0f
        top = 0f
        right = 1f
        bottom = 1f
    }

    fun drag(
        handle: Handle,
        dx: Float,
        dy: Float,
    ) {
        // Clamped so that it can never throw, even when rounding leaves a side a hair under MIN_SIDE.
        when (handle) {
            Handle.TOP_LEFT -> {
                left = (left + dx).coerceAtMost(right - MIN_SIDE).coerceAtLeast(0f)
                top = (top + dy).coerceAtMost(bottom - MIN_SIDE).coerceAtLeast(0f)
            }

            Handle.TOP_RIGHT -> {
                right = (right + dx).coerceAtLeast(left + MIN_SIDE).coerceAtMost(1f)
                top = (top + dy).coerceAtMost(bottom - MIN_SIDE).coerceAtLeast(0f)
            }

            Handle.BOTTOM_LEFT -> {
                left = (left + dx).coerceAtMost(right - MIN_SIDE).coerceAtLeast(0f)
                bottom = (bottom + dy).coerceAtLeast(top + MIN_SIDE).coerceAtMost(1f)
            }

            Handle.BOTTOM_RIGHT -> {
                right = (right + dx).coerceAtLeast(left + MIN_SIDE).coerceAtMost(1f)
                bottom = (bottom + dy).coerceAtLeast(top + MIN_SIDE).coerceAtMost(1f)
            }

            Handle.MOVE -> {
                val moveX = dx.coerceAtLeast(-left).coerceAtMost(1f - right)
                val moveY = dy.coerceAtLeast(-top).coerceAtMost(1f - bottom)
                left += moveX
                right += moveX
                top += moveY
                bottom += moveY
            }
        }
    }

    fun toCrop(): Crop? = Crop.of(left, top, right, bottom)
}

/** Where the photo is drawn inside a box of [box] pixels with ContentScale.Fit. */
private fun fittedRect(
    image: Size,
    box: IntSize,
): Rect {
    if (image.isEmpty() || box.width == 0 || box.height == 0) return Rect.Zero
    val scale = minOf(box.width / image.width, box.height / image.height)
    val size = Size(image.width * scale, image.height * scale)
    val topLeft = Offset((box.width - size.width) / 2f, (box.height - size.height) / 2f)
    return Rect(topLeft, size)
}

/**
 * Drag the corners, or the inside of the rectangle, to choose the part of the receipt to keep. "Tutta la foto"
 * goes back to the whole photo.
 */
@Composable
fun CropEditor(
    bitmap: ImageBitmap,
    initial: Crop?,
    onCancel: () -> Unit,
    onSave: (Crop?) -> Unit,
) {
    val draft =
        remember(initial) {
            CropDraft(initial?.left ?: 0f, initial?.top ?: 0f, initial?.right ?: 1f, initial?.bottom ?: 1f)
        }
    var boxSize by remember { mutableStateOf(IntSize.Zero) }
    val imageRect = fittedRect(Size(bitmap.width.toFloat(), bitmap.height.toFloat()), boxSize)
    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { boxSize = it }
                    .pointerInput(imageRect) { cropGestures(draft, imageRect, 32.dp.toPx()) },
        ) {
            Image(
                bitmap = bitmap,
                contentDescription = stringResource(R.string.receipt_photo_description),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            CropOverlay(draft, imageRect, MaterialTheme.colorScheme.primary)
        }
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.photo_crop_hint), style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
                OutlinedButton(onClick = draft::reset, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.photo_crop_whole))
                }
                Button(onClick = { onSave(draft.toCrop()) }, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.photo_crop_save))
                }
            }
        }
    }
}

private suspend fun PointerInputScope.cropGestures(
    draft: CropDraft,
    imageRect: Rect,
    touchRadius: Float,
) {
    if (imageRect.width <= 0f || imageRect.height <= 0f) return
    var handle: Handle? = null
    detectDragGestures(
        onDragStart = { start -> handle = handleAt(draft, imageRect, start, touchRadius) },
        onDragEnd = { handle = null },
        onDragCancel = { handle = null },
    ) { change, amount ->
        val current = handle ?: return@detectDragGestures
        change.consume()
        draft.drag(current, amount.x / imageRect.width, amount.y / imageRect.height)
    }
}

/** The corner under the finger, else the whole rectangle if the finger is inside it, else nothing. */
private fun handleAt(
    draft: CropDraft,
    imageRect: Rect,
    point: Offset,
    touchRadius: Float,
): Handle? {
    fun at(
        x: Float,
        y: Float,
    ) = Offset(imageRect.left + x * imageRect.width, imageRect.top + y * imageRect.height)
    val corners =
        listOf(
            Handle.TOP_LEFT to at(draft.left, draft.top),
            Handle.TOP_RIGHT to at(draft.right, draft.top),
            Handle.BOTTOM_LEFT to at(draft.left, draft.bottom),
            Handle.BOTTOM_RIGHT to at(draft.right, draft.bottom),
        )
    val nearest = corners.minBy { (_, corner) -> (corner - point).getDistance() }
    val inside = Rect(at(draft.left, draft.top), at(draft.right, draft.bottom)).contains(point)
    return when {
        (nearest.second - point).getDistance() <= touchRadius -> nearest.first
        inside -> Handle.MOVE
        else -> null
    }
}

/** Darkens what is cut away and marks the rectangle and its corners. */
@Composable
private fun CropOverlay(
    draft: CropDraft,
    imageRect: Rect,
    color: Color,
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        if (imageRect.width <= 0f) return@Canvas
        val crop =
            Rect(
                Offset(imageRect.left + draft.left * imageRect.width, imageRect.top + draft.top * imageRect.height),
                Offset(imageRect.left + draft.right * imageRect.width, imageRect.top + draft.bottom * imageRect.height),
            )
        val dim = Color.Black.copy(alpha = DIM_ALPHA)
        drawRect(dim, imageRect.topLeft, Size(imageRect.width, crop.top - imageRect.top))
        drawRect(dim, Offset(imageRect.left, crop.bottom), Size(imageRect.width, imageRect.bottom - crop.bottom))
        drawRect(dim, Offset(imageRect.left, crop.top), Size(crop.left - imageRect.left, crop.height))
        drawRect(dim, Offset(crop.right, crop.top), Size(imageRect.right - crop.right, crop.height))
        drawRect(color, crop.topLeft, crop.size, style = Stroke(width = 2.dp.toPx()))
        val radius = 8.dp.toPx()
        listOf(crop.topLeft, crop.topRight, crop.bottomLeft, crop.bottomRight).forEach {
            drawCircle(color, radius, it)
        }
    }
}
