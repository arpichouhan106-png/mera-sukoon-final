package com.example.ui.home

import android.app.Activity
import android.net.Uri
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import com.example.data.listenerTopicMatches
import com.example.data.LiveListenerRequest
import com.example.data.PUBLIC_CHAT_ROOMS
import com.example.data.PrivateChat
import com.example.data.UiState
import com.example.data.UserPublicProfile
import com.example.data.ANONYMOUS_LISTENER_SESSION_NAME
import com.example.data.ANONYMOUS_SESSION_HANDLE
import com.example.data.ANONYMOUS_USER_SESSION_NAME
import com.example.data.appStringsFor
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.BannerAdView
import com.example.ui.components.AvatarBadge
import com.example.ui.components.FoundingVipBadge
import com.example.ui.components.GuestGoogleCenteredGate
import com.example.ui.components.GuestGoogleGateDialog
import com.example.ui.components.SundayVipWinnerBadge
import com.example.ui.confessions.DilKiBaatTab
import com.example.ui.profile.FullHdDpViewerDialog
import com.example.ui.reels.ReelsFeedView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.stories.AuthorStoryGroup
import com.example.ui.stories.MeraSukoonProCamera
import com.example.ui.stories.StoriesBar
import com.example.ui.stories.StoryViewerDialog
import com.example.ui.stories.groupStoriesByAuthor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    onOpenNotifications: () -> Unit = {},
    onOpenReelUpload: () -> Unit = {},
    onOpenCreatorProfile: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val strings = com.example.data.LocalAppStrings.current

    // Tab 0: Meri Chats | Tab 1: Dil Ki Baat | Tab 2: Dil Se Sukoon | Tab 3: GupShup Room | Tab 4: Reels
    var selectedTab by remember { mutableIntStateOf(0) }
    var isScreenResumed by remember { mutableStateOf(true) }
    var lastBackPressTime by remember { mutableLongStateOf(0L) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    LaunchedEffect(Unit) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            val prefs = com.example.data.ThemePreferences(context)
            if (!com.example.notifications.SukoonNotificationHelper.hasNotificationPermission(context) &&
                !prefs.hasPromptedNotifications()
            ) {
                prefs.markPromptedNotifications()
                notifPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            selectedTab = requestedTab.coerceIn(0, 4)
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
    val isRefreshingHome by viewModel.isRefreshingHome.collectAsState()
    val unreadChatIds by viewModel.unreadChatIds.collectAsState()
    val unfollowedPairIds by viewModel.unfollowedPairIds.collectAsState()

    val sukoonHideMyId by viewModel.sukoonHideMyId.collectAsState()
    val selectedListenerMood by viewModel.selectedListenerMood.collectAsState()
    val isSearchingLiveListener by viewModel.isSearchingLiveListener.collectAsState()
    val liveCountdownSec by viewModel.liveCountdownSec.collectAsState()
    val matchedNavTarget by viewModel.matchedListenerNavigation.collectAsState()
    val fallbackHostAiStyle by viewModel.fallbackToHostAiSignal.collectAsState()
    val followingIds by viewModel.acceptedFollowerIds.collectAsState()
    val pendingFollowIds by viewModel.pendingFollowUserIds.collectAsState()
    val connectedFriendChats by viewModel.connectedFriendChats.collectAsState()
    val myReelUploadsUsed by viewModel.myReelUploadsLast24h.collectAsState()
    val isPrivateAccount by viewModel.isPrivateAccount.collectAsState()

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
    var showStoryArchive by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBannerMessage()
        }
    }

    val activeStoriesState by viewModel.activeStories.collectAsState()
    var showProCamera by remember { mutableStateOf(false) }
    var cameraInitialMode by remember { mutableStateOf(com.example.ui.stories.ProCameraMode.STORY) }
    var pendingIncomingMedia by remember { mutableStateOf<Pair<String, Uri>?>(null) }
    var viewerInitialGroupIndex by remember { mutableStateOf<Int?>(null) }

    val storyGalleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri).orEmpty()
            val mediaType = if (mime.startsWith("video/")) "VIDEO" else "PHOTO"
            pendingIncomingMedia = mediaType to uri
            cameraInitialMode = com.example.ui.stories.ProCameraMode.STORY
            showProCamera = true
        }
    }

    LaunchedEffect(incomingSharedMedia) {
        if (incomingSharedMedia != null) {
            if (com.example.data.AppFeatureFlags.ENABLE_STORY || com.example.data.AppFeatureFlags.ENABLE_IN_APP_CAMERA) {
                pendingIncomingMedia = incomingSharedMedia
                cameraInitialMode = com.example.ui.stories.ProCameraMode.STORY
                showProCamera = true
            }
            onConsumeIncomingSharedMedia()
        }
    }

    LaunchedEffect(showProCamera) {
        if (showProCamera) {
            viewModel.refreshMyReelUploadsQuota()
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
        val stripped = trimmed.removePrefix("@").removePrefix("#").trim()
        if (stripped.isEmpty()) {
            hasExecutedSearch = false
            viewModel.clearSearchResults()
        } else {
            kotlinx.coroutines.delay(280L)
            hasExecutedSearch = true
            viewModel.searchUsers(trimmed)
        }
    }

    val friendProfiles = remember(context) {
        mutableStateMapOf<String, UserPublicProfile?>()
    }
    LaunchedEffect(context) {
        val cached = withContext(Dispatchers.IO) {
            com.example.data.FriendProfileCache.getAllProfiles(context)
        }
        cached.forEach { (k, v) ->
            if (!friendProfiles.containsKey(k)) {
                friendProfiles[k] = v
            }
        }
    }
    val refreshedFriendIds = remember { mutableSetOf<String>() }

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
                    Text(com.example.data.LocalAppStrings.current.cancelLabel)
                }
            }
        )
    }

    val storyGroups by produceState<List<AuthorStoryGroup>>(
        initialValue = emptyList(),
        activeStoriesState,
        blockedIds,
        viewModel.currentUserId
    ) {
        val rawStories = (activeStoriesState as? UiState.Success)?.data.orEmpty()
        value = withContext(Dispatchers.Default) {
            val visibleStories = rawStories.filter { it.authorId !in blockedIds }
            groupStoriesByAuthor(visibleStories, viewModel.currentUserId)
        }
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

    if (showProCamera && (com.example.data.AppFeatureFlags.ENABLE_IN_APP_CAMERA || pendingIncomingMedia != null)) {
        MeraSukoonProCamera(
            initialCameraMode = cameraInitialMode,
            remainingPostsToday = viewModel.remainingDailyPostsAndStories(),
            acceptedChats = acceptedChats,
            currentUserId = viewModel.currentUserId,
            availableFriends = availableMentionFriends,
            initialEditorMedia = pendingIncomingMedia,
            onSearchUsers = { q -> viewModel.searchMentionableUsers(q) },
            onPostRichStory = { request, bypassQuota, onNeedAd, onDone ->
                viewModel.postRichStory(
                    storyType = request.storyType,
                    imageBase64 = request.imageBase64,
                    imageUrl = request.imageUrl,
                    isAiGenerated = request.isAiGenerated,
                    aiStyleName = request.aiStyleName,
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
                    saveToArchive = request.saveToArchive,
                    closeFriendsOnly = request.closeFriendsOnly,
                    hiddenFromUserIds = request.hiddenFromUserIds,
                    allowReplies = request.allowReplies,
                    allowShareToStory = request.allowShareToStory,
                    allowShareAsMessage = request.allowShareAsMessage,
                    overlayTextScale = request.overlayTextScale,
                    overlayTextRotation = request.overlayTextRotation,
                    overlayTextBgBox = request.overlayTextBgBox,
                    overlayTextAlign = request.overlayTextAlign,
                    overlayStickersJson = request.overlayStickersJson,
                    drawStrokesJson = request.drawStrokesJson,
                    captureMode = request.captureMode,
                    bypassDailyQuota = bypassQuota,
                    onNeedRewardAd = onNeedAd,
                    onPosted = {
                        pendingIncomingMedia = null
                        onDone()
                    }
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
            onOpenLiveMode = {
                showProCamera = false
                pendingIncomingMedia = null
                selectedTab = 2
            },
            reelUploadsUsedToday = myReelUploadsUsed,
            onCheckDuplicateReelHash = { hash -> viewModel.checkDuplicateReelHash(hash) },
            onPublishReel = { videoUrl, thumbUrl, cap, durSec, hash, hashtags, cat, aud, isAi, copyOk, hq, hideCounts, onRes ->
                viewModel.publishReel(
                    videoUrl = videoUrl,
                    thumbnailUrl = thumbUrl,
                    caption = cap,
                    durationSeconds = durSec,
                    fileHash = hash,
                    hashtags = hashtags,
                    category = cat,
                    audience = aud,
                    isAiGenerated = isAi,
                    copyrightConfirmed = copyOk,
                    highQualityUpload = hq,
                    hideLikeShareCounts = hideCounts,
                    onResult = onRes
                )
            },
            onReelPublished = {
                showProCamera = false
                pendingIncomingMedia = null
                selectedTab = 4
            },
            isPrivateAccount = isPrivateAccount,
            onPublishMediaPost = { mType, cap, imgB64, vidB64, vidDur, mediaUrl, scale, offsetX, offsetY, music, onRes ->
                viewModel.postMediaPost(
                    mediaType = mType,
                    caption = cap,
                    imageBase64 = imgB64,
                    videoBase64 = vidB64,
                    videoDurationMs = vidDur,
                    mediaUrl = mediaUrl,
                    scale = scale,
                    offsetX = offsetX,
                    offsetY = offsetY,
                    musicTitle = music?.title,
                    musicArtist = music?.artist,
                    musicCoverUrl = music?.coverUrl,
                    musicUrl = music?.streamUrl,
                    musicAudioBase64 = music?.audioBase64,
                    musicStartMs = music?.startMs ?: 0L,
                    musicDurationMs = music?.durationMs ?: 0L,
                    musicShowLyrics = music?.showLyrics ?: false,
                    musicLyricsText = music?.lyricsText,
                    musicFontStyle = music?.fontStyle ?: "POETIC_ITALIC",
                    onResult = onRes
                )
            },
            onMediaPostPublished = {
                showProCamera = false
                pendingIncomingMedia = null
                selectedTab = 1
            },
            onDismiss = {
                showProCamera = false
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
            onUpdateStoryOverlays = { storyId, cap, ovText, align, bgBox ->
                viewModel.updateStoryOverlays(storyId, cap, ovText, align, bgBox)
            },
            onIncrementReplyCount = { storyId -> viewModel.incrementStoryReplyCount(storyId) },
            onIncrementShareCount = { storyId -> viewModel.incrementStoryShareCount(storyId) },
            onClose = { viewerInitialGroupIndex = null }
        )
    }

    if (showStoryArchive) {
        com.example.ui.stories.StoryArchiveAndHighlightsScreen(
            ownerUid = viewModel.currentUserId,
            firestore = viewModel.firestoreForMedia(),
            onDismiss = { showStoryArchive = false }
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
            if (selectedTab != 4) {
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
                    if (!viewModel.isGuestMode && (com.example.data.AppFeatureFlags.ENABLE_REELS || com.example.data.AppFeatureFlags.ENABLE_STORY)) {
                        IconButton(
                            onClick = onOpenReelUpload,
                            modifier = Modifier.testTag("home_top_create_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddCircleOutline,
                                contentDescription = "Create Reel or Story"
                            )
                        }
                    }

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
            }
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
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp,
                    shadowElevation = 4.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .height(56.dp)
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val chatsBadgeCount = incomingRequests.size + unreadChatIds.size
                        CompactBottomNavItem(
                            selected = selectedTab == 4,
                            onClick = { selectedTab = 4 },
                            icon = Icons.Default.VideoLibrary,
                            label = strings.tabReels,
                            testTag = "tab_reels",
                            modifier = Modifier.weight(1f)
                        )
                        CompactBottomNavItem(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            icon = Icons.Default.People,
                            label = strings.tabChat,
                            badgeCount = chatsBadgeCount,
                            testTag = "tab_meri_chats",
                            modifier = Modifier.weight(1f)
                        )
                        CompactBottomNavItem(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            icon = Icons.Default.AutoAwesome,
                            label = strings.tabDilKiBaat,
                            testTag = "tab_dil_ki_baat",
                            modifier = Modifier.weight(1f)
                        )
                        CompactBottomNavItem(
                            selected = selectedTab == 2,
                            onClick = { selectedTab = 2 },
                            icon = Icons.Default.Favorite,
                            label = strings.tabDilSeSukoon,
                            testTag = "tab_dil_se_saathi",
                            modifier = Modifier.weight(1f)
                        )
                        CompactBottomNavItem(
                            selected = selectedTab == 3,
                            onClick = { selectedTab = 3 },
                            icon = Icons.Default.Forum,
                            label = strings.tabGupShup,
                            testTag = "tab_chat_rooms",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    ) { padding ->
        if (selectedTab == 4) {
            val liveReels by viewModel.liveReels.collectAsState()
            val hasCompletedInitialReelServerSync by viewModel.hasCompletedInitialReelServerSync.collectAsState()
            val myLikedReelIds by viewModel.myLikedReelIds.collectAsState()
            val confessionsState by viewModel.confessions.collectAsState()
            val postsForSearch = remember(confessionsState) {
                (confessionsState as? UiState.Success)?.data
                    ?.filter { it.isMediaPost() && it.isLive() }
                    .orEmpty()
            }
            LaunchedEffect(liveReels.map { it.id }) {
                if (liveReels.isNotEmpty()) {
                    viewModel.refreshLikedReelIds(liveReels)
                }
            }
            ReelsFeedView(
                reels = liveReels,
                likedReelIds = myLikedReelIds,
                hasCompletedInitialServerSync = hasCompletedInitialReelServerSync,
                isOwner = viewModel.isOwner,
                isGuestMode = viewModel.isGuestMode,
                currentUserId = viewModel.currentUserId,
                followingIds = followingIds,
                pendingFollowIds = pendingFollowIds,
                friendIds = followingIds,
                connectedFriendChats = connectedFriendChats,
                friendProfiles = friendProfiles,
                onOpenUpload = {
                    if (viewModel.isGuestMode) {
                        showGuestGoogleDialog = true
                    } else if (com.example.data.AppFeatureFlags.ENABLE_IN_APP_CAMERA) {
                        cameraInitialMode = com.example.ui.stories.ProCameraMode.REEL
                        showProCamera = true
                    } else {
                        onOpenReelUpload()
                    }
                },
                onOpenStoryCamera = {
                    if (com.example.data.AppFeatureFlags.ENABLE_IN_APP_CAMERA) {
                        cameraInitialMode = com.example.ui.stories.ProCameraMode.STORY
                        showProCamera = true
                    } else if (com.example.data.AppFeatureFlags.ENABLE_REELS || com.example.data.AppFeatureFlags.ENABLE_STORY) {
                        onOpenReelUpload()
                    }
                },
                onOpenCreatorProfile = onOpenCreatorProfile,
                onOpenAdminReview = onOpenHostPanel,
                onToggleLike = { reel -> viewModel.toggleReelLike(reel) },
                onToggleFollowCreator = { reel -> viewModel.toggleFollowCreatorFromReel(reel) },
                observeComments = { reelId -> viewModel.observeReelComments(reelId) },
                onPostComment = { reelId, text, hideId, onDone -> viewModel.postReelComment(reelId, text, hideId, onDone) },
                onShareToFriend = { reel, chat, onDone -> viewModel.shareReelToFriend(reel, chat, onDone) },
                onExternalShare = { reel -> viewModel.incrementReelShareCount(reel.id) },
                onDeleteReel = { reel -> viewModel.deleteOwnReel(reel) },
                onSubmitReport = { reelId, reason, note -> viewModel.reportReel(reelId, reason, note) },
                onLoadFriendProfile = { fid ->
                    if (refreshedFriendIds.add(fid)) {
                        viewModel.fetchUserProfile(fid) { loaded ->
                            if (loaded != null) {
                                com.example.data.FriendProfileCache.putFromProfile(context, fid, loaded)
                                friendProfiles[fid] = loaded
                            } else if (!friendProfiles.containsKey(fid)) {
                                friendProfiles[fid] = null
                            }
                        }
                    }
                },
                onLoadMoreReels = { viewModel.loadMoreReels() },
                postsForSearch = postsForSearch,
                searchUserResults = searchResults,
                onSearchUsersQuery = { q ->
                    if (q.isBlank()) viewModel.clearSearchResults() else viewModel.searchUsers(q)
                },
                onToggleFollowUser = { u ->
                    viewModel.toggleFollowCreatorFromReel(
                        com.example.data.ReelItem(
                            creatorId = u.userId.ifBlank { u.id },
                            creatorName = u.nickname,
                            creatorUniqueId = u.uniqueId,
                            creatorAvatarIndex = u.avatarIndex,
                            creatorAvatarBase64 = u.avatarBase64
                        )
                    )
                },
                onRequireGoogleLogin = { showGuestGoogleDialog = true },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(bottom = padding.calculateBottomPadding())
            )
            return@Scaffold
        }
        PullToRefreshBox(
            isRefreshing = isRefreshingHome,
            onRefresh = { viewModel.refreshHomeFeed() },
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .testTag("home_pull_to_refresh")
        ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (!viewModel.isGuestMode && myProfile?.listenerMode == true) {
                val waitingListenerRequests by viewModel.waitingListenerRequests.collectAsState()
                if (waitingListenerRequests.isNotEmpty()) {
                    val topLiveReq = waitingListenerRequests.first()
                    IncomingLiveListenerBanner(
                        request = topLiveReq,
                        onAccept = { viewModel.acceptIncomingLiveRequest(topLiveReq) }
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (selectedTab) {
                3 -> {
                    // Tab 3: Centered Single Live Public Room ('GupShup Room') with Sukoon wallpaper & Banner Ad
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_sukoon_wallpaper_1797791057849),
                            contentDescription = "GupShup background",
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
                                                Color.Black.copy(alpha = 0.36f),
                                                Color.Black.copy(alpha = 0.56f)
                                            )
                                        } else {
                                            listOf(
                                                Color(0xFFF6FBF9).copy(alpha = 0.14f),
                                                Color(0xFFF6FBF9).copy(alpha = 0.30f)
                                            )
                                        }
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.SpaceBetween,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            BannerAdView(modifier = Modifier.fillMaxWidth().testTag("gupshup_tab_banner_ad"))

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center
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
                                        shape = RoundedCornerShape(24.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.surface.copy(
                                                alpha = if (isDarkTheme) 0.88f else 0.94f
                                            )
                                        ),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
                                    ) {
                                        Column(modifier = Modifier.padding(20.dp)) {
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
                                            Spacer(modifier = Modifier.height(16.dp))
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
                }

                1 -> {
                    // Tab 1: Dil Ki Baat (Anonymous Confession Wall)
                    DilKiBaatTab(viewModel = viewModel)
                }

                2 -> {
                    // Tab 2: Dil Se Sukoon ❤️ (Soothing Sukoon wallpaper, 24x7 Live status, 6 clean English topics, Connect Live CTA)
                    val onlineListeners by viewModel.onlineListeners.collectAsState()
                    val matchingListeners = remember(onlineListeners, selectedListenerMood, viewModel.currentUserId) {
                        onlineListeners.filter { listener ->
                            val uid = listener.userId.ifBlank { listener.id }
                            uid != viewModel.currentUserId &&
                                !listener.isOwnerAccount() &&
                                listenerTopicMatches(selectedListenerMood, listener.listenerTopics)
                        }
                    }

                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            painter = painterResource(id = R.drawable.img_sukoon_wallpaper_1797791057849),
                            contentDescription = "Dil Se Sukoon peaceful background",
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
                                                Color.Black.copy(alpha = 0.36f),
                                                Color.Black.copy(alpha = 0.56f)
                                            )
                                        } else {
                                            listOf(
                                                Color(0xFFF6FBF9).copy(alpha = 0.14f),
                                                Color(0xFFF6FBF9).copy(alpha = 0.30f)
                                            )
                                        }
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            // Two-Way Privacy Toggle (Show My ID vs Hide My ID) for both Users & Listeners
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (isDarkTheme) Color(0xFF102A24).copy(alpha = 0.90f)
                                else Color.White.copy(alpha = 0.92f),
                                border = BorderStroke(
                                    1.dp,
                                    if (sukoonHideMyId) Color(0xFF6A1B9A).copy(alpha = 0.55f)
                                    else Color(0xFF0E7C61).copy(alpha = 0.40f)
                                ),
                                shadowElevation = 2.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sukoon_privacy_toggle_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            onClick = {
                                                if (sukoonHideMyId) viewModel.setSukoonHideMyId(false)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (!sukoonHideMyId) Color(0xFF0E7C61)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("sukoon_privacy_show_id")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "👤 Show My ID",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (!sukoonHideMyId) Color.White
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Surface(
                                            onClick = {
                                                if (!sukoonHideMyId) viewModel.setSukoonHideMyId(true)
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (sukoonHideMyId) Color(0xFF6A1B9A)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                                .testTag("sukoon_privacy_hide_id")
                                        ) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = "🎭 Hide My ID",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (sukoonHideMyId) Color.White
                                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    val isListenerSelf = myProfile?.listenerMode == true
                                    Text(
                                        text = when {
                                            sukoonHideMyId && isListenerSelf ->
                                                "🎭 Private Mode ON: Users ko '$ANONYMOUS_LISTENER_SESSION_NAME' dikhega (Real name/DP hidden)"
                                            sukoonHideMyId ->
                                                "🎭 Private Mode ON: Listeners ko '$ANONYMOUS_USER_SESSION_NAME' dikhega (Real name/DP hidden)"
                                            else ->
                                                "👤 Public Mode ON: Aapka real profile name, DP aur @username dikhega"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (sukoonHideMyId) Color(0xFF6A1B9A) else Color(0xFF0E7C61),
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(22.dp),
                                color = Color(0xFF0A4D3C).copy(alpha = 0.84f),
                                border = BorderStroke(1.dp, Color(0xFF8EF5C7).copy(alpha = 0.35f)),
                                shadowElevation = 4.dp,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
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
                                            text = "Dil Se Sukoon — Always with you! Dil se dil tak",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = "🟢 24x7 Dil Se Sukoon • Live",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF8EF5C7)
                                        )
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDarkTheme) {
                                    Color.Black.copy(alpha = 0.45f)
                                } else {
                                    Color.White.copy(alpha = 0.82f)
                                }
                            ) {
                                Text(
                                    text = "Select Topic",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }

                            // Single-column stacked full-width emoji topic buttons
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LISTENER_MOOD_TOPICS.forEach { mood ->
                                    val isSelected = mood == selectedListenerMood
                                    val emojiPart = mood.substringBefore(" ")
                                    val titlePart = mood.substringAfter(" ").ifBlank { mood }
                                    Surface(
                                        onClick = { viewModel.selectListenerMood(mood) },
                                        shape = RoundedCornerShape(16.dp),
                                        color = when {
                                            isSelected -> Color(0xFF0E7C61)
                                            isDarkTheme -> MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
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
                                            .testTag("mood_filter_chip_${mood.hashCode()}")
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

                                // 20-Second Live Matching Card or Connect Live Sukoon Listener CTA
                                if (isSearchingLiveListener) {
                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.86f)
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
                                                text = "Topic: $selectedListenerMood • 20s mein aapko live Sukoon saathi se connect kiya jayega.",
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
                                                    Text(com.example.data.LocalAppStrings.current.cancelLabel)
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
                                                    Text("Open Dil Se Sukoon", fontWeight = FontWeight.Bold)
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

                                if (matchingListeners.isNotEmpty()) {
                                    Text(
                                        text = "Online Matching Listeners (${matchingListeners.size})",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    matchingListeners.take(8).forEach { listener ->
                                        val isListenerOnline = listener.effectiveIsOnline() && listener.listenerStatus == "ONLINE"
                                        val ratingLabel = if (listener.ratingCount > 0L) {
                                            "${String.format(Locale.US, "%.1f", listener.computedListenerRating())} ★"
                                        } else {
                                            "New ★"
                                        }
                                        val listenerIsHidden = listener.hideIdInSukoon
                                        val displayListenerName = if (listenerIsHidden) {
                                            ANONYMOUS_LISTENER_SESSION_NAME
                                        } else {
                                            listener.nickname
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
                                                    avatarIndex = if (listenerIsHidden) 0L else listener.avatarIndex,
                                                    avatarBase64 = if (listenerIsHidden) null else listener.avatarBase64,
                                                    size = 44.dp,
                                                    showOnlineDot = true,
                                                    isOnline = isListenerOnline,
                                                    isVip = !listenerIsHidden && listener.hasGoldenVipLook()
                                                )
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "$displayListenerName • $ratingLabel",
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

                0 -> {
                    // Tab 0: Meri Chats (Direct Google Sign-In Gate for Guests; Swipe Right for Story Camera & Gallery + 24h Stories + Search + Requests + Friends + Banner Ad)
                    if (viewModel.isGuestMode) {
                        GuestGoogleCenteredGate()
                    } else {
                    var meriChatsSwipeX by remember { mutableFloatStateOf(0f) }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(viewModel.isGuestMode) {
                                detectHorizontalDragGestures(
                                    onDragStart = { meriChatsSwipeX = 0f },
                                    onHorizontalDrag = { change, dragAmount ->
                                        if (dragAmount > 0f || meriChatsSwipeX > 0f) {
                                            val next = (meriChatsSwipeX + dragAmount).coerceIn(0f, 320f)
                                            if (next > 0f) {
                                                change.consume()
                                                meriChatsSwipeX = next
                                            }
                                        }
                                    },
                                    onDragEnd = {
                                        if (meriChatsSwipeX >= 80f) {
                                            meriChatsSwipeX = 0f
                                            if (viewModel.isGuestMode) {
                                                showGuestGoogleDialog = true
                                            } else if (com.example.data.AppFeatureFlags.ENABLE_REELS || com.example.data.AppFeatureFlags.ENABLE_STORY) {
                                                onOpenReelUpload()
                                            }
                                        } else {
                                            meriChatsSwipeX = 0f
                                        }
                                    },
                                    onDragCancel = { meriChatsSwipeX = 0f }
                                )
                            }
                            .testTag("meri_chats_container")
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {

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

                        val filteredSearchUsers = remember(searchResults, blockedIds) {
                            searchResults.filter {
                                it.userId !in blockedIds && !it.isOwnerAccount()
                            }
                        }

                        if (hasExecutedSearch && searchIdQuery.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 10.dp)
                                    .testTag("search_results_section_box")
                            ) {
                                Column(
                                    modifier = Modifier
                                        .padding(12.dp)
                                        .heightIn(max = 320.dp)
                                        .verticalScroll(rememberScrollState()),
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
                                            text = "Koi dost '${searchIdQuery.trim()}' naam ya @username ke saath nahi mila.",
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

                        when (val state = privateChatsState) {
                            is UiState.Loading -> {
                                Spacer(Modifier.weight(1f).fillMaxWidth())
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
                                val visibleChats by produceState<List<PrivateChat>>(
                                    initialValue = emptyList(),
                                    state.data,
                                    blockedIds,
                                    viewModel.currentUserId
                                ) {
                                    value = withContext(Dispatchers.Default) {
                                        state.data.filter { chat ->
                                            val friendId = if (chat.user1Id == viewModel.currentUserId) chat.user2Id else chat.user1Id
                                            friendId !in blockedIds
                                        }
                                    }
                                }

                                LazyColumn(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    item(key = "stories_bar", contentType = "stories_bar") {
                                        StoriesBar(
                                            myProfile = myProfile,
                                            storyGroups = storyGroups,
                                            onAddStoryClick = {
                                                if (viewModel.isGuestMode) {
                                                    showGuestGoogleDialog = true
                                                } else if (com.example.data.AppFeatureFlags.ENABLE_IN_APP_CAMERA) {
                                                    cameraInitialMode = com.example.ui.stories.ProCameraMode.STORY
                                                    showProCamera = true
                                                } else if (com.example.data.AppFeatureFlags.ENABLE_STORY) {
                                                    storyGalleryPickerLauncher.launch(
                                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                                                    )
                                                }
                                            },
                                            onOpenStoryGroup = { idx -> viewerInitialGroupIndex = idx },
                                            currentUserId = viewModel.currentUserId,
                                            onLoadMoreStories = { viewModel.loadMoreStories() },
                                            onOpenArchive = { showStoryArchive = true }
                                        )
                                    }

                                    item(key = "meri_chats_friends_title", contentType = "section_title") {
                                        Text(
                                            text = strings.meriChatsFriendsTitle,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }

                                    if (visibleChats.isEmpty()) {
                                        item(key = "meri_chats_empty", contentType = "empty_state") {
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
                                        items(
                                            items = visibleChats,
                                            key = { it.id },
                                            contentType = { "private_chat_row" }
                                        ) { chat ->
                                            val isUnread = chat.id in unreadChatIds
                                            val fidForRow = if (chat.user1Id == viewModel.currentUserId) chat.user2Id else chat.user1Id
                                            val isFollowing = (chat.id !in unfollowedPairIds) && viewModel.isFollowingFriend(fidForRow)
                                            PrivateChatRow(
                                                chat = chat,
                                                myUid = viewModel.currentUserId,
                                                isUnread = isUnread,
                                                isFollowing = isFollowing,
                                                cachedFriendProfile = friendProfiles[fidForRow],
                                                onLoadFriendStatus = { fid ->
                                                    if (refreshedFriendIds.add(fid)) {
                                                        viewModel.fetchUserProfile(fid) { loaded ->
                                                            if (loaded != null) {
                                                                com.example.data.FriendProfileCache.putFromProfile(context, fid, loaded)
                                                                friendProfiles[fid] = loaded
                                                            } else if (!friendProfiles.containsKey(fid)) {
                                                                friendProfiles[fid] = null
                                                            }
                                                        }
                                                    }
                                                },
                                                onClick = { fid, fName, fAvatar, fUnique ->
                                                    viewModel.markChatRead(chat.id)
                                                    onOpenPrivateChat(chat.id, fid, fName, fAvatar, fUnique)
                                                },
                                                onUnfollow = { fid, fName ->
                                                    confirmActionDialog = "Kya aap $fName ko Unfollow karna chahte hain?" to {
                                                        viewModel.unfollowOnly(chat.id, fid)
                                                    }
                                                },
                                                onRemove = { _, fName ->
                                                    confirmActionDialog = "Kya aap $fName ko chat list se Remove karna chahte hain?" to {
                                                        viewModel.removeUnfollowedChat(chat.id)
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
        val reqIsAnon = request.requesterUniqueId == ANONYMOUS_SESSION_HANDLE
        val reqDisplayName = if (reqIsAnon) ANONYMOUS_USER_SESSION_NAME else request.requesterName
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarBadge(
                avatarIndex = if (reqIsAnon) 0L else request.requesterAvatarIndex,
                avatarBase64 = if (reqIsAnon) null else request.requesterAvatarBase64,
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
                    text = "$reqDisplayName • ${request.mood}",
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
                Text(com.example.data.LocalAppStrings.current.cancelLabel, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PrivateChatRow(
    chat: PrivateChat,
    myUid: String,
    isUnread: Boolean,
    isFollowing: Boolean,
    cachedFriendProfile: UserPublicProfile?,
    onLoadFriendStatus: (String) -> Unit,
    onClick: (String, String, Long, String) -> Unit,
    onUnfollow: (String, String) -> Unit,
    onRemove: (String, String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onBlock: (String, String) -> Unit
) {
    val isUser1 = chat.user1Id == myUid
    val friendId = if (isUser1) chat.user2Id else chat.user1Id
    val storedFriendUnique = if (isUser1) chat.user2UniqueId else chat.user1UniqueId
    val hideFriendIdentity = chat.listenerChat && (
        cachedFriendProfile?.hideIdInSukoon == true ||
            storedFriendUnique == ANONYMOUS_SESSION_HANDLE
        )
    // Username-only privacy: NEVER fall back to Google/Auth displayName, cached Gmail name, or nickname.
    val resolvedUsernameHandle = if (hideFriendIdentity) {
        ANONYMOUS_SESSION_HANDLE
    } else {
        cachedFriendProfile?.let { profile ->
            com.example.data.formatFriendUsernameHandle(profile.username)
                .ifBlank { com.example.data.formatFriendUsernameHandle(profile.uniqueId) }
        }.orEmpty().ifBlank {
            com.example.data.formatFriendUsernameHandle(storedFriendUnique)
        }
    }
    val friendAvatar = if (hideFriendIdentity) 0L else {
        cachedFriendProfile?.avatarIndex ?: if (isUser1) chat.user2AvatarIndex else chat.user1AvatarIndex
    }
    val friendNavLabel = resolvedUsernameHandle.ifBlank { storedFriendUnique.takeIf { it.startsWith("@") }.orEmpty() }
    val showOnlineDot = !hideFriendIdentity && cachedFriendProfile?.showOnlineStatus == true
    val isOnline = cachedFriendProfile?.effectiveIsOnline() == true
    val showGoldenVip = !hideFriendIdentity && cachedFriendProfile?.hasGoldenVipLook() == true
    val showAvatarPlaceholder = !hideFriendIdentity &&
        (cachedFriendProfile == null || !cachedFriendProfile.avatarBase64.isNullOrBlank())
    var showRowMenu by remember { mutableStateOf(false) }

    LaunchedEffect(friendId) {
        onLoadFriendStatus(friendId)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("private_chat_card_$friendId")
            .combinedClickable(
                onClick = { onClick(friendId, friendNavLabel, friendAvatar, resolvedUsernameHandle) },
                onLongClick = { showRowMenu = true }
            ),
        shape = RoundedCornerShape(16.dp),
        border = when {
            showGoldenVip -> BorderStroke(1.2.dp, Color(0xFFD4AF37).copy(alpha = 0.7f))
            isUnread -> BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
            else -> null
        },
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
                avatarBase64 = if (hideFriendIdentity) null else cachedFriendProfile?.avatarBase64,
                size = 48.dp,
                showOnlineDot = showOnlineDot,
                isOnline = isOnline,
                isVip = showGoldenVip,
                cacheKey = friendId,
                showLoadingPlaceholder = showAvatarPlaceholder
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        if (resolvedUsernameHandle.isNotBlank()) {
                            Text(
                                text = resolvedUsernameHandle,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .width(104.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                            )
                        }
                        if (!hideFriendIdentity && cachedFriendProfile?.isFoundingVip == true) {
                            FoundingVipBadge(
                                vipNumber = cachedFriendProfile.vipNumber,
                                compact = true
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    if (!isFollowing) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = "Unfollowed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (!hideFriendIdentity && cachedFriendProfile?.isSundayVipWinner == true) {
                    Spacer(modifier = Modifier.height(2.dp))
                    SundayVipWinnerBadge(compact = true)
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
                IconButton(
                    onClick = { showRowMenu = true },
                    modifier = Modifier.testTag("chat_row_menu_button_$friendId")
                ) {
                    Icon(Icons.Default.MoreVert, contentDescription = "Friend options")
                }
                DropdownMenu(
                    expanded = showRowMenu,
                    onDismissRequest = { showRowMenu = false }
                ) {
                    if (isFollowing) {
                        DropdownMenuItem(
                            text = { Text("Unfollow") },
                            onClick = {
                                showRowMenu = false
                                onUnfollow(friendId, friendNavLabel.ifBlank { "this user" })
                            },
                            modifier = Modifier.testTag("chat_menu_unfollow_$friendId")
                        )
                    } else {
                        DropdownMenuItem(
                            text = { Text("Remove") },
                            onClick = {
                                showRowMenu = false
                                onRemove(friendId, friendNavLabel.ifBlank { "this user" })
                            },
                            modifier = Modifier.testTag("chat_menu_remove_$friendId")
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Delete Conversation") },
                        onClick = {
                            showRowMenu = false
                            onDeleteConversation(friendNavLabel.ifBlank { "this user" })
                        },
                        modifier = Modifier.testTag("chat_menu_delete_$friendId")
                    )
                    DropdownMenuItem(
                        text = { Text("Block User", color = MaterialTheme.colorScheme.error) },
                        onClick = {
                            showRowMenu = false
                            onBlock(friendId, friendNavLabel.ifBlank { "this user" })
                        },
                        modifier = Modifier.testTag("chat_menu_block_$friendId")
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
                isVip = user.hasGoldenVipLook()
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = user.nickname,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (user.isFoundingVip) {
                        FoundingVipBadge(vipNumber = user.vipNumber, compact = true)
                    }
                }
                Text(
                    text = user.uniqueId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (user.isSundayVipWinner) {
                    Spacer(modifier = Modifier.height(2.dp))
                    SundayVipWinnerBadge(compact = true)
                }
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
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("search_result_follow_${user.userId}")
                        ) {
                            Text("Follow Request", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    ConnectionStatus.PENDING_SENT -> {
                        OutlinedButton(
                            onClick = onCancelRequestClick,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("search_result_requested_${user.userId}")
                        ) {
                            Text(com.example.data.LocalAppStrings.current.requestedLabel, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    ConnectionStatus.PENDING_RECEIVED -> {
                        Button(
                            onClick = onAcceptRequestClick,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("search_result_accept_${user.userId}")
                        ) {
                            Text("Accept", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    ConnectionStatus.ACCEPTED -> {
                        FilledTonalButton(
                            onClick = onOpenChatClick,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("search_result_chat_${user.userId}")
                        ) {
                            Text("Chat", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactBottomNavItem(
    selected: Boolean,
    onClick: () -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    testTag: String,
    badgeCount: Int = 0,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier
            .fillMaxHeight()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .width(42.dp)
                .height(24.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    if (selected) MaterialTheme.colorScheme.secondaryContainer
                    else Color.Transparent
                )
        ) {
            BadgedBox(
                badge = {
                    if (badgeCount > 0) {
                        Badge {
                            Text(
                                text = if (badgeCount > 99) "99+" else "$badgeCount",
                                fontSize = 9.sp
                            )
                        }
                    }
                }
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            lineHeight = 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

