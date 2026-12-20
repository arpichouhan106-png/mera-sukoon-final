package com.example.ui.stories

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.camera.core.AspectRatio
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.PrivateChat
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.components.AvatarBadge
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PRO_CAMERA_MAX_VIDEO_MS = 30_000L

@Composable
fun MeraSukoonProCamera(
    remainingPostsToday: Int,
    acceptedChats: List<PrivateChat> = emptyList(),
    currentUserId: String = "",
    availableFriends: List<Pair<String, String>> = emptyList(),
    initialEditorMedia: Pair<String, Uri>? = null,
    targetFriendChat: PrivateChat? = null,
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
    ) -> Unit = { _, _, _, _, _, onRes -> onRes(false, "Unavailable") },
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
        DisposableEffect(dialogView) {
            val window = (dialogView as? DialogWindowProvider ?: dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
                window.clearFlags(
                    WindowManager.LayoutParams.FLAG_DIM_BEHIND or
                        WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM
                )
                window.addFlags(
                    WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                )
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
                @Suppress("DEPRECATION")
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                ViewCompat.requestApplyInsets(window.decorView)
            }
            onDispose { }
        }

        MeraSukoonProCameraContent(
            remainingPostsToday = remainingPostsToday,
            acceptedChats = acceptedChats,
            currentUserId = currentUserId,
            availableFriends = availableFriends,
            initialEditorMedia = initialEditorMedia,
            targetFriendChat = targetFriendChat,
            onSearchUsers = onSearchUsers,
            onPostRichStory = onPostRichStory,
            onSendToFriend = onSendToFriend,
            onShowMessage = onShowMessage,
            onDismiss = onDismiss
        )
    }
}

private fun applyRenderEffectToPreview(previewView: PreviewView, filter: CameraLensFilter) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val effect = if (filter == CameraLensFilter.ORIGINAL_CAMERA) {
        null
    } else {
        AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(buildAndroidColorMatrix(filter)))
    }
    val texture = (0 until previewView.childCount)
        .map { previewView.getChildAt(it) }
        .firstOrNull { it is TextureView }
    if (texture != null) {
        previewView.setRenderEffect(null)
        texture.setRenderEffect(effect)
    } else {
        previewView.setRenderEffect(effect)
    }
}

