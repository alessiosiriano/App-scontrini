package io.github.alessiosiriano.scontrini.di

import android.content.Context
import androidx.room.withTransaction
import io.github.alessiosiriano.scontrini.data.backup.AndroidBackupRepository
import io.github.alessiosiriano.scontrini.data.backup.PendingRestoreFiles
import io.github.alessiosiriano.scontrini.data.category.RoomCategoryRepository
import io.github.alessiosiriano.scontrini.data.category.RoomCorrectionRuleRepository
import io.github.alessiosiriano.scontrini.data.category.RoomStoreCategoryRepository
import io.github.alessiosiriano.scontrini.data.db.ScontriniDatabase
import io.github.alessiosiriano.scontrini.data.db.nameRes
import io.github.alessiosiriano.scontrini.data.guide.PreferencesGuideState
import io.github.alessiosiriano.scontrini.data.ocr.MlKitReceiptTextRecognizer
import io.github.alessiosiriano.scontrini.data.photo.AndroidPhotoSpaceRepository
import io.github.alessiosiriano.scontrini.data.photo.CacheCaptureStorage
import io.github.alessiosiriano.scontrini.data.photo.MediaStorePhotoGallery
import io.github.alessiosiriano.scontrini.data.photo.PhotoStore
import io.github.alessiosiriano.scontrini.data.receipt.RoomCorrectionRepository
import io.github.alessiosiriano.scontrini.data.receipt.RoomReceiptRepository
import io.github.alessiosiriano.scontrini.domain.backup.BackupRepository
import io.github.alessiosiriano.scontrini.domain.category.CategoryRepository
import io.github.alessiosiriano.scontrini.domain.category.CorrectionRuleRepository
import io.github.alessiosiriano.scontrini.domain.category.StoreCategoryRepository
import io.github.alessiosiriano.scontrini.domain.guide.GuideState
import io.github.alessiosiriano.scontrini.domain.ocr.ReceiptTextRecognizer
import io.github.alessiosiriano.scontrini.domain.photo.PhotoGallery
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpaceRepository
import io.github.alessiosiriano.scontrini.domain.receipt.CaptureStorage
import io.github.alessiosiriano.scontrini.domain.receipt.CorrectionRepository
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.sync.Mutex
import java.io.File

/**
 * Manual dependency injection: creates the app-wide objects once and hands them to the screens.
 * See DECISIONI.md for why no DI framework is used.
 */
class AppContainer(
    context: Context,
) {
    private val appContext = context.applicationContext

    /** For work that must outlive a screen, such as housekeeping at start-up. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val pendingRestore = PendingRestoreFiles(appContext)

    /** One at a time between writing a backup and reducing photos. */
    private val photoFiles = Mutex()

    private val database by lazy {
        ScontriniDatabase.create(
            context = appContext,
            categoryName = { category -> appContext.getString(category.nameRes()) },
            beforeOpen = pendingRestore::applyIfReady,
        )
    }

    val backupRepository: BackupRepository by lazy {
        AndroidBackupRepository(appContext, { database }, pendingRestore, Dispatchers.IO, photoFiles)
    }

    val receiptTextRecognizer: ReceiptTextRecognizer by lazy {
        // Decoding a photo is CPU work: keep it off the main thread.
        MlKitReceiptTextRecognizer(
            appContext,
            Dispatchers.Default,
            File(appContext.filesDir, MlKitReceiptTextRecognizer.DETAILS_FOLDER),
        )
    }

    val captureStorage: CaptureStorage by lazy { CacheCaptureStorage(appContext, Dispatchers.IO) }

    val receiptRepository: ReceiptRepository by lazy {
        RoomReceiptRepository(
            database.receiptDao(),
            database.receiptPieceDao(),
            database.categoryDao(),
            PhotoStore(appContext, Dispatchers.IO),
            Dispatchers.IO,
            inTransaction = { block -> database.withTransaction { block() } },
        )
    }

    val photoSpaceRepository: PhotoSpaceRepository by lazy {
        AndroidPhotoSpaceRepository(appContext, receiptRepository, Dispatchers.IO, photoFiles)
    }

    val photoGallery: PhotoGallery by lazy { MediaStorePhotoGallery(appContext, Dispatchers.IO) }

    val guideState: GuideState by lazy { PreferencesGuideState(appContext) }

    val correctionRuleRepository: CorrectionRuleRepository by lazy {
        RoomCorrectionRuleRepository(
            database.categoryDao(),
            database.categoryEditDao(),
            Dispatchers.IO,
            inTransaction = { block -> database.withTransaction { block() } },
        )
    }

    val categoryRepository: CategoryRepository by lazy {
        RoomCategoryRepository(
            database.categoryDao(),
            database.categoryEditDao(),
            Dispatchers.IO,
            inTransaction = { block -> database.withTransaction { block() } },
            defaultName = { category -> appContext.getString(category.nameRes()) },
        )
    }

    val storeCategoryRepository: StoreCategoryRepository by lazy {
        RoomStoreCategoryRepository(database.categoryDao(), database.categoryEditDao())
    }

    val correctionRepository: CorrectionRepository by lazy {
        RoomCorrectionRepository(
            database.correctionDao(),
            database.receiptPieceDao(),
            database.categoryDao(),
            Dispatchers.IO,
            inTransaction = { block -> database.withTransaction { block() } },
        )
    }
}
