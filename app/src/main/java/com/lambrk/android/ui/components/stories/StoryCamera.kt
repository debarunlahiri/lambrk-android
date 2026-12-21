package com.lambrk.android.ui.components.stories

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.MirrorMode
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lambrk.android.domain.model.StoryLimits
import com.lambrk.android.ui.components.Fa
import com.lambrk.android.ui.components.LightSystemBarIcons
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A press shorter than this takes a photo; a longer one records until it's let go. */
private const val HOLD_MS = 350L
private const val VIDEO_BITRATE = 3_500_000

private enum class Flash(val label: String, val mode: Int) {
    OFF("Flash off", ImageCapture.FLASH_MODE_OFF),
    AUTO("Flash auto", ImageCapture.FLASH_MODE_AUTO),
    ON("Flash on", ImageCapture.FLASH_MODE_ON),
}

private fun granted(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

/**
 * The story camera: tap the button for a photo, hold it to record. Gallery and camera switch sit beside
 * it, and flash, timer and grid at the top right.
 */
@Composable
fun StoryCamera(
    full: Boolean,
    checking: Boolean,
    error: String?,
    newFile: (video: Boolean) -> File,
    onCaptured: (File, video: Boolean) -> Unit,
    onFailed: (String) -> Unit,
    onGallery: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(granted(context, Manifest.permission.CAMERA)) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = granted(context, Manifest.permission.CAMERA)
    }

    fun ask() = permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
    LaunchedEffect(Unit) { if (!allowed || !granted(context, Manifest.permission.RECORD_AUDIO)) ask() }
    LightSystemBarIcons()

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (allowed) {
            Viewfinder(full, newFile, onCaptured, onFailed, onGallery)
        } else {
            Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Allow the camera to take photos and videos for your story.", color = Color.White, textAlign = TextAlign.Center)
                Button(
                    onClick = ::ask,
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) { Text("Allow camera") }
                TextButton(onClick = onGallery) { Text("Choose from gallery", color = Color.White) }
            }
        }
        IconButton(onClick = onClose, modifier = Modifier.statusBarsPadding().padding(8.dp)) { Icon(Fa.Close, "Close", tint = Color.White) }
        if (checking) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        error?.let {
            Text(
                it, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center,
                modifier = Modifier.align(Alignment.Center).padding(24.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.7f)).padding(12.dp),
            )
        }
    }
}

