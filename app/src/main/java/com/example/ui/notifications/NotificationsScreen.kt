package com.example.ui.notifications

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ChatRequest
import com.example.data.OwnerEscalationNotification
import com.example.data.UiState
import com.example.data.UserNotificationItem
import com.example.data.UserPublicProfile
import com.example.ui.components.AvatarBadge
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private enum class NotificationFilter(val label: String) {
    ALL("All"),
    REQUESTS("Requests"),
    STORY_LIKES("Story Likes"),
    POST_LIKES("Post Likes"),
    ESCALATIONS("Escalations")
}

private data class NotificationVisualMeta(
    val icon: ImageVector,
    val badgeColor: Color,
    val categoryLabel: String
)

private fun visualMetaForType(type: String): NotificationVisualMeta {
    return when (type.uppercase(Locale.ROOT)) {
        "STORY_LIKE" -> NotificationVisualMeta(
            icon = Icons.Default.Favorite,
            badgeColor = Color(0xFFE91E63),
            categoryLabel = "Story Like"
        )
        "POST_LIKE" -> NotificationVisualMeta(
            icon = Icons.Default.Favorite,
            badgeColor = Color(0xFFFF5252),
            categoryLabel = "Post Like"
        )
        "FOLLOW_REQUEST", "NEW_FOLLOWER" -> NotificationVisualMeta(
            icon = Icons.Default.PersonAdd,
            badgeColor = Color(0xFF3949AB),
            categoryLabel = "Follow Alert"
        )
        "UNFOLLOWED" -> NotificationVisualMeta(
            icon = Icons.Default.PersonRemove,
            badgeColor = Color(0xFF78909C),
            categoryLabel = "Unfollow"
        )
        else -> NotificationVisualMeta(
            icon = Icons.Default.Notifications,
            badgeColor = Color(0xFF546E7A),
            categoryLabel = "Alert"
        )
    }
}

