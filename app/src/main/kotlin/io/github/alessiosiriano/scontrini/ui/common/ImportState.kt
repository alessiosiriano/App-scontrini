package io.github.alessiosiriano.scontrini.ui.common

/** Progress of saving a new receipt photo, shared by the gallery and the camera. */
sealed interface ImportState {
    data object Idle : ImportState

    data object Importing : ImportState

    data class Imported(
        val receiptId: Long,
    ) : ImportState

    /**
     * Saving failed. For a camera shot that failed before the photo existed, [cameraErrorCode] is the camera's
     * error code and [cameraErrorCause] the kind of underlying error, shown so that a problem on the phone can be
     * diagnosed without any data leaving it; both are null when the photo itself could not be saved.
     */
    data class Failed(
        val cameraErrorCode: Int? = null,
        val cameraErrorCause: String? = null,
    ) : ImportState
}
