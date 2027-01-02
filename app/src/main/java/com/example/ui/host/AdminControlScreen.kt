package com.example.ui.host

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DilKiBaatPost
import com.example.data.HostChatThread
import com.example.data.OWNER_EMAIL
import com.example.data.OWNER_PUBLIC_DISPLAY_NAME
import com.example.data.LiveSettings
import com.example.data.OwnerEscalationNotification
import com.example.data.ReelItem
import com.example.data.ReelReport
import com.example.data.RewardClaim
import com.example.data.UiState
import com.example.data.UserPublicProfile
import com.example.data.formatChatClockTime
import com.example.ui.MeraSukoonViewModel
import com.example.ui.components.AvatarBadge
import com.example.ui.components.FoundingVipBadge
import com.example.ui.components.SundayVipWinnerBadge
import com.example.ui.reels.AdminReelReviewCard
import com.example.ui.reels.ReelsFeedView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class AdminTab(val label: String) {
    PAYOUTS("💰 Payouts"),
    INBOX("💬 Inbox"),
    SUPPORT("🆘 Help"),
    REELS("🎬 Reels"),
    CLOUD("☁️ Cloud"),
    MODERATION("👥 Users")
}

private fun OwnerEscalationNotification.isHelpCenterTicket(): Boolean =
    title.startsWith("🆘") ||
        chatId == "help_center" ||
        listenerName.equals("Help Center", ignoreCase = true)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminControlScreen(
    viewModel: MeraSukoonViewModel,
    onLogout: () -> Unit
) {
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current

    var selectedTab by remember { mutableStateOf(AdminTab.PAYOUTS) }
    var selectedUserId by remember { mutableStateOf<String?>(null) }
    var userSearchQuery by remember { mutableStateOf("") }
    var postToDelete by remember { mutableStateOf<DilKiBaatPost?>(null) }

    val statusBanner by viewModel.statusBannerMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBannerMessage()
        }
    }

    BackHandler(enabled = selectedUserId != null) {
        selectedUserId = null
        viewModel.setSelectedHostUser(null)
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

    val allUsers by viewModel.allUsersForOwner.collectAsStateWithLifecycle()
    val allClaims by viewModel.allRewardClaimsForOwner.collectAsStateWithLifecycle()
    val escalations by viewModel.ownerEscalations.collectAsStateWithLifecycle()
    val allThreadsState by viewModel.allHostThreads.collectAsStateWithLifecycle()
    val confessionsState by viewModel.confessions.collectAsStateWithLifecycle()
    val allReelsForAdmin by viewModel.allReelsForAdmin.collectAsStateWithLifecycle()
    val allReelReportsForAdmin by viewModel.allReelReportsForAdmin.collectAsStateWithLifecycle()
    val likedReelIds by viewModel.myLikedReelIds.collectAsStateWithLifecycle()
    var previewReel by remember { mutableStateOf<ReelItem?>(null) }
    var reelToDelete by remember { mutableStateOf<ReelItem?>(null) }
    val globalNotice by viewModel.globalNotice.collectAsStateWithLifecycle()
    val liveSettings by viewModel.liveSettings.collectAsStateWithLifecycle()
    val officialHostPhotoBase64 by viewModel.officialHostPhotoBase64.collectAsStateWithLifecycle()
    val myPublicProfileState by viewModel.myPublicProfile.collectAsStateWithLifecycle()
    val currentHostDp = officialHostPhotoBase64
        ?: (myPublicProfileState as? UiState.Success)?.data?.avatarBase64

    val coroutineScope = rememberCoroutineScope()
    var isUploadingHostDp by remember { mutableStateOf(false) }
    val hostDpPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                isUploadingHostDp = true
                val encoded = compressHostAvatarToBase64(context, uri)
                if (encoded == null) {
                    isUploadingHostDp = false
                    Toast.makeText(context, "Image load nahi ho saki.", Toast.LENGTH_SHORT).show()
                } else {
                    viewModel.updateOfficialHostPhoto(encoded) {
                        isUploadingHostDp = false
                    }
                }
            }
        }
    }

    var noticeInput by remember { mutableStateOf("") }
    LaunchedEffect(globalNotice?.message) {
        val currentMsg = globalNotice?.message.orEmpty()
        if (noticeInput.isBlank() && currentMsg.isNotBlank()) {
            noticeInput = currentMsg
        }
    }

    val nonOwnerUsers by produceState<List<UserPublicProfile>>(
        initialValue = emptyList(),
        allUsers,
        viewModel.currentUserId
    ) {
        value = withContext(Dispatchers.Default) {
            allUsers.filter {
                it.userId != viewModel.currentUserId && !it.isOwnerAccount()
            }
        }
    }
    val filteredUsers by produceState<List<UserPublicProfile>>(
        initialValue = emptyList(),
        nonOwnerUsers,
        userSearchQuery
    ) {
        value = withContext(Dispatchers.Default) {
            val q = userSearchQuery.trim().lowercase(Locale.US)
            if (q.isEmpty()) nonOwnerUsers
            else nonOwnerUsers.filter {
                it.nickname.lowercase(Locale.US).contains(q) ||
                    it.uniqueId.lowercase(Locale.US).contains(q) ||
                    it.usernameLower.lowercase(Locale.US).contains(q) ||
                    it.email.lowercase(Locale.US).contains(q)
            }
        }
    }

    val confessionPosts = (confessionsState as? UiState.Success)?.data.orEmpty()
    val threads = (allThreadsState as? UiState.Success)?.data.orEmpty()
    val activeListenersCount = remember(nonOwnerUsers) {
        nonOwnerUsers.count { it.listenerMode && !it.blockedByOwner }
    }
    val onlineListenersCount = remember(nonOwnerUsers) {
        nonOwnerUsers.count { it.listenerMode && it.isCurrentlyOnline && !it.blockedByOwner }
    }
    val pendingPayoutsCount = remember(allClaims) {
        allClaims.count { it.status.equals("pending", ignoreCase = true) }
    }
    val helpTickets by produceState<List<OwnerEscalationNotification>>(
        initialValue = emptyList(),
        escalations
    ) {
        value = withContext(Dispatchers.Default) {
            escalations.filter { it.isHelpCenterTicket() }.sortedByDescending { it.timestamp }
        }
    }
    val listenerEscalations by produceState<List<OwnerEscalationNotification>>(
        initialValue = emptyList(),
        escalations
    ) {
        value = withContext(Dispatchers.Default) {
            escalations.filterNot { it.isHelpCenterTicket() }.sortedByDescending { it.timestamp }
        }
    }
    val unreadHelpTicketsCount = remember(helpTickets) {
        helpTickets.count { !it.isRead }
    }
    val unreadInboxCount = remember(listenerEscalations, threads) {
        listenerEscalations.count { !it.isRead } + threads.count { it.unreadForOwner > 0L || it.lastMessageBy == "USER" }
    }
    val reelsNeedingReviewCount = remember(allReelsForAdmin) {
        allReelsForAdmin.count { it.isHiddenForReview() || it.reportsCount > 0L || it.isAiGenerated }
    }
    val reportsByReelId by produceState<Map<String, List<ReelReport>>>(
        initialValue = emptyMap(),
        allReelReportsForAdmin
    ) {
        value = withContext(Dispatchers.Default) {
            allReelReportsForAdmin.groupBy { it.reelId }
        }
    }

    previewReel?.let { targetReel ->
        Dialog(
            onDismissRequest = { previewReel = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
        ) {
            ReelsFeedView(
                reels = allReelsForAdmin.ifEmpty { listOf(targetReel) },
                likedReelIds = likedReelIds,
                isOwner = true,
                isGuestMode = false,
                initialReelId = targetReel.id,
                showBackButton = true,
                onBack = { previewReel = null },
                onOpenUpload = {},
                onOpenCreatorProfile = {},
                onOpenAdminReview = { previewReel = null },
                onToggleLike = { viewModel.toggleReelLike(it) },
                observeComments = { viewModel.observeReelComments(it) },
                onPostComment = { rId, txt, hideId, done -> viewModel.postReelComment(rId, txt, hideId, done) },
                onSubmitReport = { rId, reason, note -> viewModel.reportReel(rId, reason, note) },
                modifier = Modifier.fillMaxSize().safeDrawingPadding()
            )
        }
    }

    reelToDelete?.let { targetReel ->
        AlertDialog(
            onDismissRequest = { reelToDelete = null },
            title = { Text("Delete Reel Permanently?", fontWeight = FontWeight.Bold) },
            text = {
                Text("Creator: ${if (targetReel.hideId) "Ajnabi Sathi" else targetReel.creatorName.ifBlank { "User" }}\nYeh reel aur iski reports permanently delete ho jayengi.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.adminDeleteReel(targetReel.id)
                        reelToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("admin_confirm_delete_reel_btn")
                ) {
                    Text("🗑️ Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { reelToDelete = null }) {
                    Text(com.example.data.LocalAppStrings.current.cancelLabel)
                }
            }
        )
    }

    postToDelete?.let { post ->
        AlertDialog(
            onDismissRequest = { postToDelete = null },
            title = { Text("Delete Dil Ki Baat Post?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "\"${post.text.take(120)}${if (post.text.length > 120) "..." else ""}\"\n\nYeh post sabhi users ke wall se permanently delete ho jayegi."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteConfession(post.id)
                        postToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("admin_confirm_delete_post_btn")
                ) {
                    Text("🗑️ Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { postToDelete = null }) {
                    Text(com.example.data.LocalAppStrings.current.cancelLabel)
                }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Admin Control Panel 👑",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "$OWNER_EMAIL • Admin Only",
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                },
                actions = {
                    FilledTonalButton(
                        onClick = onLogout,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer
                        ),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .heightIn(min = 48.dp)
                            .testTag("admin_logout_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Logout",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "🚪 Logout",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary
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
            // Official Host Profile DP Card + Live Overview Counters (2x2 Grid)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_change_host_dp_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            AvatarBadge(
                                avatarIndex = 2L,
                                avatarBase64 = currentHostDp,
                                size = 46.dp,
                                showOnlineDot = true,
                                isOnline = true,
                                isVip = true
                            )
                            Column {
                                Text(
                                    text = OWNER_PUBLIC_DISPLAY_NAME,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isUploadingHostDp) "Compressing & saving DP..." else "Visible in Dil Se Sukoon & chats",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                if (!isUploadingHostDp) {
                                    hostDpPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                            },
                            enabled = !isUploadingHostDp,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_change_host_dp_button")
                        ) {
                            if (isUploadingHostDp) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Image,
                                    contentDescription = "Change Official Host DP",
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "🖼️ Change DP",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminOverviewCard(
                        title = "👥 Total Users",
                        value = "${nonOwnerUsers.size}",
                        subLabel = "${nonOwnerUsers.count { it.isCurrentlyOnline }} online",
                        accent = Color(0xFF0E7C61),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = AdminTab.MODERATION }
                            .testTag("admin_counter_users")
                    )
                    AdminOverviewCard(
                        title = "🎧 Active Listeners",
                        value = "$activeListenersCount",
                        subLabel = "$onlineListenersCount live now",
                        accent = Color(0xFF1565C0),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = AdminTab.MODERATION }
                            .testTag("admin_counter_listeners")
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminOverviewCard(
                        title = "📖 Dil Ki Baat Posts",
                        value = "${confessionPosts.size}",
                        subLabel = "Wall moderation",
                        accent = Color(0xFFAD1457),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = AdminTab.MODERATION }
                            .testTag("admin_counter_posts")
                    )
                    AdminOverviewCard(
                        title = "💰 Pending UPI Payouts",
                        value = "$pendingPayoutsCount",
                        subLabel = "${allClaims.size} total claims",
                        accent = Color(0xFF8E24AA),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { selectedTab = AdminTab.PAYOUTS }
                            .testTag("admin_counter_payouts")
                    )
                }

                AdminOverviewCard(
                    title = "☁️ Live Cloud Control (No-APK Settings)",
                    value = "₹${liveSettings.postRewardAmount} / ${liveSettings.postLikeTarget}🪙",
                    subLabel = if (liveSettings.bannerEnabled) "📢 Banner Live: \"${liveSettings.bannerText.take(24)}...\"" else "Instant cloud sync active • Tap to configure",
                    accent = Color(0xFF00897B),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedTab = AdminTab.CLOUD }
                        .testTag("admin_counter_cloud_control")
                )

                val foundingVips = remember(nonOwnerUsers) {
                    nonOwnerUsers.filter { it.isFoundingVip }
                }
                val currentSundayWinner = remember(foundingVips) {
                    foundingVips.firstOrNull { it.isSundayVipWinner }
                }
                var isPickingSundayWinner by remember { mutableStateOf(false) }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFFFFF8E1),
                    border = BorderStroke(1.5.dp, Color(0xFFD4AF37)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_sunday_vip_winner_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "👑 Founding 50 VIP (${foundingVips.size} / 50)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF5D4000)
                            )
                            Text(
                                text = if (currentSundayWinner != null) {
                                    "🏆 Winner: ${currentSundayWinner.publicDisplayName()} (VIP #${currentSundayWinner.vipNumber.coerceAtLeast(1L)})"
                                } else {
                                    "Har Sunday 1 active VIP ko badge + alert dein"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF7B5600),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(
                            onClick = {
                                isPickingSundayWinner = true
                                viewModel.pickSundayVipWinner(allUsers) {
                                    isPickingSundayWinner = false
                                }
                            },
                            enabled = !isPickingSundayWinner && foundingVips.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFD4AF37),
                                contentColor = Color(0xFF2B1A00)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_pick_sunday_vip_winner_btn")
                        ) {
                            Text(
                                text = if (isPickingSundayWinner) "Picking..." else "🏆 Pick Sunday VIP Winner",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 5 Management Tabs (Scrollable for compact screens)
            ScrollableTabRow(
                selectedTabIndex = selectedTab.ordinal,
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                edgePadding = 8.dp
            ) {
                AdminTab.entries.forEach { tab ->
                    val badgeCount = when (tab) {
                        AdminTab.PAYOUTS -> pendingPayoutsCount
                        AdminTab.INBOX -> unreadInboxCount
                        AdminTab.SUPPORT -> unreadHelpTicketsCount
                        AdminTab.REELS -> reelsNeedingReviewCount
                        AdminTab.CLOUD -> if (liveSettings.bannerEnabled) 1 else 0
                        AdminTab.MODERATION -> 0
                    }
                    Tab(
                        selected = selectedTab == tab,
                        onClick = { selectedTab = tab },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_tab_${tab.name.lowercase(Locale.US)}"),
                        text = {
                            val titleText = if (badgeCount > 0 && tab != AdminTab.CLOUD) "${tab.label} ($badgeCount)"
                                            else if (tab == AdminTab.CLOUD && liveSettings.bannerEnabled) "${tab.label} 🟢"
                                            else tab.label
                            Text(
                                text = titleText,
                                fontSize = 12.sp,
                                fontWeight = if (selectedTab == tab) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    AdminTab.PAYOUTS -> {
                        item(key = "hdr_payouts") {
                            AdminSectionHeader(
                                title = "💰 UPI Withdrawal & Payout Requests (${allClaims.size})",
                                subtitle = "UPI ID copy karke payment bhejein aur Paid / Reject mark karein"
                            )
                        }
                        if (allClaims.isEmpty()) {
                            item(key = "empty_payouts") {
                                AdminEmptyCard("Abhi koi UPI payout request pending ya recorded nahi hai.")
                            }
                        } else {
                            items(allClaims, key = { "claim_${it.id}" }, contentType = { "admin_claim" }) { claim ->
                                AdminRewardClaimCard(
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

                    AdminTab.INBOX -> {
                        item(key = "hdr_escalations") {
                            AdminSectionHeader(
                                title = "🔔 Listener Escalations (${listenerEscalations.size})",
                                subtitle = "Offline ya 20s unresponsive listeners ke chats yahan escalate hote hain"
                            )
                        }
                        if (listenerEscalations.isEmpty()) {
                            item(key = "empty_escalations") {
                                AdminEmptyCard("Abhi koi listener escalation alert nahi hai.")
                            }
                        } else {
                            items(listenerEscalations, key = { "esc_${it.id}" }, contentType = { "admin_escalation" }) { esc ->
                                AdminEscalationCard(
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
                            AdminSectionHeader(
                                title = "💬 Official Host 👑 Inbox (${threads.size})",
                                subtitle = "Human / Auto-AI toggle karein ya user ko live reply bhejein"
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
                                AdminEmptyCard("Abhi tak kisi user ne Official Host se message nahi kiya hai.")
                            }
                        } else {
                            items(threads, key = { "thread_${it.userId}" }, contentType = { "admin_thread" }) { thread ->
                                AdminHostThreadCard(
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

                    AdminTab.SUPPORT -> {
                        item(key = "hdr_help_bug_reports") {
                            AdminSectionHeader(
                                title = "🆘 Help & Bug Reports (${helpTickets.size})",
                                subtitle = "Users ke report & suggestions — 24–48 ghante ke andar reply karein"
                            )
                        }
                        if (helpTickets.isEmpty()) {
                            item(key = "empty_help_tickets") {
                                AdminEmptyCard("Abhi koi Help Center ticket ya bug report nahi aaya hai.")
                            }
                        } else {
                            items(helpTickets, key = { "help_${it.id}" }, contentType = { "admin_help_ticket" }) { ticket ->
                                AdminHelpTicketCard(
                                    ticket = ticket,
                                    onMarkRead = { viewModel.markOwnerEscalationRead(ticket.id) },
                                    onReplyInThread = {
                                        viewModel.markOwnerEscalationRead(ticket.id)
                                        if (ticket.userId.isNotBlank()) {
                                            viewModel.setSelectedHostUser(ticket.userId)
                                            selectedUserId = ticket.userId
                                        }
                                    }
                                )
                            }
                        }
                    }

                    AdminTab.REELS -> {
                        item(key = "hdr_reels_review") {
                            AdminSectionHeader(
                                title = "🎬 Reels Moderation & AI Review (${allReelsForAdmin.size})",
                                subtitle = "Reported, hidden-for-review, ya AI-generated reels ko 1-tap Restore ya Delete karein"
                            )
                        }
                        if (allReelsForAdmin.isEmpty()) {
                            item(key = "empty_reels_review") {
                                AdminEmptyCard("Abhi koi reel uploaded ya reported nahi hai.")
                            }
                        } else {
                            items(allReelsForAdmin, key = { "reel_${it.id}" }, contentType = { "admin_reel" }) { reel ->
                                AdminReelReviewCard(
                                    reel = reel,
                                    reportsForReel = reportsByReelId[reel.id].orEmpty(),
                                    onPreview = { previewReel = reel },
                                    onRestore = { viewModel.adminRestoreReel(reel.id) },
                                    onDelete = { reelToDelete = reel }
                                )
                            }
                        }
                    }

                    AdminTab.CLOUD -> {
                        item(key = "hdr_cloud_control") {
                            AdminSectionHeader(
                                title = "☁️ Live Cloud Control (Instant Updates)",
                                subtitle = "Target numbers, rewards, announcement banner aur feature switches instant live publish karein"
                            )
                        }
                        item(key = "card_live_cloud_control") {
                            AdminLiveCloudControlCard(
                                liveSettings = liveSettings,
                                onPublish = { updated ->
                                    viewModel.updateLiveSettings(updated)
                                }
                            )
                        }
                    }

                    AdminTab.MODERATION -> {
                        item(key = "cloud_control_moderation_shortcut") {
                            AdminLiveCloudControlCard(
                                liveSettings = liveSettings,
                                onPublish = { updated ->
                                    viewModel.updateLiveSettings(updated)
                                }
                            )
                        }

                        item(key = "hdr_users_moderation") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                AdminSectionHeader(
                                    title = "👥 Users Management (${filteredUsers.size})",
                                    subtitle = "@username ya Gmail se search karke Block/Unblock ya Listener Status toggle karein"
                                )
                                OutlinedTextField(
                                    value = userSearchQuery,
                                    onValueChange = { userSearchQuery = it },
                                    leadingIcon = {
                                        Icon(Icons.Default.Search, contentDescription = "Search Users")
                                    },
                                    trailingIcon = {
                                        if (userSearchQuery.isNotEmpty()) {
                                            IconButton(onClick = { userSearchQuery = "" }) {
                                                Icon(Icons.Default.Close, contentDescription = "Clear Search")
                                            }
                                        }
                                    },
                                    placeholder = { Text("Search @username, name, or Gmail...") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("admin_user_search_input")
                                )
                            }
                        }

                        if (filteredUsers.isEmpty()) {
                            item(key = "empty_users") {
                                AdminEmptyCard("Koi matching user nahi mila.")
                            }
                        } else {
                            items(filteredUsers, key = { "usr_${it.userId}" }, contentType = { "admin_user" }) { userItem ->
                                AdminUserModerationCard(
                                    user = userItem,
                                    onToggleBlock = {
                                        viewModel.setUserBlockedByOwner(userItem.userId, !userItem.blockedByOwner)
                                    },
                                    onToggleListener = { enabled ->
                                        viewModel.setUserListenerByOwner(userItem.userId, enabled)
                                    }
                                )
                            }
                        }

                        item(key = "hdr_posts_moderation") {
                            AdminSectionHeader(
                                title = "📖 Dil Ki Baat Posts Moderation (${confessionPosts.size})",
                                subtitle = "Inappropriate ya harmful posts ko wall se delete karein"
                            )
                        }
                        if (confessionPosts.isEmpty()) {
                            item(key = "empty_posts") {
                                AdminEmptyCard("Abhi koi Dil Ki Baat post available nahi hai.")
                            }
                        } else {
                            items(confessionPosts, key = { "post_${it.id}" }, contentType = { "admin_confession" }) { post ->
                                AdminConfessionModerationCard(
                                    post = post,
                                    onRequestDelete = { postToDelete = post }
                                )
                            }
                        }
                    }
                }

                item(key = "admin_bottom_spacer") {
                    Spacer(modifier = Modifier.height(24.dp))
                }
            }
        }
    }
}

@Composable
private fun AdminOverviewCard(
    title: String,
    value: String,
    subLabel: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accent.copy(alpha = 0.11f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = value,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = accent
                )
                Text(
                    text = subLabel,
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun AdminSectionHeader(title: String, subtitle: String) {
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
private fun AdminEmptyCard(message: String) {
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
private fun AdminRewardClaimCard(
    claim: RewardClaim,
    onCopyUpi: () -> Unit,
    onMarkPaid: () -> Unit,
    onReject: () -> Unit
) {
    val isPending = claim.status.equals("pending", ignoreCase = true)
    val statusColor = when (claim.status.lowercase(Locale.US)) {
        "paid" -> Color(0xFF0E7C61)
        "rejected" -> MaterialTheme.colorScheme.error
        else -> Color(0xFFE65100)
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_claim_card_${claim.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${claim.userName.ifBlank { "Saathi" }} (${claim.username.ifBlank { "#SUK" }})",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = claim.email.ifBlank { "Gmail not provided" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "₹${claim.amount} • ${claim.sessionsCount} Sessions • ${String.format(Locale.US, "%.1f", claim.listenerRating)}★ Rating • ${claim.likesCount} Likes",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    color = statusColor.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = claim.status.uppercase(Locale.US),
                        color = statusColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "UPI: ${claim.upiId.ifBlank { "Not provided" }}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (claim.upiId.isNotBlank()) {
                        TextButton(
                            onClick = onCopyUpi,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("admin_copy_upi_${claim.id}")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = "Copy UPI", modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("📋 Copy UPI", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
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
                            .testTag("admin_mark_paid_${claim.id}")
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
                            .testTag("admin_reject_claim_${claim.id}")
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
private fun AdminEscalationCard(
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
            .testTag("admin_escalation_${escalation.id}")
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
                            .testTag("admin_esc_open_${escalation.id}")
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
                            .testTag("admin_esc_read_${escalation.id}")
                    ) {
                        Text("Mark Read", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminHostThreadCard(
    thread: HostChatThread,
    onOpen: () -> Unit,
    onToggleAi: (Boolean) -> Unit
) {
    val isAiAutoReplyOn = thread.mode != "HUMAN"
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_host_thread_${thread.userId}")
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
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isAiAutoReplyOn) "Auto-AI Reply: ON" else "Human Host Mode: LIVE",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isAiAutoReplyOn) MaterialTheme.colorScheme.primary else Color(0xFF0E7C61)
                    )
                    Text(
                        text = if (isAiAutoReplyOn) "Auto-AI reply de raha hai" else "AI paused • Card tap karke live reply bhejein",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Switch(
                    checked = isAiAutoReplyOn,
                    onCheckedChange = onToggleAi,
                    modifier = Modifier.testTag("admin_ai_switch_${thread.userId}")
                )
            }
        }
    }
}

@Composable
private fun AdminLiveCloudControlCard(
    liveSettings: LiveSettings,
    onPublish: (LiveSettings) -> Unit
) {
    var postLikeTargetInput by remember(liveSettings.postLikeTarget) { mutableStateOf(liveSettings.postLikeTarget.toString()) }
    var postRewardAmountInput by remember(liveSettings.postRewardAmount) { mutableStateOf(liveSettings.postRewardAmount.toString()) }
    var listenerRateInput by remember(liveSettings.listenerRatePer10Min) {
        mutableStateOf(String.format(Locale.US, "%.2f", liveSettings.listenerRatePer10Min))
    }
    var minWithdrawalInput by remember(liveSettings.minWithdrawalAmount) { mutableStateOf(liveSettings.minWithdrawalAmount.toString()) }
    var bannerEnabled by remember(liveSettings.bannerEnabled) { mutableStateOf(liveSettings.bannerEnabled) }
    var bannerText by remember(liveSettings.bannerText) { mutableStateOf(liveSettings.bannerText) }
    var isRewardsClaimEnabled by remember(liveSettings.isRewardsClaimEnabled) { mutableStateOf(liveSettings.isRewardsClaimEnabled) }
    var isGupShupGamesEnabled by remember(liveSettings.isGupShupGamesEnabled) { mutableStateOf(liveSettings.isGupShupGamesEnabled) }
    var isPublishing by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.5.dp, Color(0xFF00897B).copy(alpha = 0.5f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_live_cloud_control_card")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = Color(0xFF00897B).copy(alpha = 0.15f),
                    modifier = Modifier.size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("☁️", fontSize = 22.sp)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "☁️ Live Cloud Control",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00695C)
                    )
                    Text(
                        text = "Instant Updates • Zero APK Re-Download Needed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (bannerEnabled) Color(0xFF0E7C61).copy(alpha = 0.15f) else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = "Live Sync ⚡",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (bannerEnabled) Color(0xFF0E7C61) else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Section 1: Dynamic Reward & Target Numbers
            Text(
                text = "💰 Dynamic Reward & Target Numbers",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = postLikeTargetInput,
                    onValueChange = { postLikeTargetInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Post Like Target") },
                    placeholder = { Text("500") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_post_like_target")
                )
                OutlinedTextField(
                    value = postRewardAmountInput,
                    onValueChange = { postRewardAmountInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Post Reward (₹)") },
                    placeholder = { Text("51") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_post_reward_amount")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = listenerRateInput,
                    onValueChange = { listenerRateInput = it },
                    label = { Text("Talk Rate/10m (₹)") },
                    placeholder = { Text("0.50") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_listener_rate_10min")
                )
                OutlinedTextField(
                    value = minWithdrawalInput,
                    onValueChange = { minWithdrawalInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Min Withdrawal (₹)") },
                    placeholder = { Text("51") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_min_withdrawal_amount")
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Section 2: Live Announcement / Offer Banner
            Text(
                text = "📢 Live Announcement / Offer Banner",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show Live Banner to All Users", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                        Text("App ke top par marquee/notice bar live ho jayega", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                    }
                    Switch(
                        checked = bannerEnabled,
                        onCheckedChange = { bannerEnabled = it },
                        modifier = Modifier.testTag("switch_banner_enabled")
                    )
                }
            }

            OutlinedTextField(
                value = bannerText,
                onValueChange = { bannerText = it },
                label = { Text("Banner Message / Festive Offer Text") },
                placeholder = { Text("e.g. 🎉 Diwali Special: Dil Ki Baat par paayein 2x Rewards!") },
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_banner_text")
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            // Section 3: Live Feature Toggles
            Text(
                text = "🎛️ Live Feature Toggles",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allow UPI Reward Claims", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Turn off to temporarily pause user payout requests", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        }
                        Switch(
                            checked = isRewardsClaimEnabled,
                            onCheckedChange = { isRewardsClaimEnabled = it },
                            modifier = Modifier.testTag("switch_rewards_claim_enabled")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable GupShup Live Games", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text("Turn off to hide Quiz, Antakshari, Tambola bar in rooms", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.outline)
                        }
                        Switch(
                            checked = isGupShupGamesEnabled,
                            onCheckedChange = { isGupShupGamesEnabled = it },
                            modifier = Modifier.testTag("switch_gupshup_games_enabled")
                        )
                    }
                }
            }

            // Publish Button
            Button(
                onClick = {
                    isPublishing = true
                    val parsedTarget = postLikeTargetInput.trim().toIntOrNull()?.coerceAtLeast(1) ?: 500
                    val parsedReward = postRewardAmountInput.trim().toIntOrNull()?.coerceAtLeast(1) ?: 51
                    val parsedRate = listenerRateInput.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.50
                    val parsedMinWithdrawal = minWithdrawalInput.trim().toIntOrNull()?.coerceAtLeast(1) ?: 51
                    val newSettings = LiveSettings(
                        postLikeTarget = parsedTarget,
                        postRewardAmount = parsedReward,
                        listenerRatePer10Min = parsedRate,
                        minWithdrawalAmount = parsedMinWithdrawal,
                        bannerEnabled = bannerEnabled,
                        bannerText = bannerText.trim(),
                        isRewardsClaimEnabled = isRewardsClaimEnabled,
                        isGupShupGamesEnabled = isGupShupGamesEnabled
                    )
                    onPublish(newSettings)
                    isPublishing = false
                },
                enabled = !isPublishing,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF00695C)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("publish_live_cloud_settings_button")
            ) {
                if (isPublishing) {
                    CircularProgressIndicator(
                        color = Color.White,
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Publishing...")
                } else {
                    Text(
                        text = "🚀 Publish Live to All Users",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = Color.White
                    )
                }
            }
        }
    }
}


@Composable
private fun AdminGlobalNoticeCard(
    noticeMessage: String,
    isLive: Boolean,
    onNoticeChange: (String) -> Unit,
    onPublish: () -> Unit,
    onClear: () -> Unit
) {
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
                    text = "📢 Global App Announcement Banner",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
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
                value = noticeMessage,
                onValueChange = onNoticeChange,
                placeholder = { Text("Sabhi users ke Home screen par live dikhane ke liye message likhein...") },
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_global_notice_input")
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onPublish,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_publish_notice_btn")
                ) {
                    Text("📢 Publish Notice", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onClear,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_clear_notice_btn")
                ) {
                    Text("Clear", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun AdminUserModerationCard(
    user: UserPublicProfile,
    onToggleBlock: () -> Unit,
    onToggleListener: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_user_card_${user.userId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AvatarBadge(
                    avatarIndex = user.avatarIndex,
                    avatarBase64 = user.avatarBase64,
                    size = 44.dp,
                    showOnlineDot = user.showOnlineStatus,
                    isOnline = user.effectiveIsOnline(),
                    isVip = user.hasGoldenVipLook()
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
                    if (user.isFoundingVip || user.isSundayVipWinner) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (user.isFoundingVip) {
                                FoundingVipBadge(vipNumber = user.vipNumber, compact = true)
                            }
                            if (user.isSundayVipWinner) {
                                SundayVipWinnerBadge(compact = true)
                            }
                        }
                    }
                    Text(
                        text = user.email.ifBlank { "No Gmail linked" },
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
                            .testTag("admin_unblock_${user.userId}")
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
                            .testTag("admin_block_${user.userId}")
                    ) {
                        Icon(Icons.Default.Block, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("🚫 Block", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (user.listenerMode) {
                        "🎧 Listener Status: ACTIVE (${user.listenerStatus})"
                    } else {
                        "🎧 Listener Status: OFF"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (user.listenerMode) Color(0xFF0E7C61) else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(
                    checked = user.listenerMode,
                    onCheckedChange = onToggleListener,
                    modifier = Modifier.testTag("admin_listener_switch_${user.userId}")
                )
            }
        }
    }
}

@Composable
private fun AdminConfessionModerationCard(
    post: DilKiBaatPost,
    onRequestDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_confession_card_${post.id}")
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${post.category}${if (post.moodTag.isNotBlank()) " • ${post.moodTag}" else ""}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatChatClockTime(post.createdAtMs).ifBlank { "Recent" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Text(
                text = post.text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "❤️ ${post.heartUserIds.size} • 🤗 ${post.hugUserIds.size} • ✨ ${post.sparkleUserIds.size}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(
                    onClick = onRequestDelete,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("admin_delete_post_${post.id}")
                ) {
                    Icon(Icons.Default.Delete, contentDescription = "Delete Post", modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("🗑️ Delete", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun AdminHelpTicketCard(
    ticket: OwnerEscalationNotification,
    onMarkRead: () -> Unit,
    onReplyInThread: () -> Unit
) {
    val isUnread = !ticket.isRead
    val categoryLabel = ticket.mood.ifBlank { "🐛 Report & Help" }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isUnread) {
                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = if (isUnread) {
            BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        },
        elevation = CardDefaults.cardElevation(defaultElevation = if (isUnread) 2.dp else 0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("admin_help_ticket_card_${ticket.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = if (isUnread) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = categoryLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isUnread) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isUnread) {
                        Surface(
                            color = MaterialTheme.colorScheme.error,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "NEW",
                                color = MaterialTheme.colorScheme.onError,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = formatChatClockTime(ticket.timestamp).ifBlank { "Recent" },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "${ticket.userName.ifBlank { "Dost" }}${
                        if (ticket.userUniqueId.isNotBlank()) " (${ticket.userUniqueId})" else ""
                    }",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (ticket.title.isNotBlank()) {
                    Text(
                        text = ticket.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Text(
                text = ticket.message.ifBlank { "User ne support report bheja hai." },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onReplyInThread,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("admin_reply_help_ticket_${ticket.id}")
                ) {
                    Text(
                        text = "Reply (24–48h)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (isUnread) {
                    OutlinedButton(
                        onClick = onMarkRead,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("admin_mark_read_help_${ticket.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Mark Read",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Mark Read",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

private suspend fun compressHostAvatarToBase64(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@runCatching null
            val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
                ?: return@runCatching null
            val minDim = minOf(decoded.width, decoded.height)
            val cropX = (decoded.width - minDim) / 2
            val cropY = (decoded.height - minDim) / 2
            val square = Bitmap.createBitmap(decoded, cropX, cropY, minDim, minDim)
            val scaled = Bitmap.createScaledBitmap(square, 320, 320, true)
            if (square !== decoded) square.recycle()
            if (scaled !== square) decoded.recycle()

            val baos = ByteArrayOutputStream()
            var quality = 84
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            while (baos.size() > 145_000 && quality > 35) {
                baos.reset()
                quality -= 10
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            }
            scaled.recycle()
            Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }
