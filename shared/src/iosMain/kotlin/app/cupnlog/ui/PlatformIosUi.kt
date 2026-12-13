@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package app.cupnlog.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
    // Matches Android's adaptive launcher icon (ic_launcher_foreground.xml on #5D4037).
    val iconBackground = Color(0xFF5D4037)
    val iconForeground = Color(0xFFF5EBDD)
    Surface(
        shape = RoundedCornerShape(22),
        color = iconBackground,
        modifier = modifier,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Map the 24x24 artwork box inside the 72x72 adaptive safe-zone crop.
            fun x(u: Float) = ((u + 4f) / 32f) * size.width
            fun y(v: Float) = ((v + 4f) / 32f) * size.height
            val scale = minOf(size.width, size.height) / 32f

            // Left steam wave: M9.5,3.2 Q8.3,4.4 9.5,5.6 Q10.7,6.9 9.5,8.2
            val wave1 = Path().apply {
                moveTo(x(9.5f), y(3.2f))
                quadraticTo(x(8.3f), y(4.4f), x(9.5f), y(5.6f))
                quadraticTo(x(10.7f), y(6.9f), x(9.5f), y(8.2f))
            }
            drawPath(
                wave1,
                color = iconForeground,
                style = Stroke(width = 1.4f * scale, cap = StrokeCap.Round),
            )

            // Right steam wave: M14.5,3.2 Q13.3,4.4 14.5,5.6 Q15.7,6.9 14.5,8.2
            val wave2 = Path().apply {
                moveTo(x(14.5f), y(3.2f))
                quadraticTo(x(13.3f), y(4.4f), x(14.5f), y(5.6f))
                quadraticTo(x(15.7f), y(6.9f), x(14.5f), y(8.2f))
            }
            drawPath(
                wave2,
                color = iconForeground,
                style = Stroke(width = 1.4f * scale, cap = StrokeCap.Round),
            )

            // Rim: M4.6,10.4 L19.4,10.4
            drawLine(
                color = iconForeground,
                start = Offset(x(4.6f), y(10.4f)),
                end = Offset(x(19.4f), y(10.4f)),
                strokeWidth = 1.6f * scale,
                cap = StrokeCap.Round,
            )

            // Cupping bowl: M5,11.6 L19,11.6 C19,16.3 15.9,20.2 12,20.2 C8.1,20.2 5,16.3 5,11.6 Z
            val bowl = Path().apply {
                moveTo(x(5f), y(11.6f))
                lineTo(x(19f), y(11.6f))
                cubicTo(x(19f), y(16.3f), x(15.9f), y(20.2f), x(12f), y(20.2f))
                cubicTo(x(8.1f), y(20.2f), x(5f), y(16.3f), x(5f), y(11.6f))
                close()
            }
            drawPath(bowl, color = iconForeground)
        }
    }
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
