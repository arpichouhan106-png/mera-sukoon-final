package com.example.ui.profile

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LISTENER_MOOD_TOPICS
import com.example.data.MIN_REWARD_WITHDRAWAL_RS
import com.example.data.RewardClaim
import com.example.data.SavedAccount
import com.example.data.UserPublicProfile
import com.example.ui.FollowConnectionItem
import com.example.ui.components.AvatarBadge
import com.example.ui.components.GuestGoogleGateDialog
import com.example.ui.settings.AccountSwitcherBottomSheet
import com.example.ui.stories.GlowingAddStoryBadge
import com.example.ui.stories.StoryCreatorDialog
import com.example.ui.stories.StoryPublishRequest
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    profile: UserPublicProfile?,
    currentUid: String = profile?.userId.orEmpty(),
    currentAuthUid: String = "",
    currentEmail: String = profile?.email.orEmpty(),
    savedAccounts: List<SavedAccount> = emptyList(),
    isGuestMode: Boolean,
    followers: List<FollowConnectionItem>,
    following: List<FollowConnectionItem>,
    remainingPostsToday: Int = 2,
    myDilKiBaatLikes: Long = 0L,
    estimatedRewardBalance: Long = 0L,
    myRewardClaims: List<RewardClaim> = emptyList(),
    onSaveListenerSettings: (listenerMode: Boolean, listenerStatus: String, listenerTopics: List<String>) -> Unit = { _, _, _ -> },
    onSaveUpiId: (String) -> Unit = {},
    onWithdrawToUpi: (String) -> Unit = {},
    onAcceptFollowerRequest: (FollowConnectionItem) -> Unit,
    onRemoveConnection: (FollowConnectionItem) -> Unit,
    onEditProfile: () -> Unit,
    onSwitchSavedAccount: (SavedAccount) -> Unit = {},
    onAddAnotherGmailAccount: () -> Unit = {},
    onPostPhotoStory: (
        imageBase64: String,
        caption: String,
        visibility: String,
        bypassDailyQuota: Boolean,
        onNeedAd: () -> Unit,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, onDone -> onDone() },
    onPostTextStory: (
        caption: String,
        bgIndex: Long,
        visibility: String,
        bypassDailyQuota: Boolean,
        onNeedAd: () -> Unit,
        onDone: () -> Unit
    ) -> Unit = { _, _, _, _, _, onDone -> onDone() },
    onPostRichStory: ((
        request: StoryPublishRequest,
        bypassDailyQuota: Boolean,
        onNeedAd: () -> Unit,
        onDone: () -> Unit
    ) -> Unit)? = null,
    onUnlockExtraPostsReward: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val hasVipFrame = profile?.hasActiveVipFrame() == true
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showGuestGoogleDialog by remember { mutableStateOf(false) }
    var showStoryCreator by remember { mutableStateOf(false) }
    var showFullHdDpViewer by remember { mutableStateOf(false) }
    var showAccountSwitcherSheet by remember { mutableStateOf(false) }
    var activeConnectionModalTitle by remember { mutableStateOf<String?>(null) }

    if (showAccountSwitcherSheet) {
        AccountSwitcherBottomSheet(
            currentUid = currentUid,
            currentAuthUid = currentAuthUid,
            currentEmail = currentEmail,
            currentProfile = profile,
            savedAccounts = savedAccounts,
            onSelectSameAccountProfile = { targetAccount ->
                showAccountSwitcherSheet = false
                onSwitchSavedAccount(targetAccount)
            },
            onSwitchGoogleAccount = {
                showAccountSwitcherSheet = false
                onAddAnotherGmailAccount()
            },
            onDismiss = { showAccountSwitcherSheet = false }
        )
    }

    if (showGuestGoogleDialog) {
        GuestGoogleGateDialog(onDismiss = { showGuestGoogleDialog = false })
    }

    if (showFullHdDpViewer) {
        FullHdDpViewerDialog(
            nickname = profile?.nickname ?: "Dost",
            uniqueId = profile?.uniqueId ?: "@username",
            avatarIndex = profile?.avatarIndex ?: 0L,
            avatarBase64 = profile?.avatarBase64,
            isVip = hasVipFrame,
            onDismiss = { showFullHdDpViewer = false }
        )
    }

    if (showStoryCreator) {
        StoryCreatorDialog(
            remainingPostsToday = remainingPostsToday,
            onPostPhotoStory = onPostPhotoStory,
            onPostTextStory = onPostTextStory,
            onPostRichStory = onPostRichStory,
            onUnlockExtraPostsReward = onUnlockExtraPostsReward,
            onShowMessage = { msg ->
                onShowMessage(msg)
                scope.launch { snackbarHostState.showSnackbar(msg) }
            },
            onDismiss = { showStoryCreator = false }
        )
    }

    activeConnectionModalTitle?.let { title ->
        val list = if (title == "Followers") followers else following
        AlertDialog(
            onDismissRequest = { activeConnectionModalTitle = null },
            title = { Text("$title (${list.size})", fontWeight = FontWeight.Bold) },
            text = {
                if (list.isEmpty()) {
                    Text(
                        text = if (title == "Followers") "Abhi koi follower nahi hai." else "Aapne abhi kisi ko follow nahi kiya hai.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        list.forEach { item ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AvatarBadge(avatarIndex = item.avatarIndex, size = 36.dp)
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.nickname,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = if (item.isPending) "${item.uniqueId} • Pending" else item.uniqueId,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (item.isPending && title == "Followers") {
                                        TextButton(onClick = { onAcceptFollowerRequest(item) }) {
                                            Text("Accept", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    TextButton(onClick = { onRemoveConnection(item) }) {
                                        Text(
                                            text = if (title == "Followers") "Remove" else "Unfollow",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { activeConnectionModalTitle = null }) {
                    Text("Close")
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
                    val topHandle = profile?.uniqueId?.ifBlank { "@username" } ?: "@username"
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Switch Account"
                            ) {
                                if (isGuestMode) {
                                    showGuestGoogleDialog = true
                                } else {
                                    showAccountSwitcherSheet = true
                                }
                            }
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("profile_top_username_switcher"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = topHandle,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = "Switch Account",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("profile_settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("profile_header_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Settings"
                        )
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_only_card")
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                                        )
                                    )
                                )
                                .padding(vertical = 26.dp, horizontal = 20.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier.size(102.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(90.dp)
                                            .clip(CircleShape)
                                            .clickable(
                                                role = Role.Image,
                                                onClickLabel = "View Full HD Profile Photo"
                                            ) {
                                                showFullHdDpViewer = true
                                            }
                                            .testTag("profile_dp_fullhd_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        AvatarBadge(
                                            avatarIndex = profile?.avatarIndex ?: 0L,
                                            avatarBase64 = profile?.avatarBase64,
                                            size = 90.dp,
                                            showOnlineDot = false,
                                            isVip = hasVipFrame
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .minimumInteractiveComponentSize()
                                            .clip(CircleShape)
                                            .clickable(
                                                role = Role.Button,
                                                onClickLabel = "Add Story"
                                            ) {
                                                if (isGuestMode) {
                                                    showGuestGoogleDialog = true
                                                } else {
                                                    showStoryCreator = true
                                                }
                                            }
                                            .testTag("profile_dp_add_story_button"),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        GlowingAddStoryBadge(
                                            badgeSize = 28.dp,
                                            contentDescription = "Add Story"
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = profile?.nickname ?: "Dost",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                    shape = RoundedCornerShape(20.dp)
                                ) {
                                    Text(
                                        text = buildString {
                                            append(profile?.uniqueId ?: "@username")
                                            if (isGuestMode) append(" • Guest Mode")
                                        },
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("settings_followers_card")
                                        .clickable {
                                            if (isGuestMode) showGuestGoogleDialog = true
                                            else activeConnectionModalTitle = "Followers"
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "${followers.size}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Followers",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier
                                        .weight(1f)
                                        .minimumInteractiveComponentSize()
                                        .testTag("settings_following_card")
                                        .clickable {
                                            if (isGuestMode) showGuestGoogleDialog = true
                                            else activeConnectionModalTitle = "Following"
                                        }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "${following.size}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "Following",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            Button(
                                onClick = onEditProfile,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("profile_menu_edit")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Edit Profile",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // All-in-One Listener Mode, Conversation Style & Earnings Wallet Card
                ListenerWalletCard(
                    profile = profile,
                    isGuestMode = isGuestMode,
                    myDilKiBaatLikes = myDilKiBaatLikes,
                    estimatedRewardBalance = estimatedRewardBalance,
                    myRewardClaims = myRewardClaims,
                    onRequireSignIn = { showGuestGoogleDialog = true },
                    onSaveListenerSettings = onSaveListenerSettings,
                    onSaveUpiId = onSaveUpiId,
                    onWithdrawToUpi = onWithdrawToUpi,
                    onShareListenerLink = {
                        val handle = profile?.uniqueId?.ifBlank { profile.nickname } ?: "@merasukoon"
                        val shareText = "Mere saath Mera Sukoon par dil ki baatein karein! 🎧✨\nMeri Live Listener ID search karein: $handle"
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(shareIntent, "Share Listener Link"))
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ListenerWalletCard(
    profile: UserPublicProfile?,
    isGuestMode: Boolean,
    myDilKiBaatLikes: Long,
    estimatedRewardBalance: Long,
    myRewardClaims: List<RewardClaim>,
    onRequireSignIn: () -> Unit,
    onSaveListenerSettings: (listenerMode: Boolean, listenerStatus: String, listenerTopics: List<String>) -> Unit,
    onSaveUpiId: (String) -> Unit,
    onWithdrawToUpi: (String) -> Unit,
    onShareListenerLink: () -> Unit
) {
    val isListenerMode = profile?.listenerMode == true
    val listenerStatus = profile?.listenerStatus?.ifBlank { "ONLINE" } ?: "ONLINE"
    val selectedTopics = profile?.listenerTopics.orEmpty()
    val rating = profile?.computedListenerRating() ?: 0.0
    val ratingCount = profile?.ratingCount ?: 0L
    val sessionsCount = profile?.listenerSessionsCount ?: 0L

    var upiInput by remember(profile?.upiId) { mutableStateOf(profile?.upiId.orEmpty()) }
    LaunchedEffect(profile?.upiId) {
        val saved = profile?.upiId.orEmpty()
        if (saved.isNotBlank() && upiInput.isBlank()) {
            upiInput = saved
        }
    }

    val effectiveUpi = upiInput.trim().ifBlank { profile?.upiId.orEmpty().trim() }
    val ratingText = if (ratingCount > 0L) {
        "${String.format(Locale.US, "%.1f", rating)} ★"
    } else {
        "New ★"
    }
    val hasQualityEligibility = (ratingCount > 0L && rating >= 4.0) || myDilKiBaatLikes >= 1000L
    val canWithdraw = !isGuestMode &&
        estimatedRewardBalance >= MIN_REWARD_WITHDRAWAL_RS &&
        hasQualityEligibility &&
        effectiveUpi.contains("@") &&
        effectiveUpi.length >= 3

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("profile_listener_wallet_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "🎧 Listener Mode & 💰 Earnings Wallet",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Live listeners ki madad karein aur rewards paayein",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = isListenerMode,
                    onCheckedChange = { enabled ->
                        if (isGuestMode) {
                            onRequireSignIn()
                        } else {
                            onSaveListenerSettings(enabled, listenerStatus, selectedTopics)
                        }
                    },
                    modifier = Modifier.testTag("listener_mode_switch")
                )
            }

            if (isListenerMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = listenerStatus == "ONLINE",
                        onClick = {
                            onSaveListenerSettings(true, "ONLINE", selectedTopics)
                        },
                        label = { Text("🟢 Online", fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("listener_status_online")
                    )
                    FilterChip(
                        selected = listenerStatus == "BUSY",
                        onClick = {
                            onSaveListenerSettings(true, "BUSY", selectedTopics)
                        },
                        label = { Text("🟠 Busy", fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("listener_status_busy")
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Apna Conversation Style Chunein (Multi-select):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    LISTENER_MOOD_TOPICS.forEach { topic ->
                        val isSelected = topic in selectedTopics
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                if (isGuestMode) {
                                    onRequireSignIn()
                                } else {
                                    val updated = if (isSelected) {
                                        selectedTopics - topic
                                    } else {
                                        selectedTopics + topic
                                    }
                                    onSaveListenerSettings(isListenerMode, listenerStatus, updated)
                                }
                            },
                            label = {
                                Text(
                                    text = topic,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("listener_topic_chip_${topic.hashCode()}")
                        )
                    }
                }
            }

            OutlinedButton(
                onClick = onShareListenerLink,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("share_listener_link_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share Listener Link",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Share My Listener Link 🚀", fontWeight = FontWeight.Bold)
            }

            HorizontalDivider()

            Text(
                text = "Live Earnings & Stats Dashboard",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatMiniCard(
                    label = "Listener Rating",
                    value = ratingText,
                    sub = "$ratingCount reviews",
                    modifier = Modifier.weight(1f)
                )
                StatMiniCard(
                    label = "Ad Sessions",
                    value = "$sessionsCount",
                    sub = "₹2 / session",
                    modifier = Modifier.weight(1f)
                )
                StatMiniCard(
                    label = "Dil Ki Baat",
                    value = "$myDilKiBaatLikes ❤️",
                    sub = "₹100 / 1K likes",
                    modifier = Modifier.weight(1f)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val nextMilestone = if (myDilKiBaatLikes < 1000L) 1000L else 2000L
                val milestoneProgress = (myDilKiBaatLikes.toFloat() / nextMilestone.toFloat()).coerceIn(0f, 1f)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Likes Milestone (1,000 / 2,000 ❤️)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$myDilKiBaatLikes / $nextMilestone",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                LinearProgressIndicator(
                    progress = { milestoneProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "💰 Estimated Reward Balance",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "₹$estimatedRewardBalance",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    LinearProgressIndicator(
                        progress = {
                            (estimatedRewardBalance.toFloat() / MIN_REWARD_WITHDRAWAL_RS.toFloat()).coerceIn(0f, 1f)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                    )
                    Text(
                        text = "Min Withdrawal: ₹$MIN_REWARD_WITHDRAWAL_RS • Eligibility: ₹149+ & (4.0★+ Rating ya 1,000+ Likes)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = upiInput,
                    onValueChange = { upiInput = it },
                    label = { Text("UPI ID (e.g. name@okaxis)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("upi_id_input")
                )
                OutlinedButton(
                    onClick = {
                        if (isGuestMode) onRequireSignIn() else onSaveUpiId(upiInput)
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(52.dp)
                        .testTag("save_upi_button")
                ) {
                    Text("Save UPI", fontWeight = FontWeight.Bold)
                }
            }

            Button(
                onClick = {
                    if (isGuestMode) onRequireSignIn() else onWithdrawToUpi(effectiveUpi)
                },
                enabled = canWithdraw,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("withdraw_upi_button")
            ) {
                Text(
                    text = if (canWithdraw) "Withdraw ₹$estimatedRewardBalance to UPI" else "Withdraw to UPI (Min ₹$MIN_REWARD_WITHDRAWAL_RS)",
                    fontWeight = FontWeight.Bold
                )
            }

            if (myRewardClaims.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "Recent Withdrawal Claims",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                myRewardClaims.take(3).forEach { claim ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "₹${claim.amount} • ${claim.upiId}",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = claim.status.uppercase(Locale.US),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniCard(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sub,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.outline,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
