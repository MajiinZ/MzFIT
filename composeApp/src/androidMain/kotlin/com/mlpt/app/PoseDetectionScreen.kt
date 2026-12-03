package com.mlpt.app

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Surface
import android.view.View
import android.widget.FrameLayout
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCaseGroup
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.camera.view.transform.CoordinateTransform
import androidx.camera.view.transform.ImageProxyTransformFactory
import androidx.compose.runtime.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.pose.Pose
import com.google.mlkit.vision.pose.PoseDetection
import com.google.mlkit.vision.pose.defaults.PoseDetectorOptions
import com.mlpt.shared.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.exp
import kotlin.math.hypot

private val coachingJoints = listOf(PoseJoint.LeftShoulder to 11, PoseJoint.RightShoulder to 12,
    PoseJoint.LeftElbow to 13, PoseJoint.RightElbow to 14, PoseJoint.LeftWrist to 15, PoseJoint.RightWrist to 16,
    PoseJoint.LeftHip to 23, PoseJoint.RightHip to 24, PoseJoint.LeftKnee to 25, PoseJoint.RightKnee to 26,
    PoseJoint.LeftAnkle to 27, PoseJoint.RightAnkle to 28)

private val poseLandmarkJoints = coachingJoints + listOf(PoseJoint.LeftHeel to 29, PoseJoint.RightHeel to 30,
    PoseJoint.LeftFoot to 31, PoseJoint.RightFoot to 32)

