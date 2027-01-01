package com.example.ui.stories

import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.MediaActionsHelper
import com.example.data.StoryItem
import com.example.data.UserPublicProfile
import com.example.data.strictUsernameHandle
import com.example.ui.components.AvatarBadge
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

/**
 * Full-screen Owner-Only Story Archive & Profile Highlights manager.
 * Stories archived when `Save story to archive` is ON stay privately visible here after 24h.
 */
@Composable
fun StoryArchiveAndHighlightsScreen(
    ownerUid: String,
    firestore: FirebaseFirestore?,
    onSaveStoryToGallery: (StoryItem) -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val storeVersion by StoryArchiveHighlightsStore.version.collectAsState()

    val archivedStories = remember(ownerUid, storeVersion) {
        StoryArchiveHighlightsStore.loadArchivedStories(context, ownerUid)
    }
    val highlights = remember(ownerUid, storeVersion) {
        StoryArchiveHighlightsStore.loadHighlights(context, ownerUid)
    }
    var privacy by remember(ownerUid) { mutableStateOf(StoryPrivacyStore.load(context, ownerUid)) }
    var editingHighlight by remember { mutableStateOf<StoryHighlight?>(null) }
    var showCreateHighlight by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("story_archive_screen")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Story Archive & Highlights",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }
            HorizontalDivider()

            // Save to archive ON/OFF toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Save story to archive", fontWeight = FontWeight.SemiBold)
                    Text(
                        if (privacy.saveToArchive) "ON · Stories stay private here after 24h" else "OFF · Stories expire & delete after 24h",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = privacy.saveToArchive,
                    onCheckedChange = { enabled ->
                        val next = privacy.copy(saveToArchive = enabled)
                        privacy = next
                        StoryPrivacyStore.save(context, ownerUid, next, firestore)
                    }
                )
            }

            // Highlights row (Create / Edit / Remove)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Profile Highlights (${highlights.size})", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                TextButton(onClick = { showCreateHighlight = true }) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Highlight")
                }
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(highlights, key = { it.id }) { hl ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(68.dp)
                            .clickable { editingHighlight = hl }
                            .testTag("story_highlight_item_${hl.id}")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(58.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .border(2.dp, MaterialTheme.colorScheme.primary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(hl.coverEmoji.ifBlank { "✨" }, fontSize = 24.sp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(hl.title, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            HorizontalDivider()

            if (archivedStories.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Icon(Icons.Rounded.History, contentDescription = null, tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(44.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("No archived stories yet", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Stories posted with 'Save story to archive' ON appear here privately.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    contentPadding = PaddingValues(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(archivedStories, key = { it.id }) { story ->
                        val bmp = remember(story.imageBase64) {
                            story.imageBase64?.let { raw ->
                                runCatching {
                                    val bytes = Base64.decode(raw, Base64.DEFAULT)
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                }.getOrNull()
                            }
                        }
                        Box(
                            modifier = Modifier
                                .aspectRatio(0.66f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.verticalGradient(listOf(Color(0xFF1A2E2B), Color(0xFF0B141A)))
                                )
                        ) {
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Archived story",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Text(
                                    text = story.caption.ifBlank { story.overlayText ?: "Story" },
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    textAlign = TextAlign.Center,
                                    maxLines = 4,
                                    modifier = Modifier.align(Alignment.Center).padding(8.dp)
                                )
                            }
                            Text(
                                text = remember(story.createdAtMs) {
                                    SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(story.createdAtMs))
                                },
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                                    .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .background(Color.Black.copy(alpha = 0.52f)),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                IconButton(
                                    onClick = {
                                        onSaveStoryToGallery(story)
                                        if (!story.imageBase64.isNullOrBlank()) {
                                            scope.launch {
                                                val ok = MediaActionsHelper.downloadPublicMediaToGallery(
                                                    context = context,
                                                    mediaUrl = null,
                                                    imageBase64 = story.imageBase64,
                                                    isVideo = false,
                                                    isPrivate = false,
                                                    filePrefix = "sukoon_story"
                                                )
                                                Toast.makeText(
                                                    context,
                                                    if (ok.isSuccess) "Saved to gallery" else "Save failed",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = "Save to gallery", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        StoryArchiveHighlightsStore.removeArchivedStory(context, ownerUid, story.id, firestore)
                                    }
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete archived story", tint = Color(0xFFFF8A80), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateHighlight || editingHighlight != null) {
        val target = editingHighlight
        CreateEditHighlightDialog(
            existing = target,
            archivedStories = archivedStories,
            onSave = { title, emoji, storyIds ->
                val hl = (target ?: StoryHighlight(id = UUID.randomUUID().toString(), ownerUid = ownerUid)).copy(
                    title = title,
                    coverEmoji = emoji,
                    storyIds = storyIds,
                    updatedAtMs = System.currentTimeMillis()
                )
                StoryArchiveHighlightsStore.saveHighlight(context, ownerUid, hl, firestore)
                showCreateHighlight = false
                editingHighlight = null
            },
            onDelete = if (target != null) {
                {
                    StoryArchiveHighlightsStore.deleteHighlight(context, ownerUid, target.id, firestore)
                    editingHighlight = null
                }
            } else null,
            onDismiss = {
                showCreateHighlight = false
                editingHighlight = null
            }
        )
    }
}

@Composable
private fun CreateEditHighlightDialog(
    existing: StoryHighlight?,
    archivedStories: List<StoryItem>,
    onSave: (title: String, emoji: String, storyIds: List<String>) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit
) {
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var emoji by remember { mutableStateOf(existing?.coverEmoji ?: "✨") }
    var selectedIds by remember { mutableStateOf(existing?.storyIds?.toSet().orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Highlight" else "Edit Highlight", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(24) },
                    label = { Text("Highlight name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("✨", "❤️", "🌿", "🎵", "📸", "🌙").forEach { em ->
                        Surface(
                            shape = CircleShape,
                            color = if (emoji == em) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { emoji = em }
                        ) {
                            Box(Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                                Text(em, fontSize = 18.sp)
                            }
                        }
                    }
                }
                if (archivedStories.isNotEmpty()) {
                    Text("Select archived stories (${selectedIds.size})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                        items(archivedStories, key = { it.id }) { s ->
                            val checked = s.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - s.id else selectedIds + s.id
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = null)
                                Text(
                                    text = s.caption.ifBlank { s.overlayText ?: s.storyType },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(title.trim().ifBlank { "Highlights" }, emoji, selectedIds.toList()) }) {
                Text("Save")
            }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Remove", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

/**
 * Searchable Story Viewers bottom sheet showing heart reactions plus
 * Views, Likes, Replies, and Shares counts.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchableStoryViewersSheet(
    viewerIds: List<String>,
    likes: List<String>,
    replyCount: Long,
    shareCount: Long,
    currentUserId: String,
    resolvedProfiles: Map<String, UserPublicProfile?>,
    onDismiss: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    val likeSet = remember(likes) { likes.toSet() }
    val unifiedUids = remember(viewerIds, likes) {
        (likes.asReversed() + viewerIds.asReversed()).distinct()
    }
    val filteredUids = remember(unifiedUids, searchQuery, resolvedProfiles) {
        val q = searchQuery.trim().lowercase(Locale.ROOT).removePrefix("@")
        if (q.isBlank()) unifiedUids
        else unifiedUids.filter { uid ->
            val handle = resolvedProfiles[uid]?.strictUsernameHandle().orEmpty().lowercase(Locale.ROOT)
            handle.contains(q)
        }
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
            // Metrics summary row: Views, Likes, Replies, Shares
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StoryMetricPill("Views ${viewerIds.size}", Color.White.copy(alpha = 0.12f), Color.White)
                StoryMetricPill("♥ ${likes.size}", Color(0xFFFF2D55).copy(alpha = 0.22f), Color(0xFFFF8AA0))
                StoryMetricPill("Replies $replyCount", Color.White.copy(alpha = 0.12f), Color.White)
                StoryMetricPill("Shares $shareCount", Color.White.copy(alpha = 0.12f), Color.White)
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it.take(40) },
                placeholder = { Text("Search viewers @username", color = Color.White.copy(alpha = 0.55f), fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.7f)) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF8EF5C7),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("story_viewers_search_input")
            )

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            if (filteredUids.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (unifiedUids.isEmpty()) "Abhi kisi ne yeh story nahi dekhi hai." else "No matching viewers",
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filteredUids, key = { it }) { uid ->
                        val prof = resolvedProfiles[uid]
                        val handle = prof?.strictUsernameHandle()?.ifBlank { "@user" } ?: "@user"
                        val liked = uid in likeSet
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarBadge(
                                avatarIndex = prof?.avatarIndex ?: 0L,
                                avatarBase64 = prof?.avatarBase64,
                                size = 40.dp,
                                isVip = prof?.hasActiveVipFrame() == true
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = if (uid == currentUserId) "$handle (You)" else handle,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (liked) {
                                Icon(
                                    Icons.Rounded.Favorite,
                                    contentDescription = "Liked story",
                                    tint = Color(0xFFFF2D55),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryMetricPill(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(12.dp), color = bg, border = BorderStroke(0.5.dp, Color.White.copy(alpha = 0.14f))) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
        )
    }
}
