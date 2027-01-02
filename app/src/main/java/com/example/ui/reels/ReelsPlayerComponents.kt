package com.example.ui.reels

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.ModeComment
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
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
import com.example.data.DilKiBaatPost
import com.example.data.MediaActionsHelper
import com.example.data.PrivateChat
import com.example.data.ReelComment
import com.example.data.ReelItem
import com.example.data.SavedBookmarksStore
import com.example.data.UserPublicProfile
import com.google.firebase.auth.FirebaseAuth
import com.example.ui.components.AvatarBadge
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelsFeedView(
    reels: List<ReelItem>,
    likedReelIds: Set<String>,
    isOwner: Boolean,
    isGuestMode: Boolean,
    currentUserId: String = "",
    followingIds: Set<String> = emptySet(),
    pendingFollowIds: Set<String> = emptySet(),
    friendIds: Set<String> = emptySet(),
    connectedFriendChats: List<PrivateChat> = emptyList(),
    friendProfiles: Map<String, UserPublicProfile?> = emptyMap(),
    initialReelId: String? = null,
    showBackButton: Boolean = false,
    applyNavigationBarPadding: Boolean = false,
    onBack: (() -> Unit)? = null,
    onOpenUpload: () -> Unit,
    onOpenStoryCamera: () -> Unit = {},
    onOpenCreatorProfile: (String) -> Unit,
    onOpenAdminReview: () -> Unit = {},
    onToggleLike: (ReelItem) -> Unit,
    onToggleFollowCreator: (ReelItem) -> Unit = {},
    observeComments: (String) -> Flow<List<ReelComment>>,
    onPostComment: (reelId: String, text: String, hideId: Boolean, onDone: (Boolean) -> Unit) -> Unit,
    onShareToFriend: (ReelItem, PrivateChat, (Boolean) -> Unit) -> Unit = { _, _, onDone -> onDone(false) },
    onExternalShare: (ReelItem) -> Unit = {},
    onDeleteReel: (ReelItem) -> Unit = {},
    onSubmitReport: (reelId: String, reason: String, note: String) -> Unit,
    onLoadFriendProfile: (String) -> Unit = {},
    onRequireGoogleLogin: () -> Unit = {},
    onLoadMoreReels: () -> Unit = {},
    postsForSearch: List<DilKiBaatPost> = emptyList(),
    searchUserResults: List<UserPublicProfile> = emptyList(),
    onSearchUsersQuery: (String) -> Unit = {},
    onToggleFollowUser: (UserPublicProfile) -> Unit = {},
    onOpenReelFromSearch: ((ReelItem) -> Unit)? = null,
    hasCompletedInitialServerSync: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val strings = com.example.data.LocalAppStrings.current
    var isLifecycleResumed by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var showFriendsOnly by remember { mutableStateOf(false) }

    var activeCommentReel by remember { mutableStateOf<ReelItem?>(null) }
    var activeShareReel by remember { mutableStateOf<ReelItem?>(null) }
    var activeMoreReel by remember { mutableStateOf<ReelItem?>(null) }
    var reelPendingDelete by remember { mutableStateOf<ReelItem?>(null) }
    var activeReportReel by remember { mutableStateOf<ReelItem?>(null) }
    var activeHashtagFilter by remember { mutableStateOf<String?>(null) }
    var showSearchOverlay by remember { mutableStateOf(false) }

    val effectiveFriendIds = remember(friendIds, followingIds) {
        if (friendIds.isNotEmpty()) friendIds else followingIds
    }

    val displayedReels = remember(reels, showFriendsOnly, effectiveFriendIds, currentUserId, activeHashtagFilter) {
        val baseList = if (showFriendsOnly) {
            reels.filter { r ->
                r.creatorId in effectiveFriendIds ||
                    (currentUserId.isNotBlank() && r.creatorId == currentUserId)
            }
        } else {
            reels
        }
        if (activeHashtagFilter.isNullOrBlank()) {
            baseList
        } else {
            val tag = activeHashtagFilter!!.trim().lowercase(Locale.ROOT)
            baseList.filter { r ->
                r.hashtags.any { it.trim().lowercase(Locale.ROOT) == tag } ||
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

    LaunchedEffect(pagerState.currentPage, displayedReels.size) {
        if (displayedReels.size >= 15 && pagerState.currentPage >= displayedReels.size - 3) {
            onLoadMoreReels()
        }
    }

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
                            if (com.example.data.AppFeatureFlags.ENABLE_IN_APP_CAMERA ||
                                com.example.data.AppFeatureFlags.ENABLE_STORY ||
                                com.example.data.AppFeatureFlags.ENABLE_REELS
                            ) {
                                if (isGuestMode) onRequireGoogleLogin() else onOpenStoryCamera()
                            }
                        } else {
                            swipeDragX = 0f
                        }
                    },
                    onDragCancel = { swipeDragX = 0f }
                )
            }
            .testTag("reels_feed_root")
    ) {
        if (displayedReels.isEmpty() && !hasCompletedInitialServerSync && !showFriendsOnly && activeHashtagFilter.isNullOrBlank()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    color = Color(0xFF8EF5C7),
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(34.dp)
                )
            }
        } else if (displayedReels.isEmpty()) {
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
                    modifier = Modifier.size(80.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (showFriendsOnly) Icons.Rounded.People else Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = Color(0xFF8EF5C7),
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = if (showFriendsOnly) {
                        "Friends ki koi Reel abhi nahi hai"
                    } else {
                        "Abhi koi Reel live nahi hai"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (showFriendsOnly) {
                        "Aap sabhi creators ki Reels dekh sakte hain ya naye friends follow karein."
                    } else {
                        "Pehli 1–60 second ki original Reel share karke community ko inspire karein!"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.72f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(20.dp))
                if (showFriendsOnly || !activeHashtagFilter.isNullOrBlank()) {
                    OutlinedButton(
                        onClick = {
                            showFriendsOnly = false
                            activeHashtagFilter = null
                        },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("Show All Reels", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                } else {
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
            }
        } else {
            VerticalPager(
                state = pagerState,
                key = { page -> displayedReels.getOrNull(page)?.id ?: "reel_page_$page" },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("reels_vertical_pager")
            ) { page ->
                val reel = displayedReels[page]
                val isAnySheetOpen = activeCommentReel != null ||
                    activeShareReel != null ||
                    activeMoreReel != null ||
                    reelPendingDelete != null ||
                    activeReportReel != null ||
                    showSearchOverlay
                val isSettledActive = pagerState.settledPage == page &&
                    isLifecycleResumed &&
                    !isAnySheetOpen
                val isLiked = reel.id in likedReelIds
                val isOwnReel = currentUserId.isNotBlank() && reel.creatorId == currentUserId
                val isFollowingCreator = reel.creatorId in followingIds
                val isPendingFollow = reel.creatorId in pendingFollowIds

                ReelVideoPage(
                    reel = reel,
                    isActive = isSettledActive,
                    isMuted = isMuted,
                    isLiked = isLiked,
                    isOwnReel = isOwnReel,
                    isFollowingCreator = isFollowingCreator,
                    isPendingFollow = isPendingFollow,
                    applyNavigationBarPadding = applyNavigationBarPadding,
                    onToggleMute = { isMuted = !isMuted },
                    onOpenCreatorProfile = { onOpenCreatorProfile(reel.creatorId) },
                    onToggleFollowCreator = {
                        if (isGuestMode) onRequireGoogleLogin() else onToggleFollowCreator(reel)
                    },
                    onToggleLike = {
                        if (isGuestMode) onRequireGoogleLogin() else onToggleLike(reel)
                    },
                    onOpenComments = { activeCommentReel = reel },
                    onFilterHashtag = { tag -> activeHashtagFilter = tag },
                    onShare = { activeShareReel = reel },
                    onOpenMoreOptions = { activeMoreReel = reel }
                )
            }
        }

        // Subtle Top Gradient Scrim + Instagram-Style Transparent Chrome (+, Reels | Friends)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(104.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Black.copy(alpha = 0.50f), Color.Transparent)
                    )
                )
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (showBackButton && onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("reels_player_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Tab) { showFriendsOnly = false }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("reels_tab_all")
                ) {
                    Text(
                        text = strings.reelsTabLabel,
                        fontSize = 18.sp,
                        fontWeight = if (!showFriendsOnly) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (!showFriendsOnly) Color.White else Color.White.copy(alpha = 0.62f)
                    )
                }

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Tab) {
                            if (isGuestMode) onRequireGoogleLogin() else showFriendsOnly = true
                        }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("reels_tab_friends")
                ) {
                    Text(
                        text = strings.friendsTabLabel,
                        fontSize = 18.sp,
                        fontWeight = if (showFriendsOnly) FontWeight.ExtraBold else FontWeight.SemiBold,
                        color = if (showFriendsOnly) Color.White else Color.White.copy(alpha = 0.62f)
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (isOwner) {
                    IconButton(
                        onClick = onOpenAdminReview,
                        modifier = Modifier.testTag("reels_admin_review_shortcut")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Admin Review",
                            tint = Color(0xFFFFD54F),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { showSearchOverlay = true },
                    modifier = Modifier.testTag("reels_top_search_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search users or hashtags",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
                IconButton(
                    onClick = {
                        if (isGuestMode) onRequireGoogleLogin() else onOpenUpload()
                    },
                    modifier = Modifier.testTag("reels_top_upload_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Upload Reel",
                        tint = Color.White,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        }

        // Active Hashtag Filter Pill
        activeHashtagFilter?.let { filterTag ->
            Surface(
                onClick = { activeHashtagFilter = null },
                shape = RoundedCornerShape(50),
                color = Color(0xFF0E7C61).copy(alpha = 0.92f),
                border = BorderStroke(1.dp, Color(0xFF8EF5C7)),
                modifier = Modifier
                    .statusBarsPadding()
                    .padding(top = 52.dp)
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
    }

    activeCommentReel?.let { targetReel ->
        ReelCommentsBottomSheet(
            reel = targetReel,
            isGuestMode = isGuestMode,
            observeComments = observeComments,
            onPostComment = { text, hideId, onDone ->
                onPostComment(targetReel.id, text, hideId, onDone)
            },
            onRequireGoogleLogin = onRequireGoogleLogin,
            onDismiss = { activeCommentReel = null }
        )
    }

    activeShareReel?.let { targetReel ->
        ReelShareBottomSheet(
            reel = targetReel,
            currentUserId = currentUserId,
            isGuestMode = isGuestMode,
            connectedFriendChats = connectedFriendChats,
            friendProfiles = friendProfiles,
            onLoadFriendProfile = onLoadFriendProfile,
            onSendToFriend = { chat, onDone ->
                onShareToFriend(targetReel, chat, onDone)
            },
            onExternalShare = { onExternalShare(targetReel) },
            onRequireGoogleLogin = {
                activeShareReel = null
                onRequireGoogleLogin()
            },
            onDismiss = { activeShareReel = null }
        )
    }

    activeMoreReel?.let { targetReel ->
        val isReelOwner = currentUserId.isNotBlank() && targetReel.creatorId == currentUserId
        ReelOptionsMenuSheet(
            reel = targetReel,
            currentUserId = currentUserId,
            isPinnedToProfile = false,
            isArchived = false,
            onArchiveToggle = {
                Toast.makeText(context, "Reel archive status updated", Toast.LENGTH_SHORT).show()
            },
            onEdit = {
                Toast.makeText(context, "Edit reel options", Toast.LENGTH_SHORT).show()
            },
            onPinToggle = {
                Toast.makeText(context, "Pin status updated", Toast.LENGTH_SHORT).show()
            },
            onRepost = {
                Toast.makeText(context, "Reel reposted to profile!", Toast.LENGTH_SHORT).show()
            },
            onDelete = {
                activeMoreReel = null
                reelPendingDelete = targetReel
            },
            onReport = {
                activeMoreReel = null
                if (isGuestMode) onRequireGoogleLogin() else activeReportReel = targetReel
            },
            onDismiss = { activeMoreReel = null }
        )
    }

    reelPendingDelete?.let { targetReel ->
        ReelDeleteConfirmDialog(
            onCancel = { reelPendingDelete = null },
            onConfirmDelete = {
                reelPendingDelete = null
                onDeleteReel(targetReel)
            }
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

    if (showSearchOverlay) {
        ReelsSearchOverlay(
            reels = reels,
            posts = postsForSearch,
            currentUserId = currentUserId,
            followingIds = followingIds,
            pendingFollowIds = pendingFollowIds,
            cachedProfiles = friendProfiles,
            remoteUserResults = searchUserResults,
            isGuestMode = isGuestMode,
            onSearchUsersQuery = onSearchUsersQuery,
            onToggleFollowUser = onToggleFollowUser,
            onOpenCreatorProfile = onOpenCreatorProfile,
            onSelectReel = { selected ->
                if (onOpenReelFromSearch != null) {
                    onOpenReelFromSearch(selected)
                } else {
                    showFriendsOnly = false
                    activeHashtagFilter = null
                    val targetIdx = reels.indexOfFirst { it.id == selected.id }
                    if (targetIdx >= 0) {
                        scope.launch {
                            runCatching { pagerState.scrollToPage(targetIdx) }
                        }
                    }
                }
            },
            onRequireGoogleLogin = {
                showSearchOverlay = false
                onRequireGoogleLogin()
            },
            onDismiss = { showSearchOverlay = false }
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
    isOwnReel: Boolean,
    isFollowingCreator: Boolean,
    isPendingFollow: Boolean,
    applyNavigationBarPadding: Boolean,
    onToggleMute: () -> Unit,
    onOpenCreatorProfile: () -> Unit,
    onToggleFollowCreator: () -> Unit,
    onToggleLike: () -> Unit,
    onOpenComments: () -> Unit,
    onFilterHashtag: (String) -> Unit = {},
    onShare: () -> Unit,
    onOpenMoreOptions: () -> Unit
) {
    val context = LocalContext.current
    var userPaused by remember(reel.id) { mutableStateOf(false) }
    var isBuffering by remember(reel.id) { mutableStateOf(true) }
    var hasPlaybackError by remember(reel.id) { mutableStateOf(false) }
    var isCaptionExpanded by remember(reel.id) { mutableStateOf(false) }

    val playbackUrl = remember(reel.videoUrl) {
        com.example.data.CloudinaryMediaHelper.optimizeVideoUrl(reel.videoUrl)
    }
    val posterUrl = remember(reel.videoUrl, reel.thumbnailUrl) {
        com.example.data.CloudinaryMediaHelper.videoPosterUrl(reel.videoUrl)
            .ifBlank { com.example.data.CloudinaryMediaHelper.optimizeImageUrl(reel.thumbnailUrl) }
    }

    val exoPlayer = remember(reel.id, playbackUrl, isActive) {
        if (!isActive || playbackUrl.isBlank()) {
            null
        } else {
            ExoPlayer.Builder(context)
                .setLoadControl(com.example.data.CloudinaryMediaHelper.buildFastLoadControl())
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
                    setMediaItem(MediaItem.fromUri(playbackUrl))
                    prepare()
                    volume = if (isMuted) 0f else 1f
                    playWhenReady = !userPaused
                }
        }
    }

    DisposableEffect(exoPlayer) {
        val player = exoPlayer ?: return@DisposableEffect onDispose {}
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
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.stop()
            player.clearMediaItems()
            player.release()
        }
    }

    LaunchedEffect(exoPlayer, isActive, userPaused) {
        val player = exoPlayer ?: return@LaunchedEffect
        if (isActive && !userPaused) {
            player.playWhenReady = true
            player.play()
        } else {
            player.playWhenReady = false
            player.pause()
        }
    }

    LaunchedEffect(exoPlayer, isMuted) {
        exoPlayer?.volume = if (isMuted) 0f else 1f
    }

    val navPaddingModifier = if (applyNavigationBarPadding) {
        Modifier.navigationBarsPadding()
    } else {
        Modifier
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
        if (posterUrl.isNotBlank()) {
            AsyncImage(
                model = posterUrl,
                contentDescription = reel.caption.ifBlank { "Reel Thumbnail" },
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        val activePlayer = exoPlayer
        if (activePlayer != null && !hasPlaybackError && playbackUrl.isNotBlank()) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                        setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                        player = activePlayer
                    }
                },
                update = { view ->
                    if (view.resizeMode != AspectRatioFrameLayout.RESIZE_MODE_ZOOM) {
                        view.resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                    }
                    if (view.player !== activePlayer) {
                        view.player = activePlayer
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Bottom cinema scrim for legible white text
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(220.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))
                    )
                )
        )

        // Instant poster stays visible behind PlayerView while buffering — no blocking center spinner.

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
                color = Color.Black.copy(alpha = 0.50f),
                modifier = Modifier.size(64.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Paused",
                        tint = Color.White,
                        modifier = Modifier.size(36.dp)
                    )
                }
            }
        }

        // Bottom-left: Single-line Creator Row (DP + Username + Follow pill), Collapsible 1-line Caption, Non-duplicate Hashtags
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .then(navPaddingModifier)
                .fillMaxWidth(0.80f)
                .padding(start = 14.dp, bottom = 14.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (reel.isAiGenerated) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF4A148C).copy(alpha = 0.85f),
                    border = BorderStroke(0.8.dp, Color(0xFFEA80FC)),
                    modifier = Modifier.testTag("reel_ai_badge_${reel.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "AI-Generated Content",
                            tint = Color(0xFFEA80FC),
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "AI-Generated",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            val isAnonymousReel = reel.hideId
            val creatorHandle = remember(reel.creatorUniqueId, reel.creatorName, reel.hideId) {
                if (isAnonymousReel) {
                    "Ajnabi Sathi"
                } else {
                    val raw = reel.creatorUniqueId.trim()
                        .ifBlank { reel.creatorName.trim().replace(Regex("\\s+"), "_").lowercase(Locale.ROOT) }
                    when {
                        raw.isBlank() -> "@user"
                        raw.startsWith("@") -> raw
                        else -> "@$raw"
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            enabled = !isAnonymousReel,
                            role = Role.Button,
                            onClickLabel = "Open creator profile",
                            onClick = { if (!isAnonymousReel) onOpenCreatorProfile() }
                        )
                        .padding(vertical = 2.dp)
                        .testTag("reel_creator_profile_link_${reel.id}")
                ) {
                    AvatarBadge(
                        avatarIndex = if (isAnonymousReel) 0L else reel.creatorAvatarIndex,
                        avatarBase64 = if (isAnonymousReel) null else reel.creatorAvatarBase64,
                        size = 34.dp,
                        showOnlineDot = false
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = creatorHandle,
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (!isAnonymousReel) {
                    val pageStrings = com.example.data.LocalAppStrings.current
                    val followLabel = when {
                        isFollowingCreator -> pageStrings.followingLabel
                        isPendingFollow -> pageStrings.requestedLabel
                        else -> pageStrings.followLabel
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(
                                enabled = !isOwnReel && reel.creatorId.isNotBlank(),
                                role = Role.Button,
                                onClick = onToggleFollowCreator
                            )
                            .testTag("reel_follow_button_${reel.id}")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isFollowingCreator || isPendingFollow) {
                                Color.White.copy(alpha = 0.16f)
                            } else {
                                Color.Transparent
                            },
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.80f))
                        ) {
                            Text(
                                text = followLabel,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }

            // Collapsible 1-line Caption with tap-to-expand
            if (reel.caption.isNotBlank()) {
                Text(
                    text = reel.caption,
                    color = Color.White.copy(alpha = 0.94f),
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 18.sp,
                    maxLines = if (isCaptionExpanded) Int.MAX_VALUE else 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { isCaptionExpanded = !isCaptionExpanded }
                        .padding(vertical = 2.dp)
                        .testTag("reel_caption_${reel.id}")
                )
            }

            // Render only non-duplicate hashtags that do NOT already appear inside reel.caption
            val reelTags = remember(reel.id, reel.hashtags, reel.caption) {
                val rawTags = if (reel.hashtags.isNotEmpty()) {
                    reel.hashtags
                } else {
                    Regex("#[\\w]+").findAll(reel.caption).map { it.value }.distinct().toList()
                }
                rawTags
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinctBy { it.lowercase(Locale.ROOT) }
                    .filterNot { tag ->
                        val normalizedTag = if (tag.startsWith("#")) tag else "#$tag"
                        Regex("(?i)${Regex.escape(normalizedTag)}(?![\\w])")
                            .containsMatchIn(reel.caption)
                    }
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
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.testTag("reel_tag_${tag.removePrefix("#")}")
                        ) {
                            Text(
                                text = tag,
                                color = Color(0xFF8EF5C7),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }

        // Right-side clean Instagram-style vertical action column: Like, Comment, Share, Mute, More (⋮)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .then(navPaddingModifier)
                .padding(end = 6.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ReelCompactActionButton(
                icon = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                iconTint = if (isLiked) Color(0xFFFF4068) else Color.White,
                countText = if (reel.hideLikeShareCounts) "" else formatCompactReelCount(reel.likesCount),
                contentDescription = if (isLiked) "Unlike Reel" else "Like Reel",
                onClick = onToggleLike,
                testTag = "reel_like_button_${reel.id}"
            )
            ReelCompactActionButton(
                icon = Icons.Outlined.ModeComment,
                iconTint = Color.White,
                countText = if (reel.hideLikeShareCounts) "" else formatCompactReelCount(reel.commentsCount),
                contentDescription = "Comments",
                onClick = onOpenComments,
                testTag = "reel_comment_button_${reel.id}"
            )
            ReelCompactActionButton(
                icon = Icons.Outlined.Share,
                iconTint = Color.White,
                countText = if (reel.hideLikeShareCounts) "" else formatCompactReelCount(reel.sharesCount),
                contentDescription = "Share Reel",
                onClick = onShare,
                testTag = "reel_share_button_${reel.id}"
            )
            val actionScope = rememberCoroutineScope()
            val actionUid = remember {
                runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty()
            }
            val bookmarkVersion by SavedBookmarksStore.version.collectAsState()
            val isReelSaved = remember(bookmarkVersion, actionUid, reel.id) {
                SavedBookmarksStore.isSaved(context, actionUid, reel.id)
            }
            val isReelPrivate = remember(reel.audience) {
                MediaActionsHelper.isMediaItemPrivate(audience = reel.audience)
            }
            var isReelDownloading by remember(reel.id) { mutableStateOf(false) }

            IconButton(
                onClick = {
                    val savedNow = SavedBookmarksStore.toggleSaved(
                        context = context,
                        uid = actionUid,
                        itemId = reel.id,
                        itemType = "reel",
                        mediaUrl = reel.videoUrl,
                        caption = reel.caption
                    )
                    Toast.makeText(
                        context,
                        if (savedNow) "Saved!" else "Removed from saved.",
                        Toast.LENGTH_SHORT
                    ).show()
                },
                modifier = Modifier.testTag("reel_save_button_${reel.id}")
            ) {
                Icon(
                    imageVector = if (isReelSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = if (isReelSaved) "Remove bookmark" else "Save Reel",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            if (!isReelPrivate) {
                IconButton(
                    enabled = !isReelDownloading,
                    onClick = {
                        isReelDownloading = true
                        actionScope.launch {
                            val res = MediaActionsHelper.downloadPublicMediaToGallery(
                                context = context,
                                mediaUrl = playbackUrl.ifBlank { reel.videoUrl },
                                isVideo = true,
                                isPrivate = isReelPrivate,
                                filePrefix = "MeraSukoon_Reel"
                            )
                            isReelDownloading = false
                            res.onSuccess {
                                Toast.makeText(context, "Gallery mein save ho gaya!", Toast.LENGTH_SHORT).show()
                            }.onFailure { err ->
                                Toast.makeText(context, err.localizedMessage ?: "Download failed.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.testTag("reel_download_button_${reel.id}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.FileDownload,
                        contentDescription = "Download Reel",
                        tint = if (isReelDownloading) Color.White.copy(alpha = 0.5f) else Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
            IconButton(
                onClick = onToggleMute,
                modifier = Modifier.testTag("reel_mute_button_${reel.id}")
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                    contentDescription = if (isMuted) "Unmute" else "Mute",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = onOpenMoreOptions,
                modifier = Modifier.testTag("reel_more_button_${reel.id}")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun ReelCompactActionButton(
    icon: ImageVector,
    iconTint: Color,
    countText: String,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(26.dp)
        )
        if (countText.isNotBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = countText,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
