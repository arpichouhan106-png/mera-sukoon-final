package com.example.ui.stories

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import android.content.ContextWrapper
import android.graphics.Rect
import android.view.ViewTreeObserver
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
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
import androidx.core.view.WindowInsetsCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import android.content.Intent
import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ChatBubbleOutline
import com.example.data.ChatRequest
import com.example.data.ConnectionStatus
import com.example.data.PrivateChat
import com.example.data.ProfanityFilter
import com.example.data.StoryItem
import com.example.data.UserPublicProfile
import com.example.ui.ads.AdMobConfig
import com.example.ui.ads.InterstitialAdDialog
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.components.AvatarBadge
import com.example.ui.components.decodeBase64Bitmap
import com.example.ui.profile.FullHdDpViewerDialog
import com.google.firebase.firestore.FirebaseFirestore
import java.io.FileOutputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

data class AuthorStoryGroup(
    val authorId: String,
    val authorName: String,
    val authorUniqueId: String,
    val authorAvatarIndex: Long,
    val authorAvatarBase64: String?,
    val authorVipUntilMs: Long,
    val stories: List<StoryItem>,
    val hasUnseen: Boolean
)

val STORY_TEXT_GRADIENTS = listOf(
    listOf(Color(0xFF00695C), Color(0xFF26A69A)),
    listOf(Color(0xFF4A148C), Color(0xFFAB47BC)),
    listOf(Color(0xFFAD1457), Color(0xFFFF7043)),
    listOf(Color(0xFF1565C0), Color(0xFF26C6DA)),
    listOf(Color(0xFF2E7D32), Color(0xFF81C784)),
    listOf(Color(0xFF37474F), Color(0xFF78909C))
)

fun groupStoriesByAuthor(
    stories: List<StoryItem>,
    currentUserId: String
): List<AuthorStoryGroup> {
    val now = System.currentTimeMillis()
    val active = stories.filter { it.expiresAtMs > now }
    val grouped = active.groupBy { it.authorId }
    val result = grouped.map { (authorId, items) ->
        val sortedItems = items.sortedBy { it.createdAtMs }
        val latest = sortedItems.last()
        val hasUnseen = sortedItems.any { currentUserId !in it.viewerIds }
        AuthorStoryGroup(
            authorId = authorId,
            authorName = latest.authorName,
            authorUniqueId = latest.authorUniqueId,
            authorAvatarIndex = latest.authorAvatarIndex,
            authorAvatarBase64 = latest.authorAvatarBase64,
            authorVipUntilMs = latest.authorVipUntilMs,
            stories = sortedItems,
            hasUnseen = hasUnseen
        )
    }
    return result.sortedWith(
        compareByDescending<AuthorStoryGroup> { it.authorId == currentUserId }
            .thenByDescending { it.hasUnseen }
            .thenByDescending { it.stories.lastOrNull()?.createdAtMs ?: 0L }
    )
}

private fun createTempCameraUri(context: Context, isVideo: Boolean = false): Uri? {
    return try {
        val dir = File(context.cacheDir, "story_captures").apply { mkdirs() }
        val ext = if (isVideo) "mp4" else "jpg"
        val file = File(dir, "story_${System.currentTimeMillis()}.$ext")
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    } catch (_: Exception) {
        null
    }
}

private fun formatRelativeTime(createdAtMs: Long): String {
    if (createdAtMs <= 0L) return "Just now"
    val diffMs = (System.currentTimeMillis() - createdAtMs).coerceAtLeast(0L)
    val mins = diffMs / 60_000L
    val hours = mins / 60L
    return when {
        mins < 1L -> "Just now"
        mins < 60L -> "${mins}m ago"
        else -> "${hours}h ago"
    }
}

@Composable
fun GlowingAddStoryBadge(
    modifier: Modifier = Modifier,
    badgeSize: Dp = 24.dp,
    contentDescription: String? = "Add Story"
) {
    val infiniteTransition = rememberInfiniteTransition(label = "add_story_glow")
    val haloScale by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.38f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_scale"
    )
    val haloAlpha by infiniteTransition.animateFloat(
        initialValue = 0.62f,
        targetValue = 0.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_alpha"
    )

    val primary = MaterialTheme.colorScheme.primary
    val glowAccent = Color(0xFF00E5FF)

    Box(
        modifier = modifier.size(badgeSize + 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(badgeSize)
                .scale(haloScale)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            glowAccent.copy(alpha = haloAlpha),
                            primary.copy(alpha = haloAlpha * 0.6f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .size(badgeSize)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(primary, Color(0xFF00BFA5))
                    )
                )
                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = contentDescription,
                tint = Color.White,
                modifier = Modifier.size(badgeSize * 0.64f)
            )
        }
    }
}

