package com.example.ui.confessions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.DilKiBaatPost
import com.example.data.UiState
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.BannerAdView
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.stories.MusicLyricFontStyle
import com.example.ui.stories.StoryAudioPlayerController
import kotlin.math.abs

@Composable
fun DilKiBaatTab(
    viewModel: MeraSukoonViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val confessionsState by viewModel.confessions.collectAsState()
    val privateInfoState by viewModel.myPrivateInfo.collectAsState()
    @Suppress("UNUSED_VARIABLE")
    val privData = (privateInfoState as? UiState.Success)?.data

    // Auto-playing background music controller for the currently centered confession card
    val wallAudioPlayer = remember { StoryAudioPlayerController(context) }
    val listState = rememberLazyListState()
    var isLifecycleActive by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isLifecycleActive = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    isLifecycleActive = false
                    wallAudioPlayer.stop()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            wallAudioPlayer.stop()
        }
    }

    var showComposer by remember { mutableStateOf(false) }
    var rewardAdTitle by remember { mutableStateOf("") }
    var rewardAutoComplete by remember { mutableStateOf(false) }
    var pendingRewardAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val postsList = (confessionsState as? UiState.Success)?.data.orEmpty()
    val postsById = remember(postsList) { postsList.associateBy { it.id } }

    // Determine the visible confession card closest to the vertical center of the viewport
    val activeMusicPost by remember(postsById, showComposer, pendingRewardAction, isLifecycleActive) {
        derivedStateOf {
            if (!isLifecycleActive || showComposer || pendingRewardAction != null || postsById.isEmpty()) {
                return@derivedStateOf null
            }
            val layoutInfo = listState.layoutInfo
            val viewportStart = layoutInfo.viewportStartOffset
            val viewportEnd = layoutInfo.viewportEndOffset
            if (viewportEnd <= viewportStart) return@derivedStateOf null
            val viewportCenter = (viewportStart + viewportEnd) / 2

            val centeredItem = layoutInfo.visibleItemsInfo
                .asSequence()
                .filter { item ->
                    val key = item.key as? String ?: return@filter false
                    val postExists = key in postsById
                    val itemEnd = item.offset + item.size
                    val overlapsViewport = itemEnd > viewportStart && item.offset < viewportEnd
                    postExists && overlapsViewport
                }
                .minByOrNull { item ->
                    val itemCenter = item.offset + item.size / 2
                    abs(itemCenter - viewportCenter)
                }

            val post = (centeredItem?.key as? String)?.let { postsById[it] }
            if (post != null && post.hasMusic()) post else null
        }
    }

    LaunchedEffect(
        activeMusicPost?.id,
        activeMusicPost?.musicUrl,
        activeMusicPost?.musicAudioBase64,
        activeMusicPost?.musicStartMs,
        activeMusicPost?.musicDurationMs
    ) {
        val post = activeMusicPost
        if (post != null && post.hasMusic()) {
            wallAudioPlayer.start(
                streamUrl = post.musicUrl,
                audioBase64 = post.musicAudioBase64,
                startMs = post.musicStartMs,
                durationMs = post.musicDurationMs.coerceIn(3_000L, 30_000L),
                muted = false
            )
        } else {
            wallAudioPlayer.stop()
        }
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
                    onPosted = onSuccess
                )
            }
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

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            item(key = "dil_ki_baat_header") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = Color.White)
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dil Ki Baat ✨",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "100% Anonymous Card Studio • Live Sukoon Themes & Music",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Button(
                            onClick = {
                                wallAudioPlayer.stop()
                                showComposer = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("open_confession_composer_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Dil Ki Baat Likhein ✨", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }

            when (val state = confessionsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) { CircularProgressIndicator() }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        )
                    }
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("🕊️", fontSize = 34.sp)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Abhi koi Dil Ki Baat post nahi hai. Pehli anonymous card share karke shuruwat karein!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(state.data, key = { it.id }) { post ->
                            ConfessionCard(
                                post = post,
                                currentUid = viewModel.currentUserId,
                                onToggleReaction = { type -> viewModel.toggleConfessionReaction(post, type) },
                                onGoldHighlightClick = {
                                    rewardAdTitle = "Watch 1 Ad to Highlight Your Post in Gold for 2 Hours"
                                    rewardAutoComplete = false
                                    pendingRewardAction = { viewModel.highlightConfessionGold(post.id) }
                                },
                                onDeleteClick = {
                                    if (activeMusicPost?.id == post.id) {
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

        BannerAdView(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dil_ki_baat_banner_ad")
        )
    }
}

@Composable
private fun ConfessionCard(
    post: DilKiBaatPost,
    currentUid: String,
    onToggleReaction: (String) -> Unit,
    onGoldHighlightClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val isGold = post.isGoldHighlighted()
    val isAuthor = post.authorId.isNotBlank() && post.authorId == currentUid
    val canDelete = post.authorId == currentUid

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
        BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        border = goldBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isGold) 6.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confession_card_${post.id}")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            SukoonCardBackgroundLayer(
                theme = theme,
                customImageBase64 = post.customImageBase64,
                modifier = Modifier.matchParentSize()
            )
            SukoonLiveParticleCanvas(
                effect = effect,
                modifier = Modifier.matchParentSize()
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isGold) Color(0xFFFFB300).copy(alpha = 0.35f)
                                    else Color.White.copy(alpha = 0.18f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (isGold) "🌟" else "🕊️", fontSize = 16.sp)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = post.displayAlias.ifBlank { "Ek Anjaan Saathi" },
                                style = MaterialTheme.typography.labelLarge,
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

                    if (isGold) {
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

                    // Show delete icon ONLY to the post author on the public Dil Ki Baat wall
                    if (canDelete) {
                        IconButton(
                            onClick = onDeleteClick,
                            modifier = Modifier.testTag("delete_confession_button_${post.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Confession",
                                tint = Color(0xFFFF8A80),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Text(
                    text = post.text,
                    style = fontStyle.toTextStyle(16f),
                    color = Color.White,
                    modifier = Modifier.padding(vertical = 2.dp)
                )

                // Optional floating music lyrics line (ONLY when author enabled Show Lyrics)
                if (post.musicShowLyrics && !post.musicLyricsText.isNullOrBlank()) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.28f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confession_lyrics_overlay_${post.id}")
                    ) {
                        Text(
                            text = post.musicLyricsText,
                            style = MusicLyricFontStyle.fromId(post.musicFontStyle).toTextStyle(14f),
                            color = Color.White.copy(alpha = 0.94f),
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ReactionPill(
                            emoji = "❤️",
                            count = post.heartUserIds.size,
                            selected = currentUid in post.heartUserIds,
                            onClick = { onToggleReaction("HEART") }
                        )
                        ReactionPill(
                            emoji = "🫂",
                            count = post.hugUserIds.size,
                            selected = currentUid in post.hugUserIds,
                            onClick = { onToggleReaction("HUG") }
                        )
                        ReactionPill(
                            emoji = "✨",
                            count = post.sparkleUserIds.size,
                            selected = currentUid in post.sparkleUserIds,
                            onClick = { onToggleReaction("SPARKLE") }
                        )
                    }

                    if (isAuthor && !isGold) {
                        TextButton(
                            onClick = onGoldHighlightClick,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("gold_highlight_button_${post.id}")
                        ) {
                            Icon(Icons.Default.Star, contentDescription = null, tint = Color(0xFFFFD54F), modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Gold Pin (2h)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFE082))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReactionPill(
    emoji: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.30f),
        border = BorderStroke(1.dp, if (selected) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.20f)),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = emoji, fontSize = 13.sp)
            if (count > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        }
    }
}
