package com.example.ui.confessions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DilKiBaatPost

data class PostAdvancedPublishSettings(
    val caption: String = "",
    val musicTitle: String? = null,
    val taggedUsernames: List<String> = emptyList(),
    val collaboratorUsername: String = "",
    val location: String = "",
    val audience: String = "Everyone",
    val reminderTitle: String = "",
    val altText: String = "",
    val paidPartnership: Boolean = false,
    val isAiGenerated: Boolean = false,
    val scheduleTimestampMs: Long = 0L,
    val hideLikeAndViews: Boolean = false,
    val turnOffCommenting: Boolean = false,
    val carouselAspect: String = "1:1",
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val structure: Float = 0f,
    val warmth: Float = 0f,
    val saturation: Float = 1f,
    val fade: Float = 0f,
    val highlights: Float = 0f,
    val shadows: Float = 0f,
    val vignette: Float = 0f,
    val sharpe: Float = 0f
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostAdvancedSettingsBottomSheet(
    currentSettings: PostAdvancedPublishSettings,
    onSave: (PostAdvancedPublishSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var settings by remember { mutableStateOf(currentSettings) }
    var showColorAdjustments by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131A1F),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Post Advanced & Pre-Publish Settings", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Text("Audience", fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("Everyone" to "Everyone", "Close Friends" to "Close Friends").forEach { (key, label) ->
                    FilterChip(
                        selected = settings.audience == key,
                        onClick = { settings = settings.copy(audience = key) },
                        label = { Text(label) }
                    )
                }
            }

            OutlinedTextField(
                value = settings.location,
                onValueChange = { settings = settings.copy(location = it) },
                label = { Text("Add location") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = settings.collaboratorUsername,
                onValueChange = { settings = settings.copy(collaboratorUsername = it) },
                label = { Text("Invite Collaborator (@username)") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = settings.altText,
                onValueChange = { settings = settings.copy(altText = it) },
                label = { Text("Alt text for accessibility") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showColorAdjustments = !showColorAdjustments }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Color & Carousel Adjustments", fontWeight = FontWeight.Bold, color = Color(0xFF8EF5C7))
                Icon(
                    imageVector = if (showColorAdjustments) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = Color.White
                )
            }

            if (showColorAdjustments) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Aspect Ratio", fontSize = 12.sp, color = Color.White.copy(alpha = 0.8f))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("1:1", "4:5", "3:4", "1.91:1").forEach { asp ->
                            FilterChip(
                                selected = settings.carouselAspect == asp,
                                onClick = { settings = settings.copy(carouselAspect = asp) },
                                label = { Text(asp, fontSize = 11.sp) }
                            )
                        }
                    }
                    Text("Brightness: ${String.format("%.1f", settings.brightness)}", fontSize = 11.sp)
                    Slider(
                        value = settings.brightness,
                        onValueChange = { settings = settings.copy(brightness = it) },
                        valueRange = -1f..1f
                    )
                    Text("Contrast: ${String.format("%.1f", settings.contrast)}", fontSize = 11.sp)
                    Slider(
                        value = settings.contrast,
                        onValueChange = { settings = settings.copy(contrast = it) },
                        valueRange = 0.5f..2f
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PostToggleRow("Paid partnership label", settings.paidPartnership) { settings = settings.copy(paidPartnership = it) }
                PostToggleRow("AI info label", settings.isAiGenerated) { settings = settings.copy(isAiGenerated = it) }
                PostToggleRow("Hide like and view counts", settings.hideLikeAndViews) { settings = settings.copy(hideLikeAndViews = it) }
                PostToggleRow("Turn off commenting", settings.turnOffCommenting) { settings = settings.copy(turnOffCommenting = it) }
            }

            Spacer(Modifier.height(6.dp))
            Button(
                onClick = { onSave(settings); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7C61)),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Apply Post Settings", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun PostToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = Color.White)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostOptionsMenuSheet(
    post: DilKiBaatPost,
    currentUserId: String,
    isPinnedToProfile: Boolean,
    isArchived: Boolean,
    onArchiveToggle: () -> Unit,
    onEdit: () -> Unit,
    onPinToggle: () -> Unit,
    onRepost: () -> Unit,
    onSaveToggle: () -> Unit,
    isSaved: Boolean,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onDismiss: () -> Unit
) {
    val isOwner = post.authorId == currentUserId

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131A1F),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            PostMenuOptionRow(
                icon = if (isSaved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                label = if (isSaved) "Remove from saved / Collections" else "Save to Collections",
                onClick = { onSaveToggle(); onDismiss() }
            )
            PostMenuOptionRow(
                icon = if (isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                label = if (isArchived) "Unarchive post" else "Archive post",
                onClick = { onArchiveToggle(); onDismiss() }
            )
            if (isOwner) {
                PostMenuOptionRow(
                    icon = Icons.Rounded.Edit,
                    label = "Edit post (caption, tags, location)",
                    onClick = { onEdit(); onDismiss() }
                )
                PostMenuOptionRow(
                    icon = Icons.Rounded.PushPin,
                    label = if (isPinnedToProfile) "Unpin from profile" else "Pin to profile",
                    onClick = { onPinToggle(); onDismiss() }
                )
            }
            PostMenuOptionRow(
                icon = Icons.Rounded.Repeat,
                label = "Repost to my profile",
                onClick = { onRepost(); onDismiss() }
            )
            if (isOwner) {
                PostMenuOptionRow(
                    icon = Icons.Rounded.Delete,
                    label = "Delete post",
                    tint = Color(0xFFFF8A80),
                    onClick = { onDelete(); onDismiss() }
                )
            } else {
                PostMenuOptionRow(
                    icon = Icons.Rounded.Report,
                    label = "Report post",
                    tint = Color(0xFFFF8A80),
                    onClick = { onReport(); onDismiss() }
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PostMenuOptionRow(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White.copy(alpha = 0.05f),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
            Text(text = label, fontWeight = FontWeight.SemiBold, color = tint, fontSize = 14.sp)
        }
    }
}
