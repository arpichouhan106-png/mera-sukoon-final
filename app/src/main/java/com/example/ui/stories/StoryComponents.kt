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
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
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
import androidx.core.view.WindowCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.data.StoryItem
import com.example.data.UserPublicProfile
import com.example.ui.ads.InterstitialAdDialog
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.components.AvatarBadge
import com.example.ui.components.decodeBase64Bitmap
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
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
    modifier: Modifier = Modifier
) {
    val nowMs = System.currentTimeMillis()
    val myVip = myProfile?.hasActiveVipFrame(nowMs) == true
    val activeRingBrush = remember {
        Brush.linearGradient(
            listOf(Color(0xFF008069), Color(0xFF26C6DA), Color(0xFFFF7043), Color(0xFFFFB300))
        )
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

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            item(key = "add_your_story") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onAddStoryClick)
                        .testTag("add_story_button")
                ) {
                    Box(
                        modifier = Modifier.size(62.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AvatarBadge(
                            avatarIndex = myProfile?.avatarIndex ?: 0L,
                            avatarBase64 = myProfile?.avatarBase64,
                            size = 56.dp,
                            isVip = myVip
                        )
                        GlowingAddStoryBadge(
                            badgeSize = 22.dp,
                            contentDescription = "Add Story",
                            modifier = Modifier.align(Alignment.BottomEnd)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "+ Your Story",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }

            itemsIndexed(storyGroups, key = { _, g -> "story_group_${g.authorId}" }) { index, group ->
                val isGroupVip = group.authorVipUntilMs > nowMs
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onOpenStoryGroup(index) }
                        .testTag("story_ring_${group.authorId}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(62.dp)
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
                        text = if (group.authorId == myProfile?.userId) "You" else group.authorName,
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
    onPostPhotoStory: (imageBase64: String, caption: String, visibility: String, bypassDailyQuota: Boolean, onNeedAd: () -> Unit, onDone: () -> Unit) -> Unit = { _, _, _, _, _, done -> done() },
    onPostTextStory: (caption: String, bgIndex: Long, visibility: String, bypassDailyQuota: Boolean, onNeedAd: () -> Unit, onDone: () -> Unit) -> Unit = { _, _, _, _, _, done -> done() },
    onPostRichStory: ((request: StoryPublishRequest, bypassDailyQuota: Boolean, onNeedAd: () -> Unit, onDone: () -> Unit) -> Unit)? = null,
    onUnlockExtraPostsReward: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    var storyMode by remember { mutableStateOf("TEXT") } // "TEXT", "PHOTO", "VIDEO"
    var isPublishing by remember { mutableStateOf(false) }
    var caption by remember { mutableStateOf("") }
    var bgIndex by remember { mutableLongStateOf(0L) }
    var visibility by remember { mutableStateOf("EVERYONE") } // "EVERYONE" or "FOLLOWERS"
    var selectedTextMusic by remember { mutableStateOf<StoryMusicSelection?>(null) }
    var showTextMusicSheet by remember { mutableStateOf(false) }

    var pendingEditorMedia by remember { mutableStateOf<Pair<String, Uri>?>(null) } // "PHOTO"/"VIDEO" to Uri
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraAction by remember { mutableStateOf("PHOTO") } // "PHOTO" or "VIDEO"
    var pendingDirectPublishAction by remember { mutableStateOf<(() -> Unit)?>(null) }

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
                        onPostTextStory(request.caption, request.bgStyleIndex, request.visibility, true, {}) {
                            isPublishing = false
                            pendingEditorMedia = null
                            onDismiss()
                        }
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
                onPostTextStory(request.caption, request.bgStyleIndex, request.visibility, bypass, onNeedAdCallback, onDoneCallback)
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

    if (showTextMusicSheet) {
        StoryMusicPickerSheet(
            currentSelection = selectedTextMusic,
            onSelectMusic = { selectedTextMusic = it },
            onDismiss = { showTextMusicSheet = false }
        )
    }

    // Full-Screen Instagram-Style Story Editor for Photo & Video (opened immediately after picking)
    val editorPair = pendingEditorMedia
    if (editorPair != null) {
        StoryEditorDialog(
            initialMode = editorPair.first,
            mediaUri = editorPair.second,
            initialVisibility = visibility,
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

                // 3 Mode Chips: Text/Shayari, Full HD Photo, Video (up to 30s)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = storyMode == "TEXT",
                        onClick = { storyMode = "TEXT" },
                        label = { Text("✍️ Shayari", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f).testTag("story_mode_text_chip")
                    )
                    FilterChip(
                        selected = storyMode == "PHOTO",
                        onClick = { storyMode = "PHOTO" },
                        label = { Text("📷 Photo", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f).testTag("story_mode_photo_chip")
                    )
                    FilterChip(
                        selected = storyMode == "VIDEO",
                        onClick = { storyMode = "VIDEO" },
                        label = { Text("🎥 Video", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f).testTag("story_mode_video_chip")
                    )
                }

                when (storyMode) {
                    "PHOTO" -> {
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
                                    text = "Full HD Photo Story Editor ✨",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Photo select karte hi Full-Screen Editor khulega jahan aap Zoom, Music 🎵 aur Text (Aa) add kar sakte hain.",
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
                        val palette = STORY_TEXT_GRADIENTS[bgIndex.toInt().coerceIn(0, STORY_TEXT_GRADIENTS.lastIndex)]
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(155.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Brush.linearGradient(palette))
                                .padding(18.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = caption.ifBlank { "Yahan aapki Shayari ya Dil Ki Baat chamkegi ✨" },
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 17.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            STORY_TEXT_GRADIENTS.forEachIndexed { idx, colors ->
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Brush.linearGradient(colors))
                                        .border(
                                            width = if (bgIndex == idx.toLong()) 3.dp else 1.dp,
                                            color = if (bgIndex == idx.toLong()) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f),
                                            shape = CircleShape
                                        )
                                        .clickable { bgIndex = idx.toLong() }
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { showTextMusicSheet = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("story_text_music_button")
                        ) {
                            Icon(Icons.Default.MusicNote, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = selectedTextMusic?.let {
                                    "Music: ${it.title} (${formatMusicTime(it.startMs)}–${formatMusicTime(it.startMs + it.durationMs)}) ✓"
                                } ?: "Add Background Music 🎵",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        OutlinedTextField(
                            value = caption,
                            onValueChange = { if (it.length <= 280) caption = it },
                            label = { Text("Apni Shayari ya Status likhein") },
                            maxLines = 4,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("story_caption_input")
                        )

                        // Visibility Choice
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

                        Button(
                            onClick = {
                                if (isPublishing) return@Button
                                if (caption.trim().isEmpty()) {
                                    onShowMessage("Kripya apni shayari ya text likhein.")
                                } else {
                                    executePublish(
                                        StoryPublishRequest(
                                            storyType = "TEXT",
                                            musicTitle = selectedTextMusic?.title,
                                            musicArtist = selectedTextMusic?.artist,
                                            musicCoverUrl = selectedTextMusic?.coverUrl,
                                            musicUrl = selectedTextMusic?.streamUrl,
                                            musicAudioBase64 = selectedTextMusic?.audioBase64,
                                            musicStartMs = selectedTextMusic?.startMs ?: 0L,
                                            musicDurationMs = selectedTextMusic?.durationMs ?: 0L,
                                            caption = caption,
                                            bgStyleIndex = bgIndex,
                                            visibility = visibility
                                        ),
                                        bypassQuota = false
                                    )
                                }
                            },
                            enabled = !isPublishing,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("publish_story_button")
                        ) {
                            if (isPublishing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Publishing Story...", fontWeight = FontWeight.Bold)
                            } else {
                                Text("Share Story ✨", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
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
    firestore: FirebaseFirestore? = null,
    onMarkViewed: (StoryItem) -> Unit,
    onReplyToStory: (StoryItem, String, () -> Unit) -> Unit,
    onDeleteStory: (String, () -> Unit) -> Unit,
    onFetchViewerProfile: (String, (UserPublicProfile?) -> Unit) -> Unit,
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
    var showStoryAd by remember { mutableStateOf(false) }
    var swipeCount by remember { mutableIntStateOf(0) }
    var isMuted by remember(currentStory.id) { mutableStateOf(false) }
    val resolvedViewers = remember { mutableStateMapOf<String, UserPublicProfile?>() }

    val isPaused = isHoldingPause || isReplyFocused || showViewersSheet || showStoryAd

    // Music Playback Controller (for Online tracks + Phone Audio Clips)
    val audioPlayer = remember { StoryAudioPlayerController(context) }
    DisposableEffect(Unit) {
        onDispose { audioPlayer.stop() }
    }
    LaunchedEffect(currentStory.id) {
        val hasMusic = !currentStory.musicTitle.isNullOrBlank() ||
            !currentStory.musicUrl.isNullOrBlank() ||
            !currentStory.musicAudioBase64.isNullOrBlank()
        if (hasMusic) {
            val matchingTrackIdx = SOOTHING_ONLINE_TRACKS.indexOfFirst { it.title == currentStory.musicTitle }
                .takeIf { it >= 0 } ?: 0
            val clipDurMs = currentStory.musicDurationMs.takeIf { it in 3_000L..30_000L } ?: 15_000L
            audioPlayer.start(
                streamUrl = currentStory.musicUrl,
                audioBase64 = currentStory.musicAudioBase64,
                startMs = currentStory.musicStartMs,
                durationMs = clipDurMs,
                synthPresetIndex = matchingTrackIdx
            )
        } else {
            audioPlayer.stop()
        }
    }
    LaunchedEffect(isPaused) {
        audioPlayer.setPaused(isPaused)
    }

    // Video Story Resolution + ExoPlayer Setup
    var resolvedVideoFile by remember(currentStory.id) { mutableStateOf<File?>(null) }
    var isLoadingVideo by remember(currentStory.id) { mutableStateOf(currentStory.storyType == "VIDEO") }
    var videoPlayer by remember(currentStory.id) { mutableStateOf<ExoPlayer?>(null) }

    LaunchedEffect(currentStory.id) {
        if (currentStory.storyType == "VIDEO") {
            isLoadingVideo = true
            val file = resolveVideoFileForPlayback(context, currentStory, firestore)
            resolvedVideoFile = file
            isLoadingVideo = false
        } else {
            resolvedVideoFile = null
            isLoadingVideo = false
        }
    }

    DisposableEffect(currentStory.id, resolvedVideoFile) {
        val file = resolvedVideoFile
        if (currentStory.storyType == "VIDEO" && file != null) {
            val player = ExoPlayer.Builder(context).build().apply {
                setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
                repeatMode = Player.REPEAT_MODE_OFF
                // Default to sound ON unless user muted or attached background music
                volume = if (isMuted || !currentStory.musicTitle.isNullOrBlank()) 0f else 1f
                playWhenReady = !isPaused
                prepare()
            }
            videoPlayer = player
            onDispose {
                player.release()
                if (videoPlayer === player) videoPlayer = null
            }
        } else {
            onDispose { }
        }
    }

    LaunchedEffect(videoPlayer, isPaused) {
        videoPlayer?.playWhenReady = !isPaused
    }
    LaunchedEffect(isMuted, videoPlayer, currentStory.musicTitle) {
        audioPlayer.setMuted(isMuted)
        videoPlayer?.volume = if (isMuted || !currentStory.musicTitle.isNullOrBlank()) 0f else 1f
    }

    fun advanceNext(fromSwipeOrTap: Boolean) {
        if (fromSwipeOrTap) {
            val nextCount = swipeCount + 1
            swipeCount = nextCount
            if (nextCount % 4 == 0) {
                showStoryAd = true
            }
        }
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
        swipeCount++
        if (swipeCount % 4 == 0) {
            showStoryAd = true
        }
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
            showViewersSheet -> showViewersSheet = false
            else -> onClose()
        }
    }

    LaunchedEffect(currentStory.id) {
        onMarkViewed(currentStory)
    }

    // Dynamic Progress Bar Sync:
    // - Video Stories sync cleanly to exact ExoPlayer position / duration (up to 30s)
    // - Photo/Text Stories with Music run up to 15s (without music: 5s)
    LaunchedEffect(currentStory.id, isPaused, videoPlayer, isLoadingVideo) {
        if (currentStory.storyType == "VIDEO") {
            val expectedDurationMs = currentStory.videoDurationMs.coerceIn(2_000L, 30_000L)
            while (progress < 1f) {
                if (isPaused || isLoadingVideo) {
                    delay(80L)
                } else {
                    val vp = videoPlayer
                    if (vp != null) {
                        val dur = vp.duration.takeIf { it > 0L } ?: expectedDurationMs
                        val pos = vp.currentPosition.coerceAtLeast(0L)
                        progress = if (vp.playbackState == Player.STATE_ENDED) {
                            1f
                        } else {
                            (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                        }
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
                if (isPaused) {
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

    if (showViewersSheet) {
        LaunchedEffect(currentStory.viewerIds) {
            currentStory.viewerIds.forEach { vid ->
                if (!resolvedViewers.containsKey(vid)) {
                    onFetchViewerProfile(vid) { prof -> resolvedViewers[vid] = prof }
                }
            }
        }
        AlertDialog(
            onDismissRequest = { showViewersSheet = false },
            title = { Text("👁️ Story Viewers (${currentStory.viewerIds.size})", fontWeight = FontWeight.Bold) },
            text = {
                if (currentStory.viewerIds.isEmpty()) {
                    Text("Abhi kisi ne yeh story nahi dekhi hai.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        currentStory.viewerIds.forEach { vid ->
                            val prof = resolvedViewers[vid]
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                AvatarBadge(
                                    avatarIndex = prof?.avatarIndex ?: 0L,
                                    avatarBase64 = prof?.avatarBase64,
                                    size = 34.dp,
                                    isVip = prof?.hasActiveVipFrame() == true
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = if (vid == currentUserId) "You" else (prof?.nickname ?: "Dost"),
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        text = prof?.uniqueId ?: vid.take(12),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showViewersSheet = false }) { Text("Close") }
            }
        )
    }

    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        val viewerDialogView = LocalView.current
        SideEffect {
            val window = (viewerDialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0C1216))
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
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
                            onTap = { offset ->
                                if (offset.x < size.width * 0.35f) {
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
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = currentStory.caption.ifBlank { "Full HD Photo Story" },
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize()
                            )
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
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        player = vp
                                        useController = false
                                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                },
                                update = { view ->
                                    if (view.player !== vp) view.player = vp
                                },
                                modifier = Modifier.fillMaxSize()
                            )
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
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .offset {
                                IntOffset(
                                    (xPx - 110).coerceIn(16, (viewerWidthPx - 140).toInt().coerceAtLeast(16)),
                                    (yPx - 28).coerceIn(90, (viewerHeightPx - 120).toInt().coerceAtLeast(90))
                                )
                            }
                            .background(Color.Black.copy(alpha = 0.28f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = overlay,
                            color = Color(currentStory.overlayTextColor.toInt()),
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

                // Bottom Caption for Photo / Video Stories
                if (currentStory.storyType != "TEXT" && currentStory.caption.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 20.dp, vertical = 90.dp)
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
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.68f), Color.Transparent))
                    )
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
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = formatRelativeTime(currentStory.createdAtMs),
                                color = Color.White.copy(alpha = 0.78f),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                        Text(
                            text = "${currentGroup.authorUniqueId} • ${if (currentStory.visibility == "FOLLOWERS") "Followers Only" else "Everyone"}",
                            color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }

                    if (currentStory.storyType == "VIDEO" || !currentStory.musicTitle.isNullOrBlank()) {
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

                    IconButton(onClick = onClose, modifier = Modifier.testTag("close_story_viewer_button")) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close Story",
                            tint = Color.White
                        )
                    }
                }

                // Floating Instagram-Style Music Pill Badge when story has music
                if (!currentStory.musicTitle.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = Color.Black.copy(alpha = 0.56f),
                        shape = RoundedCornerShape(18.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!currentStory.musicCoverUrl.isNullOrBlank()) {
                                AlbumCoverArt(coverUrl = currentStory.musicCoverUrl, size = 24.dp)
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFF80CBC4), modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = buildString {
                                    append(currentStory.musicTitle)
                                    if (!currentStory.musicArtist.isNullOrBlank()) {
                                        append(" • ")
                                        append(currentStory.musicArtist)
                                    }
                                },
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Bottom Footer: Viewers (own story) or Quick Reply (other's story)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))
                    )
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                if (currentStory.authorId == currentUserId) {
                    Surface(
                        color = Color.White.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .clickable { showViewersSheet = true }
                            .testTag("story_viewers_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = "Views",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "${currentStory.viewerIds.size} Views",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = replyText,
                            onValueChange = { if (it.length <= 200) replyText = it },
                            placeholder = {
                                Text("Quick reply to ${currentGroup.authorName}...", color = Color.White.copy(alpha = 0.7f))
                            },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = Color.White,
                                unfocusedTextColor = Color.White,
                                focusedBorderColor = Color.White,
                                unfocusedBorderColor = Color.White.copy(alpha = 0.6f),
                                cursorColor = Color.White
                            ),
                            shape = RoundedCornerShape(24.dp),
                            modifier = Modifier
                                .weight(1f)
                                .onFocusChanged { isReplyFocused = it.isFocused }
                                .testTag("story_quick_reply_input")
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                val textToSend = replyText.trim()
                                if (textToSend.isNotEmpty()) {
                                    onReplyToStory(currentStory, textToSend) {
                                        replyText = ""
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .testTag("story_quick_reply_send")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send Reply",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}