@SuppressLint("MissingPermission") // Sound is only asked for when the permission is there.
@Composable
private fun BoxScope.Viewfinder(
    full: Boolean,
    newFile: (video: Boolean) -> File,
    onCaptured: (File, video: Boolean) -> Unit,
    onFailed: (String) -> Unit,
    onGallery: () -> Unit,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val executor = remember { ContextCompat.getMainExecutor(context) }

    var front by rememberSaveable { mutableStateOf(false) }
    var flash by rememberSaveable { mutableStateOf(Flash.OFF) }
    var timer by rememberSaveable { mutableIntStateOf(0) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(0) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var seconds by remember { mutableFloatStateOf(0f) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    val preview = remember { Preview.Builder().build() }
    val imageCapture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    val videoCapture = remember {
        val recorder = Recorder.Builder()
            .setQualitySelector(QualitySelector.from(Quality.HD, FallbackStrategy.lowerQualityOrHigherThan(Quality.HD)))
            // Two minutes at this rate stays well under the upload limit.
            .setTargetVideoEncodingBitRate(VIDEO_BITRATE)
            .build()
        VideoCapture.Builder(recorder).setMirrorMode(MirrorMode.MIRROR_MODE_ON_FRONT_ONLY).build()
    }
    val view = remember { PreviewView(context).apply { implementationMode = PreviewView.ImplementationMode.COMPATIBLE } }

    DisposableEffect(Unit) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({ provider = future.get() }, executor)
        // The screen stays while the picture is edited, so the camera is let go by hand.
        onDispose {
            recording?.close()
            provider?.unbindAll()
        }
    }
    LaunchedEffect(provider, front) {
        val cameras = provider ?: return@LaunchedEffect
        val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
        preview.setSurfaceProvider(view.surfaceProvider)
        camera = runCatching {
            cameras.unbindAll()
            cameras.bindToLifecycle(owner, selector, preview, imageCapture, videoCapture)
        }.recoverCatching {
            // Some phones can't run all three at once: photos still work there.
            cameras.unbindAll()
            cameras.bindToLifecycle(owner, selector, preview, imageCapture)
        }.onFailure { onFailed("Couldn't open the camera") }.getOrNull()
    }
    LaunchedEffect(flash) { imageCapture.flashMode = flash.mode }

    fun takePhoto() {
        val file = newFile(false)
        // A selfie is saved as it looked on screen.
        val options = ImageCapture.OutputFileOptions.Builder(file)
            .setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = front })
            .build()
        imageCapture.takePicture(
            options, executor,
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) = onCaptured(file, false)
                override fun onError(exception: ImageCaptureException) = onFailed("Couldn't take the photo")
            },
        )
    }

    fun tap() {
        if (full || countdown > 0 || recording != null) return
        if (timer == 0) {
            takePhoto()
        } else {
            scope.launch {
                for (left in timer downTo 1) {
                    countdown = left
                    delay(1_000)
                }
                countdown = 0
                takePhoto()
            }
        }
    }

    fun startRecording() {
        if (full || countdown > 0 || recording != null) return
        val file = newFile(true)
        val options = FileOutputOptions.Builder(file).setDurationLimitMillis(StoryLimits.MAX_VIDEO_SECONDS * 1000L).build()
        if (flash == Flash.ON) camera?.cameraControl?.enableTorch(true)
        val pending = videoCapture.output.prepareRecording(context, options)
        if (granted(context, Manifest.permission.RECORD_AUDIO)) pending.withAudioEnabled()
        seconds = 0f
        recording = pending.start(executor) { event ->
            seconds = event.recordingStats.recordedDurationNanos / 1_000_000_000f
            if (event is VideoRecordEvent.Finalize) {
                recording = null
                camera?.cameraControl?.enableTorch(false)
                // Reaching the time limit counts as an error there, but the video is complete.
                val complete = !event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED
                if (complete && file.length() > 0) onCaptured(file, true) else onFailed("Hold a little longer to record")
            }
        }
    }

    fun stopRecording() {
        recording?.stop()
    }

    AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
    // Tap to focus, pinch to zoom.
    Box(
        Modifier.fillMaxSize()
            .pointerInput(camera) {
                detectTransformGestures { _, _, zoom, _ ->
                    val current = camera ?: return@detectTransformGestures
                    val ratio = current.cameraInfo.zoomState.value?.zoomRatio ?: 1f
                    current.cameraControl.setZoomRatio(ratio * zoom)
                }
            }
            .pointerInput(camera) {
                detectTapGestures { at ->
                    val point = view.meteringPointFactory.createPoint(at.x, at.y)
                    camera?.cameraControl?.startFocusAndMetering(FocusMeteringAction.Builder(point).build())
                }
            },
    )
    if (grid) {
        Canvas(Modifier.fillMaxSize()) {
            val line = Color.White.copy(alpha = 0.4f)
            for (i in 1..2) {
                drawLine(line, Offset(size.width * i / 3, 0f), Offset(size.width * i / 3, size.height), 1.dp.toPx())
                drawLine(line, Offset(0f, size.height * i / 3), Offset(size.width, size.height * i / 3), 1.dp.toPx())
            }
        }
    }
    if (countdown > 0) Text(
        "$countdown",
        color = Color.White,
        style = MaterialTheme.typography.displayLarge,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.align(Alignment.Center)
    )

    if (recording == null) {
        Column(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(12.dp),
            horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Crossed out while off, so the state shows without reading the label.
            OptionChip(Fa.Bolt, flash.label, crossed = flash == Flash.OFF) {
                flash = Flash.entries[(flash.ordinal + 1) % Flash.entries.size]
            }
            OptionChip(Fa.Clock, if (timer == 0) "Timer off" else "${timer}s") {
                timer = when (timer) {
                    0 -> 3
                    3 -> 10
                    else -> 0
                }
            }
            OptionChip(Fa.Grid, if (grid) "Grid on" else "Grid off") { grid = !grid }
        }
    } else {
        Text(
            "%d:%02d / %d:00".format(seconds.toInt() / 60, seconds.toInt() % 60, StoryLimits.MAX_VIDEO_SECONDS / 60),
            color = Color.White, fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(20.dp)
                .clip(CircleShape).background(Color.Red.copy(alpha = 0.8f)).padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }

    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            if (full) "You have the most stories allowed" else if (recording != null) "Let go to stop" else "Tap for photo, hold for video",
            color = Color.White, style = MaterialTheme.typography.labelMedium,
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            // Both keep their place while recording, so the button doesn't move under the thumb.
            Box(Modifier.size(52.dp)) {
                if (recording == null) RoundButton(Fa.Images, "Choose from gallery", onGallery)
            }
            CaptureButton(
                recording = recording != null, progress = seconds / StoryLimits.MAX_VIDEO_SECONDS,
                onTap = ::tap, onHoldStart = ::startRecording, onHoldEnd = ::stopRecording,
            )
            Box(Modifier.size(52.dp)) {
                if (recording == null) RoundButton(Fa.Swap, "Switch camera") { front = !front }
            }
        }
    }
}

