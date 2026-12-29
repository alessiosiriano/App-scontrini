package io.github.alessiosiriano.scontrini.ui.receipt

/** What the user can correct from the receipt screen (scelta E1). */
class CorrectionActions(
    val onEditItem: (index: Int) -> Unit,
    val onAddItem: () -> Unit,
    val onEditHeader: () -> Unit,
    val onSetChecked: (Boolean) -> Unit,
    /** "Togli le righe ripetute": the items there twice where two photos meet. */
    val onRemoveRepeats: () -> Unit,
) {
    companion object {
        val NONE = CorrectionActions({}, {}, {}, {}, {})
    }
}

/** What the user can do with the photo of a receipt, and with the whole receipt. */
class PhotoCallbacks(
    val onReread: () -> Unit,
    val onDeletePhoto: () -> Unit,
    /** Opens the photo of piece n (0 is the first photo). */
    val onOpenPhoto: (Int) -> Unit,
    val onDeleteReceipt: () -> Unit,
    val pieces: PieceCallbacks = PieceCallbacks.NONE,
)

/** What the user can do with the pieces of a long receipt (scelte L1 and N2). */
class PieceCallbacks(
    val onTakePiece: () -> Unit,
    val onPickPiece: () -> Unit,
    /** Moves piece n one place up (true) or down (false). */
    val onMovePiece: (Int, Boolean) -> Unit,
    val onRemovePiece: (Int) -> Unit,
) {
    companion object {
        val NONE = PieceCallbacks({}, {}, { _, _ -> }, {})
    }
}
