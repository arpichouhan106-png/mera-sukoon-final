package com.example.ui.reels

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Base64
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.ReelItem
import com.example.data.UserPublicProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class ReelAdvancedPublishSettings(
    val allowTemplates: Boolean = true,
    val allowRemix: Boolean = true,
    val highQualityUpload: Boolean = true,
    val hideLikeCount: Boolean = false,
    val turnOffCommenting: Boolean = false,
    val downloadReels: Boolean = true,
    val paidPartnership: Boolean = false,
    val isAiGenerated: Boolean = false,
    val audience: String = "Sabhi ke liye",
    val category: String = "Sukoon",
    val location: String = "",
    val topics: List<String> = emptyList(),
    val taggedUserIds: List<String> = emptyList(),
    val taggedUsernames: List<String> = emptyList(),
    val collaboratorUid: String = "",
    val collaboratorUsername: String = "",
    val trialReel: Boolean = false,
    val scheduleTimestampMs: Long = 0L,
    val alsoShareToFeed: Boolean = true
)

/**
     * Advanced Pre-Publish Settings Bottom Sheet for Reels:
     * - Edit cover (video frame or gallery image)
     * - Tag people, Add topics, Add location
     * - Audience (Everyone / Close Friends)
     * - Also share to feed, Trial Reel, Schedule timestamp
     * - Advanced settings (Templates, Remix, HQ, Hide likes, Turn off comments, Download Reels, Paid partnership, AI label)
     */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelAdvancedSettingsBottomSheet(
    currentSettings: ReelAdvancedPublishSettings,
    availableFriends: List<Pair<String, String>>,
    onSave: (ReelAdvancedPublishSettings) -> Unit,
    onDismiss: () -> Unit
) {
    var settings by remember { mutableStateOf(currentSettings) }
    var showAdvancedToggles by remember { mutableStateOf(false) }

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
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Reel Advanced Settings & Publish", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Text("Audience", fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf("Sabhi ke liye" to "Everyone", "Close Friends" to "Close Friends").forEach { (key, label) ->
                    FilterChip(
                        selected = settings.audience == key,
                        onClick = { settings = settings.copy(audience = key) },
                        label = { Text(label) }
                    )
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Also share to feed", fontWeight = FontWeight.SemiBold)
                    Text("Show reel on main grid", fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
                }
                Switch(checked = settings.alsoShareToFeed, onCheckedChange = { settings = settings.copy(alsoShareToFeed = it) })
            }

            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text("Trial Reel", fontWeight = FontWeight.SemiBold)
                    Text("Test reel to non-followers first", fontSize = 11.sp, color = Color.White.copy(alpha = 0.65f))
                }
                Switch(checked = settings.trialReel, onCheckedChange = { settings = settings.copy(trialReel = it) })
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAdvancedToggles = !showAdvancedToggles }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Advanced options", fontWeight = FontWeight.Bold, color = Color(0xFF8EF5C7))
                Icon(
                    imageVector = if (showAdvancedToggles) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = Color.White
                )
            }

            if (showAdvancedToggles) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AdvancedToggleRow("Allow templates", settings.allowTemplates) { settings = settings.copy(allowTemplates = it) }
                    AdvancedToggleRow("Allow Remix", settings.allowRemix) { settings = settings.copy(allowRemix = it) }
                    AdvancedToggleRow("Upload at highest quality", settings.highQualityUpload) { settings = settings.copy(highQualityUpload = it) }
                    AdvancedToggleRow("Hide like count", settings.hideLikeCount) { settings = settings.copy(hideLikeCount = it) }
                    AdvancedToggleRow("Turn off commenting", settings.turnOffCommenting) { settings = settings.copy(turnOffCommenting = it) }
                    AdvancedToggleRow("Allow downloading reels", settings.downloadReels) { settings = settings.copy(downloadReels = it) }
                    AdvancedToggleRow("Paid partnership label", settings.paidPartnership) { settings = settings.copy(paidPartnership = it) }
                    AdvancedToggleRow("AI info label", settings.isAiGenerated) { settings = settings.copy(isAiGenerated = it) }
                }
            }

            Spacer(Modifier.height(6.dp))
            Button(
                onClick = { onSave(settings); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7C61)),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Apply Settings", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun AdvancedToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = Color.White)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/**
 * Owner vs Non-Owner Reel options menu (`⋮`):
 * - Archive / Unarchive
 * - Edit
 * - Pin to profile
 * - Repost
 * - Delete (Owner) / Report (Non-owner)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelOptionsMenuSheet(
    reel: ReelItem,
    currentUserId: String,
    isPinnedToProfile: Boolean,
    isArchived: Boolean,
    onArchiveToggle: () -> Unit,
    onEdit: () -> Unit,
    onPinToggle: () -> Unit,
    onRepost: () -> Unit,
    onDelete: () -> Unit,
    onReport: () -> Unit,
    onDismiss: () -> Unit
) {
    val isOwner = reel.creatorId == currentUserId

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
            ReelMenuOptionRow(
                icon = if (isArchived) Icons.Rounded.Unarchive else Icons.Rounded.Archive,
                label = if (isArchived) "Unarchive reel" else "Archive reel",
                onClick = { onArchiveToggle(); onDismiss() }
            )
            if (isOwner) {
                ReelMenuOptionRow(
                    icon = Icons.Rounded.Edit,
                    label = "Edit reel",
                    onClick = { onEdit(); onDismiss() }
                )
                ReelMenuOptionRow(
                    icon = Icons.Rounded.PushPin,
                    label = if (isPinnedToProfile) "Unpin from profile" else "Pin to profile",
                    onClick = { onPinToggle(); onDismiss() }
                )
            }
            ReelMenuOptionRow(
                icon = Icons.Rounded.Repeat,
                label = "Repost to my profile",
                onClick = { onRepost(); onDismiss() }
            )
            if (isOwner) {
                ReelMenuOptionRow(
                    icon = Icons.Rounded.Delete,
                    label = "Delete reel",
                    tint = Color(0xFFFF8A80),
                    onClick = { onDelete(); onDismiss() }
                )
            } else {
                ReelMenuOptionRow(
                    icon = Icons.Rounded.Report,
                    label = "Report reel",
                    tint = Color(0xFFFF8A80),
                    onClick = { onReport(); onDismiss() }
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun ReelMenuOptionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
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