@Composable
fun StoriesBar(
    myProfile: UserPublicProfile?,
    storyGroups: List<AuthorStoryGroup>,
    onAddStoryClick: () -> Unit,
    onOpenStoryGroup: (Int) -> Unit,
    modifier: Modifier = Modifier,
    currentUserId: String = myProfile?.userId.orEmpty(),
    onLoadMoreStories: () -> Unit = {}
) {
    val nowMs = System.currentTimeMillis()
    val myVip = myProfile?.hasActiveVipFrame(nowMs) == true
    val activeRingBrush = remember {
        Brush.linearGradient(
            listOf(Color(0xFF008069), Color(0xFF26C6DA), Color(0xFFFF7043), Color(0xFFFFB300))
        )
    }

    val effectiveMyUserId = currentUserId.ifBlank { myProfile?.userId.orEmpty() }
    val myGroupIndex = if (effectiveMyUserId.isNotEmpty()) {
        storyGroups.indexOfFirst { it.authorId == effectiveMyUserId }
    } else -1
    val myGroup = if (myGroupIndex >= 0) storyGroups[myGroupIndex] else null
    val otherIndexedGroups = remember(storyGroups, effectiveMyUserId) {
        storyGroups.mapIndexedNotNull { index, group ->
            if (effectiveMyUserId.isNotEmpty() && group.authorId == effectiveMyUserId) null else (index to group)
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("stories_bar")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Stories ✨",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = if (storyGroups.isEmpty()) "Share your moment" else "${storyGroups.size} active",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Spacer(modifier = Modifier.height(8.dp))

        val listState = rememberLazyListState()
        val shouldLoadMore by remember {
            derivedStateOf {
                val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
                val total = listState.layoutInfo.totalItemsCount
                total > 4 && lastVisible >= total - 3
            }
        }
        LaunchedEffect(shouldLoadMore) {
            if (shouldLoadMore) onLoadMoreStories()
        }

        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            item(key = "add_your_story") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(68.dp)
                ) {
                    Box(
                        modifier = Modifier.size(64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .align(Alignment.Center)
                                .then(
                                    when {
                                        myGroup == null -> Modifier
                                        myGroup.hasUnseen -> Modifier.border(2.6.dp, activeRingBrush, CircleShape)
                                        else -> Modifier.border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                    }
                                )
                                .padding(if (myGroup != null) 3.dp else 0.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = if (myGroup != null) "View Your Story" else "Add Story"
                                ) {
                                    if (myGroup != null) {
                                        onOpenStoryGroup(myGroupIndex)
                                    } else {
                                        onAddStoryClick()
                                    }
                                }
                                .testTag(if (myGroup != null) "story_ring_${myGroup.authorId}" else "add_story_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            AvatarBadge(
                                avatarIndex = myProfile?.avatarIndex ?: myGroup?.authorAvatarIndex ?: 0L,
                                avatarBase64 = myProfile?.avatarBase64 ?: myGroup?.authorAvatarBase64,
                                size = if (myGroup != null) 52.dp else 56.dp,
                                isVip = myVip || (myGroup != null && myGroup.authorVipUntilMs > nowMs)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(30.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Add Story",
                                    onClick = onAddStoryClick
                                )
                                .testTag("add_story_plus_badge"),
                            contentAlignment = Alignment.Center
                        ) {
                            GlowingAddStoryBadge(
                                badgeSize = 22.dp,
                                contentDescription = "Add Story"
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Your Story",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (myGroup?.hasUnseen == true) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                if (myGroup != null) {
                                    onOpenStoryGroup(myGroupIndex)
                                } else {
                                    onAddStoryClick()
                                }
                            }
                            .padding(horizontal = 2.dp, vertical = 1.dp)
                    )
                }
            }

            itemsIndexed(
                items = otherIndexedGroups,
                key = { _, (_, g) -> "story_group_${g.authorId}" }
            ) { _, (originalIndex, group) ->
                val isGroupVip = group.authorVipUntilMs > nowMs
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenStoryGroup(originalIndex) }
                        .testTag("story_ring_${group.authorId}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .padding(1.dp)
                            .then(
                                if (group.hasUnseen) {
                                    Modifier.border(2.6.dp, activeRingBrush, CircleShape)
                                } else {
                                    Modifier.border(2.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                }
                            )
                            .padding(3.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AvatarBadge(
                            avatarIndex = group.authorAvatarIndex,
                            avatarBase64 = group.authorAvatarBase64,
                            size = 52.dp,
                            isVip = isGroupVip
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = group.authorName,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (group.hasUnseen) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
fun StoryCreatorDialog(
    remainingPostsToday: Int,
    initialEditorMedia: Pair<String, Uri>? = null,
    availableFriends: List<Pair<String, String>> = emptyList(),
    onSearchUsers: (suspend (String) -> List<Pair<String, String>>)? = null,
    onPostPhotoStory: (imageBase64: String, caption: String, visibility: String, bypassDailyQuota: Boolean, onNeedAd: () -> Unit, onDone: () -> Unit) -> Unit = { _, _, _, _, _, done -> done() },
    @Suppress("UNUSED_PARAMETER")
    onPostTextStory: (caption: String, bgIndex: Long, visibility: String, bypassDailyQuota: Boolean, onNeedAd: () -> Unit, onDone: () -> Unit) -> Unit = { _, _, _, _, _, done -> done() },
    onPostRichStory: ((request: StoryPublishRequest, bypassDailyQuota: Boolean, onNeedAd: () -> Unit, onDone: () -> Unit) -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER")
    onUnlockExtraPostsReward: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var storyMode by remember { mutableStateOf(initialEditorMedia?.first ?: "PHOTO") } // "PHOTO", "VIDEO"
    var isPublishing by remember { mutableStateOf(false) }
    var visibility by remember { mutableStateOf("EVERYONE") } // "EVERYONE" or "FOLLOWERS"

    var pendingEditorMedia by remember(initialEditorMedia) { mutableStateOf<Pair<String, Uri>?>(initialEditorMedia) } // "PHOTO"/"VIDEO" to Uri
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraAction by remember { mutableStateOf("PHOTO") } // "PHOTO" or "VIDEO"
    var pendingDirectPublishAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var showContent by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { showContent = true }

    // 1. Photo Gallery Picker -> opens Full-Screen Story Editor (NEVER posts immediately)
    val photoGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingEditorMedia = "PHOTO" to uri
        }
    }

    // 2. Video Gallery Picker -> opens Full-Screen Story Editor (NEVER posts immediately)
    val videoGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pendingEditorMedia = "VIDEO" to uri
        }
    }

    // 3. Camera Photo Capture -> opens Full-Screen Story Editor
    val cameraPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        if (success && capturedUri != null) {
            pendingEditorMedia = "PHOTO" to capturedUri
        }
    }

    // 4. Camera Video Capture -> opens Full-Screen Story Editor
    val cameraVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CaptureVideo()
    ) { success ->
        val capturedUri = pendingCameraUri
        if (success && capturedUri != null) {
            pendingEditorMedia = "VIDEO" to capturedUri
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val isVid = pendingCameraAction == "VIDEO"
            val uri = createTempCameraUri(context, isVideo = isVid)
            if (uri != null) {
                pendingCameraUri = uri
                if (isVid) cameraVideoLauncher.launch(uri) else cameraPhotoLauncher.launch(uri)
            } else {
                onShowMessage("Camera file tayyar nahi ho saki.")
            }
        } else {
            onShowMessage("Camera permission zaroori hai photo ya video record karne ke liye.")
        }
    }

    fun launchCamera(mode: String) {
        pendingCameraAction = mode
        val isVid = mode == "VIDEO"
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            val uri = createTempCameraUri(context, isVideo = isVid)
            if (uri != null) {
                pendingCameraUri = uri
                if (isVid) cameraVideoLauncher.launch(uri) else cameraPhotoLauncher.launch(uri)
            } else {
                onShowMessage("Camera file tayyar nahi ho saki.")
            }
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun executePublish(request: StoryPublishRequest, bypassQuota: Boolean) {
        val invokePublish: (Boolean) -> Unit = { bypass ->
            isPublishing = true
            val onNeedAdCallback = {
                isPublishing = false
                pendingDirectPublishAction = {
                    isPublishing = true
                    if (onPostRichStory != null) {
                        onPostRichStory(request, true, {}) {
                            isPublishing = false
                            pendingEditorMedia = null
                            onDismiss()
                        }
                    } else if (request.storyType == "PHOTO" && !request.imageBase64.isNullOrBlank()) {
                        onPostPhotoStory(request.imageBase64, request.caption, request.visibility, true, {}) {
                            isPublishing = false
                            pendingEditorMedia = null
                            onDismiss()
                        }
                    } else {
                        isPublishing = false
                        pendingEditorMedia = null
                        onDismiss()
                    }
                }
            }
            val onDoneCallback = {
                isPublishing = false
                pendingEditorMedia = null
                onDismiss()
            }

            if (onPostRichStory != null) {
                onPostRichStory(request, bypass, onNeedAdCallback, onDoneCallback)
            } else if (request.storyType == "PHOTO" && !request.imageBase64.isNullOrBlank()) {
                onPostPhotoStory(request.imageBase64, request.caption, request.visibility, bypass, onNeedAdCallback, onDoneCallback)
            } else {
                onDoneCallback()
            }
        }

        if (!bypassQuota && remainingPostsToday <= 0) {
            // 3rd+ story: directly play Rewarded Video Ad with NO confirmation popup when tapping Share
            pendingDirectPublishAction = { invokePublish(true) }
        } else {
            invokePublish(bypassQuota)
        }
    }

    if (pendingDirectPublishAction != null) {
        RewardedVideoAdDialog(
            rewardTitle = "Publishing your Story ✨",
            autoCompleteFallback = true,
            onRewardEarned = {
                val publishNow = pendingDirectPublishAction
                pendingDirectPublishAction = null
                publishNow?.invoke()
            },
            onDismiss = {
                pendingDirectPublishAction = null
            }
        )
    }

    // Full-Screen Instagram-Style Story Editor for Photo & Video (opened immediately after picking)
    val editorPair = pendingEditorMedia
    if (editorPair != null) {
        StoryEditorDialog(
            initialMode = editorPair.first,
            mediaUri = editorPair.second,
            initialVisibility = visibility,
            availableFriends = availableFriends,
            onSearchUsers = onSearchUsers,
            isPublishing = isPublishing,
            onCancel = { pendingEditorMedia = null },
            onShare = { publishRequest ->
                executePublish(publishRequest, bypassQuota = false)
            },
            onError = { errMsg -> onShowMessage(errMsg) }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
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
            }
        }
        AnimatedVisibility(
            visible = showContent,
            enter = slideInHorizontally(
                initialOffsetX = { -it / 2 },
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
            ) + fadeIn(animationSpec = tween(durationMillis = 180))
        ) {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("story_creator_fullscreen")
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                // Full-Screen Header Bar
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Nayi Story Share Karein",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .weight(1f)
                                .padding(start = 10.dp)
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("story_creator_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {

                // 2 Mode Chips ONLY: Photo / Camera and Video (up to 30s)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilterChip(
                        selected = storyMode == "PHOTO",
                        onClick = { storyMode = "PHOTO" },
                        label = { Text("📷 Photo / Camera", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.weight(1f).testTag("story_mode_photo_chip")
                    )
                    FilterChip(
                        selected = storyMode == "VIDEO",
                        onClick = { storyMode = "VIDEO" },
                        label = { Text("🎥 Video", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier.weight(1f).testTag("story_mode_video_chip")
                    )
                }

                when (storyMode) {
                    "VIDEO" -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Video Story (5s to 30s Max) 🎥",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "30 seconds tak ki koi bhi video (5s, 10s, 20s, 30s) chunein ya record karein—Trim, Music 🎵 aur Text Editor ke saath!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            videoGalleryLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                            )
                                        },
                                        modifier = Modifier.weight(1f).testTag("story_video_gallery_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Pick Video")
                                    }
                                    OutlinedButton(
                                        onClick = { launchCamera("VIDEO") },
                                        modifier = Modifier.weight(1f).testTag("story_video_camera_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Record")
                                    }
                                }
                            }
                        }
                    }

                    else -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Full HD Photo / Camera Story ✨",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Photo select ya click karte hi Full-Screen Editor khulega jahan aap Zoom, Music 🎵 aur Text (Aa) add kar sakte hain.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            photoGalleryLauncher.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        modifier = Modifier.weight(1f).testTag("story_gallery_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Gallery")
                                    }
                                    OutlinedButton(
                                        onClick = { launchCamera("PHOTO") },
                                        modifier = Modifier.weight(1f).testTag("story_camera_button"),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Camera")
                                    }
                                }
                            }
                        }
                    }
                }

                // Story Visibility Pre-selection
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = visibility == "EVERYONE",
                        onClick = { visibility = "EVERYONE" },
                        leadingIcon = { Icon(Icons.Default.Public, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Everyone") },
                        modifier = Modifier.weight(1f).testTag("story_visibility_everyone")
                    )
                    FilterChip(
                        selected = visibility == "FOLLOWERS",
                        onClick = { visibility = "FOLLOWERS" },
                        leadingIcon = { Icon(Icons.Default.People, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        label = { Text("Followers Only") },
                        modifier = Modifier.weight(1f).testTag("story_visibility_followers")
                    )
                }
                }
            }
            }
        }
    }
}