private fun formatNotificationTime(item: UserNotificationItem): String {
    val date = item.timestamp?.toDate() ?: return "Just now"
    val diffMs = (System.currentTimeMillis() - date.time).coerceAtLeast(0L)
    val mins = TimeUnit.MILLISECONDS.toMinutes(diffMs)
    val hours = TimeUnit.MILLISECONDS.toHours(diffMs)
    val days = TimeUnit.MILLISECONDS.toDays(diffMs)
    return when {
        mins < 1 -> "Just now"
        mins < 60 -> "${mins}m ago"
        hours < 24 -> "${hours}h ago"
        days < 7 -> "${days}d ago"
        else -> SimpleDateFormat("dd MMM", Locale.getDefault()).format(Date(date.time))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsScreen(
    notificationsState: UiState<List<UserNotificationItem>>,
    unreadCount: Int,
    incomingRequests: List<ChatRequest> = emptyList(),
    ownerEscalations: List<OwnerEscalationNotification> = emptyList(),
    onFetchUserProfile: (String, (UserPublicProfile?) -> Unit) -> Unit = { _, _ -> },
    onAcceptRequest: (ChatRequest) -> Unit = {},
    onRejectRequest: (ChatRequest) -> Unit = {},
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onMarkEscalationRead: (String) -> Unit = {},
    onBack: () -> Unit
) {
    var selectedFilter by remember { mutableStateOf(NotificationFilter.ALL) }
    val resolvedProfiles = remember { mutableStateMapOf<String, UserPublicProfile?>() }

    val rawNotifications = (notificationsState as? UiState.Success)?.data.orEmpty()
        .filter {
            it.type != "CHAT_MESSAGE" &&
                it.type != "STORY_REPLY" &&
                !it.title.contains("New Message", ignoreCase = true) &&
                !it.title.contains("New Story Reply", ignoreCase = true)
        }

    LaunchedEffect(incomingRequests, rawNotifications, ownerEscalations) {
        val uids = (
            incomingRequests.map { it.requesterId } +
                rawNotifications.map { it.senderUid } +
                ownerEscalations.map { it.userId }
            )
            .filter { it.isNotBlank() }
            .distinct()
        uids.forEach { uid ->
            if (!resolvedProfiles.containsKey(uid)) {
                resolvedProfiles[uid] = null
                onFetchUserProfile(uid) { profile ->
                    resolvedProfiles[uid] = profile
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("notifications_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Notifications 🔔",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        val unreadEscCount = ownerEscalations.count { !it.isRead }
                        val totalAttention = unreadCount + incomingRequests.size + unreadEscCount
                        if (totalAttention > 0) {
                            Text(
                                text = "$totalAttention active notification${if (totalAttention == 1) "" else "s"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            )
                        }
                    }
                },
                actions = {
                    if (unreadCount > 0) {
                        TextButton(
                            onClick = onMarkAllRead,
                            modifier = Modifier.testTag("mark_all_notifications_read")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DoneAll,
                                contentDescription = "Mark all read",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Read All",
                                color = MaterialTheme.colorScheme.onPrimary,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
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
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val visibleFilters = remember(ownerEscalations) {
                    if (ownerEscalations.isNotEmpty()) NotificationFilter.entries
                    else NotificationFilter.entries.filter { it != NotificationFilter.ESCALATIONS }
                }
                visibleFilters.forEach { filter ->
                    val label = when {
                        filter == NotificationFilter.REQUESTS && incomingRequests.isNotEmpty() ->
                            "${filter.label} (${incomingRequests.size})"
                        filter == NotificationFilter.ESCALATIONS && ownerEscalations.count { !it.isRead } > 0 ->
                            "${filter.label} (${ownerEscalations.count { !it.isRead }})"
                        else -> filter.label
                    }
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(label, maxLines = 1, softWrap = false) },
                        modifier = Modifier.testTag("notif_filter_${filter.name}")
                    )
                }
            }

            when (notificationsState) {
                is UiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = notificationsState.message,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                    }
                }
                is UiState.Success -> {
                    val showPendingRequests = selectedFilter == NotificationFilter.ALL ||
                        selectedFilter == NotificationFilter.REQUESTS
                    val visibleRequests = if (showPendingRequests) incomingRequests else emptyList()

                    val visibleEscalations = if (
                        selectedFilter == NotificationFilter.ALL ||
                        selectedFilter == NotificationFilter.ESCALATIONS
                    ) ownerEscalations else emptyList()

                    val filteredNotifs = remember(rawNotifications, selectedFilter) {
                        when (selectedFilter) {
                            NotificationFilter.ALL -> rawNotifications
                            NotificationFilter.REQUESTS -> rawNotifications.filter {
                                it.type == "FOLLOW_REQUEST" ||
                                    it.type == "NEW_FOLLOWER" ||
                                    it.type == "UNFOLLOWED"
                            }
                            NotificationFilter.STORY_LIKES -> rawNotifications.filter {
                                it.type == "STORY_LIKE"
                            }
                            NotificationFilter.POST_LIKES -> rawNotifications.filter {
                                it.type == "POST_LIKE"
                            }
                            NotificationFilter.ESCALATIONS -> emptyList()
                        }
                    }

                    if (visibleRequests.isEmpty() && visibleEscalations.isEmpty() && filteredNotifs.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(68.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Default.NotificationsNone,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "Abhi koi alert nahi hai ✨",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Follow / Chat Requests, Story Likes aur Dil Ki Baat Post Likes yahan live dikhenge.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (visibleRequests.isNotEmpty()) {
                                item(key = "header_pending_requests") {
                                    Text(
                                        text = "Follow / Chat Requests (${visibleRequests.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(top = 2.dp, bottom = 2.dp)
                                    )
                                }
                                items(visibleRequests, key = { "req_${it.id}" }) { req ->
                                    val senderProfile = resolvedProfiles[req.requesterId]
                                    val displayName = senderProfile?.publicDisplayName()
                                        ?.takeIf { it.isNotBlank() } ?: req.requesterName.ifBlank { "Dost" }
                                    val displayHandle = senderProfile?.uniqueId?.ifBlank { req.requesterUniqueId }
                                        ?: req.requesterUniqueId
                                    Surface(
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("notif_request_card_${req.id}")
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                AvatarBadge(
                                                    avatarIndex = senderProfile?.avatarIndex ?: req.requesterAvatarIndex,
                                                    avatarBase64 = senderProfile?.avatarBase64,
                                                    size = 46.dp,
                                                    showOnlineDot = senderProfile?.showOnlineStatus == true,
                                                    isOnline = senderProfile?.effectiveIsOnline() == true,
                                                    isVip = senderProfile?.hasActiveVipFrame() == true
                                                )
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = displayName,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = "${displayHandle.ifBlank { "@saathi" }} • Aapke saath judna chahte hain",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.height(10.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Button(
                                                    onClick = { onAcceptRequest(req) },
                                                    shape = RoundedCornerShape(12.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = Color(0xFF0E7C61),
                                                        contentColor = Color.White
                                                    ),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("notif_accept_req_${req.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Check,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("✓ Accept", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                }
                                                OutlinedButton(
                                                    onClick = { onRejectRequest(req) },
                                                    shape = RoundedCornerShape(12.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                        .testTag("notif_reject_req_${req.id}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Close,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("✕ Reject", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (visibleEscalations.isNotEmpty()) {
                                item(key = "header_owner_escalations") {
                                    Text(
                                        text = "Owner Escalations (${visibleEscalations.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                                    )
                                }
                                items(visibleEscalations, key = { "esc_${it.id}" }) { esc ->
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = if (!esc.isRead) {
                                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                        },
                                        border = if (!esc.isRead) {
                                            BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f))
                                        } else null,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .clickable {
                                                if (!esc.isRead && esc.id.isNotBlank()) {
                                                    onMarkEscalationRead(esc.id)
                                                }
                                            }
                                            .testTag("owner_escalation_item_${esc.id}")
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            val escProfile = resolvedProfiles[esc.userId]
                                            Box(modifier = Modifier.size(46.dp)) {
                                                AvatarBadge(
                                                    avatarIndex = escProfile?.avatarIndex ?: 0L,
                                                    avatarBase64 = escProfile?.avatarBase64,
                                                    size = 42.dp,
                                                    modifier = Modifier.align(Alignment.Center)
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomEnd)
                                                        .size(18.dp)
                                                        .clip(CircleShape)
                                                        .background(MaterialTheme.colorScheme.tertiary)
                                                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Notifications,
                                                        contentDescription = "Host Escalation",
                                                        tint = MaterialTheme.colorScheme.onTertiary,
                                                        modifier = Modifier.size(10.dp)
                                                    )
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = esc.title.ifBlank { "🔔 Priority Escalation" },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = if (!esc.isRead) FontWeight.Bold else FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = esc.message,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            items(filteredNotifs, key = { it.id }) { item ->
                                val meta = remember(item.type) { visualMetaForType(item.type) }
                                val isUnread = !item.isRead
                                val senderProfile = resolvedProfiles[item.senderUid]
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = if (isUnread) {
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                                    },
                                    border = if (isUnread) {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                                    } else null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            if (isUnread) {
                                                onMarkRead(item.id)
                                            }
                                        }
                                        .testTag("notification_item_${item.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Box(modifier = Modifier.size(48.dp)) {
                                            AvatarBadge(
                                                avatarIndex = senderProfile?.avatarIndex ?: 0L,
                                                avatarBase64 = senderProfile?.avatarBase64,
                                                size = 44.dp,
                                                isVip = senderProfile?.hasActiveVipFrame() == true,
                                                modifier = Modifier.align(Alignment.Center)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.BottomEnd)
                                                    .size(20.dp)
                                                    .clip(CircleShape)
                                                    .background(meta.badgeColor)
                                                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = meta.icon,
                                                    contentDescription = meta.categoryLabel,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = item.title.ifBlank { meta.categoryLabel },
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = if (isUnread) FontWeight.Bold else FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f, fill = false)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = formatNotificationTime(item),
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(3.dp))
                                            Text(
                                                text = item.body.ifBlank {
                                                    senderProfile?.publicDisplayName() ?: item.senderName
                                                },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        if (isUnread) {
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Box(
                                                modifier = Modifier
                                                    .size(9.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary)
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
    }
}

