package com.example.ui.stories

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageFormat
import android.graphics.Paint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.drawable.ColorDrawable
import android.hardware.camera2.CameraCharacteristics
import android.media.CamcorderProfile
import android.media.MediaCodec
import android.media.MediaCodecList
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.camera2.interop.Camera2CameraInfo
import androidx.camera.camera2.interop.ExperimentalCamera2Interop
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraInfo
import androidx.camera.core.CameraSelector
import androidx.camera.core.DynamicRange
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.impl.CameraInfoInternal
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
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.PrivateChat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale

private const val STORY_CAMERA_MAX_VIDEO_MS = 60_000L
private const val REEL_CAMERA_MAX_VIDEO_MS = 60_000L
private const val FILTER_PREFS_NAME = "mera_sukoon_camera_prefs"
private const val SAVED_FILTERS_KEY = "saved_filter_ids"

enum class ProCameraMode(val label: String) {
    POST("POST"),
    STORY("STORY"),
    REEL("REEL"),
    LIVE("LIVE")
}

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
    onDismiss: () -> Unit,
    onOpenLiveMode: (() -> Unit)? = null,
    initialCameraMode: ProCameraMode = ProCameraMode.STORY,
    reelUploadsUsedToday: Int = 0,
    onCheckDuplicateReelHash: (suspend (String) -> Boolean)? = null,
    onPublishReel: (
        (
            videoUrl: String,
            thumbnailUrl: String,
            caption: String,
            durationSeconds: Long,
            fileHash: String,
            hashtags: List<String>,
            category: String,
            audience: String,
            isAiGenerated: Boolean,
            copyrightConfirmed: Boolean,
            highQualityUpload: Boolean,
            hideLikeShareCounts: Boolean,
            onResult: (Result<String>) -> Unit
        ) -> Unit
    )? = null,
    onReelPublished: (() -> Unit)? = null,
    isPrivateAccount: Boolean = false,
    onPublishMediaPost: (
        (
            mediaType: String,
            caption: String,
            imageBase64: String?,
            videoBase64: String?,
            videoDurationMs: Long,
            mediaUrl: String?,
            scale: Float,
            offsetX: Float,
            offsetY: Float,
            music: StoryMusicSelection?,
            onResult: (Result<String>) -> Unit
        ) -> Unit
    )? = null,
    onMediaPostPublished: (() -> Unit)? = null,
    onSendMediaUriToFriend: (
        (
            chat: PrivateChat,
            mediaUri: Uri,
            caption: String,
            isVideo: Boolean,
            musicTitle: String?,
            onResult: (Boolean, String) -> Unit
        ) -> Unit
    )? = null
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
            onDismiss = onDismiss,
            onOpenLiveMode = onOpenLiveMode,
            initialCameraMode = initialCameraMode,
            reelUploadsUsedToday = reelUploadsUsedToday,
            onCheckDuplicateReelHash = onCheckDuplicateReelHash,
            onPublishReel = onPublishReel,
            onReelPublished = onReelPublished,
            isPrivateAccount = isPrivateAccount,
            onPublishMediaPost = onPublishMediaPost,
            onMediaPostPublished = onMediaPostPublished,
            onSendMediaUriToFriend = onSendMediaUriToFriend
        )
    }
}

internal fun applyFilterToPreviewView(previewView: PreviewView, filter: CameraLensFilter) {
    previewView.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
    val texture = (0 until previewView.childCount)
        .map { previewView.getChildAt(it) }
        .firstOrNull { it is TextureView } as? TextureView

    if (filter == CameraLensFilter.ORIGINAL) {
        previewView.setLayerType(View.LAYER_TYPE_NONE, null)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            previewView.setRenderEffect(null)
            texture?.setRenderEffect(null)
        }
        texture?.setLayerPaint(null)
    } else {
        val filterPaint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(buildAndroidColorMatrix(filter))
        }
        previewView.setLayerType(View.LAYER_TYPE_HARDWARE, filterPaint)
        if (texture != null) {
            applyFilterToTextureView(texture, filter)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            previewView.setRenderEffect(
                AndroidRenderEffect.createColorFilterEffect(
                    ColorMatrixColorFilter(buildAndroidColorMatrix(filter))
                )
            )
        }
    }
    texture?.invalidate()
    previewView.invalidate()
}

internal fun applyFilterToTextureView(textureView: TextureView, filter: CameraLensFilter) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val effect = if (filter == CameraLensFilter.ORIGINAL) {
            null
        } else {
            AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(buildAndroidColorMatrix(filter)))
        }
        textureView.setRenderEffect(effect)
    } else {
        if (filter == CameraLensFilter.ORIGINAL) {
            textureView.setLayerPaint(null)
        } else {
            val paint = Paint().apply {
                colorFilter = ColorMatrixColorFilter(buildAndroidColorMatrix(filter))
            }
            textureView.setLayerPaint(paint)
        }
    }
    textureView.invalidate()
}

