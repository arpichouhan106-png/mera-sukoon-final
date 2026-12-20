package com.example.ui.stories

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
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
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FilterVintage
import androidx.compose.material.icons.filled.FlashAuto
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.PrivateChat
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.components.AvatarBadge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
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
    val effect = if (filter == CameraLensFilter.ORIGINAL) {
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

private fun applyRenderEffectToTextureView(textureView: TextureView, filter: CameraLensFilter) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    val effect = if (filter == CameraLensFilter.ORIGINAL) {
        null
    } else {
        AndroidRenderEffect.createColorFilterEffect(ColorMatrixColorFilter(buildAndroidColorMatrix(filter)))
    }
    textureView.setRenderEffect(effect)
}

@Composable
private fun CircularLensOrbRow(
    selectedCategory: CameraFilterCategory,
    selectedFilter: CameraLensFilter,
    onSelectFilter: (CameraLensFilter) -> Unit,
    orbSize: Dp = 54.dp,
    modifier: Modifier = Modifier
) {
    val lenses = remember(selectedCategory) { CameraLensFilter.forCategory(selectedCategory) }
    val listState = rememberLazyListState()

    LaunchedEffect(selectedCategory) {
        val activeIdx = lenses.indexOf(selectedFilter)
        if (activeIdx >= 0) {
            listState.animateScrollToItem((activeIdx - 1).coerceAtLeast(0))
        } else {
            listState.scrollToItem(0)
        }
    }

    LaunchedEffect(selectedFilter) {
        val idx = lenses.indexOf(selectedFilter)
        if (idx >= 0) {
            listState.animateScrollToItem((idx - 1).coerceAtLeast(0))
        }
    }

    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .testTag("camera_circular_lens_carousel")
    ) {
        itemsIndexed(lenses, key = { _, lens -> lens.id }) { _, lens ->
            val isSelected = selectedFilter == lens
            val orbScale by animateFloatAsState(
                targetValue = if (isSelected) 1.12f else 0.94f,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                label = "lens_orb_scale_${lens.id}"
            )

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .width(66.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onSelectFilter(lens) }
                    .padding(vertical = 2.dp)
                    .testTag("camera_lens_orb_${lens.id}")
            ) {
                Box(
                    modifier = Modifier
                        .size(orbSize)
                        .scale(orbScale)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                colors = listOf(
                                    Color(lens.swatchStartColor),
                                    Color(lens.swatchEndColor)
                                )
                            )
                        )
                        .border(
                            width = if (isSelected) 2.8.dp else 1.2.dp,
                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.45f),
                            shape = CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when (lens) {
                        CameraLensFilter.FOUR_GRID_COLLAGE -> {
                            Canvas(modifier = Modifier.size(orbSize * 0.46f)) {
                                drawLine(
                                    color = Color.White,
                                    start = androidx.compose.ui.geometry.Offset(size.width / 2f, 0f),
                                    end = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height),
                                    strokeWidth = 2.dp.toPx()
                                )
                                drawLine(
                                    color = Color.White,
                                    start = androidx.compose.ui.geometry.Offset(0f, size.height / 2f),
                                    end = androidx.compose.ui.geometry.Offset(size.width, size.height / 2f),
                                    strokeWidth = 2.dp.toPx()
                                )
                                drawRect(
                                    color = Color.White,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                        CameraLensFilter.SUNDAY_LIVE_TIME -> {
                            Icon(
                                imageVector = Icons.Default.Schedule,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        else -> {
                            Text(
                                text = lens.shortBadge,
                                color = if (lens == CameraLensFilter.DAZZLING ||
                                    lens == CameraLensFilter.KOREAN_GLASS_SKIN ||
                                    lens == CameraLensFilter.SOFT_BLUSH ||
                                    lens == CameraLensFilter.PEACH_CREAM ||
                                    lens == CameraLensFilter.GLOSSIER ||
                                    lens == CameraLensFilter.SPARKLE_BOKEH ||
                                    lens == CameraLensFilter.NATURAL_GLOW
                                ) {
                                    Color(0xFF1E293B)
                                } else {
                                    Color.White
                                },
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.5.sp
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = lens.label,
                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.78f),
                    fontSize = 10.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun LensCategoryTabsBar(
    selectedCategory: CameraFilterCategory,
    onSelectCategory: (CameraFilterCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.54f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = modifier
            .padding(horizontal = 14.dp)
            .testTag("camera_category_tabs_bar")
    ) {
        Row(
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 4.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CameraFilterCategory.entries.forEach { cat ->
                val active = selectedCategory == cat
                Surface(
                    shape = CircleShape,
                    color = if (active) Color.White else Color.Transparent,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable { onSelectCategory(cat) }
                        .testTag("camera_cat_tab_${cat.id}")
                ) {
                    Text(
                        text = cat.label,
                        color = if (active) Color(0xFF0A1412) else Color.White.copy(alpha = 0.85f),
                        fontSize = 12.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var capturedMedia by remember(initialEditorMedia) {
        mutableStateOf<Pair<String, Uri>?>(initialEditorMedia)
    }

    var selectedCategory by remember { mutableStateOf(CameraFilterCategory.FOR_YOU) }
    var selectedFilter by remember { mutableStateOf(CameraLensFilter.IPHONE_15_PRO_HDR) }
    var selectedMusic by remember { mutableStateOf<StoryMusicSelection?>(null) }
    var showMusicSheet by remember { mutableStateOf(false) }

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

    // Immediately stop/release playback on minimize, pause, stop, back, or dialog close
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
            val mediaType = if (mime.startsWith("video/")) "VIDEO" else "PHOTO"
            lipSyncPlayer.stop()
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

                    cameraProvider.unbindAll()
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
        // 1. Live CameraX Viewfinder + Real-Time Filter Grading + Live Overlay
        if (hasCameraPermission && cameraErrorText == null) {
            Box(modifier = Modifier.fillMaxSize()) {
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

                LiveEffectOverlay(filter = selectedFilter)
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

        // 2. Top Controls: Close | Add Music Pill | Flash + Flip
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
                        text = String.format(Locale.US, "REC 00:%02d / 00:30", sec),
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
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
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
                            text = selectedMusic?.title ?: "Add Music",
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

        // 3. Bottom Snapchat-Style Circular Lens Carousel + Refined Shutter Ring + Category Filter Tabs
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
                .padding(top = 12.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Active Lens Title Pill
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.48f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
            ) {
                Text(
                    text = "${selectedFilter.fullTitle}  •  Tap Photo • Hold Video",
                    color = Color.White.copy(alpha = 0.92f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            // 20 Real-Time Circular Lenses Around the Shutter Ring
            CircularLensOrbRow(
                selectedCategory = selectedCategory,
                selectedFilter = selectedFilter,
                onSelectFilter = { lens -> selectedFilter = lens },
                orbSize = 50.dp
            )

            // Shutter Row: Gallery | Refined Central Shutter Ring | Direct Video Button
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
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Open Gallery",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "Gallery",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                val shutterScale by animateFloatAsState(
                    targetValue = if (isRecordingVideo) 1.16f else 1f,
                    animationSpec = tween(180),
                    label = "pro_shutter_scale"
                )
                val recordingFraction = (recordingElapsedMs.toFloat() / PRO_CAMERA_MAX_VIDEO_MS.toFloat()).coerceIn(0f, 1f)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .scale(shutterScale)
                        .pointerInput(hasCameraPermission, isFrontCamera, flashMode, cameraErrorText, isRecordingVideo) {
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
                            color = Color.White.copy(alpha = 0.40f),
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
                    Box(
                        modifier = Modifier
                            .size(if (isRecordingVideo) 34.dp else 52.dp)
                            .clip(if (isRecordingVideo) RoundedCornerShape(10.dp) else CircleShape)
                            .background(if (isRecordingVideo) Color(0xFFFF3B30) else Color.White)
                            .border(
                                1.5.dp,
                                Color.Black.copy(alpha = 0.15f),
                                if (isRecordingVideo) RoundedCornerShape(10.dp) else CircleShape
                            )
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            if (isRecordingVideo) {
                                stopVideoRecordingCapture()
                            } else {
                                startVideoRecordingCapture()
                            }
                        }
                        .padding(6.dp)
                        .testTag("camera_bottom_video_button")
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (isRecordingVideo) Color(0xFFFF3B30) else Color.White.copy(alpha = 0.16f),
                        border = BorderStroke(
                            1.5.dp,
                            if (isRecordingVideo) Color.White else Color.White.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier.size(46.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isRecordingVideo) Icons.Default.Stop else Icons.Default.Videocam,
                                contentDescription = if (isRecordingVideo) "Stop video recording" else "Record video",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = if (isRecordingVideo) "Stop" else "Video",
                        color = if (isRecordingVideo) Color(0xFFFF8A80) else Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Bottom Category Filter Tabs: For You | Beauty | Aesthetic | Frames
            LensCategoryTabsBar(
                selectedCategory = selectedCategory,
                onSelectCategory = { cat -> selectedCategory = cat }
            )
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

    var selectedCategory by remember { mutableStateOf(CameraFilterCategory.FOR_YOU) }
    var selectedFilter by remember { mutableStateOf(initialFilter) }
    var selectedMusic by remember { mutableStateOf(initialMusic) }
    var stickers by remember { mutableStateOf<List<CameraStickerOverlay>>(emptyList()) }
    var sukoonMoodIdx by remember { mutableIntStateOf(0) }

    var caption by remember { mutableStateOf("") }
    var showCaptionBar by remember { mutableStateOf(false) }
    var showInlineFilterCarousel by remember { mutableStateOf(false) }
    var visibility by remember { mutableStateOf("EVERYONE") }

    var selectedMentionUids by remember { mutableStateOf<List<String>>(emptyList()) }
    val mentionLabelsByUid = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(availableFriends) {
        availableFriends.forEach { (uid, label) ->
            if (uid.isNotBlank() && label.isNotBlank()) mentionLabelsByUid[uid] = label
        }
    }

    var showMusicSheet by remember { mutableStateOf(false) }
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

    var inlinePreviewToast by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(inlinePreviewToast) {
        if (inlinePreviewToast != null) {
            delay(2_600L)
            inlinePreviewToast = null
        }
    }

    // Stop/release audio and video immediately on minimize, pause, stop, back, or screen dispose
    DisposableEffect(lifecycleOwner, musicPlayer, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> {
                    musicPlayer.stop()
                    exoPlayer?.playWhenReady = false
                    exoPlayer?.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (mediaType == "VIDEO" && !isBusy) {
                        exoPlayer?.playWhenReady = true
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
        exoPlayer?.playWhenReady = false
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

    if (pendingQuotaAdAction != null) {
        RewardedVideoAdDialog(
            rewardTitle = "Posting your Story",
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

    fun togglePillSticker(id: String, text: String, x: Float, y: Float) {
        val exists = stickers.any { it.id == id }
        stickers = if (exists) {
            stickers.filterNot { it.id == id }
        } else {
            stickers + CameraStickerOverlay(
                id = id,
                text = text,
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
            res.onSuccess { msg ->
                inlinePreviewToast = msg
                onShowMessage(msg)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Gallery mein save nahi ho saka."
                inlinePreviewToast = msg
                onShowMessage(msg)
            }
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
                val msg = "Snap prepare nahi ho saka. Dobara try karein."
                inlinePreviewToast = msg
                onShowMessage(msg)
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
            ) { ok, errMsg ->
                isBusy = false
                if (ok) {
                    onCloseAll()
                } else {
                    inlinePreviewToast = errMsg.ifBlank { "Snap send nahi ho saka." }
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
                        if (selectedFilter == CameraLensFilter.ORIGINAL) null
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
                    val videoTextureView = remember {
                        TextureView(context).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        }
                    }
                    var latestVideoSize by remember { mutableStateOf<VideoSize?>(null) }

                    fun updateVideoCropTransform(tv: TextureView, vs: VideoSize?) {
                        val size = vs ?: return
                        if (size.width <= 0 || size.height <= 0 || tv.width <= 0 || tv.height <= 0) return
                        val viewW = tv.width.toFloat()
                        val viewH = tv.height.toFloat()
                        val videoAspect = (size.width.toFloat() * size.pixelWidthHeightRatio) / size.height.toFloat()
                        val viewAspect = viewW / viewH
                        val sx = if (videoAspect > viewAspect) videoAspect / viewAspect else 1f
                        val sy = if (videoAspect < viewAspect) viewAspect / videoAspect else 1f
                        val matrix = Matrix().apply {
                            setScale(sx, sy, viewW / 2f, viewH / 2f)
                        }
                        tv.setTransform(matrix)
                    }

                    DisposableEffect(player, videoTextureView) {
                        val listener = object : Player.Listener {
                            override fun onVideoSizeChanged(videoSize: VideoSize) {
                                latestVideoSize = videoSize
                                updateVideoCropTransform(videoTextureView, videoSize)
                            }
                        }
                        player.addListener(listener)
                        player.setVideoTextureView(videoTextureView)
                        onDispose {
                            player.removeListener(listener)
                            player.clearVideoTextureView(videoTextureView)
                        }
                    }

                    LaunchedEffect(selectedFilter, videoTextureView) {
                        applyRenderEffectToTextureView(videoTextureView, selectedFilter)
                    }

                    AndroidView(
                        factory = {
                            videoTextureView.apply {
                                addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                                    updateVideoCropTransform(this, latestVideoSize)
                                }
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

            LiveEffectOverlay(filter = selectedFilter)

            stickers.forEach { sticker ->
                val centerX = sticker.xNorm * canvasW
                val centerY = sticker.yNorm * canvasH
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (centerX - with(density) { 48.dp.toPx() }).roundToInt(),
                                (centerY - with(density) { 24.dp.toPx() }).roundToInt()
                            )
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
                    exoPlayer?.playWhenReady = false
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
                        text = selectedMusic?.title ?: "Add Music",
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
                    onClick = { showInlineFilterCarousel = !showInlineFilterCarousel },
                    modifier = Modifier
                        .background(
                            if (showInlineFilterCarousel) Color(0xFF008069).copy(alpha = 0.85f)
                            else Color.Black.copy(alpha = 0.45f),
                            CircleShape
                        )
                        .testTag("camera_preview_lenses_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FilterVintage,
                        contentDescription = "Toggle circular lens filters",
                        tint = Color.White
                    )
                }
                IconButton(
                    onClick = { showMentionDialog = !showMentionDialog },
                    modifier = Modifier
                        .background(
                            if (showMentionDialog || selectedMentionUids.isNotEmpty()) Color(0xFF008069).copy(alpha = 0.85f)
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

        // Inline Preview Feedback Pill (visible above black camera overlay)
        AnimatedVisibility(
            visible = inlinePreviewToast != null,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp, start = 20.dp, end = 20.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = Color(0xFF0E7C61),
                shadowElevation = 6.dp
            ) {
                Text(
                    text = inlinePreviewToast.orEmpty(),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        // Bottom Controls Dock — wrapped in .navigationBarsPadding().imePadding() + 24.dp bottom spacing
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
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Compact Floating @username Search Bar
            AnimatedVisibility(visible = showMentionDialog) {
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
                    delay(220L)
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

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xE6101820),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("compact_mention_search_bar")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedTextField(
                                value = mentionQuery,
                                onValueChange = { mentionQuery = it },
                                placeholder = {
                                    Text("@username search...", color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.AlternateEmail, contentDescription = null, tint = Color(0xFF80CBC4), modifier = Modifier.size(18.dp))
                                },
                                trailingIcon = {
                                    if (isSearching) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                    }
                                },
                                singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = Color.White,
                                    unfocusedTextColor = Color.White,
                                    focusedBorderColor = Color(0xFF26A69A),
                                    unfocusedBorderColor = Color.White.copy(alpha = 0.30f),
                                    focusedContainerColor = Color.Black.copy(alpha = 0.35f),
                                    unfocusedContainerColor = Color.Black.copy(alpha = 0.35f)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("compact_mention_input")
                            )
                            IconButton(
                                onClick = { showMentionDialog = false },
                                modifier = Modifier.testTag("compact_mention_close")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close mention search", tint = Color.White)
                            }
                        }
                        if (combined.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                items(combined.take(15), key = { it.first }) { (uid, label) ->
                                    val isChecked = uid in selectedMentionUids
                                    FilterChip(
                                        selected = isChecked,
                                        onClick = {
                                            mentionLabelsByUid[uid] = label
                                            selectedMentionUids = if (isChecked) selectedMentionUids - uid else selectedMentionUids + uid
                                        },
                                        leadingIcon = if (isChecked) {
                                            { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                        } else null,
                                        label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (showInlineFilterCarousel) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularLensOrbRow(
                        selectedCategory = selectedCategory,
                        selectedFilter = selectedFilter,
                        onSelectFilter = { lens -> selectedFilter = lens },
                        orbSize = 48.dp
                    )
                    LensCategoryTabsBar(
                        selectedCategory = selectedCategory,
                        onSelectCategory = { cat -> selectedCategory = cat }
                    )
                }
            }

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
                            text = currentFormattedClockSticker(),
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
                            text = SUKOON_MOOD_STICKERS[sukoonMoodIdx],
                            x = 0.5f,
                            y = 0.34f
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp)) },
                    label = { Text("Mood", fontSize = 11.sp) },
                    modifier = Modifier.testTag("camera_sticker_mood")
                )
                if (selectedMentionUids.isNotEmpty()) {
                    AssistChip(
                        onClick = { showMentionDialog = true },
                        label = { Text("@${selectedMentionUids.size} tagged", fontSize = 11.sp, color = Color(0xFF80CBC4)) }
                    )
                }
            }

            // 3 Instant Post-Capture Actions: Save | Friend | Story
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
                        if (targetFriendChat != null) {
                            sendToFriend(targetFriendChat)
                        } else {
                            showFriendPickerDialog = true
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
                    Text("Story", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
            title = { Text("Send to Friend", fontWeight = FontWeight.Bold) },
            text = {
                if (acceptedChats.isEmpty()) {
                    Text(
                        text = "Abhi koi connected friend nahi mila. Pehle kisi dost ko Follow Request bhejein ya accept karein, phir Snap seedha unki chat mein jayega!",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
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
                }
            },
            confirmButton = {
                TextButton(onClick = { showFriendPickerDialog = false }) {
                    Text(if (acceptedChats.isEmpty()) "OK" else "Cancel")
                }
            }
        )
    }
}
