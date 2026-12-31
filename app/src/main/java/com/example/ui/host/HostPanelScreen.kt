package com.example.ui.host

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.HostChatThread
import com.example.data.OwnerEscalationNotification
import com.example.data.RewardClaim
import com.example.data.UiState
import com.example.data.UserPublicProfile
import com.example.data.formatChatClockTime
import com.example.ui.MeraSukoonViewModel
import com.example.ui.chat.VoiceMessageBubble
import com.example.ui.chat.rememberVoicePlaybackController
import com.example.ui.components.AvatarBadge
import kotlinx.coroutines.delay

private enum class OwnerDashboardSection(val label: String) {
    ALL("All"),
    INBOX("🔔 Inbox"),
    PAYOUTS("💸 Payouts"),
    USERS_NOTICE("🛡️ Users & Notice")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostPanelScreen(
    viewModel: MeraSukoonViewModel,
    onBack: () -> Unit,
    onSwitchToUserView: () -> Unit = onBack,
    showBackButton: Boolean = true
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    if (!viewModel.isOwner) {
        LaunchedEffect(viewModel.isOwner) {
            delay(400)
            if (!viewModel.isOwner) {
                onBack()
            }
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    var selectedUserId by remember { mutableStateOf<String?>(null) }
    var selectedSection by remember { mutableStateOf(OwnerDashboardSection.ALL) }
    var userSearchQuery by remember { mutableStateOf("") }

    val statusBanner by viewModel.statusBannerMessage.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBannerMessage()
        }
    }

    BackHandler(enabled = selectedUserId != null || showBackButton) {
        if (selectedUserId != null) {
            selectedUserId = null
            viewModel.setSelectedHostUser(null)
        } else if (showBackButton) {
            onBack()
        }
    }

    if (selectedUserId != null) {
        HostChatDetailScreen(
            viewModel = viewModel,
            targetUserId = selectedUserId!!,
            onBack = {
                selectedUserId = null
                viewModel.setSelectedHostUser(null)
            }
        )
        return
    }

    val allThreadsState by viewModel.allHostThreads.collectAsState()
    val escalations by viewModel.ownerEscalations.collectAsState()
    val allUsers by viewModel.allUsersForOwner.collectAsState()
    val allClaims by viewModel.allRewardClaimsForOwner.collectAsState()
    val globalNotice by viewModel.globalNotice.collectAsState()

    var noticeInput by remember { mutableStateOf("") }
    LaunchedEffect(globalNotice?.message) {
        val currentMsg = globalNotice?.message.orEmpty()
        if (noticeInput.isBlank() && currentMsg.isNotBlank()) {
            noticeInput = currentMsg
        }
    }

    val nonOwnerUsers = remember(allUsers, viewModel.currentUserId) {
        allUsers.filter {
            it.userId != viewModel.currentUserId && !it.isOwnerAccount()
        }
    }
    val filteredUsers = remember(nonOwnerUsers, userSearchQuery) {
        val q = userSearchQuery.trim().lowercase()
        if (q.isEmpty()) nonOwnerUsers
        else nonOwnerUsers.filter {
            it.nickname.lowercase().contains(q) ||
                it.uniqueId.lowercase().contains(q) ||
                it.email.lowercase().contains(q)
        }
    }
    val threads = (allThreadsState as? UiState.Success)?.data.orEmpty()
    val onlineListenersCount = nonOwnerUsers.count { it.listenerMode && it.isCurrentlyOnline && !it.blockedByOwner }
    val unreadAlertsCount = escalations.count { !it.isRead } +
        threads.count { it.unreadForOwner > 0L || it.lastMessageBy == "USER" }
    val pendingPayoutsCount = allClaims.count { it.status.equals("pending", ignoreCase = true) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Owner Master Control 👑",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Live Escalations • Payouts • Moderation",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("host_inbox_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = onSwitchToUserView,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .heightIn(min = 48.dp)
                            .testTag("owner_switch_to_user_view_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Visibility,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "👁️ Switch to User View",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // Section Filter Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OwnerDashboardSection.entries.forEach { section ->
                    val label = when (section) {
                        OwnerDashboardSection.INBOX ->
                            if (unreadAlertsCount > 0) "${section.label} ($unreadAlertsCount)" else section.label
                        OwnerDashboardSection.PAYOUTS ->
                            if (pendingPayoutsCount > 0) "${section.label} ($pendingPayoutsCount)" else section.label
                        else -> section.label
                    }
                    FilterChip(
                        selected = selectedSection == section,
                        onClick = { selectedSection = section },
                        label = { Text(label, maxLines = 1, softWrap = false) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("owner_section_${section.name}")
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Live Counters Row
                item(key = "owner_live_counters") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OwnerStatPill(
                            title = "Users",
                            value = "${nonOwnerUsers.size}",
                            accent = Color(0xFF0E7C61),
                            modifier = Modifier.weight(1f)
                        )
                        OwnerStatPill(
                            title = "Listeners",
                            value = "$onlineListenersCount",
                            accent = Color(0xFF1565C0),
                            modifier = Modifier.weight(1f)
                        )
                        OwnerStatPill(
                            title = "Alerts",
                            value = "$unreadAlertsCount",
                            accent = Color(0xFFE65100),
                            modifier = Modifier.weight(1f)
                        )
                        OwnerStatPill(
                            title = "Payouts",
                            value = "$pendingPayoutsCount",
                            accent = Color(0xFF8E24AA),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // 2. Live Host & Listener Escalation Inbox
                if (selectedSection == OwnerDashboardSection.ALL || selectedSection == OwnerDashboardSection.INBOX) {
                    item(key = "hdr_escalations") {
                        OwnerSectionHeader(
                            title = "🔔 Direct Listener Escalations (${escalations.size})",
                            subtitle = "Offline ya 20s unresponsive listeners yahan auto-route hote hain"
                        )
                    }

                    if (escalations.isEmpty()) {
                        item(key = "empty_escalations") {
                            OwnerEmptyCard("Abhi koi naya listener escalation request nahi hai.")
                        }
                    } else {
                        items(escalations, key = { "esc_${it.id}" }, contentType = { "owner_escalation" }) { esc ->
                            OwnerEscalationCard(
                                escalation = esc,
                                onMarkRead = { viewModel.markOwnerEscalationRead(esc.id) },
                                onOpenUserThread = {
                                    viewModel.markOwnerEscalationRead(esc.id)
                                    if (esc.userId.isNotBlank()) {
                                        viewModel.setSelectedHostUser(esc.userId)
                                        selectedUserId = esc.userId
                                    }
                                }
                            )
                        }
                    }

                    item(key = "hdr_host_threads") {
                        OwnerSectionHeader(
                            title = "💬 Official Host Inbox (${threads.size})",
                            subtitle = "AI Auto-Reply toggle karein ya khud live reply bhejein"
                        )
                    }

                    if (allThreadsState is UiState.Loading) {
                        item(key = "loading_threads") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator()
                            }
                        }
                    } else if (threads.isEmpty()) {
                        item(key = "empty_threads") {
                            OwnerEmptyCard("Abhi tak kisi user ne Dil Se Sukoon ko message nahi kiya hai.")
                        }
                    } else {
                        items(threads, key = { "thread_${it.userId}" }, contentType = { "owner_thread" }) { thread ->
                            OwnerHostThreadCard(
                                thread = thread,
                                onOpen = {
                                    viewModel.setSelectedHostUser(thread.userId)
                                    selectedUserId = thread.userId
                                },
                                onToggleAi = { enabled ->
                                    viewModel.toggleUserHostMode(
                                        thread.userId,
                                        if (enabled) "AI" else "HUMAN"
                                    )
                                }
                            )
                        }
                    }
                }

                // 3. UPI Payout Requests
                if (selectedSection == OwnerDashboardSection.ALL || selectedSection == OwnerDashboardSection.PAYOUTS) {
                    item(key = "hdr_payouts") {
                        OwnerSectionHeader(
                            title = "💸 UPI Withdrawal & Payout Requests (${allClaims.size})",
                            subtitle = "UPI copy karke payment karein aur Paid/Reject mark karein"
                        )
                    }

                    if (allClaims.isEmpty()) {
                        item(key = "empty_payouts") {
                            OwnerEmptyCard("Abhi koi UPI payout request pending ya recorded nahi hai.")
                        }
                    } else {
                        items(allClaims, key = { "claim_${it.id}" }, contentType = { "owner_claim" }) { claim ->
                            OwnerRewardClaimCard(
                                claim = claim,
                                onCopyUpi = {
                                    if (claim.upiId.isNotBlank()) {
                                        clipboardManager.setText(AnnotatedString(claim.upiId))
                                        Toast.makeText(context, "UPI Copied: ${claim.upiId}", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onMarkPaid = { viewModel.updateRewardClaimStatus(claim.id, "paid") },
                                onReject = { viewModel.updateRewardClaimStatus(claim.id, "rejected") }
                            )
                        }
                    }
                }

                // 4. Users Moderation & Global Notice
                if (selectedSection == OwnerDashboardSection.ALL || selectedSection == OwnerDashboardSection.USERS_NOTICE) {
                    item(key = "global_notice_editor") {
                        Card(
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "📢 Global Live Notice Banner",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    val isLive = globalNotice?.isActive == true && !globalNotice?.message.isNullOrBlank()
                                    Surface(
                                        color = if (isLive) Color(0xFF0E7C61) else MaterialTheme.colorScheme.outlineVariant,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = if (isLive) "LIVE" else "OFF",
                                            color = if (isLive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = noticeInput,
                                    onValueChange = { noticeInput = it },
                                    placeholder = { Text("Sabhi users ke Home screen par dikhane ke liye message likhein...") },
                                    maxLines = 3,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("owner_global_notice_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            if (noticeInput.isNotBlank()) {
                                                viewModel.publishGlobalNotice(noticeInput)
                                            } else {
                                                Toast.makeText(context, "Notice message likhein", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("owner_publish_notice_btn")
                                    ) {
                                        Text("📢 Publish Live Notice", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            noticeInput = ""
                                            viewModel.clearGlobalNotice()
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("owner_clear_notice_btn")
                                    ) {
                                        Text("Clear", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    item(key = "hdr_users_moderation") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OwnerSectionHeader(
                                title = "🛡️ Users Moderation (${filteredUsers.size})",
                                subtitle = "Kisi bhi user ko Block ya Unblock karein"
                            )
                            OutlinedTextField(
                                value = userSearchQuery,
                                onValueChange = { userSearchQuery = it },
                                placeholder = { Text("Search user name, @id, email...") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("owner_user_search_input")
                            )
                        }
                    }

                    if (filteredUsers.isEmpty()) {
                        item(key = "empty_users") {
                            OwnerEmptyCard("Koi matching user nahi mila.")
                        }
                    } else {
                        items(filteredUsers, key = { "usr_${it.userId}" }, contentType = { "owner_user" }) { userItem ->
                            OwnerUserModerationCard(
                                user = userItem,
                                onToggleBlock = {
                                    viewModel.setUserBlockedByOwner(userItem.userId, !userItem.blockedByOwner)
                                }
                            )
                        }
                    }
                }

                item(key = "owner_bottom_spacer") {
                    Spacer(modifier = Modifier.height(20.dp))
                }
            }
        }
    }
}

@Composable
private fun OwnerStatPill(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OwnerSectionHeader(title: String, subtitle: String) {
    Column(modifier = Modifier.padding(top = 4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun OwnerEmptyCard(message: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(14.dp)
        )
    }
}

@Composable
private fun OwnerEscalationCard(
    escalation: OwnerEscalationNotification,
    onMarkRead: () -> Unit,
    onOpenUserThread: () -> Unit
) {
    val isUnread = !escalation.isRead
    Card(
        shape = RoundedCornerShape(16.dp),
        border = if (isUnread) BorderStroke(1.2.dp, Color(0xFFE65100).copy(alpha = 0.6f)) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (isUnread) Color(0xFFFFF3E0).copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_escalation_${escalation.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Icon(
                        imageVector = Icons.Default.NotificationsActive,
                        contentDescription = null,
                        tint = Color(0xFFE65100),
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = escalation.title.ifBlank { "🔔 Direct Listener Request" },
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = formatChatClockTime(escalation.timestamp).ifBlank { "Now" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Text(
                text = escalation.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (escalation.listenerName.isNotBlank() || escalation.mood.isNotBlank()) {
                Text(
                    text = "Listener: ${escalation.listenerName.ifBlank { "Saathi" }} • Mood: ${escalation.mood.ifBlank { "Sukoon" }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (escalation.userId.isNotBlank()) {
                    Button(
                        onClick = onOpenUserThread,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("owner_esc_open_${escalation.id}")
                    ) {
                        Text("Open Host Reply", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
                if (isUnread) {
                    OutlinedButton(
                        onClick = onMarkRead,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("owner_esc_read_${escalation.id}")
                    ) {
                        Text("Mark Read", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerHostThreadCard(
    thread: HostChatThread,
    onOpen: () -> Unit,
    onToggleAi: (Boolean) -> Unit
) {
    val isAiAutoReplyOn = thread.mode != "HUMAN"
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("host_thread_${thread.userId}")
            .clickable(onClick = onOpen),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarBadge(avatarIndex = thread.userAvatarIndex, size = 46.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${thread.userName} (${thread.userUniqueId})",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (thread.escalatedFromListener) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = Color(0xFFE65100),
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = "ESCALATED",
                                    color = Color.White,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = thread.lastMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isAiAutoReplyOn) "AI Auto-Reply: ON" else "AI Auto-Reply: OFF (Owner Live)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isAiAutoReplyOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = if (isAiAutoReplyOn) "Gemini AI auto-reply de raha hai" else "AI ruka hua hai • Aap live reply karein",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Switch(
                    checked = isAiAutoReplyOn,
                    onCheckedChange = onToggleAi,
                    modifier = Modifier.testTag("dashboard_ai_switch_${thread.userId}")
                )
            }
        }
    }
}

@Composable
private fun OwnerRewardClaimCard(
    claim: RewardClaim,
    onCopyUpi: () -> Unit,
    onMarkPaid: () -> Unit,
    onReject: () -> Unit
) {
    val isPending = claim.status.equals("pending", ignoreCase = true)
    val statusColor = when (claim.status.lowercase()) {
        "paid" -> Color(0xFF0E7C61)
        "rejected" -> MaterialTheme.colorScheme.error
        else -> Color(0xFFE65100)
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_claim_card_${claim.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${claim.userName.ifBlank { "Saathi" }} (${claim.username})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "₹${claim.amount} • ${claim.sessionsCount} sessions • ${claim.likesCount} likes • ${String.format(java.util.Locale.US, "%.1f", claim.listenerRating)}★",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = claim.status.uppercase(),
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "UPI: ${claim.upiId.ifBlank { "Not provided" }}",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (claim.upiId.isNotBlank()) {
                    TextButton(
                        onClick = onCopyUpi,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("owner_copy_upi_${claim.id}")
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copy UPI", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            if (isPending) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onMarkPaid,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0E7C61),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("owner_mark_paid_${claim.id}")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("✓ Mark Paid", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onReject,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("owner_reject_claim_${claim.id}")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("✕ Reject", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerUserModerationCard(
    user: UserPublicProfile,
    onToggleBlock: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_user_card_${user.userId}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarBadge(
                avatarIndex = user.avatarIndex,
                avatarBase64 = user.avatarBase64,
                size = 42.dp,
                showOnlineDot = user.showOnlineStatus,
                isOnline = user.effectiveIsOnline(),
                isVip = user.hasActiveVipFrame()
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "${user.nickname.ifBlank { "Dost" }} (${user.uniqueId})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = buildString {
                        if (user.email.isNotBlank()) append(user.email)
                        if (user.listenerMode) {
                            if (isNotEmpty()) append(" • ")
                            append("🎧 Listener")
                        }
                        if (user.blockedByOwner) {
                            if (isNotEmpty()) append(" • ")
                            append("🚫 BLOCKED")
                        }
                    }.ifBlank { "Active Member" },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (user.blockedByOwner) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (user.blockedByOwner) {
                OutlinedButton(
                    onClick = onToggleBlock,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("owner_unblock_${user.userId}")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Unblock", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            } else {
                FilledTonalButton(
                    onClick = onToggleBlock,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("owner_block_${user.userId}")
                ) {
                    Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Block", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HostChatDetailScreen(
    viewModel: MeraSukoonViewModel,
    targetUserId: String,
    onBack: () -> Unit
) {
    val threadState by viewModel.selectedHostThread.collectAsState()
    val messagesState by viewModel.selectedHostMessages.collectAsState()

    val thread = (threadState as? UiState.Success)?.data
    val currentMode = thread?.mode ?: "AI"
    val isAiAutoReplyOn = currentMode != "HUMAN"

    var replyText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val playbackController = rememberVoicePlaybackController(onError = {})

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        ),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = thread?.userName ?: targetUserId,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp
                        )
                        Text(
                            text = if (isAiAutoReplyOn) {
                                "AI Auto-Reply: ON (AI Sambhale)"
                            } else {
                                "AI Auto-Reply: OFF (Main Live Reply Dunga)"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "AI Auto-Reply",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            )
                            Text(
                                text = if (isAiAutoReplyOn) "ON" else "OFF",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(
                            checked = isAiAutoReplyOn,
                            onCheckedChange = { enabled ->
                                viewModel.toggleUserHostMode(targetUserId, if (enabled) "AI" else "HUMAN")
                            },
                            modifier = Modifier.testTag("host_mode_switch")
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            ) {
                Row(
                    modifier = Modifier
                        .padding(10.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = replyText,
                        onValueChange = { replyText = it },
                        placeholder = {
                            Text("Owner Live Reply likhein (send karte hi live jud jayenge)...")
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("host_reply_input"),
                        shape = RoundedCornerShape(24.dp),
                        maxLines = 3
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            if (replyText.isNotBlank()) {
                                viewModel.sendOwnerHostReply(targetUserId, replyText) {
                                    replyText = ""
                                }
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("host_reply_send_button")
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
    ) { padding ->
        val messages = (messagesState as? UiState.Success)?.data.orEmpty()
        val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
        LaunchedEffect(messages.size, imeBottom) {
            if (messages.isNotEmpty()) {
                listState.animateScrollToItem(messages.size - 1)
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 10.dp)
        ) {
            items(messages, key = { it.id }, contentType = { it.senderRole.ifBlank { "host_msg" } }) { msg ->
                val isFromHostSide = msg.senderRole == "OWNER" || msg.senderRole == "AI"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (isFromHostSide) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = when (msg.senderRole) {
                            "OWNER" -> MaterialTheme.colorScheme.secondaryContainer
                            "AI" -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.surface
                        },
                        tonalElevation = 1.dp,
                        modifier = Modifier.widthIn(max = 290.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text(
                                text = when (msg.senderRole) {
                                    "OWNER" -> "You (Owner)"
                                    "AI" -> "Auto-AI"
                                    else -> msg.senderName
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            if (!msg.audioBase64.isNullOrBlank()) {
                                VoiceMessageBubble(
                                    messageId = msg.id,
                                    audioBase64 = msg.audioBase64,
                                    durationSec = msg.durationSec,
                                    isMe = isFromHostSide,
                                    playbackController = playbackController,
                                    modifier = Modifier.widthIn(min = 200.dp, max = 250.dp)
                                )
                            } else {
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

