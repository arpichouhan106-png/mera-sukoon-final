package com.example.ui.home

import android.app.Activity
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.data.ChatRequest
import com.example.data.ConnectionStatus
import com.example.data.LISTENER_MOOD_TOPICS
import com.example.data.LiveListenerRequest
import com.example.data.OWNER_PUBLIC_DISPLAY_NAME
import com.example.data.PUBLIC_CHAT_ROOMS
import com.example.data.PrivateChat
import com.example.data.UiState
import com.example.data.UserPublicProfile
import com.example.data.appStringsFor
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.BannerAdView
import com.example.ui.components.AvatarBadge
import com.example.ui.components.GuestGoogleCenteredGate
import com.example.ui.components.GuestGoogleGateDialog
import com.example.ui.confessions.DilKiBaatTab
import com.example.ui.profile.FullHdDpViewerDialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.stories.StoriesBar
import com.example.ui.stories.StoryCreatorDialog
import com.example.ui.stories.StoryViewerDialog
import com.example.ui.stories.SwipeCameraScreen
import com.example.ui.stories.groupStoriesByAuthor
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: MeraSukoonViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    appLanguage: String = "Hinglish",
    onSelectLanguage: (String) -> Unit = {},
    requestedTab: Int? = null,
    onRequestedTabConsumed: () -> Unit = {},
    incomingSharedMedia: Pair<String, Uri>? = null,
    onConsumeIncomingSharedMedia: () -> Unit = {},
    onOpenChatRoom: (String, String) -> Unit,
    onOpenPrivateChat: (String, String, String, Long, String) -> Unit,
    onOpenAiChat: (String?) -> Unit,
    onOpenHostPanel: () -> Unit,
    onOpenProfileSettings: () -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenNotifications: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val strings = remember(appLanguage) { appStringsFor(appLanguage) }

    // Tab 0: Meri Chats | Tab 1: Dil Ki Baat | Tab 2: Dil Se Sukoon | Tab 3: GupShup Room
    var selectedTab by remember { mutableIntStateOf(0) }
    var isScreenResumed by remember { mutableStateOf(true) }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            if (!com.example.notifications.SukoonNotificationHelper.hasNotificationPermission(context)) {
                notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            selectedTab = requestedTab.coerceIn(0, 3)
            onRequestedTabConsumed()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isScreenResumed = true
                Lifecycle.Event.ON_PAUSE -> isScreenResumed = false
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setMeriChatsOpen(false)
            viewModel.setStoriesFeedActive(false)
        }
    }

    LaunchedEffect(isScreenResumed, selectedTab) {
        viewModel.setMeriChatsOpen(isScreenResumed && selectedTab == 0)
        viewModel.setStoriesFeedActive(isScreenResumed && selectedTab == 0)
    }

    BackHandler {
        if (selectedTab != 0) {
            selectedTab = 0
        } else {
            val now = SystemClock.elapsedRealtime()
            if (now - lastBackPressTime <= 2000L) {
                (context as? Activity)?.finish()
            } else {
                lastBackPressTime = now
                Toast.makeText(context, strings.pressBackAgainToExit, Toast.LENGTH_SHORT).show()
            }
        }
    }

    val profileState by viewModel.myPublicProfile.collectAsState()
    val privateChatsState by viewModel.privateChats.collectAsState()
    val chatRequestsState by viewModel.chatRequests.collectAsState()
    val privateInfoState by viewModel.myPrivateInfo.collectAsState()
    val statusBanner by viewModel.statusBannerMessage.collectAsState()
    val unreadNotificationCount by viewModel.unreadNotificationCount.collectAsState()
    val globalNotice by viewModel.globalNotice.collectAsState()
    val liveSettings by viewModel.liveSettings.collectAsState()
    var dismissedLiveBannerText by remember { mutableStateOf<String?>(null) }
    val unreadChatIds by viewModel.unreadChatIds.collectAsState()

    val onlineListeners by viewModel.onlineListeners.collectAsState()
    val waitingListenerRequests by viewModel.waitingListenerRequests.collectAsState()
    val selectedListenerMood by viewModel.selectedListenerMood.collectAsState()
    val isSearchingLiveListener by viewModel.isSearchingLiveListener.collectAsState()
    val liveCountdownSec by viewModel.liveCountdownSec.collectAsState()
    val matchedNavTarget by viewModel.matchedListenerNavigation.collectAsState()
    val fallbackHostAiStyle by viewModel.fallbackToHostAiSignal.collectAsState()

    LaunchedEffect(matchedNavTarget) {
        val target = matchedNavTarget ?: return@LaunchedEffect
        viewModel.consumeMatchedListenerNavigation()
        viewModel.markChatRead(target.chatId)
        onOpenPrivateChat(
            target.chatId,
            target.friendId,
            target.friendName,
            target.friendAvatarIndex,
            target.friendUniqueId
        )
    }

    LaunchedEffect(fallbackHostAiStyle) {
        val style = fallbackHostAiStyle ?: return@LaunchedEffect
        viewModel.consumeFallbackToHostAiSignal()
        onOpenAiChat(style)
    }

    val myProfile = (profileState as? UiState.Success)?.data
    val blockedIds = (privateInfoState as? UiState.Success)?.data?.blockedUserIds.orEmpty()
    val allRequests = (chatRequestsState as? UiState.Success)?.data.orEmpty()
    val incomingRequests = allRequests.filter {
        it.status == "PENDING" && it.receiverId == viewModel.currentUserId && it.requesterId !in blockedIds
    }
    val sentRequests = allRequests.filter {
        it.status == "PENDING" && it.requesterId == viewModel.currentUserId && it.receiverId !in blockedIds
    }

    var showGuestGoogleDialog by remember { mutableStateOf(false) }
    var confirmActionDialog by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBannerMessage()
        }
    }

    val activeStoriesState by viewModel.activeStories.collectAsState()
    var showStoryCreator by remember { mutableStateOf(false) }
    var showSwipeCamera by remember { mutableStateOf(false) }
    var pendingIncomingMedia by remember { mutableStateOf<Pair<String, Uri>?>(null) }
    var viewerInitialGroupIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(incomingSharedMedia) {
        if (incomingSharedMedia != null) {
            pendingIncomingMedia = incomingSharedMedia
            showStoryCreator = true
            onConsumeIncomingSharedMedia()
        }
    }

    // Name or Username/ID Search state
    var searchIdQuery by remember { mutableStateOf("") }
    var searchResultUser by remember { mutableStateOf<UserPublicProfile?>(null) }
    val searchResults by viewModel.searchResults.collectAsState()
    val isSearching by viewModel.isSearchingUsers.collectAsState()
    val searchErrorMsg by viewModel.searchUsersError.collectAsState()
    var hasExecutedSearch by remember { mutableStateOf(false) }

    LaunchedEffect(searchIdQuery) {
        val trimmed = searchIdQuery.trim()
        if (trimmed.isEmpty()) {
            hasExecutedSearch = false
            viewModel.clearSearchResults()
        } else if (trimmed.length >= 2) {
            kotlinx.coroutines.delay(300L)
            hasExecutedSearch = true
            viewModel.searchUsers(trimmed)
        }
    }

    val friendProfiles = remember { mutableStateMapOf<String, UserPublicProfile?>() }

    if (showGuestGoogleDialog) {
        GuestGoogleGateDialog(onDismiss = { showGuestGoogleDialog = false })
    }

    confirmActionDialog?.let { (message, action) ->
        AlertDialog(
            onDismissRequest = { confirmActionDialog = null },
            title = { Text("Confirm Action", fontWeight = FontWeight.Bold) },
            text = { Text(message) },
            confirmButton = {
                Button(
                    onClick = {
                        confirmActionDialog = null
                        action()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Haan, Confirm")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmActionDialog = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val visibleStories = ((activeStoriesState as? UiState.Success)?.data.orEmpty())
        .filter { it.authorId !in blockedIds }
    val storyGroups = remember(visibleStories, viewModel.currentUserId) {
        groupStoriesByAuthor(visibleStories, viewModel.currentUserId)
    }

    val acceptedChats = remember(privateChatsState, blockedIds, viewModel.currentUserId) {
        (privateChatsState as? UiState.Success)?.data.orEmpty().filter { chat ->
            val otherId = if (chat.user1Id == viewModel.currentUserId) chat.user2Id else chat.user1Id
            otherId.isNotBlank() && otherId !in blockedIds
        }
    }
    val availableMentionFriends = remember(acceptedChats, allRequests, viewModel.currentUserId) {
        val fromChats = acceptedChats.map { chat ->
            val isU1 = chat.user1Id == viewModel.currentUserId
            val friendId = if (isU1) chat.user2Id else chat.user1Id
            val friendName = (if (isU1) chat.user2Name else chat.user1Name).ifBlank { "Dost" }
            val friendHandle = (if (isU1) chat.user2UniqueId else chat.user1UniqueId).trim()
            val label = if (friendHandle.isNotBlank()) "$friendName ($friendHandle)" else friendName
            friendId to label
        }
        val fromRequests = allRequests.mapNotNull { req ->
            when {
                req.receiverId == viewModel.currentUserId && req.requesterId.isNotBlank() -> {
                    val name = req.requesterName.ifBlank { "Dost" }
                    val handle = req.requesterUniqueId.trim()
                    val label = if (handle.isNotBlank()) "$name ($handle)" else name
                    req.requesterId to label
                }
                req.requesterId == viewModel.currentUserId && req.receiverId.isNotBlank() -> {
                    val name = req.receiverName.ifBlank { "Dost" }
                    val handle = req.receiverUniqueId.trim()
                    val label = if (handle.isNotBlank()) "$name ($handle)" else name
                    req.receiverId to label
                }
                else -> null
            }
        }
        (fromChats + fromRequests)
            .filter { it.first.isNotBlank() && it.first != viewModel.currentUserId && it.first !in blockedIds }
            .distinctBy { it.first }
    }

    if (showSwipeCamera) {
        SwipeCameraScreen(
            remainingPostsToday = viewModel.remainingDailyPostsAndStories(),
            acceptedChats = acceptedChats,
            currentUserId = viewModel.currentUserId,
            availableFriends = availableMentionFriends,
            onSearchUsers = { q -> viewModel.searchMentionableUsers(q) },
            onPostRichStory = { request, bypassQuota, onNeedAd, onDone ->
                viewModel.postRichStory(
                    storyType = request.storyType,
                    imageBase64 = request.imageBase64,
                    videoBase64 = request.videoBase64,
                    videoChunks = request.videoChunks,
                    videoDurationMs = request.videoDurationMs,
                    musicTitle = request.musicTitle,
                    musicArtist = request.musicArtist,
                    musicCoverUrl = request.musicCoverUrl,
                    musicUrl = request.musicUrl,
                    musicAudioBase64 = request.musicAudioBase64,
                    musicStartMs = request.musicStartMs,
                    musicDurationMs = request.musicDurationMs,
                    musicShowLyrics = request.musicShowLyrics,
                    musicLyricsText = request.musicLyricsText,
                    musicFontStyle = request.musicFontStyle,
                    overlayText = request.overlayText,
                    overlayTextColor = request.overlayTextColor,
                    overlayTextFont = request.overlayTextFont,
                    overlayTextX = request.overlayTextX,
                    overlayTextY = request.overlayTextY,
                    caption = request.caption,
                    bgStyleIndex = request.bgStyleIndex,
                    visibility = request.visibility,
                    mentionedUserIds = request.mentionedUserIds,
                    mentionedUsernames = request.mentionedUsernames,
                    originalAuthorUsername = request.originalAuthorUsername,
                    originalAuthorName = request.originalAuthorName,
                    bypassDailyQuota = bypassQuota,
                    onNeedRewardAd = onNeedAd,
                    onPosted = onDone
                )
            },
            onSendToFriend = { chat, thumbB64, caption, isVid, musicTitle, onRes ->
                viewModel.sendDirectSnapToFriend(
                    chat = chat,
                    thumbnailBase64 = thumbB64,
                    caption = caption,
                    isVideo = isVid,
                    musicTitle = musicTitle,
                    onResult = onRes
                )
            },
            onShowMessage = { msg -> viewModel.showStatusBanner(msg) },
            onDismiss = { showSwipeCamera = false }
        )
    }

    if (showStoryCreator) {
        @Suppress("UNUSED_VARIABLE")
        val privForQuota = (privateInfoState as? UiState.Success)?.data
        StoryCreatorDialog(
            remainingPostsToday = viewModel.remainingDailyPostsAndStories(),
            initialEditorMedia = pendingIncomingMedia,
            availableFriends = availableMentionFriends,
            onSearchUsers = { q -> viewModel.searchMentionableUsers(q) },
            onPostPhotoStory = { b64, caption, visibility, bypassQuota, onNeedAd, onDone ->
                viewModel.postPhotoStory(b64, caption, visibility, bypassQuota, onNeedAd, onDone)
            },
            onPostTextStory = { caption, bgIdx, visibility, bypassQuota, onNeedAd, onDone ->
                viewModel.postTextStory(caption, bgIdx, visibility, bypassQuota, onNeedAd, onDone)
            },
            onPostRichStory = { request, bypassQuota, onNeedAd, onDone ->
                viewModel.postRichStory(
                    storyType = request.storyType,
                    imageBase64 = request.imageBase64,
                    videoBase64 = request.videoBase64,
                    videoChunks = request.videoChunks,
                    videoDurationMs = request.videoDurationMs,
                    musicTitle = request.musicTitle,
                    musicArtist = request.musicArtist,
                    musicCoverUrl = request.musicCoverUrl,
                    musicUrl = request.musicUrl,
                    musicAudioBase64 = request.musicAudioBase64,
                    musicStartMs = request.musicStartMs,
                    musicDurationMs = request.musicDurationMs,
                    musicShowLyrics = request.musicShowLyrics,
                    musicLyricsText = request.musicLyricsText,
                    musicFontStyle = request.musicFontStyle,
                    overlayText = request.overlayText,
                    overlayTextColor = request.overlayTextColor,
                    overlayTextFont = request.overlayTextFont,
                    overlayTextX = request.overlayTextX,
                    overlayTextY = request.overlayTextY,
                    caption = request.caption,
                    bgStyleIndex = request.bgStyleIndex,
                    visibility = request.visibility,
                    mentionedUserIds = request.mentionedUserIds,
                    mentionedUsernames = request.mentionedUsernames,
                    originalAuthorUsername = request.originalAuthorUsername,
                    originalAuthorName = request.originalAuthorName,
                    bypassDailyQuota = bypassQuota,
                    onNeedRewardAd = onNeedAd,
                    onPosted = {
                        pendingIncomingMedia = null
                        onDone()
                    }
                )
            },
            onUnlockExtraPostsReward = { viewModel.unlockExtraDailyPostsReward() },
            onShowMessage = { msg -> viewModel.showStatusBanner(msg) },
            onDismiss = {
                showStoryCreator = false
                pendingIncomingMedia = null
            }
        )
    }

    viewerInitialGroupIndex?.let { initialIdx ->
        StoryViewerDialog(
            storyGroups = storyGroups,
            initialGroupIndex = initialIdx,
            currentUserId = viewModel.currentUserId,
            currentUserUniqueId = myProfile?.uniqueId.orEmpty(),
            firestore = viewModel.firestoreForMedia(),
            isGuestMode = viewModel.isGuestMode,
            onMarkViewed = { story -> viewModel.markStoryViewed(story) },
            onToggleLike = { story -> viewModel.toggleStoryLike(story) },
            onReplyToStory = { story, replyText, onDone ->
                viewModel.replyToStory(story, replyText, onDone)
            },
            onDeleteStory = { storyId, onDone ->
                viewModel.deleteStory(storyId, onDone)
            },
            onFetchViewerProfile = { uid, cb ->
                viewModel.fetchUserProfile(uid, cb)
            },
            getConnectionState = { targetUid ->
                // Read collected state snapshots so the sheet recomposes live on request updates.
                val requestsSnapshot = chatRequestsState
                val chatsSnapshot = privateChatsState
                if (requestsSnapshot != null && chatsSnapshot != null) {
                    viewModel.connectionStateFor(targetUid)
                } else {
                    ConnectionStatus.NONE to null
                }
            },
            onSendFollowRequest = { targetProfile, onDone ->
                viewModel.sendFollowRequest(targetProfile, onDone)
            },
            onAcceptFollowRequest = { request, onChatReady ->
                viewModel.acceptFollowRequest(request, onChatReady)
            },
            onOpenAuthorChat = { targetProfile ->
                viewerInitialGroupIndex = null
                viewModel.startPrivateChatWith(targetProfile) { chatId ->
                    onOpenPrivateChat(
                        chatId,
                        targetProfile.userId,
                        targetProfile.publicDisplayName(),
                        targetProfile.avatarIndex,
                        targetProfile.uniqueId
                    )
                }
            },
            onOpenOfficialHostChat = {
                viewerInitialGroupIndex = null
                onOpenAiChat("Dil Se Sukoon")
            },
            acceptedChats = acceptedChats,
            onSendStoryToFriend = { chat, story ->
                val captionPart = story.caption.takeIf { it.isNotBlank() }?.let { "\n\"$it\"" }.orEmpty()
                val overlayPart = story.overlayText?.takeIf { it.isNotBlank() }?.let { "\n\"$it\"" }.orEmpty()
                val shareMsg = "✨ Shared ${story.authorName}'s Story$overlayPart$captionPart"
                viewModel.sendPrivateMessage(
                    chatId = chat.id,
                    participantIds = chat.participantIds,
                    text = shareMsg,
                    onSent = {
                        viewModel.showStatusBanner("Story sent to ${if (chat.user1Id == viewModel.currentUserId) chat.user2Name else chat.user1Name} 💬")
                    }
                )
            },
            onReshareStoryToMine = { story ->
                val hasInlineMedia = !story.imageBase64.isNullOrBlank() || !story.videoBase64.isNullOrBlank()
                val resolvedType = when {
                    story.storyType == "VIDEO" && !story.videoBase64.isNullOrBlank() -> "VIDEO"
                    !story.imageBase64.isNullOrBlank() -> "PHOTO"
                    else -> "TEXT"
                }
                val origUsername = story.originalAuthorUsername
                    .ifBlank { story.authorUniqueId.trim().removePrefix("@").removePrefix("#") }
                    .ifBlank { story.authorName }
                    .take(60)
                val origName = story.originalAuthorName.ifBlank { story.authorName }.take(60)
                val reshareCaption = story.caption.trim()
                viewModel.postRichStory(
                    storyType = resolvedType,
                    imageBase64 = if (resolvedType == "PHOTO") story.imageBase64 else null,
                    videoBase64 = if (resolvedType == "VIDEO") story.videoBase64 else null,
                    musicTitle = story.musicTitle,
                    musicArtist = story.musicArtist,
                    musicCoverUrl = story.musicCoverUrl,
                    musicUrl = story.musicUrl,
                    musicAudioBase64 = story.musicAudioBase64,
                    musicStartMs = story.musicStartMs,
                    musicDurationMs = story.musicDurationMs,
                    musicShowLyrics = story.musicShowLyrics,
                    musicLyricsText = story.musicLyricsText,
                    musicFontStyle = story.musicFontStyle,
                    overlayText = story.overlayText,
                    overlayTextColor = story.overlayTextColor,
                    overlayTextFont = story.overlayTextFont,
                    overlayTextX = story.overlayTextX,
                    overlayTextY = story.overlayTextY,
                    caption = reshareCaption,
                    bgStyleIndex = story.bgStyleIndex,
                    visibility = "EVERYONE",
                    originalAuthorUsername = origUsername,
                    originalAuthorName = origName,
                    bypassDailyQuota = true,
                    onNeedRewardAd = {},
                    onPosted = {
                        viewerInitialGroupIndex = null
                        if (story.storyType == "VIDEO" && !hasInlineMedia) {
                            viewModel.showStatusBanner("Story added to your story! 🔁")
                        } else {
                            viewModel.showStatusBanner("Added to Your Story! 🔁")
                        }
                    }
                )
            },
            onShowMessage = { msg -> viewModel.showStatusBanner(msg) },
            onRequireGoogleLogin = {
                viewerInitialGroupIndex = null
                showGuestGoogleDialog = true
            },
            onClose = { viewerInitialGroupIndex = null }
        )
    }

    var fullHdUserPreview by remember { mutableStateOf<UserPublicProfile?>(null) }
    fullHdUserPreview?.let { previewUser ->
        FullHdDpViewerDialog(
            nickname = previewUser.nickname,
            uniqueId = previewUser.uniqueId,
            avatarIndex = previewUser.avatarIndex,
            avatarBase64 = previewUser.avatarBase64,
            isVip = previewUser.hasActiveVipFrame(),
            onDismiss = { fullHdUserPreview = null }
        )
    }

    searchResultUser?.let { foundUser ->
        val (connStatus, connReq) = viewModel.connectionStateFor(foundUser.userId)
        Dialog(onDismissRequest = { searchResultUser = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { fullHdUserPreview = foundUser }
                    ) {
                        AvatarBadge(
                            avatarIndex = foundUser.avatarIndex,
                            avatarBase64 = foundUser.avatarBase64,
                            size = 76.dp,
                            showOnlineDot = foundUser.showOnlineStatus,
                            isOnline = foundUser.effectiveIsOnline(),
                            isVip = foundUser.hasActiveVipFrame()
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = foundUser.nickname,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = foundUser.uniqueId,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    foundUser.formatPresenceStatus()?.let { statusLabel ->
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    if (foundUser.userId == viewModel.currentUserId) {
                        Text(
                            text = "Yeh aapka apna Chat ID hai!",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    } else if (foundUser.userId in blockedIds) {
                        Text(
                            text = "Aapne is user ko block kiya hua hai.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        when (connStatus) {
                            ConnectionStatus.ACCEPTED -> {
                                Button(
                                    onClick = {
                                        searchResultUser = null
                                        viewModel.startPrivateChatWith(foundUser) { chatId ->
                                            onOpenPrivateChat(
                                                chatId,
                                                foundUser.userId,
                                                foundUser.nickname,
                                                foundUser.avatarIndex,
                                                foundUser.uniqueId
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("start_searched_chat_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Open Private Chat 💬")
                                }
                            }
                            ConnectionStatus.PENDING_SENT -> {
                                Text(
                                    text = "Follow / Chat Request bheji ja chuki hai. Accept hone ka intezaar hai.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.Center
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                if (connReq != null) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.declineOrCancelRequest(connReq.id)
                                            searchResultUser = null
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp)
                                    ) {
                                        Text("Cancel Request")
                                    }
                                }
                            }
                            ConnectionStatus.PENDING_RECEIVED -> {
                                Button(
                                    onClick = {
                                        searchResultUser = null
                                        if (connReq != null) {
                                            viewModel.acceptFollowRequest(connReq) { chatId ->
                                                onOpenPrivateChat(
                                                    chatId,
                                                    foundUser.userId,
                                                    foundUser.nickname,
                                                    foundUser.avatarIndex,
                                                    foundUser.uniqueId
                                                )
                                            }
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("accept_searched_request_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Accept Request & Chat 🤝")
                                }
                            }
                            ConnectionStatus.NONE -> {
                                Button(
                                    onClick = {
                                        searchResultUser = null
                                        if (viewModel.isGuestMode) {
                                            showGuestGoogleDialog = true
                                        } else {
                                            viewModel.sendFollowRequest(foundUser)
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("send_follow_request_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(if (viewModel.isGuestMode) "Follow" else "Follow / Chat Request Bhejein 🤝")
                                }
                            }
                        }
                    }
                    TextButton(onClick = { searchResultUser = null }) {
                        Text("Close")
                    }
                }
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Open Profile",
                                onClick = onOpenProfileSettings
                            )
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                            .testTag("home_profile_header_button")
                    ) {
                        Text(
                            text = "Mera Sukoon",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${myProfile?.nickname ?: "Dost"} • ${myProfile?.uniqueId ?: "..."}${if (viewModel.isGuestMode) " (Guest)" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = "Open Profile",
                                tint = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("theme_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Default.LightMode else Icons.Default.DarkMode,
                            contentDescription = "Toggle Dark or Light theme"
                        )
                    }

                    // STRICT OWNER-ONLY HOST PANEL BUTTON: Visible ONLY for arpichouhan106@gmail.com
                    if (viewModel.isOwner) {
                        IconButton(
                            onClick = onOpenHostPanel,
                            modifier = Modifier.testTag("host_panel_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = "Owner Host Control Panel",
                                tint = MaterialTheme.colorScheme.secondaryContainer
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenNotifications,
                        modifier = Modifier.testTag("home_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadNotificationCount > 0) {
                                    Badge {
                                        Text(
                                            text = if (unreadNotificationCount > 99) "99+" else "$unreadNotificationCount"
                                        )
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Live Notifications"
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = strings.settingsTitle
                        )
                    }

                    IconButton(
                        onClick = onOpenProfileSettings,
                        modifier = Modifier
                            .padding(end = 2.dp)
                            .testTag("edit_profile_icon_button")
                    ) {
                        AvatarBadge(
                            avatarIndex = myProfile?.avatarIndex ?: 0L,
                            avatarBase64 = myProfile?.avatarBase64,
                            size = 34.dp,
                            showOnlineDot = myProfile?.showOnlineStatus == true,
                            isOnline = myProfile?.effectiveIsOnline() == true,
                            isVip = myProfile?.hasActiveVipFrame() == true
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        },
        bottomBar = {
            Column(modifier = Modifier.fillMaxWidth()) {
                if (selectedTab == 0 || selectedTab == 2) {
                    BannerAdView(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface)
                            .testTag("home_bottom_banner_ad")
                    )
                }
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    NavigationBarItem(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        icon = {
                            val chatsBadgeCount = incomingRequests.size + unreadChatIds.size
                            BadgedBox(
                                badge = {
                                    if (chatsBadgeCount > 0) {
                                        Badge {
                                            Text(if (chatsBadgeCount > 99) "99+" else "$chatsBadgeCount")
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.People, contentDescription = strings.tabMeriChats)
                            }
                        },
                        label = {
                            Text(
                                text = strings.tabMeriChats,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("tab_meri_chats")
                    )
                    NavigationBarItem(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        icon = { Icon(Icons.Default.AutoAwesome, contentDescription = strings.tabDilKiBaat) },
                        label = {
                            Text(
                                text = strings.tabDilKiBaat,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("tab_dil_ki_baat")
                    )
                    NavigationBarItem(
                        selected = selectedTab == 2,
                        onClick = { selectedTab = 2 },
                        icon = { Icon(Icons.Default.Favorite, contentDescription = strings.tabDilSeSukoon) },
                        label = {
                            Text(
                                text = strings.tabDilSeSukoon,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("tab_dil_se_saathi")
                    )
                    NavigationBarItem(
                        selected = selectedTab == 3,
                        onClick = { selectedTab = 3 },
                        icon = { Icon(Icons.Default.Forum, contentDescription = strings.tabGupShup) },
                        label = {
                            Text(
                                text = strings.tabGupShup,
                                fontSize = 10.sp,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.testTag("tab_chat_rooms")
                    )
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            val showLiveBanner = liveSettings.bannerEnabled &&
                liveSettings.bannerText.isNotBlank() &&
                dismissedLiveBannerText != liveSettings.bannerText
            LaunchedEffect(liveSettings.bannerEnabled) {
                if (!liveSettings.bannerEnabled) {
                    dismissedLiveBannerText = null
                }
            }
            if (showLiveBanner) {
                Surface(
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, Color(0xFFD4AF37).copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(14.dp),
                    shadowElevation = 2.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("live_announcement_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(
                                    colors = listOf(
                                        Color(0xFFE6F4EE),
                                        Color(0xFFFDF6DC)
                                    )
                                )
                            )
                            .padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📢", fontSize = 19.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = liveSettings.bannerText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0E4D3B),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = { dismissedLiveBannerText = liveSettings.bannerText },
                            modifier = Modifier.testTag("dismiss_live_announcement_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Dismiss announcement",
                                tint = Color(0xFF0E4D3B).copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            val activeNotice = globalNotice?.takeIf { it.isActive && it.message.isNotBlank() }
            if (activeNotice != null) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                        .testTag("global_notice_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("📢", fontSize = 18.sp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = activeNotice.message,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (!viewModel.isGuestMode && myProfile?.listenerMode == true && waitingListenerRequests.isNotEmpty()) {
                val topLiveReq = waitingListenerRequests.first()
                IncomingLiveListenerBanner(
                    request = topLiveReq,
                    onAccept = { viewModel.acceptIncomingLiveRequest(topLiveReq) }
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                3 -> {
                    // Tab 3: Centered Single Live Public Room ('GupShup Room')
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            PUBLIC_CHAT_ROOMS.forEach { room ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .widthIn(max = 520.dp)
                                        .testTag("room_card_${room.id}")
                                        .clickable {
                                            onOpenChatRoom(room.id, room.title)
                                        },
                                    shape = RoundedCornerShape(22.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                                ) {
                                    Column(modifier = Modifier.padding(18.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(60.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Text(room.emoji, fontSize = 28.sp)
                                            }
                                            Spacer(modifier = Modifier.width(14.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(
                                                        text = room.title,
                                                        style = MaterialTheme.typography.titleLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.weight(1f, fill = false)
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Surface(
                                                        color = MaterialTheme.colorScheme.secondaryContainer,
                                                        shape = RoundedCornerShape(8.dp)
                                                    ) {
                                                        Text(
                                                            text = room.badge,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = room.subtitle,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.outline
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Button(
                                            onClick = {
                                                onOpenChatRoom(room.id, room.title)
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("join_gupshup_room_button"),
                                            shape = RoundedCornerShape(14.dp)
                                        ) {
                                            Text(strings.joinGupShupCta, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Tab 1: Dil Ki Baat (Anonymous Confession Wall)
                    DilKiBaatTab(viewModel = viewModel)
                }

                2 -> {
                    // Tab 2: Dil Se Sukoon ❤️ (Pinned Official Host + Smart 30s Live Listener Auto-Routing + Moods + AI Saathi)
                    val matchingListeners = remember(onlineListeners, selectedListenerMood, viewModel.currentUserId) {
                        onlineListeners.filter { listener ->
                            val uid = listener.userId.ifBlank { listener.id }
                            uid != viewModel.currentUserId &&
                                !listener.isOwnerAccount() &&
                                (listener.listenerTopics.isEmpty() || selectedListenerMood in listener.listenerTopics)
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.background)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .verticalScroll(rememberScrollState())
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(172.dp)
                            ) {
                                Image(
                                    painter = painterResource(id = R.drawable.sukoon_hero_art_1796368458999),
                                    contentDescription = "Dil Se Sukoon banner",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))
                                            )
                                        )
                                )
                                Row(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(16.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val officialHostPhoto by viewModel.officialHostPhotoBase64.collectAsState()
                                    AvatarBadge(
                                        avatarIndex = 2L,
                                        avatarBase64 = officialHostPhoto,
                                        size = 52.dp,
                                        showOnlineDot = true,
                                        isOnline = true
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Dil Se Sukoon ❤️",
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = strings.dilSeSubtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.9f)
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Pinned Official Host Card at Top
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = Color(0xFF0E7C61).copy(alpha = 0.12f),
                                    border = BorderStroke(1.2.dp, Color(0xFF0E7C61).copy(alpha = 0.55f)),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenAiChat(null) }
                                        .testTag("pinned_official_host_card")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val pinnedHostPhoto by viewModel.officialHostPhotoBase64.collectAsState()
                                        AvatarBadge(
                                            avatarIndex = 2L,
                                            avatarBase64 = pinnedHostPhoto,
                                            size = 48.dp,
                                            showOnlineDot = true,
                                            isOnline = true,
                                            isVip = true
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = OWNER_PUBLIC_DISPLAY_NAME,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF0E7C61)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Surface(
                                                    color = Color(0xFF0E7C61),
                                                    shape = RoundedCornerShape(6.dp)
                                                ) {
                                                    Text(
                                                        text = "PINNED",
                                                        color = Color.White,
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "24x7 Dil Se Sukoon + Live Owner Guidance • First 5 Mins Free",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Default.ChevronRight,
                                            contentDescription = "Open Official Host Chat",
                                            tint = Color(0xFF0E7C61)
                                        )
                                    }
                                }

                                // Mood Filter Chips for Live Listener Matching
                                Text(
                                    text = "1. Kis Baat / Mood par Chat Karni Hai?",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    LISTENER_MOOD_TOPICS.forEach { mood ->
                                        val isSelected = mood == selectedListenerMood
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = { viewModel.selectListenerMood(mood) },
                                            label = {
                                                Text(
                                                    text = mood,
                                                    fontSize = 12.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                                )
                                            },
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .testTag("mood_filter_chip_${mood.hashCode()}")
                                        )
                                    }
                                }

                                // 20-Second Live Matching Card or Glowing Connect CTA
                                if (isSearchingLiveListener) {
                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("live_listener_searching_card")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "⚡ Live Listener Dhundh Rahe Hain...",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                                Surface(
                                                    color = Color(0xFF0E7C61),
                                                    shape = RoundedCornerShape(10.dp)
                                                ) {
                                                    Text(
                                                        text = "0:${liveCountdownSec.toString().padStart(2, '0')}",
                                                        color = Color.White,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 13.sp,
                                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                            LinearProgressIndicator(
                                                progress = { (liveCountdownSec.toFloat() / 20f).coerceIn(0f, 1f) },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(6.dp)
                                                    .clip(RoundedCornerShape(3.dp))
                                            )
                                            Text(
                                                text = "Mood: $selectedListenerMood • 20s me koi join na ho to Official Host / AI auto-connect ho jayega.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                OutlinedButton(
                                                    onClick = { viewModel.cancelLiveListenerSearch() },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp)
                                                        .testTag("cancel_live_search_button"),
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Text("Cancel")
                                                }
                                                Button(
                                                    onClick = {
                                                        viewModel.cancelLiveListenerSearch()
                                                        onOpenAiChat(null)
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(48.dp),
                                                    shape = RoundedCornerShape(12.dp)
                                                ) {
                                                    Text("Open Host/AI", fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = {
                                            if (viewModel.isGuestMode) {
                                                showGuestGoogleDialog = true
                                            } else {
                                                viewModel.startLiveListenerAutoRoute(selectedListenerMood)
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = Color(0xFF0E7C61),
                                            contentColor = Color.White
                                        ),
                                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 5.dp),
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(54.dp)
                                            .testTag("connect_live_listener_button")
                                    ) {
                                        Text(
                                            text = "⚡ Connect Live Sukoon Listener",
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 15.sp
                                        )
                                    }
                                }

                                // Matching Online Listeners Section
                                Text(
                                    text = "Online Matching Listeners (${matchingListeners.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                if (matchingListeners.isEmpty()) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Abhi is mood me koi human listener free nahi dikh raha — upar 'Connect Live Sukoon Listener' dabayein ya Official Host / AI se baat karein ✨",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                } else {
                                    matchingListeners.take(8).forEach { listener ->
                                        val isListenerOnline = listener.effectiveIsOnline() && listener.listenerStatus == "ONLINE"
                                        val ratingLabel = if (listener.ratingCount > 0L) {
                                            "${String.format(Locale.US, "%.1f", listener.computedListenerRating())} ★"
                                        } else {
                                            "New ★"
                                        }
                                        Card(
                                            shape = RoundedCornerShape(14.dp),
                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("online_listener_card_${listener.userId}")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                AvatarBadge(
                                                    avatarIndex = listener.avatarIndex,
                                                    avatarBase64 = listener.avatarBase64,
                                                    size = 44.dp,
                                                    showOnlineDot = true,
                                                    isOnline = isListenerOnline,
                                                    isVip = listener.hasActiveVipFrame()
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "${listener.nickname} • $ratingLabel",
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (listener.listenerTopics.isNotEmpty()) {
                                                            listener.listenerTopics.take(2).joinToString(" • ")
                                                        } else {
                                                            "🌿 All Sukoon Topics"
                                                        },
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.outline,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    if (listener.listenerLanguages.isNotEmpty()) {
                                                        val langLabel = listener.listenerLanguages.joinToString(" • ") { raw ->
                                                            raw.substringAfter(" ").ifBlank { raw }
                                                        }
                                                        Spacer(modifier = Modifier.height(3.dp))
                                                        Surface(
                                                            shape = RoundedCornerShape(8.dp),
                                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                                                        ) {
                                                            Text(
                                                                text = "🗣️ $langLabel",
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                FilledTonalButton(
                                                    onClick = {
                                                        if (viewModel.isGuestMode) {
                                                            showGuestGoogleDialog = true
                                                        } else {
                                                            viewModel.connectWithSelectedListener(
                                                                listenerProfile = listener,
                                                                mood = selectedListenerMood
                                                            ) { target ->
                                                                onOpenPrivateChat(
                                                                    target.chatId,
                                                                    target.friendId,
                                                                    target.friendName,
                                                                    target.friendAvatarIndex,
                                                                    target.friendUniqueId
                                                                )
                                                            }
                                                        }
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier
                                                        .height(48.dp)
                                                        .testTag("connect_listener_btn_${listener.userId}")
                                                ) {
                                                    Text("Chat", fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }

                            }
                        }
                    }
                }

                0 -> {
                    // Tab 0: Meri Chats (Direct Google Sign-In Gate for Guests; Swipe Right for Story Camera & Gallery + 24h Stories + Search + Requests + Friends + Banner Ad)
                    if (viewModel.isGuestMode) {
                        GuestGoogleCenteredGate()
                    } else {
                    var storySwipeDragPx by remember { mutableFloatStateOf(0f) }
                    val animatedSwipeOffset by animateFloatAsState(
                        targetValue = storySwipeDragPx,
                        label = "meriChatsStorySwipeOffset"
                    )
                    val storySwipeNestedScroll = remember {
                        object : NestedScrollConnection {
                            override fun onPostScroll(
                                consumed: Offset,
                                available: Offset,
                                source: NestedScrollSource
                            ): Offset {
                                if (source == NestedScrollSource.UserInput && !showStoryCreator && !showSwipeCamera) {
                                    if (available.x > 0f || storySwipeDragPx > 0f) {
                                        val next = (storySwipeDragPx + available.x).coerceIn(0f, 320f)
                                        if (next > 0f) {
                                            storySwipeDragPx = next
                                            return Offset(x = available.x, y = 0f)
                                        }
                                    }
                                }
                                return Offset.Zero
                            }

                            override suspend fun onPreFling(available: Velocity): Velocity {
                                if (storySwipeDragPx > 0f) {
                                    if (storySwipeDragPx >= 110f || available.x > 700f) {
                                        storySwipeDragPx = 0f
                                        showSwipeCamera = true
                                    } else {
                                        storySwipeDragPx = 0f
                                    }
                                }
                                return Velocity.Zero
                            }
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("meri_chats_swipe_container")
                            .nestedScroll(storySwipeNestedScroll)
                            .pointerInput(showStoryCreator, showSwipeCamera) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        storySwipeDragPx = 0f
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        if (!showStoryCreator && !showSwipeCamera && (dragAmount > 0f || storySwipeDragPx > 0f)) {
                                            val next = (storySwipeDragPx + dragAmount).coerceIn(0f, 320f)
                                            if (next > 0f) {
                                                change.consume()
                                                storySwipeDragPx = next
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        if (storySwipeDragPx >= 110f) {
                                            storySwipeDragPx = 0f
                                            showSwipeCamera = true
                                        } else {
                                            storySwipeDragPx = 0f
                                        }
                                    },
                                    onDragCancel = {
                                        storySwipeDragPx = 0f
                                    }
                                )
                            }
                    ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = animatedSwipeOffset * 0.45f
                            }
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            StoriesBar(
                                myProfile = myProfile,
                                storyGroups = storyGroups,
                                onAddStoryClick = { showSwipeCamera = true },
                                onOpenStoryGroup = { idx -> viewerInitialGroupIndex = idx },
                                currentUserId = viewModel.currentUserId,
                                onLoadMoreStories = { viewModel.loadMoreStories() }
                            )

                            Spacer(modifier = Modifier.height(12.dp))

                            OutlinedTextField(
                            value = searchIdQuery,
                            onValueChange = {
                                searchIdQuery = it
                                if (it.isBlank()) {
                                    hasExecutedSearch = false
                                    viewModel.clearSearchResults()
                                }
                            },
                            placeholder = { Text(strings.searchPlaceholder, maxLines = 1) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (searchIdQuery.isNotEmpty() && !isSearching) {
                                        IconButton(
                                            onClick = {
                                                searchIdQuery = ""
                                                hasExecutedSearch = false
                                                viewModel.clearSearchResults()
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Clear search",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    if (isSearching) {
                                        CircularProgressIndicator(
                                            modifier = Modifier
                                                .padding(end = 12.dp)
                                                .size(20.dp),
                                            strokeWidth = 2.dp
                                        )
                                    } else {
                                        TextButton(
                                            onClick = {
                                                if (searchIdQuery.isNotBlank()) {
                                                    hasExecutedSearch = true
                                                    viewModel.searchUsers(searchIdQuery)
                                                }
                                            },
                                            modifier = Modifier.testTag("search_unique_id_button")
                                        ) {
                                            Text(strings.findLabel, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            },
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (searchIdQuery.isNotBlank()) {
                                        hasExecutedSearch = true
                                        viewModel.searchUsers(searchIdQuery)
                                    }
                                }
                            ),
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_unique_id_input")
                        )

                        if (!searchErrorMsg.isNullOrBlank()) {
                            Text(
                                text = searchErrorMsg.orEmpty(),
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        when (val state = privateChatsState) {
                            is UiState.Loading -> {
                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            is UiState.Error -> {
                                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                                    Text(
                                        text = state.message,
                                        color = MaterialTheme.colorScheme.error,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            is UiState.Success -> {
                                val visibleChats = state.data.filter { chat ->
                                    val friendId = if (chat.user1Id == viewModel.currentUserId) chat.user2Id else chat.user1Id
                                    friendId !in blockedIds
                                }
                                val filteredSearchUsers = searchResults.filter {
                                    it.userId !in blockedIds && !it.isOwnerAccount()
                                }

                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    if (hasExecutedSearch && searchIdQuery.isNotBlank()) {
                                        item {
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("search_results_section_box")
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth(),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Text(
                                                            text = "Search Results (${filteredSearchUsers.size})",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.primary
                                                        )
                                                        TextButton(
                                                            onClick = {
                                                                searchIdQuery = ""
                                                                hasExecutedSearch = false
                                                                viewModel.clearSearchResults()
                                                            },
                                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                                        ) {
                                                            Text("Clear", fontSize = 12.sp)
                                                        }
                                                    }
                                                    if (isSearching && filteredSearchUsers.isEmpty()) {
                                                        Row(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(vertical = 8.dp),
                                                            horizontalArrangement = Arrangement.Center,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                                            Spacer(modifier = Modifier.width(8.dp))
                                                            Text(
                                                                text = "Users dhoondhe ja rahe hain...",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.outline
                                                            )
                                                        }
                                                    } else if (filteredSearchUsers.isEmpty()) {
                                                        Text(
                                                            text = "Koi dost '${searchIdQuery.trim()}' naam ya username ke saath nahi mila.",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.outline
                                                        )
                                                    } else {
                                                        filteredSearchUsers.forEach { foundUser ->
                                                            val (connStatus, connReq) = viewModel.connectionStateFor(foundUser.userId)
                                                            UserSearchResultRow(
                                                                user = foundUser,
                                                                isSelf = foundUser.userId == viewModel.currentUserId,
                                                                connectionStatus = connStatus,
                                                                onRowClick = { searchResultUser = foundUser },
                                                                onFollowClick = {
                                                                    if (viewModel.isGuestMode) {
                                                                        showGuestGoogleDialog = true
                                                                    } else {
                                                                        viewModel.sendFollowRequest(foundUser)
                                                                    }
                                                                },
                                                                onCancelRequestClick = {
                                                                    connReq?.let { viewModel.declineOrCancelRequest(it.id) }
                                                                },
                                                                onAcceptRequestClick = {
                                                                    if (connReq != null) {
                                                                        viewModel.acceptFollowRequest(connReq) { chatId ->
                                                                            onOpenPrivateChat(
                                                                                chatId,
                                                                                foundUser.userId,
                                                                                foundUser.nickname,
                                                                                foundUser.avatarIndex,
                                                                                foundUser.uniqueId
                                                                            )
                                                                        }
                                                                    }
                                                                },
                                                                onOpenChatClick = {
                                                                    viewModel.startPrivateChatWith(foundUser) { chatId ->
                                                                        onOpenPrivateChat(
                                                                            chatId,
                                                                            foundUser.userId,
                                                                            foundUser.nickname,
                                                                            foundUser.avatarIndex,
                                                                            foundUser.uniqueId
                                                                        )
                                                                    }
                                                                }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    item {
                                        Surface(
                                            shape = RoundedCornerShape(16.dp),
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("chat_requests_section_box")
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = strings.chatRequestsTitle,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary
                                                    )
                                                    Surface(
                                                        shape = RoundedCornerShape(8.dp),
                                                        color = MaterialTheme.colorScheme.primaryContainer
                                                    ) {
                                                        Text(
                                                            text = "${incomingRequests.size}",
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                                        )
                                                    }
                                                }
                                                if (incomingRequests.isEmpty()) {
                                                    Text(
                                                        text = "Abhi koi nayi Chat Request nahi hai.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.outline
                                                    )
                                                } else {
                                                    incomingRequests.forEach { req ->
                                                        IncomingRequestCard(
                                                            req = req,
                                                            onAccept = {
                                                                viewModel.acceptFollowRequest(req) { chatId ->
                                                                    onOpenPrivateChat(
                                                                        chatId,
                                                                        req.requesterId,
                                                                        req.requesterName,
                                                                        req.requesterAvatarIndex,
                                                                        req.requesterUniqueId
                                                                    )
                                                                }
                                                            },
                                                            onDecline = { viewModel.declineOrCancelRequest(req.id) },
                                                            onBlock = { viewModel.blockUser(req.requesterId) }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    if (sentRequests.isNotEmpty()) {
                                        item {
                                            Text(
                                                text = "Sent Requests (${sentRequests.size})",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.outline,
                                                modifier = Modifier.padding(top = 4.dp)
                                            )
                                        }
                                        items(sentRequests, key = { "out_${it.id}" }) { req ->
                                            SentRequestCard(
                                                req = req,
                                                onCancel = { viewModel.declineOrCancelRequest(req.id) }
                                            )
                                        }
                                    }

                                    item {
                                        Text(
                                            text = strings.meriChatsFriendsTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }

                                    if (visibleChats.isEmpty()) {
                                        item {
                                            Surface(
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    modifier = Modifier.padding(24.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.ChatBubbleOutline,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(48.dp),
                                                        tint = MaterialTheme.colorScheme.outline
                                                    )
                                                    Spacer(modifier = Modifier.height(10.dp))
                                                    Text(
                                                        text = "Personal chat ke liye Follow / Chat Request bhejein aur samne wale ke Accept karne ka intezaar karein.\nGupShup Room ya Name / Username se naye dost dhoondhein!",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.outline,
                                                        textAlign = TextAlign.Center
                                                    )
                                                }
                                            }
                                        }
                                    } else {
                                        items(visibleChats, key = { it.id }) { chat ->
                                            val isUnread = chat.id in unreadChatIds
                                            PrivateChatRow(
                                                chat = chat,
                                                myUid = viewModel.currentUserId,
                                                isUnread = isUnread,
                                                cachedFriendProfile = friendProfiles[
                                                    if (chat.user1Id == viewModel.currentUserId) chat.user2Id else chat.user1Id
                                                ],
                                                onLoadFriendStatus = { fid ->
                                                    if (!friendProfiles.containsKey(fid)) {
                                                        viewModel.fetchUserProfile(fid) { loaded ->
                                                            friendProfiles[fid] = loaded
                                                        }
                                                    }
                                                },
                                                onClick = { fid, fName, fAvatar, fUnique ->
                                                    viewModel.markChatRead(chat.id)
                                                    onOpenPrivateChat(chat.id, fid, fName, fAvatar, fUnique)
                                                },
                                                onUnfollow = { fid, fName ->
                                                    confirmActionDialog = "Kya aap $fName ko Unfollow / Remove karna chahte hain? Unke saath personal chat band ho jayegi." to {
                                                        viewModel.unfollowFriend(chat.id)
                                                    }
                                                },
                                                onDeleteConversation = { fName ->
                                                    confirmActionDialog = "Kya aap $fName ke saath poori conversation permanently delete karna chahte hain?" to {
                                                        viewModel.deletePrivateConversation(chat.id)
                                                    }
                                                },
                                                onBlock = { fid, fName ->
                                                    confirmActionDialog = "Kya aap $fName ko Block karna chahte hain?" to {
                                                        viewModel.blockUser(fid)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }
                    }
                    if (animatedSwipeOffset > 8f) {
                        val progress = (animatedSwipeOffset / 110f).coerceIn(0f, 1f)
                        Surface(
                            color = MaterialTheme.colorScheme.primary,
                            shape = CircleShape,
                            shadowElevation = 6.dp,
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 12.dp)
                                .graphicsLayer {
                                    alpha = progress
                                    scaleX = 0.7f + 0.3f * progress
                                    scaleY = 0.7f + 0.3f * progress
                                    translationX = (animatedSwipeOffset * 0.25f) - 16f
                                }
                        ) {
                            Box(
                                modifier = Modifier.padding(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CameraAlt,
                                    contentDescription = "Open Story Camera",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(26.dp)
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

@Composable
private fun IncomingLiveListenerBanner(
    request: LiveListenerRequest,
    onAccept: () -> Unit
) {
    Surface(
        color = Color(0xFF0E7C61).copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color(0xFF0E7C61).copy(alpha = 0.55f)),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag("incoming_live_listener_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarBadge(
                avatarIndex = request.requesterAvatarIndex,
                avatarBase64 = request.requesterAvatarBase64,
                size = 40.dp,
                showOnlineDot = true,
                isOnline = true
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "🎧 Live Sukoon Request!",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0E7C61)
                )
                Text(
                    text = "${request.requesterName} • ${request.mood}",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0E7C61),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(48.dp)
                    .testTag("accept_live_listener_request_btn")
            ) {
                Text("✓ Accept & Reply", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun IncomingRequestCard(
    req: ChatRequest,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onBlock: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AvatarBadge(avatarIndex = req.requesterAvatarIndex, size = 44.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = req.requesterName,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${req.requesterUniqueId} • Wants to connect with you",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAccept,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Accept", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onDecline,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Reject")
                }
                TextButton(onClick = onBlock) {
                    Text("Block", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun SentRequestCard(
    req: ChatRequest,
    onCancel: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarBadge(avatarIndex = req.receiverAvatarIndex, size = 40.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = req.receiverName, fontWeight = FontWeight.SemiBold)
                Text(
                    text = "${req.receiverUniqueId} • Request Pending",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            TextButton(onClick = onCancel) {
                Text("Cancel", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun PrivateChatRow(
    chat: PrivateChat,
    myUid: String,
    isUnread: Boolean,
    cachedFriendProfile: UserPublicProfile?,
    onLoadFriendStatus: (String) -> Unit,
    onClick: (String, String, Long, String) -> Unit,
    onUnfollow: (String, String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onBlock: (String, String) -> Unit
) {
    val isUser1 = chat.user1Id == myUid
    val friendId = if (isUser1) chat.user2Id else chat.user1Id
    val friendName = cachedFriendProfile?.nickname ?: if (isUser1) chat.user2Name else chat.user1Name
    val friendAvatar = cachedFriendProfile?.avatarIndex ?: if (isUser1) chat.user2AvatarIndex else chat.user1AvatarIndex
    val friendUniqueId = if (isUser1) chat.user2UniqueId else chat.user1UniqueId
    val showOnlineDot = cachedFriendProfile?.showOnlineStatus == true
    val isOnline = cachedFriendProfile?.effectiveIsOnline() == true
    var showRowMenu by remember { mutableStateOf(false) }

    LaunchedEffect(friendId) {
        onLoadFriendStatus(friendId)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("private_chat_card_$friendId")
            .clickable { onClick(friendId, friendName, friendAvatar, friendUniqueId) },
        shape = RoundedCornerShape(16.dp),
        border = if (isUnread) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (isUnread) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Row(
            modifier = Modifier
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarBadge(
                avatarIndex = friendAvatar,
                avatarBase64 = cachedFriendProfile?.avatarBase64,
                size = 48.dp,
                showOnlineDot = showOnlineDot,
                isOnline = isOnline,
                isVip = cachedFriendProfile?.hasActiveVipFrame() == true
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = friendName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = friendUniqueId,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isUnread) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                    Text(
                        text = chat.lastMessage,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = if (isUnread) FontWeight.Bold else FontWeight.Normal,
                        color = if (isUnread) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box {
                IconButton(onClick = { showRowMenu = true }) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Friend options")
                }
                DropdownMenu(
                    expanded = showRowMenu,
                    onDismissRequest = { showRowMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Unfollow / Remove Friend") },
                        onClick = {
                            showRowMenu = false
                            onUnfollow(friendId, friendName)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Delete Conversation") },
                        onClick = {
                            showRowMenu = false
                            onDeleteConversation(friendName)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Block User", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            showRowMenu = false
                            onBlock(friendId, friendName)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun UserSearchResultRow(
    user: UserPublicProfile,
    isSelf: Boolean,
    connectionStatus: ConnectionStatus,
    onRowClick: () -> Unit,
    onFollowClick: () -> Unit,
    onCancelRequestClick: () -> Unit,
    onAcceptRequestClick: () -> Unit,
    onOpenChatClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search_result_card_${user.userId}")
            .clickable(onClick = onRowClick)
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarBadge(
                avatarIndex = user.avatarIndex,
                avatarBase64 = user.avatarBase64,
                size = 44.dp,
                showOnlineDot = user.showOnlineStatus,
                isOnline = user.effectiveIsOnline(),
                isVip = user.hasActiveVipFrame()
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.nickname,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = user.uniqueId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            if (isSelf) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = "You",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                when (connectionStatus) {
                    ConnectionStatus.NONE -> {
                        Button(
                            onClick = onFollowClick,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("search_result_follow_${user.userId}")
                        ) {
                            Text("Follow", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    ConnectionStatus.PENDING_SENT -> {
                        OutlinedButton(
                            onClick = onCancelRequestClick,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("search_result_requested_${user.userId}")
                        ) {
                            Text("Requested", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    ConnectionStatus.PENDING_RECEIVED -> {
                        Button(
                            onClick = onAcceptRequestClick,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("search_result_accept_${user.userId}")
                        ) {
                            Text("Accept", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    ConnectionStatus.ACCEPTED -> {
                        FilledTonalButton(
                            onClick = onOpenChatClick,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("search_result_chat_${user.userId}")
                        ) {
                            Text("Chat", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
