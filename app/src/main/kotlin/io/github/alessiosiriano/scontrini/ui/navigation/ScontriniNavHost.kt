package io.github.alessiosiriano.scontrini.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.di.AppContainer
import io.github.alessiosiriano.scontrini.ui.backup.BackupScreen
import io.github.alessiosiriano.scontrini.ui.backup.BackupViewModel
import io.github.alessiosiriano.scontrini.ui.camera.CameraScreen
import io.github.alessiosiriano.scontrini.ui.camera.CameraViewModel
import io.github.alessiosiriano.scontrini.ui.category.CategoriesScreen
import io.github.alessiosiriano.scontrini.ui.category.CategoriesViewModel
import io.github.alessiosiriano.scontrini.ui.correction.CorrectionRulesScreen
import io.github.alessiosiriano.scontrini.ui.correction.CorrectionRulesViewModel
import io.github.alessiosiriano.scontrini.ui.guide.GuideScreen
import io.github.alessiosiriano.scontrini.ui.home.HomeScreen
import io.github.alessiosiriano.scontrini.ui.home.HomeSection
import io.github.alessiosiriano.scontrini.ui.home.HomeViewModel
import io.github.alessiosiriano.scontrini.ui.manage.ManageReceiptsScreen
import io.github.alessiosiriano.scontrini.ui.manage.ManageReceiptsViewModel
import io.github.alessiosiriano.scontrini.ui.photo.PhotoScreen
import io.github.alessiosiriano.scontrini.ui.photo.PhotoSpaceViewModel
import io.github.alessiosiriano.scontrini.ui.photo.PhotoViewModel
import io.github.alessiosiriano.scontrini.ui.receipt.CorrectionViewModel
import io.github.alessiosiriano.scontrini.ui.receipt.ReceiptScreen
import io.github.alessiosiriano.scontrini.ui.receipt.ReceiptViewModel
import io.github.alessiosiriano.scontrini.ui.statistics.ProductCorrectionViewModel
import io.github.alessiosiriano.scontrini.ui.statistics.StatisticsScreen
import io.github.alessiosiriano.scontrini.ui.statistics.StatisticsViewModel

private const val HOME_ROUTE = "home"
private const val CAMERA_ROUTE = "camera"
private const val CATEGORIES_ROUTE = "categories"
private const val BACKUP_ROUTE = "backup"
private const val CORRECTIONS_ROUTE = "corrections"
private const val MANAGE_ROUTE = "manage"
private const val STATISTICS_ROUTE = "statistics"
private const val RECEIPT_ID_ARG = "receiptId"
private const val RECEIPT_ROUTE_PREFIX = "receipt"
private const val RECEIPT_ROUTE = "$RECEIPT_ROUTE_PREFIX/{$RECEIPT_ID_ARG}"

private fun receiptRoute(id: Long) = "$RECEIPT_ROUTE_PREFIX/$id"

private const val GUIDE_ROUTE = "guide"

private val HomeSection.route: String
    get() =
        when (this) {
            HomeSection.STATISTICS -> STATISTICS_ROUTE
            HomeSection.CATEGORIES -> CATEGORIES_ROUTE
            HomeSection.CORRECTIONS -> CORRECTIONS_ROUTE
            HomeSection.MANAGE -> MANAGE_ROUTE
            HomeSection.BACKUP -> BACKUP_ROUTE
            HomeSection.GUIDE -> GUIDE_ROUTE
        }

private const val PIECE_ARG = "piece"
private const val PHOTO_ROUTE_PREFIX = "photo"
private const val PHOTO_ROUTE = "$PHOTO_ROUTE_PREFIX/{$RECEIPT_ID_ARG}/{$PIECE_ARG}"

private fun photoRoute(
    id: Long,
    piece: Int,
) = "$PHOTO_ROUTE_PREFIX/$id/$piece"

