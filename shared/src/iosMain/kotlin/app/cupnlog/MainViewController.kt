package app.cupnlog

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.ComposeUIViewController
import app.cupnlog.data.IosCuppingRepository
import app.cupnlog.ui.CuppingApp
import app.cupnlog.ui.CuppingViewModel
import app.cupnlog.ui.theme.CupnlogTheme
import app.cupnlog.ui.theme.resolveDarkTheme
import kotlinx.coroutines.flow.MutableStateFlow
import platform.UIKit.UIViewController

/**
 * iOS entry point called by the SwiftUI host (iosApp): builds the shared
 * view model over the NSUserDefaults repository and hosts the common UI.
 * Incoming `cofcup://` / https links must be forwarded by the Swift side
 * into the view model (see CuppingViewModel.handleIncoming) once the
 * Xcode project lands.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun MainViewController(): UIViewController = ComposeUIViewController {
    val vm = remember {
        CuppingViewModel(IosCuppingRepository(), MutableStateFlow(null))
    }
    val themeMode by vm.themeMode.collectAsState()
    val darkTheme = resolveDarkTheme(themeMode)
    CupnlogTheme(darkTheme = darkTheme) {
        CuppingApp(vm)
    }
}
