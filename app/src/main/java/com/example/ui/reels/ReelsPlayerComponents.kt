package com.example.ui.reels

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.data.REEL_REASON_COPYRIGHT
import com.example.data.REEL_REPORT_REASONS
import com.example.data.ReelComment
import com.example.data.ReelItem
import com.example.data.formatChatClockTime
import com.example.data.formatChatDateLabel
import com.example.ui.components.AvatarBadge
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsFeedView(
    reels: List<ReelItem>,
    likedReelIds: Set<String>,
    isOwner: Boolean,
    isGuestMode: Boolean,
    initialReelId: String? = null,
    showBackButton: Boolean = false,
    onBack: (() -> Unit)? = null,
    onOpenUpload: () -> Unit,
    onOpenStoryCamera: () -> Unit = {},
    onOpenCreatorProfile: (String) -> Unit,
    onOpenAdminReview: () -> Unit = {},
    onToggleLike: (ReelItem) -> Unit,
    observeComments: (String) -> Flow<List<ReelComment>>,
    onPostComment: (reelId: String, text: String, onDone: (Boolean) -> Unit) -> Unit,
    onSubmitReport: (reelId: String, reason: String, note: String) -> Unit,
    onRequireGoogleLogin: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isLifecycleResumed by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }

    var activeCommentReel by remember { mutableStateOf<ReelItem?>(null) }
    var activeReportReel by remember { mutableStateOf<ReelItem?>(null) }
    var activeHashtagFilter by remember { mutableStateOf<String?>(null) }

    val displayedReels = remember(reels, activeHashtagFilter) {
        if (activeHashtagFilter.isNullOrBlank()) {
            reels
        } else {
            val tag = activeHashtagFilter!!.trim().lowercase()
            reels.filter { r ->
                r.hashtags.any { it.trim().lowercase() == tag } ||
                    r.caption.contains(tag, ignoreCase = true)
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleResumed = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isLifecycleResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val initialPage = remember(displayedReels, initialReelId) {
        if (initialReelId.isNullOrBlank()) 0
        else displayedReels.indexOfFirst { it.id == initialReelId }.coerceAtLeast(0)
    }

    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { displayedReels.size }
    )

    var swipeDragX by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(isGuestMode) {
                detectHorizontalDragGestures(
                    onDragStart = { swipeDragX = 0f },
                    onHorizontalDrag = { change, dragAmount ->
                        if (dragAmount > 0f || swipeDragX > 0f) {
                            val next = (swipeDragX + dragAmount).coerceIn(0f, 320f)
                            if (next > 0f) {
                                change.consume()
                                swipeDragX = next
                            }
                        }
                    },
                    onDragEnd = {
                        if (swipeDragX >= 80f) {
                            swipeDragX = 0f
                            if (isGuestMode) onRequireGoogleLogin() else onOpenStoryCamera()
                        } else {
                            swipeDragX = 0f
                        }
                    },
                    onDragCancel = { swipeDragX = 0f }
                )
            }
            .testTag("reels_feed_root")
    ) {
        if (reels.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier.size(84.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = Color(0xFF8EF5C7),
                            modifier = Modifier.size(40.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Abhi koi Reel live nahi hai",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Pehli 1–60 second ki original Reel share karke community ko inspire karein!",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = {
                        if (isGuestMode) onRequireGoogleLogin() else onOpenUpload()
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7C61)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("reels_empty_upload_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Upload First Reel", fontWeight = FontWeight.Bold)
                }
            }
        } else {
            VerticalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("reels_vertical_pager")
            ) { page ->
                val reel = displayedReels[page]
                val isSettledActive = pagerState.settledPage == page &&
                    isLifecycleResumed &&
                    activeCommentReel == null &&
                    activeReportReel == null
                val isLiked = reel.id in likedReelIds

                ReelVideoPage(
                    reel = reel,
                    isActive = isSettledActive,
                    isMuted = isMuted,
                    isLiked = isLiked,
                    onToggleMute = { isMuted = !isMuted },
                    onOpenCreatorProfile = { onOpenCreatorProfile(reel.creatorId) },
                    onToggleLike = {
                        if (isGuestMode) onRequireGoogleLogin() else onToggleLike(reel)
                    },
                    onOpenComments = { activeCommentReel = reel },
                    onFilterHashtag = { tag -> activeHashtagFilter = tag },
                    onShare = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, buildReelShareText(reel))
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Reel"))
                    },
                    onOpenReport = {
                        if (isGuestMode) onRequireGoogleLogin() else activeReportReel = reel
                    }
                )
            }
        }

        // Active Hashtag Filter Pill
        activeHashtagFilter?.let { filterTag ->
            Surface(
                onClick = { activeHashtagFilter = null },
                shape = RoundedCornerShape(50),
                color = Color(0xFF0E7C61).copy(alpha = 0.94f),
                border = BorderStroke(1.dp, Color(0xFF8EF5C7)),
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 56.dp)
                    .align(Alignment.TopCenter)
                    .testTag("reels_active_hashtag_filter_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Tag: $filterTag",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear tag filter",
                        tint = Color.White,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Translucent Top Overlay Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (showBackButton && onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .background(Color.Black.copy(alpha = 0.42f), CircleShape)
                            .testTag("reels_player_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = "Reels",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isOwner) {
                    Surface(
                        onClick = onOpenAdminReview,
                        shape = RoundedCornerShape(18.dp),
                        color = Color(0xFFFFB300).copy(alpha = 0.90f),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("reels_admin_review_shortcut")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Admin Review",
                                tint = Color.Black,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Review",
                                color = Color.Black,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Surface(
                    onClick = {
                        if (isGuestMode) onRequireGoogleLogin() else onOpenStoryCamera()
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = Color.White.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reels_top_story_camera_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = "Story Camera",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Story",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Surface(
                    onClick = {
                        if (isGuestMode) onRequireGoogleLogin() else onOpenUpload()
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0E7C61).copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, Color(0xFF8EF5C7).copy(alpha = 0.55f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("reels_top_upload_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Upload Reel",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Upload",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    activeCommentReel?.let { targetReel ->
        ReelCommentsBottomSheet(
            reel = targetReel,
            isGuestMode = isGuestMode,
            observeComments = observeComments,
            onPostComment = { text, onDone ->
                onPostComment(targetReel.id, text, onDone)
            },
            onRequireGoogleLogin = onRequireGoogleLogin,
            onDismiss = { activeCommentReel = null }
        )
    }

    activeReportReel?.let { targetReel ->
        ReelReportBottomSheet(
            reel = targetReel,
            onSubmit = { reason, note ->
                onSubmitReport(targetReel.id, reason, note)
                activeReportReel = null
            },
            onDismiss = { activeReportReel = null }
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun ReelVideoPage(
    reel: ReelItem,
    isActive: Boolean,
    isMuted: Boolean,
    isLiked: Boolean,
    onToggleMute: () -> Unit,
    onOpenCreatorProfile: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onFilterHashtag: (String) -> Unit = {},
    onShare: () -> Unit,
    onOpenReport: () -> Unit
) {
    val context = LocalContext.current
    var userPaused by remember(reel.id) { mutableStateOf(false) }
    var isBuffering by remember(reel.id) { mutableStateOf(true) }
    var hasPlaybackError by remember(reel.id) { mutableStateOf(false) }

    val exoPlayer = remember(reel.id, reel.videoUrl) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .build()
            .apply {
                repeatMode = Player.REPEAT_MODE_ONE
                if (reel.videoUrl.isNotBlank()) {
                    setMediaItem(MediaItem.fromUri(reel.videoUrl))
                    prepare()
                }
                volume = if (isMuted) 0f else 1f
                playWhenReady = false
            }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) hasPlaybackError = false
            }

            override fun onPlayerError(error: PlaybackException) {
                hasPlaybackError = true
                isBuffering = false
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.stop()
            exoPlayer.release()
        }
    }

    LaunchedEffect(exoPlayer, isActive, userPaused) {
        if (isActive && !userPaused) {
            exoPlayer.playWhenReady = true
            exoPlayer.play()
        } else {
            exoPlayer.playWhenReady = false
            exoPlayer.pause()
        }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer.volume = if (isMuted) 0f else 1f
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                userPaused = !userPaused
            }
            .testTag("reel_page_${reel.id}")
    ) {
        if (reel.thumbnailUrl.isNotBlank() && (isBuffering || hasPlaybackError)) {
            AsyncImage(
                model = reel.thumbnailUrl,
                contentDescription = reel.caption.ifBlank { "Reel Thumbnail" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        if (!hasPlaybackError && reel.videoUrl.isNotBlank()) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        player = exoPlayer
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) {
                        view.player = exoPlayer
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Bottom & top subtle cinema scrim for legible white text
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.80f))
                    )
                )
        )

        if (isBuffering && !hasPlaybackError) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .size(38.dp)
                    .align(Alignment.Center)
            )
        }

        if (hasPlaybackError) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color.Black.copy(alpha = 0.72f),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = Color(0xFFFF8A80),
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Video stream load nahi ho saka",
                        color = Color.White,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = userPaused && !hasPlaybackError,
            enter = fadeIn(spring()) + scaleIn(spring()),
            exit = fadeOut(spring()) + scaleOut(spring()),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.size(72.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Paused",
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }
        }

        // Bottom-left: Creator DP, Display Name (tap -> creator profile), Caption, Non-removable AI-Generated Badge
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 14.dp, bottom = 18.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (reel.category.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF0E7C61).copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, Color(0xFF8EF5C7).copy(alpha = 0.6f)),
                        modifier = Modifier.testTag("reel_category_chip_${reel.id}")
                    ) {
                        Text(
                            text = reel.category,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (reel.audience.contains("18+")) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFFD32F2F).copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, Color(0xFFFF8A80)),
                        modifier = Modifier.testTag("reel_18plus_badge_${reel.id}")
                    ) {
                        Text(
                            text = "18+",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }

                if (reel.isAiGenerated) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = Color(0xFF4A148C).copy(alpha = 0.88f),
                        border = BorderStroke(1.dp, Color(0xFFEA80FC)),
                        modifier = Modifier.testTag("reel_ai_badge_${reel.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "AI-Generated Content",
                                tint = Color(0xFFEA80FC),
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = "AI-Generated",
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "Open creator profile",
                        onClick = onOpenCreatorProfile
                    )
                    .padding(vertical = 2.dp, horizontal = 2.dp)
                    .testTag("reel_creator_profile_link_${reel.id}")
            ) {
                AvatarBadge(
                    avatarIndex = reel.creatorAvatarIndex,
                    avatarBase64 = reel.creatorAvatarBase64,
                    size = 40.dp,
                    showOnlineDot = false
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = reel.creatorName.ifBlank { "Creator" },
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (reel.creatorUniqueId.isNotBlank()) {
                        Text(
                            text = reel.creatorUniqueId,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            if (reel.caption.isNotBlank()) {
                Text(
                    text = reel.caption,
                    color = Color.White.copy(alpha = 0.94f),
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 18.sp,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            val reelTags = remember(reel) {
                if (reel.hashtags.isNotEmpty()) reel.hashtags
                else Regex("#[\\w]+").findAll(reel.caption).map { it.value }.distinct().toList()
            }
            if (reelTags.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    reelTags.take(4).forEach { tag ->
                        Surface(
                            onClick = { onFilterHashtag(tag) },
                            shape = RoundedCornerShape(50),
                            color = Color.White.copy(alpha = 0.16f),
                            modifier = Modifier.testTag("reel_tag_${tag.removePrefix("#")}")
                        ) {
                            Text(
                                text = tag,
                                color = Color(0xFF8EF5C7),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.45f)
                ) {
                    Text(
                        text = "⏱ ${formatReelDuration(reel.durationSeconds)}",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }

        // Right-side vertical action rail: Like, Comment, Share, Report, Mute
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 10.dp, bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            ReelActionRailButton(
                icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                iconTint = if (isLiked) Color(0xFFFF4068) else Color.White,
                label = if (reel.hideLikeShareCounts) "Like" else formatCompactReelCount(reel.likesCount),
                contentDescription = if (isLiked) "Unlike Reel" else "Like Reel",
                onClick = onToggleLike,
                testTag = "reel_like_button_${reel.id}"
            )
            ReelActionRailButton(
                icon = Icons.Rounded.ChatBubbleOutline,
                iconTint = Color.White,
                label = if (reel.hideLikeShareCounts) "Comment" else formatCompactReelCount(reel.commentsCount),
                contentDescription = "Comments",
                onClick = onOpenComments,
                testTag = "reel_comment_button_${reel.id}"
            )
            ReelActionRailButton(
                icon = Icons.Rounded.Share,
                iconTint = Color.White,
                label = "Share",
                contentDescription = "Share Reel",
                onClick = onShare,
                testTag = "reel_share_button_${reel.id}"
            )
            ReelActionRailButton(
                icon = Icons.Rounded.OutlinedFlag,
                iconTint = Color(0xFFFFD54F),
                label = "Report",
                contentDescription = "Report Reel",
                onClick = onOpenReport,
                testTag = "reel_report_button_${reel.id}"
            )
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.42f), CircleShape)
                    .testTag("reel_mute_button_${reel.id}")
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun ReelActionRailButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.40f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = iconTint,
                modifier = Modifier.size(26.dp)
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReelCommentsBottomSheet(
    reel: ReelItem,
    isGuestMode: Boolean,
    observeComments: (String) -> Flow<List<ReelComment>>,
    onPostComment: (String, (Boolean) -> Unit) -> Unit,
    onRequireGoogleLogin: () -> Unit,
    onDismiss: () -> Unit
) {
    val commentsFlow = remember(reel.id) { observeComments(reel.id) }
    val comments by commentsFlow.collectAsState(initial = emptyList())
    var inputText by remember(reel.id) { mutableStateOf("") }
    var isSending by remember(reel.id) { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("reel_comments_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .heightIn(min = 320.dp, max = 520.dp)
                .padding(horizontal = 16.dp)
        ) {
            Text(
                text = "Comments (${comments.size.coerceAtLeast(reel.commentsCount.toInt())})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 10.dp)
            )
            HorizontalDivider()

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (comments.isEmpty()) {
                    item(key = "empty_comments") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Abhi koi comment nahi hai. Pehla comment likhein!",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                } else {
                    items(comments, key = { it.id }) { comment ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AvatarBadge(
                                avatarIndex = comment.userAvatarIndex,
                                avatarBase64 = comment.userAvatarBase64,
                                size = 34.dp,
                                showOnlineDot = false
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = comment.userName.ifBlank { "Dost" },
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (comment.createdAtMs > 0L) {
                                        Text(
                                            text = "${formatChatDateLabel(comment.createdAtMs)} • ${formatChatClockTime(comment.createdAtMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = comment.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { if (it.length <= 400) inputText = it },
                    placeholder = { Text("Ek pyaara comment likhein...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reel_comment_input")
                )
                IconButton(
                    onClick = {
                        if (isGuestMode) {
                            onRequireGoogleLogin()
                            return@IconButton
                        }
                        val trimmed = inputText.trim()
                        if (trimmed.isNotEmpty() && !isSending) {
                            isSending = true
                            onPostComment(trimmed) { ok ->
                                isSending = false
                                if (ok) inputText = ""
                            }
                        }
                    },
                    enabled = inputText.isNotBlank() && !isSending,
                    modifier = Modifier
                        .background(
                            if (inputText.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            CircleShape
                        )
                        .testTag("reel_comment_send_button")
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send Comment",
                            tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReelReportBottomSheet(
    reel: ReelItem,
    onSubmit: (reason: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedReason by remember(reel.id) { mutableStateOf(REEL_REASON_COPYRIGHT) }
    var note by remember(reel.id) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("reel_report_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.OutlinedFlag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Report Reel",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Kripya reason chunein. 3 alag users ki report aane par yeh reel review ke liye automatically chhupa di jayegi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            REEL_REPORT_REASONS.forEach { reason ->
                val isSelected = selectedReason == reason
                Surface(
                    onClick = { selectedReason = reason },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("reel_report_reason_${reason.hashCode()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = reason,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 240) note = it },
                label = { Text("Extra detail (optional)") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reel_report_note_input")
            )

            Button(
                onClick = { onSubmit(selectedReason, note) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("reel_report_submit_button")
            ) {
                Text("Submit Report", fontWeight = FontWeight.Bold)
            }
        }
    }
}
