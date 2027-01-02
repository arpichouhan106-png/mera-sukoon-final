package com.example.ui.stories

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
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
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    val imageUrl: String? = null,
    val isAiGenerated: Boolean = false,
    val aiStyleName: String? = null,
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
    val musicShowLyrics: Boolean = false,
    val musicLyricsText: String? = null,
    val musicFontStyle: String = "POETIC_ITALIC",
    val overlayText: String? = null,
    val overlayTextColor: Long = 0xFFFFFFFFL,
    val overlayTextFont: String = "CLASSIC_SANS",
    val overlayTextX: Double = 0.5,
    val overlayTextY: Double = 0.5,
    val caption: String = "",
    val bgStyleIndex: Long = 0L,
    val visibility: String = "EVERYONE",
    val mentionedUserIds: List<String> = emptyList(),
    val mentionedUsernames: List<String> = emptyList(),
    val originalAuthorUsername: String = "",
    val originalAuthorName: String = "",
    val saveToArchive: Boolean = true,
    val closeFriendsOnly: Boolean = false,
    val hiddenFromUserIds: List<String> = emptyList(),
    val allowReplies: String = "EVERYONE",
    val allowShareToStory: Boolean = true,
    val allowShareAsMessage: Boolean = true,
    val overlayTextScale: Double = 1.0,
    val overlayTextRotation: Double = 0.0,
    val overlayTextBgBox: Boolean = false,
    val overlayTextAlign: String = "CENTER",
    val overlayStickersJson: String = "",
    val drawStrokesJson: String = "",
    val captureMode: String = "NORMAL"
)

