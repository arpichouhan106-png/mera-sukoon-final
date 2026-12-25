package com.example.ui.profile

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.CheckCircle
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.Composable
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
import com.example.data.LISTENER_LANGUAGE_OPTIONS
import com.example.data.LISTENER_MOOD_TOPICS
import com.example.data.PrivateChat
import com.example.data.RewardClaim
import com.example.data.ReelItem
import com.example.data.DilKiBaatPost
import com.example.data.SavedAccount
import com.example.data.UserPublicProfile
import com.example.ui.FollowConnectionItem
import com.example.ui.components.AvatarBadge
import com.example.ui.components.FoundingVipBadge
import com.example.ui.components.GuestGoogleGateDialog
import com.example.ui.components.SundayVipWinnerBadge
import com.example.ui.reels.CreatorReelsProfileSection
import com.example.ui.settings.AccountSwitcherBottomSheet
import com.example.ui.stories.GlowingAddStoryBadge
import com.example.ui.stories.MeraSukoonProCamera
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
        MeraSukoonProCamera(
            remainingPostsToday = remainingPostsToday,
            acceptedChats = acceptedChats,
            currentUserId = currentUid,
            availableFriends = availableFriends,
            onSearchUsers = onSearchUsers,
            onPostRichStory = { request, bypassQuota, onNeedAd, onDone ->
                val rich = onPostRichStory
                if (rich != null) {
                    rich(request, bypassQuota, onNeedAd, onDone)
                } else if (request.storyType == "PHOTO" && !request.imageBase64.isNullOrBlank()) {
                    onPostPhotoStory(request.imageBase64, request.caption, request.visibility, bypassQuota, onNeedAd, onDone)
                } else {
                    onDone()
                }
            },
            onSendToFriend = onSendToFriend,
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
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            val isDarkTheme = isSystemInDarkTheme()
            Image(
                painter = painterResource(id = R.drawable.img_sukoon_wallpaper_1797791057849),
                contentDescription = "Profile background",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = if (isDarkTheme) {
                                listOf(
                                    Color.Black.copy(alpha = 0.40f),
                                    Color.Black.copy(alpha = 0.60f)
                                )
                            } else {
                                listOf(
                                    Color(0xFFF6FBF9).copy(alpha = 0.16f),
                                    Color(0xFFF6FBF9).copy(alpha = 0.32f)
                                )
                            }
                        )
                    )
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 36.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isDarkTheme) 0.88f else 0.92f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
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
                                            isVip = hasVipFrame || profile?.hasGoldenVipLook() == true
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
                                if (profile?.isSundayVipWinner == true) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    SundayVipWinnerBadge(compact = false)
                                }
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

                // All-in-One Listener Mode & Conversation Style Card
                ListenerWalletCard(
                    profile = profile,
                    isGuestMode = isGuestMode,
                    onRequireSignIn = { showGuestGoogleDialog = true },
                    onSaveListenerSettings = onSaveListenerSettings,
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

                // Sleek Full-Width Action Card to open dedicated full-screen Earnings & UPI Wallet page
                val ratingVal = profile?.computedListenerRating() ?: 0.0
                val ratingCnt = profile?.ratingCount ?: 0L
                val ratingBadge = if (ratingCnt > 0L) {
                    "${String.format(Locale.US, "%.1f", ratingVal)} ★"
                } else {
                    "New ★"
                }
                Card(
                    onClick = onOpenEarningsWallet,
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDarkTheme) 0.80f else 0.88f)
                    ),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("open_earnings_wallet_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "💰 My Earnings, Listener Stats & UPI Wallet ➔",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            val talkMins = profile?.paidTalkMinutes ?: 0L
                            Text(
                                text = "₹$estimatedRewardBalance • $ratingBadge • $talkMins Min • $myDilKiBaatLikes 🪙",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Creator Reels Section (strictly `status == "live"` counts & 3-column grid; excluded from ₹51 rewards)
                CreatorReelsProfileSection(
                    reels = myLiveReels,
                    mediaPosts = myMediaPosts,
                    showUploadCta = !isGuestMode,
                    onOpenUpload = {
                        if (isGuestMode) showGuestGoogleDialog = true else onOpenReelUpload()
                    },
                    onReelClick = onOpenReelPlayer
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
    onRequireSignIn: () -> Unit,
    onSaveListenerSettings: (listenerMode: Boolean, listenerStatus: String, listenerTopics: List<String>, listenerLanguages: List<String>) -> Unit,
    onShareListenerLink: () -> Unit
) {
    val isListenerMode = profile?.listenerMode == true
    val listenerStatus = profile?.listenerStatus?.ifBlank { "ONLINE" } ?: "ONLINE"
    val selectedTopics = profile?.listenerTopics.orEmpty()
    val selectedLanguages = profile?.listenerLanguages.orEmpty()

    val isDark = isSystemInDarkTheme()
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.88f else 0.92f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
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
                        text = "🎧 Listener Mode & Styles",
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
                            onSaveListenerSettings(enabled, listenerStatus, selectedTopics, selectedLanguages)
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
                            onSaveListenerSettings(true, "ONLINE", selectedTopics, selectedLanguages)
                        },
                        label = { Text("🟢 Online", fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("listener_status_online")
                    )
                    FilterChip(
                        selected = listenerStatus == "BUSY",
                        onClick = {
                            onSaveListenerSettings(true, "BUSY", selectedTopics, selectedLanguages)
                        },
                        label = { Text("🟠 Busy", fontWeight = FontWeight.SemiBold) },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("listener_status_busy")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Preferred Language (🗣️ Baat karne ki Bhasha):",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LISTENER_LANGUAGE_OPTIONS.forEach { lang ->
                            val isSelected = lang in selectedLanguages
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    if (isGuestMode) {
                                        onRequireSignIn()
                                    } else {
                                        val updatedLangs = if (isSelected) {
                                            selectedLanguages - lang
                                        } else {
                                            selectedLanguages + lang
                                        }
                                        onSaveListenerSettings(true, listenerStatus, selectedTopics, updatedLangs)
                                    }
                                },
                                label = {
                                    Text(
                                        text = lang,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("listener_lang_chip_${lang.hashCode()}")
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Apna Conversation Style Chunein (Multi-select):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    LISTENER_MOOD_TOPICS.forEach { topic ->
                        val isSelected = selectedTopics.any {
                            com.example.data.listenerTopicMatches(topic, listOf(it))
                        }
                        val emojiPart = topic.substringBefore(" ")
                        val titlePart = topic.substringAfter(" ").ifBlank { topic }
                        Surface(
                            onClick = {
                                if (isGuestMode) {
                                    onRequireSignIn()
                                } else {
                                    val cleaned = selectedTopics.filterNot {
                                        com.example.data.listenerTopicMatches(topic, listOf(it))
                                    }
                                    val updated = if (isSelected) cleaned else cleaned + topic
                                    onSaveListenerSettings(isListenerMode, listenerStatus, updated, selectedLanguages)
                                }
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = when {
                                isSelected -> Color(0xFF0E7C61)
                                isDark -> MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                                else -> Color.White.copy(alpha = 0.90f)
                            },
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) Color(0xFF8EF5C7) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            ),
                            shadowElevation = if (isSelected) 4.dp else 2.dp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 54.dp)
                                .testTag("listener_topic_chip_${topic.hashCode()}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = emojiPart,
                                    fontSize = 22.sp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = titlePart,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.Bold,
                                    color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = "Selected",
                                        tint = Color(0xFF8EF5C7),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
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
        }
    }
}
