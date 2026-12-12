package app.cupnlog.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard

/**
 * iOS actuals for the common platform UI expectations (see ui/PlatformUi.kt).
 * Where a native iOS service has not landed yet (QR scan/encode, wireless
 * exchange, chime audio), the actual is an honest no-op/placeholder and the
 * common QR-text/paste paths remain fully available.
 * NOTE: written without a local Xcode to compile against yet — first iOS
 * build on a Mac with Xcode must confirm these UIKit bindings.
 */

@Composable
actual fun PlatformBackHandler(onBack: () -> Unit) = Unit

private object NoOpStepEffects : StepEffects {
    // TODO(iOS): play the bundled step chime (AVAudioPlayer) and haptics
    // (UIImpactFeedbackGenerator) once the asset pipeline lands.
    override fun playChime() = Unit
    override fun vibrate() = Unit
}

@Composable
actual fun rememberStepEffects(): StepEffects = NoOpStepEffects

@Composable
actual fun PlatformKeepScreenOn() {
    DisposableEffect(Unit) {
        UIApplication.sharedApplication.idleTimerDisabled = true
        onDispose { UIApplication.sharedApplication.idleTimerDisabled = false }
    }
}

@Composable
actual fun PlatformQrImage(content: String, modifier: Modifier) {
    // TODO(iOS): render a real QR (pure-Kotlin encoder or CoreImage CIFilter).
    Box(
        modifier = modifier.background(androidx.compose.ui.graphics.Color.White),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            "QR codes aren't available on iOS yet.\nShare the code as text below instead.",
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium,
            color = androidx.compose.ui.graphics.Color.Black,
            modifier = Modifier.padding(16.dp),
        )
    }
}

private object IosShareActions : ShareActions {

    override fun copyText(text: String) {
        UIPasteboard.generalPasteboard.string = text
    }

    override fun shareText(text: String, title: String) {
        // TODO(iOS): present the system share sheet; until the root view
        // controller plumbing lands, copying is the safe equivalent.
        copyText(text)
    }
}

@Composable
actual fun rememberShareActions(): ShareActions = IosShareActions

@Composable
actual fun PlatformAppIcon(modifier: Modifier) {
    // Drawn placeholder cup (the real asset ships with the Xcode project).
    val cupColor = MaterialTheme.colorScheme.onPrimaryContainer
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = modifier,
    ) {
        Canvas(modifier = Modifier.padding(12.dp)) {
            val w = size.width
            val h = size.height
            // Steam.
            drawLine(
                color = cupColor,
                start = Offset(w * 0.38f, h * 0.06f),
                end = Offset(w * 0.38f, h * 0.24f),
                strokeWidth = w * 0.05f,
                cap = StrokeCap.Round,
            )
            drawLine(
                color = cupColor,
                start = Offset(w * 0.58f, h * 0.06f),
                end = Offset(w * 0.58f, h * 0.24f),
                strokeWidth = w * 0.05f,
                cap = StrokeCap.Round,
            )
            // Cup body.
            val cup = Path().apply {
                moveTo(w * 0.16f, h * 0.34f)
                lineTo(w * 0.80f, h * 0.34f)
                lineTo(w * 0.74f, h * 0.74f)
                quadraticTo(w * 0.72f, h * 0.88f, w * 0.48f, h * 0.88f)
                lineTo(w * 0.28f, h * 0.88f)
                quadraticTo(w * 0.22f, h * 0.84f, w * 0.22f, h * 0.74f)
                close()
            }
            drawPath(cup, color = cupColor, style = Stroke(width = w * 0.06f))
            // Handle.
            drawArc(
                color = cupColor,
                startAngle = -70f,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(w * 0.72f, h * 0.42f),
                size = Size(w * 0.24f, h * 0.30f),
                style = Stroke(width = w * 0.06f),
            )
        }
    }
}

@Composable
actual fun rememberPlatformVersionInfo(): Pair<String, String> =
    "iOS (port in progress)" to "—"

@Composable
actual fun PlatformCameraPreview(vm: CuppingViewModel) {
    // TODO(iOS): AVFoundation QR capture; until then the paste-code fallback
    // in the common scanner screen is the import path.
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
