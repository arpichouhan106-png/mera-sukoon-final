package com.example.ui.reels

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.OutlinedFlag
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PrivateChat
import com.example.data.REEL_REASON_COPYRIGHT
import com.example.data.REEL_REPORT_REASONS
import com.example.data.ReelComment
import com.example.data.ReelItem
import com.example.data.UserPublicProfile
import com.example.data.formatChatClockTime
import com.example.data.formatChatDateLabel
import com.example.ui.components.AvatarBadge
import kotlinx.coroutines.flow.Flow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelMoreOptionsBottomSheet(
    reel: ReelItem,
    isReelOwner: Boolean,
    onDeleteClick: () -> Unit,
    onReportClick: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("reel_more_options_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (isReelOwner) {
                Surface(
                    onClick = onDeleteClick,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("reel_more_delete_option_${reel.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete Reel",
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = com.example.data.LocalAppStrings.current.deleteLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            } else {
                Surface(
                    onClick = onReportClick,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("reel_more_report_option_${reel.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OutlinedFlag,
                            contentDescription = "Report Reel",
                            tint = MaterialTheme.colorScheme.error
                        )
                        Text(
                            text = com.example.data.LocalAppStrings.current.reportLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ReelDeleteConfirmDialog(
    onCancel: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = {
            Text(
                text = "Delete Reel?",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "Kya aap sach me yeh Reel permanently delete karna chahte hain?"
            )
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("reel_delete_cancel_button")
            ) {
                Text(com.example.data.LocalAppStrings.current.cancelLabel)
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("reel_delete_confirm_button")
            ) {
                Text(com.example.data.LocalAppStrings.current.deleteLabel, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelShareBottomSheet(
    reel: ReelItem,
    currentUserId: String,
    isGuestMode: Boolean,
    connectedFriendChats: List<PrivateChat>,
    friendProfiles: Map<String, UserPublicProfile?>,
    onLoadFriendProfile: (String) -> Unit,
    onSendToFriend: (PrivateChat, (Boolean) -> Unit) -> Unit,
    onExternalShare: () -> Unit,
    onRequireGoogleLogin: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboardManager = LocalClipboardManager.current
    var searchQuery by remember(reel.id) { mutableStateOf("") }
    var sentFriendChatIds by remember(reel.id) { mutableStateOf<Set<String>>(emptySet()) }
    var sendingChatId by remember(reel.id) { mutableStateOf<String?>(null) }

    val friendEntries = remember(connectedFriendChats, currentUserId, searchQuery, friendProfiles.size) {
        connectedFriendChats.mapNotNull { chat ->
            val isUser1Self = chat.user1Id == currentUserId
            val friendId = if (isUser1Self) chat.user2Id else chat.user1Id
            if (friendId.isBlank() || friendId == currentUserId) return@mapNotNull null
            val profile = friendProfiles[friendId]
            val name = profile?.nickname?.takeIf { it.isNotBlank() }
                ?: (if (isUser1Self) chat.user2Name else chat.user1Name).ifBlank { "Dost" }
            val uniqueId = profile?.uniqueId?.takeIf { it.isNotBlank() }
                ?: if (isUser1Self) chat.user2UniqueId else chat.user1UniqueId
            val avatarIndex = profile?.avatarIndex
                ?: if (isUser1Self) chat.user2AvatarIndex else chat.user1AvatarIndex
            val avatarBase64 = profile?.avatarBase64
            Triple(chat, friendId, Triple(name, uniqueId, Pair(avatarIndex, avatarBase64)))
        }.filter { (_, _, info) ->
            val q = searchQuery.trim()
            q.isEmpty() ||
                info.first.contains(q, ignoreCase = true) ||
                info.second.contains(q, ignoreCase = true)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("reel_share_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Share Reel",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search friend by name...") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search friends"
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search"
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reel_share_friend_search")
            )

            if (isGuestMode) {
                Surface(
                    onClick = onRequireGoogleLogin,
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Friends ko chat me Reel bhejne ke liye Google se sign in karein",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(14.dp),
                        textAlign = TextAlign.Center
                    )
                }
            } else if (friendEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (searchQuery.isBlank()) {
                            "Abhi koi connected friend nahi mila."
                        } else {
                            "\"$searchQuery\" naam ka koi friend nahi mila."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 230.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(friendEntries, key = { it.first.id }) { (chat, friendId, info) ->
                        val (friendName, _, avatarInfo) = info
                        val (avatarIndex, avatarBase64) = avatarInfo
                        val isSent = chat.id in sentFriendChatIds
                        val isSending = sendingChatId == chat.id

                        LaunchedEffect(friendId) {
                            onLoadFriendProfile(friendId)
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(
                                    enabled = !isSent && !isSending,
                                    role = Role.Button
                                ) {
                                    sendingChatId = chat.id
                                    onSendToFriend(chat) { ok ->
                                        sendingChatId = null
                                        if (ok) {
                                            sentFriendChatIds = sentFriendChatIds + chat.id
                                            Toast.makeText(
                                                context,
                                                "$friendName ko Reel bhej di gayi!",
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                    }
                                }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                                .testTag("reel_share_friend_${chat.id}")
                        ) {
                            Box(contentAlignment = Alignment.BottomEnd) {
                                AvatarBadge(
                                    avatarIndex = avatarIndex,
                                    avatarBase64 = avatarBase64,
                                    size = 50.dp,
                                    showOnlineDot = false
                                )
                                if (isSent) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFF0E7C61),
                                        border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = "Sent",
                                            tint = Color.White,
                                            modifier = Modifier.padding(2.dp)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (isSent) "Sent ✓" else friendName,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSent) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSent) Color(0xFF0E7C61) else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ExternalShareActionItem(
                    icon = Icons.AutoMirrored.Rounded.Send,
                    label = "WhatsApp",
                    tint = Color(0xFF25D366),
                    testTag = "reel_share_whatsapp",
                    onClick = {
                        onExternalShare()
                        val shareText = buildReelShareText(reel)
                        val waIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            setPackage("com.whatsapp")
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        try {
                            context.startActivity(waIntent)
                        } catch (_: Exception) {
                            val fallback = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(fallback, "Share Reel"))
                        }
                    }
                )
                ExternalShareActionItem(
                    icon = Icons.Rounded.ContentCopy,
                    label = "Copy link",
                    tint = MaterialTheme.colorScheme.primary,
                    testTag = "reel_share_copy_link",
                    onClick = {
                        onExternalShare()
                        val linkToCopy = reel.videoUrl.ifBlank { buildReelShareText(reel) }
                        clipboardManager.setText(AnnotatedString(linkToCopy))
                        Toast.makeText(context, "Reel link copy ho gaya!", Toast.LENGTH_SHORT).show()
                    }
                )
                ExternalShareActionItem(
                    icon = Icons.Rounded.OpenInNew,
                    label = "More",
                    tint = MaterialTheme.colorScheme.onSurface,
                    testTag = "reel_share_more",
                    onClick = {
                        onExternalShare()
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, buildReelShareText(reel))
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Reel"))
                    }
                )
            }
        }
    }
}

@Composable
private fun ExternalShareActionItem(
    icon: ImageVector,
    label: String,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = CircleShape,
            color = tint.copy(alpha = 0.14f),
            modifier = Modifier.size(46.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelCommentsBottomSheet(
    reel: ReelItem,
    isGuestMode: Boolean,
    observeComments: (String) -> Flow<List<ReelComment>>,
    onPostComment: (String, Boolean, (Boolean) -> Unit) -> Unit,
    onRequireGoogleLogin: () -> Unit,
    onDismiss: () -> Unit
) {
    val commentsFlow = remember(reel.id) { observeComments(reel.id) }
    val comments by commentsFlow.collectAsState(initial = emptyList())
    var inputText by remember(reel.id) { mutableStateOf("") }
    var isSending by remember(reel.id) { mutableStateOf(false) }
    var commentHideId by remember(reel.id) { mutableStateOf(true) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("reel_comments_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .heightIn(min = 320.dp, max = 520.dp)
                .padding(horizontal = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Comments (${comments.size.coerceAtLeast(reel.commentsCount.toInt())})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (commentHideId) "🔒 Ajnabi Sathi" else "👤 Show ID",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Switch(
                        checked = commentHideId,
                        onCheckedChange = { commentHideId = it },
                        modifier = Modifier.testTag("reel_comment_hide_id_switch")
                    )
                }
            }
            HorizontalDivider()

            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (comments.isEmpty()) {
                    item(key = "empty_comments", contentType = "empty_comments") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Abhi koi comment nahi hai. Pehla comment likhein!",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                } else {
                    items(comments, key = { it.id }, contentType = { "reel_comment" }) { comment ->
                        val isAnonComment = comment.hideId
                        val commentAuthorName = if (isAnonComment) "Ajnabi Sathi" else comment.userName.ifBlank { "Dost" }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AvatarBadge(
                                avatarIndex = if (isAnonComment) 0L else comment.userAvatarIndex,
                                avatarBase64 = if (isAnonComment) null else comment.userAvatarBase64,
                                size = 34.dp,
                                showOnlineDot = false
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = commentAuthorName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (comment.createdAtMs > 0L) {
                                        Text(
                                            text = "${formatChatDateLabel(comment.createdAtMs)} • ${formatChatClockTime(comment.createdAtMs)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = comment.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { if (it.length <= 400) inputText = it },
                    placeholder = { Text("Ek pyaara comment likhein...") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reel_comment_input")
                )
                IconButton(
                    onClick = {
                        if (isGuestMode) {
                            onRequireGoogleLogin()
                            return@IconButton
                        }
                        val trimmed = inputText.trim()
                        if (trimmed.isNotEmpty() && !isSending) {
                            isSending = true
                            onPostComment(trimmed, commentHideId) { ok ->
                                isSending = false
                                if (ok) inputText = ""
                            }
                        }
                    },
                    enabled = inputText.isNotBlank() && !isSending,
                    modifier = Modifier
                        .background(
                            if (inputText.isNotBlank()) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceVariant,
                            CircleShape
                        )
                        .testTag("reel_comment_send_button")
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send Comment",
                            tint = if (inputText.isNotBlank()) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReelReportBottomSheet(
    reel: ReelItem,
    onSubmit: (reason: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedReason by remember(reel.id) { mutableStateOf(REEL_REASON_COPYRIGHT) }
    var note by remember(reel.id) { mutableStateOf("") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("reel_report_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.OutlinedFlag,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
                Text(
                    text = "Report Reel",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = "Kripya reason chunein. 3 alag users ki report aane par yeh reel review ke liye automatically chhupa di jayegi.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            REEL_REPORT_REASONS.forEach { reason ->
                val isSelected = selectedReason == reason
                Surface(
                    onClick = { selectedReason = reason },
                    shape = RoundedCornerShape(14.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        width = if (isSelected) 1.5.dp else 1.dp,
                        color = if (isSelected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("reel_report_reason_${reason.hashCode()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = isSelected,
                            onClick = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = reason,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 240) note = it },
                label = { Text("Extra detail (optional)") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reel_report_note_input")
            )

            Button(
                onClick = { onSubmit(selectedReason, note) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("reel_report_submit_button")
            ) {
                Text("Submit Report", fontWeight = FontWeight.Bold)
            }
        }
    }
}
