package com.mlpt.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

internal fun readTrainerInviteFromLuma(
    pixels: ByteBuffer, width: Int, height: Int, rowStride: Int, pixelStride: Int,
): TrainerSyncAccess? {
    val buffer = pixels.duplicate()
    val start = buffer.position()
    if (width <= 0 || height <= 0 || rowStride <= 0 || pixelStride <= 0 ||
        (height - 1L) * rowStride + (width - 1L) * pixelStride >= buffer.remaining()) return null
    val luma = ByteArray(width * height)
    for (row in 0 until height) {
        val offset = start + row * rowStride
        if (pixelStride == 1) {
            buffer.position(offset)
            buffer.get(luma, row * width, width)
        } else {
            for (column in 0 until width) luma[row * width + column] = buffer.get(offset + column * pixelStride)
        }
    }
    val image = PlanarYUVLuminanceSource(luma, width, height, 0, 0, width, height, false)
    val text = try {
        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(image))).text
    } catch (_: ReaderException) {
        return null
    }
    return parseTrainerInviteQr(text, allowLocal = true)
}

@Composable
internal fun TrainerInviteScanner(onScan: (TrainerSyncAccess) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionAnswered by remember { mutableStateOf(granted) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = it
        permissionAnswered = true
    }
    LaunchedEffect(Unit) { if (!granted) permission.launch(Manifest.permission.CAMERA) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Scan trainer invite") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when {
                    granted -> {
                        Text("Point your camera at the MzFit QR code shown by your trainer.")
                        TrainerInviteCamera(onScan)
                    }
                    permissionAnswered -> Text("Camera access is off. You can still paste the invitation in the inbox.")
                    else -> Text("Allow camera access to scan your trainer’s code.")
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Back to inbox") } },
    )
}

@Composable
private fun TrainerInviteCamera(onScan: (TrainerSyncAccess) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val scanned by rememberUpdatedState(onScan)
    val view = remember(context) { PreviewView(context).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        scaleType = PreviewView.ScaleType.FIT_CENTER
    } }
    var error by remember { mutableStateOf(false) }
    if (!error) AndroidView({ view }, Modifier.fillMaxWidth().height(240.dp))
    else Text("Couldn’t open the camera. Return to the inbox to paste the invitation.", color = MaterialTheme.colorScheme.error)

    DisposableEffect(lifecycle, view) {
        val main = ContextCompat.getMainExecutor(context)
        val worker = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        val active = AtomicBoolean(true)
        val delivered = AtomicBoolean(false)
        val preview = Preview.Builder().build().apply { setSurfaceProvider(view.surfaceProvider) }
        val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        var provider: ProcessCameraProvider? = null
        var previousFrame = 0L
        analysis.setAnalyzer(worker) { frame ->
            try {
                val now = SystemClock.elapsedRealtime()
                if (active.get() && !delivered.get() && now - previousFrame >= 120) {
                    previousFrame = now
                    val y = frame.planes.first()
                    val invite = readTrainerInviteFromLuma(y.buffer, frame.width, frame.height, y.rowStride, y.pixelStride)
                    if (invite != null && delivered.compareAndSet(false, true)) {
                        main.execute { if (active.get()) scanned(invite) }
                    }
                }
            } finally {
                frame.close()
            }
        }
        future.addListener({
            if (active.get()) {
                try {
                    val camera = future.get()
                    provider = camera
                    val selector = if (camera.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA
                        else CameraSelector.DEFAULT_FRONT_CAMERA
                    camera.bindToLifecycle(lifecycle, selector, preview, analysis)
                } catch (_: Exception) {
                    error = true
                }
            }
        }, main)
        onDispose {
            active.set(false)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            worker.shutdown()
        }
    }
}
