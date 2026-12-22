package io.github.alessiosiriano.scontrini.ui.camera

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.camera.view.LifecycleCameraController
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.ui.common.ImportState

/** In-app camera with a frame that shows where to place the receipt. */
@Composable
fun CameraScreen(
    viewModel: CameraViewModel,
    /** Says whether a new receipt or a further piece is being added. */
    @StringRes title: Int,
    onBack: () -> Unit,
    onReceiptSaved: (Long) -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val busy = state == ImportState.Importing
    val snackbarHostState = remember { SnackbarHostState() }
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    val hasPermission = rememberCameraPermission(askNow = hasCamera)

    HandleCaptureResult(state, viewModel, snackbarHostState, onReceiptSaved)
    // While the photo is being saved, leaving the screen would lose it.
    BackHandler(enabled = busy) { }

    // Asked for here, whatever is shown below: the answer arrives even if Android restarted the app meanwhile.
    val pickFromGallery = rememberGalleryPicker(viewModel::importFromGallery)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { CameraTopBar(title, backEnabled = !busy, onBack = onBack) },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                !hasCamera -> {
                    CameraUnavailable(R.string.camera_missing) {
                        GalleryButton(!busy, pickFromGallery, Modifier.fillMaxWidth())
                    }
                }

                hasPermission.value -> {
                    CameraWithShot(viewModel, busy, pickFromGallery)
                }

                else -> {
                    CameraUnavailable(R.string.camera_permission_needed) {
                        Button(onClick = hasPermission.ask, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.camera_permission_ask))
                        }
                        OutlinedButton(onClick = { context.openAppSettings() }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.camera_permission_settings))
                        }
                        GalleryButton(!busy, pickFromGallery, Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/** The camera, connected to the ViewModel that saves its photos. */
@Composable
private fun CameraWithShot(
    viewModel: CameraViewModel,
    busy: Boolean,
    onPickFromGallery: () -> Unit,
) {
    val context = LocalContext.current
    val retryPath by viewModel.retryPath.collectAsStateWithLifecycle()
    val shoot = { controller: LifecycleCameraController, path: String ->
        controller.takePictureTo(
            path = path,
            context = context,
            onSaved = { viewModel.onCaptureSaved(path) },
            onError = { code, cause -> viewModel.onCaptureFailed(path, code, cause) },
        )
    }
    CameraWithFrame(
        busy = busy,
        retryPath = retryPath,
        onShutter = { controller -> viewModel.capture { path -> shoot(controller, path) } },
        onPickFromGallery = onPickFromGallery,
        onRetry = { controller, path ->
            if (viewModel.onRetryStarted()) shoot(controller, path)
        },
        onPreviewSized = viewModel::onPreviewSized,
    )
}

/** The system photo picker needs no storage permission: the app only sees the photo the user picks. */
@Composable
private fun rememberGalleryPicker(onPicked: (String) -> Unit): () -> Unit {
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) onPicked(uri.toString())
        }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** Camera permission: current value and a way to ask again. */
private class CameraPermission(
    val value: Boolean,
    val ask: () -> Unit,
)

/** Asks for the camera permission once (not again after a rotation) and re-checks it when the app resumes. */
@Composable
private fun rememberCameraPermission(askNow: Boolean): CameraPermission {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasCameraPermission()) }
    var asked by rememberSaveable { mutableStateOf(false) }
    val launcher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { result -> granted = result }
    LaunchedEffect(askNow) {
        if (askNow && !granted && !asked) {
            asked = true
            launcher.launch(Manifest.permission.CAMERA)
        }
    }
    // The permission may have been turned on in the phone settings meanwhile.
    LifecycleResumeEffect(Unit) {
        granted = context.hasCameraPermission()
        onPauseOrDispose { }
    }
    return CameraPermission(granted) { launcher.launch(Manifest.permission.CAMERA) }
}

@Composable
private fun HandleCaptureResult(
    state: ImportState,
    viewModel: CameraViewModel,
    snackbarHostState: SnackbarHostState,
    onReceiptSaved: (Long) -> Unit,
) {
    val failedMessage =
        (state as? ImportState.Failed)?.let { failure ->
            when (val code = failure.cameraErrorCode) {
                null -> {
                    stringResource(R.string.camera_capture_failed)
                }

                CAMERA_NOT_READY -> {
                    stringResource(R.string.camera_not_ready)
                }

                else -> {
                    stringResource(
                        R.string.camera_shot_failed,
                        listOfNotNull(code, failure.cameraErrorCause).joinToString(" "),
                    )
                }
            }
        }
    LaunchedEffect(state) {
        when (state) {
            is ImportState.Imported -> {
                viewModel.handled()
                onReceiptSaved(state.receiptId)
            }

            is ImportState.Failed -> {
                // Reset only after the message was shown: resetting first would cancel it at once.
                snackbarHostState.showSnackbar(checkNotNull(failedMessage))
                viewModel.handled()
            }

            ImportState.Idle, ImportState.Importing -> {
                // Nothing to react to.
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CameraTopBar(
    @StringRes title: Int,
    backEnabled: Boolean,
    onBack: () -> Unit,
) {
    TopAppBar(
        title = { Text(stringResource(title)) },
        navigationIcon = {
            IconButton(onClick = onBack, enabled = backEnabled) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
    )
}

/** Why the camera cannot be used, and what can be done instead. */
@Composable
private fun CameraUnavailable(
    @StringRes message: Int,
    actions: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(message), style = MaterialTheme.typography.bodyLarge)
        actions()
    }
}

private fun Context.hasCameraPermission(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** Opens this app's page in the phone settings, where the camera permission can be turned on. */
private fun Context.openAppSettings() {
    try {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:$packageName".toUri()))
    } catch (_: ActivityNotFoundException) {
        // Very unusual system without that settings page: the user can still open the settings by hand.
    }
}
