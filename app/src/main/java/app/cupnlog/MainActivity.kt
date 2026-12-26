package app.cupnlog

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import app.cupnlog.ui.CuppingApp
import app.cupnlog.ui.CuppingViewModel
import app.cupnlog.ui.theme.CupnlogTheme
import app.cupnlog.ui.theme.resolveDarkTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            forwardIncomingLink(intent)
        }
        val app = application as CupnlogApplication
        setContent {
            // The shared view model, built from the application-held repository
            // and deep-link holder; retained by the activity's ViewModelStore.
            val vm: CuppingViewModel = viewModel(
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                        CuppingViewModel(app.repository, app.pendingIncomingLink) as T
                },
            )
            val themeMode by vm.themeMode.collectAsState()
            val darkTheme = resolveDarkTheme(themeMode)
            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                    },
                )
                onDispose {}
            }
            CupnlogTheme(darkTheme = darkTheme) {
                CuppingApp(vm) { finish() }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        forwardIncomingLink(intent)
    }

    /**
     * Hands the intent's data string to the application holder: no parsing
     * here. The view model collects it and routes through the share codec
     * (queueing during a live session, confirm preview otherwise).
     */
    private fun forwardIncomingLink(intent: Intent?) {
        val data = intent?.dataString ?: return
        (application as CupnlogApplication).postIncomingLink(data)
    }
}
