package io.github.alessiosiriano.scontrini

import android.app.Application
import io.github.alessiosiriano.scontrini.data.receipt.ProductRecognition
import io.github.alessiosiriano.scontrini.di.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScontriniApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        container.applicationScope.launch { cleanUp() }
        // The product catalog takes a while to load on a phone: receipts are shown meanwhile, then rebuilt with it.
        container.applicationScope.launch(Dispatchers.Default) { ignoringErrors { ProductRecognition.load() } }
    }

    /** Housekeeping only: if it fails it is simply tried again at the next start. */
    private suspend fun cleanUp() {
        // Each step on its own, so that one failure does not skip the other.
        ignoringErrors { container.captureStorage.deleteLeftovers(System.currentTimeMillis()) }
        ignoringErrors { container.receiptRepository.cleanUpPhotos() }
        // Repairs the dictionary after a starting category was deleted and created again by an older version.
        ignoringErrors { container.categoryRepository.relinkDefaults() }
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun ignoringErrors(step: suspend () -> Unit) {
        try {
            step()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Nothing to show to the user: no data is affected.
        }
    }
}
