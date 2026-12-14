package com.example.ui.stories

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.StoryItem
import com.example.data.UserPublicProfile
import com.example.ui.ads.InterstitialAdDialog
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.components.AvatarBadge
import com.example.ui.components.decodeBase64Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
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

private suspend fun compressStoryImageToBase64(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (maxDim / sampleSize > 1200) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext null

        val targetWidth = 600
        var workingBitmap = if (decoded.width > targetWidth) {
            val scaledHeight = ((decoded.height.toFloat() / decoded.width.toFloat()) * targetWidth).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetWidth, scaledHeight, true).also {
                if (it != decoded) decoded.recycle()
            }
        } else {
            decoded
        }

        val baos = ByteArrayOutputStream()
        var quality = 55
        workingBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        while (baos.size() > 95_000 && quality > 30) {
            baos.reset()
            quality -= 10
            workingBitmap.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        }
        if (baos.size() > 100_000 && workingBitmap.width > 420) {
            val smallerHeight = ((workingBitmap.height.toFloat() / workingBitmap.width.toFloat()) * 420).roundToInt().coerceAtLeast(1)
            val smaller = Bitmap.createScaledBitmap(workingBitmap, 420, smallerHeight, true)
            if (smaller != workingBitmap) workingBitmap.recycle()
            workingBitmap = smaller
            baos.reset()
            workingBitmap.compress(Bitmap.CompressFormat.JPEG, 45, baos)
        }
        workingBitmap.recycle()
        Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }
}

