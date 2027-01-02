package com.example.ui.profile

import android.content.Intent
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.DilKiBaatPost
import com.example.data.FriendProfileCache
import com.example.data.PrivateChat
import com.example.data.ReelItem
import com.example.data.RewardClaim
import com.example.data.SavedAccount
import com.example.data.ThemePreferences
import com.example.data.UserPublicProfile
import com.example.data.formatFriendUsernameHandle
import com.example.data.listenerTopicMatches
import com.example.data.strictUsernameHandle
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import com.example.ui.FollowConnectionItem
import com.example.ui.components.GuestGoogleGateDialog
import com.example.ui.reels.ProfileActionButtonsRow
import com.example.ui.reels.ProfileGridEntry
import com.example.ui.reels.ProfileIconTabBar
import com.example.ui.reels.ProfileInstagramHeader
import com.example.ui.reels.ProfilePostGridTile
import com.example.ui.reels.ProfilePostViewerDialog
import com.example.ui.reels.ProfileReelGridTile
import com.example.ui.reels.isPostVisibleOnProfile
import com.example.ui.reels.isReelVisibleOnProfile
import com.example.ui.reels.isVideoMediaPost
import com.example.ui.settings.AccountSwitcherBottomSheet
import com.example.ui.stories.StoryPublishRequest

private data class CompactListenerTopic(
    val storageValue: String,
    val label: String
)

private val COMPACT_LISTENER_TOPICS = listOf(
    CompactListenerTopic("❤️ Love & Romance", "Love & Romance"),
    CompactListenerTopic("🥺 Emotional & Deep Talk", "Emotional & Deep Talk"),
    CompactListenerTopic("💔 Breakup & Heartbreak", "Breakup & Heartbreak"),
    CompactListenerTopic("🤝 Relationship Advice", "Relationship Advice"),
    CompactListenerTopic("🕊️ Zindagi & Sukoon", "Zindagi & Sukoon"),
    CompactListenerTopic("😂 Comedy & Fun", "Comedy & Fun")
)

private fun activeCompactTopicLabel(selectedTopics: List<String>): String {
    val matched = COMPACT_LISTENER_TOPICS.firstOrNull { option ->
        selectedTopics.any { existing -> listenerTopicMatches(option.label, listOf(existing)) }
    }
    return matched?.label ?: COMPACT_LISTENER_TOPICS.first().label
}