@Composable
private fun CaptureButton(recording: Boolean, progress: Float, onTap: () -> Unit, onHoldStart: () -> Unit, onHoldEnd: () -> Unit) {
    // The gesture outlives recompositions, so it reads the latest callbacks.
    val tap by rememberUpdatedState(onTap)
    val start by rememberUpdatedState(onHoldStart)
    val end by rememberUpdatedState(onHoldEnd)

    Box(
        Modifier.size(84.dp)
            .semantics {
                contentDescription = "Take photo. Hold to record video."
                onClick { tap(); true }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown()
                    var released = false
                    val quick = withTimeoutOrNull(HOLD_MS) {
                        released = waitForUpOrCancellation() != null
                        true
                    }
                    if (quick != null) {
                        if (released) tap()
                    } else {
                        start()
                        // Until the finger lifts, wherever it has wandered to.
                        do {
                            val event = awaitPointerEvent()
                        } while (event.changes.any { it.pressed })
                        end()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 5.dp.toPx()
            drawCircle(
                Color.White.copy(alpha = if (recording) 0.35f else 1f),
                radius = size.minDimension / 2 - stroke / 2,
                style = Stroke(stroke)
            )
            if (recording) {
                drawArc(
                    Color.Red, startAngle = -90f, sweepAngle = 360f * progress.coerceIn(0f, 1f), useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2), size = size.copy(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Box(
            Modifier.size(if (recording) 36.dp else 66.dp).clip(if (recording) RoundedCornerShape(10.dp) else CircleShape)
                .background(if (recording) Color.Red else Color.White)
        )
    }
}

@Composable
private fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.45f))
            .border(1.dp, Color.White.copy(alpha = 0.6f), CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(22.dp)) }
}

@Composable
private fun OptionChip(icon: ImageVector, label: String, crossed: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.45f)).clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon, null, tint = Color.White,
            modifier = Modifier.size(14.dp).drawWithContent {
                drawContent()
                if (crossed) drawLine(Color.White, Offset(0f, 0f), Offset(size.width, size.height), 1.5.dp.toPx(), StrokeCap.Round)
            },
        )
        Spacer(Modifier.width(6.dp))
        Text(label, color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
    }
}
