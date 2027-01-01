package com.example.ui.confessions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import android.content.Intent
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import android.view.TextureView
import android.view.ViewGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import coil.compose.AsyncImage
import com.example.ui.components.AvatarBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.DilKiBaatPost
import com.example.data.UiState
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.AdMobConfig
import com.example.ui.ads.BannerAdView
import com.example.ui.ads.InterstitialAdDialog
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.stories.MAX_DYNAMIC_LYRICS_DURATION_MS
import com.example.ui.stories.MAX_FULL_SONG_DURATION_MS
import com.example.ui.stories.MusicLyricFontStyle
import com.example.ui.stories.StoryAudioPlayerController
import com.example.ui.stories.TimedLyricLine
import com.example.ui.stories.buildTimedLyricLines
import com.example.ui.stories.fetchSyncedLyricsFromLrcLib
import com.example.ui.stories.findTimedLyricIndex
import kotlinx.coroutines.delay

@Composable
fun DilKiBaatTab(
    viewModel: MeraSukoonViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val confessionsState by viewModel.visibleConfessionsFeed.collectAsState()
    val privateChatsState by viewModel.privateChats.collectAsState()
    val acceptedChats = (privateChatsState as? UiState.Success)?.data.orEmpty()

    val wallAudioPlayer = remember { StoryAudioPlayerController(context) }
    var isLifecycleActive by remember { mutableStateOf(true) }
    var isWallMuted by remember { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        viewModel.setConfessionsFeedActive(true)
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isLifecycleActive = true
                    viewModel.setConfessionsFeedActive(true)
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isLifecycleActive = false
                    wallAudioPlayer.stop()
                    viewModel.setConfessionsFeedActive(false)
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            wallAudioPlayer.stop()
            viewModel.setConfessionsFeedActive(false)
        }
    }

    var showComposer by remember { mutableStateOf(false) }
    var showShareSheetForPost by remember { mutableStateOf<DilKiBaatPost?>(null) }
    var rewardAdTitle by remember { mutableStateOf("") }
    var rewardAutoComplete by remember { mutableStateOf(false) }
    var pendingRewardAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showFeedInterstitial by remember { mutableStateOf(false) }
    var lastTrackedPostId by remember { mutableStateOf<String?>(null) }

    val postsList = (confessionsState as? UiState.Success)?.data.orEmpty()
    val pagerState = rememberPagerState(pageCount = { postsList.size })

    LaunchedEffect(pagerState.currentPage, postsList.size) {
        if (postsList.size >= 10 && pagerState.currentPage >= postsList.size - 3) {
            viewModel.loadMoreConfessions()
        }
    }

    val activePost = postsList.getOrNull(pagerState.settledPage)

    LaunchedEffect(activePost?.id) {
        val postId = activePost?.id ?: return@LaunchedEffect
        if (lastTrackedPostId == null) {
            lastTrackedPostId = postId
        } else if (lastTrackedPostId != postId) {
            lastTrackedPostId = postId
            if (AdMobConfig.recordDilKiBaatSwipeAndShouldShowInterstitial()) {
                showFeedInterstitial = true
            }
        }
    }

    LaunchedEffect(
        activePost?.id,
        activePost?.musicUrl,
        activePost?.musicAudioBase64,
        activePost?.musicStartMs,
        activePost?.musicDurationMs,
        isLifecycleActive,
        isWallMuted,
        showComposer,
        pendingRewardAction,
        showFeedInterstitial
    ) {
        if (!isLifecycleActive || showComposer || pendingRewardAction != null || showFeedInterstitial || isWallMuted || activePost == null || !activePost.hasMusic()) {
            wallAudioPlayer.stop()
        } else {
            wallAudioPlayer.start(
                streamUrl = activePost.musicUrl,
                audioBase64 = activePost.musicAudioBase64,
                startMs = activePost.musicStartMs,
                durationMs = activePost.musicDurationMs.coerceIn(3_000L, MAX_FULL_SONG_DURATION_MS),
                muted = false
            )
        }
    }

    val isWallSongReady by wallAudioPlayer.isSongReady.collectAsState()
    var activePostSyncedLyrics by remember(activePost?.id, activePost?.musicTitle, activePost?.musicArtist) {
        mutableStateOf<List<TimedLyricLine>?>(null)
    }
    LaunchedEffect(activePost?.id, activePost?.musicTitle, activePost?.musicArtist, activePost?.musicShowLyrics) {
        val post = activePost
        if (post != null && post.hasMusic() && post.musicShowLyrics && !post.musicTitle.isNullOrBlank()) {
            val fetched = fetchSyncedLyricsFromLrcLib(
                title = post.musicTitle.orEmpty(),
                artist = post.musicArtist.orEmpty(),
                totalDurationMs = maxOf(MAX_DYNAMIC_LYRICS_DURATION_MS, post.musicStartMs + post.musicDurationMs)
            )
            if (!fetched.isNullOrEmpty()) {
                activePostSyncedLyrics = fetched
            }
        }
    }
    val activePostTimedLyrics = remember(
        activePostSyncedLyrics,
        activePost?.id,
        activePost?.musicTitle,
        activePost?.musicArtist,
        activePost?.musicStartMs,
        activePost?.musicDurationMs
    ) {
        val post = activePost
        if (post != null && post.hasMusic() && post.musicShowLyrics && !post.musicTitle.isNullOrBlank()) {
            activePostSyncedLyrics ?: buildTimedLyricLines(
                title = post.musicTitle.orEmpty(),
                artist = post.musicArtist.orEmpty(),
                totalDurationMs = maxOf(MAX_DYNAMIC_LYRICS_DURATION_MS, post.musicStartMs + post.musicDurationMs)
            )
        } else {
            emptyList()
        }
    }
    var activeMusicPositionMs by remember(activePost?.id) {
        mutableLongStateOf(activePost?.musicStartMs?.coerceAtLeast(0L) ?: 0L)
    }
    LaunchedEffect(
        activePost?.id,
        activePostTimedLyrics,
        isLifecycleActive,
        isWallMuted,
        isWallSongReady,
        showComposer,
        pendingRewardAction,
        showFeedInterstitial
    ) {
        val post = activePost ?: return@LaunchedEffect
        if (!post.hasMusic() || !post.musicShowLyrics || activePostTimedLyrics.isEmpty()) return@LaunchedEffect
        val baseStartMs = post.musicStartMs.coerceAtLeast(0L)
        val maxBoundMs = maxOf(MAX_DYNAMIC_LYRICS_DURATION_MS, baseStartMs + post.musicDurationMs)
        while (true) {
            if (isLifecycleActive && !showComposer && pendingRewardAction == null && !showFeedInterstitial && !isWallMuted && isWallSongReady) {
                val pos = wallAudioPlayer.getCurrentPositionMs()
                if (pos in baseStartMs..maxBoundMs) {
                    activeMusicPositionMs = pos
                }
            }
            delay(150L)
        }
    }
    val activeSyncedLyricLine = if (activePostTimedLyrics.isNotEmpty()) {
        val idx = findTimedLyricIndex(activePostTimedLyrics, activeMusicPositionMs)
        activePostTimedLyrics.getOrNull(idx)?.text.orEmpty()
    } else {
        activePost?.musicLyricsText.orEmpty()
    }

    if (showComposer) {
        DilKiBaatComposerDialog(
            onDismiss = { showComposer = false },
            onPublish = { text, moodTag, theme, customImg, effect, font, music, onSuccess ->
                viewModel.postConfession(
                    text = text,
                    category = moodTagToCategory(moodTag),
                    moodTag = moodTag,
                    bgThemeId = theme.id,
                    customImageBase64 = customImg,
                    particleEffect = effect.id,
                    fontStyle = font.id,
                    musicTitle = music?.title,
                    musicArtist = music?.artist,
                    musicCoverUrl = music?.coverUrl,
                    musicUrl = music?.streamUrl,
                    musicAudioBase64 = music?.audioBase64,
                    musicStartMs = music?.startMs ?: 0L,
                    musicDurationMs = music?.durationMs ?: 15_000L,
                    musicShowLyrics = music?.showLyrics ?: false,
                    musicLyricsText = music?.lyricsText,
                    musicFontStyle = music?.fontStyle ?: "POETIC_ITALIC",
                    bypassDailyQuota = false,
                    onNeedRewardAd = {
                        rewardAdTitle = "Publishing your Dil Ki Baat ✨"
                        rewardAutoComplete = true
                        pendingRewardAction = {
                            viewModel.unlockExtraDailyPostsReward()
                            viewModel.postConfession(
                                text = text,
                                category = moodTagToCategory(moodTag),
                                moodTag = moodTag,
                                bgThemeId = theme.id,
                                customImageBase64 = customImg,
                                particleEffect = effect.id,
                                fontStyle = font.id,
                                musicTitle = music?.title,
                                musicArtist = music?.artist,
                                musicCoverUrl = music?.coverUrl,
                                musicUrl = music?.streamUrl,
                                musicAudioBase64 = music?.audioBase64,
                                musicStartMs = music?.startMs ?: 0L,
                                musicDurationMs = music?.durationMs ?: 15_000L,
                                musicShowLyrics = music?.showLyrics ?: false,
                                musicLyricsText = music?.lyricsText,
                                musicFontStyle = music?.fontStyle ?: "POETIC_ITALIC",
                                bypassDailyQuota = true,
                                onNeedRewardAd = {},
                                onPosted = onSuccess
                            )
                        }
                    },
                    onPosted = {
                        onSuccess()
                        if (AdMobConfig.onDilKiBaatPublishedShouldShowInterstitial()) {
                            showFeedInterstitial = true
                        }
                    }
                )
            }
        )
    }

    if (showFeedInterstitial) {
        InterstitialAdDialog(
            onDismiss = { showFeedInterstitial = false }
        )
    }

    if (pendingRewardAction != null) {
        RewardedVideoAdDialog(
            rewardTitle = rewardAdTitle,
            autoCompleteFallback = rewardAutoComplete,
            onRewardEarned = { pendingRewardAction?.invoke() },
            onDismiss = {
                pendingRewardAction = null
                rewardAutoComplete = false
            }
        )
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("dil_ki_baat_tab_scaffold"),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            BannerAdView(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dil_ki_baat_banner_ad")
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 0.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "✨ Dil Ki Baat",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )

                Surface(
                    onClick = {
                        wallAudioPlayer.stop()
                        showComposer = true
                    },
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF0E7C61),
                    contentColor = Color.White,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .height(36.dp)
                        .testTag("open_confession_composer_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add Dil Ki Baat",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Dil Ki Baat Likhein ✨",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (val state = confessionsState) {
                is UiState.Loading -> {
                    Spacer(modifier = Modifier.fillMaxSize())
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(28.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("🕊️", fontSize = 38.sp)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = "Abhi koi Dil Ki Baat post nahi hai. Pehli anonymous card share karke shuruwat karein!",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.outline,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        VerticalPager(
                            state = pagerState,
                            key = { page -> state.data.getOrNull(page)?.id ?: "post_page_$page" },
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(start = 0.dp, end = 0.dp, top = 0.dp, bottom = 6.dp)
                        ) { page ->
                            val post = state.data.getOrNull(page) ?: return@VerticalPager
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 6.dp, bottom = 8.dp),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                ConfessionCard(
                                    post = post,
                                    currentUid = viewModel.currentUserId,
                                    isActivePage = isLifecycleActive && activePost?.id == post.id && !showComposer && pendingRewardAction == null && !showFeedInterstitial,
                                    isWallMuted = isWallMuted,
                                    syncedLyricLine = if (activePost?.id == post.id && post.musicShowLyrics) activeSyncedLyricLine else null,
                                    onToggleMute = { isWallMuted = !isWallMuted },
                                    onToggleReaction = { type -> viewModel.toggleConfessionReaction(post, type) },
                                    onShareClick = { showShareSheetForPost = post },
                                    onGoldHighlightClick = {
                                        rewardAdTitle = "Watch 1 Ad to Highlight Your Post in Gold for 2 Hours"
                                        rewardAutoComplete = false
                                        pendingRewardAction = { viewModel.highlightConfessionGold(post.id) }
                                    },
                                    onDeleteClick = {
                                        if (activePost?.id == post.id) {
                                            wallAudioPlayer.stop()
                                        }
                                        viewModel.deleteConfession(post.id)
                                    }
                                )
                            }
                        }
                    }
                }
            }
            }
        }
    }

    showShareSheetForPost?.let { post ->
        val shareAuthorLabel = if (post.isMediaPost()) {
            post.authorDisplayName.ifBlank { "Dost" }
        } else {
            "Anjaan Dost"
        }
        val shareText = buildString {
            append("✨ Dil Ki Baat ($shareAuthorLabel):\n")
            append("\"${post.text}\"\n\n")
            append("Mera Sukoon par aur dil ki baatein padhein 👇\n")
            append("https://github.com/arpichouhan106-png/mera-sukoon-final/releases/latest/download/Mera-Sukoon.apk")
        }
        AlertDialog(
            onDismissRequest = { showShareSheetForPost = null },
            icon = {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text("📤 Share Dil Ki Baat", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Apne dost ko Mera Sukoon chat mein bhejein ya external apps par share karein.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            showShareSheetForPost = null
                            viewModel.incrementConfessionShareCount(post.id)
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Share Dil Ki Baat"))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("confession_share_external_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("WhatsApp / Instagram / Share Externally", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    HorizontalDivider()
                    Text(
                        text = "Send Inside Mera Sukoon Chat",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    if (acceptedChats.isEmpty()) {
                        Text(
                            text = "Abhi koi connected friend chat nahi hai. Friends se judne ke baad yahan directly bhej sakte hain.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 220.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            acceptedChats.take(20).forEach { chat ->
                                val isU1 = chat.user1Id == viewModel.currentUserId
                                val friendName = (if (isU1) chat.user2Name else chat.user1Name).ifBlank { "Dost" }
                                val friendUniqueId = if (isU1) chat.user2UniqueId else chat.user1UniqueId
                                Surface(
                                    onClick = {
                                        showShareSheetForPost = null
                                        viewModel.sendPrivateMessage(
                                            chatId = chat.id,
                                            participantIds = chat.participantIds,
                                            text = "✨ Dil Ki Baat:\n\"${post.text}\"",
                                            onSent = {
                                                viewModel.incrementConfessionShareCount(post.id)
                                                viewModel.showStatusBanner("Dil Ki Baat $friendName ko bhej di gayi! 📤")
                                            }
                                        )
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("confession_send_friend_${chat.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(friendName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            if (friendUniqueId.isNotBlank()) {
                                                Text(friendUniqueId, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                            }
                                        }
                                        Text("Send ➔", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showShareSheetForPost = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun ConfessionCard(
    post: DilKiBaatPost,
    currentUid: String,
    isActivePage: Boolean = false,
    isWallMuted: Boolean,
    syncedLyricLine: String? = null,
    onToggleMute: () -> Unit,
    onToggleReaction: (String) -> Unit,
    onShareClick: () -> Unit = {},
    onGoldHighlightClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val context = LocalContext.current
    val isMediaPost = post.isMediaPost()
    val hasMediaUrl = !post.mediaUrl.isNullOrBlank()
    val isVideoMediaPost = isMediaPost &&
        post.mediaType.equals("VIDEO", ignoreCase = true) &&
        (hasMediaUrl || !post.videoBase64.isNullOrBlank())
    val isGold = !isMediaPost && post.isGoldHighlighted()
    val isAuthor = post.authorId.isNotBlank() && post.authorId == currentUid
    // Media posts are strictly excluded from ₹51 reward winner badge
    val isFeaturedWinner = !isMediaPost && post.rewardClaimed
    val canDelete = isAuthor && !isFeaturedWinner

    var showPostOptionsSheet by remember { mutableStateOf(false) }
    var isSavedInCollections by remember { mutableStateOf(false) }
    var isArchivedPost by remember { mutableStateOf(false) }
    var isPinnedPost by remember { mutableStateOf(false) }

    val theme = remember(post.bgThemeId, post.customImageBase64) {
        if (post.bgThemeId.isBlank() && post.customImageBase64.isNullOrBlank()) {
            SukoonBackgroundTheme.SHAAM_CHAI_MOON
        } else {
            SukoonBackgroundTheme.fromId(post.bgThemeId)
        }
    }
    val effect = remember(post.particleEffect) { SukoonParticleEffect.fromId(post.particleEffect) }
    val fontStyle = remember(post.fontStyle) { SukoonFontStyle.fromId(post.fontStyle) }

    val goldBorder = if (isGold) {
        BorderStroke(
            width = 2.dp,
            brush = Brush.linearGradient(listOf(Color(0xFFFFD54F), Color(0xFFFFA000), Color(0xFFFFE082)))
        )
    } else {
        BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
    }

    Card(
        shape = RoundedCornerShape(0.dp),
        border = goldBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isGold) 8.dp else 4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 380.dp, max = 560.dp)
            .testTag("confession_card_${post.id}")
    ) {
        Box(modifier = Modifier.fillMaxSize().clipToBounds()) {
            if (isVideoMediaPost) {
                MediaPostVideoBackground(
                    postId = post.id,
                    videoUrl = post.mediaUrl,
                    videoBase64 = post.videoBase64.orEmpty(),
                    scale = post.scale.coerceIn(0.5f, 3.5f),
                    offsetX = post.offsetX,
                    offsetY = post.offsetY,
                    isActive = isActivePage,
                    muted = isWallMuted || post.hasMusic(),
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.48f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.62f)
                                )
                            )
                        )
                )
            } else if (isMediaPost && hasMediaUrl) {
                val optimizedImgUrl = remember(post.mediaUrl) {
                    com.example.data.CloudinaryMediaHelper.optimizeImageUrl(post.mediaUrl)
                }
                AsyncImage(
                    model = optimizedImgUrl,
                    contentDescription = post.text.ifBlank { "Shared photo" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.Black)
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.48f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.62f)
                                )
                            )
                        )
                )
            } else {
                SukoonCardBackgroundLayer(
                    theme = theme,
                    customImageBase64 = post.customImageBase64,
                    modifier = Modifier.matchParentSize()
                )
                if (!isMediaPost) {
                    SukoonLiveParticleCanvas(
                        effect = effect,
                        modifier = Modifier.matchParentSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.Black.copy(alpha = 0.48f),
                                        Color.Transparent,
                                        Color.Black.copy(alpha = 0.62f)
                                    )
                                )
                            )
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Top Header:
                // - Written Dil Ki Baat (postType = "dil_ki_baat"): ALWAYS "Anjaan Dost" + neutral anonymous avatar
                // - Media POST (postType = "media_post"): Author name, @username, DP, and Public/Private indicator
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        if (isMediaPost) {
                            AvatarBadge(
                                avatarIndex = post.authorAvatarIndex,
                                avatarBase64 = post.authorAvatarBase64,
                                size = 38.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = post.authorDisplayName.ifBlank { "Dost" },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    if (post.authorUsername.isNotBlank()) {
                                        Text(
                                            text = post.authorUsername,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White.copy(alpha = 0.80f),
                                            maxLines = 1
                                        )
                                    }
                                    Surface(
                                        color = if (post.isPrivateVisibility()) Color.Black.copy(alpha = 0.52f) else Color.White.copy(alpha = 0.18f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (post.isPrivateVisibility()) Icons.Default.Lock else Icons.Default.Public,
                                                contentDescription = if (post.isPrivateVisibility()) "Private Post" else "Public Post",
                                                tint = Color.White,
                                                modifier = Modifier.size(10.dp)
                                            )
                                            Text(
                                                text = if (post.isPrivateVisibility()) "Private" else "Public",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            // Strictly anonymous neutral avatar + "Anjaan Dost" for all written Dil Ki Baat posts
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isGold) Color(0xFFFFB300).copy(alpha = 0.35f)
                                        else Color.White.copy(alpha = 0.18f)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Person,
                                    contentDescription = "Anjaan Dost",
                                    tint = if (isGold) Color(0xFFFFE082) else Color.White,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Anjaan Dost",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isGold) Color(0xFFFFE082) else Color.White
                                )
                                Text(
                                    text = post.moodTag.ifBlank { post.category },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.80f)
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (post.hasMusic() || isVideoMediaPost) {
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.32f))
                                    .testTag("confession_mute_toggle_${post.id}")
                            ) {
                                Icon(
                                    imageVector = if (isWallMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                    contentDescription = if (isWallMuted) "Unmute Audio" else "Mute Audio",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        if (isFeaturedWinner) {
                            Surface(
                                color = Color(0xFFFFB300),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("featured_winner_badge_${post.id}")
                            ) {
                                Text(
                                    text = "🏆 Featured Winner",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Black
                                )
                            }
                        } else if (isGold) {
                            Surface(color = Color(0xFFFFB300), shape = RoundedCornerShape(10.dp)) {
                                Text(
                                    text = "✨ Gold Pin",
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.Black
                                )
                            }
                        }

                        if (canDelete) {
                            IconButton(
                                onClick = onDeleteClick,
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("delete_confession_button_${post.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete Confession",
                                    tint = Color(0xFFFF8A80),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = { showPostOptionsSheet = true },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("post_more_options_${post.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                // Center Content: Full text for written Dil Ki Baat; subtle bottom caption for media_post
                if (!isMediaPost) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = post.text,
                            style = fontStyle.toTextStyle(17f),
                            color = Color.White,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                    if (post.text.isNotBlank()) {
                        Text(
                            text = post.text,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                        )
                    }
                }

                // Bottom Footer: Optional Synced Lyric Line, Reactions, Share & Gold Pin
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (post.hasMusic() && post.musicShowLyrics && !syncedLyricLine.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.42f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("confession_synced_lyric_${post.id}")
                        ) {
                            Text(
                                text = "♪ $syncedLyricLine",
                                color = Color(0xFFFFE082),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val isLiked = currentUid in post.heartUserIds
                        val likeCount = post.heartUserIds.size
                        val shareCount = post.shareCount

                        // Left — Like
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable { onToggleReaction("HEART") }
                                .testTag("confession_like_button_${post.id}"),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (isLiked) Color(0xFFFF5E7E).copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f),
                                border = BorderStroke(
                                    0.75.dp,
                                    if (isLiked) Color(0xFFFF5E7E).copy(alpha = 0.72f) else Color.White.copy(alpha = 0.22f)
                                ),
                                modifier = Modifier
                                    .height(32.dp)
                                    .widthIn(min = 32.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                        contentDescription = if (isLiked) "Unlike" else "Like",
                                        tint = if (isLiked) Color(0xFFFF5E7E) else Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "$likeCount",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        // Right — Share Icon + Live Count
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(50))
                                .clickable(onClick = onShareClick)
                                .testTag("confession_share_button_${post.id}"),
                            contentAlignment = Alignment.CenterEnd
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.White.copy(alpha = 0.10f),
                                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.22f)),
                                modifier = Modifier
                                    .height(32.dp)
                                    .widthIn(min = 32.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    if (shareCount > 0L) {
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "$shareCount",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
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

    if (showPostOptionsSheet) {
        PostOptionsMenuSheet(
            post = post,
            currentUserId = currentUid,
            isPinnedToProfile = isPinnedPost,
            isArchived = isArchivedPost,
            onArchiveToggle = { isArchivedPost = !isArchivedPost },
            onEdit = {
                Toast.makeText(context, "Edit post options", Toast.LENGTH_SHORT).show()
            },
            onPinToggle = { isPinnedPost = !isPinnedPost },
            onRepost = {
                Toast.makeText(context, "Post reposted to profile!", Toast.LENGTH_SHORT).show()
            },
            onSaveToggle = { isSavedInCollections = !isSavedInCollections },
            isSaved = isSavedInCollections,
            onDelete = {
                showPostOptionsSheet = false
                onDeleteClick()
            },
            onReport = {
                showPostOptionsSheet = false
                Toast.makeText(context, "Post reported for review.", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { showPostOptionsSheet = false }
        )
    }
}

@Composable
private fun MediaPostVideoBackground(
    postId: String,
    videoUrl: String? = null,
    videoBase64: String = "",
    scale: Float = 1f,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    isActive: Boolean,
    muted: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val rawRemoteUrl = videoUrl?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    val remoteUrl = remember(rawRemoteUrl) {
        rawRemoteUrl?.let { com.example.data.CloudinaryMediaHelper.optimizeVideoUrl(it) }
    }
    val posterUrl = remember(rawRemoteUrl) {
        com.example.data.CloudinaryMediaHelper.videoPosterUrl(rawRemoteUrl)
    }
    var cachedVideoFile by remember(postId, remoteUrl, videoBase64) { mutableStateOf<File?>(null) }

    LaunchedEffect(postId, remoteUrl, videoBase64) {
        if (remoteUrl != null) {
            cachedVideoFile = null
            return@LaunchedEffect
        }
        cachedVideoFile = withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.cacheDir, "media_post_video_cache").apply { mkdirs() }
                val file = File(dir, "$postId.mp4")
                if (!file.exists() || file.length() < 256L) {
                    val bytes = Base64.decode(videoBase64, Base64.DEFAULT)
                    if (bytes.isEmpty()) return@runCatching null
                    FileOutputStream(file).use { it.write(bytes) }
                }
                file
            }.getOrNull()
        }
    }

    val mediaUri = remember(remoteUrl, cachedVideoFile?.absolutePath) {
        when {
            remoteUrl != null -> Uri.parse(remoteUrl)
            cachedVideoFile != null -> Uri.fromFile(cachedVideoFile)
            else -> null
        }
    }

    if (mediaUri == null) {
        Box(modifier = modifier.background(Color.Black)) {
            if (posterUrl.isNotBlank()) {
                AsyncImage(
                    model = posterUrl,
                    contentDescription = "Video poster",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        return
    }

    val exoPlayer = remember(mediaUri.toString()) {
        ExoPlayer.Builder(context)
            .setLoadControl(com.example.data.CloudinaryMediaHelper.buildFastLoadControl())
            .build()
            .apply {
                setMediaItem(MediaItem.fromUri(mediaUri))
                repeatMode = Player.REPEAT_MODE_ONE
                volume = if (muted) 0f else 1f
                prepare()
            }
    }

    LaunchedEffect(exoPlayer, isActive) {
        exoPlayer.playWhenReady = isActive
    }

    LaunchedEffect(exoPlayer, muted) {
        exoPlayer.volume = if (muted) 0f else 1f
    }

    DisposableEffect(exoPlayer) {
        onDispose { exoPlayer.release() }
    }

    Box(modifier = modifier.background(Color.Black).clipToBounds()) {
        if (posterUrl.isNotBlank()) {
            AsyncImage(
                model = posterUrl,
                contentDescription = "Video poster",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    )
            )
        }
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    exoPlayer.setVideoTextureView(this)
                }
            },
            update = { tv ->
                exoPlayer.setVideoTextureView(tv)
            },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offsetX,
                    translationY = offsetY
                )
        )
    }
}