private fun createTempCameraUri(context: Context): Uri? {
    return try {
        val dir = File(context.cacheDir, "story_captures").apply { mkdirs() }
        val file = File(dir, "story_${System.currentTimeMillis()}.jpg")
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
    contentDescription: String? = "Add 24-Hour Story"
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
                text = "24h Stories ✨",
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
    onPostPhotoStory: (imageBase64: String, caption: String, visibility: String, bypassDailyQuota: Boolean, onNeedAd: () -> Unit, onDone: () -> Unit) -> Unit,
    onPostTextStory: (caption: String, bgIndex: Long, visibility: String, bypassDailyQuota: Boolean, onNeedAd: () -> Unit, onDone: () -> Unit) -> Unit,
    onUnlockExtraPostsReward: () -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var storyMode by remember { mutableStateOf("TEXT") } // "PHOTO" or "TEXT"
    var selectedImageBase64 by remember { mutableStateOf<String?>(null) }
    var isCompressingImage by remember { mutableStateOf(false) }
    var isPublishing by remember { mutableStateOf(false) }
    var caption by remember { mutableStateOf("") }
    var bgIndex by remember { mutableLongStateOf(0L) }
    var visibility by remember { mutableStateOf("EVERYONE") } // "EVERYONE" or "FOLLOWERS"
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var showManualExtraAdDialog by remember { mutableStateOf(false) }
    var pendingDirectPublishAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            isCompressingImage = true
            scope.launch {
                val encoded = compressStoryImageToBase64(context, uri)
                isCompressingImage = false
                if (encoded == null) {
                    onShowMessage("Photo compress nahi ho saki. Kripya doosri photo chunein.")
                } else {
                    selectedImageBase64 = encoded
                    storyMode = "PHOTO"
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        if (success && capturedUri != null) {
            isCompressingImage = true
            scope.launch {
                val encoded = compressStoryImageToBase64(context, capturedUri)
                isCompressingImage = false
                if (encoded == null) {
                    onShowMessage("Camera photo process nahi ho saki.")
                } else {
                    selectedImageBase64 = encoded
                    storyMode = "PHOTO"
                }
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = createTempCameraUri(context)
            if (uri != null) {
                pendingCameraUri = uri
                cameraLauncher.launch(uri)
            } else {
                onShowMessage("Camera file tayyar nahi ho saki.")
            }
        } else {
            onShowMessage("Camera permission zaroori hai photo click karne ke liye.")
        }
    }

    if (showManualExtraAdDialog) {
        RewardedVideoAdDialog(
            rewardTitle = "Watch 1 Ad to Unlock +3 Extra Daily Stories / Posts",
            onRewardEarned = { onUnlockExtraPostsReward() },
            onDismiss = { showManualExtraAdDialog = false }
        )
    }

    if (pendingDirectPublishAction != null) {
        RewardedVideoAdDialog(
            rewardTitle = "Publishing your 24h Story ✨",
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .widthIn(max = 520.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Nayi 24h Story Share Karein",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                // Daily Quota Banner
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (remainingPostsToday > 0) "Aaj $remainingPostsToday free story/post baaki hai" else "2 free stories complete • Share par 1 Ad chalega ✨",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        if (remainingPostsToday > 0) {
                            TextButton(
                                onClick = { showManualExtraAdDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("story_creator_unlock_extra_button")
                            ) {
                                Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("+3 Extra", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }

                // Mode Tabs: Text/Shayari vs Photo
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = storyMode == "TEXT",
                        onClick = { storyMode = "TEXT" },
                        label = { Text("✍️ Shayari / Text") },
                        modifier = Modifier.weight(1f).testTag("story_mode_text_chip")
                    )
                    FilterChip(
                        selected = storyMode == "PHOTO",
                        onClick = { storyMode = "PHOTO" },
                        label = { Text("📷 Photo Story") },
                        modifier = Modifier.weight(1f).testTag("story_mode_photo_chip")
                    )
                }

                if (storyMode == "PHOTO") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                galleryLauncher.launch(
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
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    val uri = createTempCameraUri(context)
                                    if (uri != null) {
                                        pendingCameraUri = uri
                                        cameraLauncher.launch(uri)
                                    }
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("story_camera_button"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Camera")
                        }
                    }

                    if (isCompressingImage) {
                        Box(
                            modifier = Modifier.fillMaxWidth().height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(modifier = Modifier.height(8.dp))
                                Text("Photo optimize ho rahi hai...", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    } else {
                        val previewBmp = remember(selectedImageBase64) { decodeBase64Bitmap(selectedImageBase64) }
                        if (previewBmp != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(190.dp)
                                    .clip(RoundedCornerShape(16.dp))
                            ) {
                                Image(
                                    bitmap = previewBmp.asImageBitmap(),
                                    contentDescription = "Story preview",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Surface(
                                    color = Color.Black.copy(alpha = 0.55f),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                                ) {
                                    val approxKb = ((selectedImageBase64?.length ?: 0) * 3 / 4) / 1024
                                    Text(
                                        text = "Optimized • ~${approxKb} KB ✓",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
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
                }

                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it.length <= 280) caption = it },
                    label = {
                        Text(if (storyMode == "PHOTO") "Caption (Optional)" else "Apni Shayari ya Status likhein")
                    },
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
                        if (storyMode == "PHOTO") {
                            val b64 = selectedImageBase64
                            if (b64.isNullOrBlank()) {
                                onShowMessage("Pehle Gallery ya Camera se photo chunein.")
                            } else {
                                val publishPhoto: (Boolean) -> Unit = { bypassQuota ->
                                    isPublishing = true
                                    onPostPhotoStory(
                                        b64,
                                        caption,
                                        visibility,
                                        bypassQuota,
                                        {
                                            isPublishing = false
                                            pendingDirectPublishAction = {
                                                isPublishing = true
                                                onPostPhotoStory(b64, caption, visibility, true, {}) {
                                                    isPublishing = false
                                                    onDismiss()
                                                }
                                            }
                                        },
                                        {
                                            isPublishing = false
                                            onDismiss()
                                        }
                                    )
                                }
                                if (remainingPostsToday <= 0) {
                                    // 3rd+ story: directly play Rewarded Video Ad with NO confirmation popup
                                    pendingDirectPublishAction = { publishPhoto(true) }
                                } else {
                                    publishPhoto(false)
                                }
                            }
                        } else {
                            if (caption.trim().isEmpty()) {
                                onShowMessage("Kripya apni shayari ya text likhein.")
                            } else {
                                val publishText: (Boolean) -> Unit = { bypassQuota ->
                                    isPublishing = true
                                    onPostTextStory(
                                        caption,
                                        bgIndex,
                                        visibility,
                                        bypassQuota,
                                        {
                                            isPublishing = false
                                            pendingDirectPublishAction = {
                                                isPublishing = true
                                                onPostTextStory(caption, bgIndex, visibility, true, {}) {
                                                    isPublishing = false
                                                    onDismiss()
                                                }
                                            }
                                        },
                                        {
                                            isPublishing = false
                                            onDismiss()
                                        }
                                    )
                                }
                                if (remainingPostsToday <= 0) {
                                    // 3rd+ story: directly play Rewarded Video Ad with NO confirmation popup
                                    pendingDirectPublishAction = { publishText(true) }
                                } else {
                                    publishText(false)
                                }
                            }
                        }
                    },
                    enabled = !isCompressingImage && !isPublishing,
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
                        Text("Share 24h Story ✨", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun StoryViewerDialog(
    storyGroups: List<AuthorStoryGroup>,
    initialGroupIndex: Int,
    currentUserId: String,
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
    val resolvedViewers = remember { mutableStateMapOf<String, UserPublicProfile?>() }

    val isPaused = isHoldingPause || isReplyFocused || showViewersSheet || showStoryAd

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

    // 5-second auto-advance timer (pauses cleanly when holding, replying, viewing viewers, or viewing Story Ad)
    LaunchedEffect(currentStory.id, isPaused) {
        while (progress < 1f) {
            if (isPaused) {
                delay(80L)
            } else {
                delay(50L)
                progress = (progress + 0.01f).coerceAtMost(1f)
            }
        }
        if (!isPaused && progress >= 1f) {
            advanceNext(fromSwipeOrTap = false)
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
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0C1216))
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .testTag("story_viewer_dialog")
        ) {
            // Story Body + Left/Right Tap & Long-Press Pause
            Box(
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
                if (currentStory.storyType == "PHOTO") {
                    val bmp = remember(currentStory.imageBase64) { decodeBase64Bitmap(currentStory.imageBase64) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = currentStory.caption.ifBlank { "Photo Story" },
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Text("Image unavailable", color = Color.White)
                    }
                    if (currentStory.caption.isNotBlank()) {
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
                } else {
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

            // Top Segmented Progress Bars + Header
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.65f), Color.Transparent))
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