/** The camera for a further piece of a long receipt (scelta L1). */
private const val PIECE_CAMERA_ROUTE_PREFIX = "camera-piece"
private const val PIECE_CAMERA_ROUTE = "$PIECE_CAMERA_ROUTE_PREFIX/{$RECEIPT_ID_ARG}"

private fun pieceCameraRoute(id: Long) = "$PIECE_CAMERA_ROUTE_PREFIX/$id"

/** The app's screens and how to move between them. */
@Composable
fun ScontriniNavHost(
    container: AppContainer,
    versionName: String,
    onRestart: () -> Unit,
) {
    val navController = rememberNavController()
    // Decided once: the first time the app is opened it starts from the guide (scelta F1).
    val start = rememberSaveable { if (container.guideState.seen) HOME_ROUTE else GUIDE_ROUTE }
    NavHost(navController = navController, startDestination = start) {
        composable(HOME_ROUTE) {
            val viewModel: HomeViewModel =
                containerViewModel { HomeViewModel(container.receiptRepository) }
            val space: PhotoSpaceViewModel = containerViewModel { PhotoSpaceViewModel(container.photoSpaceRepository) }
            HomeScreen(
                viewModel = viewModel,
                space = space,
                versionName = versionName,
                onAdd = { navController.navigate(CAMERA_ROUTE) },
                onOpenReceipt = { id -> navController.navigate(receiptRoute(id)) },
                onOpenSection = { section -> navController.navigate(section.route) },
            )
        }
        guideDestination(container, navController)
        composable(STATISTICS_ROUTE) {
            val viewModel: StatisticsViewModel = containerViewModel { StatisticsViewModel(container.receiptRepository) }
            val productCorrection: ProductCorrectionViewModel =
                containerViewModel {
                    ProductCorrectionViewModel(
                        container.receiptRepository,
                        container.correctionRepository,
                        container.categoryRepository,
                    )
                }
            StatisticsScreen(
                viewModel = viewModel,
                productCorrection = productCorrection,
                onBack = { navController.popBackStack() },
                onOpenReceipt = { id -> navController.navigate(receiptRoute(id)) },
            )
        }
        settingsDestinations(container, navController, onRestart)
        composable(CAMERA_ROUTE) {
            val viewModel: CameraViewModel =
                containerViewModel { CameraViewModel(container.receiptRepository, container.captureStorage) }
            CameraScreen(
                viewModel = viewModel,
                title = R.string.camera_title,
                onBack = { navController.popBackStack() },
                onReceiptSaved = { id ->
                    // Going back from the new receipt leads to the list, not to the camera again.
                    navController.navigate(receiptRoute(id)) { popUpTo(CAMERA_ROUTE) { inclusive = true } }
                },
            )
        }
        receiptDestination(container, navController)
    }
}

private fun NavGraphBuilder.guideDestination(
    container: AppContainer,
    navController: NavController,
) {
    composable(GUIDE_ROUTE) {
        GuideScreen(
            onDone = {
                container.guideState.markSeen()
                navController.leaveGuide()
            },
        )
    }
}

/** Back to Home if the guide was opened from there; on the first start Home takes the place of the guide. */
private fun NavController.leaveGuide() {
    // A second tap while the guide is already closing must not close Home too.
    if (currentDestination?.route != GUIDE_ROUTE) return
    if (previousBackStackEntry != null) {
        popBackStack()
    } else {
        navigate(HOME_ROUTE) { popUpTo(GUIDE_ROUTE) { inclusive = true } }
    }
}