@OptIn(ExperimentalGetImage::class)
@Composable
private fun MeraSukoonProCameraContent(
    remainingPostsToday: Int,
    acceptedChats: List<PrivateChat>,
    currentUserId: String,
    availableFriends: List<Pair<String, String>>,
    initialEditorMedia: Pair<String, Uri>?,
    targetFriendChat: PrivateChat?,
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

    var capturedMedia by remember(initialEditorMedia) {
        mutableStateOf<Pair<String, Uri>?>(initialEditorMedia)
    }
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
        if (initialEditorMedia == null && !hasCameraPermission) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    val lipSyncPlayer = remember { StoryAudioPlayerController(context) }

    // Instant cleanup on minimize, pause, stop, back, or dialog close
    DisposableEffect(lifecycleOwner, lipSyncPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                lipSyncPlayer.stop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            lipSyncPlayer.stop()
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
            lipSyncPlayer.stop()
            capturedStickersSnapshot = activeArStickers
            capturedMedia = mediaType to uri
        }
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
            while (isRecordingVideo && recordingElapsedMs < PRO_CAMERA_MAX_VIDEO_MS) {
                delay(100L)
                recordingElapsedMs += 100L
            }
        } else {
            lipSyncPlayer.stop()
            recordingElapsedMs = 0L
        }
    }

    fun toggleArPreset(preset: ArStickerPreset) {
        val alreadyActive = activeArStickers.any { it.id == preset.id }
        if (alreadyActive) {
            activeArStickers = activeArStickers.filterNot { it.id == preset.id }
            manuallyDraggedArIds.remove(preset.id)
        } else {
            val face = trackedFace
            val (nx, ny, sc) = resolveStickerPositionWithFace(preset, face)
            val spread = if (preset == ArStickerPreset.CHEEK_HEARTS && face != null) {
                (abs(face.rightCheekX - face.leftCheekX) / 2f).coerceIn(0.08f, 0.24f)
            } else {
                0.13f
            }
            activeArStickers = activeArStickers + CameraStickerOverlay(
                id = preset.id,
                emoji = preset.emoji,
                text = preset.label,
                isArFace = true,
                isPill = false,
                xNorm = nx,
                yNorm = ny,
                scale = sc,
                rotationDeg = face?.headTiltDeg ?: 0f,
                dualCheekHalfSpread = spread
            )
        }
    }

    val mediaPair = capturedMedia
    if (mediaPair != null) {
        ProCameraPreviewEditor(
            mediaType = mediaPair.first,
            mediaUri = mediaPair.second,
            initialFilter = selectedFilter,
            initialMusic = selectedMusic,
            initialStickers = capturedStickersSnapshot,
            remainingPostsToday = remainingPostsToday,
            acceptedChats = acceptedChats,
            targetFriendChat = targetFriendChat,
            currentUserId = currentUserId,
            availableFriends = availableFriends,
            onSearchUsers = onSearchUsers,
            onPostRichStory = onPostRichStory,
            onSendToFriend = onSendToFriend,
            onShowMessage = onShowMessage,
            onRetake = {
                if (initialEditorMedia != null) {
                    onDismiss()
                } else {
                    capturedMedia = null
                }
            },
            onCloseAll = onDismiss
        )
        return
    }

    BackHandler {
        lipSyncPlayer.stop()
        onDismiss()
    }

    if (showMusicSheet) {
        StoryMusicPickerSheet(
            currentSelection = selectedMusic,
            onSelectMusic = { chosen -> selectedMusic = chosen },
            onDismiss = { showMusicSheet = false }
        )
    }

    if (showLensExplorerGrid) {
        ProLensExplorerGridSheet(
            currentFilter = selectedFilter,
            activeArStickerIds = activeArStickers.map { it.id }.toSet(),
            onSelectFilter = { lens ->
                selectedFilter = lens
                showLensExplorerGrid = false
            },
            onToggleArPreset = { preset -> toggleArPreset(preset) },
            onDismiss = { showLensExplorerGrid = false }
        )
    }

    val currentFilterState by rememberUpdatedState(selectedFilter)
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setOnHierarchyChangeListener(object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View?, child: View?) {
                    post { applyRenderEffectToPreview(this@apply, currentFilterState) }
                }

                override fun onChildViewRemoved(parent: View?, child: View?) = Unit
            })
        }
    }

    val imageCaptureState = remember { mutableStateOf<ImageCapture?>(null) }
    val videoCaptureState = remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    val activeRecordingState = remember { mutableStateOf<Recording?>(null) }

    LaunchedEffect(selectedFilter, hasCameraPermission) {
        applyRenderEffectToPreview(previewView, selectedFilter)
        previewView.post { applyRenderEffectToPreview(previewView, selectedFilter) }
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

                    val preview = Preview.Builder()
                        .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }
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
                    previewView.post { applyRenderEffectToPreview(previewView, currentFilterState) }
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
                val spread = if (preset == ArStickerPreset.CHEEK_HEARTS) {
                    (abs(face.rightCheekX - face.leftCheekX) / 2f).coerceIn(0.08f, 0.24f)
                } else {
                    sticker.dualCheekHalfSpread
                }
                sticker.copy(
                    xNorm = nx,
                    yNorm = ny,
                    scale = sc,
                    rotationDeg = face.headTiltDeg,
                    dualCheekHalfSpread = spread
                )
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
                is VideoRecordEvent.Start -> isRecordingVideo = true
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
        if (isRecordingVideo && recordingElapsedMs >= PRO_CAMERA_MAX_VIDEO_MS) {
            stopVideoRecordingCapture()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("mera_sukoon_pro_camera")
    ) {
        // 1. Live CameraX Viewfinder + Distinct Filter Grading + Frame + ML Kit Face AR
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

                activeArStickers.forEach { sticker ->
                    val preset = ArStickerPreset.entries.firstOrNull { it.id == sticker.id }
                    val isManuallyDragged = manuallyDraggedArIds[sticker.id] == true
                    val (targetX, targetY, targetScale) = if (preset != null && trackedFace != null && !isManuallyDragged) {
                        resolveStickerPositionWithFace(preset, trackedFace)
                    } else {
                        Triple(sticker.xNorm, sticker.yNorm, sticker.scale)
                    }
                    val targetTilt = if (!isManuallyDragged) (trackedFace?.headTiltDeg ?: 0f) else 0f
                    val cheekSpread = if (preset == ArStickerPreset.CHEEK_HEARTS && trackedFace != null && !isManuallyDragged) {
                        (abs(trackedFace!!.rightCheekX - trackedFace!!.leftCheekX) / 2f).coerceIn(0.08f, 0.24f)
                    } else {
                        sticker.dualCheekHalfSpread.takeIf { it > 0.02f } ?: 0.13f
                    }

                    val animX by animateFloatAsState(targetValue = targetX, animationSpec = tween(90), label = "ar_x_${sticker.id}")
                    val animY by animateFloatAsState(targetValue = targetY, animationSpec = tween(90), label = "ar_y_${sticker.id}")
                    val animScale by animateFloatAsState(targetValue = targetScale, animationSpec = tween(90), label = "ar_s_${sticker.id}")
                    val animTilt by animateFloatAsState(targetValue = targetTilt, animationSpec = tween(90), label = "ar_r_${sticker.id}")

                    val cx = animX * widthPx
                    val cy = animY * heightPx
                    val spreadPx = cheekSpread * widthPx

                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (cx - with(density) { 46.dp.toPx() }).roundToInt(),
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
                        if (sticker.id == ArStickerPreset.CHEEK_HEARTS.id) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(
                                    with(density) { (spreadPx * 1.15f).toDp().coerceIn(28.dp, 120.dp) }
                                ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "❤️", fontSize = 36.sp)
                                Text(text = "❤️", fontSize = 36.sp)
                            }
                        } else {
                            Text(text = sticker.emoji, fontSize = 58.sp)
                        }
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

        // 2. Top Controls: Close | ♪ Music Pill | Flash + Flip Camera
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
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
                            text = selectedMusic?.title ?: "♪ Add Music",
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

        // 3. Bottom Studio Controls: Quick Carousel (Filters + AR Masks + ✨ All Lenses) + Shutter Row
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
                .padding(bottom = 16.dp, top = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp)
                    .testTag("camera_quick_lens_carousel"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = "✨ All Lenses (20+)",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }

                // Quick AR Face Sticker toggles
                ArStickerPreset.entries.forEach { preset ->
                    val isArActive = activeArStickers.any { it.id == preset.id }
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (isArActive) Color(0xFFE91E63) else Color.Black.copy(alpha = 0.52f),
                        border = BorderStroke(
                            width = if (isArActive) 2.dp else 1.dp,
                            color = if (isArActive) Color(0xFFFF80AB) else Color.White.copy(alpha = 0.30f)
                        ),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable { toggleArPreset(preset) }
                            .testTag("camera_quick_ar_${preset.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(text = preset.emoji, fontSize = 14.sp)
                            Text(
                                text = preset.label,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (isArActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Curated Color & Frame Lenses
                val quickLenses = listOf(
                    CameraLensFilter.ORIGINAL_CAMERA,
                    CameraLensFilter.IPHONE_TRUE_TONE,
                    CameraLensFilter.KOREAN_GLASS_SKIN,
                    CameraLensFilter.ROSE_PINK_BLUSH,
                    CameraLensFilter.GOLDEN_SUNLIGHT,
                    CameraLensFilter.BOLLYWOOD_CINEMA,
                    CameraLensFilter.FRAME_POLAROID,
                    CameraLensFilter.FRAME_FLOATING_HEARTS,
                    CameraLensFilter.NOIR_BW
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

            val arCountText = if (activeArStickers.isNotEmpty()) " • ${activeArStickers.size} AR" else ""
            Text(
                text = "${selectedFilter.fullTitle}$arCountText • Tap Photo • Hold Video",
                color = Color.White.copy(alpha = 0.82f),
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
                    label = "pro_shutter_scale"
                )
                val recordingFraction = (recordingElapsedMs.toFloat() / PRO_CAMERA_MAX_VIDEO_MS.toFloat()).coerceIn(0f, 1f)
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
 * Full-Screen 3-Column Snapchat Lens Explorer Grid (Filters, Frames & ML Kit AR Face Masks)
 */
@Composable
fun ProLensExplorerGridSheet(
    currentFilter: CameraLensFilter,
    activeArStickerIds: Set<String> = emptySet(),
    onSelectFilter: (CameraLensFilter) -> Unit,
    onToggleArPreset: (ArStickerPreset) -> Unit = {},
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
        DisposableEffect(dialogView) {
            val window = (dialogView as? DialogWindowProvider ?: dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
                ViewCompat.requestApplyInsets(window.decorView)
            }
            onDispose { }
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
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFF26A69A),
                            modifier = Modifier.size(24.dp)
                        )
                        Text(
                            text = "All Lenses (24+)",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Text("Done", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold)
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("lens_explorer_close_button")
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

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
                            label = {
                                Text(
                                    cat.label,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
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

                val filteredLenses = CameraLensFilter.forCategory(selectedCategory)
                val arItems = when (selectedCategory) {
                    CameraFilterCategory.CUTE_AR -> ArStickerPreset.entries.toList()
                    CameraFilterCategory.FOR_YOU -> ArStickerPreset.entries.toList()
                    else -> emptyList()
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(filteredLenses, key = { "lens_${it.id}" }) { lens ->
                        val isSelected = currentFilter == lens
                        val swatchColor = if (lens.previewOverlayAlpha > 0f) {
                            Color(lens.previewOverlayColor).copy(alpha = 0.45f)
                        } else {
                            Color.White.copy(alpha = 0.12f)
                        }
                        Surface(
                            onClick = { onSelectFilter(lens) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isSelected) Color(0xFF008069).copy(alpha = 0.85f) else Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.20f)
                            ),
                            modifier = Modifier
                                .height(114.dp)
                                .testTag("grid_lens_card_${lens.id}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = lens.badgeEmoji, fontSize = 26.sp)
                                }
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

                    items(arItems, key = { "ar_${it.id}" }) { ar ->
                        val isArActive = ar.id in activeArStickerIds
                        Surface(
                            onClick = { onToggleArPreset(ar) },
                            shape = RoundedCornerShape(16.dp),
                            color = if (isArActive) Color(0xFFE91E63).copy(alpha = 0.78f) else Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(
                                width = if (isArActive) 2.dp else 1.dp,
                                color = if (isArActive) Color(0xFFFF80AB) else Color.White.copy(alpha = 0.20f)
                            ),
                            modifier = Modifier
                                .height(114.dp)
                                .testTag("grid_ar_card_${ar.id}")
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (isArActive) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Active AR Mask",
                                        tint = Color.White,
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(16.dp)
                                    )
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(text = ar.emoji, fontSize = 32.sp)
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = ar.label,
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = if (isArActive) FontWeight.Bold else FontWeight.SemiBold,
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
}

@OptIn(UnstableApi::class)
@Composable
fun ProCameraPreviewEditor(
    mediaType: String,
    mediaUri: Uri,
    initialFilter: CameraLensFilter,
    initialMusic: StoryMusicSelection?,
    initialStickers: List<CameraStickerOverlay>,
    remainingPostsToday: Int,
    acceptedChats: List<PrivateChat>,
    targetFriendChat: PrivateChat? = null,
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
    onRetake: () -> Unit,
    onCloseAll: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var selectedFilter by remember { mutableStateOf(initialFilter) }
    var selectedMusic by remember { mutableStateOf(initialMusic) }
    var stickers by remember { mutableStateOf(initialStickers) }
    var sukoonMoodIdx by remember { mutableIntStateOf(0) }

    var caption by remember { mutableStateOf("") }
    var showCaptionBar by remember { mutableStateOf(false) }
    var visibility by remember { mutableStateOf("EVERYONE") }

    var selectedMentionUids by remember { mutableStateOf<List<String>>(emptyList()) }
    val mentionLabelsByUid = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(availableFriends) {
        availableFriends.forEach { (uid, label) ->
            if (uid.isNotBlank() && label.isNotBlank()) mentionLabelsByUid[uid] = label
        }
    }

    var showMusicSheet by remember { mutableStateOf(false) }
    var showLensExplorer by remember { mutableStateOf(false) }
    var showMentionDialog by remember { mutableStateOf(false) }
    var showFriendPickerDialog by remember { mutableStateOf(false) }
    var pendingQuotaAdAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    var isBusy by remember { mutableStateOf(false) }
    var busyLabel by remember { mutableStateOf("") }

    var loadedPhoto by remember(mediaUri) { mutableStateOf<Bitmap?>(null) }
    var videoMeta by remember(mediaUri) { mutableStateOf<VideoMetaInfo?>(null) }

    LaunchedEffect(mediaType, mediaUri) {
        if (mediaType == "PHOTO") {
            val bmp = loadFullHdStoryBitmap(context, mediaUri)
            loadedPhoto = bmp
            if (bmp == null) {
                onShowMessage("Photo load nahi ho saki. Dobara try karein.")
                onRetake()
            }
        } else {
            videoMeta = inspectVideoMetadata(context, mediaUri)
        }
    }

    val musicPlayer = remember { StoryAudioPlayerController(context) }
    val exoPlayer = remember(mediaType, mediaUri) {
        if (mediaType == "VIDEO") {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(mediaUri))
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
                prepare()
            }
        } else null
    }

    // Stop music & pause/release video immediately on minimize, back, or screen dispose
    DisposableEffect(lifecycleOwner, musicPlayer, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> {
                    musicPlayer.stop()
                    exoPlayer?.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (mediaType == "VIDEO" && !isBusy) {
                        exoPlayer?.play()
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            musicPlayer.stop()
            exoPlayer?.stop()
            exoPlayer?.release()
        }
    }

    LaunchedEffect(selectedMusic, showMusicSheet) {
        val m = selectedMusic
        if (m != null && !showMusicSheet) {
            musicPlayer.start(
                streamUrl = m.streamUrl,
                audioBase64 = m.audioBase64,
                startMs = m.startMs,
                durationMs = m.durationMs.coerceIn(3_000L, 30_000L),
                synthPresetIndex = m.synthPresetIndex
            )
        } else {
            musicPlayer.stop()
        }
    }

    LaunchedEffect(exoPlayer, selectedMusic) {
        exoPlayer?.volume = if (selectedMusic != null) 0f else 1f
    }

    BackHandler {
        musicPlayer.stop()
        exoPlayer?.pause()
        onRetake()
    }

    if (showMusicSheet) {
        StoryMusicPickerSheet(
            currentSelection = selectedMusic,
            onSelectMusic = { chosen -> selectedMusic = chosen },
            onDismiss = { showMusicSheet = false }
        )
    }

    if (showLensExplorer) {
        ProLensExplorerGridSheet(
            currentFilter = selectedFilter,
            activeArStickerIds = stickers.filter { it.isArFace }.map { it.id }.toSet(),
            onSelectFilter = { lens ->
                selectedFilter = lens
                showLensExplorer = false
            },
            onToggleArPreset = { preset ->
                val exists = stickers.any { it.id == preset.id }
                stickers = if (exists) {
                    stickers.filterNot { it.id == preset.id }
                } else {
                    stickers + CameraStickerOverlay(
                        id = preset.id,
                        emoji = preset.emoji,
                        text = preset.label,
                        isArFace = true,
                        isPill = false,
                        xNorm = preset.defaultX,
                        yNorm = preset.defaultY,
                        scale = preset.defaultScale,
                        dualCheekHalfSpread = 0.14f
                    )
                }
            },
            onDismiss = { showLensExplorer = false }
        )
    }

    if (pendingQuotaAdAction != null) {
        RewardedVideoAdDialog(
            rewardTitle = "Posting your Story ✨",
            autoCompleteFallback = true,
            onRewardEarned = {
                val action = pendingQuotaAdAction
                pendingQuotaAdAction = null
                action?.invoke()
            },
            onDismiss = {
                pendingQuotaAdAction = null
                isBusy = false
            }
        )
    }

    fun togglePillSticker(id: String, emoji: String, text: String, x: Float, y: Float) {
        val exists = stickers.any { it.id == id }
        stickers = if (exists) {
            stickers.filterNot { it.id == id }
        } else {
            stickers + CameraStickerOverlay(
                id = id,
                emoji = emoji,
                text = text,
                isArFace = false,
                isPill = true,
                xNorm = x,
                yNorm = y
            )
        }
    }

    fun buildMentionUsernames(): List<String> = selectedMentionUids.mapNotNull { uid ->
        val lbl = mentionLabelsByUid[uid].orEmpty()
        val inParens = lbl.substringAfter("(@", "").substringBefore(")", "")
        inParens.ifBlank { lbl.substringBefore(" (").removePrefix("@").trim() }.takeIf { it.isNotBlank() }
    }.distinct()

    fun publishToStory() {
        if (isBusy) return
        isBusy = true
        busyLabel = if (mediaType == "VIDEO") "Preparing Video..." else "Posting Story..."
        scope.launch {
            val request = if (mediaType == "PHOTO") {
                val filteredBmp = renderFilteredSnapBitmap(context, mediaUri, selectedFilter, stickers)
                val b64 = filteredBmp?.let {
                    encodeBitmapForStoryBase64(it).also { runCatching { filteredBmp.recycle() } }
                }
                if (b64 == null) {
                    isBusy = false
                    onShowMessage("Photo export nahi ho saki (< 180 KB compression error). Dobara try karein.")
                    return@launch
                }
                StoryPublishRequest(
                    storyType = "PHOTO",
                    imageBase64 = b64,
                    musicTitle = selectedMusic?.title,
                    musicArtist = selectedMusic?.artist,
                    musicCoverUrl = selectedMusic?.coverUrl,
                    musicUrl = selectedMusic?.streamUrl,
                    musicAudioBase64 = selectedMusic?.audioBase64,
                    musicStartMs = selectedMusic?.startMs ?: 0L,
                    musicDurationMs = selectedMusic?.durationMs ?: 0L,
                    musicShowLyrics = selectedMusic?.showLyrics ?: false,
                    musicLyricsText = selectedMusic?.lyricsText,
                    musicFontStyle = selectedMusic?.fontStyle ?: "POETIC_ITALIC",
                    caption = caption.trim(),
                    visibility = visibility,
                    mentionedUserIds = selectedMentionUids,
                    mentionedUsernames = buildMentionUsernames()
                )
            } else {
                exoPlayer?.pause()
                val dur = (videoMeta?.durationMs ?: 15_000L).coerceIn(1_000L, MAX_STORY_VIDEO_DURATION_MS)
                val trimmed = trimAndCompressStoryVideo(
                    context = context,
                    sourceUri = mediaUri,
                    startMs = 0L,
                    endMs = dur,
                    muteOriginalAudio = selectedMusic != null
                )
                if (trimmed == null) {
                    isBusy = false
                    onShowMessage("Video compress nahi ho saki (max 30s). Chhoti clip try karein.")
                    return@launch
                }
                StoryPublishRequest(
                    storyType = "VIDEO",
                    videoBase64 = trimmed.inlineBase64,
                    videoChunks = trimmed.chunks,
                    videoDurationMs = trimmed.durationMs,
                    musicTitle = selectedMusic?.title,
                    musicArtist = selectedMusic?.artist,
                    musicCoverUrl = selectedMusic?.coverUrl,
                    musicUrl = selectedMusic?.streamUrl,
                    musicAudioBase64 = selectedMusic?.audioBase64,
                    musicStartMs = selectedMusic?.startMs ?: 0L,
                    musicDurationMs = selectedMusic?.durationMs ?: 0L,
                    musicShowLyrics = selectedMusic?.showLyrics ?: false,
                    musicLyricsText = selectedMusic?.lyricsText,
                    musicFontStyle = selectedMusic?.fontStyle ?: "POETIC_ITALIC",
                    caption = caption.trim(),
                    visibility = visibility,
                    mentionedUserIds = selectedMentionUids,
                    mentionedUsernames = buildMentionUsernames()
                )
            }

            fun invokePost(bypassQuota: Boolean) {
                musicPlayer.stop()
                exoPlayer?.pause()
                onPostRichStory(
                    request,
                    bypassQuota,
                    {
                        isBusy = false
                        pendingQuotaAdAction = {
                            isBusy = true
                            busyLabel = "Publishing..."
                            invokePost(true)
                        }
                    },
                    {
                        isBusy = false
                        onCloseAll()
                    }
                )
            }

            if (remainingPostsToday <= 0) {
                isBusy = false
                pendingQuotaAdAction = {
                    isBusy = true
                    busyLabel = "Publishing..."
                    invokePost(true)
                }
            } else {
                invokePost(false)
            }
        }
    }

    fun saveToGallery() {
        if (isBusy) return
        isBusy = true
        busyLabel = "Saving..."
        scope.launch {
            val res = if (mediaType == "PHOTO") {
                val bmp = renderFilteredSnapBitmap(context, mediaUri, selectedFilter, stickers)
                if (bmp == null) {
                    Result.failure(IllegalStateException("Photo save nahi ho saki."))
                } else {
                    savePhotoToDeviceGallery(context, bmp).also { runCatching { bmp.recycle() } }
                }
            } else {
                saveVideoToDeviceGallery(context, mediaUri)
            }
            isBusy = false
            res.onSuccess { msg -> onShowMessage(msg) }
                .onFailure { err -> onShowMessage(err.localizedMessage ?: "Gallery mein save nahi ho saka.") }
        }
    }

    fun sendToFriend(chat: PrivateChat) {
        if (isBusy) return
        showFriendPickerDialog = false
        isBusy = true
        busyLabel = "Sending Snap..."
        scope.launch {
            val thumbB64 = if (mediaType == "PHOTO") {
                val bmp = renderFilteredSnapBitmap(context, mediaUri, selectedFilter, stickers)
                bmp?.let { encodeBitmapForChatThumbBase64(it).also { runCatching { bmp.recycle() } } }
            } else {
                extractFilteredVideoThumbBase64(context, mediaUri, selectedFilter, stickers)
            }
            if (thumbB64 == null) {
                isBusy = false
                onShowMessage("Snap prepare nahi ho saka. Dobara try karein.")
                return@launch
            }
            musicPlayer.stop()
            exoPlayer?.pause()
            onSendToFriend(
                chat,
                thumbB64,
                caption.trim(),
                mediaType == "VIDEO",
                selectedMusic?.title
            ) { ok, _ ->
                isBusy = false
                if (ok) {
                    onCloseAll()
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("pro_camera_preview_editor")
    ) {
        // 1. Live Filtered Preview Canvas
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val density = LocalDensity.current

            if (mediaType == "PHOTO") {
                val bmp = loadedPhoto
                if (bmp != null) {
                    val colorFilter = remember(selectedFilter) {
                        if (selectedFilter == CameraLensFilter.ORIGINAL_CAMERA) null
                        else ColorFilter.colorMatrix(buildComposeColorMatrix(selectedFilter))
                    }
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Captured snap preview",
                        contentScale = ContentScale.Crop,
                        colorFilter = colorFilter,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(color = Color.White)
                }
            } else {
                val player = exoPlayer
                if (player != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                this.player = player
                                setOnTouchListener { _, ev ->
                                    if (ev.action == MotionEvent.ACTION_UP) {
                                        if (player.isPlaying) player.pause() else player.play()
                                    }
                                    true
                                }
                            }
                        },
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
                }
            }

            LensFrameOverlay(filter = selectedFilter)

            stickers.forEach { sticker ->
                val centerX = sticker.xNorm * canvasW
                val centerY = sticker.yNorm * canvasH
                val spreadPx = (sticker.dualCheekHalfSpread.takeIf { it > 0.02f } ?: 0.13f) * canvasW
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (centerX - with(density) { 48.dp.toPx() }).roundToInt(),
                                (centerY - with(density) { 24.dp.toPx() }).roundToInt()
                            )
                        }
                        .graphicsLayer {
                            scaleX = sticker.scale
                            scaleY = sticker.scale
                            rotationZ = sticker.rotationDeg
                        }
                        .pointerInput(sticker.id) {
                            detectDragGestures { change, dragAmount ->
                                change.consume()
                                stickers = stickers.map { item ->
                                    if (item.id == sticker.id) {
                                        item.copy(
                                            xNorm = (item.xNorm + dragAmount.x / canvasW).coerceIn(0.10f, 0.90f),
                                            yNorm = (item.yNorm + dragAmount.y / canvasH).coerceIn(0.12f, 0.86f)
                                        )
                                    } else item
                                }
                            }
                        }
                        .clickable {
                            if (sticker.id == "mood_sticker") {
                                sukoonMoodIdx = (sukoonMoodIdx + 1) % SUKOON_MOOD_STICKERS.size
                                val nextMood = SUKOON_MOOD_STICKERS[sukoonMoodIdx]
                                stickers = stickers.map {
                                    if (it.id == "mood_sticker") it.copy(text = nextMood) else it
                                }
                            }
                        }
                        .testTag("preview_sticker_${sticker.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (sticker.id == ArStickerPreset.CHEEK_HEARTS.id) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(
                                with(density) { (spreadPx * 1.15f).toDp().coerceIn(28.dp, 120.dp) }
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "❤️", fontSize = 36.sp)
                            Text(text = "❤️", fontSize = 36.sp)
                        }
                    } else if (sticker.isArFace || !sticker.isPill) {
                        Text(text = sticker.emoji, fontSize = 54.sp)
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xAA101820),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f))
                        ) {
                            Text(
                                text = sticker.text,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }

        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = {
                    musicPlayer.stop()
                    exoPlayer?.pause()
                    if (!isBusy) onRetake()
                },
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                    .testTag("camera_preview_retake_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Retake",
                    tint = Color.White
                )
            }

            Surface(
                shape = CircleShape,
                color = if (selectedMusic != null) Color(0xFF008069).copy(alpha = 0.90f) else Color.Black.copy(alpha = 0.52f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                modifier = Modifier
                    .weight(1f, fill = false)
                    .padding(horizontal = 8.dp)
                    .minimumInteractiveComponentSize()
                    .clip(CircleShape)
                    .clickable { showMusicSheet = true }
                    .testTag("camera_preview_music_pill")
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
                        text = selectedMusic?.title ?: "♪ Add Music",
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

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(
                    onClick = { showLensExplorer = true },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.45f), CircleShape)
                        .testTag("camera_preview_lenses_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = "Change filter or frame",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = { showMentionDialog = true },
                    modifier = Modifier
                        .background(
                            if (selectedMentionUids.isNotEmpty()) Color(0xFF008069).copy(alpha = 0.85f)
                            else Color.Black.copy(alpha = 0.45f),
                            CircleShape
                        )
                        .testTag("camera_preview_mention_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.AlternateEmail,
                        contentDescription = "Mention friends",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = { showCaptionBar = !showCaptionBar },
                    modifier = Modifier
                        .background(
                            if (showCaptionBar || caption.isNotBlank()) Color(0xFF008069).copy(alpha = 0.85f)
                            else Color.Black.copy(alpha = 0.45f),
                            CircleShape
                        )
                        .testTag("camera_preview_caption_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Title,
                        contentDescription = "Add caption",
                        tint = Color.White
                    )
                }
            }
        }

        // Bottom Controls Dock — strictly wrapped in .navigationBarsPadding().imePadding() + 16.dp bottom spacing
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f), Color.Black.copy(alpha = 0.96f))
                    )
                )
                .navigationBarsPadding()
                .imePadding()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (showCaptionBar) {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 180) caption = it },
                    placeholder = { Text("Caption likhein...", color = Color.White.copy(alpha = 0.65f)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color(0xFF26A69A),
                        unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                        focusedContainerColor = Color.Black.copy(alpha = 0.45f),
                        unfocusedContainerColor = Color.Black.copy(alpha = 0.45f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("camera_preview_caption_input")
                )
            }

            // Stickers & Visibility Quick Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = visibility == "EVERYONE",
                    onClick = { visibility = "EVERYONE" },
                    leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Everyone", fontSize = 11.sp) },
                    modifier = Modifier.testTag("camera_visibility_everyone")
                )
                FilterChip(
                    selected = visibility == "FOLLOWERS",
                    onClick = { visibility = "FOLLOWERS" },
                    leadingIcon = { Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Followers", fontSize = 11.sp) },
                    modifier = Modifier.testTag("camera_visibility_followers")
                )
                val hasTimeSticker = stickers.any { it.id == "time_sticker" }
                FilterChip(
                    selected = hasTimeSticker,
                    onClick = {
                        togglePillSticker(
                            id = "time_sticker",
                            emoji = "🕒",
                            text = "🕒 ${currentFormattedClockSticker()}",
                            x = 0.5f,
                            y = 0.25f
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Time", fontSize = 11.sp) },
                    modifier = Modifier.testTag("camera_sticker_time")
                )
                val hasMoodSticker = stickers.any { it.id == "mood_sticker" }
                FilterChip(
                    selected = hasMoodSticker,
                    onClick = {
                        togglePillSticker(
                            id = "mood_sticker",
                            emoji = "✨",
                            text = SUKOON_MOOD_STICKERS[sukoonMoodIdx],
                            x = 0.5f,
                            y = 0.34f
                        )
                    },
                    label = { Text("✨ Mood", fontSize = 11.sp) },
                    modifier = Modifier.testTag("camera_sticker_mood")
                )
                if (selectedMentionUids.isNotEmpty()) {
                    AssistChip(
                        onClick = { showMentionDialog = true },
                        label = { Text("@${selectedMentionUids.size} tagged", fontSize = 11.sp, color = Color(0xFF80CBC4)) }
                    )
                }
            }

            // 3 Instant Post-Capture Actions: ⬇️ Save | ➤ Friend | ✨ Story
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { saveToGallery() },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("camera_action_save_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Save to gallery", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                val targetFriendName = targetFriendChat?.let { chat ->
                    val isU1 = chat.user1Id == currentUserId
                    (if (isU1) chat.user2Name else chat.user1Name).ifBlank { "Friend" }.substringBefore(" ")
                }
                Button(
                    onClick = {
                        when {
                            targetFriendChat != null -> sendToFriend(targetFriendChat)
                            acceptedChats.isEmpty() -> onShowMessage("Pehle kisi dost ko follow / accept karein Snap bhejne ke liye.")
                            else -> showFriendPickerDialog = true
                        }
                    },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF2563EB),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("camera_action_send_friend_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = targetFriendName ?: "Friend",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Button(
                    onClick = { publishToStory() },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(18.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF008069),
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1.15f)
                        .height(48.dp)
                        .testTag("camera_action_post_story_button")
                ) {
                    Text("✨ Story", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }

        if (isBusy) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF141B22)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(22.dp),
                            strokeWidth = 2.5.dp,
                            color = Color(0xFF26A69A)
                        )
                        Text(
                            text = busyLabel.ifBlank { "Processing..." },
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (showFriendPickerDialog) {
        AlertDialog(
            onDismissRequest = { showFriendPickerDialog = false },
            title = { Text("💬 Send to Friend", fontWeight = FontWeight.Bold) },
            text = {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(acceptedChats, key = { it.id }) { chat ->
                        val isU1 = chat.user1Id == currentUserId
                        val friendName = (if (isU1) chat.user2Name else chat.user1Name).ifBlank { "Dost" }
                        val avatarIdx = if (isU1) chat.user2AvatarIndex else chat.user1AvatarIndex
                        val handle = (if (isU1) chat.user2UniqueId else chat.user1UniqueId).trim()
                        Surface(
                            onClick = { sendToFriend(chat) },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("send_snap_friend_${chat.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarBadge(avatarIndex = avatarIdx, size = 38.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(friendName, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (handle.isNotBlank()) {
                                        Text(handle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                    }
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Send to $friendName",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFriendPickerDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showMentionDialog) {
        var mentionQuery by remember { mutableStateOf("") }
        var remoteUsers by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        var isSearching by remember { mutableStateOf(false) }

        LaunchedEffect(mentionQuery, onSearchUsers) {
            val q = mentionQuery.trim()
            if (q.isEmpty() || onSearchUsers == null) {
                remoteUsers = emptyList()
                isSearching = false
                return@LaunchedEffect
            }
            delay(250L)
            isSearching = true
            val found = runCatching { onSearchUsers(q) }.getOrDefault(emptyList())
            found.forEach { (uid, lbl) ->
                if (uid.isNotBlank() && lbl.isNotBlank()) mentionLabelsByUid[uid] = lbl
            }
            remoteUsers = found
            isSearching = false
        }

        val combined = remember(availableFriends, remoteUsers, mentionQuery) {
            val q = mentionQuery.trim().lowercase()
            val local = if (q.isEmpty()) availableFriends else availableFriends.filter {
                it.second.lowercase().contains(q) || it.first.lowercase().contains(q)
            }
            (local + remoteUsers).distinctBy { it.first }
        }

        AlertDialog(
            onDismissRequest = { showMentionDialog = false },
            title = { Text("@ Mention Friends", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = mentionQuery,
                        onValueChange = { mentionQuery = it },
                        placeholder = { Text("Search name or @username...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (isSearching) CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.heightIn(max = 260.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(combined, key = { it.first }) { (uid, label) ->
                            val isChecked = uid in selectedMentionUids
                            Surface(
                                onClick = {
                                    mentionLabelsByUid[uid] = label
                                    selectedMentionUids = if (isChecked) selectedMentionUids - uid else selectedMentionUids + uid
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(checked = isChecked, onCheckedChange = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showMentionDialog = false }) {
                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Done")
                }
            }
        )
    }
}
