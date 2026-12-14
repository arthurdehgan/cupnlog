@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.cupnlog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.cupnlog.ui.components.CupnlogAppIconMark
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient
import platform.AVFAudio.setActive
import platform.Foundation.NSBundle
import platform.UIKit.UIApplication
import platform.UIKit.UINotificationFeedbackGenerator
import platform.UIKit.UINotificationFeedbackType
import platform.UIKit.UIPasteboard

/**
 * iOS actuals for the common platform UI expectations (see ui/PlatformUi.kt).
 * Group setup sharing and ratings exchange are gated off in iOS v1.0 via the
 * capability flags below; solo cupping, chimes, haptics, icon and version info
 * use native iOS frameworks.
 */

actual val platformSupportsSetupSharing: Boolean = false

actual val platformSupportsRatingsExchange: Boolean = false

@Composable
actual fun PlatformBackHandler(onBack: () -> Unit) = Unit

/** AVAudioPlayer chime + UINotificationFeedbackGenerator haptic for step advances. */
private class IosStepEffects : StepEffects {

    private val player: AVAudioPlayer? = NSBundle.mainBundle
        .URLForResource("step_ding", withExtension = "wav")
        ?.let { url ->
            AVAudioPlayer(contentsOfURL = url, error = null).apply {
                volume = 0.55f
                prepareToPlay()
            }
        }

    private val haptics = UINotificationFeedbackGenerator().apply {
        prepare()
    }

    override fun playChime() {
        val audio = player ?: return
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryAmbient, error = null)
        session.setActive(true, error = null)
        audio.currentTime = 0.0
        audio.play()
    }

    override fun vibrate() {
        haptics.notificationOccurred(UINotificationFeedbackType.UINotificationFeedbackTypeSuccess)
        haptics.prepare()
    }

    override fun dispose() {
        player?.stop()
    }
}

@Composable
actual fun rememberStepEffects(): StepEffects = remember { IosStepEffects() }

@Composable
actual fun PlatformKeepScreenOn() {
    DisposableEffect(Unit) {
        UIApplication.sharedApplication.idleTimerDisabled = true
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}

@Composable
actual fun PlatformQrImage(content: String, modifier: Modifier) {
    // Gated off on iOS v1.0 (platformSupportsSetupSharing / platformSupportsRatingsExchange = false).
    Box(
        modifier = modifier.background(Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "QR codes aren't available on iOS yet.\nShare the code as text below instead.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = Color.Black,
            modifier = Modifier.padding(16.dp),
        )
    }
}

private object IosShareActions : ShareActions {

    override fun copyText(text: String) {
        UIPasteboard.generalPasteboard.string = text
    }

    override fun shareText(text: String, title: String) {
        copyText(text)
    }
}

@Composable
actual fun rememberShareActions(): ShareActions = IosShareActions

@Composable
actual fun PlatformAppIcon(modifier: Modifier) {
    CupnlogAppIconMark(modifier = modifier)
}

@Composable
actual fun rememberPlatformVersionInfo(): Pair<String, String> = remember {
    val info = NSBundle.mainBundle.infoDictionary
    val versionName = (info?.get("CFBundleShortVersionString") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: "Unknown"
    val buildNumber = (info?.get("CFBundleVersion") as? String)
        ?.takeIf { it.isNotBlank() }
        ?: "Unknown"
    versionName to buildNumber
}

@Composable
actual fun PlatformCameraPreview(vm: CuppingViewModel) {
    // Gated off on iOS v1.0 (platformSupportsSetupSharing = false).
    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                "QR scanning isn't available on iOS yet. Paste a code below to import it.",
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }
}

@Composable
actual fun rememberPlatformPermissionsLauncher(
    onResult: (Map<String, Boolean>) -> Unit,
): (Array<String>) -> Unit = remember(onResult) {
    { permissions: Array<String> -> onResult(permissions.associateWith { false }) }
}

@Composable
actual fun rememberArePermissionsGranted(permissions: List<String>): Boolean = true

/** iOS: full-width dialog; there is no decor-fits-system-windows surface. */
actual fun platformDialogProperties(): androidx.compose.ui.window.DialogProperties =
    androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
