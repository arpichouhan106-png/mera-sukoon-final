package com.example.ui.stories

import android.graphics.Bitmap
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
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
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

data class StoryPublishRequest(
    val storyType: String,
    val imageBase64: String? = null,
    val videoBase64: String? = null,
    val videoChunks: List<String> = emptyList(),
    val videoDurationMs: Long = 0L,
    val musicTitle: String? = null,
    val musicArtist: String? = null,
    val musicCoverUrl: String? = null,
    val musicUrl: String? = null,
    val musicAudioBase64: String? = null,
    val musicStartMs: Long = 0L,
    val musicDurationMs: Long = 0L,
    val overlayText: String? = null,
    val overlayTextColor: Long = 0xFFFFFFFFL,
    val overlayTextX: Double = 0.5,
    val overlayTextY: Double = 0.5,
    val caption: String = "",
    val bgStyleIndex: Long = 0L,
    val visibility: String = "EVERYONE"
)

private val OVERLAY_TEXT_COLORS = listOf(
    Color.White,
    Color(0xFFFFD54F),
    Color(0xFF80CBC4),
    Color(0xFFFF8A80),
    Color(0xFF82B1FF),
    Color(0xFFFFAB40),
    Color(0xFF212121)
)

@OptIn(UnstableApi::class)
@Composable
fun StoryEditorDialog(
    initialMode: String, // "PHOTO" or "VIDEO"
    mediaUri: Uri,
    initialVisibility: String = "EVERYONE",
    isPublishing: Boolean = false,
    onCancel: () -> Unit,
    onShare: (StoryPublishRequest) -> Unit,
    onError: (String) -> Unit
) {
    BackHandler { if (!isPublishing) onCancel() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var caption by remember { mutableStateOf("") }
    var visibility by remember { mutableStateOf(initialVisibility) }
    var selectedMusic by remember { mutableStateOf<StoryMusicSelection?>(null) }
    var showMusicSheet by remember { mutableStateOf(false) }

    // "Aa" Draggable Overlay Text state
    var overlayText by remember { mutableStateOf("") }
    var overlayColor by remember { mutableStateOf(Color.White) }
    var overlayXNorm by remember { mutableFloatStateOf(0.5f) }
    var overlayYNorm by remember { mutableFloatStateOf(0.45f) }
    var showTextOverlayInput by remember { mutableStateOf(false) }

    // Photo state
    var loadedPhoto by remember(mediaUri) { mutableStateOf<Bitmap?>(null) }
    var photoScale by remember(mediaUri) { mutableFloatStateOf(1f) }
    var photoPanX by remember(mediaUri) { mutableFloatStateOf(0f) }
    var photoPanY by remember(mediaUri) { mutableFloatStateOf(0f) }
    var editorViewportW by remember { mutableFloatStateOf(0f) }
    var editorViewportH by remember { mutableFloatStateOf(0f) }

    // Video state
    var videoMeta by remember(mediaUri) { mutableStateOf<VideoMetaInfo?>(null) }
    var trimStartMs by remember(mediaUri) { mutableLongStateOf(0L) }
    var trimEndMs by remember(mediaUri) { mutableLongStateOf(10_000L) }
    var muteVideoAudio by remember { mutableStateOf(false) }

    var isPreparingMedia by remember(mediaUri) { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }

    // Background audio playback in editor when Music (🎵) is attached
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
            if (initialMode == "VIDEO") {
                muteVideoAudio = true
            }
        } else {
            musicPlayer.stop()
        }
    }

    // Load photo bitmap OR video metadata
    LaunchedEffect(initialMode, mediaUri) {
        isPreparingMedia = true
        if (initialMode == "PHOTO") {
            val bmp = loadFullHdStoryBitmap(context, mediaUri)
            loadedPhoto = bmp
            isPreparingMedia = false
            if (bmp == null) {
                onError("Photo load nahi ho saki. Kripya doosri photo chunein.")
                onCancel()
            }
        } else {
            val meta = inspectVideoMetadata(context, mediaUri)
            videoMeta = meta
            trimStartMs = 0L
            // Flexible duration: keep full video length if <= 30s, otherwise default to first 30s
            trimEndMs = meta.durationMs.coerceIn(1_000L, MAX_STORY_VIDEO_DURATION_MS)
            isPreparingMedia = false
        }
    }

    // Video Preview ExoPlayer
    val exoPlayer = remember(initialMode, mediaUri) {
        if (initialMode == "VIDEO") {
            ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(mediaUri))
                repeatMode = Player.REPEAT_MODE_ONE
                playWhenReady = true
                prepare()
            }
        } else null
    }
    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer?.release()
        }
    }
    LaunchedEffect(exoPlayer, muteVideoAudio) {
        exoPlayer?.volume = if (muteVideoAudio) 0f else 1f
    }
    // Enforce trimmed window loop during video preview
    LaunchedEffect(exoPlayer, trimStartMs, trimEndMs) {
        val player = exoPlayer ?: return@LaunchedEffect
        player.seekTo(trimStartMs)
        while (true) {
            delay(180L)
            if (player.isPlaying) {
                val pos = player.currentPosition
                if (pos < trimStartMs || pos >= trimEndMs) {
                    player.seekTo(trimStartMs)
                }
            }
        }
    }

    if (showMusicSheet) {
        StoryMusicPickerSheet(
            currentSelection = selectedMusic,
            onSelectMusic = { chosen ->
                selectedMusic = chosen
            },
            onDismiss = { showMusicSheet = false }
        )
    }

    if (showTextOverlayInput) {
        var draftText by remember { mutableStateOf(overlayText) }
        var draftColor by remember { mutableStateOf(overlayColor) }
        AlertDialog(
            onDismissRequest = { showTextOverlayInput = false },
            title = { Text("Add Story Text (Aa)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = draftText,
                        onValueChange = { if (it.length <= 160) draftText = it },
                        placeholder = { Text("Write text on your story...") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OVERLAY_TEXT_COLORS.forEach { c ->
                            Box(
                                modifier = Modifier
                                    .size(30.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (draftColor == c) 3.dp else 1.dp,
                                        color = if (draftColor == c) MaterialTheme.colorScheme.primary else Color.Gray,
                                        shape = CircleShape
                                    )
                                    .clickable { draftColor = c }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        overlayText = draftText.trim()
                        overlayColor = draftColor
                        showTextOverlayInput = false
                    }
                ) {
                    Text("Done")
                }
            },
            dismissButton = {
                if (overlayText.isNotBlank()) {
                    TextButton(
                        onClick = {
                            overlayText = ""
                            showTextOverlayInput = false
                        }
                    ) {
                        Text("Remove Text", color = MaterialTheme.colorScheme.error)
                    }
                } else {
                    TextButton(onClick = { showTextOverlayInput = false }) { Text("Cancel") }
                }
            }
        )
    }

    Dialog(
        onDismissRequest = { if (!isExporting && !isPublishing) onCancel() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
                @Suppress("DEPRECATION")
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                ViewCompat.requestApplyInsets(dialogView)
            }
        }
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag("story_full_editor_screen"),
            containerColor = Color(0xFF0A0E12),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                // 1. Top Action Bar (Close, Music, Mute, Aa Text) - never overlaps canvas or status bar
                Surface(
                    color = Color(0xFF0F151A),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { if (!isExporting && !isPublishing) onCancel() },
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.12f))
                                .testTag("story_editor_cancel_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close Editor", tint = Color.White)
                        }

                        // Music Picker Chip (🎵)
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = if (selectedMusic != null) Color(0xFF008069) else Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .weight(1f, fill = false)
                                .padding(horizontal = 8.dp)
                                .clickable { showMusicSheet = true }
                                .testTag("story_editor_music_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = selectedMusic?.let {
                                        "${it.title} (${formatMusicTime(it.startMs)}–${formatMusicTime(it.startMs + it.durationMs)})"
                                    } ?: "Add Music 🎵",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (initialMode == "VIDEO") {
                                IconButton(
                                    onClick = { muteVideoAudio = !muteVideoAudio },
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.12f))
                                        .testTag("story_editor_mute_video_button")
                                ) {
                                    Icon(
                                        imageVector = if (muteVideoAudio) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                        contentDescription = if (muteVideoAudio) "Unmute Video" else "Mute Video",
                                        tint = Color.White
                                    )
                                }
                            }

                            IconButton(
                                onClick = { showTextOverlayInput = true },
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                                    .testTag("story_editor_add_text_button")
                            ) {
                                Icon(Icons.Default.Title, contentDescription = "Add Text Aa", tint = Color.White)
                            }
                        }
                    }
                }
            },
            bottomBar = {
                // 3. Dedicated Scaffold Bottom Bar (safely above navigation bar & IME keyboard with 24.dp breathing room)
                Surface(
                    color = Color(0xFF0F151A),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .padding(bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (initialMode == "VIDEO" && videoMeta != null) {
                            val totalDurationMs = videoMeta!!.durationMs.coerceAtLeast(1_000L)
                            val clipLenSec = ((trimEndMs - trimStartMs) / 1000f)
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color(0xFF1F2C34).copy(alpha = 0.92f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (totalDurationMs <= MAX_STORY_VIDEO_DURATION_MS) {
                                                "Full Video: ${String.format("%.1f", clipLenSec)}s (Max 30s)"
                                            } else {
                                                "Trim Segment: ${trimStartMs / 1000}s – ${trimEndMs / 1000}s (${clipLenSec.roundToInt()}s / 30s)"
                                            },
                                            color = Color(0xFF80CBC4),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (totalDurationMs > 2_000L) {
                                        RangeSlider(
                                            value = trimStartMs.toFloat()..trimEndMs.toFloat(),
                                            onValueChange = { range ->
                                                val s = range.start.toLong().coerceIn(0L, totalDurationMs - 1_000L)
                                                var e = range.endInclusive.toLong().coerceIn(s + 1_000L, totalDurationMs)
                                                if (e - s > MAX_STORY_VIDEO_DURATION_MS) {
                                                    e = (s + MAX_STORY_VIDEO_DURATION_MS).coerceAtMost(totalDurationMs)
                                                }
                                                trimStartMs = s
                                                trimEndMs = e
                                            },
                                            valueRange = 0f..totalDurationMs.toFloat(),
                                            modifier = Modifier.height(34.dp)
                                        )
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = caption,
                            onValueChange = { if (it.length <= 280) caption = it },
                            placeholder = { Text("Add a caption...", color = Color.White.copy(alpha = 0.6f)) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color(0xFF26A69A),
                                unfocusedBorderColor = Color.White.copy(alpha = 0.35f),
                                cursorColor = Color.White
                            ),
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("story_editor_caption_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FilterChip(
                                    selected = visibility == "EVERYONE",
                                    onClick = { visibility = "EVERYONE" },
                                    leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Everyone", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                )
                                FilterChip(
                                    selected = visibility == "FOLLOWERS",
                                    onClick = { visibility = "FOLLOWERS" },
                                    leadingIcon = { Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Followers", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    if (isExporting || isPublishing || isPreparingMedia) return@Button
                                    isExporting = true
                                    scope.launch {
                                        if (initialMode == "PHOTO") {
                                            val encoded = compressFullHdStoryPhotoToBase64(
                                                context = context,
                                                uri = mediaUri,
                                                photoScale = photoScale,
                                                photoPanX = photoPanX,
                                                photoPanY = photoPanY,
                                                viewportWidthPx = editorViewportW,
                                                viewportHeightPx = editorViewportH
                                            )
                                            isExporting = false
                                            if (encoded == null) {
                                                onError("Full HD photo prepare nahi ho saki. Kripya doosri photo chunein.")
                                            } else {
                                                musicPlayer.stop()
                                                onShare(
                                                    StoryPublishRequest(
                                                        storyType = "PHOTO",
                                                        imageBase64 = encoded,
                                                        musicTitle = selectedMusic?.title,
                                                        musicArtist = selectedMusic?.artist,
                                                        musicCoverUrl = selectedMusic?.coverUrl,
                                                        musicUrl = selectedMusic?.streamUrl,
                                                        musicAudioBase64 = selectedMusic?.audioBase64,
                                                        musicStartMs = selectedMusic?.startMs ?: 0L,
                                                        musicDurationMs = selectedMusic?.durationMs ?: 0L,
                                                        overlayText = overlayText.takeIf { it.isNotBlank() },
                                                        overlayTextColor = overlayColor.toArgb().toLong() and 0xFFFFFFFFL,
                                                        overlayTextX = overlayXNorm.toDouble(),
                                                        overlayTextY = overlayYNorm.toDouble(),
                                                        caption = caption,
                                                        visibility = visibility
                                                    )
                                                )
                                            }
                                        } else {
                                            exoPlayer?.pause()
                                            val result = trimAndCompressStoryVideo(
                                                context = context,
                                                sourceUri = mediaUri,
                                                startMs = trimStartMs,
                                                endMs = trimEndMs,
                                                muteOriginalAudio = muteVideoAudio
                                            )
                                            isExporting = false
                                            if (result == null) {
                                                onError("Video compress nahi ho saki (max 30s). Kripya chhoti clip chunein.")
                                            } else {
                                                musicPlayer.stop()
                                                onShare(
                                                    StoryPublishRequest(
                                                        storyType = "VIDEO",
                                                        videoBase64 = result.inlineBase64,
                                                        videoChunks = result.chunks,
                                                        videoDurationMs = result.durationMs,
                                                        musicTitle = selectedMusic?.title,
                                                        musicArtist = selectedMusic?.artist,
                                                        musicCoverUrl = selectedMusic?.coverUrl,
                                                        musicUrl = selectedMusic?.streamUrl,
                                                        musicAudioBase64 = selectedMusic?.audioBase64,
                                                        musicStartMs = selectedMusic?.startMs ?: 0L,
                                                        musicDurationMs = selectedMusic?.durationMs ?: 0L,
                                                        overlayText = overlayText.takeIf { it.isNotBlank() },
                                                        overlayTextColor = overlayColor.toArgb().toLong() and 0xFFFFFFFFL,
                                                        overlayTextX = overlayXNorm.toDouble(),
                                                        overlayTextY = overlayYNorm.toDouble(),
                                                        caption = caption,
                                                        visibility = visibility
                                                    )
                                                )
                                            }
                                        }
                                    }
                                },
                                enabled = !isPreparingMedia && !isExporting && !isPublishing,
                                shape = RoundedCornerShape(22.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF008069),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("story_editor_share_button")
                            ) {
                                if (isExporting || isPublishing) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (initialMode == "VIDEO") "Wait..." else "Saving...",
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                } else {
                                    Text("Share", fontWeight = FontWeight.Bold, maxLines = 1)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            // 2. Center Interactive Canvas (Photo or Video) strictly bounded inside Scaffold innerPadding
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                val canvasWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val canvasHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
                SideEffect {
                    editorViewportW = canvasWidthPx
                    editorViewportH = canvasHeightPx
                }

                if (isPreparingMedia) {
                    CircularProgressIndicator(color = Color(0xFF26A69A))
                } else if (initialMode == "PHOTO") {
                    val bmp = loadedPhoto
                    if (bmp != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(bmp) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        val nextScale = (photoScale * zoom).coerceIn(1f, 4f)
                                        photoScale = nextScale
                                        if (nextScale <= 1.02f) {
                                            photoPanX = 0f
                                            photoPanY = 0f
                                        } else {
                                            photoPanX = (photoPanX + pan.x).coerceIn(-450f, 450f)
                                            photoPanY = (photoPanY + pan.y).coerceIn(-650f, 650f)
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Photo Story Editor Preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        scaleX = photoScale
                                        scaleY = photoScale
                                        translationX = photoPanX
                                        translationY = photoPanY
                                    }
                            )
                        }
                    }
                } else if (exoPlayer != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = exoPlayer
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            }
                        },
                        update = { view ->
                            if (view.player !== exoPlayer) view.player = exoPlayer
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                }

                // Draggable "Aa" Overlay Text
                if (overlayText.isNotBlank()) {
                    val posX = (overlayXNorm * canvasWidthPx).roundToInt()
                    val posY = (overlayYNorm * canvasHeightPx).roundToInt()
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset { IntOffset((posX - 110).coerceIn(16, (canvasWidthPx - 140).toInt().coerceAtLeast(16)), (posY - 28).coerceIn(16, (canvasHeightPx - 80).toInt().coerceAtLeast(16))) }
                            .pointerInput(canvasWidthPx, canvasHeightPx) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    overlayXNorm = (overlayXNorm + dragAmount.x / canvasWidthPx).coerceIn(0.08f, 0.92f)
                                    overlayYNorm = (overlayYNorm + dragAmount.y / canvasHeightPx).coerceIn(0.10f, 0.88f)
                                }
                            }
                            .clickable { showTextOverlayInput = true }
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = overlayText,
                            color = overlayColor,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.ExtraBold,
                            textAlign = TextAlign.Center,
                            style = TextStyle(
                                shadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.7f),
                                    offset = Offset(1f, 2f),
                                    blurRadius = 6f
                                )
                            )
                        )
                    }
                }
            }
        }
    }
}
