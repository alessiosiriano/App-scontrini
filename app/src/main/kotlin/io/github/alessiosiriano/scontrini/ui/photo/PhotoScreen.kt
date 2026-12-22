package io.github.alessiosiriano.scontrini.ui.photo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.data.photo.framed
import io.github.alessiosiriano.scontrini.domain.receipt.Crop
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.ui.common.decodePhoto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val VIEWER_SIDES_PX = listOf(2400, 1200)
private const val MAX_ZOOM = 8f

/** The photo of a receipt at full screen: zoom with two fingers, turn it, crop it (the file is never changed). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoScreen(
    viewModel: PhotoViewModel,
    onBack: () -> Unit,
) {
    val state by viewModel.photo.collectAsStateWithLifecycle()
    val saveFailed by viewModel.saveFailed.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val saveFailedText = stringResource(R.string.receipt_save_failed)
    LaunchedEffect(saveFailed) {
        if (saveFailed) {
            snackbarHostState.showSnackbar(saveFailedText)
            viewModel.saveFailedShown()
        }
    }
    GalleryMessage(viewModel, snackbarHostState)
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.photo_title)) },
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
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.Center) {
            when (val current = state) {
                PhotoState.Loading -> CircularProgressIndicator()
                PhotoState.Missing -> Text(stringResource(R.string.photo_unavailable))
                is PhotoState.Ready -> ReadyPhoto(current, viewModel)
            }
        }
    }
}

/** Says whether the photo reached the gallery. */
@Composable
private fun GalleryMessage(
    viewModel: PhotoViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val gallerySave by viewModel.gallerySave.collectAsStateWithLifecycle()
    val savedText = stringResource(R.string.photo_gallery_saved)
    val failedText = stringResource(R.string.photo_gallery_failed)
    LaunchedEffect(gallerySave) {
        val text =
            when (gallerySave) {
                GallerySave.SAVED -> savedText
                GallerySave.FAILED -> failedText
                GallerySave.RUNNING, null -> return@LaunchedEffect
            }
        snackbarHostState.showSnackbar(text)
        viewModel.gallerySaveShown()
    }
}

@Composable
private fun ReadyPhoto(
    state: PhotoState.Ready,
    viewModel: PhotoViewModel,
) {
    val contentResolver = LocalContext.current.contentResolver
    val turns = state.frame.quarterTurns
    // The whole photo, turned: cropping is done on it, and the view shows the part kept. It carries the turns it
    // was made for, so that a crop is never shown or edited on a photo still turned the old way.
    val turned by produceState<TurnedPhoto>(initialValue = TurnedPhoto.Loading, state.photoUri, turns) {
        value =
            withContext(Dispatchers.IO) {
                // A very large photo that does not fit in memory once turned is tried again at a smaller size.
                VIEWER_SIDES_PX
                    .firstNotNullOfOrNull { side ->
                        val decoded = decodePhoto(contentResolver, state.photoUri, side) ?: return@withContext null
                        runCatchingMemory { decoded.framed(PhotoFrame(turns)) }
                    }?.let { TurnedPhoto.Ready(turns, it.asImageBitmap()) } ?: TurnedPhoto.Unavailable
            } ?: TurnedPhoto.Unavailable
    }
    var cropping by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = cropping) { cropping = false }
    when (val photo = turned) {
        TurnedPhoto.Loading -> {
            CircularProgressIndicator()
        }

        TurnedPhoto.Unavailable -> {
            Text(stringResource(R.string.photo_unavailable))
        }

        is TurnedPhoto.Ready -> {
            if (photo.turns != turns) {
                CircularProgressIndicator()
            } else if (cropping) {
                CropEditor(
                    bitmap = photo.bitmap,
                    initial = state.frame.crop,
                    onCancel = { cropping = false },
                    onSave = { crop ->
                        viewModel.setCrop(crop)
                        cropping = false
                    },
                )
            } else {
                FramedView(
                    turned = photo.bitmap,
                    crop = state.frame.crop,
                    onTurn = viewModel::turnClockwise,
                    onCrop = { cropping = true },
                    galleryButton = { GalleryButton(viewModel) },
                )
            }
        }
    }
}

private sealed interface TurnedPhoto {
    data object Loading : TurnedPhoto

    data object Unavailable : TurnedPhoto

    class Ready(
        val turns: Int,
        val bitmap: ImageBitmap,
    ) : TurnedPhoto
}

/** Bitmap work that may not fit in memory on a very large photo: then the step is skipped. */
private inline fun <T> runCatchingMemory(block: () -> T): T? =
    try {
        block()
    } catch (_: OutOfMemoryError) {
        null
    }

@Composable
private fun GalleryButton(viewModel: PhotoViewModel) {
    val gallerySave by viewModel.gallerySave.collectAsStateWithLifecycle()
    OutlinedButton(
        onClick = viewModel::saveToGallery,
        enabled = gallerySave != GallerySave.RUNNING,
        modifier = Modifier.fillMaxWidth(),
    ) { Text(stringResource(R.string.photo_gallery_save)) }
}

@Composable
private fun FramedView(
    turned: ImageBitmap,
    crop: Crop?,
    onTurn: () -> Unit,
    onCrop: () -> Unit,
    galleryButton: @Composable () -> Unit,
) {
    val shown by produceState(initialValue = turned, turned, crop) {
        value =
            if (crop == null) {
                turned
            } else {
                withContext(Dispatchers.Default) {
                    runCatchingMemory { turned.asAndroidBitmap().framed(PhotoFrame(crop = crop)).asImageBitmap() }
                        ?: turned
                }
            }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        ZoomableImage(shown, modifier = Modifier.weight(1f).fillMaxWidth())
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(if (crop == null) R.string.photo_zoom_hint else R.string.photo_cropped_hint),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onTurn, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.photo_turn))
                }
                Button(onClick = onCrop, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.photo_crop))
                }
            }
            galleryButton()
        }
    }
}

/** Two fingers zoom and move the photo; a double tap brings it back to its size. */
@Composable
private fun ZoomableImage(
    bitmap: ImageBitmap,
    modifier: Modifier = Modifier,
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    val transformState =
        rememberTransformableState { _, zoomChange, panChange, _ ->
            scale = (scale * zoomChange).coerceIn(1f, MAX_ZOOM)
            offset = if (scale == 1f) Offset.Zero else offset + panChange
        }
    Box(
        modifier =
            modifier
                .clipToBounds()
                .pointerInput(bitmap) {
                    detectTapGestures(onDoubleTap = {
                        scale = 1f
                        offset = Offset.Zero
                    })
                }.transformable(transformState),
    ) {
        Image(
            bitmap = bitmap,
            contentDescription = stringResource(R.string.receipt_photo_description),
            contentScale = ContentScale.Fit,
            modifier =
                Modifier.fillMaxSize().graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = offset.x
                    translationY = offset.y
                },
        )
    }
}
