package app.cupnlog.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import app.cupnlog.ui.components.ConfirmDialog

/**
 * Root composable: switches between the app's screens based on the view model.
 * The platform entry point owns the view model (and its repository), and
 * [onExitRequest] tells it to close the app when system back has nowhere to go.
 */
@Composable
fun CuppingApp(vm: CuppingViewModel, onExitRequest: () -> Unit = {}) {
    val screen by vm.screen.collectAsState()

    when (val s = screen) {
        Screen.Home -> HomeScreen(vm)
        is Screen.Setup -> SetupScreen(vm)
        Screen.LiveSession -> SessionScreen(vm)
        Screen.Ratings -> RatingsScreen(vm)
        is Screen.EditSavedRatings -> EditSavedRatingsScreen(vm, s.sessionId)
        is Screen.Settings -> SettingsScreen(vm)
        Screen.History -> HistoryScreen(vm)
        is Screen.CoffeeLibrary -> CoffeeLibraryScreen(vm)
        is Screen.CoffeeDetail -> CoffeeDetailScreen(vm, s.key)
        // `screen` is a delegated property, so copy it into a local for a stable smart cast.
        is Screen.SessionDetail -> SessionDetailScreen(vm, s.sessionId)
        is Screen.IdentifyCups -> IdentifyCupsScreen(vm, s.sessionId)
        is Screen.ShareSetup -> ShareSetupScreen(vm, s.sessionId)
        is Screen.CollectRatings -> CollectRatingsScreen(vm, s.sessionId, s.returnTo)
        is Screen.SendRatings -> SendRatingsScreen(vm, s.sessionId, s.returnTo)
        is Screen.QrShare -> QrShareScreen(vm, s)
        is Screen.Scanner -> ScannerScreen(vm)
        is Screen.ImportPreview -> ImportPreviewScreen(vm)
    }
    // Session shell: owns keep-screen-on, chime playback and the Done save for
    // the whole live session, across every screen it may surface through.
    SessionShell(vm)

    // A deep link recognized while a live session is on screen is queued, not
    // shown; the timer is never replaced. This prompt offers to open it now
    // or let it surface when the session is left (see popQueuedIncoming).
    val queuedIncoming by vm.queuedIncoming.collectAsState()
    val showQueuedDialog by vm.showQueuedDialog.collectAsState()
    if (showQueuedDialog && queuedIncoming != null) {
        val itemLabel = when (queuedIncoming) {
            is CuppingViewModel.IncomingShare.Setup -> "A shared cupping setup"
            is CuppingViewModel.IncomingShare.Ratings -> "A taster's ratings"
            is CuppingViewModel.IncomingShare.GroupResults -> "Merged group results"
            is CuppingViewModel.IncomingShare.Error, null -> "A Cup 'n Log link"
        }
        ConfirmDialog(
            title = "Open a Cup 'n Log link?",
            text = "$itemLabel was received. " +
                "You can open it now or review it after this session ends.",
            confirmLabel = "Open now",
            dismissLabel = "After this session",
            onConfirm = { vm.openQueuedIncoming() },
            onDismiss = { vm.dismissQueuedIncoming() },
        )
    }

    PlatformBackHandler {
        if (!vm.handleBack()) {
            onExitRequest()
        }
    }
}