@Composable
fun FloatingHeartBurst(
    trigger: Long,
    modifier: Modifier = Modifier
) {
    if (trigger <= 0L) return

    val animProgress = remember(trigger) { Animatable(0f) }

    LaunchedEffect(trigger) {
        animProgress.snapTo(0f)
        animProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 950, easing = FastOutSlowInEasing)
        )
    }

    val progress = animProgress.value
    if (progress in 0.001f..0.999f) {
        val hearts = remember(trigger) {
            listOf(
                Triple(-22.dp, 28.dp, -14f),
                Triple(0.dp, 36.dp, 0f),
                Triple(22.dp, 30.dp, 16f),
                Triple(-8.dp, 22.dp, -6f),
                Triple(12.dp, 24.dp, 8f)
            )
        }
        Box(
            modifier = modifier
                .padding(end = 16.dp, bottom = 72.dp),
            contentAlignment = Alignment.BottomEnd
        ) {
            hearts.forEachIndexed { i, (xOffset, size, rotation) ->
                val delayFraction = (i * 0.08f).coerceAtMost(0.35f)
                val itemProgress = ((progress - delayFraction) / (1f - delayFraction)).coerceIn(0f, 1f)
                if (itemProgress > 0f) {
                    val scale = if (itemProgress < 0.25f) (itemProgress / 0.25f) * 1.35f else (1.35f - (itemProgress - 0.25f) * 0.45f)
                    val alpha = (1f - (itemProgress * 1.15f).coerceAtMost(1f))
                    val yOffset = (-190.dp * itemProgress)
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = Color(0xFFFF2D55),
                        modifier = Modifier
                            .offset(x = xOffset, y = yOffset)
                            .scale(scale)
                            .graphicsLayer(rotationZ = rotation, alpha = alpha)
                            .size(size)
                    )
                }
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
fun StoryViewerDialog(
    storyGroups: List<AuthorStoryGroup>,
    initialGroupIndex: Int,
    currentUserId: String,
    currentUserUniqueId: String = "",
    firestore: FirebaseFirestore? = null,
    isGuestMode: Boolean = false,
    onMarkViewed: (StoryItem) -> Unit,
    onToggleLike: (StoryItem) -> Unit = {},
    onReplyToStory: (StoryItem, String, () -> Unit) -> Unit,
    onDeleteStory: (String, () -> Unit) -> Unit,
    onFetchViewerProfile: (String, (UserPublicProfile?) -> Unit) -> Unit,
    getConnectionState: (String) -> Pair<ConnectionStatus, ChatRequest?> = { ConnectionStatus.NONE to null },
    onSendFollowRequest: (UserPublicProfile, (String) -> Unit) -> Unit = { _, _ -> },
    onAcceptFollowRequest: (ChatRequest, (String) -> Unit) -> Unit = { _, _ -> },
    onOpenAuthorChat: (UserPublicProfile) -> Unit = {},
    onOpenOfficialHostChat: () -> Unit = {},
    acceptedChats: List<PrivateChat> = emptyList(),
    onSendStoryToFriend: (PrivateChat, StoryItem) -> Unit = { _, _ -> },
    onReshareStoryToMine: (StoryItem) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onRequireGoogleLogin: () -> Unit = {},
    onClose: () -> Unit
) {
    if (storyGroups.isEmpty()) {
        onClose()
        return
    }

    val context = LocalContext.current
    var groupIdx by remember { mutableIntStateOf(initialGroupIndex.coerceIn(0, storyGroups.lastIndex)) }
    var storyIdx by remember {
        val g = storyGroups[groupIdx]
        val firstUnseen = g.stories.indexOfFirst { currentUserId !in it.viewerIds }
        mutableIntStateOf(if (firstUnseen >= 0) firstUnseen else 0)
    }

    val currentGroup = storyGroups.getOrNull(groupIdx)
    val currentStory = currentGroup?.stories?.getOrNull(storyIdx)
    if (currentGroup == null || currentStory == null) {
        onClose()
        return
    }

    var progress by remember(currentStory.id) { mutableFloatStateOf(0f) }
    var isHoldingPause by remember { mutableStateOf(false) }
    var isReplyFocused by remember { mutableStateOf(false) }
    var replyText by remember { mutableStateOf("") }
    var showViewersSheet by remember { mutableStateOf(false) }
    var heartAnimationTrigger by remember { mutableLongStateOf(0L) }
    var showStoryAd by remember { mutableStateOf(false) }
    var showSongBottomSheet by remember(currentStory.id) { mutableStateOf(false) }
    var showStoryShareSheet by remember(currentStory.id) { mutableStateOf(false) }
    var showAuthorProfileSheet by remember(currentStory.id) { mutableStateOf(false) }
    var showAuthorFullHdDp by remember(currentStory.authorId) { mutableStateOf(false) }
    var authorProfilePreview by remember(currentStory.authorId) { mutableStateOf<UserPublicProfile?>(null) }
    var isLoadingAuthorProfile by remember(currentStory.authorId) { mutableStateOf(false) }
    var localRequestSent by remember(currentStory.authorId) { mutableStateOf(false) }
    var isSendingAuthorRequest by remember(currentStory.authorId) { mutableStateOf(false) }
    var isZoomed by remember(currentStory.id) { mutableStateOf(false) }
    var isMuted by remember(currentStory.id) { mutableStateOf(false) }
    val resolvedViewers = remember { mutableStateMapOf<String, UserPublicProfile?>() }
    val viewerCoroutineScope = rememberCoroutineScope()

    val focusManager = LocalFocusManager.current
    val isOwnStory = currentStory.authorId == currentUserId
    val isPaused = isHoldingPause || isReplyFocused || replyText.isNotEmpty() ||
        showViewersSheet || showStoryAd || showSongBottomSheet || showStoryShareSheet ||
        showAuthorProfileSheet || showAuthorFullHdDp || isZoomed

    val hasMusic = !currentStory.musicUrl.isNullOrBlank() ||
        !currentStory.musicAudioBase64.isNullOrBlank() ||
        !currentStory.musicTitle.isNullOrBlank()

    // Track whether video story is fully buffered & ready before starting music
    var resolvedVideoFile by remember(currentStory.id) { mutableStateOf<File?>(null) }
    var isLoadingVideo by remember(currentStory.id) { mutableStateOf(currentStory.storyType == "VIDEO") }
    var isVideoReady by remember(currentStory.id) { mutableStateOf(currentStory.storyType != "VIDEO") }
    var isVideoBuffering by remember(currentStory.id) { mutableStateOf(currentStory.storyType == "VIDEO") }
    var isVideoPlaying by remember(currentStory.id) { mutableStateOf(currentStory.storyType != "VIDEO") }
    var videoPlayer by remember(currentStory.id) { mutableStateOf<ExoPlayer?>(null) }

    // Music Playback Controller (for streamed iTunes tracks + Phone Audio Clips)
    val audioPlayer = remember { StoryAudioPlayerController(context) }
    val isSongReady by audioPlayer.isSongReady.collectAsState()
    val isSongBuffering by audioPlayer.isSongBuffering.collectAsState()
    val hasSongError by audioPlayer.hasSongError.collectAsState()
    val hasStreamableSong = hasMusic && (!currentStory.musicUrl.isNullOrBlank() || !currentStory.musicAudioBase64.isNullOrBlank())

    // Mutual two-way lock flags between Video, Song, and Top Progress Bar:
    // 1. Song must NEVER start before Video is loaded & ready.
    // 2. If Video pauses/buffers/user holds -> pause Song & Progress Bar.
    // 3. If Song isn't ready or buffers -> pause Video & Progress Bar.
    // 4. Resume both + Progress Bar together when BOTH Video & Song are ready and unpaused.
    val isVideoReadyForAudio = currentStory.storyType != "VIDEO" || (isVideoReady && !isLoadingVideo)
    val isVideoPausedOrBuffering = currentStory.storyType == "VIDEO" && (!isVideoReady || isLoadingVideo || isVideoBuffering)
    val isSongBlocked = hasStreamableSong && !hasSongError && (!isSongReady || isSongBuffering)

    val shouldPauseVideo = isPaused || isLoadingVideo || isSongBlocked
    val shouldPauseSong = isPaused || isVideoPausedOrBuffering ||
        (currentStory.storyType == "VIDEO" && videoPlayer != null && !isVideoPlaying && !isSongBlocked)
    val shouldPauseProgress = isPaused || isVideoPausedOrBuffering || isSongBlocked ||
        (currentStory.storyType == "VIDEO" && !isVideoPlaying)

    DisposableEffect(currentStory.id, currentStory.musicUrl, currentStory.musicAudioBase64, isVideoReadyForAudio) {
        if (hasStreamableSong && isVideoReadyForAudio) {
            val matchingTrackIdx = SOOTHING_ONLINE_TRACKS.indexOfFirst { it.title == currentStory.musicTitle }
                .takeIf { it >= 0 } ?: 0
            val clipDurMs = currentStory.musicDurationMs.takeIf { it in 3_000L..30_000L } ?: 15_000L
            audioPlayer.start(
                streamUrl = currentStory.musicUrl,
                audioBase64 = currentStory.musicAudioBase64,
                startMs = currentStory.musicStartMs,
                durationMs = clipDurMs,
                synthPresetIndex = matchingTrackIdx,
                muted = isMuted
            )
            audioPlayer.setPaused(shouldPauseSong)
        } else {
            audioPlayer.stop()
        }
        onDispose {
            audioPlayer.stop()
        }
    }
    LaunchedEffect(currentStory.id, shouldPauseSong, isVideoReadyForAudio, hasStreamableSong) {
        if (hasStreamableSong && isVideoReadyForAudio) {
            audioPlayer.setPaused(shouldPauseSong)
        }
    }

    // Real LRCLIB synced lyrics with graceful fallback to dynamic 7-minute timeline
    var realStorySyncedLyrics by remember(currentStory.id, currentStory.musicTitle, currentStory.musicArtist) {
        mutableStateOf<List<TimedLyricLine>?>(null)
    }
    LaunchedEffect(currentStory.id, currentStory.musicTitle, currentStory.musicArtist, currentStory.musicShowLyrics) {
        if (currentStory.musicShowLyrics && !currentStory.musicTitle.isNullOrBlank()) {
            val fetched = fetchSyncedLyricsFromLrcLib(
                title = currentStory.musicTitle.orEmpty(),
                artist = currentStory.musicArtist.orEmpty(),
                totalDurationMs = maxOf(
                    MAX_DYNAMIC_LYRICS_DURATION_MS,
                    currentStory.musicStartMs + currentStory.musicDurationMs
                )
            )
            if (!fetched.isNullOrEmpty()) {
                realStorySyncedLyrics = fetched
            }
        }
    }
    val storyTimedLyrics = remember(
        realStorySyncedLyrics,
        currentStory.id,
        currentStory.musicTitle,
        currentStory.musicArtist,
        currentStory.musicStartMs,
        currentStory.musicDurationMs
    ) {
        if (currentStory.musicShowLyrics && (!currentStory.musicTitle.isNullOrBlank() || !currentStory.musicLyricsText.isNullOrBlank())) {
            realStorySyncedLyrics ?: buildTimedLyricLines(
                title = currentStory.musicTitle.orEmpty().ifBlank { "Sukoon Melody" },
                artist = currentStory.musicArtist.orEmpty(),
                totalDurationMs = maxOf(
                    MAX_DYNAMIC_LYRICS_DURATION_MS,
                    currentStory.musicStartMs + currentStory.musicDurationMs
                )
            )
        } else {
            emptyList()
        }
    }
    var currentMusicPosMs by remember(currentStory.id) {
        mutableLongStateOf(currentStory.musicStartMs.coerceAtLeast(0L))
    }
    LaunchedEffect(currentStory.id, shouldPauseProgress, hasMusic, currentStory.musicStartMs, currentStory.musicDurationMs) {
        if (!currentStory.musicShowLyrics || storyTimedLyrics.isEmpty()) return@LaunchedEffect
        val baseStartMs = currentStory.musicStartMs.coerceAtLeast(0L)
        val clipSpanMs = currentStory.musicDurationMs.takeIf { it > 0L } ?: 15_000L
        while (true) {
            if (!shouldPauseProgress) {
                val playerPos = audioPlayer.getCurrentPositionMs()
                currentMusicPosMs = if (playerPos > baseStartMs) {
                    playerPos.coerceIn(0L, MAX_DYNAMIC_LYRICS_DURATION_MS)
                } else {
                    (baseStartMs + (progress * clipSpanMs).toLong())
                        .coerceIn(0L, MAX_DYNAMIC_LYRICS_DURATION_MS)
                }
            }
            delay(120L)
        }
    }
    val activeStoryLyricIdx = remember(storyTimedLyrics, currentMusicPosMs) {
        findTimedLyricIndex(storyTimedLyrics, currentMusicPosMs)
    }
    val activeStoryLyricLine = storyTimedLyrics.getOrNull(activeStoryLyricIdx)?.text
        ?: currentStory.musicLyricsText.orEmpty()

    LaunchedEffect(currentStory.id) {
        if (currentStory.storyType == "VIDEO") {
            isLoadingVideo = true
            isVideoReady = false
            isVideoBuffering = true
            isVideoPlaying = false
            val file = resolveVideoFileForPlayback(context, currentStory, firestore)
            resolvedVideoFile = file
            isLoadingVideo = false
        } else {
            resolvedVideoFile = null
            isLoadingVideo = false
            isVideoReady = true
            isVideoBuffering = false
            isVideoPlaying = true
        }
    }

    DisposableEffect(currentStory.id, resolvedVideoFile) {
        val file = resolvedVideoFile
        if (currentStory.storyType == "VIDEO" && file != null) {
            val listener = object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    when (playbackState) {
                        Player.STATE_READY -> {
                            isVideoReady = true
                            isVideoBuffering = false
                        }
                        Player.STATE_BUFFERING -> {
                            isVideoBuffering = true
                        }
                        Player.STATE_ENDED -> {
                            isVideoBuffering = false
                            isVideoPlaying = false
                        }
                        else -> Unit
                    }
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    isVideoPlaying = isPlaying
                }
            }
            val player = ExoPlayer.Builder(context).build().apply {
                addListener(listener)
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                repeatMode = Player.REPEAT_MODE_OFF
                // Default to sound ON unless user muted or attached background music
                volume = if (isMuted || hasMusic) 0f else 1f
                playWhenReady = !shouldPauseVideo
                prepare()
            }
            videoPlayer = player
            onDispose {
                player.removeListener(listener)
                player.release()
                if (videoPlayer === player) videoPlayer = null
            }
        } else {
            onDispose { }
        }
    }

    LaunchedEffect(videoPlayer, shouldPauseVideo) {
        val vp = videoPlayer ?: return@LaunchedEffect
        if (shouldPauseVideo) {
            vp.playWhenReady = false
            vp.pause()
        } else {
            vp.playWhenReady = true
            vp.play()
        }
    }
    LaunchedEffect(isMuted, videoPlayer, hasMusic) {
        audioPlayer.setMuted(isMuted)
        videoPlayer?.volume = if (isMuted || hasMusic) 0f else 1f
    }

    fun advanceNext(fromSwipeOrTap: Boolean) {
        val g = storyGroups.getOrNull(groupIdx) ?: run { onClose(); return }
        if (storyIdx + 1 < g.stories.size) {
            storyIdx++
        } else if (groupIdx + 1 < storyGroups.size) {
            groupIdx++
            storyIdx = 0
        } else {
            onClose()
        }
    }

    fun goPrevious() {
        if (storyIdx > 0) {
            storyIdx--
        } else if (groupIdx > 0) {
            groupIdx--
            storyIdx = (storyGroups[groupIdx].stories.lastIndex).coerceAtLeast(0)
        } else {
            progress = 0f
            videoPlayer?.seekTo(0L)
        }
    }

    BackHandler {
        when {
            showAuthorFullHdDp -> showAuthorFullHdDp = false
            showAuthorProfileSheet -> showAuthorProfileSheet = false
            showSongBottomSheet -> showSongBottomSheet = false
            showViewersSheet -> showViewersSheet = false
            isReplyFocused -> focusManager.clearFocus()
            else -> onClose()
        }
    }

    LaunchedEffect(currentStory.id) {
        onMarkViewed(currentStory)
        if (AdMobConfig.recordStoryViewedAndShouldShowInterstitial()) {
            showStoryAd = true
        }
    }

    // Dynamic Progress Bar Sync:
    // - Video Stories sync cleanly to exact ExoPlayer position / duration and pause whenever Video or Song pauses/buffers
    // - Photo/Text Stories with Music wait for Song readiness & advance smoothly up to 15s (without music: 5s)
    LaunchedEffect(currentStory.id, shouldPauseProgress, videoPlayer, isLoadingVideo) {
        if (currentStory.storyType == "VIDEO") {
            val expectedDurationMs = currentStory.videoDurationMs.coerceIn(2_000L, 30_000L)
            while (progress < 1f) {
                val vp = videoPlayer
                val reachedEnd = vp != null && vp.playbackState == Player.STATE_ENDED
                if (reachedEnd) {
                    progress = 1f
                    break
                }
                if (shouldPauseProgress || isLoadingVideo) {
                    delay(80L)
                } else {
                    if (vp != null) {
                        val dur = vp.duration.takeIf { it > 0L } ?: expectedDurationMs
                        val pos = vp.currentPosition.coerceAtLeast(0L)
                        progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                    }
                    delay(50L)
                }
            }
            if (!isPaused && progress >= 1f) {
                advanceNext(fromSwipeOrTap = false)
            }
        } else {
            val totalMs = if (!currentStory.musicTitle.isNullOrBlank()) {
                currentStory.musicDurationMs.takeIf { it in 3_000L..30_000L } ?: 15_000L
            } else {
                5_000L
            }
            val stepMs = 50L
            val delta = stepMs.toFloat() / totalMs.toFloat()
            while (progress < 1f) {
                if (shouldPauseProgress) {
                    delay(80L)
                } else {
                    delay(stepMs)
                    progress = (progress + delta).coerceAtMost(1f)
                }
            }
            if (!isPaused && progress >= 1f) {
                advanceNext(fromSwipeOrTap = false)
            }
        }
    }

    if (showStoryAd) {
        InterstitialAdDialog(
            onDismiss = { showStoryAd = false }
        )
    }

    LaunchedEffect(currentStory.id, currentStory.viewerIds, currentStory.likes, isOwnStory, showViewersSheet) {
        if (isOwnStory) {
            val prioritizedUids = (currentStory.likes.asReversed() + currentStory.viewerIds.asReversed()).distinct()
            val uidsToFetch = if (showViewersSheet) prioritizedUids else prioritizedUids.take(3)
            uidsToFetch.forEach { uid ->
                if (!resolvedViewers.containsKey(uid)) {
                    onFetchViewerProfile(uid) { prof -> resolvedViewers[uid] = prof }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        val viewerDialogView = LocalView.current
        val density = LocalDensity.current
        var detectedImeBottomPx by remember { mutableIntStateOf(0) }

        DisposableEffect(viewerDialogView) {
            val window = (viewerDialogView as? DialogWindowProvider ?: viewerDialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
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
            val decorView = window?.decorView ?: viewerDialogView
            val activityDecorView = hostActivity?.window?.decorView

            val layoutListener = ViewTreeObserver.OnGlobalLayoutListener {
                val decorH = decorView.height
                val activityH = activityDecorView?.height ?: decorH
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .testTag("story_viewer_dialog")
        ) {
            // Story Body + Left/Right Tap & Long-Press Pause
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(currentStory.id) {
                        detectTapGestures(
                            onPress = {
                                isHoldingPause = true
                                tryAwaitRelease()
                                isHoldingPause = false
                            },
                            onDoubleTap = {
                                heartAnimationTrigger = System.currentTimeMillis()
                                if (currentUserId !in currentStory.likes) {
                                    onToggleLike(currentStory)
                                }
                            },
                            onTap = { offset ->
                                if (isReplyFocused) {
                                    focusManager.clearFocus()
                                } else if (offset.x < size.width * 0.35f) {
                                    goPrevious()
                                } else {
                                    advanceNext(fromSwipeOrTap = true)
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                val viewerWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                val viewerHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

                when (currentStory.storyType) {
                    "PHOTO" -> {
                        val bmp = remember(currentStory.imageBase64) { decodeBase64Bitmap(currentStory.imageBase64) }
                        if (bmp != null) {
                            var zoomScale by remember(currentStory.id) { mutableFloatStateOf(1f) }
                            var panOffset by remember(currentStory.id) { mutableStateOf(Offset.Zero) }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xFF0F141A))
                                    .pointerInput(currentStory.id) {
                                        awaitEachGesture {
                                            do {
                                                val event = awaitPointerEvent()
                                                val pressedCount = event.changes.count { it.pressed }
                                                if (pressedCount >= 2 || zoomScale > 1.01f) {
                                                    val zoomChange = event.calculateZoom()
                                                    val panChange = event.calculatePan()
                                                    val newScale = (zoomScale * zoomChange).coerceIn(1f, 3f)
                                                    zoomScale = newScale
                                                    isZoomed = newScale > 1.02f
                                                    if (newScale <= 1.01f) {
                                                        panOffset = Offset.Zero
                                                    } else {
                                                        panOffset += panChange
                                                    }
                                                    if (pressedCount >= 2 || zoomChange != 1f || panChange != Offset.Zero) {
                                                        event.changes.forEach { it.consume() }
                                                    }
                                                }
                                            } while (event.changes.any { it.pressed })
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = currentStory.caption.ifBlank { "Full HD Photo Story" },
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer(
                                            scaleX = zoomScale,
                                            scaleY = zoomScale,
                                            translationX = panOffset.x,
                                            translationY = panOffset.y
                                        )
                                )
                            }
                        } else {
                            Text("Image unavailable", color = Color.White)
                        }
                    }

                    "VIDEO" -> {
                        val vp = videoPlayer
                        if (isLoadingVideo) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = Color(0xFF26A69A))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("Loading Video Story...", color = Color.White.copy(alpha = 0.8f), fontSize = 13.sp)
                            }
                        } else if (vp != null) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                AndroidView(
                                    factory = { ctx ->
                                        PlayerView(ctx).apply {
                                            player = vp
                                            useController = false
                                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        }
                                    },
                                    update = { view ->
                                        if (view.player !== vp) view.player = vp
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                                if ((isVideoBuffering || isSongBlocked) && !isPaused) {
                                    CircularProgressIndicator(
                                        color = Color.White.copy(alpha = 0.85f),
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier
                                            .align(Alignment.Center)
                                            .size(36.dp)
                                    )
                                }
                            }
                        } else {
                            Text("Video unavailable", color = Color.White)
                        }
                    }

                    else -> {
                        val palette = STORY_TEXT_GRADIENTS[currentStory.bgStyleIndex.toInt().coerceIn(0, STORY_TEXT_GRADIENTS.lastIndex)]
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Brush.verticalGradient(palette))
                                .padding(horizontal = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = currentStory.caption,
                                color = Color.White,
                                fontSize = 24.sp,
                                lineHeight = 32.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                // Draggable "Aa" Text Overlay if present
                val overlay = currentStory.overlayText
                if (!overlay.isNullOrBlank()) {
                    val xPx = (currentStory.overlayTextX.toFloat() * viewerWidthPx).roundToInt()
                    val yPx = (currentStory.overlayTextY.toFloat() * viewerHeightPx).roundToInt()
                    val overlayColor = Color(currentStory.overlayTextColor.toInt())
                    val overlayFontStyle = StoryOverlayFontStyle.fromId(currentStory.overlayTextFont)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(
                                    (xPx - 110).coerceIn(16, (viewerWidthPx - 140).toInt().coerceAtLeast(16)),
                                    (yPx - 28).coerceIn(90, (viewerHeightPx - 120).toInt().coerceAtLeast(90))
                                )
                            }
                            .background(
                                overlayFontStyle.backdropColorFor(overlayColor),
                                RoundedCornerShape(10.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = overlay,
                            style = overlayFontStyle.buildTextStyle(
                                textColor = overlayColor,
                                fontSize = 23.sp
                            )
                        )
                    }
                }

                // Optional Floating Live Synced Music Lyrics (0..420s timeline synced to playback)
                if (currentStory.musicShowLyrics && storyTimedLyrics.isNotEmpty()) {
                    val lyricStyle = MusicLyricFontStyle.fromId(currentStory.musicFontStyle)
                    val bottomOffsetDp = if (currentStory.storyType != "TEXT" && currentStory.caption.isNotBlank()) 176.dp else 120.dp
                    val baseStyle = lyricStyle.toTextStyle(18f)
                    val prevLine = storyTimedLyrics.getOrNull(activeStoryLyricIdx - 1)?.text
                    val nextLine = storyTimedLyrics.getOrNull(activeStoryLyricIdx + 1)?.text
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(start = 24.dp, end = 24.dp, bottom = bottomOffsetDp)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showSongBottomSheet = true }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .testTag("story_viewer_lyrics_overlay")
                    ) {
                        if (!prevLine.isNullOrBlank()) {
                            Text(
                                text = prevLine,
                                style = baseStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Normal),
                                color = Color.White.copy(alpha = 0.42f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        AnimatedContent(
                            targetState = activeStoryLyricIdx,
                            transitionSpec = {
                                (fadeIn(tween(260)) + slideInVertically(tween(260)) { it / 2 }) togetherWith
                                    (fadeOut(tween(200)) + slideOutVertically(tween(200)) { -it / 2 })
                            },
                            label = "storySyncedLyricLine"
                        ) { lineIdx ->
                            val lineText = storyTimedLyrics.getOrNull(lineIdx)?.text
                                ?: currentStory.musicLyricsText.orEmpty()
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
                                color = Color.White.copy(alpha = 0.48f),
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Bottom Caption for Photo / Video Stories
                if (currentStory.storyType != "TEXT" && currentStory.caption.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(start = 20.dp, end = 20.dp, bottom = 112.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.Black.copy(alpha = 0.58f))
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = currentStory.caption,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyLarge,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Top Segmented Progress Bars + Header + Optional Music Badge Pill
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Black.copy(alpha = 0.34f),
                                Color.Transparent
                            )
                        )
                    )
                    .statusBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    currentGroup.stories.forEachIndexed { idx, _ ->
                        val barProgress = when {
                            idx < storyIdx -> 1f
                            idx == storyIdx -> progress
                            else -> 0f
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(Color.White.copy(alpha = 0.35f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(barProgress)
                                    .background(Color.White)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isAuthorClickable = !isOwnStory && currentGroup.authorId.isNotBlank()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .weight(1f)
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(12.dp))
                            .then(
                                if (isAuthorClickable) {
                                    Modifier.clickable(
                                        role = Role.Button,
                                        onClickLabel = "Open ${currentGroup.authorName} profile",
                                        onClick = { showAuthorProfileSheet = true }
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .padding(vertical = 3.dp, horizontal = 2.dp)
                            .testTag("story_author_header")
                    ) {
                        AvatarBadge(
                            avatarIndex = currentGroup.authorAvatarIndex,
                            avatarBase64 = currentGroup.authorAvatarBase64,
                            size = 38.dp,
                            isVip = currentGroup.authorVipUntilMs > System.currentTimeMillis()
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = currentGroup.authorName,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = formatRelativeTime(currentStory.createdAtMs),
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = currentGroup.authorUniqueId,
                                    color = Color.White.copy(alpha = 0.85f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "•",
                                    color = Color.White.copy(alpha = 0.6f),
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (currentStory.visibility == "FOLLOWERS") "Followers Only" else "Everyone",
                                    color = Color.White.copy(alpha = 0.8f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1
                                )
                            }
                            if (currentStory.originalAuthorUsername.isNotBlank()) {
                                Spacer(modifier = Modifier.height(3.dp))
                                Surface(
                                    color = Color.Black.copy(alpha = 0.42f),
                                    shape = RoundedCornerShape(10.dp),
                                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.35f)),
                                    modifier = Modifier.testTag("story_reshared_author_badge")
                                ) {
                                    Text(
                                        text = "🔁 Story by @${currentStory.originalAuthorUsername.removePrefix("@")}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (!currentStory.musicTitle.isNullOrBlank()) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            color = Color.Black.copy(alpha = 0.45f),
                            shape = CircleShape,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Show Song Details",
                                    onClick = { showSongBottomSheet = true }
                                )
                                .testTag("story_header_music_icon")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("🎵", fontSize = 12.sp)
                            }
                        }
                    }

                    if (currentStory.storyType == "VIDEO" || hasMusic) {
                        IconButton(
                            onClick = { isMuted = !isMuted },
                            modifier = Modifier.testTag("story_viewer_mute_button")
                        ) {
                            Icon(
                                imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                contentDescription = if (isMuted) "Unmute Audio" else "Mute Audio",
                                tint = Color.White
                            )
                        }
                    }

                    if (currentStory.authorId == currentUserId) {
                        IconButton(
                            onClick = {
                                onDeleteStory(currentStory.id) {
                                    if (currentGroup.stories.size <= 1) {
                                        onClose()
                                    } else {
                                        storyIdx = 0
                                    }
                                }
                            },
                            modifier = Modifier.testTag("delete_own_story_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Story",
                                tint = Color.White
                            )
                        }
                    }

                    IconButton(
                        onClick = { showStoryShareSheet = true },
                        modifier = Modifier.testTag("story_viewer_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share Story",
                            tint = Color.White
                        )
                    }

                    IconButton(onClick = onClose, modifier = Modifier.testTag("close_story_viewer_button")) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Story",
                            tint = Color.White
                        )
                    }
                }
            }

            // Bottom Footer: Viewers (own story) or Quick Reply (other's story)
            // Floating Hearts Particle Burst Container
            FloatingHeartBurst(
                trigger = heartAnimationTrigger,
                modifier = Modifier.fillMaxSize()
            )

            // Bottom Footer: Seen by X (own story) or Send message + Heart Like (other's story)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.42f),
                                Color.Black.copy(alpha = 0.78f)
                            )
                        )
                    )
            ) {
                if (isOwnStory) {
                    val previewUids = remember(currentStory.viewerIds, currentStory.likes) {
                        (currentStory.likes.asReversed() + currentStory.viewerIds.asReversed())
                            .distinct()
                            .take(3)
                    }
                    val hasAnyLikes = currentStory.likes.isNotEmpty()

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 24.dp)
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        Surface(
                            color = Color.Black.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(24.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Seen by ${currentStory.viewerIds.size}",
                                    onClick = { showViewersSheet = true }
                                )
                                .testTag("story_viewers_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (previewUids.isNotEmpty()) {
                                    Box(
                                        modifier = Modifier
                                            .width((26 + (previewUids.size - 1) * 16).dp)
                                            .height(28.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        previewUids.forEachIndexed { idx, uid ->
                                            val prof = resolvedViewers[uid]
                                            val likedByThisUser = uid in currentStory.likes
                                            Box(
                                                modifier = Modifier
                                                    .offset(x = (idx * 16).dp)
                                                    .size(26.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(25.dp)
                                                        .border(1.5.dp, Color(0xFF141B20), CircleShape)
                                                        .padding(1.dp)
                                                        .clip(CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    AvatarBadge(
                                                        avatarIndex = prof?.avatarIndex ?: 0L,
                                                        avatarBase64 = prof?.avatarBase64,
                                                        size = 23.dp,
                                                        isVip = prof?.hasActiveVipFrame() == true
                                                    )
                                                }
                                                if (likedByThisUser) {
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.BottomEnd)
                                                            .size(12.dp)
                                                            .clip(CircleShape)
                                                            .background(Color(0xFFFF2D55))
                                                            .border(1.dp, Color(0xFF141B20), CircleShape),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Favorite,
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(7.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                } else {
                                    Icon(
                                        imageVector = Icons.Default.Visibility,
                                        contentDescription = "Seen by",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                }

                                Text(
                                    text = "Seen by ${currentStory.viewerIds.size}",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                                if (hasAnyLikes) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Favorite,
                                        contentDescription = "${currentStory.likes.size} Likes",
                                        tint = Color(0xFFFF2D55),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    val isLikedByMe = currentUserId in currentStory.likes
                    val heartScale = remember { Animatable(1f) }
                    val coroutineScope = rememberCoroutineScope()

                    val submitReply = {
                        val textToSend = replyText.trim()
                        if (textToSend.isNotEmpty()) {
                            if (ProfanityFilter.containsProfanity(textToSend)) {
                                Toast.makeText(
                                    context,
                                    "Kripya shisht bhasha ka upyog karein.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                // Optimistic UI: clear input, resume timer, and confirm immediately
                                replyText = ""
                                isReplyFocused = false
                                focusManager.clearFocus()
                                Toast.makeText(context, "Reply sent ❤️", Toast.LENGTH_SHORT).show()
                                onReplyToStory(currentStory, textToSend) {}
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .padding(bottom = 28.dp)
                            .padding(bottom = extraImeFallbackDp)
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { if (it.length <= 200) replyText = it },
                            placeholder = {
                                Text("Send message...", color = Color.White.copy(alpha = 0.78f))
                            },
                            trailingIcon = if (replyText.trim().isNotEmpty()) {
                                {
                                    IconButton(
                                        onClick = submitReply,
                                        modifier = Modifier.testTag("story_quick_reply_send")
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.Send,
                                            contentDescription = "Send Reply",
                                            tint = Color(0xFF80CBC4)
                                        )
                                    }
                                }
                            } else null,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { submitReply() }),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedContainerColor = Color.Black.copy(alpha = 0.52f),
                                unfocusedContainerColor = Color.Black.copy(alpha = 0.36f),
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.65f),
                                cursorColor = Color.White
                            ),
                            shape = RoundedCornerShape(26.dp),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { isReplyFocused = it.isFocused }
                                .testTag("story_quick_reply_input")
                        )

                        // Prominent Clickable Heart (❤️) Like button right beside reply input
                        IconButton(
                            onClick = {
                                val willBeLiked = !isLikedByMe
                                if (willBeLiked) {
                                    heartAnimationTrigger = System.currentTimeMillis()
                                }
                                coroutineScope.launch {
                                    heartScale.snapTo(0.72f)
                                    heartScale.animateTo(
                                        targetValue = 1.35f,
                                        animationSpec = spring(dampingRatio = 0.38f, stiffness = 500f)
                                    )
                                    heartScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(dampingRatio = 0.6f)
                                    )
                                }
                                onToggleLike(currentStory)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .scale(heartScale.value)
                                .clip(CircleShape)
                                .background(
                                    if (isLikedByMe) Color(0xFFFF2D55).copy(alpha = 0.28f)
                                    else Color.Black.copy(alpha = 0.42f)
                                )
                                .border(
                                    1.2.dp,
                                    if (isLikedByMe) Color(0xFFFF2D55).copy(alpha = 0.75f)
                                    else Color.White.copy(alpha = 0.45f),
                                    CircleShape
                                )
                                .testTag("story_like_button")
                        ) {
                            Icon(
                                imageVector = if (isLikedByMe) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                contentDescription = if (isLikedByMe) "Unlike Story" else "Like Story",
                                tint = if (isLikedByMe) Color(0xFFFF2D55) else Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showViewersSheet && isOwnStory) {
        StoryActivityBottomSheet(
            viewerIds = currentStory.viewerIds,
            likes = currentStory.likes,
            currentUserId = currentUserId,
            resolvedProfiles = resolvedViewers,
            onDismiss = { showViewersSheet = false }
        )
    }

    if (showSongBottomSheet && !currentStory.musicTitle.isNullOrBlank()) {
        StorySongDetailsBottomSheet(
            title = currentStory.musicTitle.orEmpty(),
            artist = currentStory.musicArtist.orEmpty(),
            coverUrl = currentStory.musicCoverUrl,
            lyrics = activeStoryLyricLine.ifBlank { currentStory.musicLyricsText },
            isMuted = isMuted,
            onToggleMute = { isMuted = !isMuted },
            onDismiss = { showSongBottomSheet = false }
        )
    }

    LaunchedEffect(showAuthorProfileSheet, currentGroup.authorId) {
        if (showAuthorProfileSheet && !isOwnStory && authorProfilePreview == null && !isLoadingAuthorProfile) {
            isLoadingAuthorProfile = true
            onFetchViewerProfile(currentGroup.authorId) { fetched ->
                authorProfilePreview = fetched
                isLoadingAuthorProfile = false
            }
        }
    }

    val authorFallbackProfile = remember(currentGroup) {
        UserPublicProfile(
            id = currentGroup.authorId,
            userId = currentGroup.authorId,
            nickname = currentGroup.authorName,
            uniqueId = currentGroup.authorUniqueId,
            username = currentGroup.authorUniqueId.removePrefix("@"),
            avatarIndex = currentGroup.authorAvatarIndex,
            avatarBase64 = currentGroup.authorAvatarBase64,
            vipFrameUntilMs = currentGroup.authorVipUntilMs
        )
    }
    val displayAuthorProfile = authorProfilePreview ?: authorFallbackProfile

    if (showAuthorFullHdDp) {
        FullHdDpViewerDialog(
            nickname = displayAuthorProfile.publicDisplayName(),
            uniqueId = displayAuthorProfile.uniqueId,
            avatarIndex = displayAuthorProfile.avatarIndex,
            avatarBase64 = displayAuthorProfile.avatarBase64,
            isVip = displayAuthorProfile.hasActiveVipFrame(),
            onDismiss = { showAuthorFullHdDp = false }
        )
    }

    if (showAuthorProfileSheet && !isOwnStory) {
        val (connStatus, connReq) = getConnectionState(displayAuthorProfile.userId)
        val effectiveStatus = if (connStatus == ConnectionStatus.NONE && localRequestSent) {
            ConnectionStatus.PENDING_SENT
        } else {
            connStatus
        }

        StoryAuthorProfileBottomSheet(
            profile = displayAuthorProfile,
            isLoadingProfile = isLoadingAuthorProfile,
            connectionStatus = effectiveStatus,
            isSendingRequest = isSendingAuthorRequest,
            onPreviewFullHdDp = { showAuthorFullHdDp = true },
            onSendFollowRequest = {
                if (isGuestMode) {
                    showAuthorProfileSheet = false
                    onRequireGoogleLogin()
                } else if (!isSendingAuthorRequest) {
                    isSendingAuthorRequest = true
                    val guardJob = viewerCoroutineScope.launch {
                        delay(6_000L)
                        isSendingAuthorRequest = false
                    }
                    onSendFollowRequest(displayAuthorProfile) { resultStatus ->
                        guardJob.cancel()
                        isSendingAuthorRequest = false
                        if (resultStatus == "ACCEPTED") {
                            showAuthorProfileSheet = false
                            onOpenAuthorChat(displayAuthorProfile)
                        } else {
                            localRequestSent = true
                        }
                    }
                }
            },
            onAcceptAndMessage = {
                val req = connReq ?: return@StoryAuthorProfileBottomSheet
                if (!isSendingAuthorRequest) {
                    isSendingAuthorRequest = true
                    onAcceptFollowRequest(req) { _ ->
                        isSendingAuthorRequest = false
                        showAuthorProfileSheet = false
                        onOpenAuthorChat(displayAuthorProfile)
                    }
                }
            },
            onMessageClick = {
                showAuthorProfileSheet = false
                if (displayAuthorProfile.isOwnerAccount()) {
                    onOpenOfficialHostChat()
                } else {
                    onOpenAuthorChat(displayAuthorProfile)
                }
            },
            onDismiss = { showAuthorProfileSheet = false }
        )
    }

    if (showStoryShareSheet) {
        val cleanHandle = currentUserUniqueId.trim().removePrefix("@").removePrefix("#").lowercase()
        val isMentionedMe = currentUserId in currentStory.mentionedUserIds ||
            (cleanHandle.isNotBlank() && currentStory.mentionedUserIds.any { raw ->
                raw.trim().removePrefix("@").removePrefix("#").lowercase() == cleanHandle
            })
        val shareLink = "https://github.com/arpichouhan106-png/mera-sukoon-final/releases/latest/download/Mera-Sukoon.apk"
        val shareCaptionText = buildString {
            if (currentStory.caption.isNotBlank()) {
                append("\"${currentStory.caption}\"\n")
            } else {
                append("Mera Sukoon par yeh Story dekhein ✨\n")
            }
            append("Download Mera Sukoon App:\n$shareLink")
        }

        fun prepareShareableStoryMedia(): Pair<Uri, String>? {
            return runCatching {
                val shareDir = File(context.cacheDir, "shared_stories").apply { mkdirs() }
                if (currentStory.storyType == "VIDEO" && resolvedVideoFile != null && resolvedVideoFile!!.exists()) {
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        resolvedVideoFile!!
                    )
                    uri to "video/*"
                } else if (currentStory.storyType == "PHOTO" && !currentStory.imageBase64.isNullOrBlank()) {
                    val raw = currentStory.imageBase64
                    val bytes = Base64.decode(raw, Base64.DEFAULT)
                    val outFile = File(shareDir, "story_${currentStory.id.ifBlank { "img" }}.jpg")
                    FileOutputStream(outFile).use { it.write(bytes) }
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        outFile
                    )
                    uri to "image/*"
                } else null
            }.getOrNull()
        }

        fun shareToWhatsAppStatus() {
            val media = prepareShareableStoryMedia()
            val intent = if (media != null) {
                Intent(Intent.ACTION_SEND).apply {
                    type = media.second
                    putExtra(Intent.EXTRA_STREAM, media.first)
                    putExtra(Intent.EXTRA_TEXT, shareCaptionText)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    setPackage("com.whatsapp")
                }
            } else {
                Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, shareCaptionText)
                    setPackage("com.whatsapp")
                }
            }
            runCatching {
                context.startActivity(intent)
            }.onFailure {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = media?.second ?: "text/plain"
                    if (media != null) {
                        putExtra(Intent.EXTRA_STREAM, media.first)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    putExtra(Intent.EXTRA_TEXT, shareCaptionText)
                }
                context.startActivity(Intent.createChooser(fallback, "Share Story to WhatsApp"))
            }
        }

        fun shareToFacebookStory() {
            val media = prepareShareableStoryMedia()
            val fbIntent = if (media != null) {
                Intent("com.facebook.stories.ADD_TO_STORY").apply {
                    setDataAndType(media.first, media.second)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    setPackage("com.facebook.katana")
                    putExtra("com.facebook.platform.extra.APPLICATION_ID", "merasukoon")
                }
            } else null
            val startedFb = if (fbIntent != null && fbIntent.resolveActivity(context.packageManager) != null) {
                runCatching { context.startActivity(fbIntent) }.isSuccess
            } else false
            if (!startedFb) {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = media?.second ?: "text/plain"
                    if (media != null) {
                        putExtra(Intent.EXTRA_STREAM, media.first)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    putExtra(Intent.EXTRA_TEXT, shareCaptionText)
                    setPackage("com.facebook.katana")
                }
                runCatching {
                    context.startActivity(fallback)
                }.onFailure {
                    val chooser = Intent(Intent.ACTION_SEND).apply {
                        type = media?.second ?: "text/plain"
                        if (media != null) {
                            putExtra(Intent.EXTRA_STREAM, media.first)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        putExtra(Intent.EXTRA_TEXT, shareCaptionText)
                    }
                    context.startActivity(Intent.createChooser(chooser, "Share Story to Facebook"))
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showStoryShareSheet = false },
            icon = {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text("📤 Share Story", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!isOwnStory && !isGuestMode && isMentionedMe) {
                        Button(
                            onClick = {
                                showStoryShareSheet = false
                                onReshareStoryToMine(currentStory)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0E7C61)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("story_reshare_to_mine_button")
                        ) {
                            Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "🔁 Add to My Story (Mentioned!)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            showStoryShareSheet = false
                            shareToWhatsAppStatus()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("story_share_whatsapp_button")
                    ) {
                        Text("💬 Share to WhatsApp Status", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            showStoryShareSheet = false
                            shareToFacebookStory()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("story_share_facebook_button")
                    ) {
                        Text("📘 Share to Facebook Story", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = {
                            showStoryShareSheet = false
                            val media = prepareShareableStoryMedia()
                            val chooserIntent = Intent(Intent.ACTION_SEND).apply {
                                type = media?.second ?: "text/plain"
                                if (media != null) {
                                    putExtra(Intent.EXTRA_STREAM, media.first)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                putExtra(Intent.EXTRA_TEXT, shareCaptionText)
                            }
                            context.startActivity(Intent.createChooser(chooserIntent, "Share Story"))
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("story_share_other_apps_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Other Apps / Share Link", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }

                    if (!isGuestMode) {
                        HorizontalDivider()
                        Text(
                            text = "Send Story to Friend",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (acceptedChats.isEmpty()) {
                            Text(
                                text = "Abhi koi connected friend chat nahi hai.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        } else {
                            acceptedChats.take(15).forEach { chat ->
                                val isUser1 = chat.user1Id == currentUserId
                                val friendName = (if (isUser1) chat.user2Name else chat.user1Name).ifBlank { "Dost" }
                                Surface(
                                    onClick = {
                                        showStoryShareSheet = false
                                        onSendStoryToFriend(chat, currentStory)
                                        onShowMessage("Story $friendName ko bhej di gayi! 📤")
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("story_send_friend_${chat.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(friendName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                        Text("Send ➔", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showStoryShareSheet = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoryAuthorProfileBottomSheet(
    profile: UserPublicProfile,
    isLoadingProfile: Boolean,
    connectionStatus: ConnectionStatus,
    isSendingRequest: Boolean,
    onPreviewFullHdDp: () -> Unit,
    onSendFollowRequest: () -> Unit,
    onAcceptAndMessage: () -> Unit,
    onMessageClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val handleText = remember(profile.username, profile.uniqueId) {
        val raw = profile.username.trim().ifBlank { profile.uniqueId.trim() }
        when {
            raw.isBlank() -> "@dost"
            raw.startsWith("@") || raw.startsWith("#") -> raw
            else -> "@$raw"
        }
    }
    val listenerLangLabel = remember(profile.listenerLanguages) {
        profile.listenerLanguages
            .filter { it.isNotBlank() }
            .takeIf { it.isNotEmpty() }
            ?.joinToString(" / ")
            ?: "Hindi/Hinglish"
    }
    val displayRating = profile.computedListenerRating()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131A1F),
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.35f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 22.dp)
                .padding(bottom = 24.dp)
                .testTag("story_author_profile_sheet"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(104.dp)
                    .background(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF26A69A).copy(alpha = 0.32f),
                                Color.Transparent
                            )
                        ),
                        shape = CircleShape
                    )
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClickLabel = "View Full HD DP",
                        onClick = onPreviewFullHdDp
                    )
                    .testTag("story_author_profile_dp")
            ) {
                AvatarBadge(
                    avatarIndex = profile.avatarIndex,
                    avatarBase64 = profile.avatarBase64,
                    size = 86.dp,
                    showOnlineDot = profile.showOnlineStatus,
                    isOnline = profile.effectiveIsOnline(),
                    isVip = profile.hasActiveVipFrame()
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = profile.publicDisplayName(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = handleText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF80CBC4),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val authorPresence = profile.formatPresenceStatus()
                Text(
                    text = if (authorPresence != null) "$authorPresence • Tap DP for Full HD" else "Tap DP for Full HD",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.62f)
                )
            }

            if (isLoadingProfile) {
                LinearProgressIndicator(
                    color = Color(0xFF26A69A),
                    trackColor = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                )
            }

            // Mood + Listener Status Badges
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = Color.White.copy(alpha = 0.09f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = profile.liveMood.ifBlank { "🌿 Sukoon" },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                if (profile.listenerMode) {
                    Surface(
                        color = Color(0xFF0E7C61).copy(alpha = 0.28f),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color(0xFF26A69A).copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("story_author_listener_badge")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.HeadsetMic,
                                contentDescription = "Active Listener",
                                tint = Color(0xFF80CBC4),
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "🗣️ $listenerLangLabel",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFE0F2F1),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            if (profile.listenerMode) {
                val ratingText = if (displayRating > 0.0) {
                    "★ ${"%.1f".format(displayRating)} Listener"
                } else {
                    "★ New Listener"
                }
                val topicsText = profile.listenerTopics
                    .filter { it.isNotBlank() }
                    .take(3)
                    .joinToString(" • ")
                Surface(
                    color = Color.White.copy(alpha = 0.06f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (topicsText.isNotBlank()) {
                            "$ratingText • $topicsText"
                        } else {
                            "$ratingText • ${if (profile.listenerStatus.equals("BUSY", ignoreCase = true)) "Currently Busy" else "Available to listen"}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            when {
                profile.isOwnerAccount() || connectionStatus == ConnectionStatus.ACCEPTED -> {
                    Button(
                        onClick = onMessageClick,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0E7C61),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("story_author_message_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.ChatBubbleOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "💬 Message Karein",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }

                connectionStatus == ConnectionStatus.PENDING_RECEIVED -> {
                    Button(
                        onClick = onAcceptAndMessage,
                        enabled = !isSendingRequest,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0E7C61),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("story_author_accept_button")
                    ) {
                        if (isSendingRequest) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.ChatBubbleOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "🤝 Accept & Message Karein",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }

                connectionStatus == ConnectionStatus.PENDING_SENT -> {
                    FilledTonalButton(
                        onClick = {},
                        enabled = false,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            disabledContainerColor = Color.White.copy(alpha = 0.12f),
                            disabledContentColor = Color(0xFF80CBC4)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("story_author_request_sent_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.HourglassTop,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "⏳ Request Sent",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                    }
                }

                else -> {
                    Button(
                        onClick = onSendFollowRequest,
                        enabled = !isSendingRequest,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0E7C61),
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("story_author_follow_request_button")
                    ) {
                        if (isSendingRequest) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "➕ Follow / Chat Request Bhejein",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }

            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("story_author_profile_close_button")
            ) {
                Text(
                    text = "Close & Resume Story",
                    color = Color.White.copy(alpha = 0.72f),
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StorySongDetailsBottomSheet(
    title: String,
    artist: String,
    coverUrl: String?,
    lyrics: String?,
    isMuted: Boolean,
    onToggleMute: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131A1F),
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.35f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 22.dp)
                .testTag("story_song_bottom_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AlbumCoverArt(coverUrl = coverUrl, size = 56.dp)
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (artist.isNotBlank()) {
                        Text(
                            text = artist,
                            fontSize = 13.sp,
                            color = Color(0xFF80CBC4),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onToggleMute,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.12f))
                        .testTag("story_song_sheet_play_mute_btn")
                ) {
                    Icon(
                        imageVector = if (isMuted) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                        contentDescription = if (isMuted) "Play Music" else "Mute Music",
                        tint = Color.White
                    )
                }
            }

            if (!lyrics.isNullOrBlank()) {
                Surface(
                    color = Color.White.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = lyrics,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.92f),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }

            Button(
                onClick = onToggleMute,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0E7C61),
                    contentColor = Color.White
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(
                    imageVector = if (isMuted) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                    contentDescription = null
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isMuted) "Play Music" else "Mute Music",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoryActivityBottomSheet(
    viewerIds: List<String>,
    likes: List<String>,
    currentUserId: String,
    resolvedProfiles: Map<String, UserPublicProfile?>,
    onDismiss: () -> Unit
) {
    val likeSet = remember(likes) { likes.toSet() }
    val unifiedUids = remember(viewerIds, likes) {
        (likes.asReversed() + viewerIds.asReversed()).distinct()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131A1F),
        contentColor = Color.White,
        dragHandle = { BottomSheetDefaults.DragHandle(color = Color.White.copy(alpha = 0.35f)) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = "👁️ ${viewerIds.size} ${if (viewerIds.size == 1) "View" else "Views"}",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        color = if (likes.isNotEmpty()) Color(0xFFFF2D55).copy(alpha = 0.2f) else Color.White.copy(alpha = 0.1f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = "❤️ ${likes.size} ${if (likes.size == 1) "Like" else "Likes"}",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (likes.isNotEmpty()) Color(0xFFFF6B81) else Color.White.copy(alpha = 0.85f),
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_story_activity_sheet")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            if (unifiedUids.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.Visibility,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.5f),
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Abhi kisi ne yeh story nahi dekhi hai.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.72f),
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(unifiedUids, key = { it }) { uid ->
                        val prof = resolvedProfiles[uid]
                        val hasLiked = uid in likeSet
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("story_viewer_row_$uid")
                        ) {
                            Box(modifier = Modifier.size(48.dp)) {
                                AvatarBadge(
                                    avatarIndex = prof?.avatarIndex ?: 0L,
                                    avatarBase64 = prof?.avatarBase64,
                                    size = 44.dp,
                                    isVip = prof?.hasActiveVipFrame() == true,
                                    modifier = Modifier.align(Alignment.Center)
                                )
                                if (hasLiked) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFFFF2D55))
                                            .border(2.dp, Color(0xFF131A1F), CircleShape),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Favorite,
                                            contentDescription = "Liked",
                                            tint = Color.White,
                                            modifier = Modifier.size(11.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (uid == currentUserId) "You" else (prof?.nickname ?: "Dost"),
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = prof?.uniqueId ?: uid.take(12),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF80CBC4),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
