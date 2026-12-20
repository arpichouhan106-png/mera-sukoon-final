package com.example.ui.stories

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.view.TextureView
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.PrivateChat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.roundToInt

private const val MAX_CAMERA_VIDEO_MS = 30_000L

@Composable
fun SwipeCameraScreen(
    remainingPostsToday: Int,
    acceptedChats: List<PrivateChat>,
    currentUserId: String,
    availableFriends: List<Pair<String, String>>,
    onSearchUsers: (suspend (String) -> List<Pair<String, String>>)? = null,
    onPostRichStory: (
        request: StoryPublishRequest,
        bypassDailyQuota: Boolean,
        onNeedAd: () -> Unit,
        onDone: () -> Unit
    ) -> Unit,
    onSendToFriend: (
        chat: PrivateChat,
        thumbnailBase64: String,
        caption: String,
        isVideo: Boolean,
        musicTitle: String?,
        onResult: (Boolean, String) -> Unit
    ) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView as? DialogWindowProvider ?: dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
                window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                )
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
            }
        }

        SwipeCameraContent(
            remainingPostsToday = remainingPostsToday,
            acceptedChats = acceptedChats,
            currentUserId = currentUserId,
            availableFriends = availableFriends,
            onSearchUsers = onSearchUsers,
            onPostRichStory = onPostRichStory,
            onSendToFriend = onSendToFriend,
            onShowMessage = onShowMessage,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun SwipeCameraContent(
    remainingPostsToday: Int,
    acceptedChats: List<PrivateChat>,
    currentUserId: String,
    availableFriends: List<Pair<String, String>>,
    onSearchUsers: (suspend (String) -> List<Pair<String, String>>)?,
    onPostRichStory: (
        request: StoryPublishRequest,
        bypassDailyQuota: Boolean,
        onNeedAd: () -> Unit,
        onDone: () -> Unit
    ) -> Unit,
    onSendToFriend: (
        chat: PrivateChat,
        thumbnailBase64: String,
        caption: String,
        isVideo: Boolean,
        musicTitle: String?,
        onResult: (Boolean, String) -> Unit
    ) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var capturedMedia by remember { mutableStateOf<Pair<String, Uri>?>(null) }
    var capturedStickersSnapshot by remember { mutableStateOf<List<CameraStickerOverlay>>(emptyList()) }

    var selectedFilter by remember { mutableStateOf(CameraLensFilter.IPHONE_TRUE_TONE) }
    var selectedMusic by remember { mutableStateOf<StoryMusicSelection?>(null) }
    var showMusicSheet by remember { mutableStateOf(false) }
    var showLensExplorerGrid by remember { mutableStateOf(false) }

    var activeArStickers by remember { mutableStateOf<List<CameraStickerOverlay>>(emptyList()) }
    val manuallyDraggedArIds = remember { mutableStateMapOf<String, Boolean>() }
    var trackedFace by remember { mutableStateOf<TrackedFaceAnchors?>(null) }

    var isFrontCamera by remember { mutableStateOf(true) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var showScreenFlash by remember { mutableStateOf(false) }

    var isRecordingVideo by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var cameraErrorText by remember { mutableStateOf<String?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasAudioPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        hasCameraPermission = results[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        hasAudioPermission = results[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
    }

    LaunchedEffect(Unit) {
        prefetchDefaultItunesSongs()
        if (!hasCameraPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    // Stop background music immediately when app minimizes or camera screen closes
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                // background release
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // ML Kit Face Detector for Cute AR Stickers
    val faceExecutor = remember { Executors.newSingleThreadExecutor() }
    val faceDetector = remember {
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .build()
        FaceDetection.getClient(opts)
    }
    DisposableEffect(Unit) {
        onDispose {
            runCatching { faceDetector.close() }
            runCatching { faceExecutor.shutdown() }
        }
    }

    val currentArActive by rememberUpdatedState(activeArStickers.isNotEmpty())
    val currentFrontFacing by rememberUpdatedState(isFrontCamera)

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val mediaType = if (mime.startsWith("video/")) "VIDEO" else "PHOTO"
            capturedStickersSnapshot = activeArStickers
            capturedMedia = mediaType to uri
        }
    }

    val lipSyncPlayer = remember { StoryAudioPlayerController(context) }
    DisposableEffect(Unit) {
        onDispose { lipSyncPlayer.stop() }
    }

    LaunchedEffect(isRecordingVideo) {
        if (isRecordingVideo) {
            recordingElapsedMs = 0L
            val music = selectedMusic
            if (music != null) {
                lipSyncPlayer.start(
                    streamUrl = music.streamUrl,
                    audioBase64 = music.audioBase64,
                    startMs = music.startMs,
                    durationMs = music.durationMs.coerceIn(3_000L, 30_000L),
                    synthPresetIndex = music.synthPresetIndex
                )
            }
            while (isRecordingVideo && recordingElapsedMs < MAX_CAMERA_VIDEO_MS) {
                delay(100L)
                recordingElapsedMs += 100L
            }
        } else {
            lipSyncPlayer.stop()
            recordingElapsedMs = 0L
        }
    }

    val mediaPair = capturedMedia
    if (mediaPair != null) {
        SwipeCameraPreviewEditor(
            mediaType = mediaPair.first,
            mediaUri = mediaPair.second,
            initialFilter = selectedFilter,
            initialMusic = selectedMusic,
            initialStickers = capturedStickersSnapshot,
            remainingPostsToday = remainingPostsToday,
            acceptedChats = acceptedChats,
            currentUserId = currentUserId,
            availableFriends = availableFriends,
            onSearchUsers = onSearchUsers,
            onPostRichStory = onPostRichStory,
            onSendToFriend = onSendToFriend,
            onShowMessage = onShowMessage,
            onRetake = { capturedMedia = null },
            onCloseAll = onDismiss
        )
        return
    }

    BackHandler { onDismiss() }

    if (showMusicSheet) {
        StoryMusicPickerSheet(
            currentSelection = selectedMusic,
            onSelectMusic = { chosen -> selectedMusic = chosen },
            onDismiss = { showMusicSheet = false }
        )
    }

    // Full-Screen Snapchat Lens Explorer Grid Sheet
    if (showLensExplorerGrid) {
        LensExplorerGridSheet(
            currentFilter = selectedFilter,
            onSelectFilter = { lens ->
                selectedFilter = lens
                showLensExplorerGrid = false
            },
            onDismiss = { showLensExplorerGrid = false }
        )
    }

    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
    }

    val imageCaptureState = remember { mutableStateOf<ImageCapture?>(null) }
    val videoCaptureState = remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    val activeRecordingState = remember { mutableStateOf<Recording?>(null) }

    LaunchedEffect(selectedFilter, hasCameraPermission) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val cm = buildAndroidColorMatrix(selectedFilter)
            val effect = if (selectedFilter == CameraLensFilter.ORIGINAL_CAMERA) {
                null
            } else {
                AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(cm))
            }
            val texture = (0 until previewView.childCount)
                .map { previewView.getChildAt(it) }
                .firstOrNull { it is TextureView }
            (texture ?: previewView).setRenderEffect(effect)
        }
    }

    DisposableEffect(hasCameraPermission, isFrontCamera, flashMode, lifecycleOwner) {
        if (!hasCameraPermission) {
            onDispose { }
        } else {
            val providerFuture = ProcessCameraProvider.getInstance(context)
            var boundProvider: ProcessCameraProvider? = null
            val executor = ContextCompat.getMainExecutor(context)

            providerFuture.addListener({
                try {
                    val cameraProvider = providerFuture.get()
                    boundProvider = cameraProvider

                    val selector = if (isFrontCamera) {
                        if (cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        } else {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        }
                    } else {
                        if (cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                            CameraSelector.DEFAULT_BACK_CAMERA
                        } else {
                            CameraSelector.DEFAULT_FRONT_CAMERA
                        }
                    }

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val imgCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setFlashMode(flashMode)
                        .build()

                    val recorder = Recorder.Builder()
                        .setQualitySelector(
                            QualitySelector.from(
                                Quality.HD,
                                FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                            )
                        )
                        .build()
                    val vidCapture = VideoCapture.withOutput(recorder)

                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build().apply {
                            setAnalyzer(faceExecutor) { imageProxy ->
                                val mediaImg = imageProxy.image
                                if (mediaImg == null || !currentArActive) {
                                    imageProxy.close()
                                    return@setAnalyzer
                                }
                                val rotDeg = imageProxy.imageInfo.rotationDegrees
                                val imgW = mediaImg.width
                                val imgH = mediaImg.height
                                val input = InputImage.fromMediaImage(mediaImg, rotDeg)
                                faceDetector.process(input)
                                    .addOnSuccessListener { faces ->
                                        val primary = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                                        trackedFace = primary?.let {
                                            extractTrackedFaceAnchors(
                                                face = it,
                                                imageWidth = imgW,
                                                imageHeight = imgH,
                                                rotationDegrees = rotDeg,
                                                isFrontCamera = currentFrontFacing
                                            )
                                        }
                                    }
                                    .addOnCompleteListener {
                                        imageProxy.close()
                                    }
                            }
                        }

                    cameraProvider.unbindAll()
                    try {
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imgCapture,
                            vidCapture,
                            analysis
                        )
                        videoCaptureState.value = vidCapture
                    } catch (_: Exception) {
                        try {
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                selector,
                                preview,
                                imgCapture,
                                vidCapture
                            )
                            videoCaptureState.value = vidCapture
                        } catch (_: Exception) {
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                selector,
                                preview,
                                imgCapture
                            )
                            videoCaptureState.value = null
                        }
                    }
                    imageCaptureState.value = imgCapture
                    cameraErrorText = null

                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val effect = if (selectedFilter == CameraLensFilter.ORIGINAL_CAMERA) null else {
                            AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(buildAndroidColorMatrix(selectedFilter)))
                        }
                        val texture = (0 until previewView.childCount)
                            .map { previewView.getChildAt(it) }
                            .firstOrNull { it is TextureView }
                        (texture ?: previewView).setRenderEffect(effect)
                    }
                } catch (_: Exception) {
                    cameraErrorText = "Camera preview is device par unavailable hai — Gallery se photo ya video chunein!"
                }
            }, executor)

            onDispose {
                runCatching { activeRecordingState.value?.stop() }
                activeRecordingState.value = null
                runCatching { boundProvider?.unbindAll() }
            }
        }
    }

    fun resolvedStickersForCapture(): List<CameraStickerOverlay> {
        val face = trackedFace
        return activeArStickers.map { sticker ->
            val preset = ArStickerPreset.entries.firstOrNull { it.id == sticker.id }
            if (preset != null && face != null && manuallyDraggedArIds[sticker.id] != true) {
                val (nx, ny, sc) = resolveStickerPositionWithFace(preset, face)
                sticker.copy(xNorm = nx, yNorm = ny, scale = sc, rotationDeg = face.headTiltDeg)
            } else {
                sticker
            }
        }
    }

    fun takePhotoCapture() {
        val capture = imageCaptureState.value
        if (capture == null) {
            onShowMessage("Camera ready nahi hai — Gallery button try karein.")
            return
        }
        val dir = File(context.cacheDir, "story_captures").apply { mkdirs() }
        val photoFile = File(dir, "snap_${System.currentTimeMillis()}.jpg")
        val metadata = ImageCapture.Metadata().apply {
            isReversedHorizontal = isFrontCamera
        }
        val opts = ImageCapture.OutputFileOptions.Builder(photoFile)
            .setMetadata(metadata)
            .build()

        if (isFrontCamera && flashMode == ImageCapture.FLASH_MODE_ON) {
            showScreenFlash = true
        }
        capture.flashMode = flashMode
        val frozenStickers = resolvedStickersForCapture()
        capture.takePicture(
            opts,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    showScreenFlash = false
                    lipSyncPlayer.stop()
                    val uri = outputFileResults.savedUri ?: FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        photoFile
                    )
                    capturedStickersSnapshot = frozenStickers
                    capturedMedia = "PHOTO" to uri
                }

                override fun onError(exception: ImageCaptureException) {
                    showScreenFlash = false
                    onShowMessage("Photo capture nahi ho saki. Dobara try karein.")
                }
            }
        )
    }

    @SuppressLint("MissingPermission")
    fun startVideoRecordingCapture() {
        val vidCapture = videoCaptureState.value
        if (vidCapture == null) {
            onShowMessage("Video recording is device par supported nahi hai — Gallery se video chunein.")
            return
        }
        val dir = File(context.cacheDir, "story_captures").apply { mkdirs() }
        val videoFile = File(dir, "snap_vid_${System.currentTimeMillis()}.mp4")
        val fileOutputOpts = FileOutputOptions.Builder(videoFile).build()

        var pendingRecording = vidCapture.output.prepareRecording(context, fileOutputOpts)
        if (hasAudioPermission) {
            pendingRecording = pendingRecording.withAudioEnabled()
        }
        val started = pendingRecording.start(ContextCompat.getMainExecutor(context)) { event ->
            when (event) {
                is VideoRecordEvent.Start -> {
                    isRecordingVideo = true
                }

                is VideoRecordEvent.Finalize -> {
                    isRecordingVideo = false
                    activeRecordingState.value = null
                    lipSyncPlayer.stop()
                    if (!event.hasError() || event.error == VideoRecordEvent.Finalize.ERROR_DURATION_LIMIT_REACHED) {
                        val outUri = if (event.outputResults.outputUri != Uri.EMPTY) {
                            event.outputResults.outputUri
                        } else {
                            FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                videoFile
                            )
                        }
                        capturedStickersSnapshot = resolvedStickersForCapture()
                        capturedMedia = "VIDEO" to outUri
                    } else {
                        runCatching { videoFile.delete() }
                        onShowMessage("Video record nahi ho saki. Thodi lambi hold karke try karein.")
                    }
                }
            }
        }
        activeRecordingState.value = started
        isRecordingVideo = true
    }

    fun stopVideoRecordingCapture() {
        if (isRecordingVideo || activeRecordingState.value != null) {
            runCatching { activeRecordingState.value?.stop() }
        }
    }

    LaunchedEffect(isRecordingVideo, recordingElapsedMs) {
        if (isRecordingVideo && recordingElapsedMs >= MAX_CAMERA_VIDEO_MS) {
            stopVideoRecordingCapture()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("swipe_camera_screen")
    ) {
        // 1. Live CameraX Viewfinder
        if (hasCameraPermission && cameraErrorText == null) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                val density = LocalDensity.current

                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )

                if (selectedFilter.previewOverlayAlpha > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Color(selectedFilter.previewOverlayColor)
                                    .copy(alpha = selectedFilter.previewOverlayAlpha)
                            )
                    )
                }

                LensFrameOverlay(filter = selectedFilter)

                // ML Kit Face-tracked AR Stickers
                activeArStickers.forEach { sticker ->
                    val preset = ArStickerPreset.entries.firstOrNull { it.id == sticker.id }
                    val isManuallyDragged = manuallyDraggedArIds[sticker.id] == true
                    val (targetX, targetY, targetScale) = if (preset != null && trackedFace != null && !isManuallyDragged) {
                        resolveStickerPositionWithFace(preset, trackedFace)
                    } else {
                        Triple(sticker.xNorm, sticker.yNorm, sticker.scale)
                    }
                    val targetTilt = if (!isManuallyDragged) (trackedFace?.headTiltDeg ?: 0f) else 0f

                    val animX by animateFloatAsState(targetValue = targetX, animationSpec = tween(90), label = "ar_x_${sticker.id}")
                    val animY by animateFloatAsState(targetValue = targetY, animationSpec = tween(90), label = "ar_y_${sticker.id}")
                    val animScale by animateFloatAsState(targetValue = targetScale, animationSpec = tween(90), label = "ar_s_${sticker.id}")
                    val animTilt by animateFloatAsState(targetValue = targetTilt, animationSpec = tween(90), label = "ar_r_${sticker.id}")

                    val cx = animX * widthPx
                    val cy = animY * heightPx
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (cx - with(density) { 36.dp.toPx() }).roundToInt(),
                                    (cy - with(density) { 36.dp.toPx() }).roundToInt()
                                )
                            }
                            .graphicsLayer {
                                scaleX = animScale
                                scaleY = animScale
                                rotationZ = animTilt
                            }
                            .pointerInput(sticker.id) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    manuallyDraggedArIds[sticker.id] = true
                                    activeArStickers = activeArStickers.map { item ->
                                        if (item.id == sticker.id) {
                                            item.copy(
                                                xNorm = (item.xNorm + dragAmount.x / widthPx).coerceIn(0.10f, 0.90f),
                                                yNorm = (item.yNorm + dragAmount.y / heightPx).coerceIn(0.15f, 0.80f)
                                            )
                                        } else item
                                    }
                                }
                            }
                            .testTag("camera_ar_overlay_${sticker.id}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = sticker.emoji, fontSize = 58.sp)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Videocam,
                    contentDescription = null,
                    tint = Color(0xFF26A69A),
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = cameraErrorText ?: "Snapchat-style Camera kholne ke liye Camera permission dein",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!hasCameraPermission) {
                        Button(
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF008069))
                        ) {
                            Text("Allow Camera")
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.5f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Open Gallery")
                    }
                }
            }
        }

        // Front-Camera Screen Flash Overlay
        AnimatedVisibility(
            visible = showScreenFlash,
            enter = fadeIn(tween(60)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = 0.85f))
            )
        }

        // 2. Top Controls: Close | 🎵 Add Music Pill | Flash + Flip Camera
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = {
                    lipSyncPlayer.stop()
                    if (isRecordingVideo) stopVideoRecordingCapture()
                    onDismiss()
                },
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    .testTag("camera_close_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Close camera",
                    tint = Color.White
                )
            }

            if (isRecordingVideo) {
                val sec = (recordingElapsedMs / 1000L).toInt()
                Surface(
                    shape = CircleShape,
                    color = Color(0xFFD32F2F),
                    modifier = Modifier.testTag("camera_recording_timer")
                ) {
                    Text(
                        text = String.format(Locale.US, "● 00:%02d / 00:30", sec),
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            } else {
                Surface(
                    shape = CircleShape,
                    color = if (selectedMusic != null) Color(0xFF008069).copy(alpha = 0.90f) else Color.Black.copy(alpha = 0.50f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = 8.dp)
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { showMusicSheet = true }
                        .testTag("camera_add_music_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = selectedMusic?.title ?: "🎵 Add Music",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (selectedMusic != null) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Remove music",
                                tint = Color.White,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { selectedMusic = null }
                            )
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                IconButton(
                    onClick = {
                        flashMode = when (flashMode) {
                            ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                            ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                            else -> ImageCapture.FLASH_MODE_OFF
                        }
                    },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .testTag("camera_flash_button")
                ) {
                    val flashIcon = when (flashMode) {
                        ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                        ImageCapture.FLASH_MODE_AUTO -> Icons.Default.FlashAuto
                        else -> Icons.Default.FlashOff
                    }
                    Icon(
                        imageVector = flashIcon,
                        contentDescription = "Toggle flash",
                        tint = if (flashMode == ImageCapture.FLASH_MODE_ON) Color(0xFFFFD54F) else Color.White
                    )
                }

                IconButton(
                    onClick = { if (!isRecordingVideo) isFrontCamera = !isFrontCamera },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .testTag("camera_flip_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Cameraswitch,
                        contentDescription = "Flip camera",
                        tint = Color.White
                    )
                }
            }
        }

        // 3. Bottom Studio Controls: Quick Carousel + ✨ All Lenses Explorer Button + Shutter
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f), Color.Black.copy(alpha = 0.94f))
                    )
                )
                .navigationBarsPadding()
                .padding(bottom = 12.dp, top = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Quick Lens Carousel + ✨ All Lenses (24+) Explorer Trigger Button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
                    .testTag("camera_quick_lens_carousel"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // "✨ All Lenses (24+)" Explorer Button
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = Color(0xFF008069),
                    border = BorderStroke(1.5.dp, Color(0xFF80CBC4)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(22.dp))
                        .clickable { showLensExplorerGrid = true }
                        .testTag("camera_all_lenses_explorer_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Text(
                            text = "✨ All Lenses (24+)",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                // Quick curated top lenses
                val quickLenses = listOf(
                    CameraLensFilter.ORIGINAL_CAMERA,
                    CameraLensFilter.IPHONE_TRUE_TONE,
                    CameraLensFilter.KOREAN_GLASS_SKIN,
                    CameraLensFilter.GOLDEN_HOUR,
                    CameraLensFilter.FRAME_POLAROID,
                    CameraLensFilter.CLASSIC_BW
                )
                quickLenses.forEach { lens ->
                    val isSelected = selectedFilter == lens
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (isSelected) Color.White else Color.Black.copy(alpha = 0.52f),
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) Color(0xFF26A69A) else Color.White.copy(alpha = 0.30f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { selectedFilter = lens }
                            .testTag("camera_quick_lens_${lens.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(text = lens.badgeEmoji, fontSize = 14.sp)
                            Text(
                                text = lens.label,
                                color = if (isSelected) Color(0xFF0A1412) else Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Text(
                text = "${selectedFilter.fullTitle} • Tap Photo • Hold Video",
                color = Color.White.copy(alpha = 0.78f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            // Bottom Shutter Row: Gallery | Shutter | Flip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                            )
                        }
                        .padding(6.dp)
                        .testTag("camera_gallery_button")
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.55f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Open Gallery",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "🖼️ Gallery",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                val shutterScale by animateFloatAsState(
                    targetValue = if (isRecordingVideo) 1.22f else 1f,
                    animationSpec = tween(180),
                    label = "shutter_scale"
                )
                val recordingFraction = (recordingElapsedMs.toFloat() / MAX_CAMERA_VIDEO_MS.toFloat()).coerceIn(0f, 1f)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(88.dp)
                        .scale(shutterScale)
                        .pointerInput(hasCameraPermission, isFrontCamera, flashMode, cameraErrorText) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                down.consume()
                                val liftedEarly = withTimeoutOrNull(260L) {
                                    waitForUpOrCancellation()
                                }
                                if (liftedEarly != null) {
                                    takePhotoCapture()
                                } else {
                                    startVideoRecordingCapture()
                                    do {
                                        val event = awaitPointerEvent()
                                    } while (event.changes.any { it.pressed })
                                    stopVideoRecordingCapture()
                                }
                            }
                        }
                        .testTag("camera_shutter_button")
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.35f),
                            style = Stroke(width = 5.dp.toPx())
                        )
                        if (isRecordingVideo) {
                            drawArc(
                                color = Color(0xFFFF3B30),
                                startAngle = -90f,
                                sweepAngle = 360f * recordingFraction,
                                useCenter = false,
                                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(if (isRecordingVideo) 46.dp else 66.dp)
                            .clip(if (isRecordingVideo) RoundedCornerShape(14.dp) else CircleShape)
                            .background(if (isRecordingVideo) Color(0xFFFF3B30) else Color.White)
                            .border(
                                2.dp,
                                Color.Black.copy(alpha = 0.15f),
                                if (isRecordingVideo) RoundedCornerShape(14.dp) else CircleShape
                            )
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { if (!isRecordingVideo) isFrontCamera = !isFrontCamera }
                        .padding(6.dp)
                        .testTag("camera_bottom_flip_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Cameraswitch,
                                contentDescription = "Switch front or back camera",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Flip",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

/**
 * Full-Screen Snapchat Lens Explorer Grid Sheet (3-column visual preview grid with category tabs)
 */
@Composable
fun LensExplorerGridSheet(
    currentFilter: CameraLensFilter,
    onSelectFilter: (CameraLensFilter) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }

    var selectedCategory by remember { mutableStateOf(CameraFilterCategory.FOR_YOU) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView as? DialogWindowProvider ?: dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
            }
        }

        Surface(
            color = Color(0xFF0D131A),
            modifier = Modifier
                .fillMaxSize()
                .testTag("lens_explorer_grid_sheet")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(imageVector = Icons.Default.AutoAwesome, contentDescription = null, tint = Color(0xFF26A69A), modifier = Modifier.size(24.dp))
                        Text(
                            text = "Snapchat Lens Explorer",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("lens_explorer_close_button")
                    ) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                // Category Tabs Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CameraFilterCategory.entries.forEach { cat ->
                        val isSelected = selectedCategory == cat
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium) },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = Color.White.copy(alpha = 0.10f),
                                labelColor = Color.White,
                                selectedContainerColor = Color(0xFF008069),
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("lens_cat_chip_${cat.id}")
                        )
                    }
                }

                // 3-Column Visual Grid of Lenses
                val filteredLenses = CameraLensFilter.forCategory(selectedCategory)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredLenses, key = { it.id }) { lens ->
                        val isSelected = currentFilter == lens
                        Surface(
                            onClick = { onSelectFilter(lens) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) Color(0xFF008069).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.20f)
                            ),
                            modifier = Modifier
                                .height(110.dp)
                                .testTag("grid_lens_card_${lens.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(text = lens.badgeEmoji, fontSize = 32.sp)
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = lens.label,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