@OptIn(UnstableApi::class)
@Composable
fun StoryEditorDialog(
    initialMode: String, // "PHOTO" or "VIDEO"
    mediaUri: Uri,
    initialVisibility: String = "EVERYONE",
    availableFriends: List<Pair<String, String>> = emptyList(),
    onSearchUsers: (suspend (String) -> List<Pair<String, String>>)? = null,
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
    var selectedMentionUids by remember { mutableStateOf<List<String>>(emptyList()) }
    val mentionLabelsByUid = remember { mutableStateMapOf<String, String>() }
    LaunchedEffect(availableFriends) {
        availableFriends.forEach { (uid, label) ->
            if (uid.isNotBlank() && label.isNotBlank()) {
                mentionLabelsByUid[uid] = label
            }
        }
    }
    var showMentionPickerDialog by remember { mutableStateOf(false) }
    var selectedMusic by remember { mutableStateOf<StoryMusicSelection?>(null) }
    var showMusicSheet by remember { mutableStateOf(false) }

    // "Aa" Draggable Overlay Text state (live color & stylish font)
    var overlayText by remember { mutableStateOf("") }
    var overlayColor by remember { mutableStateOf(STORY_OVERLAY_COLORS.first().color) }
    var overlayFont by remember { mutableStateOf(StoryOverlayFontStyle.CLASSIC_SANS) }
    var overlayXNorm by remember { mutableFloatStateOf(0.5f) }
    var overlayYNorm by remember { mutableFloatStateOf(0.45f) }
    var showTextOverlayInput by remember { mutableStateOf(false) }
    var showCanvasStyleBar by remember { mutableStateOf(true) }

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
    val editorLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(editorLifecycleOwner, musicPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                musicPlayer.stop()
            }
        }
        editorLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            editorLifecycleOwner.lifecycle.removeObserver(observer)
            musicPlayer.stop()
        }
    }
    LaunchedEffect(Unit) {
        prefetchDefaultItunesSongs()
    }
    LaunchedEffect(selectedMusic, showMusicSheet) {
        val m = selectedMusic
        if (m != null && !showMusicSheet) {
            musicPlayer.start(
                streamUrl = m.streamUrl,
                audioBase64 = m.audioBase64,
                startMs = m.startMs,
                durationMs = m.durationMs.coerceIn(3_000L, MAX_FULL_SONG_DURATION_MS),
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
            // Flexible duration: keep full video length if <= 60s, otherwise default to first 60s
            trimEndMs = meta.durationMs.coerceIn(1_000L, MAX_STORY_VIDEO_DURATION_MS)
            isPreparingMedia = false
        }
    }

    // Video Preview ExoPlayer
    val exoPlayer = remember(initialMode, mediaUri) {
        if (initialMode == "VIDEO") {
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
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, musicPlayer, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                musicPlayer.stop()
                exoPlayer?.playWhenReady = false
                exoPlayer?.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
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

    Dialog(
        onDismissRequest = { if (!isExporting && !isPublishing) onCancel() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogView = LocalView.current
        val density = LocalDensity.current
        var detectedImeBottomPx by remember { mutableIntStateOf(0) }

        DisposableEffect(dialogView) {
            val window = (dialogView as? DialogWindowProvider ?: dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.TRANSPARENT))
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

            val hostActivity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
                .filterIsInstance<ComponentActivity>()
                .firstOrNull()
            val decorView = window?.decorView ?: dialogView
            val activityDecorView = hostActivity?.window?.decorView

            val layoutListener = ViewTreeObserver.OnGlobalLayoutListener {
                val decorH = decorView.height
                val activityH = activityDecorView?.height ?: decorH
                // If the dialog window was already physically shrunk above the IME by the OS, no extra fallback padding is needed
                val dialogAlreadyShrunk = activityH > 0 && decorH > 0 && decorH < activityH - (100 * decorView.resources.displayMetrics.density).toInt()
                if (dialogAlreadyShrunk) {
                    detectedImeBottomPx = 0
                } else {
                    val dialogImePx = ViewCompat.getRootWindowInsets(decorView)
                        ?.getInsets(WindowInsetsCompat.Type.ime())?.bottom ?: 0
                    val activityImePx = activityDecorView?.let {
                        ViewCompat.getRootWindowInsets(it)
                            ?.getInsets(WindowInsetsCompat.Type.ime())?.bottom
                    } ?: 0
                    val rect = Rect()
                    decorView.getWindowVisibleDisplayFrame(rect)
                    val navBarPx = ViewCompat.getRootWindowInsets(decorView)
                        ?.getInsets(WindowInsetsCompat.Type.navigationBars())?.bottom ?: 0
                    val minKeyboardThresholdPx = navBarPx + (80 * decorView.resources.displayMetrics.density).toInt()
                    val frameDiffPx = if (decorH > 0 && rect.bottom in 1 until decorH) {
                        val diff = decorH - rect.bottom
                        if (diff > minKeyboardThresholdPx) diff else 0
                    } else {
                        0
                    }
                    detectedImeBottomPx = maxOf(dialogImePx, activityImePx, frameDiffPx)
                }
            }

            decorView.viewTreeObserver.addOnGlobalLayoutListener(layoutListener)
            activityDecorView?.viewTreeObserver?.addOnGlobalLayoutListener(layoutListener)
            onDispose {
                decorView.viewTreeObserver.removeOnGlobalLayoutListener(layoutListener)
                activityDecorView?.viewTreeObserver?.removeOnGlobalLayoutListener(layoutListener)
            }
        }

        val composeImeBottomPx = WindowInsets.ime.getBottom(density)
        val composeNavBottomPx = WindowInsets.navigationBars.getBottom(density)
        val extraImeFallbackPx = (detectedImeBottomPx - maxOf(composeImeBottomPx, composeNavBottomPx)).coerceAtLeast(0)
        val extraImeFallbackDp = with(density) { extraImeFallbackPx.toDp() }
        val isImeOpen = composeImeBottomPx > composeNavBottomPx || extraImeFallbackPx > 0

        Box(modifier = Modifier.fillMaxSize()) {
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
                // 3. Dedicated Scaffold Bottom Bar (lifts smoothly right above the IME keyboard when typing)
                Surface(
                    color = Color(0xFF0F151A),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(bottom = extraImeFallbackDp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .padding(bottom = if (isImeOpen) 8.dp else 24.dp),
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showMentionPickerDialog = true },
                                shape = RoundedCornerShape(20.dp),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (selectedMentionUids.isNotEmpty()) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.35f)
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    containerColor = if (selectedMentionUids.isNotEmpty()) Color(0xFF008069).copy(alpha = 0.38f) else Color.White.copy(alpha = 0.08f),
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("story_open_mention_picker_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AlternateEmail,
                                    contentDescription = "Mention Friends",
                                    tint = Color(0xFF80CBC4),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = if (selectedMentionUids.isEmpty()) {
                                        "Mention Friends"
                                    } else {
                                        "Mentioned (${selectedMentionUids.size})"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }

                            selectedMentionUids.forEach { mentionUid ->
                                val rawLabel = mentionLabelsByUid[mentionUid] ?: mentionUid
                                val shortName = rawLabel.substringBefore(" (").ifBlank { rawLabel }
                                InputChip(
                                    selected = true,
                                    onClick = { selectedMentionUids = selectedMentionUids - mentionUid },
                                    label = {
                                        Text(
                                            text = "@$shortName",
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove mention",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("story_mention_selected_chip_$mentionUid")
                                )
                            }
                        }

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
                                                        musicShowLyrics = selectedMusic?.showLyrics ?: false,
                                                        musicLyricsText = selectedMusic?.lyricsText,
                                                        musicFontStyle = selectedMusic?.fontStyle ?: "POETIC_ITALIC",
                                                        overlayText = overlayText.takeIf { it.isNotBlank() },
                                                        overlayTextColor = overlayColor.toArgb().toLong() and 0xFFFFFFFFL,
                                                        overlayTextFont = overlayFont.id,
                                                        overlayTextX = overlayXNorm.toDouble(),
                                                        overlayTextY = overlayYNorm.toDouble(),
                                                        caption = caption,
                                                        visibility = visibility,
                                                        mentionedUserIds = selectedMentionUids,
                                                        mentionedUsernames = selectedMentionUids.mapNotNull { uid ->
                                                            val lbl = mentionLabelsByUid[uid].orEmpty()
                                                            val inParens = lbl.substringAfter("(@", "").substringBefore(")", "")
                                                            inParens.ifBlank { lbl.substringBefore(" (").removePrefix("@").trim() }.takeIf { it.isNotBlank() }
                                                        }.distinct()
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
                                                onError("Video compress nahi ho saki (max 60s). Kripya chhoti clip chunein.")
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
                                                        musicShowLyrics = selectedMusic?.showLyrics ?: false,
                                                        musicLyricsText = selectedMusic?.lyricsText,
                                                        musicFontStyle = selectedMusic?.fontStyle ?: "POETIC_ITALIC",
                                                        overlayText = overlayText.takeIf { it.isNotBlank() },
                                                        overlayTextColor = overlayColor.toArgb().toLong() and 0xFFFFFFFFL,
                                                        overlayTextFont = overlayFont.id,
                                                        overlayTextX = overlayXNorm.toDouble(),
                                                        overlayTextY = overlayYNorm.toDouble(),
                                                        caption = caption,
                                                        visibility = visibility,
                                                        mentionedUserIds = selectedMentionUids,
                                                        mentionedUsernames = selectedMentionUids.mapNotNull { uid ->
                                                            val lbl = mentionLabelsByUid[uid].orEmpty()
                                                            val inParens = lbl.substringAfter("(@", "").substringBefore(")", "")
                                                            inParens.ifBlank { lbl.substringBefore(" (").removePrefix("@").trim() }.takeIf { it.isNotBlank() }
                                                        }.distinct()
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
                                    Text(com.example.data.LocalAppStrings.current.shareLabel, fontWeight = FontWeight.Bold, maxLines = 1)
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
                            .clickable {
                                showCanvasStyleBar = true
                                showTextOverlayInput = true
                            }
                            .background(overlayFont.backdropColorFor(overlayColor), RoundedCornerShape(12.dp))
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = overlayText,
                            style = overlayFont.buildTextStyle(
                                textColor = overlayColor,
                                fontSize = 24.sp
                            )
                        )
                    }
                }

                // Optional Synced Music Lyrics Preview when Show Lyrics is On
                val activeMusic = selectedMusic
                if (activeMusic != null && activeMusic.showLyrics && !activeMusic.lyricsText.isNullOrBlank()) {
                    val lyricFont = MusicLyricFontStyle.fromId(activeMusic.fontStyle)
                    Surface(
                        color = Color.Black.copy(alpha = 0.56f),
                        shape = RoundedCornerShape(16.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp, vertical = 18.dp)
                            .testTag("story_editor_lyrics_preview")
                    ) {
                        Text(
                            text = activeMusic.lyricsText,
                            style = lyricFont.toTextStyle(16f),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }

                // Live Quick Font & Color Style Toolbar right on the canvas whenever overlay text is placed
                if (overlayText.isNotBlank() && showCanvasStyleBar && !showTextOverlayInput && !isImeOpen) {
                    Surface(
                        color = Color(0xFF10181F).copy(alpha = 0.86f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 10.dp)
                            .testTag("story_canvas_text_style_bar")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Text Style & Color",
                                    color = Color.White.copy(alpha = 0.88f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "Edit Text",
                                        color = Color(0xFF80CBC4),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier
                                            .clickable { showTextOverlayInput = true }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                    Text(
                                        text = "Hide",
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontSize = 11.sp,
                                        modifier = Modifier
                                            .clickable { showCanvasStyleBar = false }
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            StoryTextStyleControls(
                                selectedFont = overlayFont,
                                selectedColor = overlayColor,
                                onSelectFont = { overlayFont = it },
                                onSelectColor = { overlayColor = it }
                            )
                        }
                    }
                }
            }
        }

            // Translucent Full-Screen "T / Aa" Text Overlay Editor (live color & font preview directly over canvas)
            if (showTextOverlayInput) {
                BackHandler {
                    overlayText = overlayText.trim()
                    showTextOverlayInput = false
                }
                val focusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    runCatching { focusRequester.requestFocus() }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.62f))
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(bottom = extraImeFallbackDp)
                        .testTag("story_text_overlay_live_editor")
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Top bar: Remove / Cancel & Done
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (overlayText.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        overlayText = ""
                                        showTextOverlayInput = false
                                    },
                                    modifier = Modifier.testTag("story_overlay_remove_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Remove Text",
                                        tint = Color(0xFFFF8A80),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Remove", color = Color(0xFFFF8A80), fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                TextButton(
                                    onClick = { showTextOverlayInput = false },
                                    modifier = Modifier.testTag("story_overlay_cancel_button")
                                ) {
                                    Text(com.example.data.LocalAppStrings.current.cancelLabel, color = Color.White.copy(alpha = 0.85f))
                                }
                            }

                            Button(
                                onClick = {
                                    overlayText = overlayText.trim()
                                    showCanvasStyleBar = true
                                    showTextOverlayInput = false
                                },
                                shape = RoundedCornerShape(20.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF008069),
                                    contentColor = Color.White
                                ),
                                modifier = Modifier.testTag("story_overlay_done_button")
                            ) {
                                Text("Done", fontWeight = FontWeight.Bold)
                            }
                        }

                        // Center live styled BasicTextField directly over the canvas
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            val liveStyle = overlayFont.buildTextStyle(
                                textColor = overlayColor,
                                fontSize = 28.sp
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        color = if (overlayText.isNotBlank()) overlayFont.backdropColorFor(overlayColor) else Color.Transparent,
                                        shape = RoundedCornerShape(14.dp)
                                    )
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (overlayText.isEmpty()) {
                                    Text(
                                        text = "Apne dil ki baat likhein...",
                                        style = liveStyle.copy(
                                            color = overlayColor.copy(alpha = 0.52f)
                                        )
                                    )
                                }
                                BasicTextField(
                                    value = overlayText,
                                    onValueChange = { if (it.length <= 160) overlayText = it },
                                    textStyle = liveStyle,
                                    cursorBrush = SolidColor(overlayColor),
                                    maxLines = 5,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(focusRequester)
                                        .testTag("story_overlay_text_field")
                                )
                            }
                        }

                        // Bottom Font & Color Picker Dock right above the keyboard
                        Surface(
                            color = Color(0xFF0F151A).copy(alpha = 0.92f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                StoryTextStyleControls(
                                    selectedFont = overlayFont,
                                    selectedColor = overlayColor,
                                    onSelectFont = { overlayFont = it },
                                    onSelectColor = { overlayColor = it }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMentionPickerDialog) {
        var mentionSearchQuery by remember { mutableStateOf("") }
        var remoteResults by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
        var isSearchingRemote by remember { mutableStateOf(false) }

        LaunchedEffect(mentionSearchQuery, onSearchUsers) {
            val q = mentionSearchQuery.trim()
            if (q.isEmpty() || onSearchUsers == null) {
                remoteResults = emptyList()
                isSearchingRemote = false
                return@LaunchedEffect
            }
            kotlinx.coroutines.delay(250L)
            isSearchingRemote = true
            val found = runCatching { onSearchUsers(q) }.getOrDefault(emptyList())
            found.forEach { (uid, label) ->
                if (uid.isNotBlank() && label.isNotBlank()) mentionLabelsByUid[uid] = label
            }
            remoteResults = found
            isSearchingRemote = false
        }

        val filteredFriends = remember(availableFriends, remoteResults, mentionSearchQuery) {
            val q = mentionSearchQuery.trim().lowercase()
            val localMatches = if (q.isEmpty()) availableFriends
            else availableFriends.filter { (uid, label) ->
                label.lowercase().contains(q) || uid.lowercase().contains(q)
            }
            (localMatches + remoteResults).distinctBy { it.first }
        }
        AlertDialog(
            onDismissRequest = { showMentionPickerDialog = false },
            title = {
                Text(
                    text = "@ Mention Friends & Users",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("story_mention_picker_dialog"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = mentionSearchQuery,
                        onValueChange = { mentionSearchQuery = it },
                        placeholder = { Text("Search name or @username...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (isSearchingRemote) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else if (mentionSearchQuery.isNotEmpty()) {
                                IconButton(onClick = { mentionSearchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("story_mention_search_input")
                    )

                    if (filteredFriends.isEmpty() && !isSearchingRemote) {
                        Text(
                            text = if (mentionSearchQuery.isBlank()) {
                                "Upar name ya @username type karke kisi bhi user ko mention karein."
                            } else {
                                "Koi matching user nahi mila."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    } else if (filteredFriends.isNotEmpty()) {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(filteredFriends, key = { it.first }) { (friendUid, friendLabel) ->
                                val isMentioned = friendUid in selectedMentionUids
                                Surface(
                                    onClick = {
                                        mentionLabelsByUid[friendUid] = friendLabel
                                        selectedMentionUids = if (isMentioned) {
                                            selectedMentionUids - friendUid
                                        } else {
                                            selectedMentionUids + friendUid
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isMentioned) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("story_mention_row_$friendUid")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = isMentioned,
                                            onCheckedChange = null
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = friendLabel,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = if (isMentioned) FontWeight.Bold else FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showMentionPickerDialog = false },
                    modifier = Modifier.testTag("story_mention_picker_done_button")
                ) {
                    Text(
                        text = if (selectedMentionUids.isEmpty()) "Done" else "Done (${selectedMentionUids.size})",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                if (selectedMentionUids.isNotEmpty()) {
                    TextButton(onClick = { selectedMentionUids = emptyList() }) {
                        Text("Clear All")
                    }
                } else {
                    TextButton(onClick = { showMentionPickerDialog = false }) {
                        Text("Close")
                    }
                }
            }
        )
    }
}

@Composable
private fun StoryTextStyleControls(
    selectedFont: StoryOverlayFontStyle,
    selectedColor: Color,
    onSelectFont: (StoryOverlayFontStyle) -> Unit,
    onSelectColor: (Color) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1. Stylish Font Selector row above the colors (6 distinct font styles)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("story_overlay_font_selector"),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StoryOverlayFontStyle.entries.forEach { fontOption ->
                val isSelected = selectedFont == fontOption
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (isSelected) Color(0xFF008069) else Color.White.copy(alpha = 0.12f),
                    border = androidx.compose.foundation.BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelectFont(fontOption) }
                        .testTag("story_font_${fontOption.id}")
                ) {
                    Text(
                        text = fontOption.label,
                        color = Color.White,
                        fontFamily = fontOption.fontFamily,
                        fontWeight = fontOption.fontWeight,
                        fontStyle = fontOption.fontStyle,
                        fontSize = 13.sp,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // 2. Text Color Picker row (8 swatches: White, Black, Pink, Gold, Teal, Red, Purple, Sky Blue)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .testTag("story_overlay_color_picker"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            STORY_OVERLAY_COLORS.forEach { swatch ->
                val isSelected = selectedColor == swatch.color
                val checkTint = if (swatch.color.luminance() > 0.55f) Color.Black else Color.White
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(swatch.color)
                        .border(
                            width = if (isSelected) 3.dp else 1.5.dp,
                            color = if (isSelected) Color(0xFF26A69A) else Color.White.copy(alpha = 0.55f),
                            shape = CircleShape
                        )
                        .clickable { onSelectColor(swatch.color) }
                        .testTag("story_color_${swatch.id}"),
                    contentAlignment = Alignment.Center
                ) {
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "${swatch.label} selected",
                            tint = checkTint,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