/** Backup, categories, learned corrections and receipt management: the screens reached from the side menu. */
private fun NavGraphBuilder.settingsDestinations(
    container: AppContainer,
    navController: NavController,
    onRestart: () -> Unit,
) {
    composable(BACKUP_ROUTE) {
        val viewModel: BackupViewModel = containerViewModel { BackupViewModel(container.backupRepository) }
        val space: PhotoSpaceViewModel = containerViewModel { PhotoSpaceViewModel(container.photoSpaceRepository) }
        BackupScreen(
            viewModel = viewModel,
            space = space,
            onBack = { navController.popBackStack() },
            onOpenManage = { navController.navigate(MANAGE_ROUTE) },
            onRestart = onRestart,
        )
    }
    composable(CATEGORIES_ROUTE) {
        val viewModel: CategoriesViewModel =
            containerViewModel { CategoriesViewModel(container.categoryRepository) }
        CategoriesScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
    }
    composable(CORRECTIONS_ROUTE) {
        val viewModel: CorrectionRulesViewModel =
            containerViewModel {
                CorrectionRulesViewModel(container.correctionRuleRepository, container.categoryRepository)
            }
        CorrectionRulesScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
    }
    composable(MANAGE_ROUTE) {
        val viewModel: ManageReceiptsViewModel =
            containerViewModel {
                ManageReceiptsViewModel(container.receiptRepository, container.photoSpaceRepository)
            }
        ManageReceiptsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
    }
}

/** One receipt, with its corrections. */
private fun NavGraphBuilder.receiptDestination(
    container: AppContainer,
    navController: NavController,
) {
    composable(
        route = RECEIPT_ROUTE,
        arguments = listOf(navArgument(RECEIPT_ID_ARG) { type = NavType.LongType }),
    ) { entry ->
        val id = requireNotNull(entry.arguments?.getLong(RECEIPT_ID_ARG))
        val viewModel: ReceiptViewModel =
            containerViewModel {
                ReceiptViewModel(
                    id,
                    container.receiptRepository,
                    container.receiptTextRecognizer,
                )
            }
        val correction: CorrectionViewModel =
            containerViewModel {
                CorrectionViewModel(
                    id,
                    container.correctionRepository,
                    container.categoryRepository,
                    container.storeCategoryRepository,
                )
            }
        ReceiptScreen(
            viewModel = viewModel,
            correction = correction,
            onBack = { navController.popBackStack() },
            onOpenPhoto = { piece -> navController.navigate(photoRoute(id, piece)) },
            onTakePiece = { navController.navigate(pieceCameraRoute(id)) },
        )
    }
    photoDestinations(container, navController)
}

/** The photos of a receipt: one at full screen, and the camera for a further piece. */
private fun NavGraphBuilder.photoDestinations(
    container: AppContainer,
    navController: NavController,
) {
    composable(
        route = PHOTO_ROUTE,
        arguments =
            listOf(
                navArgument(RECEIPT_ID_ARG) { type = NavType.LongType },
                navArgument(PIECE_ARG) { type = NavType.IntType },
            ),
    ) { entry ->
        val id = requireNotNull(entry.arguments?.getLong(RECEIPT_ID_ARG))
        val piece = requireNotNull(entry.arguments?.getInt(PIECE_ARG))
        val viewModel: PhotoViewModel =
            containerViewModel {
                PhotoViewModel(id, container.receiptRepository, container.photoGallery, piece)
            }
        PhotoScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
    }
    composable(
        route = PIECE_CAMERA_ROUTE,
        arguments = listOf(navArgument(RECEIPT_ID_ARG) { type = NavType.LongType }),
    ) { entry ->
        val id = requireNotNull(entry.arguments?.getLong(RECEIPT_ID_ARG))
        val viewModel: CameraViewModel =
            containerViewModel { CameraViewModel(container.receiptRepository, container.captureStorage, pieceOf = id) }
        // Back to the receipt, which reads the new piece at once.
        CameraScreen(
            viewModel = viewModel,
            title = R.string.piece_add,
            onBack = { navController.popBackStack() },
            onReceiptSaved = { navController.popBackStack() },
        )
    }
}

/** A screen's ViewModel, created once with the app's objects and kept across rotation. */
@Composable
private inline fun <reified VM : ViewModel> containerViewModel(crossinline create: () -> VM): VM =
    viewModel(factory = viewModelFactory { initializer { create() } })