@Composable
@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class, androidx.camera.view.TransformExperimental::class)
internal fun LivePoseCamera(exercise: PoseExercise, front: Boolean, onStatus: (String) -> Unit, onFrame: (CoachingFrame) -> Unit,
    onTrackingReset: () -> Unit, quality: PoseQuality, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val preview = remember { PreviewView(context).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        // Keep the whole camera field visible; do not silently crop feet or wrists.
        scaleType = PreviewView.ScaleType.FIT_CENTER
        setBackgroundColor(Color.BLACK)
        contentDescription = "Live camera preview with confidence-filtered pose tracking"
    } }
    val overlay = remember { PoseOverlay(context) }
    val latestResult = remember { AtomicLong(Long.MIN_VALUE) }
    var viewSize by remember { mutableStateOf(IntSize.Zero) }
    var settledViewSize by remember { mutableStateOf(IntSize.Zero) }
    var streaming by remember { mutableStateOf(false) }
    var cameraUnavailable by remember { mutableStateOf(false) }
    LaunchedEffect(viewSize) {
        if (viewSize.width > 0 && viewSize.height > 0) {
            delay(200)
            settledViewSize = viewSize
        }
    }
    DisposableEffect(preview, owner) {
        val observer = androidx.lifecycle.Observer<PreviewView.StreamState> { streaming = it == PreviewView.StreamState.STREAMING }
        preview.previewStreamState.observe(owner, observer)
        onDispose { preview.previewStreamState.removeObserver(observer) }
    }
    val statusCallback by rememberUpdatedState(onStatus)
    val frameCallback by rememberUpdatedState(onFrame)
    val resetCallback by rememberUpdatedState(onTrackingReset)
    SideEffect { overlay.setExercise(exercise); overlay.setQuality(quality) }
    LaunchedEffect(front, settledViewSize) {
        while (isActive) {
            delay(250)
            val latest = latestResult.get()
            if (latest != Long.MIN_VALUE && SystemClock.elapsedRealtime() - latest > 1_000) {
                latestResult.set(Long.MIN_VALUE)
                overlay.clear(); resetCallback()
                statusCallback("Tracking paused. Hold still briefly to reacquire your position.")
            }
        }
    }
    Box(modifier) {
        AndroidView(factory = {
            FrameLayout(context).apply {
                addView(preview, FrameLayout.LayoutParams(-1, -1))
                addView(overlay, FrameLayout.LayoutParams(-1, -1))
            }
        }, modifier = Modifier.fillMaxSize().onSizeChanged { viewSize = it })
        if (!streaming) {
            Column(Modifier.fillMaxSize().background(BrandNavy), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)) {
                if (!cameraUnavailable) CircularProgressIndicator(color = BrandLime)
                Text(if (cameraUnavailable) "Camera unavailable" else "Adjusting camera…", color = ComposeColor.White)
            }
        }
    }

    DisposableEffect(owner, exercise, front, settledViewSize) {
        if (settledViewSize == IntSize.Zero) return@DisposableEffect onDispose { }
        cameraUnavailable = false
        resetCallback(); overlay.clear(); latestResult.set(Long.MIN_VALUE)
        val closed = AtomicBoolean(false)
        val orientationGeneration = AtomicInteger(0)
        val executor = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val detector = PoseDetection.getClient(PoseDetectorOptions.Builder().setDetectorMode(PoseDetectorOptions.STREAM_MODE).build())
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var rotation = preview.display?.rotation ?: Surface.ROTATION_0
        val cameraPreview = Preview.Builder().setTargetRotation(rotation).build().also { it.surfaceProvider = preview.surfaceProvider }
        val analysis = ImageAnalysis.Builder().setTargetRotation(rotation).setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        // ML Kit coordinates are based on the rotated full buffer, not crop-relative coordinates.
        val transformFactory = ImageProxyTransformFactory().apply { isUsingRotationDegrees = true; isUsingCropRect = false }
        val displays = context.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (closed.get() || preview.display?.displayId != displayId) return
                val next = preview.display?.rotation ?: return
                if (next != rotation) {
                    rotation = next; orientationGeneration.incrementAndGet()
                    cameraPreview.targetRotation = next; analysis.targetRotation = next
                    overlay.clear(); resetCallback(); latestResult.set(Long.MIN_VALUE)
                    statusCallback("Camera rotated. Hold your start position to resume tracking.")
                }
            }
        }
        displays.registerDisplayListener(displayListener, Handler(Looper.getMainLooper()))
        statusCallback("Starting camera…")
        analysis.setAnalyzer(executor) { proxy ->
            if (closed.get()) { proxy.close(); return@setAnalyzer }
            val image = proxy.image
            if (image == null) { proxy.close(); return@setAnalyzer }
            val imageRotation = proxy.imageInfo.rotationDegrees
            val frameWidth = if (imageRotation == 90 || imageRotation == 270) proxy.height else proxy.width
            val frameHeight = if (imageRotation == 90 || imageRotation == 270) proxy.width else proxy.height
            val frameTime = SystemClock.elapsedRealtime()
            val generation = orientationGeneration.get()
            try {
                val sourceTransform = transformFactory.getOutputTransform(proxy)
                detector.process(InputImage.fromMediaImage(image, imageRotation))
                    .addOnSuccessListener(main) { pose ->
                        if (!closed.get() && generation == orientationGeneration.get()) {
                            if (SystemClock.elapsedRealtime() - frameTime > 1_000) {
                                overlay.clear(); resetCallback()
                                statusCallback("Analysis is delayed. Keep the camera steady and wait for tracking.")
                            } else {
                                latestResult.set(SystemClock.elapsedRealtime())
                                val points = poseLandmarkJoints.mapNotNull { (joint, id) ->
                                    pose.getPoseLandmark(id)?.let { joint to PosePoint(it.position.x, it.position.y, it.inFrameLikelihood) }
                                }.toMap()
                                frameCallback(CoachingFrame(frameTime, frameWidth.toFloat(), frameHeight.toFloat(), points))
                                val target = preview.outputTransform
                                val feet = if (target != null) overlay.update(pose, CoordinateTransform(sourceTransform, target), frameWidth.toFloat(), frameHeight.toFloat()) else { overlay.clear(); 0 }
                                val needed = poseJointsFor(exercise)
                                val confident = points.filterKeys { it in needed }.values.count { posePointUsable(it, frameWidth.toFloat(), frameHeight.toFloat()) }
                                statusCallback(if (confident == 0) "No confident body tracking. Step into view in good lighting."
                                    else "Tracking confidence: $confident / ${needed.size} relevant joints" + if (feet > 0) " · $feet ${if (feet == 1) "foot" else "feet"} tracked" else "")
                            }
                        }
                    }
                    .addOnFailureListener(main) {
                        if (!closed.get()) { overlay.clear(); resetCallback(); statusCallback("Detection unavailable. Stop and restart the camera to retry.") }
                    }
                    .addOnCompleteListener { proxy.close() }
            } catch (_: Exception) {
                proxy.close()
                main.execute { if (!closed.get()) { overlay.clear(); resetCallback(); statusCallback("Unable to analyze camera frames. Stop and retry.") } }
            }
        }
        providerFuture.addListener({
            if (!closed.get()) {
                try {
                    val ready = providerFuture.get(); provider = ready
                    val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                    preview.doOnLayout {
                        if (!closed.get()) {
                            try {
                                check(ready.hasCamera(selector))
                                val currentRotation = preview.display?.rotation ?: Surface.ROTATION_0
                                cameraPreview.targetRotation = currentRotation; analysis.targetRotation = currentRotation
                                rotation = currentRotation
                                val viewport = preview.viewPort ?: error("Preview is not ready")
                                ready.bindToLifecycle(owner, selector, UseCaseGroup.Builder().setViewPort(viewport).addUseCase(cameraPreview).addUseCase(analysis).build())
                                statusCallback("Camera ready. Keep the required joints in view and hold your start position.")
                            } catch (_: Exception) { cameraUnavailable = true; overlay.clear(); statusCallback("Camera unavailable. Try switching cameras, or stop and restart.") }
                        }
                    }
                } catch (_: Exception) { cameraUnavailable = true; overlay.clear(); statusCallback("Camera unavailable. Try switching cameras, or stop and restart.") }
            }
        }, main)
        onDispose {
            closed.set(true); displays.unregisterDisplayListener(displayListener)
            analysis.clearAnalyzer(); provider?.unbind(cameraPreview, analysis)
            detector.close(); executor.shutdown(); overlay.clear()
        }
    }
}

