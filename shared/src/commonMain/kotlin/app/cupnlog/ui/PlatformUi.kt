package app.cupnlog.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.DialogProperties

/**
 * Platform UI services, as expects with androidMain/iosMain actuals.
 * Common screens call only these hooks, so Android behaviour stays identical
 * while iOS can expose only the platform features that are ready.
 */

/**
 * Whether this platform exposes setup sharing and joining (QR/link share &
 * scanner/paste join). True on Android; false on iOS v1.0 until native QR
 * render/scan and deep links land.
 */
expect val platformSupportsSetupSharing: Boolean

/**
 * Whether this platform exposes end-of-session ratings collecting and sending
 * (Nearby Connections / QR exchange and note-sharing consent). True on Android;
 * false on iOS v1.0.
 */
expect val platformSupportsRatingsExchange: Boolean

/** System back (Android) routed to the view model's back handling; no-op on iOS. */
@Composable
expect fun PlatformBackHandler(onBack: () -> Unit)

/** Step chime + vibration for the live session shell; [dispose] releases resources. */
interface StepEffects {
    fun playChime()
    fun vibrate()
    fun dispose() {}
}

@Composable
expect fun rememberStepEffects(): StepEffects

/** Keeps the screen on while composed (live session); releases on dispose. */
@Composable
expect fun PlatformKeepScreenOn()

/** Renders [content] as a QR image; iOS placeholder until a native encoder lands. */
@Composable
expect fun PlatformQrImage(content: String, modifier: Modifier = Modifier)

/** Copy-to-clipboard and share-as-text, captured in composition for the platform. */
interface ShareActions {
    fun copyText(text: String)
    fun shareText(text: String, title: String)
}

@Composable
expect fun rememberShareActions(): ShareActions

/**
 * The launcher icon. On Android this must stay an ImageView over the adaptive
 * mipmap icon (painterResource crashes on it); on iOS a drawn placeholder.
 */
@Composable
expect fun PlatformAppIcon(modifier: Modifier = Modifier)

/** (versionName, build number) for the Settings "About" rows. */
@Composable
expect fun rememberPlatformVersionInfo(): Pair<String, String>

/**
 * The camera QR preview for the scanner screen (permission flow included);
 * the scaffold and paste-code fallback around it are common code.
 */
@Composable
expect fun PlatformCameraPreview(vm: CuppingViewModel)

/**
 * Requests runtime permissions, reporting a granted-map to [onResult].
 * Returns the launcher to invoke with the permissions to request.
 */
@Composable
expect fun rememberPlatformPermissionsLauncher(
    onResult: (Map<String, Boolean>) -> Unit,
): (Array<String>) -> Unit

/** Whether every permission in [permissions] is currently granted. */
@Composable
expect fun rememberArePermissionsGranted(permissions: List<String>): Boolean

/**
 * Dialog properties for dialogs that must not resize/pan with the IME while
 * typing (the rating editor): Android opts out of decor-fits-system-windows;
 * iOS dialogs have no equivalent surface, so only the width flag applies.
 */
expect fun platformDialogProperties(): DialogProperties
