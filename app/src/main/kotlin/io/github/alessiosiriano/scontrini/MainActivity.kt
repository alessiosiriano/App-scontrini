package io.github.alessiosiriano.scontrini

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.alessiosiriano.scontrini.ui.navigation.ScontriniNavHost
import io.github.alessiosiriano.scontrini.ui.theme.ScontriniTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as ScontriniApplication).container
        setContent {
            ScontriniTheme {
                ScontriniNavHost(
                    container = container,
                    versionName = BuildConfig.VERSION_NAME,
                    onRestart = ::restartForRestore,
                )
            }
        }
    }

    /**
     * A restore replaces the data when the app starts, before anything is opened: start the app again and end this
     * process. Everything saved is already in the database files, which the restore keeps aside.
     */
    private fun restartForRestore() {
        val intent =
            Intent(
                this,
                MainActivity::class.java,
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
        finishAffinity()
        Runtime.getRuntime().exit(0)
    }
}
