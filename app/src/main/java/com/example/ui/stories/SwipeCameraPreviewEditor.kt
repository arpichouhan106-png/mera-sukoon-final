package com.example.ui.stories

import android.graphics.Bitmap
import android.net.Uri
import android.view.MotionEvent
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.PrivateChat
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.components.AvatarBadge
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
@Composable
fun SwipeCameraPreviewEditor(
    mediaType: String,
    mediaUri: Uri,
    initialFilter: CameraLensFilter,
    initialMusic: StoryMusicSelection?,
    initialStickers: List<CameraStickerOverlay>,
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
    onRetake: () -> Unit,
    onCloseAll: () -> Unit
) {
    BackHandler { onRetake() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCategory by remember { mutableStateOf(initialFilter.category) }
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
    DisposableEffect(Unit) {
        onDispose { musicPlayer.stop() }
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
    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer?.release() }
    }
    LaunchedEffect(exoPlayer, selectedMusic) {
        exoPlayer?.volume = if (selectedMusic != null) 0f else 1f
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

    fun toggleSticker(
        id: String,
        emoji: String,
        text: String,
        isArFace: Boolean,
        isPill: Boolean,
        x: Float,
        y: Float,
        scale: Float = 1f
    ) {
        val existing = stickers.any { it.id == id }
        stickers = if (existing) {
            stickers.filterNot { it.id == id }
        } else {
            stickers + CameraStickerOverlay(
                id = id,
                emoji = emoji,
                text = text,
                isArFace = isArFace,
                isPill = isPill,
                xNorm = x,
                yNorm = y,
                scale = scale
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
                    onShowMessage("Photo export nahi ho saki. Dobara try karein.")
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
        busyLabel = "Sending..."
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
            .testTag("swipe_camera_preview_editor")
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
                        ColorFilter.colorMatrix(buildComposeColorMatrix(selectedFilter))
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

            // Desi Atmospheric Frame Overlay
            DesiFilterFrameOverlay(filter = selectedFilter)

            // Draggable Stickers Layer (Time, Sukoon Mood, AR stickers)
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
                    if (sticker.isArFace || !sticker.isPill) {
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

        // Top Bar (Retake, Music Pill, @Mention, Aa Caption)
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
                onClick = { if (!isBusy) onRetake() },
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

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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

        // Bottom Controls Dock (Time/Mood stickers, 4 Category Tabs, 25+ Filter/AR Carousel, Visibility + 3 Actions)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f), Color.Black.copy(alpha = 0.94f))
                    )
                )
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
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

            // Category Chips (✨ Beauty, 🎬 Mood, 🐰 Cute AR, 🪔 Desi) + Time/Mood Stickers
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CameraFilterCategory.entries.forEach { cat ->
                    val isCat = selectedCategory == cat
                    Surface(
                        shape = CircleShape,
                        color = if (isCat) Color(0xFF008069) else Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, if (isCat) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .clickable { selectedCategory = cat }
                            .testTag("preview_cat_${cat.id}")
                    ) {
                        Text(
                            text = cat.label,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = if (isCat) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                        )
                    }
                }

                val hasTime = stickers.any { it.id == "time_sticker" }
                val hasMood = stickers.any { it.id == "mood_sticker" }
                Surface(
                    shape = CircleShape,
                    color = if (hasTime) Color(0xFF2563EB) else Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable {
                            toggleSticker(
                                id = "time_sticker",
                                emoji = "🕒",
                                text = "🕒 ${currentFormattedClockSticker()}",
                                isArFace = false,
                                isPill = true,
                                x = 0.5f,
                                y = 0.24f
                            )
                        }
                        .testTag("sticker_chip_time")
                ) {
                    Text("🕒 Time", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
                Surface(
                    shape = CircleShape,
                    color = if (hasMood) Color(0xFF2563EB) else Color.White.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable {
                            toggleSticker(
                                id = "mood_sticker",
                                emoji = "✨",
                                text = SUKOON_MOOD_STICKERS[sukoonMoodIdx],
                                isArFace = false,
                                isPill = true,
                                x = 0.5f,
                                y = 0.70f
                            )
                        }
                        .testTag("sticker_chip_mood")
                ) {
                    Text("✨ Mood", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }

            // Category-filtered Horizontal Lens / AR Sticker Carousel
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedCategory == CameraFilterCategory.CUTE_AR) {
                    ArStickerPreset.entries.forEach { preset ->
                        val active = stickers.any { it.id == preset.id }
                        Surface(
                            shape = CircleShape,
                            color = if (active) Color(0xFF008069) else Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(
                                width = if (active) 1.5.dp else 1.dp,
                                color = if (active) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable {
                                    toggleSticker(
                                        id = preset.id,
                                        emoji = preset.emoji,
                                        text = preset.emoji,
                                        isArFace = true,
                                        isPill = false,
                                        x = preset.defaultX,
                                        y = preset.defaultY,
                                        scale = preset.defaultScale
                                    )
                                }
                                .testTag("sticker_chip_${preset.id}")
                        ) {
                            Text(
                                text = "${preset.emoji} ${preset.label}",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                } else {
                    CameraLensFilter.forCategory(selectedCategory).forEach { lens ->
                        val isSelected = selectedFilter == lens
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) Color.White else Color.White.copy(alpha = 0.14f),
                            border = BorderStroke(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) Color(0xFF26A69A) else Color.White.copy(alpha = 0.25f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .clickable { selectedFilter = lens }
                                .testTag("preview_filter_${lens.id}")
                        ) {
                            Text(
                                text = "${lens.badgeEmoji} ${lens.label}",
                                color = if (isSelected) Color(0xFF0A1412) else Color.White,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }

            // Visibility + Mentions badge row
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
                if (selectedMentionUids.isNotEmpty()) {
                    AssistChip(
                        onClick = { showMentionDialog = true },
                        label = { Text("@${selectedMentionUids.size} tagged", fontSize = 11.sp, color = Color(0xFF80CBC4)) }
                    )
                }
            }

            // 3 Instant Post-Capture Actions: Save to Gallery | Send to Friend | Post to Story
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = { saveToGallery() },
                    enabled = !isBusy,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("camera_action_save_button")
                ) {
                    Icon(Icons.Default.Download, contentDescription = "Save to Gallery", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }

                Button(
                    onClick = {
                        if (acceptedChats.isEmpty()) {
                            onShowMessage("Pehle kisi dost ko follow / accept karein Snap bhejne ke liye.")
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
                    Text("Friend", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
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
