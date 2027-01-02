package com.example.ui.reels

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppFeatureFlags
import com.example.data.CloudinaryConfig
import com.example.data.CloudinaryVideoUploader
import com.example.data.REEL_DAILY_UPLOAD_LIMIT
import com.example.data.REEL_MAX_DURATION_SEC
import com.example.data.REEL_MIN_DURATION_SEC
import com.example.data.ReelDraftsStore
import com.example.data.SavedReelDraft
import com.example.ui.stories.CameraLensFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReelUploadScreen(
    uploadsUsedToday: Int,
    onCheckDuplicateHash: suspend (String) -> Boolean,
    onPublishReel: (
        videoUrl: String,
        thumbnailUrl: String,
        caption: String,
        durationSeconds: Long,
        fileHash: String,
        hashtags: List<String>,
        category: String,
        audience: String,
        isAiGenerated: Boolean,
        copyrightConfirmed: Boolean,
        highQualityUpload: Boolean,
        hideLikeShareCounts: Boolean,
        hideId: Boolean,
        onResult: (Result<String>) -> Unit
    ) -> Unit,
    initialMode: Int = 0, // 0 = Reel, 1 = Story
    onOpenStoryWithMedia: (mediaType: String, uri: Uri) -> Unit = { _, _ -> },
    onBack: () -> Unit,
    onPublished: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedUploadMode by remember(initialMode) { mutableIntStateOf(initialMode.coerceIn(0, 1)) }
    var pickedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var previewFrameBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var selectedPreviewFilter by remember { mutableStateOf(CameraLensFilter.ORIGINAL) }
    var isInspectingVideo by remember { mutableStateOf(false) }
    var inspectedDurationSec by remember { mutableStateOf<Long?>(null) }
    var computedFileHash by remember { mutableStateOf("") }
    var isDuplicateHash by remember { mutableStateOf(false) }
    var inspectionError by remember { mutableStateOf<String?>(null) }

    val storyGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val mediaType = if (mime.startsWith("video/")) "VIDEO" else "PHOTO"
            onOpenStoryWithMedia(mediaType, uri)
        }
    }

    LaunchedEffect(pickedVideoUri) {
        val uri = pickedVideoUri
        if (uri == null) {
            previewFrameBitmap = null
            return@LaunchedEffect
        }
        previewFrameBitmap = withContext(Dispatchers.IO) {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                    ?: retriever.frameAtTime
            } catch (_: Exception) {
                null
            } finally {
                runCatching { retriever.release() }
            }
        }
    }

    var captionInput by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Sukoon") }
    var selectedAudience by remember { mutableStateOf("Sabhi ke liye") }
    var copyrightConfirmed by remember { mutableStateOf(false) }
    var isAiGenerated by remember { mutableStateOf(false) }
    var alsoShareToStory by remember { mutableStateOf(false) }
    var showMoreOptions by remember { mutableStateOf(false) }
    var highQualityUpload by remember { mutableStateOf(true) }
    var hideLikeShareCounts by remember { mutableStateOf(false) }
    var hideId by remember { mutableStateOf(true) }
    var showCloudinarySetupDialog by remember { mutableStateOf(false) }

    var isPublishing by remember { mutableStateOf(false) }
    var submitError by remember { mutableStateOf<String?>(null) }

    val remainingQuota = (REEL_DAILY_UPLOAD_LIMIT - uploadsUsedToday).coerceAtLeast(0)
    val categories = listOf("Comedy", "Shayari", "Sukoon", "Emotional", "Romantic", "Life", "Cooking", "Other")
    val audiences = listOf("Sabhi ke liye", "18+ Only")
    val quickHashtags = listOf("#comedy", "#shayari", "#sukoon", "#dilkibaat", "#zindagi")

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedVideoUri = uri
            isInspectingVideo = true
            inspectionError = null
            isDuplicateHash = false
            computedFileHash = ""
            inspectedDurationSec = null
            scope.launch {
                val res = inspectReelVideoFromUri(context, uri)
                res.onSuccess { info ->
                    inspectedDurationSec = info.durationSeconds
                    computedFileHash = info.fileHash
                    if (info.durationSeconds !in REEL_MIN_DURATION_SEC..REEL_MAX_DURATION_SEC) {
                        inspectionError = "Video length ${info.durationSeconds}s hai. Reel 1 se 60 second ke beech honi chahiye!"
                    } else {
                        val duplicate = onCheckDuplicateHash(info.fileHash)
                        isDuplicateHash = duplicate
                        if (duplicate) {
                            inspectionError = "Yeh video pehle se uploaded hai."
                        }
                    }
                }.onFailure { err ->
                    inspectionError = err.localizedMessage ?: "Video inspect nahi ho saka."
                }
                isInspectingVideo = false
            }
        }
    }

    if (showCloudinarySetupDialog) {
        AlertDialog(
            onDismissRequest = { showCloudinarySetupDialog = false },
            title = { Text("Cloudinary Upload Setup", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Direct unsigned Reel upload active hai:", fontSize = 12.sp)
                    Text(
                        text = "Endpoint: ${CloudinaryConfig.VIDEO_UPLOAD_URL}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Preset: ${CloudinaryConfig.UNSIGNED_UPLOAD_PRESET}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            },
            confirmButton = {
                Button(onClick = { showCloudinarySetupDialog = false }) { Text("OK") }
            }
        )
    }

    val effectiveDurationSec = inspectedDurationSec ?: 0L
    val isDurationValid = effectiveDurationSec in REEL_MIN_DURATION_SEC..REEL_MAX_DURATION_SEC

    val canPublish = copyrightConfirmed &&
        remainingQuota > 0 &&
        pickedVideoUri != null &&
        !isInspectingVideo &&
        !isDuplicateHash &&
        isDurationValid &&
        computedFileHash.isNotBlank() &&
        !isPublishing

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(if (selectedUploadMode == 1) "New Story" else "New Reel", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("reel_upload_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (selectedUploadMode == 0) {
                        IconButton(onClick = { showCloudinarySetupDialog = true }) {
                            Icon(Icons.Rounded.CloudDone, contentDescription = "Cloudinary Setup")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (AppFeatureFlags.ENABLE_STORY && AppFeatureFlags.ENABLE_REELS) {
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_mode_switcher")
                ) {
                    SegmentedButton(
                        selected = selectedUploadMode == 0,
                        onClick = { selectedUploadMode = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("upload_mode_reel_tab")
                    ) {
                        Text("Reel", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                    SegmentedButton(
                        selected = selectedUploadMode == 1,
                        onClick = { selectedUploadMode = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("upload_mode_story_tab")
                    ) {
                        Text("Story", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    }
                }
            }

            if (selectedUploadMode == 1 && AppFeatureFlags.ENABLE_STORY) {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("story_gallery_launcher_card")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(64.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = "Story Gallery",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }
                        Text(
                            text = "Share a Story from Gallery",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Apni gallery se photo ya video chunein — poora Story editor khulega with Music (iTunes + live lyrics + waveform trim), Filters & Effects, Text, Stickers, Draw, Label AI, Save, Archive, Highlights aur Close Friends.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Button(
                            onClick = {
                                storyGalleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("story_pick_gallery_media_button")
                        ) {
                            Icon(Icons.Rounded.PermMedia, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Pick Photo / Video from Gallery", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            } else {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (remainingQuota > 0) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (remainingQuota > 0) Icons.Rounded.VerifiedUser else Icons.Rounded.Block,
                        contentDescription = null
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "24h Upload Limit: $uploadsUsedToday / $REEL_DAILY_UPLOAD_LIMIT used",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (remainingQuota > 0) "$remainingQuota reel(s) baki hain • Direct Cloudinary upload (1–60s video)."
                            else "Aaj ki limit poori ho gayi hai.",
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "1. Video Chunein (1–60s)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedButton(
                        onClick = {
                            videoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("reel_pick_local_video_button")
                    ) {
                        Icon(Icons.Rounded.VideoFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (pickedVideoUri != null) "Change Video (${inspectedDurationSec ?: 0}s)" else "Pick Video from Gallery",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (isInspectingVideo) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text("Video check ho raha hai...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    inspectionError?.let { err ->
                        Text(text = err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                    }
                    if (previewFrameBitmap != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.Black),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = previewFrameBitmap!!.asImageBitmap(),
                                contentDescription = "Selected Reel video preview",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (selectedPreviewFilter.previewOverlayAlpha > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Color(selectedPreviewFilter.previewOverlayColor)
                                                .copy(alpha = selectedPreviewFilter.previewOverlayAlpha)
                                        )
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color.Black.copy(alpha = 0.6f),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = "${selectedPreviewFilter.label} • ${inspectedDurationSec ?: 0}s",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Text(
                            text = "Filters / Effects Preview",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CameraLensFilter.entries.take(8).forEach { filter ->
                                val isSelected = selectedPreviewFilter == filter
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { selectedPreviewFilter = filter }
                                        .padding(2.dp)
                                        .testTag("reel_filter_preview_${filter.id}")
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                Brush.linearGradient(
                                                    listOf(
                                                        Color(filter.swatchStartColor),
                                                        Color(filter.swatchEndColor)
                                                    )
                                                )
                                            )
                                            .border(
                                                width = if (isSelected) 2.dp else 0.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                shape = RoundedCornerShape(10.dp)
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = filter.shortBadge,
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = filter.label,
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.widthIn(max = 58.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = captionInput,
                        onValueChange = { if (it.length <= 300) captionInput = it },
                        label = { Text("Caption & #Hashtags (${captionInput.length}/300)") },
                        placeholder = { Text("Apni reel ke baare mein likhein...") },
                        maxLines = 4,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().testTag("reel_caption_input")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        quickHashtags.forEach { tag ->
                            FilterChip(
                                selected = captionInput.contains(tag, ignoreCase = true),
                                onClick = {
                                    if (!captionInput.contains(tag, ignoreCase = true)) {
                                        captionInput = if (captionInput.isBlank()) tag else "$captionInput $tag"
                                    }
                                },
                                label = { Text(tag, fontSize = 11.sp) }
                            )
                        }
                    }
                    Text("Category", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        categories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, fontSize = 12.sp) }
                            )
                        }
                    }
                    Text("Audience", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        audiences.forEach { aud ->
                            FilterChip(
                                selected = selectedAudience == aud,
                                onClick = { selectedAudience = aud },
                                label = { Text(aud) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Card(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().clickable { copyrightConfirmed = !copyrightConfirmed }
                    ) {
                        Checkbox(checked = copyrightConfirmed, onCheckedChange = { copyrightConfirmed = it })
                        Text(
                            text = "Yeh video mera apna hai aur isme kisi aur ka copyright nahi hai.",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().clickable { isAiGenerated = !isAiGenerated }
                    ) {
                        Text("Kya yeh video AI se banaya ya kaafi badla gaya hai?", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = isAiGenerated, onCheckedChange = { isAiGenerated = it })
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().clickable { alsoShareToStory = !alsoShareToStory }
                    ) {
                        Text("Also share to Your Story", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        Switch(checked = alsoShareToStory, onCheckedChange = { alsoShareToStory = it })
                    }
                    // Two-way Identity Privacy Toggle (default: Hide My ID -> Ajnabi Sathi)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Identity Privacy",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Bold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = hideId,
                                onClick = { hideId = true },
                                label = { Text("Hide My ID") },
                                leadingIcon = if (hideId) {
                                    { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier.weight(1f).testTag("reel_hide_id_chip")
                            )
                            FilterChip(
                                selected = !hideId,
                                onClick = { hideId = false },
                                label = { Text("Show My ID") },
                                leadingIcon = if (!hideId) {
                                    { Icon(Icons.Rounded.Person, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                } else null,
                                modifier = Modifier.weight(1f).testTag("reel_show_id_chip")
                            )
                        }
                        Text(
                            text = if (hideId) "Reel par 'Ajnabi Sathi' aur neutral avatar dikhega." else "Reel par aapka @username handle dikhega.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().clickable { showMoreOptions = !showMoreOptions }
                    ) {
                        Text("More options", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Icon(if (showMoreOptions) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = null)
                    }
                    AnimatedVisibility(visible = showMoreOptions) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("High-quality upload", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = highQualityUpload, onCheckedChange = { highQualityUpload = it })
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Hide like & share counts", style = MaterialTheme.typography.bodySmall)
                                Switch(checked = hideLikeShareCounts, onCheckedChange = { hideLikeShareCounts = it })
                            }
                        }
                    }
                }
            }

            submitError?.let { err ->
                Text(text = err, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = {
                        val uri = pickedVideoUri
                        if (uri != null) {
                            ReelDraftsStore.saveDraft(
                                context,
                                SavedReelDraft(
                                    id = UUID.randomUUID().toString(),
                                    mediaUriString = uri.toString(),
                                    caption = captionInput.trim(),
                                    category = selectedCategory,
                                    audience = selectedAudience,
                                    isAiGenerated = isAiGenerated,
                                    alsoShareToStory = alsoShareToStory,
                                    highQualityUpload = highQualityUpload,
                                    hideLikeShareCounts = hideLikeShareCounts,
                                    durationSeconds = effectiveDurationSec,
                                    savedAtMs = System.currentTimeMillis()
                                )
                            )
                            onBack()
                        }
                    },
                    enabled = pickedVideoUri != null && !isPublishing,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).height(50.dp)
                ) {
                    Text("Save draft", fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = {
                        val uri = pickedVideoUri ?: return@Button
                        if (!canPublish) return@Button
                        if (!CloudinaryConfig.isConfigured(context)) {
                            showCloudinarySetupDialog = true
                            return@Button
                        }
                        isPublishing = true
                        submitError = null
                        val extractedHashtags = Regex("#[\\w]+").findAll(captionInput).map { it.value }.distinct().toList()
                        scope.launch {
                            val duplicateNow = onCheckDuplicateHash(computedFileHash)
                            if (duplicateNow) {
                                isDuplicateHash = true
                                isPublishing = false
                                submitError = "Yeh video pehle se uploaded hai."
                                return@launch
                            }
                            val cloudRes = CloudinaryVideoUploader.uploadReelVideo(
                                context = context,
                                videoUri = uri,
                                highQualityUpload = highQualityUpload,
                                clearOnSuccess = false
                            )
                            cloudRes.onFailure { err ->
                                isPublishing = false
                                submitError = err.localizedMessage ?: "Cloudinary upload fail ho gaya."
                            }.onSuccess { uploaded ->
                                onPublishReel(
                                    uploaded.videoUrl,
                                    uploaded.thumbnailUrl,
                                    captionInput.trim(),
                                    effectiveDurationSec,
                                    computedFileHash,
                                    extractedHashtags,
                                    selectedCategory,
                                    selectedAudience,
                                    isAiGenerated,
                                    copyrightConfirmed,
                                    highQualityUpload,
                                    hideLikeShareCounts,
                                    hideId
                                ) { res ->
                                    com.example.data.UploadProgressManager.completeAndClear()
                                    isPublishing = false
                                    res.onSuccess { onPublished() }
                                        .onFailure { err -> submitError = err.localizedMessage ?: "Reel publish nahi ho saki." }
                                }
                            }
                        }
                    },
                    enabled = canPublish,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.3f).height(50.dp).testTag("reel_publish_button")
                ) {
                    if (isPublishing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Uploading...")
                    } else {
                        Text(com.example.data.LocalAppStrings.current.shareLabel, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}