@OptIn(ExperimentalMaterial3Api::class)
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
    pendingFollowBackUserIds: Set<String> = emptySet(),
    acceptedChats: List<PrivateChat> = emptyList(),
    availableFriends: List<Pair<String, String>> = emptyList(),
    remainingPostsToday: Int = 2,
    myDilKiBaatLikes: Long = 0L,
    estimatedRewardBalance: Long = 0L,
    myRewardClaims: List<RewardClaim> = emptyList(),
    onSearchUsers: (suspend (String) -> List<Pair<String, String>>)? = null,
    onSaveListenerSettings: (listenerMode: Boolean, listenerStatus: String, listenerTopics: List<String>, listenerLanguages: List<String>) -> Unit = { _, _, _, _ -> },
    onSaveUpiId: (String) -> Unit = {},
    onWithdrawToUpi: (String) -> Unit = {},
    onAcceptFollowerRequest: (FollowConnectionItem) -> Unit,
    onFollowBackUser: (FollowConnectionItem) -> Unit = {},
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
    onSendToFriend: (
        chat: PrivateChat,
        thumbnailBase64: String,
        caption: String,
        isVideo: Boolean,
        musicTitle: String?,
        onResult: (Boolean, String) -> Unit
    ) -> Unit = { _, _, _, _, _, onRes -> onRes(false, "Unavailable") },
    onUnlockExtraPostsReward: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onBack: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenEarningsWallet: () -> Unit = {},
    onOpenHelpCenter: () -> Unit = {},
    myLiveReels: List<ReelItem> = emptyList(),
    myMediaPosts: List<DilKiBaatPost> = emptyList(),
    onOpenReelUpload: () -> Unit = {},
    onOpenReelPlayer: (ReelItem) -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val strings = com.example.data.LocalAppStrings.current
    val hasVipFrame = profile?.hasActiveVipFrame() == true || profile?.hasGoldenVipLook() == true
    val snackbarHostState = remember { SnackbarHostState() }

    var showGuestGoogleDialog by remember { mutableStateOf(false) }
    var showFullHdDpViewer by remember { mutableStateOf(false) }
    var showAccountSwitcherSheet by remember { mutableStateOf(false) }
    var showListenerTopicSheet by remember { mutableStateOf(false) }
    var activeConnectionModalTitle by remember { mutableStateOf<String?>(null) }
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Posts only, 1: Reels/Videos only
    var selectedPostForViewer by remember { mutableStateOf<DilKiBaatPost?>(null) }

    val profileUid = profile?.userId?.ifBlank { currentUid } ?: currentUid
    val isOwnProfile = profileUid.isBlank() || currentUid.isBlank() || profileUid == currentUid

    val visibleReels = remember(myLiveReels, isOwnProfile) {
        myLiveReels
            .filter { isReelVisibleOnProfile(it, isOwner = isOwnProfile, isFollowing = true) }
            .sortedByDescending { it.createdAtMs }
    }
    val visiblePosts = remember(myMediaPosts, isOwnProfile) {
        myMediaPosts
            .filter { isPostVisibleOnProfile(it, isOwner = isOwnProfile, isFollowing = true) }
            .sortedByDescending { it.createdAtMs }
    }
    val nonReelPosts = remember(visiblePosts) {
        visiblePosts.filterNot { isVideoMediaPost(it) }
    }
    val videoReelEntries = remember(visiblePosts, visibleReels) {
        (visibleReels.map { ProfileGridEntry.ReelEntry(it) } +
            visiblePosts.filter { isVideoMediaPost(it) }.map { ProfileGridEntry.PostEntry(it) })
            .sortedByDescending { it.createdAtMs }
    }
    val totalVisiblePostsCount = visiblePosts.size + visibleReels.size

    val shareOwnProfile: () -> Unit = {
        val displayName = profile?.publicDisplayName() ?: "Dost"
        val handle = profile?.uniqueId?.ifBlank { "@merasukoon" } ?: "@merasukoon"
        val shareText = "Mere saath Mera Sukoon par judiye! ✨\nProfile: $displayName ($handle)"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share profile"))
    }

    val shareListenerLink: () -> Unit = {
        val handle = profile?.uniqueId?.ifBlank { profile.nickname } ?: "@merasukoon"
        val shareText = "Mere saath Mera Sukoon par dil ki baatein karein! 🎧✨\nMeri Live Listener ID search karein: $handle"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Listener Link"))
    }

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

    selectedPostForViewer?.let { post ->
        ProfilePostViewerDialog(
            post = post,
            currentUid = currentUid,
            onDismiss = { selectedPostForViewer = null }
        )
    }

    if (showListenerTopicSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        val listenerStatus = profile?.listenerStatus?.ifBlank { "ONLINE" } ?: "ONLINE"
        val selectedLanguages = profile?.listenerLanguages.orEmpty()
        val currentTopics = profile?.listenerTopics.orEmpty()

        ModalBottomSheet(
            onDismissRequest = { showListenerTopicSheet = false },
            sheetState = sheetState
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = strings.listenerTopicSheetTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                COMPACT_LISTENER_TOPICS.forEach { option ->
                    val isSelected = currentTopics.any {
                        listenerTopicMatches(option.label, listOf(it))
                    }
                    Surface(
                        onClick = {
                            if (isGuestMode) {
                                showListenerTopicSheet = false
                                showGuestGoogleDialog = true
                            } else {
                                onSaveListenerSettings(
                                    true,
                                    listenerStatus,
                                    listOf(option.storageValue),
                                    selectedLanguages
                                )
                                showListenerTopicSheet = false
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("listener_topic_option_${option.label.lowercase().replace(" ", "_")}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = option.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    val bioLines = remember(profile?.liveMood, isGuestMode) {
        buildList {
            profile?.liveMood?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (isGuestMode) add("Guest Mode")
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.surface,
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
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                verticalArrangement = Arrangement.spacedBy(1.5.dp),
                contentPadding = PaddingValues(bottom = 28.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .navigationBarsPadding()
                    .testTag("profile_main_grid")
            ) {
                // 1. Instagram-style top profile header
                item(key = "profile_header", span = { GridItemSpan(3) }) {
                    ProfileInstagramHeader(
                        displayName = profile?.nickname ?: "Dost",
                        handle = profile?.uniqueId?.ifBlank { "@username" } ?: "@username",
                        avatarIndex = profile?.avatarIndex ?: 0L,
                        avatarBase64 = profile?.avatarBase64,
                        isVip = hasVipFrame,
                        isSundayVipWinner = profile?.isSundayVipWinner == true,
                        postsCount = totalVisiblePostsCount,
                        followersCount = followers.count { !it.isPending },
                        followingCount = following.size,
                        bioLines = bioLines,
                        showDpAddBadge = isOwnProfile,
                        onDpClick = { showFullHdDpViewer = true },
                        onDpAddBadgeClick = {
                            if (isGuestMode) showGuestGoogleDialog = true else onEditProfile()
                        },
                        onFollowersClick = {
                            if (isGuestMode) showGuestGoogleDialog = true
                            else activeConnectionModalTitle = "Followers"
                        },
                        onFollowingClick = {
                            if (isGuestMode) showGuestGoogleDialog = true
                            else activeConnectionModalTitle = "Following"
                        }
                    )
                }

                // 2. Own profile action buttons row: [Edit profile] [Share profile] [+]
                item(key = "profile_actions", span = { GridItemSpan(3) }) {
                    Spacer(modifier = Modifier.height(2.dp))
                    ProfileActionButtonsRow(
                        primaryLabel = strings.editProfileLabel,
                        secondaryLabel = strings.shareProfileLabel,
                        isPrimaryFilled = false,
                        onPrimaryClick = {
                            if (isGuestMode) showGuestGoogleDialog = true else onEditProfile()
                        },
                        onSecondaryClick = shareOwnProfile,
                        onTrailingIconClick = {
                            if (isGuestMode) showGuestGoogleDialog = true
                            else activeConnectionModalTitle = "Followers"
                        },
                        primaryTestTag = "profile_menu_edit",
                        secondaryTestTag = "profile_share_button",
                        trailingTestTag = "profile_add_friend_button",
                        trailingContentDescription = "View followers and friends"
                    )
                }

                // 3. Single compact Listener Mode & Earnings card strictly on own profile ABOVE grid
                if (isOwnProfile) {
                    item(key = "listener_earnings_card", span = { GridItemSpan(3) }) {
                        val themePrefs = remember(context) { ThemePreferences(context) }
                        val privacyScope = rememberCoroutineScope()
                        var localHideIdOverride by remember(profile?.hideIdInSukoon) { mutableStateOf<Boolean?>(null) }
                        val effectiveHideMyId = localHideIdOverride
                            ?: profile?.hideIdInSukoon
                            ?: themePrefs.isSukoonHideMyIdNow()

                        CompactListenerAndEarningsCard(
                            profile = profile,
                            estimatedRewardBalance = estimatedRewardBalance,
                            isGuestMode = isGuestMode,
                            hideMyId = effectiveHideMyId,
                            onSetHideMyId = { hidden ->
                                if (isGuestMode) {
                                    showGuestGoogleDialog = true
                                } else {
                                    val previous = effectiveHideMyId
                                    localHideIdOverride = hidden
                                    themePrefs.setSukoonHideMyId(hidden)
                                    val targetUid = currentUid.ifBlank { profile?.userId.orEmpty() }
                                    if (targetUid.isNotBlank()) {
                                        runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                                            ?.collection("users")
                                            ?.document(targetUid)
                                            ?.update(
                                                mapOf(
                                                    "hideIdInSukoon" to hidden,
                                                    "updatedAt" to FieldValue.serverTimestamp()
                                                )
                                            )
                                            ?.addOnFailureListener { err ->
                                                localHideIdOverride = previous
                                                themePrefs.setSukoonHideMyId(previous)
                                                privacyScope.launch {
                                                    snackbarHostState.showSnackbar(
                                                        err.localizedMessage ?: "Privacy mode update failed."
                                                    )
                                                }
                                            }
                                    }
                                }
                            },
                            onRequireSignIn = { showGuestGoogleDialog = true },
                            onToggleListenerMode = { enabled ->
                                val status = profile?.listenerStatus?.ifBlank { "ONLINE" } ?: "ONLINE"
                                val topics = profile?.listenerTopics.orEmpty()
                                val langs = profile?.listenerLanguages.orEmpty()
                                onSaveListenerSettings(enabled, status, topics, langs)
                            },
                            onOpenTopicSheet = { showListenerTopicSheet = true },
                            onShareListenerLink = shareListenerLink,
                            onOpenEarningsWallet = {
                                if (isGuestMode) showGuestGoogleDialog = true else onOpenEarningsWallet()
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }

                // 4. Icon-only tab bar (Grid vs Reels)
                item(key = "profile_tabs", span = { GridItemSpan(3) }) {
                    ProfileIconTabBar(
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it }
                    )
                }

                // 5. 3-column thumbnail grid (1.5.dp spacing): Tab 0 = Posts only, Tab 1 = Reels/Videos only
                if (selectedTab == 0) {
                    if (nonReelPosts.isEmpty()) {
                        item(key = "profile_empty_grid", span = { GridItemSpan(3) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 44.dp, horizontal = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = strings.emptyPostsAndReelsLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    if (!isGuestMode) {
                                        FilledTonalButton(
                                            onClick = onOpenReelUpload,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("profile_upload_reel_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.uploadReelLabel, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = nonReelPosts,
                            key = { "profile_post_${it.id}" },
                            contentType = { "post" }
                        ) { post ->
                            ProfilePostGridTile(
                                post = post,
                                onClick = { selectedPostForViewer = post }
                            )
                        }
                    }
                } else {
                    if (videoReelEntries.isEmpty()) {
                        item(key = "profile_empty_reels", span = { GridItemSpan(3) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 44.dp, horizontal = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = strings.emptyReelsLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    if (!isGuestMode) {
                                        FilledTonalButton(
                                            onClick = onOpenReelUpload,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("profile_upload_reel_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.uploadReelLabel, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = videoReelEntries,
                            key = { "reels_tab_${it.key}" },
                            contentType = { entry -> if (entry is ProfileGridEntry.ReelEntry) "reel_tall" else "video_post" }
                        ) { entry ->
                            when (entry) {
                                is ProfileGridEntry.ReelEntry -> ProfileReelGridTile(
                                    reel = entry.reel,
                                    isTallAspect = true,
                                    onClick = { onOpenReelPlayer(entry.reel) }
                                )
                                is ProfileGridEntry.PostEntry -> ProfilePostGridTile(
                                    post = entry.post,
                                    isTallAspect = true,
                                    onClick = { selectedPostForViewer = entry.post }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    activeConnectionModalTitle?.let { title ->
        val list = if (title == "Followers") followers else following
        FullScreenConnectionsOverlay(
            title = title,
            list = list,
            pendingFollowBackUserIds = pendingFollowBackUserIds,
            onBack = { activeConnectionModalTitle = null },
            onAcceptFollowerRequest = onAcceptFollowerRequest,
            onFollowBackUser = onFollowBackUser,
            onRemoveConnection = onRemoveConnection
        )
    }
    }
}

@Composable
private fun FullScreenConnectionsOverlay(
    title: String,
    list: List<FollowConnectionItem>,
    pendingFollowBackUserIds: Set<String> = emptySet(),
    onBack: () -> Unit,
    onAcceptFollowerRequest: (FollowConnectionItem) -> Unit,
    onFollowBackUser: (FollowConnectionItem) -> Unit = {},
    onRemoveConnection: (FollowConnectionItem) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val resolvedProfiles = remember { mutableStateMapOf<String, UserPublicProfile>() }
    val pendingRequests = remember(title, list) {
        if (title == "Followers") list.filter { it.isPending } else emptyList()
    }
    val acceptedList = remember(title, list) {
        if (title == "Followers") list.filter { !it.isPending } else list
    }

    LaunchedEffect(title, list) {
        val uidsToFetch = list.map { it.userId }.filter { it.isNotBlank() }.distinct()
        if (uidsToFetch.isEmpty()) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull() ?: return@withContext
            uidsToFetch.forEach { uid ->
                val cached = FriendProfileCache.get(context, uid)
                if (cached != null && !cached.avatarBase64.isNullOrBlank() && cached.username.isNotBlank()) {
                    withContext(Dispatchers.Main) {
                        if (uid !in resolvedProfiles) {
                            resolvedProfiles[uid] = cached.toUserPublicProfile()
                        }
                    }
                    return@forEach
                }
                val fetched = runCatching {
                    db.collection("users").document(uid).get().await()
                        .toObject(UserPublicProfile::class.java)
                }.getOrNull() ?: return@forEach
                FriendProfileCache.putFromProfile(context, uid, fetched)
                withContext(Dispatchers.Main) {
                    resolvedProfiles[uid] = fetched
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("connections_fullscreen_overlay")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("connections_overlay_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = if (title == "Followers") "$title (${acceptedList.size})" else "$title (${list.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider(
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        )

        if (pendingRequests.isEmpty() && acceptedList.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (title == "Followers") "Abhi koi follower nahi hai." else "Aapne abhi kisi ko follow nahi kiya hai.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (pendingRequests.isNotEmpty() && title == "Followers") {
                    item(key = "followers_pending_header") {
                        Text(
                            text = "Follow Requests (${pendingRequests.size})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                    items(
                        items = pendingRequests,
                        key = { "pending_${it.pairId.ifBlank { it.userId }}" }
                    ) { item ->
                        val cachedPreview = remember(context, item.userId) {
                            FriendProfileCache.get(context, item.userId)
                        }
                        val remoteProfile = resolvedProfiles[item.userId]
                        val strictHandle = remember(remoteProfile, cachedPreview, item.uniqueId) {
                            remoteProfile?.strictUsernameHandle()?.takeIf { it.isNotBlank() }
                                ?: formatFriendUsernameHandle(cachedPreview?.username).takeIf { it.isNotBlank() }
                                ?: formatFriendUsernameHandle(item.uniqueId).takeIf { it.isNotBlank() }
                                ?: "@user"
                        }
                        val rawDp = remoteProfile?.avatarBase64?.takeIf { it.isNotBlank() }
                            ?: cachedPreview?.avatarBase64?.takeIf { it.isNotBlank() }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("connection_pending_row_${item.userId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ConnectionAvatarCircle(
                                    rawDp = rawDp,
                                    contentDescription = strictHandle,
                                    size = 44.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = strictHandle,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Follow request",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Button(
                                    onClick = { onAcceptFollowerRequest(item) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color(0xFF0E7C61),
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("connection_accept_${item.userId}")
                                ) {
                                    Text("Accept", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                                TextButton(
                                    onClick = { onRemoveConnection(item) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("connection_action_${item.userId}")
                                ) {
                                    Text(
                                        text = "Remove",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                    if (acceptedList.isNotEmpty()) {
                        item(key = "followers_accepted_header") {
                            Text(
                                text = "Followers (${acceptedList.size})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                            )
                        }
                    }
                }

                items(
                    items = acceptedList,
                    key = { it.pairId.ifBlank { it.userId } }
                ) { item ->
                    val cachedPreview = remember(context, item.userId) {
                        FriendProfileCache.get(context, item.userId)
                    }
                    val remoteProfile = resolvedProfiles[item.userId]
                    val strictHandle = remember(remoteProfile, cachedPreview, item.uniqueId) {
                        remoteProfile?.strictUsernameHandle()?.takeIf { it.isNotBlank() }
                            ?: formatFriendUsernameHandle(cachedPreview?.username).takeIf { it.isNotBlank() }
                            ?: formatFriendUsernameHandle(item.uniqueId).takeIf { it.isNotBlank() }
                            ?: "@user"
                    }
                    val rawDp = remoteProfile?.avatarBase64?.takeIf { it.isNotBlank() }
                        ?: cachedPreview?.avatarBase64?.takeIf { it.isNotBlank() }
                    val needsFollowBack = title == "Followers" && item.userId in pendingFollowBackUserIds

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("connection_row_${item.userId}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ConnectionAvatarCircle(
                                rawDp = rawDp,
                                contentDescription = strictHandle,
                                size = 44.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strictHandle,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (needsFollowBack) {
                                Button(
                                    onClick = { onFollowBackUser(item) },
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("connection_follow_back_${item.userId}")
                                ) {
                                    Text("Follow Back", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                                }
                            }
                            TextButton(
                                onClick = { onRemoveConnection(item) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("connection_action_${item.userId}")
                            ) {
                                Text(
                                    text = if (title == "Followers") "Remove" else "Unfollow",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.error,
                                    maxLines = 1,
                                    softWrap = false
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
private fun ConnectionAvatarCircle(
    rawDp: String?,
    contentDescription: String,
    size: Dp
) {
    val imageModel by produceState<Any?>(initialValue = null, key1 = rawDp) {
        val clean = rawDp?.trim().orEmpty()
        if (clean.isBlank()) {
            value = null
            return@produceState
        }
        value = if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            clean
        } else {
            withContext(Dispatchers.Default) {
                val payload = if (clean.contains(",")) clean.substringAfter(",") else clean
                runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull()?.takeIf { it.isNotEmpty() }
            }
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
    ) {
        if (imageModel != null) {
            AsyncImage(
                model = imageModel,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
private fun CompactListenerAndEarningsCard(
    profile: UserPublicProfile?,
    estimatedRewardBalance: Long,
    isGuestMode: Boolean,
    hideMyId: Boolean,
    onSetHideMyId: (Boolean) -> Unit,
    onRequireSignIn: () -> Unit,
    onToggleListenerMode: (Boolean) -> Unit,
    onOpenTopicSheet: () -> Unit,
    onShareListenerLink: () -> Unit,
    onOpenEarningsWallet: () -> Unit,
    modifier: Modifier = Modifier
) {
    val strings = com.example.data.LocalAppStrings.current
    val isListenerMode = profile?.listenerMode == true
    val activeTopicLabel = remember(profile?.listenerTopics) {
        activeCompactTopicLabel(profile?.listenerTopics.orEmpty())
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("profile_listener_wallet_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Top row: Listener Mode label + ON/OFF switch
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.HeadsetMic,
                        contentDescription = null,
                        tint = if (isListenerMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = strings.listenerModeLabel,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Switch(
                    checked = isListenerMode,
                    onCheckedChange = { enabled ->
                        if (isGuestMode) onRequireSignIn() else onToggleListenerMode(enabled)
                    },
                    modifier = Modifier.testTag("listener_mode_switch")
                )
            }

            // Topic selector pill shown only when Listener Mode is ON
            if (isListenerMode) {
                Surface(
                    onClick = {
                        if (isGuestMode) onRequireSignIn() else onOpenTopicSheet()
                    },
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("listener_topic_selector_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "$activeTopicLabel ▾",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            // Two-Way Privacy Toggle (Show My ID / Hide My ID) wired to hideIdInSukoon
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_listener_privacy_toggle_row"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = { if (hideMyId) onSetHideMyId(false) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (!hideMyId) Color(0xFF0E7C61)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                    border = if (!hideMyId) null else BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("profile_listener_privacy_show_id")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "👤 Show My ID",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!hideMyId) Color.White
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    onClick = { if (!hideMyId) onSetHideMyId(true) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (hideMyId) Color(0xFF6A1B9A)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f),
                    border = if (hideMyId) null else BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("profile_listener_privacy_hide_id")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "🎭 Hide My ID",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (hideMyId) Color.White
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Bottom row: Share Listener Link & Earnings button side-by-side on one line
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onShareListenerLink,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("share_listener_link_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = strings.shareListenerLinkLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                FilledTonalButton(
                    onClick = onOpenEarningsWallet,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("open_earnings_wallet_card")
                ) {
                    Text(
                        text = "₹$estimatedRewardBalance  →",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}
