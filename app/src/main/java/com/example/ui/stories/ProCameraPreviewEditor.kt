package com.example.ui.stories

import android.graphics.Bitmap
import android.graphics.Matrix
import android.net.Uri
import android.view.TextureView
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.AiChatHelper
import com.example.data.CloudinaryPostMediaUploader
import com.example.data.PrivateChat
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.components.AvatarBadge
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@kotlin.OptIn(ExperimentalMaterial3Api::class)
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
    onCloseAll: () -> Unit,
    cameraMode: ProCameraMode = ProCameraMode.STORY,
    initialOverlayText: String = "",
    isLoopMode: Boolean = false,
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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var selectedFilter by remember { mutableStateOf(initialFilter) }
    var selectedMusic by remember { mutableStateOf(initialMusic) }
    var stickers by remember {
        mutableStateOf(
            if (isLoopMode) {
                listOf(CameraStickerOverlay(id = "loop_badge", text = "∞ Loop", xNorm = 0.5f, yNorm = 0.22f))
            } else {
                emptyList()
            }
        )
    }
    var sukoonMoodIdx by remember { mutableIntStateOf(0) }

    var overlayText by remember { mutableStateOf(initialOverlayText) }
    var overlayXNorm by remember { mutableFloatStateOf(0.5f) }
    var overlayYNorm by remember { mutableFloatStateOf(0.46f) }

    var caption by remember { mutableStateOf("") }
    var muteOriginalAudio by remember { mutableStateOf(false) }
    var visibility by remember { mutableStateOf("EVERYONE") }

    var selectedMentionUids by remember { mutableStateOf<List<String>>(emptyList()) }
    val mentionLabelsByUid = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(availableFriends) {
        availableFriends.forEach { (uid, label) ->
            if (uid.isNotBlank() && label.isNotBlank()) mentionLabelsByUid[uid] = label
        }
    }

    var showMusicSheet by remember { mutableStateOf(false) }
    var showTextDialog by remember { mutableStateOf(false) }
    var showCaptionBar by remember { mutableStateOf(false) }
    var showStickersRow by remember { mutableStateOf(false) }
    var showEditVideoSheet by remember { mutableStateOf(false) }
    var showFriendPickerDialog by remember { mutableStateOf(false) }
    var showPublishReelSheet by remember { mutableStateOf(false) }
    var pendingQuotaAdAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    // Story A-to-Z editor state
    var drawStrokes by remember { mutableStateOf<List<StoryDrawStroke>>(emptyList()) }
    var isDrawingMode by remember { mutableStateOf(false) }
    var activeDrawTool by remember { mutableStateOf(StoryDrawTool.PEN) }
    var activeDrawColorArgb by remember { mutableLongStateOf(0xFFFFFFFFL) }
    var activeDrawWidth by remember { mutableFloatStateOf(10f) }
    var interactiveStickers by remember { mutableStateOf<List<StoryInteractiveSticker>>(emptyList()) }
    var showInteractiveStickerSheet by remember { mutableStateOf(false) }
    var storyPrivacy by remember {
        mutableStateOf(StoryPrivacyStore.load(context, ""))
    }
    var showStoryPrivacySheet by remember { mutableStateOf(false) }
    var overlayScale by remember { mutableFloatStateOf(1f) }
    var overlayRotation by remember { mutableFloatStateOf(0f) }
    var overlayBgBox by remember { mutableStateOf(false) }
    var overlayAlign by remember { mutableStateOf("CENTER") }

    var isBusy by remember { mutableStateOf(false) }
    var isPublishing by remember { mutableStateOf(false) }
    var publishError by remember { mutableStateOf<String?>(null) }
    var busyLabel by remember { mutableStateOf("") }

    var cropAspect by remember(mediaUri) { mutableStateOf(PreviewCropAspect.ORIGINAL) }
    var mediaScale by remember(mediaUri) { mutableFloatStateOf(1f) }
    var mediaOffset by remember(mediaUri) { mutableStateOf(Offset.Zero) }
    var frameWidthPx by remember { mutableFloatStateOf(0f) }
    var frameHeightPx by remember { mutableFloatStateOf(0f) }

    var loadedPhoto by remember(mediaUri) { mutableStateOf<Bitmap?>(null) }
    var videoMeta by remember(mediaUri) { mutableStateOf<VideoMetaInfo?>(null) }

    // AI Restyle state (gallery/captured PHOTO Stories)
    var selectedAiStyle by remember(mediaUri) { mutableStateOf(StoryAiRestyle.ORIGINAL) }
    var pendingAiStyle by remember(mediaUri) { mutableStateOf<StoryAiRestyle?>(null) }
    var restyledPhoto by remember(mediaUri) { mutableStateOf<Bitmap?>(null) }
    val aiRestyleCache = remember(mediaUri) { mutableStateMapOf<StoryAiRestyle, Bitmap>() }
    var isAiGenerated by remember(mediaUri) { mutableStateOf(false) }
    var isAiRestyling by remember(mediaUri) { mutableStateOf(false) }
    var aiRestyleError by remember(mediaUri) { mutableStateOf<String?>(null) }
    var aiRestyleJob by remember(mediaUri) { mutableStateOf<Job?>(null) }
    var showRestyleTray by remember(mediaUri) { mutableStateOf(false) }
    var remainingAiFilters by remember(currentUserId) {
        mutableIntStateOf(AiRestyleQuotaStore.remainingToday(context, currentUserId))
    }

    DisposableEffect(mediaUri) {
        onDispose {
            aiRestyleJob?.cancel()
            aiRestyleJob = null
            aiRestyleCache.values.forEach { cached ->
                if (cached !== loadedPhoto) {
                    runCatching { cached.recycle() }
                }
            }
            aiRestyleCache.clear()
        }
    }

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
            ExoPlayer.Builder(context)
                .setLoadControl(com.example.data.CloudinaryMediaHelper.buildFastLoadControl())
                .build()
                .apply {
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
            delay(2_400L)
            inlinePreviewToast = null
        }
    }

    DisposableEffect(lifecycleOwner, musicPlayer, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> {
                    musicPlayer.stop()
                    exoPlayer?.playWhenReady = false
                    exoPlayer?.pause()
                }
                Lifecycle.Event.ON_RESUME -> {
                    if (mediaType == "VIDEO" && !isBusy && !showPublishReelSheet) {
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

    LaunchedEffect(selectedMusic, showMusicSheet, showPublishReelSheet) {
        val m = selectedMusic
        if (m != null && !showMusicSheet && !showPublishReelSheet) {
            musicPlayer.start(
                streamUrl = m.streamUrl,
                audioBase64 = m.audioBase64,
                startMs = m.startMs,
                durationMs = m.durationMs.coerceIn(3_000L, MAX_FULL_SONG_DURATION_MS),
                synthPresetIndex = m.synthPresetIndex
            )
        } else {
            musicPlayer.stop()
        }
    }

    var editorRealSyncedLyrics by remember(
        selectedMusic?.title,
        selectedMusic?.artist,
        selectedMusic?.showLyrics
    ) { mutableStateOf<List<TimedLyricLine>?>(null) }

    LaunchedEffect(selectedMusic?.title, selectedMusic?.artist, selectedMusic?.showLyrics) {
        val m = selectedMusic
        if (m != null && m.showLyrics && m.title.isNotBlank()) {
            val fetched = fetchSyncedLyricsFromLrcLib(
                title = m.title,
                artist = m.artist,
                totalDurationMs = maxOf(MAX_DYNAMIC_LYRICS_DURATION_MS, m.startMs + m.durationMs)
            )
            if (!fetched.isNullOrEmpty()) {
                editorRealSyncedLyrics = fetched
            }
        } else {
            editorRealSyncedLyrics = null
        }
    }

    val editorTimedLyrics = remember(
        selectedMusic?.title,
        selectedMusic?.artist,
        selectedMusic?.startMs,
        selectedMusic?.durationMs,
        selectedMusic?.showLyrics,
        editorRealSyncedLyrics
    ) {
        val m = selectedMusic
        if (m == null || !m.showLyrics) {
            emptyList()
        } else {
            editorRealSyncedLyrics ?: buildTimedLyricLines(
                title = m.title,
                artist = m.artist,
                totalDurationMs = maxOf(MAX_DYNAMIC_LYRICS_DURATION_MS, m.startMs + m.durationMs)
            )
        }
    }

    var editorMusicPosMs by remember(selectedMusic?.title, selectedMusic?.artist, selectedMusic?.startMs) {
        mutableLongStateOf(selectedMusic?.startMs ?: 0L)
    }

    LaunchedEffect(selectedMusic, showMusicSheet, showPublishReelSheet) {
        val m = selectedMusic
        if (m != null && m.showLyrics && !showMusicSheet && !showPublishReelSheet) {
            val baseStart = m.startMs.coerceAtLeast(0L)
            val span = m.durationMs.coerceIn(3_000L, MAX_FULL_SONG_DURATION_MS)
            val maxBound = maxOf(MAX_DYNAMIC_LYRICS_DURATION_MS, baseStart + span)
            val startWall = System.currentTimeMillis()
            while (true) {
                val playerPos = musicPlayer.getCurrentPositionMs()
                val resolved = if (playerPos > 0L) {
                    (baseStart + (playerPos % span)).coerceIn(0L, maxBound)
                } else {
                    val elapsed = (System.currentTimeMillis() - startWall).coerceAtLeast(0L)
                    (baseStart + (elapsed % span)).coerceIn(0L, maxBound)
                }
                editorMusicPosMs = resolved
                delay(150L)
            }
        }
    }

    val activeEditorLyricIdx = remember(editorTimedLyrics, editorMusicPosMs) {
        findTimedLyricIndex(editorTimedLyrics, editorMusicPosMs)
    }

    LaunchedEffect(exoPlayer, selectedMusic, muteOriginalAudio) {
        exoPlayer?.volume = if (selectedMusic != null || muteOriginalAudio) 0f else 1f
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

    if (showTextDialog) {
        var draftText by remember(overlayText) { mutableStateOf(overlayText) }
        AlertDialog(
            onDismissRequest = { showTextDialog = false },
            title = { Text("Add Text", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = draftText,
                    onValueChange = { if (it.length <= 120) draftText = it },
                    placeholder = { Text("Type text overlay...") },
                    singleLine = false,
                    maxLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("preview_overlay_text_input")
                )
            },
            confirmButton = {
                Button(onClick = {
                    overlayText = draftText.trim()
                    showTextDialog = false
                }) {
                    Text("Done")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    overlayText = ""
                    showTextDialog = false
                }) {
                    Text("Clear")
                }
            }
        )
    }

    if (showPublishReelSheet && onPublishReel != null) {
        ProCameraPublishReelSheet(
            mediaUri = mediaUri,
            initialCaption = caption,
            uploadsUsedToday = reelUploadsUsedToday,
            onCheckDuplicateHash = { hash -> onCheckDuplicateReelHash?.invoke(hash) ?: false },
            onPublishReel = onPublishReel,
            onShareToStory = { sharedCaption ->
                caption = sharedCaption
                scope.launch {
                    val dur = (videoMeta?.durationMs ?: 15_000L).coerceIn(1_000L, MAX_STORY_VIDEO_DURATION_MS)
                    val trimmed = trimAndCompressStoryVideo(
                        context = context,
                        sourceUri = mediaUri,
                        startMs = 0L,
                        endMs = dur,
                        muteOriginalAudio = selectedMusic != null || muteOriginalAudio
                    )
                    if (trimmed != null) {
                        val req = StoryPublishRequest(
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
                            overlayText = overlayText.takeIf { it.isNotBlank() },
                            overlayTextX = overlayXNorm.toDouble(),
                            overlayTextY = overlayYNorm.toDouble(),
                            caption = sharedCaption.trim(),
                            visibility = "EVERYONE"
                        )
                        onPostRichStory(req, true, {}, {})
                    }
                }
            },
            onShowMessage = onShowMessage,
            onPublished = {
                showPublishReelSheet = false
                musicPlayer.stop()
                exoPlayer?.pause()
                onReelPublished?.invoke()
                onCloseAll()
            },
            onDismiss = { showPublishReelSheet = false }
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
            stickers + CameraStickerOverlay(id = id, text = text, xNorm = x, yNorm = y)
        }
    }

    fun buildMentionUsernames(): List<String> = selectedMentionUids.mapNotNull { uid ->
        val lbl = mentionLabelsByUid[uid].orEmpty()
        val inParens = lbl.substringAfter("(@", "").substringBefore(")", "")
        inParens.ifBlank { lbl.substringBefore(" (").removePrefix("@").trim() }.takeIf { it.isNotBlank() }
    }.distinct()

    fun applyAiRestyle(style: StoryAiRestyle) {
        if (style == StoryAiRestyle.ORIGINAL) {
            aiRestyleJob?.cancel()
            aiRestyleJob = null
            isAiRestyling = false
            pendingAiStyle = null
            aiRestyleError = null
            selectedAiStyle = StoryAiRestyle.ORIGINAL
            restyledPhoto = null
            isAiGenerated = false
            inlinePreviewToast = "Original photo restored"
            return
        }
        val cached = aiRestyleCache[style]
        if (cached != null && !cached.isRecycled) {
            aiRestyleJob?.cancel()
            aiRestyleJob = null
            isAiRestyling = false
            pendingAiStyle = null
            aiRestyleError = null
            selectedAiStyle = style
            restyledPhoto = cached
            isAiGenerated = true
            inlinePreviewToast = "${style.label} applied • Label AI ON"
            return
        }
        val basePhoto = loadedPhoto
        if (basePhoto == null || basePhoto.isRecycled) {
            aiRestyleError = "Photo abhi load ho rahi hai. Ek second baad try karein."
            return
        }
        val currentRemaining = AiRestyleQuotaStore.remainingToday(context, currentUserId)
        remainingAiFilters = currentRemaining
        if (currentRemaining <= 0) {
            val msg = "Aaj ke ${AiRestyleQuotaStore.MAX_DAILY_AI_RESTYLES}/${AiRestyleQuotaStore.MAX_DAILY_AI_RESTYLES} free AI filters use ho gaye. Kal phir try karein."
            aiRestyleError = msg
            inlinePreviewToast = msg
            return
        }
        val apiKey = AiChatHelper().resolveApiKey()
        aiRestyleJob?.cancel()
        aiRestyleError = null
        isAiRestyling = true
        pendingAiStyle = style
        aiRestyleJob = scope.launch {
            val result = restyleStoryPhotoWithGemini(
                source = basePhoto,
                style = style,
                apiKey = apiKey
            )
            result.onSuccess { res ->
                val transformed = res.bitmap
                aiRestyleCache[style] = transformed
                restyledPhoto = transformed
                selectedAiStyle = style
                isAiGenerated = true
                remainingAiFilters = AiRestyleQuotaStore.consumeOne(context, currentUserId)
                isAiRestyling = false
                pendingAiStyle = null
                aiRestyleError = null
                inlinePreviewToast = "${style.label} applied • Label AI ON"
            }.onFailure { err ->
                if (err is CancellationException) return@onFailure
                val msg = err.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "AI filter abhi apply nahi ho saka. Dubara try karein."
                isAiRestyling = false
                pendingAiStyle = null
                aiRestyleError = msg
                inlinePreviewToast = msg
            }
        }
    }

    fun publishToStory() {
        if (isBusy || isPublishing) return
        if (isAiRestyling) {
            inlinePreviewToast = "AI filter complete hone ka wait karein..."
            return
        }
        isBusy = true
        busyLabel = if (mediaType == "VIDEO") {
            "Preparing Video..."
        } else if (isAiGenerated) {
            "Uploading AI Story..."
        } else {
            "Posting Story..."
        }
        scope.launch {
            val request = if (mediaType == "PHOTO") {
                val activeAiBitmap = if (isAiGenerated && selectedAiStyle != StoryAiRestyle.ORIGINAL) {
                    restyledPhoto?.takeUnless { it.isRecycled }
                } else null
                val framedBmp = renderFramedFilteredBitmap(
                    context = context,
                    uri = mediaUri,
                    filter = selectedFilter,
                    stickers = stickers,
                    aspect = cropAspect,
                    scale = mediaScale,
                    offsetX = mediaOffset.x,
                    offsetY = mediaOffset.y,
                    frameWidthPx = frameWidthPx,
                    frameHeightPx = frameHeightPx,
                    sourceBitmapOverride = activeAiBitmap
                )
                if (framedBmp == null) {
                    isBusy = false
                    onShowMessage("Photo export nahi ho saki. Dobara try karein.")
                    return@launch
                }
                var uploadedImageUrl: String? = null
                val tempFile = writeStoryBitmapToTempJpeg(context, framedBmp, quality = 88)
                if (tempFile != null) {
                    try {
                        val uploadRes = CloudinaryPostMediaUploader.uploadMediaFile(
                            file = tempFile,
                            isVideo = false,
                            thumbnailUri = mediaUri,
                            statusLabel = if (isAiGenerated) "Uploading AI Story..." else "Uploading Story...",
                            clearOnSuccess = true
                        )
                        uploadRes.onSuccess { secureUrl ->
                            uploadedImageUrl = secureUrl
                        }.onFailure {
                            onShowMessage("Cloudinary upload fallback: compressed copy share hogi.")
                        }
                    } finally {
                        runCatching { tempFile.delete() }
                    }
                }
                val b64 = encodeBitmapForStoryBase64(framedBmp).also {
                    runCatching { framedBmp.recycle() }
                }
                if (b64 == null && uploadedImageUrl.isNullOrBlank()) {
                    isBusy = false
                    onShowMessage("Photo export nahi ho saki (< 180 KB compression error). Dobara try karein.")
                    return@launch
                }
                val resolvedPhotoLyrics = selectedMusic?.let { m ->
                    m.lyricsText?.takeIf { it.isNotBlank() } ?: if (m.showLyrics) {
                        buildSyncedMusicLyricLine(m.title, m.artist, m.startMs, maxOf(m.durationMs, 30_000L))
                    } else null
                }
                StoryPublishRequest(
                    storyType = "PHOTO",
                    imageBase64 = b64,
                    imageUrl = uploadedImageUrl,
                    isAiGenerated = isAiGenerated,
                    aiStyleName = if (isAiGenerated) selectedAiStyle.label else null,
                    musicTitle = selectedMusic?.title,
                    musicArtist = selectedMusic?.artist,
                    musicCoverUrl = selectedMusic?.coverUrl,
                    musicUrl = selectedMusic?.streamUrl,
                    musicAudioBase64 = selectedMusic?.audioBase64,
                    musicStartMs = selectedMusic?.startMs ?: 0L,
                    musicDurationMs = selectedMusic?.durationMs ?: 0L,
                    musicShowLyrics = selectedMusic?.showLyrics ?: false,
                    musicLyricsText = resolvedPhotoLyrics,
                    musicFontStyle = selectedMusic?.fontStyle ?: "POETIC_ITALIC",
                    overlayText = overlayText.takeIf { it.isNotBlank() },
                    overlayTextX = overlayXNorm.toDouble(),
                    overlayTextY = overlayYNorm.toDouble(),
                    overlayTextScale = overlayScale.toDouble(),
                    overlayTextRotation = overlayRotation.toDouble(),
                    overlayTextBgBox = overlayBgBox,
                    overlayTextAlign = overlayAlign,
                    overlayStickersJson = encodeStoryStickersJson(interactiveStickers),
                    drawStrokesJson = encodeStoryDrawStrokesJson(drawStrokes),
                    caption = caption.trim(),
                    visibility = if (storyPrivacy.audience == "CLOSE_FRIENDS") "FOLLOWERS" else visibility,
                    closeFriendsOnly = storyPrivacy.audience == "CLOSE_FRIENDS",
                    saveToArchive = storyPrivacy.saveToArchive,
                    hiddenFromUserIds = storyPrivacy.hideStoryFromIds,
                    allowReplies = storyPrivacy.allowReplies,
                    allowShareToStory = storyPrivacy.allowShareToStory,
                    allowShareAsMessage = storyPrivacy.allowShareAsMessage,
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
                    muteOriginalAudio = selectedMusic != null || muteOriginalAudio
                )
                if (trimmed == null) {
                    isBusy = false
                    onShowMessage("Video compress nahi ho saki (max 60s). Chhoti clip try karein.")
                    return@launch
                }
                val resolvedVideoLyrics = selectedMusic?.let { m ->
                    m.lyricsText?.takeIf { it.isNotBlank() } ?: if (m.showLyrics) {
                        buildSyncedMusicLyricLine(m.title, m.artist, m.startMs, maxOf(m.durationMs, 30_000L))
                    } else null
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
                    musicLyricsText = resolvedVideoLyrics,
                    musicFontStyle = selectedMusic?.fontStyle ?: "POETIC_ITALIC",
                    overlayText = overlayText.takeIf { it.isNotBlank() },
                    overlayTextX = overlayXNorm.toDouble(),
                    overlayTextY = overlayYNorm.toDouble(),
                    overlayTextScale = overlayScale.toDouble(),
                    overlayTextRotation = overlayRotation.toDouble(),
                    overlayTextBgBox = overlayBgBox,
                    overlayTextAlign = overlayAlign,
                    overlayStickersJson = encodeStoryStickersJson(interactiveStickers),
                    drawStrokesJson = encodeStoryDrawStrokesJson(drawStrokes),
                    caption = caption.trim(),
                    visibility = if (storyPrivacy.audience == "CLOSE_FRIENDS") "FOLLOWERS" else visibility,
                    closeFriendsOnly = storyPrivacy.audience == "CLOSE_FRIENDS",
                    saveToArchive = storyPrivacy.saveToArchive,
                    hiddenFromUserIds = storyPrivacy.hideStoryFromIds,
                    allowReplies = storyPrivacy.allowReplies,
                    allowShareToStory = storyPrivacy.allowShareToStory,
                    allowShareAsMessage = storyPrivacy.allowShareAsMessage,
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

    fun publishMediaPost() {
        val publisher = onPublishMediaPost ?: return
        if (isPublishing || isBusy) return
        isPublishing = true
        isBusy = true
        publishError = null
        busyLabel = if (isPrivateAccount) "Publishing Private Post..." else "Publishing Public Post..."
        musicPlayer.stop()
        exoPlayer?.pause()

        scope.launch {
            var tempFile: File? = null
            try {
                val savedPostId = withTimeout(35_000L) {
                    val (uploadFile, mimeType, durationMs) = if (mediaType == "PHOTO") {
                        val framedFile = renderFramedImageToTempFile(
                            context = context,
                            uri = mediaUri,
                            filter = selectedFilter,
                            stickers = stickers,
                            aspect = cropAspect,
                            scale = mediaScale,
                            offsetX = mediaOffset.x,
                            offsetY = mediaOffset.y,
                            frameWidthPx = frameWidthPx,
                            frameHeightPx = frameHeightPx
                        ) ?: throw IllegalStateException("Photo export failed. Please try again.")
                        Triple(framedFile, "image/jpeg", 0L)
                    } else {
                        val copiedFile = CloudinaryPostMediaUploader.copyUriToTempFile(
                            context = context,
                            uri = mediaUri,
                            isVideo = true
                        )
                        val mime = withContext(Dispatchers.IO) {
                            context.contentResolver.getType(mediaUri)?.takeIf { it.isNotBlank() }
                        } ?: "video/mp4"
                        val dur = (videoMeta?.durationMs ?: 0L).coerceIn(0L, 60_000L)
                        Triple(copiedFile, mime, dur)
                    }
                    tempFile = uploadFile

                    val isVideo = mediaType == "VIDEO"
                    val secureUrl = CloudinaryPostMediaUploader
                        .uploadMediaFile(
                            file = uploadFile,
                            isVideo = isVideo,
                            thumbnailUri = mediaUri,
                            statusLabel = "Posting...",
                            clearOnSuccess = false
                        )
                        .getOrThrow()

                    val postResult = try {
                        suspendCancellableCoroutine<Result<String>> { cont ->
                            publisher(
                                mediaType,
                                caption.trim().ifBlank { overlayText.trim() },
                                null,
                                null,
                                durationMs,
                                secureUrl,
                                mediaScale,
                                mediaOffset.x,
                                mediaOffset.y,
                                selectedMusic
                            ) { result ->
                                if (cont.isActive) {
                                    cont.resume(result)
                                }
                            }
                        }
                    } finally {
                        com.example.data.UploadProgressManager.completeAndClear()
                    }
                    postResult.getOrThrow()
                }

                if (savedPostId.isNotBlank()) {
                    Toast.makeText(
                        context,
                        if (isPrivateAccount) "Private post published!" else "Public post published!",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (onMediaPostPublished != null) {
                        onMediaPostPublished()
                    } else {
                        onCloseAll()
                    }
                }
            } catch (e: TimeoutCancellationException) {
                publishError = "Publish timed out. Please check your connection and try again."
                inlinePreviewToast = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val rawMsg = e.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: e.message?.takeIf { it.isNotBlank() }
                    ?: "Publish failed"
                publishError = rawMsg
                inlinePreviewToast = null
            } finally {
                runCatching { tempFile?.delete() }
                isPublishing = false
                isBusy = false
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
        showEditVideoSheet = false
        val directUriSender = onSendMediaUriToFriend
        if (directUriSender != null) {
            isBusy = true
            busyLabel = "Sending Photo..."
            musicPlayer.stop()
            exoPlayer?.pause()
            directUriSender(
                chat,
                mediaUri,
                caption.trim(),
                mediaType == "VIDEO",
                selectedMusic?.title
            ) { ok, errMsg ->
                isBusy = false
                if (ok) {
                    onCloseAll()
                } else {
                    inlinePreviewToast = errMsg.ifBlank { "Photo send failed." }
                }
            }
            return
        }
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

    val navBarFallbackDp = rememberDialogNavBarBottomFallbackDp()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .imePadding()
            .testTag("pro_camera_preview_editor")
    ) {
        // 1. Rounded (24.dp) Live Looping Media Preview with Top Overlay Bar
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .clip(RoundedCornerShape(24.dp))
                .clipToBounds()
                .background(Color(0xFF0D0F12)),
            contentAlignment = Alignment.Center
        ) {
            val canvasW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val canvasH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val density = LocalDensity.current

            val targetRatio = cropAspect.ratio
            val (frameW, frameH) = if (targetRatio == null) {
                canvasW to canvasH
            } else {
                val containerRatio = canvasW / canvasH
                if (containerRatio > targetRatio) {
                    (canvasH * targetRatio) to canvasH
                } else {
                    canvasW to (canvasW / targetRatio)
                }
            }
            val frameShape = if (cropAspect == PreviewCropAspect.ORIGINAL) {
                RoundedCornerShape(24.dp)
            } else {
                RoundedCornerShape(12.dp)
            }

            Box(
                modifier = Modifier
                    .size(
                        width = with(density) { frameW.toDp() },
                        height = with(density) { frameH.toDp() }
                    )
                    .clip(frameShape)
                    .clipToBounds()
                    .background(Color.Black)
                    .border(
                        width = if (cropAspect == PreviewCropAspect.ORIGINAL) 0.dp else 1.5.dp,
                        color = if (cropAspect == PreviewCropAspect.ORIGINAL) Color.Transparent else Color.White.copy(alpha = 0.78f),
                        shape = frameShape
                    )
                    .onSizeChanged { sz ->
                        frameWidthPx = sz.width.toFloat()
                        frameHeightPx = sz.height.toFloat()
                    }
                    .pointerInput(mediaUri, mediaType) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val nextScale = (mediaScale * zoom).coerceIn(0.5f, 3.5f)
                            mediaScale = nextScale
                            val maxX = frameWidthPx.coerceAtLeast(600f)
                            val maxY = frameHeightPx.coerceAtLeast(800f)
                            mediaOffset = Offset(
                                x = (mediaOffset.x + pan.x).coerceIn(-maxX, maxX),
                                y = (mediaOffset.y + pan.y).coerceIn(-maxY, maxY)
                            )
                        }
                    }
                    .pointerInput(exoPlayer, mediaType) {
                        if (mediaType == "VIDEO" && exoPlayer != null) {
                            detectTapGestures {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                            }
                        }
                    }
                    .testTag("camera_preview_media_frame"),
                contentAlignment = Alignment.Center
            ) {
                val transformModifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = mediaScale,
                        scaleY = mediaScale,
                        translationX = mediaOffset.x,
                        translationY = mediaOffset.y
                    )

                if (mediaType == "PHOTO") {
                    val bmp = if (selectedAiStyle != StoryAiRestyle.ORIGINAL && restyledPhoto?.isRecycled == false) {
                        restyledPhoto
                    } else {
                        loadedPhoto
                    }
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
                            modifier = transformModifier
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
                            applyFilterToTextureView(videoTextureView, selectedFilter)
                        }

                        AndroidView(
                            factory = {
                                videoTextureView.apply {
                                    addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                                        updateVideoCropTransform(this, latestVideoSize)
                                    }
                                }
                            },
                            modifier = transformModifier
                        )
                    }
                }
            }

            // Draggable Text Overlay ("Aa")
            if (overlayText.isNotBlank()) {
                val tx = overlayXNorm * canvasW
                val ty = overlayYNorm * canvasH
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (tx - with(density) { 80.dp.toPx() }).roundToInt(),
                                (ty - with(density) { 24.dp.toPx() }).roundToInt()
                            )
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                overlayXNorm = (overlayXNorm + drag.x / canvasW).coerceIn(0.12f, 0.88f)
                                overlayYNorm = (overlayYNorm + drag.y / canvasH).coerceIn(0.15f, 0.84f)
                            }
                        }
                        .clickable { showTextDialog = true }
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                        .testTag("preview_draggable_overlay_text")
                ) {
                    Text(
                        text = overlayText,
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                }
            }

            // Draggable Sticker Pills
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
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Freehand Drawing Layer (Pen / Marker / Neon / Eraser)
            StoryDrawingCanvasLayer(
                strokes = drawStrokes,
                isDrawingEnabled = isDrawingMode,
                activeTool = activeDrawTool,
                activeColorArgb = activeDrawColorArgb,
                activeStrokeWidth = activeDrawWidth,
                onStrokeCompleted = { stroke -> drawStrokes = drawStrokes + stroke }
            )

            // All 14 Interactive Stickers Overlay (draggable / pinch-zoom / rotate)
            if (interactiveStickers.isNotEmpty()) {
                StoryInteractiveStickerOverlay(
                    stickers = interactiveStickers,
                    storyId = "draft_preview",
                    currentUserId = "",
                    isEditable = !isDrawingMode,
                    isOwnStory = true,
                    onUpdateSticker = { updated ->
                        interactiveStickers = interactiveStickers.map { if (it.id == updated.id) updated else it }
                    },
                    onRemoveSticker = { remId ->
                        interactiveStickers = interactiveStickers.filterNot { it.id == remId }
                    }
                )
            }

            if (isDrawingMode) {
                StoryDrawingToolbar(
                    activeTool = activeDrawTool,
                    activeColorArgb = activeDrawColorArgb,
                    activeStrokeWidth = activeDrawWidth,
                    canUndo = drawStrokes.isNotEmpty(),
                    onToolChange = { activeDrawTool = it },
                    onColorChange = { activeDrawColorArgb = it },
                    onWidthChange = { activeDrawWidth = it },
                    onUndo = { if (drawStrokes.isNotEmpty()) drawStrokes = drawStrokes.dropLast(1) },
                    onClear = { drawStrokes = emptyList() },
                    onDone = { isDrawingMode = false },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 14.dp)
                )
            }

            // Top Overlay Bar: Left Translucent Back Arrow | Center "Explore audio" Pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Black.copy(alpha = 0.45f), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        musicPlayer.stop()
                        exoPlayer?.playWhenReady = false
                        exoPlayer?.pause()
                        if (!isBusy) onRetake()
                    },
                    modifier = Modifier
                        .background(Color.Black.copy(alpha = 0.42f), CircleShape)
                        .testTag("camera_preview_retake_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to camera",
                        tint = Color.White
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Center Translucent Music Pill: Thumbnail | "Explore audio" / "Tap to browse" | Chevron
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.44f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable { showMusicSheet = true }
                        .testTag("camera_preview_music_pill")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 6.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            val coverUrl = selectedMusic?.coverUrl.orEmpty()
                            if (coverUrl.isNotBlank()) {
                                AsyncImage(
                                    model = coverUrl,
                                    contentDescription = "Music cover",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedMusic?.title ?: "Explore audio",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = selectedMusic?.artist?.takeIf { it.isNotBlank() } ?: "Tap to browse",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (selectedMusic != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { selectedMusic = null }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Remove audio",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "Browse audio",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))
                Spacer(modifier = Modifier.width(40.dp))
            }

            // Live Auto-Scrolling Synced Music Lyrics Overlay on Story Preview
            val activeMusicForLyrics = selectedMusic
            if (activeMusicForLyrics != null && activeMusicForLyrics.showLyrics && editorTimedLyrics.isNotEmpty() && !isDrawingMode) {
                val lyricStyle = MusicLyricFontStyle.fromId(activeMusicForLyrics.fontStyle)
                val baseStyle = lyricStyle.toTextStyle(18f)
                val prevLine = editorTimedLyrics.getOrNull(activeEditorLyricIdx - 1)?.text
                val nextLine = editorTimedLyrics.getOrNull(activeEditorLyricIdx + 1)?.text
                val lyricsBottomPad = when {
                    showRestyleTray -> 198.dp
                    showStickersRow && showCaptionBar -> 148.dp
                    showStickersRow || showCaptionBar -> 92.dp
                    else -> 58.dp
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 22.dp, end = 64.dp, bottom = lyricsBottomPad)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.28f))
                        .clickable { showMusicSheet = true }
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("story_editor_live_lyrics_overlay")
                ) {
                    if (!prevLine.isNullOrBlank()) {
                        Text(
                            text = prevLine,
                            style = baseStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal),
                            color = Color.White.copy(alpha = 0.48f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    AnimatedContent(
                        targetState = activeEditorLyricIdx,
                        transitionSpec = {
                            (fadeIn(tween(240)) + slideInVertically(tween(240)) { it / 2 }) togetherWith
                                (fadeOut(tween(180)) + slideOutVertically(tween(180)) { -it / 2 })
                        },
                        label = "editorSyncedLyricLine"
                    ) { lineIdx ->
                        val lineText = editorTimedLyrics.getOrNull(lineIdx)?.text
                            ?: activeMusicForLyrics.lyricsText.orEmpty()
                        Text(
                            text = lineText,
                            style = baseStyle.copy(
                                fontWeight = FontWeight.Bold,
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.88f),
                                    offset = Offset(0f, 2f),
                                    blurRadius = 10f
                                )
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                    if (!nextLine.isNullOrBlank()) {
                        Text(
                            text = nextLine,
                            style = baseStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal),
                            color = Color.White.copy(alpha = 0.52f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Optional Caption Input Overlay above bottom edge of rounded preview
            androidx.compose.animation.AnimatedVisibility(
                visible = showCaptionBar,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 220) caption = it },
                    placeholder = { Text("Add a caption...", color = Color.White.copy(alpha = 0.65f)) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { showCaptionBar = false }) {
                            Icon(Icons.Default.Check, contentDescription = "Done caption", tint = Color.White)
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.45f),
                        focusedContainerColor = Color.Black.copy(alpha = 0.62f),
                        unfocusedContainerColor = Color.Black.copy(alpha = 0.62f)
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("camera_preview_caption_input")
                )
            }

            // Quick Stickers Row overlay
            androidx.compose.animation.AnimatedVisibility(
                visible = showStickersRow,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 12.dp, vertical = if (showCaptionBar) 78.dp else 12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                ) {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hasTime = stickers.any { it.id == "time_sticker" }
                        FilterChip(
                            selected = hasTime,
                            onClick = { togglePillSticker("time_sticker", currentFormattedClockSticker(), 0.5f, 0.28f) },
                            leadingIcon = { Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Time", fontSize = 11.sp) }
                        )
                        val hasMood = stickers.any { it.id == "mood_sticker" }
                        FilterChip(
                            selected = hasMood,
                            onClick = { togglePillSticker("mood_sticker", SUKOON_MOOD_STICKERS[sukoonMoodIdx], 0.5f, 0.36f) },
                            leadingIcon = { Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Mood", fontSize = 11.sp) }
                        )
                        val hasLoop = stickers.any { it.id == "loop_badge" }
                        FilterChip(
                            selected = hasLoop,
                            onClick = { togglePillSticker("loop_badge", "∞ Loop", 0.5f, 0.20f) },
                            leadingIcon = { Icon(Icons.Default.AllInclusive, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Loop", fontSize = 11.sp) }
                        )
                    }
                }
            }

            // Right-side vertical labelled tool rail (AI Restyle / Effects) for PHOTO Stories
            if (cameraMode == ProCameraMode.STORY && mediaType == "PHOTO" && !isDrawingMode) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 8.dp)
                        .testTag("story_right_tool_rail")
                ) {
                    StoryRightRailToolButton(
                        icon = Icons.Default.AutoFixHigh,
                        label = "Restyle",
                        active = showRestyleTray || selectedAiStyle != StoryAiRestyle.ORIGINAL,
                        onClick = { showRestyleTray = !showRestyleTray },
                        testTag = "story_rail_restyle_button"
                    )
                    StoryRightRailToolButton(
                        icon = Icons.Default.AutoAwesome,
                        label = "Effects",
                        active = showRestyleTray || selectedFilter != CameraLensFilter.ORIGINAL,
                        onClick = { showRestyleTray = true },
                        testTag = "story_rail_effects_button"
                    )
                }
            }

            // Auto Label AI indicator pill when an AI style is active
            androidx.compose.animation.AnimatedVisibility(
                visible = isAiGenerated && !isAiRestyling && cameraMode == ProCameraMode.STORY && mediaType == "PHOTO",
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 12.dp, top = 66.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xCC4C1D95),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("story_label_ai_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoFixHigh,
                            contentDescription = "AI Generated",
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = "Label AI • ${selectedAiStyle.label}",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Compact inline progress pill over preview (never freezes or dims whole screen)
            androidx.compose.animation.AnimatedVisibility(
                visible = isAiRestyling,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 68.dp, start = 20.dp, end = 20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xE6141B22),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier.testTag("story_ai_restyle_progress_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFFC084FC)
                        )
                        Text(
                            text = "Applying ${pendingAiStyle?.label ?: "AI style"}...",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                        IconButton(
                            onClick = {
                                aiRestyleJob?.cancel()
                                aiRestyleJob = null
                                isAiRestyling = false
                                pendingAiStyle = null
                            },
                            modifier = Modifier.testTag("story_ai_restyle_cancel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel AI filter",
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Compact AI Restyle bottom tray
            androidx.compose.animation.AnimatedVisibility(
                visible = showRestyleTray && cameraMode == ProCameraMode.STORY && mediaType == "PHOTO",
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(150)),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 10.dp, vertical = if (showCaptionBar) 74.dp else 10.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xEE12161D),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("story_ai_restyle_tray")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoFixHigh,
                                    contentDescription = null,
                                    tint = Color(0xFFC084FC),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "AI Restyle",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (remainingAiFilters > 0) Color(0x33A855F7) else Color(0x44EF4444),
                                    border = BorderStroke(
                                        0.8.dp,
                                        if (remainingAiFilters > 0) Color(0x99C084FC) else Color(0x99F87171)
                                    )
                                ) {
                                    Text(
                                        text = "$remainingAiFilters/${AiRestyleQuotaStore.MAX_DAILY_AI_RESTYLES} AI filters left today",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier
                                            .padding(horizontal = 8.dp, vertical = 3.dp)
                                            .testTag("story_ai_restyle_quota_label")
                                    )
                                }
                                IconButton(
                                    onClick = { showRestyleTray = false },
                                    modifier = Modifier.testTag("story_ai_restyle_close_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close AI Restyle tray",
                                        tint = Color.White.copy(alpha = 0.85f),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (!aiRestyleError.isNullOrBlank()) {
                            Text(
                                text = aiRestyleError.orEmpty(),
                                color = Color(0xFFFCA5A5),
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("story_ai_restyle_error_text")
                            )
                        }

                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(horizontal = 2.dp)
                        ) {
                            items(StoryAiRestyle.entries, key = { it.id }) { style ->
                                val isActive = selectedAiStyle == style
                                val isLoadingThis = isAiRestyling && pendingAiStyle == style
                                val isCached = style == StoryAiRestyle.ORIGINAL || aiRestyleCache.containsKey(style)
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .widthIn(min = 64.dp, max = 82.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (isActive) Color(0x44A855F7) else Color.White.copy(alpha = 0.08f)
                                        )
                                        .border(
                                            width = if (isActive) 1.5.dp else 0.8.dp,
                                            color = if (isActive) Color(0xFFD8B4FE) else Color.White.copy(alpha = 0.16f),
                                            shape = RoundedCornerShape(14.dp)
                                        )
                                        .clickable(enabled = !isLoadingThis) {
                                            applyAiRestyle(style)
                                        }
                                        .padding(horizontal = 6.dp, vertical = 8.dp)
                                        .testTag("story_ai_style_${style.id}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (style == StoryAiRestyle.ORIGINAL) Color.White.copy(alpha = 0.16f)
                                                else Color(0x557E22CE)
                                            )
                                    ) {
                                        if (isLoadingThis) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = Color.White
                                            )
                                        } else {
                                            Text(
                                                text = style.emoji,
                                                fontSize = 15.sp
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = style.label,
                                        color = if (isActive) Color.White else Color.White.copy(alpha = 0.88f),
                                        fontSize = 10.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                        maxLines = 2,
                                        lineHeight = 12.sp,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (style != StoryAiRestyle.ORIGINAL && isCached && !isActive) {
                                        Text(
                                            text = "Saved",
                                            color = Color(0xFFD8B4FE),
                                            fontSize = 8.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compact Crop / Reset framing controls for Post, Story & Reel previews
            val controlsBottomPad = when {
                showRestyleTray -> 158.dp
                showStickersRow && showCaptionBar -> 136.dp
                showStickersRow || showCaptionBar -> 74.dp
                else -> 12.dp
            }
            val isTransformModified = cropAspect != PreviewCropAspect.ORIGINAL ||
                kotlin.math.abs(mediaScale - 1f) > 0.01f ||
                mediaOffset != Offset.Zero
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 12.dp, bottom = controlsBottomPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isTransformModified) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color.Black.copy(alpha = 0.62f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.32f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(50))
                            .clickable {
                                cropAspect = PreviewCropAspect.ORIGINAL
                                mediaScale = 1f
                                mediaOffset = Offset.Zero
                            }
                            .testTag("preview_reset_frame_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Reset zoom and crop",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = "Reset",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (cropAspect != PreviewCropAspect.ORIGINAL) {
                        Color.White.copy(alpha = 0.90f)
                    } else {
                        Color.Black.copy(alpha = 0.62f)
                    },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(50))
                        .clickable {
                            cropAspect = cropAspect.next()
                        }
                        .testTag("preview_crop_aspect_button")
                ) {
                    val contentTint = if (cropAspect != PreviewCropAspect.ORIGINAL) Color.Black else Color.White
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Crop,
                            contentDescription = "Cycle crop frame",
                            tint = contentTint,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = if (cropAspect == PreviewCropAspect.ORIGINAL) "Crop" else cropAspect.label,
                            color = contentTint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                }
            }

            // Dismissible publish error pill (never hangs, never displays raw PERMISSION_DENIED)
            androidx.compose.animation.AnimatedVisibility(
                visible = publishError != null,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 68.dp, start = 20.dp, end = 20.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFD32F2F),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clickable { publishError = null }
                        .testTag("preview_publish_error_banner")
                ) {
                    Text(
                        text = publishError.orEmpty(),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            // Inline feedback pill (never render raw Firestore PERMISSION_DENIED errors)
            val safePreviewToast = inlinePreviewToast?.takeIf { msg ->
                !msg.contains("PERMISSION_DENIED", ignoreCase = true) &&
                    !msg.contains("Missing or insufficient permissions", ignoreCase = true)
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = safePreviewToast != null && publishError == null,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 68.dp, start = 20.dp, end = 20.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF0E7C61),
                    shadowElevation = 6.dp
                ) {
                    Text(
                        text = safePreviewToast.orEmpty(),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }

            if (isBusy) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.58f)),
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

        // 2. Centered "Swipe up to edit" cue
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { showEditVideoSheet = true }
                .pointerInput(Unit) {
                    var dragSum = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragSum = 0f },
                        onDragEnd = { if (dragSum < -32f) showEditVideoSheet = true },
                        onVerticalDrag = { _, d -> dragSum += d }
                    )
                }
                .padding(top = 8.dp, bottom = 6.dp)
                .testTag("preview_swipe_up_to_edit"),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.KeyboardArrowUp,
                contentDescription = "Swipe up to edit",
                tint = Color.White.copy(alpha = 0.85f),
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = "Swipe up to edit",
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // 3. Single Horizontal Row of 5 Rounded-Square Translucent Action Buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PreviewToolSquareButton(
                icon = Icons.Default.MusicNote,
                label = "Audio",
                active = selectedMusic != null,
                onClick = { showMusicSheet = true },
                testTag = "preview_tool_audio"
            )
            PreviewToolSquareButton(
                icon = Icons.Default.Title,
                label = "Text",
                active = overlayText.isNotBlank(),
                onClick = { showTextDialog = true },
                testTag = "preview_tool_text"
            )
            PreviewToolSquareButton(
                icon = if (muteOriginalAudio) Icons.Default.MicOff else Icons.Default.Mic,
                label = "Voice",
                active = muteOriginalAudio,
                onClick = {
                    if (mediaType == "VIDEO") {
                        muteOriginalAudio = !muteOriginalAudio
                        inlinePreviewToast = if (muteOriginalAudio) "Original audio muted" else "Original audio ON"
                    } else {
                        inlinePreviewToast = "Voice toggle applies to videos"
                    }
                },
                testTag = "preview_tool_voice"
            )
            PreviewToolSquareButton(
                icon = Icons.Default.ClosedCaption,
                label = "Captions",
                active = showCaptionBar || caption.isNotBlank(),
                onClick = { showCaptionBar = !showCaptionBar },
                testTag = "preview_tool_captions"
            )
            PreviewToolSquareButton(
                icon = Icons.Default.AutoAwesome,
                label = "Stickers",
                active = showStickersRow || stickers.isNotEmpty() || interactiveStickers.isNotEmpty(),
                onClick = {
                    if (cameraMode == ProCameraMode.STORY) {
                        showInteractiveStickerSheet = true
                    } else {
                        showStickersRow = !showStickersRow
                    }
                },
                testTag = "preview_tool_stickers"
            )
            if (cameraMode == ProCameraMode.STORY) {
                PreviewToolSquareButton(
                    icon = Icons.Default.Edit,
                    label = "Draw",
                    active = isDrawingMode || drawStrokes.isNotEmpty(),
                    onClick = { isDrawingMode = !isDrawingMode },
                    testTag = "preview_tool_draw"
                )
                PreviewToolSquareButton(
                    icon = Icons.Default.Lock,
                    label = "Privacy",
                    active = storyPrivacy.audience == "CLOSE_FRIENDS" || !storyPrivacy.saveToArchive,
                    onClick = { showStoryPrivacySheet = true },
                    testTag = "preview_tool_privacy"
                )
            }
        }

        if (showInteractiveStickerSheet) {
            StoryInteractiveStickerPickerSheet(
                onAddSticker = { st -> interactiveStickers = interactiveStickers + st },
                onDismiss = { showInteractiveStickerSheet = false }
            )
        }

        if (showStoryPrivacySheet) {
            StoryPrivacySettingsSheet(
                currentSettings = storyPrivacy,
                availableFriends = availableFriends,
                onSave = { updated ->
                    storyPrivacy = updated
                    StoryPrivacyStore.save(context, "", updated)
                    inlinePreviewToast = if (updated.audience == "CLOSE_FRIENDS") "Close Friends audience saved" else "Story privacy updated"
                },
                onDismiss = { showStoryPrivacySheet = false }
            )
        }

        // 4. Bottom Solid Black Bar: Left "Edit video" | Right "Next ->"
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 48.dp)
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { showEditVideoSheet = true },
                enabled = !isBusy,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF23262B),
                    contentColor = Color.White
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("preview_edit_video_button")
            ) {
                Text(
                    text = com.example.data.LocalAppStrings.current.editVideoLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            Button(
                onClick = {
                    when {
                        cameraMode == ProCameraMode.POST && onPublishMediaPost != null -> publishMediaPost()
                        cameraMode == ProCameraMode.REEL && onPublishReel != null -> {
                            musicPlayer.stop()
                            exoPlayer?.pause()
                            showPublishReelSheet = true
                        }
                        else -> publishToStory()
                    }
                },
                enabled = !isBusy,
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                ),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 0.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("preview_next_button")
            ) {
                Text(
                    text = com.example.data.LocalAppStrings.current.nextLabel,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }

    // Full Edit Drawer / Sheet ("Swipe up to edit" / "Edit video")
    if (showEditVideoSheet) {
        ModalBottomSheet(
            onDismissRequest = { showEditVideoSheet = false },
            containerColor = Color(0xFF14181E),
            contentColor = Color.White
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (mediaType == "VIDEO") "Edit Video & Options" else "Edit Photo & Options",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )

                // Live Filter Picker (6 real ColorMatrix filters)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(PRO_CAMERA_CORE_FILTERS, key = { it.id }) { filter ->
                        val active = filter.id == selectedFilter.id
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedFilter = filter }
                                .padding(2.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .border(
                                        width = if (active) 2.5.dp else 1.2.dp,
                                        color = if (active) Color.White else Color.White.copy(alpha = 0.45f),
                                        shape = CircleShape
                                    )
                            ) {
                                if (active) {
                                    val bmp = loadedPhoto
                                    val cf = if (filter == CameraLensFilter.ORIGINAL) null
                                    else ColorFilter.colorMatrix(buildComposeColorMatrix(filter))
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = proFilterDisplayName(filter),
                                            contentScale = ContentScale.Crop,
                                            colorFilter = cf,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Image(
                                            painter = painterResource(id = R.drawable.img_sukoon_wallpaper_1797791057849),
                                            contentDescription = proFilterDisplayName(filter),
                                            contentScale = ContentScale.Crop,
                                            colorFilter = cf,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    if (filter.previewOverlayAlpha > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(
                                                    Color(filter.previewOverlayColor)
                                                        .copy(alpha = filter.previewOverlayAlpha)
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
                                                        Color(filter.swatchStartColor),
                                                        Color(filter.swatchEndColor)
                                                    )
                                                )
                                            )
                                    ) {
                                        Text(
                                            text = filter.shortBadge,
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 0.4.sp,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = proFilterDisplayName(filter),
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                color = if (active) Color.White else Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }
                }

                // Story Visibility & Mention Quick Row
                if (cameraMode == ProCameraMode.STORY) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = visibility == "EVERYONE",
                            onClick = { visibility = "EVERYONE" },
                            leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Everyone", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = visibility == "FOLLOWERS",
                            onClick = { visibility = "FOLLOWERS" },
                            leadingIcon = { Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Followers", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = selectedMentionUids.isNotEmpty(),
                            onClick = {
                                showEditVideoSheet = false
                                showFriendPickerDialog = false
                                // Reuse quick mention dialog below if desired
                                onShowMessage("Caption/Text mein @username likhkar dost ko tag karein!")
                            },
                            leadingIcon = { Icon(Icons.Default.AlternateEmail, contentDescription = null, modifier = Modifier.size(15.dp)) },
                            label = { Text("Tag", fontSize = 11.sp) }
                        )
                    }
                }

                if (mediaType == "VIDEO" && videoMeta != null) {
                    Text(
                        text = "Duration: ${(videoMeta!!.durationMs / 1000L)}s • Mode: ${cameraMode.label}",
                        fontSize = 12.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            showEditVideoSheet = false
                            saveToGallery()
                        },
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save", fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        onClick = {
                            showEditVideoSheet = false
                            if (targetFriendChat != null) {
                                sendToFriend(targetFriendChat)
                            } else {
                                showFriendPickerDialog = true
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Send Friend", fontWeight = FontWeight.SemiBold)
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
                    Text(if (acceptedChats.isEmpty()) "OK" else com.example.data.LocalAppStrings.current.cancelLabel)
                }
            }
        )
    }
}

@Composable
private fun PreviewToolSquareButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (active) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.12f),
            border = BorderStroke(
                width = if (active) 1.dp else 0.5.dp,
                color = if (active) Color.White.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier.size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = if (active) 1f else 0.85f),
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun StoryRightRailToolButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = if (active) Color(0xCC7E22CE) else Color.Black.copy(alpha = 0.48f),
            border = BorderStroke(
                width = if (active) 1.4.dp else 0.8.dp,
                color = if (active) Color(0xFFD8B4FE) else Color.White.copy(alpha = 0.28f)
            ),
            modifier = Modifier.size(42.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier
                .background(Color.Black.copy(alpha = 0.38f), RoundedCornerShape(6.dp))
                .padding(horizontal = 4.dp, vertical = 1.dp)
        )
    }
}
