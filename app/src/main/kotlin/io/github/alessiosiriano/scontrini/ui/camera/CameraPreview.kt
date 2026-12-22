package io.github.alessiosiriano.scontrini.ui.camera

import android.content.Context
import android.util.Log
import androidx.camera.core.CameraState
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.CameraController
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.alessiosiriano.scontrini.R
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** Camera preview with the receipt frame on top and, below it, the hint and the shutter button. */
@Composable
internal fun CameraWithFrame(
    busy: Boolean,
    retryPath: String?,
    onShutter: (LifecycleCameraController) -> Unit,
    onPickFromGallery: () -> Unit,
    onRetry: (LifecycleCameraController, path: String) -> Unit,
    onPreviewSized: (width: Int, height: Int) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller =
        remember {
            LifecycleCameraController(context).apply {
                setEnabledUseCases(CameraController.IMAGE_CAPTURE)
                // Small receipt print needs detail more than speed.
                imageCaptureMode = ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
            }
        }
    DisposableEffect(lifecycleOwner) {
        controller.bindToLifecycle(lifecycleOwner)
        onDispose { controller.unbind() }
    }
    val ready = rememberCameraReady(controller)
    // A shot to take again waits until the camera is open (it may be restarting); the ViewModel gives up after a while.
    LaunchedEffect(retryPath, ready) {
        if (retryPath != null && ready) onRetry(controller, retryPath)
    }
    val previewDescription = stringResource(R.string.camera_preview_description)
    Column(modifier = Modifier.fillMaxSize()) {
        // The frame is drawn over the preview area only, so the controls below never cover it.
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .onSizeChanged { onPreviewSized(it.width, it.height) },
        ) {
            AndroidView(
                factory = { viewContext ->
                    PreviewView(viewContext).apply {
                        // Plays well with screen transitions (no black or flickering frames).
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        this.controller = controller
                    }
                },
                modifier = Modifier.fillMaxSize().semantics { contentDescription = previewDescription },
            )
            ReceiptFrame(modifier = Modifier.fillMaxSize())
        }
        Controls(
            busy = busy,
            ready = ready,
            onShutter = { onShutter(controller) },
            onPickFromGallery = onPickFromGallery,
        )
    }
}

@Composable
private fun Controls(
    busy: Boolean,
    ready: Boolean,
    onShutter: () -> Unit,
    onPickFromGallery: () -> Unit,
) {
    val savingDescription = stringResource(R.string.camera_saving)
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.camera_hint),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        // The buttons keep the same size while saving: a change in the layout resizes the preview, and some
        // phones then restart the camera, which cancels the photo being taken.
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
            GalleryButton(enabled = !busy, onClick = onPickFromGallery)
            Button(onClick = onShutter, enabled = ready && !busy, modifier = Modifier.weight(1f)) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.camera_shutter),
                        modifier = Modifier.alpha(if (busy) 0f else 1f),
                    )
                    if (busy) {
                        CircularProgressIndicator(
                            strokeWidth = 2.dp,
                            modifier =
                                Modifier.size(16.dp).semantics {
                                    contentDescription = savingDescription
                                    liveRegion = LiveRegionMode.Polite
                                },
                        )
                    }
                }
            }
        }
    }
}

/** Picks a photo already on the phone instead of taking one; also shown when there is no camera to use. */
@Composable
internal fun GalleryButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(
            painter = painterResource(R.drawable.ic_gallery),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Text(stringResource(R.string.camera_gallery), modifier = Modifier.padding(start = 8.dp))
    }
}

/**
 * True once the camera is open, so that the shutter is not offered while it is still starting. If the camera does
 * not report that it is open within a few seconds, the shutter is enabled anyway: a shot then fails with a message
 * instead of the screen staying stuck.
 */
@Composable
private fun rememberCameraReady(controller: LifecycleCameraController): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var ready by remember { mutableStateOf(false) }
    LaunchedEffect(controller, lifecycleOwner) {
        ready = false
        val stateOf =
            withTimeoutOrNull(READY_TIMEOUT_MS) {
                // The camera information exists only once the camera has been bound.
                var info = controller.cameraInfo
                while (info == null) {
                    delay(READY_POLL_MS)
                    info = controller.cameraInfo
                }
                info.cameraState
            }
        if (stateOf == null) {
            ready = true
            return@LaunchedEffect
        }
        var reported = false
        val observer =
            Observer<CameraState> { state ->
                state.error?.let { Log.w(LOG_TAG, "Camera state ${state.type}, error ${it.code}", it.cause) }
                reported = reported || state.type == CameraState.Type.OPEN
                ready = state.type == CameraState.Type.OPEN
            }
        stateOf.observe(lifecycleOwner, observer)
        try {
            delay(READY_TIMEOUT_MS)
            // Never reported open in time: let the user try anyway.
            if (!reported) ready = true
            awaitCancellation()
        } finally {
            stateOf.removeObserver(observer)
        }
    }
    return ready
}

/**
 * Darkens everything outside a tall rectangle shaped like a receipt. The whole picture is saved, and the frame
 * becomes its crop (see [ReceiptFrameGeometry]).
 */
@Composable
private fun ReceiptFrame(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val frame = ReceiptFrameGeometry.frame(size.width, size.height)
        val topLeft = Offset(frame.left, frame.top)
        val frameSize = Size(frame.width, frame.height)
        val corner = CornerRadius(16.dp.toPx())
        drawRect(Color.Black.copy(alpha = DIM_ALPHA))
        drawRoundRect(Color.Transparent, topLeft, frameSize, corner, blendMode = BlendMode.Clear)
        drawRoundRect(Color.White, topLeft, frameSize, corner, style = Stroke(width = 3.dp.toPx()))
    }
}

/**
 * Writes the photo to [path]; exactly one of the callbacks runs, on the main thread. [onError] receives the
 * CameraX error code (`ImageCapture.ERROR_*`) and the class of the underlying error, or [CAMERA_NOT_READY].
 * The error is also written to the phone's own log (never sent anywhere). A shutter press before
 * the camera has started (or after it failed to start) is reported as an error instead of crashing.
 */
internal fun LifecycleCameraController.takePictureTo(
    path: String,
    context: Context,
    onSaved: () -> Unit,
    onError: (code: Int, cause: String?) -> Unit,
) {
    try {
        takePicture(
            ImageCapture.OutputFileOptions.Builder(File(path)).build(),
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) = onSaved()

                override fun onError(exception: ImageCaptureException) {
                    Log.w(LOG_TAG, "Capture failed (${exception.imageCaptureError})", exception)
                    // Only the kind of the underlying error, if there is one; the full error is in the log above.
                    val cause =
                        exception.cause
                            ?.javaClass
                            ?.simpleName
                            ?.takeIf { it.isNotEmpty() }
                    onError(exception.imageCaptureError, cause)
                }
            },
        )
    } catch (e: IllegalStateException) {
        Log.w(LOG_TAG, "Camera not ready", e)
        onError(CAMERA_NOT_READY, null)
    }
}

/** Error code shown to the user when the shutter is pressed before the camera has started. */
internal const val CAMERA_NOT_READY = -1

private const val LOG_TAG = "ScontriniCamera"
private const val READY_TIMEOUT_MS = 4_000L
private const val READY_POLL_MS = 100L

private const val DIM_ALPHA = 0.45f
