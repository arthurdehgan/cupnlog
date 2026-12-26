package app.cupnlog.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.WeakHashMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.cupnlog.shared.R
import app.cupnlog.ui.components.CupnlogAppIconMark
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.journeyapps.barcodescanner.BarcodeCallback
import com.journeyapps.barcodescanner.DecoratedBarcodeView
import com.journeyapps.barcodescanner.DefaultDecoderFactory

/**
 * Android actuals for the common platform UI expectations (see ui/PlatformUi.kt).
 * Behaviour here is the pre-port Android behaviour, moved verbatim.
 */

actual val platformSupportsSetupSharing: Boolean = true

actual val platformSupportsRatingsExchange: Boolean = true

@Composable
actual fun PlatformBackHandler(onBack: () -> Unit) {
    BackHandler { onBack() }
}

/** SoundPool chime + Vibrator, exactly as the session shell ran before the port. */
private class AndroidStepEffects(context: Context) : StepEffects {

    private val appContext = context.applicationContext

    private val soundPool = SoundPool.Builder()
        .setMaxStreams(1)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()

    private val chimeId: Int = soundPool.load(appContext, R.raw.step_ding, 1)

    private val vibrator: Vibrator? = appContext.stepVibrator()

    override fun playChime() {
        if (chimeId != 0) soundPool.play(chimeId, 0.85f, 0.85f, 1, 0, 1f)
    }

    override fun vibrate() {
        vibrator?.vibrate(CHIME_VIBRATION)
    }

    override fun dispose() {
        soundPool.release()
    }

    companion object {
        /** Quick double pulse ("brrr brrr") for step advances. */
        private val CHIME_VIBRATION: VibrationEffect =
            VibrationEffect.createWaveform(longArrayOf(0, 60, 120, 60), -1)
    }
}

@Composable
actual fun rememberStepEffects(): StepEffects {
    val context = LocalContext.current
    return remember(context.applicationContext) { AndroidStepEffects(context) }
}

/** Default Vibrator, working across API levels (26+). */
private fun Context.stepVibrator(): Vibrator? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

private val keepScreenOnCounts = WeakHashMap<View, Int>()

@Composable
actual fun PlatformKeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        val next = (keepScreenOnCounts[view] ?: 0) + 1
        keepScreenOnCounts[view] = next
        view.keepScreenOn = true
        onDispose {
            val remaining = (keepScreenOnCounts[view] ?: 1) - 1
            if (remaining <= 0) {
                keepScreenOnCounts.remove(view)
                view.keepScreenOn = false
            } else {
                keepScreenOnCounts[view] = remaining
            }
        }
    }
}

@Composable
actual fun PlatformQrImage(content: String, modifier: Modifier) {
    val qr by produceState<Bitmap?>(initialValue = null, content) {
        value = withContext(Dispatchers.Default) { qrBitmap(content) }
    }
    val bitmap = qr
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = "QR code",
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    } else {
        Box(modifier = modifier)
    }
}

/** Renders the QR with a built-in quiet zone, black on white. */
private fun qrBitmap(content: String, size: Int = 512): Bitmap {
    val matrix = QRCodeWriter().encode(
        content,
        BarcodeFormat.QR_CODE,
        size,
        size,
        mapOf(EncodeHintType.MARGIN to 4),
    )
    val pixels = IntArray(size * size)
    val black = 0xFF000000.toInt()
    val white = 0xFFFFFFFF.toInt()
    for (y in 0 until size) {
        val offset = y * size
        for (x in 0 until size) {
            pixels[offset + x] = if (matrix.get(x, y)) black else white
        }
    }
    return Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, size, 0, 0, size, size)
    }
}

private class AndroidShareActions(private val context: Context) : ShareActions {

    override fun copyText(text: String) {
        val clipboard =
            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Cup 'n Log", text))
    }

    override fun shareText(text: String, title: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, title))
    }
}

@Composable
actual fun rememberShareActions(): ShareActions {
    val context = LocalContext.current
    return remember(context) { AndroidShareActions(context) }
}

@Composable
actual fun PlatformAppIcon(modifier: Modifier) {
    CupnlogAppIconMark(modifier = modifier)
}

@Composable
actual fun rememberPlatformVersionInfo(): Pair<String, String> {
    val context = LocalContext.current
    val packageInfo = remember(context) {
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    val versionName = packageInfo.versionName ?: "Unknown"
    val buildNumber = PackageInfoCompat.getLongVersionCode(packageInfo).toString()
    return versionName to buildNumber
}

@Composable
actual fun PlatformCameraPreview(vm: CuppingViewModel) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var cameraGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                cameraGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA,
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> cameraGranted = granted }
    LaunchedEffect(Unit) {
        if (!cameraGranted) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (cameraGranted) {
        ScannerView(vm)
    } else {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    "Camera access is needed to scan a code.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(12.dp))
                FilledTonalButton(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    shape = RoundedCornerShape(12.dp),
                ) { Text("Allow camera") }
            }
        }
    }
}

/** The zxing embedded surface: QR-only, scanning pauses once a CofCup payload lands. */
@Composable
private fun ScannerView(vm: CuppingViewModel) {
    val context = LocalContext.current
    val barcodeView = remember {
        DecoratedBarcodeView(context).apply {
            barcodeView.decoderFactory = DefaultDecoderFactory(listOf(BarcodeFormat.QR_CODE))
        }
    }
    val callback = remember {
        BarcodeCallback { result ->
            val text = result.text ?: return@BarcodeCallback
            // True → a CofCup payload (valid or its own error) took over:
            // the confirm preview opened, so stop scanning. False → not a
            // CofCup code; the plain hint shows below and scanning continues.
            if (vm.handleIncoming(text)) barcodeView.pause()
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    // decodeContinuous() only sets the decode mode; the camera
                    // is opened and the preview started by resume() alone
                    // (CameraPreview's contract: both must be called).
                    barcodeView.resume()
                    barcodeView.decodeContinuous(callback)
                }
                Lifecycle.Event.ON_PAUSE -> barcodeView.pause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            barcodeView.pause()
        }
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f),
    ) {
        AndroidView(
            factory = { barcodeView },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
actual fun rememberPlatformPermissionsLauncher(
    onResult: (Map<String, Boolean>) -> Unit,
): (Array<String>) -> Unit {
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { result -> onResult(result) }
    return remember(launcher) {
        { permissions: Array<String> -> launcher.launch(permissions) }
    }
}

@Composable
actual fun rememberArePermissionsGranted(permissions: List<String>): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    fun checkAll(): Boolean = permissions.all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
    var granted by remember(permissions, context) { mutableStateOf(checkAll()) }
    DisposableEffect(lifecycleOwner, permissions, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = checkAll()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return granted
}

/** Android: full-width dialog whose window does not pan/resize with the IME. */
actual fun platformDialogProperties(): androidx.compose.ui.window.DialogProperties =
    androidx.compose.ui.window.DialogProperties(
        usePlatformDefaultWidth = false,
        decorFitsSystemWindows = false,
    )