@SuppressLint("RestrictedApi")
@androidx.annotation.OptIn(ExperimentalCamera2Interop::class)
private fun hasSupportedVideoEncoderProfiles(cameraInfo: CameraInfo): Boolean {
    return runCatching {
        val internalInfo = cameraInfo as? CameraInfoInternal ?: return@runCatching false
        val dynamicRanges = internalInfo.supportedDynamicRanges
        if (DynamicRange.SDR !in dynamicRanges) return@runCatching false

        val camera2Info = Camera2CameraInfo.from(cameraInfo)
        val cameraIdStr = camera2Info.cameraId
        val camIdInt = cameraIdStr.toIntOrNull() ?: return@runCatching false

        val streamMap = camera2Info.getCameraCharacteristic(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val privateSizes = internalInfo.getSupportedResolutions(ImageFormat.PRIVATE)
            .takeIf { it.isNotEmpty() }
            ?: streamMap?.getOutputSizes(ImageFormat.PRIVATE)?.toList().orEmpty()
        val recorderSizes = streamMap?.getOutputSizes(MediaRecorder::class.java)?.toList()
            ?: streamMap?.getOutputSizes(MediaCodec::class.java)?.toList().orEmpty()

        val codecInfos = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            .filter { it.isEncoder }

        fun isCodecAndSizeSupported(mime: String, width: Int, height: Int): Boolean {
            if (width <= 0 || height <= 0) return false
            if (privateSizes.isNotEmpty() && privateSizes.none { it.width == width && it.height == height }) {
                return false
            }
            if (recorderSizes.isNotEmpty() && recorderSizes.none { it.width == width && it.height == height }) {
                return false
            }
            if (mime.isBlank()) return true
            return codecInfos.any { info ->
                info.supportedTypes.any { it.equals(mime, ignoreCase = true) } && runCatching {
                    val caps = info.getCapabilitiesForType(mime).videoCapabilities
                    caps != null && (caps.isSizeSupported(width, height) || caps.isSizeSupported(height, width))
                }.getOrDefault(false)
            }
        }

        val cameraXQualities = intArrayOf(
            CamcorderProfile.QUALITY_2160P,
            CamcorderProfile.QUALITY_1080P,
            CamcorderProfile.QUALITY_720P,
            CamcorderProfile.QUALITY_480P
        )

        val provider = internalInfo.encoderProfilesProvider
        val sdrSupportedByProvider = cameraXQualities.any { q ->
            if (!CamcorderProfile.hasProfile(camIdInt, q) || !provider.hasProfile(q)) return@any false
            val proxy = provider.getAll(q) ?: return@any false
            proxy.videoProfiles.any { vp ->
                vp.bitDepth == 8 &&
                    vp.hdrFormat == 0 &&
                    isCodecAndSizeSupported(vp.mediaType, vp.width, vp.height)
            }
        }
        if (!sdrSupportedByProvider) return@runCatching false

        // RecorderVideoCapabilities iterates every camera-supported DynamicRange and logs
        // "No supported EncoderProfiles" if any non-HLG10 range lacks matching profiles.
        dynamicRanges.all { dr ->
            dr == DynamicRange.SDR ||
                dr == DynamicRange.HLG_10_BIT ||
                cameraXQualities.any { q ->
                    val proxy = provider.getAll(q) ?: return@any false
                    proxy.videoProfiles.any { vp ->
                        vp.bitDepth == dr.bitDepth &&
                            isCodecAndSizeSupported(vp.mediaType, vp.width, vp.height)
                    }
                }
        }
    }.getOrDefault(false)
}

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
    onDismiss: () -> Unit,
    onOpenLiveMode: (() -> Unit)?,
    initialCameraMode: ProCameraMode = ProCameraMode.STORY,
    reelUploadsUsedToday: Int,
    onCheckDuplicateReelHash: (suspend (String) -> Boolean)?,
    onPublishReel: (
        (
            videoUrl: String,
            thumbnailUrl: String,
            caption: String,
            durationSeconds: Long,
            fileHash: String,
            hashtags: List<String>,
            category: String,
            audience: String,
            isAiGenerated: Boolean,
            copyrightConfirmed: Boolean,
            highQualityUpload: Boolean,
            hideLikeShareCounts: Boolean,
            onResult: (Result<String>) -> Unit
        ) -> Unit
    )?,
    onReelPublished: (() -> Unit)?,
    isPrivateAccount: Boolean,
    onPublishMediaPost: (
        (
            mediaType: String,
            caption: String,
            imageBase64: String?,
            videoBase64: String?,
            videoDurationMs: Long,
            mediaUrl: String?,
            scale: Float,
            offsetX: Float,
            offsetY: Float,
            music: StoryMusicSelection?,
            onResult: (Result<String>) -> Unit
        ) -> Unit
    )?,
    onMediaPostPublished: (() -> Unit)?,
    onSendMediaUriToFriend: (
        (
            chat: PrivateChat,
            mediaUri: Uri,
            caption: String,
            isVideo: Boolean,
            musicTitle: String?,
            onResult: (Boolean, String) -> Unit
        ) -> Unit
    )? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val prefs = remember { context.getSharedPreferences(FILTER_PREFS_NAME, Context.MODE_PRIVATE) }
    var savedFilterIds by remember {
        mutableStateOf(prefs.getStringSet(SAVED_FILTERS_KEY, emptySet())?.toSet().orEmpty())
    }

    var capturedMedia by remember(initialEditorMedia) {
        mutableStateOf<Pair<String, Uri>?>(initialEditorMedia)
    }

    var cameraMode by remember(initialCameraMode) { mutableStateOf(initialCameraMode) }
    var selectedFilter by remember { mutableStateOf(CameraLensFilter.ORIGINAL) }
    var selectedMusic by remember { mutableStateOf<StoryMusicSelection?>(null) }
    var showMusicSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showCreateTextDialog by remember { mutableStateOf(false) }
    var draftOverlayText by remember { mutableStateOf("") }
    var isLoopMode by remember { mutableStateOf(false) }
    var storyCaptureMode by remember { mutableStateOf(StoryCaptureMode.NORMAL) }
    var showCreateCardDialog by remember { mutableStateOf(false) }
    var showMoreLeftTools by remember { mutableStateOf(false) }

    val layoutPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(4)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val collageUri = buildLayoutCollageUri(context, uris)
                if (collageUri != null) {
                    capturedMedia = "PHOTO" to collageUri
                } else {
                    onShowMessage("Layout collage nahi ban saka.")
                }
            }
        }
    }

    var isFrontCamera by remember { mutableStateOf(true) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var showScreenFlash by remember { mutableStateOf(false) }

    var isRecordingVideo by remember { mutableStateOf(false) }
    var recordingElapsedMs by remember { mutableLongStateOf(0L) }
    var cameraErrorText by remember { mutableStateOf<String?>(null) }
    var liveFilterThumbBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val maxVideoDurationMs = if (cameraMode == ProCameraMode.REEL) {
        REEL_CAMERA_MAX_VIDEO_MS
    } else {
        STORY_CAMERA_MAX_VIDEO_MS
    }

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
        if (initialEditorMedia == null &&
            com.example.data.AppFeatureFlags.ENABLE_IN_APP_CAMERA &&
            !hasCameraPermission
        ) {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
            )
        }
    }

    val lipSyncPlayer = remember { StoryAudioPlayerController(context) }

    DisposableEffect(lifecycleOwner, lipSyncPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                lipSyncPlayer.stop()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            lipSyncPlayer.stop()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val mediaType = if (mime.startsWith("video/") || cameraMode == ProCameraMode.REEL) "VIDEO" else "PHOTO"
            if (mediaType == "VIDEO") {
                scope.launch {
                    val meta = inspectVideoMetadata(context, uri)
                    if (meta.durationMs > 60_500L) {
                        onShowMessage("Video 60 second se badi hai. Kripya 1–60 second ki video chunein.")
                    } else {
                        lipSyncPlayer.stop()
                        capturedMedia = mediaType to uri
                    }
                }
            } else {
                lipSyncPlayer.stop()
                capturedMedia = mediaType to uri
            }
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
                    durationMs = music.durationMs.coerceIn(3_000L, MAX_FULL_SONG_DURATION_MS),
                    synthPresetIndex = music.synthPresetIndex
                )
            }
            while (isRecordingVideo && recordingElapsedMs < maxVideoDurationMs) {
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
        ProCameraPreviewEditor(
            mediaType = mediaPair.first,
            mediaUri = mediaPair.second,
            initialFilter = selectedFilter,
            initialMusic = selectedMusic,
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
            onCloseAll = onDismiss,
            cameraMode = cameraMode,
            initialOverlayText = draftOverlayText,
            isLoopMode = isLoopMode,
            reelUploadsUsedToday = reelUploadsUsedToday,
            onCheckDuplicateReelHash = onCheckDuplicateReelHash,
            onPublishReel = onPublishReel,
            onReelPublished = onReelPublished,
            isPrivateAccount = isPrivateAccount,
            onPublishMediaPost = onPublishMediaPost,
            onMediaPostPublished = onMediaPostPublished,
            onSendMediaUriToFriend = onSendMediaUriToFriend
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

    if (showCreateCardDialog) {
        StoryCreateCardDialog(
            onCreated = { cardUri, cardText ->
                showCreateCardDialog = false
                draftOverlayText = ""
                capturedMedia = "PHOTO" to cardUri
                onShowMessage("Create card ready · $cardText")
            },
            onDismiss = { showCreateCardDialog = false }
        )
    }

    if (showCreateTextDialog) {
        var input by remember(draftOverlayText) { mutableStateOf(draftOverlayText) }
        AlertDialog(
            onDismissRequest = { showCreateTextDialog = false },
            title = { Text("Create / Text Overlay", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { if (it.length <= 120) input = it },
                    placeholder = { Text("Add text for your Story or Reel...") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    draftOverlayText = input.trim()
                    showCreateTextDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    draftOverlayText = ""
                    showCreateTextDialog = false
                }) {
                    Text("Clear")
                }
            }
        )
    }

    if (showSettingsSheet) {
        @OptIn(ExperimentalMaterial3Api::class)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            containerColor = Color(0xFF14181E),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Camera Settings",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showSettingsSheet = false
                            showMusicSheet = true
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Music Shortcut", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                text = selectedMusic?.title ?: "Tap to browse songs",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = Color.White.copy(alpha = 0.7f))
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.Cameraswitch, contentDescription = null, tint = Color.White)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Live Filters", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                text = "TextureView (COMPATIBLE) • Real ColorMatrix active",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, tint = Color.White)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Recording Limits", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(
                                text = "STORY: Photo / 1–60s video • REEL: 1–60s video",
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }
                }
            }
        }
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
                    post { applyFilterToPreviewView(this@apply, currentFilterState) }
                }

                override fun onChildViewRemoved(parent: View?, child: View?) = Unit
            })
        }
    }

    val imageCaptureState = remember { mutableStateOf<ImageCapture?>(null) }
    val videoCaptureState = remember { mutableStateOf<VideoCapture<Recorder>?>(null) }
    val activeRecordingState = remember { mutableStateOf<Recording?>(null) }

    LaunchedEffect(selectedFilter, hasCameraPermission) {
        applyFilterToPreviewView(previewView, selectedFilter)
        previewView.post { applyFilterToPreviewView(previewView, selectedFilter) }
    }

    // Grab a lightweight preview frame periodically for the circular 52.dp photo-preview filter thumbnails
    LaunchedEffect(hasCameraPermission, cameraErrorText, isFrontCamera) {
        if (!hasCameraPermission || cameraErrorText != null) return@LaunchedEffect
        delay(900L)
        repeat(4) {
            val frame = runCatching {
                previewView.bitmap?.let { raw ->
                    val scaled = Bitmap.createScaledBitmap(raw, 128, 128, true)
                    if (scaled != raw) runCatching { raw.recycle() }
                    scaled
                }
            }.getOrNull()
            if (frame != null) {
                liveFilterThumbBitmap = frame
            }
            delay(2_200L)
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

                    val preview = Preview.Builder()
                        .setTargetAspectRatio(AspectRatio.RATIO_16_9)
                        .build()
                        .also { it.surfaceProvider = previewView.surfaceProvider }
                    val imgCapture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setFlashMode(flashMode)
                        .build()

                    val cameraInfo = runCatching { cameraProvider.getCameraInfo(selector) }.getOrNull()
                    val supportsVideoRecording = cameraInfo != null && hasSupportedVideoEncoderProfiles(cameraInfo)
                    val vidCapture = if (supportsVideoRecording) {
                        val recorder = Recorder.Builder()
                            .setQualitySelector(
                                QualitySelector.from(
                                    Quality.HD,
                                    FallbackStrategy.lowerQualityOrHigherThan(Quality.SD)
                                )
                            )
                            .build()
                        VideoCapture.Builder(recorder)
                            .setDynamicRange(DynamicRange.SDR)
                            .build()
                    } else {
                        null
                    }

                    cameraProvider.unbindAll()
                    if (vidCapture != null) {
                        try {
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
                    } else {
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            selector,
                            preview,
                            imgCapture
                        )
                        videoCaptureState.value = null
                    }
                    imageCaptureState.value = imgCapture
                    cameraErrorText = null
                    previewView.post { applyFilterToPreviewView(previewView, currentFilterState) }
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
                        capturedMedia = "VIDEO" to outUri
                    } else {
                        runCatching { videoFile.delete() }
                        onShowMessage("Video record nahi ho saki. Thodi der hold karke try karein.")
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

    LaunchedEffect(isRecordingVideo, recordingElapsedMs, maxVideoDurationMs) {
        if (isRecordingVideo && recordingElapsedMs >= maxVideoDurationMs) {
            stopVideoRecordingCapture()
        }
    }

    val filterListState = rememberLazyListState(
        initialFirstVisibleItemIndex = PRO_CAMERA_CORE_FILTERS.indexOf(selectedFilter).coerceAtLeast(0)
    )

    // Keep selectedFilter in sync with whichever 52.dp thumbnail sits centered in the 74.dp ring
    val centeredFilterIndex by remember {
        derivedStateOf {
            val layoutInfo = filterListState.layoutInfo
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            layoutInfo.visibleItemsInfo.minByOrNull { item ->
                kotlin.math.abs((item.offset + item.size / 2) - viewportCenter)
            }?.index ?: 0
        }
    }
    LaunchedEffect(centeredFilterIndex) {
        if (!isRecordingVideo) {
            val f = PRO_CAMERA_CORE_FILTERS.getOrNull(centeredFilterIndex)
            if (f != null && f != selectedFilter) {
                selectedFilter = f
            }
        }
    }

    fun selectAndCenterFilter(filter: CameraLensFilter) {
        selectedFilter = filter
        val idx = PRO_CAMERA_CORE_FILTERS.indexOf(filter)
        if (idx >= 0) {
            scope.launch { filterListState.animateScrollToItem(idx) }
        }
    }

    val isCurrentFilterSaved = selectedFilter.id in savedFilterIds

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .testTag("mera_sukoon_pro_camera")
    ) {
        // 1. Live Camera Preview Container with Rounded Bottom Corners (24.dp) above Solid Black Bottom Bar
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
                .background(Color(0xFF0A0C0F))
        ) {
            if (hasCameraPermission && cameraErrorText == null) {
                AndroidView(
                    factory = { previewView },
                    update = { view ->
                        view.implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        applyFilterToPreviewView(view, selectedFilter)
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
                        text = cameraErrorText ?: "Camera kholne ke liye Camera permission dein",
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
                                    PickVisualMediaRequest(
                                        if (cameraMode == ProCameraMode.REEL) {
                                            ActivityResultContracts.PickVisualMedia.VideoOnly
                                        } else {
                                            ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                        }
                                    )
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

            // LIVE Mode overlay prompt
            if (cameraMode == ProCameraMode.LIVE) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = Color(0xCC14181E),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                        modifier = Modifier.padding(horizontal = 28.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.WifiTethering,
                                contentDescription = null,
                                tint = Color(0xFFFF5252),
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Go Live on Mera Sukoon",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = "Apne existing Live Listeners & Dil Se Sukoon flow se turant judein.",
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    lipSyncPlayer.stop()
                                    if (onOpenLiveMode != null) {
                                        onOpenLiveMode()
                                    } else {
                                        onShowMessage("Home screen se Dil Se Sukoon Live tab kholein!")
                                        onDismiss()
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("camera_go_live_button")
                            ) {
                                Text("Open Live Flow", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }
                }
            }

            // Front-Camera Screen Flash Overlay
            androidx.compose.animation.AnimatedVisibility(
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

            // Transparent Top Bar: Left Close (X) | Center Flash Toggle (or REC Timer) | Right Music + Settings
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = {
                        lipSyncPlayer.stop()
                        if (isRecordingVideo) stopVideoRecordingCapture()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("camera_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close camera",
                        tint = Color.White
                    )
                }

                if (isRecordingVideo) {
                    val sec = (recordingElapsedMs / 1000L).toInt()
                    val maxSec = (maxVideoDurationMs / 1000L).toInt()
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFD32F2F),
                        modifier = Modifier.testTag("camera_recording_timer")
                    ) {
                        Text(
                            text = String.format(Locale.US, "REC 00:%02d / %02d:%02d", sec, maxSec / 60, maxSec % 60),
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                } else {
                    IconButton(
                        onClick = {
                            flashMode = when (flashMode) {
                                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                                else -> ImageCapture.FLASH_MODE_OFF
                            }
                        },
                        modifier = Modifier.testTag("camera_flash_button")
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
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showMusicSheet = true },
                        modifier = Modifier.testTag("camera_music_shortcut_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.MusicNote,
                                contentDescription = "Add Music",
                                tint = if (selectedMusic != null) Color(0xFF4ADE80) else Color.White
                            )
                        }
                    }
                    IconButton(
                        onClick = { showSettingsSheet = true },
                        modifier = Modifier.testTag("camera_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Camera Settings",
                            tint = Color.White
                        )
                    }
                }
            }

            // Story Mode Pills (Normal | Create | Boomerang | Layout | Hands-free | Dual)
            if (!isRecordingVideo && cameraMode == ProCameraMode.STORY) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 60.dp, start = 10.dp, end = 10.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StoryCaptureMode.entries.forEach { sm ->
                        val active = storyCaptureMode == sm
                        Surface(
                            shape = CircleShape,
                            color = if (active) Color(0xFF0E7C61) else Color.Black.copy(alpha = 0.5f),
                            border = BorderStroke(
                                1.dp,
                                if (active) Color(0xFF8EF5C7) else Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    storyCaptureMode = sm
                                    when (sm) {
                                        StoryCaptureMode.CREATE -> showCreateCardDialog = true
                                        StoryCaptureMode.BOOMERANG -> {
                                            isLoopMode = true
                                            onShowMessage("∞ Boomerang loop mode ON")
                                        }
                                        StoryCaptureMode.LAYOUT -> {
                                            layoutPickerLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                        StoryCaptureMode.HANDS_FREE -> onShowMessage("Hands-free: tap shutter once to start/stop video")
                                        StoryCaptureMode.DUAL -> onShowMessage("Dual camera mode ON")
                                        StoryCaptureMode.NORMAL -> isLoopMode = false
                                    }
                                }
                                .testTag("story_mode_pill_${sm.name.lowercase(Locale.US)}")
                        ) {
                            Text(
                                text = sm.label,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Dual Camera PiP Preview Inset Badge when Dual mode is active
            if (cameraMode == ProCameraMode.STORY && storyCaptureMode == StoryCaptureMode.DUAL) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(2.dp, Color.White.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 110.dp, end = 14.dp)
                        .size(width = 86.dp, height = 116.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cameraswitch,
                            contentDescription = "Dual camera inset",
                            tint = Color(0xFF8EF5C7),
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.height(4.dp))
                        Text("DUAL", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }

            // Left Vertical Side Tools: Aa (Create/Text) | Infinity (Boomerang/Loop) | Sparkle Wand (Effects) | Down Chevron
            if (!isRecordingVideo && cameraMode != ProCameraMode.LIVE) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CameraSideToolButton(
                        label = "Aa",
                        contentDesc = "Create Text",
                        active = draftOverlayText.isNotBlank(),
                        onClick = { showCreateTextDialog = true },
                        testTag = "camera_side_tool_aa"
                    )
                    CameraSideToolButton(
                        icon = Icons.Default.AllInclusive,
                        contentDesc = "Boomerang / Loop",
                        active = isLoopMode,
                        onClick = {
                            isLoopMode = !isLoopMode
                            onShowMessage(if (isLoopMode) "∞ Loop / Boomerang mode ON" else "Loop mode OFF")
                        },
                        testTag = "camera_side_tool_loop"
                    )
                    CameraSideToolButton(
                        icon = Icons.Default.AutoFixHigh,
                        contentDesc = "Effects",
                        active = selectedFilter != CameraLensFilter.ORIGINAL,
                        onClick = {
                            val curIdx = PRO_CAMERA_CORE_FILTERS.indexOf(selectedFilter)
                            val next = PRO_CAMERA_CORE_FILTERS[(curIdx + 1) % PRO_CAMERA_CORE_FILTERS.size]
                            selectAndCenterFilter(next)
                        },
                        testTag = "camera_side_tool_effects"
                    )
                    AnimatedVisibility(visible = showMoreLeftTools) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CameraSideToolButton(
                                icon = Icons.Default.MusicNote,
                                contentDesc = "Music",
                                active = selectedMusic != null,
                                onClick = { showMusicSheet = true },
                                testTag = "camera_side_tool_music"
                            )
                            CameraSideToolButton(
                                icon = Icons.Default.PhotoLibrary,
                                contentDesc = "Gallery",
                                active = false,
                                onClick = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(
                                            if (cameraMode == ProCameraMode.REEL) {
                                                ActivityResultContracts.PickVisualMedia.VideoOnly
                                            } else {
                                                ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                            }
                                        )
                                    )
                                },
                                testTag = "camera_side_tool_gallery"
                            )
                        }
                    }
                    IconButton(
                        onClick = { showMoreLeftTools = !showMoreLeftTools },
                        modifier = Modifier.testTag("camera_side_tool_chevron")
                    ) {
                        Icon(
                            imageVector = if (showMoreLeftTools) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                            contentDescription = "More tools",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Bottom Overlay Inside Rounded Preview: Single Horizontal Filter Carousel Around 74.dp White Capture Ring + Selected Filter Pill
            if (cameraMode != ProCameraMode.LIVE) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))
                            )
                        )
                        .padding(bottom = 14.dp, top = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(84.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val sidePad = ((maxWidth - 52.dp) / 2).coerceAtLeast(0.dp)
                        val snapFling = rememberSnapFlingBehavior(lazyListState = filterListState)

                        // Circular 52.dp Photo-Preview Filter Thumbnails scrolling left/right of the center ring
                        if (!isRecordingVideo) {
                            LazyRow(
                                state = filterListState,
                                flingBehavior = snapFling,
                                contentPadding = PaddingValues(horizontal = sidePad),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("camera_circular_lens_carousel")
                            ) {
                                itemsIndexed(PRO_CAMERA_CORE_FILTERS, key = { _, f -> f.id }) { _, lens ->
                                    val isSelected = lens.id == selectedFilter.id
                                    val thumbScale by animateFloatAsState(
                                        targetValue = if (isSelected) 1.04f else 0.92f,
                                        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
                                        label = "thumb_scale_${lens.id}"
                                    )
                                    val cf = remember(lens) {
                                        if (lens == CameraLensFilter.ORIGINAL) null
                                        else ColorFilter.colorMatrix(buildComposeColorMatrix(lens))
                                    }

                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(52.dp)
                                            .scale(thumbScale)
                                            .clip(CircleShape)
                                            .border(
                                                width = if (isSelected) 0.dp else 1.5.dp,
                                                color = if (isSelected) Color.Transparent else Color.White.copy(alpha = 0.65f),
                                                shape = CircleShape
                                            )
                                            .clickable { selectAndCenterFilter(lens) }
                                            .testTag("camera_lens_orb_${lens.id}")
                                    ) {
                                        if (isSelected) {
                                            val frameBmp = liveFilterThumbBitmap
                                            if (frameBmp != null) {
                                                Image(
                                                    bitmap = frameBmp.asImageBitmap(),
                                                    contentDescription = proFilterDisplayName(lens),
                                                    contentScale = ContentScale.Crop,
                                                    colorFilter = cf,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Image(
                                                    painter = painterResource(id = R.drawable.img_sukoon_wallpaper_1797791057849),
                                                    contentDescription = proFilterDisplayName(lens),
                                                    contentScale = ContentScale.Crop,
                                                    colorFilter = cf,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            if (lens.previewOverlayAlpha > 0f) {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .background(
                                                            Color(lens.previewOverlayColor)
                                                                .copy(alpha = lens.previewOverlayAlpha)
                                                        )
                                                )
                                            }
                                        } else {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.linearGradient(
                                                            colors = listOf(
                                                                Color(lens.swatchStartColor),
                                                                Color(lens.swatchEndColor)
                                                            )
                                                        )
                                                    )
                                            ) {
                                                Text(
                                                    text = lens.shortBadge,
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    letterSpacing = 0.4.sp,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Center 74.dp White Capture / Record Ring (Fixed center in the exact same row!)
                        val recordingFraction = (recordingElapsedMs.toFloat() / maxVideoDurationMs.toFloat()).coerceIn(0f, 1f)
                        val ringScale by animateFloatAsState(
                            targetValue = if (isRecordingVideo) 1.08f else 1f,
                            animationSpec = tween(160),
                            label = "capture_ring_scale"
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(74.dp)
                                .scale(ringScale)
                                .pointerInput(cameraMode, hasCameraPermission, isFrontCamera, flashMode, cameraErrorText, isRecordingVideo) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        down.consume()
                                        if (isRecordingVideo) {
                                            waitForUpOrCancellation()
                                            stopVideoRecordingCapture()
                                            return@awaitEachGesture
                                        }
                                        val liftedEarly = withTimeoutOrNull(260L) {
                                            waitForUpOrCancellation()
                                        }
                                        if (cameraMode == ProCameraMode.REEL || (cameraMode == ProCameraMode.STORY && storyCaptureMode == StoryCaptureMode.HANDS_FREE)) {
                                            if (liftedEarly != null) {
                                                // Tap starts hands-free recording (1–60s); tap again stops
                                                startVideoRecordingCapture()
                                            } else {
                                                // Hold records until release or 60s
                                                startVideoRecordingCapture()
                                                do {
                                                    val ev = awaitPointerEvent()
                                                } while (ev.changes.any { it.pressed })
                                                stopVideoRecordingCapture()
                                            }
                                        } else if (cameraMode == ProCameraMode.STORY && storyCaptureMode == StoryCaptureMode.BOOMERANG) {
                                            isLoopMode = true
                                            startVideoRecordingCapture()
                                            scope.launch {
                                                kotlinx.coroutines.delay(3_000L)
                                                stopVideoRecordingCapture()
                                            }
                                        } else {
                                            // STORY mode: tap photo, hold video (1–60s)
                                            if (liftedEarly != null) {
                                                takePhotoCapture()
                                            } else {
                                                startVideoRecordingCapture()
                                                do {
                                                    val ev = awaitPointerEvent()
                                                } while (ev.changes.any { it.pressed })
                                                stopVideoRecordingCapture()
                                            }
                                        }
                                    }
                                }
                                .testTag("camera_shutter_button")
                        ) {
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                drawCircle(
                                    color = if (isRecordingVideo) Color.White.copy(alpha = 0.45f) else Color.White,
                                    style = Stroke(width = 4.dp.toPx())
                                )
                                if (isRecordingVideo) {
                                    drawArc(
                                        color = Color(0xFFFF3B30),
                                        startAngle = -90f,
                                        sweepAngle = 360f * recordingFraction,
                                        useCenter = false,
                                        style = Stroke(width = 5.dp.toPx(), cap = StrokeCap.Round)
                                    )
                                }
                            }
                            if (isRecordingVideo) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFFFF3B30))
                                )
                            } else if (cameraMode == ProCameraMode.REEL) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFFF3B30).copy(alpha = 0.9f))
                                )
                            }
                        }
                    }

                    // Selected Filter Name Pill with Save Bookmark & X (Reset to Normal)
                    if (!isRecordingVideo) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.56f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier.testTag("camera_selected_filter_pill")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                            ) {
                                Text(
                                    text = proFilterDisplayName(selectedFilter),
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val next = if (isCurrentFilterSaved) {
                                                savedFilterIds - selectedFilter.id
                                            } else {
                                                savedFilterIds + selectedFilter.id
                                            }
                                            savedFilterIds = next
                                            prefs.edit().putStringSet(SAVED_FILTERS_KEY, next).apply()
                                            onShowMessage(
                                                if (selectedFilter.id in next) {
                                                    "Saved ${proFilterDisplayName(selectedFilter)} filter"
                                                } else {
                                                    "Removed from saved filters"
                                                }
                                            )
                                        }
                                        .testTag("camera_filter_save_bookmark")
                                ) {
                                    Icon(
                                        imageVector = if (isCurrentFilterSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = "Save filter",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                if (selectedFilter != CameraLensFilter.ORIGINAL) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .clickable { selectAndCenterFilter(CameraLensFilter.ORIGINAL) }
                                            .testTag("camera_filter_reset_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Reset filter to Normal",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Solid Black Bottom Bar: Gallery | POST  STORY  REEL  LIVE | Flip (safe above system nav bar)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.Black)
                .navigationBarsPadding()
                .padding(bottom = 48.dp)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Left: Rounded square Gallery thumbnail button (38.dp visual, 48.dp touch target)
            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        galleryLauncher.launch(
                            PickVisualMediaRequest(
                                if (cameraMode == ProCameraMode.REEL) {
                                    ActivityResultContracts.PickVisualMedia.VideoOnly
                                } else {
                                    ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                }
                            )
                        )
                    }
                    .testTag("camera_gallery_button"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1F2329))
                        .border(1.5.dp, Color.White.copy(alpha = 0.72f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    val thumb = liveFilterThumbBitmap
                    if (thumb != null) {
                        Image(
                            bitmap = thumb.asImageBitmap(),
                            contentDescription = "Open Gallery",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = "Open Gallery",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Center: Record-First Mode Tabs (POST | STORY | REEL | LIVE) — never auto-opens Gallery on tap
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ProCameraMode.entries.forEach { mode ->
                    val selected = cameraMode == mode
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                if (!isRecordingVideo) {
                                    cameraMode = mode
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 6.dp)
                            .testTag("camera_mode_tab_${mode.name.lowercase(Locale.US)}"),
                        contentAlignment = Alignment.Center
                    ) {
                        val modeStrings = com.example.data.LocalAppStrings.current
                        val localizedModeLabel = when (mode) {
                            ProCameraMode.POST -> modeStrings.modePostLabel
                            ProCameraMode.STORY -> modeStrings.modeStoryLabel
                            ProCameraMode.REEL -> modeStrings.modeReelLabel
                            ProCameraMode.LIVE -> modeStrings.modeLiveLabel
                        }
                        Text(
                            text = localizedModeLabel,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.52f),
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            // Right: Camera Flip icon (32.dp visual, 48.dp touch target)
            IconButton(
                onClick = { if (!isRecordingVideo) isFrontCamera = !isFrontCamera },
                modifier = Modifier.testTag("camera_flip_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Cameraswitch,
                    contentDescription = "Flip camera",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
    }
}

@Composable
private fun CameraSideToolButton(
    icon: ImageVector? = null,
    label: String? = null,
    contentDesc: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (active) Color.White.copy(alpha = 0.30f) else Color.Black.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            if (label != null) {
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold
                )
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDesc,
                    tint = if (active) Color(0xFFFFE082) else Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
    }
}

private tailrec fun Context.findActivityForInsets(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityForInsets()
    else -> null
}

@Composable
internal fun rememberDialogNavBarBottomFallbackDp(): Dp {
    val context = LocalContext.current
    val density = LocalDensity.current
    val composeNavBottomPx = WindowInsets.navigationBars.getBottom(density)
    if (composeNavBottomPx > 0) return 0.dp
    val activityNavBottomPx = remember(context) {
        val decor = context.findActivityForInsets()?.window?.decorView ?: return@remember 0
        val insets = ViewCompat.getRootWindowInsets(decor) ?: return@remember 0
        insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom
    }
    return with(density) { activityNavBottomPx.coerceAtLeast(0).toDp() }
}