/** Smoothing is display-only. Rep counting always uses independently validated analysis frames. */
@androidx.annotation.OptIn(androidx.camera.view.TransformExperimental::class)
private class PoseOverlay(context: Context) : View(context) {
    private var points = emptyMap<Int, PointF>()
    private var quality = PoseQuality.NotVisible
    private var exercise = PoseExercise.Squat
    private var previousTime = 0L
    private var leftLegFrames = 0
    private var rightLegFrames = 0
    private val density = resources.displayMetrics.density
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 2.2f * density; strokeCap = Paint.Cap.ROUND }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(150, 0, 0, 0); strokeWidth = 4.4f * density; strokeCap = Paint.Cap.ROUND }
    private val bones = listOf(11 to 12, 11 to 13, 13 to 15, 12 to 14, 14 to 16,
        11 to 23, 12 to 24, 23 to 24, 23 to 25, 25 to 27, 24 to 26, 26 to 28,
        27 to 29, 29 to 31, 27 to 31, 28 to 30, 30 to 32, 28 to 32)
    fun update(value: Pose, transform: CoordinateTransform, frameWidth: Float, frameHeight: Float): Int {
        val now = SystemClock.elapsedRealtime()
        val alpha = if (previousTime == 0L) 1f else (1 - exp(-(now - previousTime).coerceAtLeast(1) / 65.0)).toFloat()
        val rawPoints = poseLandmarkJoints.mapNotNull { (joint, id) -> value.getPoseLandmark(id)?.let {
            joint to PosePoint(it.position.x, it.position.y, it.inFrameLikelihood)
        } }.toMap()
        val legs = confidentlyVisibleLegJoints(CoachingFrame(now, frameWidth, frameHeight, rawPoints))
        leftLegFrames = if (PoseJoint.LeftFoot in legs) (leftLegFrames + 1).coerceAtMost(3) else 0
        rightLegFrames = if (PoseJoint.RightFoot in legs) (rightLegFrames + 1).coerceAtMost(3) else 0
        val visibleLegs = legs.filter { joint -> if (joint.name.startsWith("Left")) leftLegFrames >= 3 else rightLegFrames >= 3 }.toSet()
        val allowed = poseJointsFor(exercise) + visibleLegs
        val next = poseLandmarkJoints.filter { it.first in allowed }.mapNotNull { (_, id) -> value.getPoseLandmark(id)?.let { landmark ->
            val raw = PosePoint(landmark.position.x, landmark.position.y, landmark.inFrameLikelihood)
            if (!posePointUsable(raw, frameWidth, frameHeight)) return@let null
            val mapped = PointF(raw.x, raw.y); transform.mapPoint(mapped)
            if (!mapped.x.isFinite() || !mapped.y.isFinite() || mapped.x !in 0f..width.toFloat() || mapped.y !in 0f..height.toFloat()) return@let null
            val old = points[id]
            val smooth = old != null && hypot(mapped.x - old.x, mapped.y - old.y) < minOf(width, height) * 0.2f
            id to if (smooth) PointF(old!!.x + (mapped.x - old.x) * alpha, old.y + (mapped.y - old.y) * alpha) else mapped
        } }.toMap()
        points = next; previousTime = now; invalidate()
        return listOf(31, 32).count { it in points }
    }
    fun clear() { points = emptyMap(); previousTime = 0L; leftLegFrames = 0; rightLegFrames = 0; invalidate() }
    fun setExercise(value: PoseExercise) { if (exercise != value) { exercise = value; clear() } }
    fun setQuality(value: PoseQuality) {
        quality = value
        paint.color = when (value) {
            PoseQuality.WithinChecks -> Color.rgb(65, 225, 170)
            PoseQuality.Adjust, PoseQuality.CameraAngle -> Color.rgb(255, 199, 95)
            else -> Color.rgb(136, 204, 245)
        }
        if (value == PoseQuality.NotVisible) clear() else invalidate()
    }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (quality == PoseQuality.NotVisible) return
        val connections = bones + if (exercise == PoseExercise.PushUp) buildList {
            if (25 !in points) add(23 to 27)
            if (26 !in points) add(24 to 28)
        } else emptyList()
        connections.forEach { (a, b) ->
            val start = points[a]; val end = points[b]
            if (start != null && end != null) {
                canvas.drawLine(start.x, start.y, end.x, end.y, shadow)
                canvas.drawLine(start.x, start.y, end.x, end.y, paint)
            }
        }
        points.values.forEach { p ->
            canvas.drawCircle(p.x, p.y, 4.2f * density, shadow)
            canvas.drawCircle(p.x, p.y, 2.8f * density, paint)
        }
    }
}
