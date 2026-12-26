package app.cupnlog

import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import app.cupnlog.data.IosCuppingRepository
import app.cupnlog.data.ThemeMode
import app.cupnlog.ui.CuppingApp
import app.cupnlog.ui.CuppingViewModel
import app.cupnlog.ui.theme.CupnlogTheme
import app.cupnlog.ui.theme.resolveDarkTheme
import kotlinx.coroutines.flow.MutableStateFlow
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController
import kotlin.reflect.KClass

/**
 * iOS entry point called by the SwiftUI host (iosApp): builds the shared
 * view model over the NSUserDefaults repository and hosts the common UI.
 */
@OptIn(ExperimentalComposeUiApi::class)
fun MainViewController(): UIViewController = ComposeUIViewController {
    val store = remember { ViewModelStore() }
    val vm = remember(store) {
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(
                modelClass: KClass<T>,
                extras: androidx.lifecycle.viewmodel.CreationExtras,
            ): T = CuppingViewModel(IosCuppingRepository(), MutableStateFlow(null)) as T
        }
        ViewModelProvider.create(store, factory)[CuppingViewModel::class]
    }
    DisposableEffect(store) {
        onDispose { store.clear() }
    }
    val themeMode by vm.themeMode.collectAsState()
    val darkTheme = resolveDarkTheme(themeMode)
    val controller = LocalUIViewController.current
    LaunchedEffect(controller, themeMode) {
        controller.overrideUserInterfaceStyle = when (themeMode) {
            ThemeMode.SYSTEM -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
            ThemeMode.LIGHT -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
            ThemeMode.DARK -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
        }
    }
    CupnlogTheme(darkTheme = darkTheme) {
        CuppingApp(vm)
    }
}
