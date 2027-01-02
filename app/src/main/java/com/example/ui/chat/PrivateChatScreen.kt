package com.example.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.core.content.ContextCompat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.CallSession
import com.example.data.CHAT_REACTION_EMOJIS
import com.example.data.ChatWallpaperTheme
import com.example.data.ConnectionStatus
import com.example.data.PrivateChat
import com.example.data.PrivateMessage
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.data.UserPublicProfile
import com.example.data.formatAudioDuration
import com.example.data.ANONYMOUS_LISTENER_SESSION_NAME
import com.example.data.ANONYMOUS_SESSION_HANDLE
import com.example.data.ANONYMOUS_USER_SESSION_NAME
import com.example.data.formatChatClockTime
import com.example.data.formatChatDateLabel
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.AdMobConfig
import com.example.ui.ads.InterstitialAdDialog
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.components.AvatarBadge
import com.example.ui.components.GuestGoogleCenteredGate
import com.example.ui.stories.MeraSukoonProCamera
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private sealed interface ChatTimelineRow {
    data class DateHeader(val key: String, val label: String) : ChatTimelineRow
    data class MessageRow(val msg: PrivateMessage) : ChatTimelineRow
}

private data class PreparedPrivateChatTimeline(
    val visible: List<PrivateMessage> = emptyList(),
    val unseenIncomingIds: List<String> = emptyList(),
    val lastMyMsgId: String? = null,
    val timelineRows: List<ChatTimelineRow> = emptyList()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateChatScreen(
    viewModel: MeraSukoonViewModel,
    chatId: String,
    friendId: String,
    friendName: String,
    friendAvatarIndex: Long,
    friendUniqueId: String,
    onBack: () -> Unit,
    onSwitchToHostAi: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val themePrefs = remember(context) { ThemePreferences(context) }
    val darkModePref by themePrefs.isDarkMode.collectAsState()
    val isDarkAppTheme = darkModePref ?: isSystemInDarkTheme()

    LaunchedEffect(chatId) {
        viewModel.setActivePrivateChat(chatId)
        viewModel.markChatRead(chatId)
    }
    DisposableEffect(chatId) {
        onDispose { viewModel.setActivePrivateChat(null) }
    }

    val messagesState by viewModel.activePrivateMessages.collectAsState()
    val chatRequestsState by viewModel.chatRequests.collectAsState()
    val privateChatsState by viewModel.privateChats.collectAsState()
    val myProfileState by viewModel.myPublicProfile.collectAsState()
    val clearedTimestamps by viewModel.clearedTimestamps.collectAsState()
    val locallyDeletedIds by viewModel.locallyDeletedMessageIds.collectAsState()
    val statusBanner by viewModel.statusBannerMessage.collectAsState()
    val clearedAfter = clearedTimestamps[chatId] ?: 0L

    @Suppress("UNUSED_VARIABLE")
    val currentRequests = (chatRequestsState as? UiState.Success)?.data.orEmpty()
    val currentChats = (privateChatsState as? UiState.Success)?.data.orEmpty()
    val currentChat = currentChats.firstOrNull { it.id == chatId }
    val (connStatus, connReq) = viewModel.connectionStateFor(friendId)
    val isConnected = true
    val isBlockedByNotInterested = currentChat?.consentStatus == "not_interested" &&
        currentChat.initiatorUid.isNotBlank() &&
        currentChat.initiatorUid == viewModel.currentUserId
    val showConsentBanner = !viewModel.isGuestMode &&
        connStatus != ConnectionStatus.ACCEPTED &&
        currentChat != null &&
        currentChat.listenerChat != true &&
        currentChat.consentStatus == "pending" &&
        currentChat.initiatorUid.isNotBlank() &&
        viewModel.currentUserId != currentChat.initiatorUid

    val cachedFriendProfile = remember(friendId) {
        com.example.data.FriendProfileCache.get(context, friendId)?.toUserPublicProfile()
    }
    val observedFriendProfile by viewModel.observeFriendProfile(friendId).collectAsState(initial = cachedFriendProfile)
    var fallbackFriendProfile by remember(friendId) { mutableStateOf<UserPublicProfile?>(cachedFriendProfile) }
    LaunchedEffect(friendId) {
        viewModel.fetchUserProfile(friendId) { loaded ->
            if (loaded != null) fallbackFriendProfile = loaded
        }
    }
    val friendProfile = observedFriendProfile ?: fallbackFriendProfile
    val myProfile = (myProfileState as? UiState.Success)?.data
    val myLiveMood = myProfile?.liveMood?.ifBlank { "🌿 Sukoon" } ?: "🌿 Sukoon"
    val friendLiveMood = friendProfile?.liveMood?.ifBlank { "🌿 Sukoon" } ?: "🌿 Sukoon"

    val isListenerTarget = friendProfile?.listenerMode == true &&
        friendId != viewModel.currentUserId &&
        (currentChat?.listenerId.isNullOrBlank() || currentChat?.listenerId == friendId)
    val isListenerSession = currentChat?.listenerChat == true && isListenerTarget

    var pendingCallType by remember { mutableStateOf<String?>(null) }
    val callPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val callType = pendingCallType
        pendingCallType = null
        if (callType == null) return@rememberLauncherForActivityResult
        val required = if (callType == "video") {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
        val allGranted = required.all { perm ->
            results[perm] == true ||
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            val resolvedName = if (isListenerSession) {
                "Sukoon Listener"
            } else {
                friendProfile?.publicDisplayName()?.ifBlank { friendName } ?: friendName
            }
            val resolvedAvatar = friendProfile?.avatarIndex ?: friendAvatarIndex
            viewModel.startCall(chatId, friendId, resolvedName, resolvedAvatar, callType)
        } else {
            viewModel.showStatusBanner(
                if (callType == "video") {
                    "Video call ke liye Microphone aur Camera permission zaroori hai."
                } else {
                    "Audio call ke liye Microphone permission zaroori hai."
                }
            )
        }
    }

    var inputText by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showDeleteConvConfirm by remember { mutableStateOf(false) }
    var showUnfollowConfirm by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("Abusive or unwanted messages") }
    var selectedPrivateMsgForOptions by remember { mutableStateOf<PrivateMessage?>(null) }
    var replyingToMessage by remember { mutableStateOf<PrivateMessage?>(null) }
    var showExitInterstitial by remember { mutableStateOf(false) }

    var showRateListenerDialog by remember { mutableStateOf(false) }
    var exitAfterRating by remember { mutableStateOf(false) }
    var hasRatedSession by remember { mutableStateOf(false) }
    var selectedStarRating by remember { mutableIntStateOf(5) }

    var showMoodPickerDialog by remember { mutableStateOf(false) }
    var showWallpaperDialog by remember { mutableStateOf(false) }
    var showTouchTray by remember { mutableStateOf(false) }
    var showCustomTouchEmojiDialog by remember { mutableStateOf(false) }
    var showProCamera by remember { mutableStateOf(false) }
    var selectedWallpaper by remember(chatId) { mutableStateOf(themePrefs.getChatWallpaper(chatId)) }
    var heartbeatPulseTrigger by remember { mutableIntStateOf(0) }
    var pulseEmoji by remember { mutableStateOf("💓") }
    var lastHandledGestureAt by remember(chatId) { mutableLongStateOf(-1L) }
    var lastHandledMoodAt by remember(chatId) { mutableLongStateOf(-1L) }
    var friendMoodAlertBanner by remember(chatId) { mutableStateOf<String?>(null) }

    // 5-Minute Free Listener Session Timer & AdMob Unlock
    var freeSessionSecondsLeft by remember(chatId) { mutableIntStateOf(300) }
    var showAdSessionUnlockDialog by remember { mutableStateOf(false) }
    LaunchedEffect(isListenerSession, showAdSessionUnlockDialog) {
        if (isListenerSession && !showAdSessionUnlockDialog) {
            while (freeSessionSecondsLeft > 0) {
                delay(1000L)
                freeSessionSecondsLeft--
            }
        }
    }

    // Track cumulative paid talking minutes after the first 3 free intro minutes (when current user is the Listener)
    val amIListenerInThisChat = myProfile?.listenerMode == true &&
        friendId != viewModel.currentUserId &&
        currentChat?.listenerChat == true &&
        (currentChat.listenerId.isBlank() || currentChat.listenerId == viewModel.currentUserId)
    val rewardsCfg by viewModel.rewardsConfig.collectAsState()
    LaunchedEffect(chatId, amIListenerInThisChat, rewardsCfg.freeIntroMinutes) {
        if (amIListenerInThisChat) {
            val introWaitMs = (rewardsCfg.freeIntroMinutes.coerceAtLeast(0L) * 60_000L)
            if (introWaitMs > 0L) delay(introWaitMs)
            while (true) {
                delay(60_000L)
                viewModel.recordPaidTalkMinute()
            }
        }
    }

    // Listen for live incoming Heartbeat / Custom Emoji Touch signals on private_chats/{chatId}
    val chatGestureAt = maxOf(currentChat?.lastGestureAt ?: 0L, currentChat?.lastHeartbeatAt ?: 0L)
    val chatGestureFrom = currentChat?.gestureFromUid?.ifBlank { currentChat?.heartbeatFromUid.orEmpty() }
        ?: currentChat?.heartbeatFromUid.orEmpty()
    val chatLastGestureEmoji = currentChat?.lastGestureEmoji.orEmpty()
    LaunchedEffect(chatGestureAt, chatGestureFrom, chatLastGestureEmoji, viewModel.currentUserId) {
        if (chatGestureAt <= 0L) {
            if (lastHandledGestureAt < 0L) lastHandledGestureAt = 0L
            return@LaunchedEffect
        }
        val prev = lastHandledGestureAt
        lastHandledGestureAt = chatGestureAt
        val isFromFriend = chatGestureFrom.isNotBlank() && chatGestureFrom != viewModel.currentUserId
        val isRecent = (System.currentTimeMillis() - chatGestureAt) < 12_000L
        if (isFromFriend && ((prev >= 0L && chatGestureAt > prev) || (prev < 0L && isRecent))) {
            pulseEmoji = chatLastGestureEmoji.ifBlank { "💓" }
            triggerStrongHeartbeatVibration(context, view)
            heartbeatPulseTrigger++
        }
    }

    // Listen for real-time Friend Live Mood changes on private_chats/{chatId}
    val hideFriendIdentity = currentChat?.listenerChat == true && (
        friendProfile?.hideIdInSukoon == true ||
            friendUniqueId == ANONYMOUS_SESSION_HANDLE
        )
    val friendRoleIsListener = currentChat?.listenerChat == true && currentChat.listenerId == friendId
    val maskedFriendDisplayName = if (hideFriendIdentity) {
        if (friendRoleIsListener) ANONYMOUS_LISTENER_SESSION_NAME else ANONYMOUS_USER_SESSION_NAME
    } else {
        friendProfile?.publicDisplayName()?.takeIf { it.isNotBlank() } ?: friendName
    }
    val maskedFriendUniqueId = if (hideFriendIdentity) ANONYMOUS_SESSION_HANDLE else friendUniqueId
    val resolvedFriendDisplayName = maskedFriendDisplayName
    val chatMoodAt = currentChat?.lastMoodAt ?: 0L
    val chatMoodFrom = currentChat?.moodFromUid.orEmpty()
    val chatMoodEmoji = currentChat?.lastMoodEmoji.orEmpty()
    val chatMoodText = currentChat?.lastMoodText.orEmpty()
    LaunchedEffect(chatMoodAt, chatMoodFrom, chatMoodEmoji, chatMoodText, viewModel.currentUserId, resolvedFriendDisplayName) {
        if (chatMoodAt <= 0L) {
            if (lastHandledMoodAt < 0L) lastHandledMoodAt = 0L
            return@LaunchedEffect
        }
        val prev = lastHandledMoodAt
        lastHandledMoodAt = chatMoodAt
        val isFromFriend = chatMoodFrom.isNotBlank() && chatMoodFrom != viewModel.currentUserId
        val isRecent = (System.currentTimeMillis() - chatMoodAt) < 15_000L
        if (isFromFriend && ((prev >= 0L && chatMoodAt > prev) || (prev < 0L && isRecent))) {
            triggerGentleMoodVibration(context, view)
            val moodSummary = listOf(chatMoodEmoji, chatMoodText)
                .filter { it.isNotBlank() }
                .joinToString(" ")
                .ifBlank { "✨ New Mood" }
            friendMoodAlertBanner = "✨ $resolvedFriendDisplayName changed live mood to $moodSummary"
        }
    }
    LaunchedEffect(friendMoodAlertBanner) {
        if (friendMoodAlertBanner != null) {
            delay(5500L)
            friendMoodAlertBanner = null
        }
    }

    // Exact 20-second Listener-to-Owner escalation + immediate offline routing
    val successMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    val lastUserMsg = remember(successMessages, viewModel.currentUserId) {
        successMessages.lastOrNull { it.senderId == viewModel.currentUserId }
    }
    val lastUserMsgMs = lastUserMsg?.effectiveTimestampMs() ?: 0L
    val sessionStartMs = remember(chatId) { System.currentTimeMillis() }
    val hasFriendRepliedAfter = remember(successMessages, lastUserMsgMs, sessionStartMs, friendId) {
        val baseline = if (lastUserMsgMs > 0L) lastUserMsgMs else sessionStartMs
        successMessages.any {
            it.senderId == friendId && it.effectiveTimestampMs() >= baseline
        }
    }
    var showNoReplyFallbackBanner by remember { mutableStateOf(false) }
    var autoFallbackReplyText by remember(chatId) { mutableStateOf<String?>(null) }
    var escalatedForKeyMs by remember(chatId) { mutableLongStateOf(-1L) }
    LaunchedEffect(
        isListenerSession,
        friendProfile?.showOnlineStatus,
        friendProfile?.isCurrentlyOnline,
        friendProfile?.listenerStatus,
        lastUserMsgMs,
        hasFriendRepliedAfter
    ) {
        showNoReplyFallbackBanner = false
        if (!isListenerSession || hasFriendRepliedAfter) {
            autoFallbackReplyText = null
            return@LaunchedEffect
        }

        val referenceMs = if (lastUserMsgMs > 0L) lastUserMsgMs else sessionStartMs
        val isListenerOffline = friendProfile != null && (
            !friendProfile.isCurrentlyOnline ||
                friendProfile.listenerStatus.equals("OFFLINE", ignoreCase = true)
            )
        if (!isListenerOffline) {
            val elapsedMs = (System.currentTimeMillis() - referenceMs).coerceAtLeast(0L)
            val remainingMs = (20_000L - elapsedMs).coerceIn(0L, 20_000L)
            if (remainingMs > 0L) {
                delay(remainingMs)
            }
        }
        showNoReplyFallbackBanner = true
        if (escalatedForKeyMs < referenceMs) {
            escalatedForKeyMs = referenceMs
            val previewText = lastUserMsg?.text.orEmpty()
                .ifBlank { "Hi, I want someone to talk to right now." }
            viewModel.escalateListenerChatToOwner(
                listenerProfile = friendProfile ?: UserPublicProfile(
                    userId = friendId,
                    nickname = friendName,
                    uniqueId = friendUniqueId,
                    online = false
                ),
                userMessagePreview = previewText,
                mood = currentChat?.listenerMood.orEmpty(),
                chatId = chatId
            )
            viewModel.generateListenerAutoReplyAfterTimeout(
                userMessage = previewText,
                onReplyReady = { replyText ->
                    autoFallbackReplyText = replyText
                }
            )
        }
    }

    fun proceedExit() {
        if (AdMobConfig.shouldShowExitInterstitial()) {
            showExitInterstitial = true
        } else {
            onBack()
        }
    }

    fun handleGracefulExit() {
        if (isListenerSession && !hasRatedSession && successMessages.isNotEmpty()) {
            exitAfterRating = true
            showRateListenerDialog = true
        } else {
            proceedExit()
        }
    }

    BackHandler { handleGracefulExit() }

    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val playbackController = rememberVoicePlaybackController(
        onError = { msg -> viewModel.showStatusBanner(msg) }
    )

    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBannerMessage()
        }
    }

    if (showMoodPickerDialog) {
        LiveMoodPickerDialog(
            currentMood = myLiveMood,
            onSelectMood = { emoji, moodText ->
                val combined = listOf(emoji, moodText).filter { it.isNotBlank() }.joinToString(" ")
                viewModel.updateMyLiveMood(
                    mood = combined,
                    chatId = chatId,
                    emoji = emoji,
                    moodText = moodText
                )
            },
            onDismiss = { showMoodPickerDialog = false }
        )
    }

    if (showCustomTouchEmojiDialog) {
        val participants = remember(viewModel.currentUserId, friendId) {
            listOf(viewModel.currentUserId, friendId).sorted()
        }
        CustomEmojiTouchDialog(
            onSendCustomEmoji = { pickedEmoji ->
                triggerStrongHeartbeatVibration(context, view)
                pulseEmoji = pickedEmoji
                heartbeatPulseTrigger++
                viewModel.sendCustomEmojiTouch(
                    chatId = chatId,
                    participantIds = participants,
                    emoji = pickedEmoji
                )
            },
            onDismiss = { showCustomTouchEmojiDialog = false }
        )
    }

    if (showWallpaperDialog) {
        ChatWallpaperPickerDialog(
            currentTheme = selectedWallpaper,
            onSelectTheme = { theme ->
                selectedWallpaper = theme
                themePrefs.setChatWallpaper(chatId, theme)
            },
            onDismiss = { showWallpaperDialog = false }
        )
    }

    if (showProCamera && com.example.data.AppFeatureFlags.ENABLE_IN_APP_CAMERA) {
        val directChatTarget = currentChat ?: PrivateChat(
            id = chatId,
            user1Id = viewModel.currentUserId,
            user2Id = friendId,
            user2Name = resolvedFriendDisplayName,
            user2AvatarIndex = friendProfile?.avatarIndex ?: friendAvatarIndex,
            user2UniqueId = friendUniqueId,
            participantIds = listOf(viewModel.currentUserId, friendId).sorted()
        )
        MeraSukoonProCamera(
            remainingPostsToday = viewModel.remainingDailyPostsAndStories(),
            acceptedChats = currentChats.ifEmpty { listOf(directChatTarget) },
            currentUserId = viewModel.currentUserId,
            availableFriends = listOf(friendId to resolvedFriendDisplayName),
            targetFriendChat = directChatTarget,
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
            onSendToFriend = { chat, thumbB64, cap, isVid, musicTitle, onRes ->
                viewModel.sendDirectSnapToFriend(
                    chat = chat,
                    thumbnailBase64 = thumbB64,
                    caption = cap,
                    isVideo = isVid,
                    musicTitle = musicTitle,
                    onResult = onRes
                )
            },
            onSendMediaUriToFriend = { chat, uri, cap, isVid, musicTitle, onRes ->
                viewModel.sendPrivateMediaFromUri(
                    context = context,
                    chat = chat,
                    uri = uri,
                    caption = cap,
                    isVideo = isVid,
                    musicTitle = musicTitle,
                    onResult = onRes
                )
            },
            onShowMessage = { msg -> viewModel.showStatusBanner(msg) },
            onDismiss = { showProCamera = false }
        )
    }

    if (showAdSessionUnlockDialog) {
        RewardedVideoAdDialog(
            rewardTitle = "Watch Rewarded Ad for +15 Mins Extended Session & +1 Session Credit ✨",
            onRewardEarned = {
                showAdSessionUnlockDialog = false
                freeSessionSecondsLeft += 900
                viewModel.awardAdSessionCredit()
            },
            onDismiss = {
                showAdSessionUnlockDialog = false
            }
        )
    }

    if (showRateListenerDialog) {
        AlertDialog(
            onDismissRequest = {
                showRateListenerDialog = false
                if (exitAfterRating) {
                    exitAfterRating = false
                    proceedExit()
                }
            },
            title = {
                Text(
                    text = "⭐ Rate ${friendProfile?.nickname ?: friendName}",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Aapki baatcheet kaisi rahi? Listener ko 1 se 5 stars dein:",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center
                    )
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        (1..5).forEach { star ->
                            IconButton(
                                onClick = { selectedStarRating = star },
                                modifier = Modifier.testTag("rate_star_$star")
                            ) {
                                Icon(
                                    imageVector = if (star <= selectedStarRating) Icons.Default.Star else Icons.Outlined.StarOutline,
                                    contentDescription = "$star Star",
                                    tint = if (star <= selectedStarRating) Color(0xFFFFB300) else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(34.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = "$selectedStarRating / 5 Stars",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        hasRatedSession = true
                        showRateListenerDialog = false
                        viewModel.rateListener(friendId, selectedStarRating)
                        if (exitAfterRating) {
                            exitAfterRating = false
                            proceedExit()
                        }
                    },
                    modifier = Modifier.testTag("submit_listener_rating_btn")
                ) {
                    Text("Submit Rating", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showRateListenerDialog = false
                        if (exitAfterRating) {
                            exitAfterRating = false
                            proceedExit()
                        }
                    }
                ) {
                    Text(if (exitAfterRating) "Skip & Exit" else "Cancel")
                }
            }
        )
    }

    if (showExitInterstitial) {
        InterstitialAdDialog(
            onDismiss = {
                showExitInterstitial = false
                onBack()
            }
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report $maskedFriendDisplayName") },
            text = {
                OutlinedTextField(
                    value = reportReason,
                    onValueChange = { reportReason = it },
                    label = { Text("Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.reportUser(friendId, maskedFriendDisplayName, "PRIVATE_CHAT", chatId, reportReason)
                    showReportDialog = false
                }) {
                    Text("Submit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text(com.example.data.LocalAppStrings.current.cancelLabel) }
            }
        )
    }

    if (showDeleteConvConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConvConfirm = false },
            title = { Text("Delete Conversation?", fontWeight = FontWeight.Bold) },
            text = { Text("Kya aap $maskedFriendDisplayName ke saath poori conversation permanently delete karna chahte hain?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConvConfirm = false
                        viewModel.deletePrivateConversation(chatId) { onBack() }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Conversation")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConvConfirm = false }) { Text(com.example.data.LocalAppStrings.current.cancelLabel) }
            }
        )
    }

    if (showUnfollowConfirm) {
        AlertDialog(
            onDismissRequest = { showUnfollowConfirm = false },
            title = { Text("Unfollow?", fontWeight = FontWeight.Bold) },
            text = { Text("Kya aap $maskedFriendDisplayName ko Unfollow karna chahte hain?") },
            confirmButton = {
                Button(
                    onClick = {
                        showUnfollowConfirm = false
                        viewModel.unfollowOnly(chatId, friendId) { onBack() }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Unfollow")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnfollowConfirm = false }) { Text(com.example.data.LocalAppStrings.current.cancelLabel) }
            }
        )
    }

    selectedPrivateMsgForOptions?.let { msg ->
        val isMyMessage = msg.senderId == viewModel.currentUserId
        AlertDialog(
            onDismissRequest = { selectedPrivateMsgForOptions = null },
            title = { Text("Message Options & Reaction") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        CHAT_REACTION_EMOJIS.forEach { emoji ->
                            val isSelected = msg.reaction == emoji
                            IconButton(
                                onClick = {
                                    viewModel.togglePrivateMessageReaction(chatId, msg, emoji)
                                    selectedPrivateMsgForOptions = null
                                },
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    )
                                    .testTag("reaction_pick_$emoji")
                            ) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                    }
                    Text(
                        text = "\"${msg.text.take(60)}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = {
                            replyingToMessage = msg
                            selectedPrivateMsgForOptions = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("private_reply_button")
                    ) {
                        Text(
                            "↩ Reply to Message",
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    if (isMyMessage) {
                        TextButton(
                            onClick = {
                                playbackController.stopIfItem(msg.id)
                                viewModel.deleteMessageForEveryone(chatId, msg.id, isRoom = false)
                                selectedPrivateMsgForOptions = null
                            },
                            modifier = Modifier.fillMaxWidth().testTag("private_delete_for_everyone_button")
                        ) {
                            Text(
                                "Unsend / Delete for Everyone",
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    TextButton(
                        onClick = {
                            playbackController.stopIfItem(msg.id)
                            viewModel.deleteMessageForMe(msg.id)
                            selectedPrivateMsgForOptions = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("private_delete_for_me_button")
                    ) {
                        Text("Delete for Me")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedPrivateMsgForOptions = null }) {
                    Text(com.example.data.LocalAppStrings.current.cancelLabel)
                }
            }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        ),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    val chatTopHandle = remember(hideFriendIdentity, friendRoleIsListener, friendProfile?.username, friendProfile?.uniqueId, friendUniqueId) {
                        if (hideFriendIdentity) {
                            if (friendRoleIsListener) ANONYMOUS_LISTENER_SESSION_NAME else ANONYMOUS_USER_SESSION_NAME
                        } else {
                            val raw = friendProfile?.username?.trim()?.takeIf { it.isNotBlank() && !it.contains("@") }
                                ?: friendProfile?.uniqueId?.trim()?.takeIf { it.isNotBlank() && !it.contains("@gmail", ignoreCase = true) }
                                ?: friendUniqueId.trim().takeIf { it.isNotBlank() && !it.contains("@gmail", ignoreCase = true) }
                                ?: "user"
                            val safe = raw.substringBefore("@").ifBlank { raw }.removePrefix("@").trim()
                            "@${safe.ifBlank { "user" }}"
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        AvatarBadge(
                            avatarIndex = if (hideFriendIdentity) 0L else (friendProfile?.avatarIndex ?: friendAvatarIndex),
                            avatarBase64 = if (hideFriendIdentity) null else friendProfile?.avatarBase64,
                            size = 34.dp,
                            showOnlineDot = friendProfile?.showOnlineStatus == true,
                            isOnline = friendProfile?.effectiveIsOnline() == true,
                            isVip = !hideFriendIdentity && friendProfile?.hasGoldenVipLook() == true
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chatTopHandle,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val presenceStatus = friendProfile?.formatPresenceStatus()
                            val subText = presenceStatus ?: friendLiveMood
                            Text(
                                text = subText,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            )
                        }
                        if (!viewModel.isGuestMode && !hideFriendIdentity && friendId.isNotBlank() && friendId != viewModel.currentUserId) {
                            val followPillLabel = when (connStatus) {
                                ConnectionStatus.ACCEPTED -> "Following"
                                ConnectionStatus.PENDING_SENT -> "Requested"
                                ConnectionStatus.PENDING_RECEIVED -> "Accept"
                                ConnectionStatus.NONE -> "Follow"
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(50))
                                    .clickable {
                                        val pairId = if (viewModel.currentUserId < friendId) {
                                            "${viewModel.currentUserId}_$friendId"
                                        } else {
                                            "${friendId}_${viewModel.currentUserId}"
                                        }
                                        when (connStatus) {
                                            ConnectionStatus.ACCEPTED -> viewModel.unfollowOnly(pairId, friendId)
                                            ConnectionStatus.PENDING_SENT -> viewModel.declineOrCancelRequest(pairId)
                                            ConnectionStatus.PENDING_RECEIVED -> connReq?.let { viewModel.acceptFollowRequest(it) }
                                            ConnectionStatus.NONE -> {
                                                val target = friendProfile ?: UserPublicProfile(
                                                    id = friendId,
                                                    userId = friendId,
                                                    nickname = chatTopHandle,
                                                    uniqueId = friendUniqueId,
                                                    avatarIndex = friendAvatarIndex
                                                )
                                                viewModel.sendFollowRequest(target)
                                            }
                                        }
                                    }
                                    .testTag("private_chat_follow_button")
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (connStatus == ConnectionStatus.ACCEPTED) {
                                        MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.22f)
                                    } else {
                                        Color.Transparent
                                    },
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f))
                                ) {
                                    Text(
                                        text = followPillLabel,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { handleGracefulExit() }, modifier = Modifier.testTag("private_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val hasAudio = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasAudio) {
                                viewModel.startCall(
                                    chatId,
                                    friendId,
                                    maskedFriendDisplayName,
                                    friendProfile?.avatarIndex ?: friendAvatarIndex,
                                    "audio"
                                )
                            } else {
                                pendingCallType = "audio"
                                callPermissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                            }
                        },
                        modifier = Modifier.testTag("private_audio_call_button")
                    ) {
                        Icon(Icons.Default.Call, contentDescription = "Audio Call")
                    }
                    IconButton(
                        onClick = {
                            val hasAudio = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            val hasCamera = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.CAMERA
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasAudio && hasCamera) {
                                viewModel.startCall(
                                    chatId,
                                    friendId,
                                    maskedFriendDisplayName,
                                    friendProfile?.avatarIndex ?: friendAvatarIndex,
                                    "video"
                                )
                            } else {
                                pendingCallType = "video"
                                callPermissionLauncher.launch(
                                    arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
                                )
                            }
                        },
                        modifier = Modifier.testTag("private_video_call_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = "Video Call")
                    }
                    IconButton(
                        onClick = { showWallpaperDialog = true },
                        modifier = Modifier.testTag("chat_wallpaper_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Palette,
                            contentDescription = "Chat Wallpaper Theme"
                        )
                    }
                    if (isListenerTarget) {
                        IconButton(
                            onClick = {
                                exitAfterRating = false
                                showRateListenerDialog = true
                            },
                            modifier = Modifier.testTag("rate_listener_top_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = "Rate Listener",
                                tint = Color(0xFFFFD54F)
                            )
                        }
                    }
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.testTag("private_more_menu")) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("🎨 Change Chat Wallpaper") },
                            onClick = {
                                showMenu = false
                                showWallpaperDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear Chat") },
                            onClick = {
                                showMenu = false
                                viewModel.clearChatLocally(chatId)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Delete Conversation") },
                            onClick = {
                                showMenu = false
                                showDeleteConvConfirm = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Unfollow") },
                            onClick = {
                                showMenu = false
                                showUnfollowConfirm = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Report User") },
                            onClick = {
                                showMenu = false
                                showReportDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Block User", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                viewModel.blockUser(friendId)
                                onBack()
                            }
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
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            ) {
                if (viewModel.isGuestMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp)
                    ) {
                        com.example.ui.components.ContinueWithGoogleButton(
                            modifier = Modifier.fillMaxWidth(),
                            testTag = "private_chat_continue_google_button"
                        )
                    }
                } else if (isBlockedByNotInterested) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("chat_not_interested_disabled_bar"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Is chat mein aage message band hain",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                } else if (isConnected) {
                    val participants = remember(viewModel.currentUserId, friendId) {
                        listOf(viewModel.currentUserId, friendId).sorted()
                    }
                    AnimatedVisibility(
                        visible = showTouchTray,
                        enter = expandVertically() + fadeIn(),
                        exit = shrinkVertically() + fadeOut()
                    ) {
                        RelationshipGestureBar(
                            onSendGesture = { option ->
                                triggerStrongHeartbeatVibration(context, view)
                                pulseEmoji = option.emoji
                                heartbeatPulseTrigger++
                                showTouchTray = false
                                viewModel.sendChatGesture(chatId, participants, option)
                            },
                            onOpenCustomEmojiPicker = {
                                showTouchTray = false
                                showCustomTouchEmojiDialog = true
                            }
                        )
                    }
                    QuickIcebreakerBar(
                        onSendIcebreaker = { starter ->
                            viewModel.sendPrivateMessage(chatId, participants, starter)
                        }
                    )
                    replyingToMessage?.let { quoted ->
                        QuotedReplyPreviewBar(
                            senderName = if (quoted.senderId == viewModel.currentUserId) "You" else quoted.senderName,
                            replyText = quoted.text,
                            onCancel = { replyingToMessage = null }
                        )
                    }
                    VoiceChatInputBar(
                        inputText = inputText,
                        onInputTextChange = { inputText = it },
                        placeholder = "Msg...",
                        inputTestTag = "private_message_input",
                        sendButtonTestTag = "private_send_button",
                        micButtonTestTag = "private_mic_button",
                        playbackController = playbackController,
                        onSendText = { msg ->
                            if (msg.isNotBlank()) {
                                val quoted = replyingToMessage
                                val qText = quoted?.text.orEmpty()
                                val qSender = quoted?.let {
                                    if (it.senderId == viewModel.currentUserId) "You" else it.senderName
                                }.orEmpty()
                                viewModel.sendPrivateMessage(
                                    chatId = chatId,
                                    participantIds = participants,
                                    text = msg,
                                    replyToText = qText,
                                    replyToSenderName = qSender
                                ) {
                                    inputText = ""
                                    replyingToMessage = null
                                }
                            }
                        },
                        onSendVoice = { audioBase64, durationSec ->
                            viewModel.sendPrivateVoiceMessage(
                                chatId = chatId,
                                participantIds = participants,
                                audioBase64 = audioBase64,
                                durationSec = durationSec
                            )
                        },
                        onShowMessage = { msg -> viewModel.showStatusBanner(msg) },
                        showHeartbeatButton = true,
                        onSendHeartbeat = {
                            triggerStrongHeartbeatVibration(context, view)
                            pulseEmoji = "💓"
                            heartbeatPulseTrigger++
                            viewModel.sendHeartbeatTouch(chatId, participants)
                        },
                        isTouchTrayOpen = showTouchTray,
                        onOpenTouchTray = { showTouchTray = !showTouchTray },
                        onOpenCamera = if (com.example.data.AppFeatureFlags.ENABLE_IN_APP_CAMERA && com.example.data.AppFeatureFlags.ENABLE_CHAT_CAMERA_AND_GALLERY) {
                            { showProCamera = true }
                        } else null,
                        onSendMedia = { base64, isVideo ->
                            viewModel.sendDirectSnapToFriend(
                                chat = currentChat ?: PrivateChat(
                                    id = chatId,
                                    user1Id = viewModel.currentUserId,
                                    user2Id = friendId,
                                    user2Name = resolvedFriendDisplayName,
                                    user2AvatarIndex = friendProfile?.avatarIndex ?: friendAvatarIndex,
                                    user2UniqueId = friendUniqueId,
                                    participantIds = participants
                                ),
                                thumbnailBase64 = base64,
                                caption = "",
                                isVideo = isVideo,
                                musicTitle = null,
                                onResult = { success, err ->
                                    if (!success && err.isNotBlank()) {
                                        viewModel.showStatusBanner(err)
                                    }
                                }
                            )
                        },
                        onSendMediaUri = { uri, isVideo ->
                            viewModel.sendPrivateMediaFromUri(
                                context = context,
                                chat = currentChat ?: PrivateChat(
                                    id = chatId,
                                    user1Id = viewModel.currentUserId,
                                    user2Id = friendId,
                                    user2Name = resolvedFriendDisplayName,
                                    user2AvatarIndex = friendProfile?.avatarIndex ?: friendAvatarIndex,
                                    user2UniqueId = friendUniqueId,
                                    participantIds = participants
                                ),
                                uri = uri,
                                caption = "",
                                isVideo = isVideo,
                                musicTitle = null,
                                onResult = { success, err ->
                                    if (!success && err.isNotBlank()) {
                                        viewModel.showStatusBanner(err)
                                    }
                                }
                            )
                        }
                    )
                } else {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = when (connStatus) {
                                    ConnectionStatus.PENDING_RECEIVED ->
                                        "$friendName ne aapko Follow / Chat Request bheji hai."
                                    ConnectionStatus.PENDING_SENT ->
                                        "Follow / Chat Request bheji gayi hai. Accept hone ka intezaar karein."
                                    else ->
                                        "Personal message bhejne ke liye pehle Follow / Chat Request bhejein aur accept hone dein."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            when (connStatus) {
                                ConnectionStatus.PENDING_RECEIVED -> {
                                    Button(onClick = {
                                        connReq?.let { viewModel.acceptFollowRequest(it) }
                                    }) {
                                        Text("Accept Request 🤝")
                                    }
                                }
                                ConnectionStatus.NONE -> {
                                    Button(onClick = {
                                        val target = friendProfile ?: UserPublicProfile(
                                            userId = friendId,
                                            nickname = friendName,
                                            uniqueId = friendUniqueId,
                                            avatarIndex = friendAvatarIndex
                                        )
                                        viewModel.sendFollowRequest(target)
                                    }) {
                                        Text("Follow / Chat Request Bhejein 🤝")
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (!viewModel.isGuestMode) {
                val effectiveFriendMood = if (chatMoodFrom == friendId && chatMoodAt > 0L) {
                    listOf(chatMoodEmoji, chatMoodText).filter { it.isNotBlank() }.joinToString(" ").ifBlank { friendLiveMood }
                } else {
                    friendLiveMood
                }
                LiveMoodChatBar(
                    friendName = resolvedFriendDisplayName,
                    friendMood = effectiveFriendMood,
                    myMood = myLiveMood,
                    isDarkSurface = isDarkAppTheme || selectedWallpaper.isDarkWallpaper(),
                    onClickMyMood = { showMoodPickerDialog = true }
                )
                AnimatedVisibility(
                    visible = friendMoodAlertBanner != null,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    FriendMoodChangeBanner(
                        bannerText = friendMoodAlertBanner.orEmpty(),
                        onDismiss = { friendMoodAlertBanner = null }
                    )
                }
                AnimatedVisibility(
                    visible = showConsentBanner,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut()
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("chat_consent_banner"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Kya aap is chat ko continue karna chahte hain?",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { viewModel.respondToChatConsent(chatId, "interested") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_consent_interested_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Interested", fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.respondToChatConsent(chatId, "not_interested") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("chat_consent_not_interested_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text("Not Interested", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
            if (isListenerSession && !viewModel.isGuestMode) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (freeSessionSecondsLeft > 0) {
                                "🎧 Sukoon Session: ${formatAudioDuration(freeSessionSecondsLeft.toLong())} left"
                            } else {
                                "🎬 First 5 mins free over • Unlock +15m"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(
                                onClick = { showAdSessionUnlockDialog = true },
                                modifier = Modifier.testTag("listener_watch_ad_unlock_btn")
                            ) {
                                Text("+15m (Ad)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            TextButton(
                                onClick = {
                                    exitAfterRating = false
                                    showRateListenerDialog = true
                                },
                                modifier = Modifier.testTag("rate_listener_chip_btn")
                            ) {
                                Text("⭐ Rate Listener", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            if (showNoReplyFallbackBanner) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (!autoFallbackReplyText.isNullOrBlank()) {
                            Text(
                                text = "🌿 Dil Se Sukoon: ${autoFallbackReplyText.orEmpty()}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (autoFallbackReplyText.isNullOrBlank()) {
                                    "Abhi listener busy hain — aapki baat sunne ke liye saathi jud raha hai! ✨"
                                } else {
                                    "Aaram se apni baat yahan continue karein 💛"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = { onSwitchToHostAi(currentChat?.listenerMood.orEmpty()) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.testTag("fallback_switch_host_ai_btn")
                            ) {
                                Text("Dil Se Sukoon ✨", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                ChatWallpaperBackground(
                    theme = selectedWallpaper,
                    isDarkAppTheme = isDarkAppTheme,
                    modifier = Modifier.matchParentSize()
                )

                if (viewModel.isGuestMode) {
                    GuestGoogleCenteredGate()
                } else when (val state = messagesState) {
                    is UiState.Loading -> {
                        Spacer(Modifier.fillMaxSize())
                    }
                    is UiState.Error -> {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(state.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                        }
                    }
                    is UiState.Success -> {
                        val preparedTimeline by produceState(
                            initialValue = PreparedPrivateChatTimeline(),
                            state.data,
                            locallyDeletedIds,
                            clearedAfter,
                            viewModel.currentUserId
                        ) {
                            value = withContext(Dispatchers.Default) {
                                val nowMs = System.currentTimeMillis()
                                val rawVisible = state.data.filter {
                                    it.id !in locallyDeletedIds &&
                                        (it.effectiveTimestampMs().takeIf { ms -> ms > 0L } ?: nowMs) >= clearedAfter
                                }
                                val supersededCallBaseIds = rawVisible.mapNotNull { m ->
                                    val id = m.id
                                    if (id.startsWith("call_") &&
                                        (id.endsWith("_connected") || id.endsWith("_ended") || id.endsWith("_missed"))
                                    ) {
                                        id.substringBeforeLast("_")
                                    } else null
                                }.toSet()
                                val visibleMsgs = rawVisible.filterNot { it.id in supersededCallBaseIds }
                                val unseenIds = visibleMsgs
                                    .filter { it.senderId != viewModel.currentUserId && !it.isSeen }
                                    .map { it.id }
                                val lastMine = visibleMsgs.lastOrNull { it.senderId == viewModel.currentUserId }?.id
                                val rows = mutableListOf<ChatTimelineRow>()
                                var prevDateLabel = ""
                                visibleMsgs.forEach { msg ->
                                    val tsMs = msg.effectiveTimestampMs().takeIf { it > 0L } ?: nowMs
                                    val dateLabel = formatChatDateLabel(tsMs)
                                    if (dateLabel != prevDateLabel) {
                                        prevDateLabel = dateLabel
                                        rows.add(ChatTimelineRow.DateHeader("hdr_${dateLabel}_${msg.id}", dateLabel))
                                    }
                                    rows.add(ChatTimelineRow.MessageRow(msg))
                                }
                                PreparedPrivateChatTimeline(
                                    visible = visibleMsgs,
                                    unseenIncomingIds = unseenIds,
                                    lastMyMsgId = lastMine,
                                    timelineRows = rows
                                )
                            }
                        }
                        val visible = preparedTimeline.visible
                        val unseenIncomingIds = preparedTimeline.unseenIncomingIds
                        val lastMyMsgId = preparedTimeline.lastMyMsgId
                        val timelineRows = preparedTimeline.timelineRows

                        // Automatically mark incoming unseen messages as Seen and update local read timestamp
                        LaunchedEffect(chatId, visible.size, unseenIncomingIds) {
                            val latestMsgMs = visible.lastOrNull()?.effectiveTimestampMs()
                                ?.takeIf { it > 0L } ?: System.currentTimeMillis()
                            viewModel.markChatRead(chatId, maxOf(latestMsgMs, System.currentTimeMillis()))
                            if (unseenIncomingIds.isNotEmpty()) {
                                viewModel.markPrivateMessagesSeen(chatId, visible)
                            }
                        }

                        val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
                        var hasInitialScrolledToBottom by remember(chatId) { mutableStateOf(false) }
                        var prevNewestRowKey by remember(chatId) { mutableStateOf<String?>(null) }
                        var prevOldestRowKey by remember(chatId) { mutableStateOf<String?>(null) }
                        var prevRowCount by remember(chatId) { mutableIntStateOf(0) }
                        var prevImeBottom by remember(chatId) { mutableIntStateOf(0) }

                        LaunchedEffect(timelineRows, imeBottom) {
                            if (timelineRows.isEmpty()) return@LaunchedEffect
                            val firstKey = when (val first = timelineRows.first()) {
                                is ChatTimelineRow.DateHeader -> first.key
                                is ChatTimelineRow.MessageRow -> first.msg.id
                            }
                            val lastKey = when (val last = timelineRows.last()) {
                                is ChatTimelineRow.DateHeader -> last.key
                                is ChatTimelineRow.MessageRow -> last.msg.id
                            }
                            val addedCount = timelineRows.size - prevRowCount
                            val olderPrepended = hasInitialScrolledToBottom &&
                                addedCount > 0 &&
                                prevOldestRowKey != null &&
                                firstKey != prevOldestRowKey &&
                                lastKey == prevNewestRowKey

                            if (!hasInitialScrolledToBottom) {
                                listState.scrollToItem(timelineRows.size - 1)
                                hasInitialScrolledToBottom = true
                            } else if (olderPrepended) {
                                val targetIdx = (listState.firstVisibleItemIndex + addedCount)
                                    .coerceIn(0, timelineRows.size - 1)
                                listState.scrollToItem(targetIdx, listState.firstVisibleItemScrollOffset)
                            } else if (lastKey != prevNewestRowKey || imeBottom > prevImeBottom) {
                                listState.animateScrollToItem(timelineRows.size - 1)
                            }
                            prevOldestRowKey = firstKey
                            prevNewestRowKey = lastKey
                            prevRowCount = timelineRows.size
                            prevImeBottom = imeBottom
                        }

                        val nearOlderMessagesEnd by remember(timelineRows.size) {
                            derivedStateOf {
                                val firstIdx = listState.firstVisibleItemIndex
                                hasInitialScrolledToBottom && visible.size >= 15 && firstIdx <= 3
                            }
                        }
                        LaunchedEffect(nearOlderMessagesEnd, visible.size) {
                            if (nearOlderMessagesEnd) {
                                viewModel.loadMorePrivateMessages(chatId)
                            }
                        }

                        val isDarkWallpaper = isDarkAppTheme || selectedWallpaper.isDarkWallpaper()
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) {
                            items(
                                items = timelineRows,
                                key = { row ->
                                    when (row) {
                                        is ChatTimelineRow.DateHeader -> row.key
                                        is ChatTimelineRow.MessageRow -> row.msg.id
                                    }
                                },
                                contentType = { row ->
                                    when (row) {
                                        is ChatTimelineRow.DateHeader -> "date_header"
                                        is ChatTimelineRow.MessageRow ->
                                            row.msg.messageType.ifBlank { row.msg.type.ifBlank { "text" } }
                                    }
                                }
                            ) { row ->
                                when (row) {
                                    is ChatTimelineRow.DateHeader -> {
                                        DateSeparatorPill(
                                            label = row.label,
                                            isDarkWallpaper = isDarkWallpaper
                                        )
                                    }
                                    is ChatTimelineRow.MessageRow -> {
                                        val msg = row.msg
                                        val isMe = msg.senderId == viewModel.currentUserId
                                        PrivateMessageBubbleItem(
                                            msg = msg,
                                            isMe = isMe,
                                            isLastMyMessage = (msg.id == lastMyMsgId),
                                            isDarkWallpaper = isDarkWallpaper,
                                            playbackController = playbackController,
                                            onDoubleTap = {
                                                viewModel.togglePrivateMessageReaction(chatId, msg, "❤️")
                                            },
                                            onLongPress = {
                                                selectedPrivateMsgForOptions = msg
                                            },
                                            onSwipeToReply = {
                                                replyingToMessage = msg
                                            },
                                            onTapReactionBadge = {
                                                viewModel.togglePrivateMessageReaction(chatId, msg, msg.reaction)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                HeartbeatPulseOverlay(
                    pulseTrigger = heartbeatPulseTrigger,
                    emoji = pulseEmoji,
                    modifier = Modifier.matchParentSize()
                )
            }
        }
    }
}

@Composable
private fun PrivateMessageBubbleItem(
    msg: PrivateMessage,
    isMe: Boolean,
    isLastMyMessage: Boolean,
    isDarkWallpaper: Boolean,
    playbackController: VoicePlaybackController,
    onDoubleTap: () -> Unit,
    onLongPress: () -> Unit,
    onSwipeToReply: () -> Unit,
    onTapReactionBadge: () -> Unit
) {
    val isHeartbeat = msg.messageType == "heartbeat" ||
        msg.messageType == "gesture" ||
        msg.text.contains("Sent a Heartbeat Touch", ignoreCase = true)
    val isStoryReaction = msg.messageType == "story_reaction"
    val timeMs = msg.effectiveTimestampMs()
    val clockLabel = remember(timeMs) {
        formatChatClockTime(timeMs).ifBlank { "Now" }
    }
    val seenTimeLabel = remember(msg.seenAt, timeMs) {
        formatChatClockTime(msg.seenAt.takeIf { it > 0L } ?: timeMs)
    }

    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp,
        topEnd = 18.dp,
        bottomStart = if (isMe) 18.dp else 4.dp,
        bottomEnd = if (isMe) 4.dp else 18.dp
    )
    val incomingBg = if (isDarkWallpaper) Color(0xFF20293D) else Color(0xFFFFFBF7)
    val incomingText = if (isDarkWallpaper) Color(0xFFF1F5F9) else Color(0xFF1E293B)
    val metaColor = when {
        isHeartbeat -> if (isDarkWallpaper) Color.White.copy(alpha = 0.72f) else Color(0xFF475569)
        isMe -> Color.White.copy(alpha = 0.84f)
        else -> incomingText.copy(alpha = 0.62f)
    }
    val seenTickColor = Color(0xFF38BDF8)

    val density = LocalDensity.current
    val swipeThresholdPx = with(density) { 52.dp.toPx() }
    val maxSwipePx = with(density) { 80.dp.toPx() }
    var dragOffsetPx by remember(msg.id) { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(msg.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (dragOffsetPx >= swipeThresholdPx) {
                            onSwipeToReply()
                        }
                        dragOffsetPx = 0f
                    },
                    onDragCancel = { dragOffsetPx = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        val next = (dragOffsetPx + dragAmount).coerceIn(0f, maxSwipePx)
                        dragOffsetPx = next
                    }
                )
            }
    ) {
        if (dragOffsetPx > 12f) {
            Text(
                text = "↩",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary.copy(
                    alpha = (dragOffsetPx / swipeThresholdPx).coerceIn(0.25f, 1f)
                ),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 6.dp)
            )
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(dragOffsetPx.roundToInt(), 0) },
            horizontalAlignment = if (isMe) Alignment.End else Alignment.Start
        ) {
            Box(
                modifier = Modifier
                    .widthIn(max = 286.dp)
                    .padding(bottom = if (msg.reaction.isNotBlank()) 10.dp else 0.dp)
            ) {
                val bubbleModifier = Modifier
                    .clip(bubbleShape)
                    .then(
                        when {
                            isHeartbeat -> Modifier.background(Color.Transparent)
                            isMe -> Modifier.background(
                                Brush.linearGradient(
                                    listOf(Color(0xFF0F766E), Color(0xFF10B981))
                                )
                            )
                            else -> Modifier.background(incomingBg)
                        }
                    )
                    .pointerInput(msg.id) {
                        detectTapGestures(
                            onDoubleTap = { onDoubleTap() },
                            onLongPress = { onLongPress() }
                        )
                    }

                Surface(
                    shape = bubbleShape,
                    color = Color.Transparent,
                    shadowElevation = if (isHeartbeat) 0.dp else if (isMe) 2.dp else 1.dp,
                    border = if (!isMe && !isHeartbeat) {
                        BorderStroke(
                            1.dp,
                            if (isDarkWallpaper) Color.White.copy(alpha = 0.08f) else Color(0xFFE2E8F0)
                        )
                    } else null,
                    modifier = bubbleModifier
                ) {
                    Column(
                        modifier = Modifier.padding(
                            start = if (isHeartbeat) 6.dp else 12.dp,
                            end = if (isHeartbeat) 6.dp else 12.dp,
                            top = if (isHeartbeat) 2.dp else 8.dp,
                            bottom = if (isHeartbeat) 2.dp else 6.dp
                        )
                    ) {
                        if (!isHeartbeat && msg.replyToText.isNotBlank()) {
                            QuotedReplyBubbleHeader(
                                senderName = msg.replyToSenderName,
                                replyText = msg.replyToText,
                                isMe = isMe,
                                isDarkWallpaper = isDarkWallpaper
                            )
                        }
                        if (isHeartbeat) {
                            val emojiOnly = remember(msg.text) { extractLeadingEmoji(msg.text, "💓") }
                            val infiniteTransition = rememberInfiniteTransition(label = "heartbeat_emoji_pulse")
                            val pulseScale by infiniteTransition.animateFloat(
                                initialValue = 0.94f,
                                targetValue = 1.12f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 720),
                                    repeatMode = RepeatMode.Reverse
                                ),
                                label = "heartbeat_emoji_scale"
                            )
                            Text(
                                text = emojiOnly,
                                fontSize = 52.sp,
                                modifier = Modifier
                                    .align(if (isMe) Alignment.End else Alignment.Start)
                                    .scale(pulseScale)
                                    .testTag("heartbeat_emoji_only_${msg.id}")
                            )
                        } else if (
                            msg.messageType == "call_log" ||
                            msg.type == "call_log" ||
                            msg.messageType == "call" ||
                            msg.type == "call" ||
                            msg.storyId?.startsWith("call_log_") == true
                        ) {
                            val isVideoCall = msg.callType.equals("video", ignoreCase = true) ||
                                msg.storyId?.contains("video", ignoreCase = true) == true ||
                                msg.text.contains("Video call", ignoreCase = true)
                            val storyStatusSuffix = msg.storyId
                                ?.takeIf { it.startsWith("call_log_") }
                                ?.substringAfterLast("_", "")
                                .orEmpty()
                            val rawStatus = msg.callStatus
                                .ifBlank { msg.status }
                                .ifBlank { msg.storyPreviewCaption.orEmpty() }
                                .ifBlank { storyStatusSuffix }
                                .lowercase()
                            val statusLabel = when (rawStatus) {
                                "connected" -> "Connected"
                                "ended" -> "Ended"
                                "missed" -> "Missed"
                                else -> "Calling..."
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .padding(vertical = 4.dp)
                                    .testTag("call_log_bubble_${msg.id}")
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isMe) Color.White.copy(alpha = 0.22f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (isVideoCall) Icons.Default.Videocam else Icons.Default.Call,
                                            contentDescription = null,
                                            tint = if (isMe) Color.White else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    val callStrings = com.example.data.LocalAppStrings.current
                                    Text(
                                        text = if (isVideoCall) callStrings.videoCallLabel else callStrings.voiceCallLabel,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = if (isMe) Color.White else incomingText
                                    )
                                    Text(
                                        text = statusLabel,
                                        fontSize = 11.sp,
                                        color = if (isMe) Color.White.copy(alpha = 0.82f) else incomingText.copy(alpha = 0.68f)
                                    )
                                }
                            }
                        } else if (!msg.audioBase64.isNullOrBlank()) {
                            VoiceMessageBubble(
                                messageId = msg.id,
                                audioBase64 = msg.audioBase64,
                                durationSec = msg.durationSec,
                                isMe = isMe,
                                playbackController = playbackController,
                            contentColor = if (isMe || isHeartbeat) Color.White else incomingText,
                            modifier = Modifier.widthIn(min = 200.dp, max = 248.dp)
                        )
                    } else if (
                        isStoryReaction ||
                        msg.messageType == "image" ||
                        msg.messageType == "video" ||
                        !msg.mediaUrl.isNullOrBlank() ||
                        msg.storyThumbnailBase64?.startsWith("http", ignoreCase = true) == true
                    ) {
                        val remoteMediaUrl = msg.mediaUrl?.trim()?.takeIf {
                            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
                        } ?: msg.storyThumbnailBase64?.trim()?.takeIf {
                            it.startsWith("http://", ignoreCase = true) || it.startsWith("https://", ignoreCase = true)
                        }
                        val isVideoMedia = msg.messageType == "video" || msg.storyId == "direct_snap_video"
                        val isDirectSnap = msg.messageType == "image" ||
                            msg.messageType == "video" ||
                            msg.storyId == "direct_snap" ||
                            msg.storyId == "direct_snap_video" ||
                            remoteMediaUrl != null
                        val thumbBitmap = produceState<android.graphics.Bitmap?>(
                            initialValue = null,
                            msg.storyThumbnailBase64,
                            remoteMediaUrl
                        ) {
                            value = if (remoteMediaUrl == null && !msg.storyThumbnailBase64.isNullOrBlank()) {
                                withContext(Dispatchers.Default) {
                                    com.example.ui.components.decodeBase64Bitmap(msg.storyThumbnailBase64)
                                }
                            } else null
                        }.value
                        var showFullSnapDialog by remember { mutableStateOf(false) }

                        if (showFullSnapDialog && (remoteMediaUrl != null || thumbBitmap != null)) {
                            Dialog(
                                onDismissRequest = { showFullSnapDialog = false },
                                properties = DialogProperties(usePlatformDefaultWidth = false)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color.Black)
                                        .clickable { showFullSnapDialog = false }
                                ) {
                                    if (remoteMediaUrl != null) {
                                        val optimizedPreviewUrl = if (isVideoMedia) {
                                            com.example.data.CloudinaryMediaHelper.videoPosterUrl(remoteMediaUrl)
                                                .ifBlank { com.example.data.CloudinaryMediaHelper.optimizeImageUrl(remoteMediaUrl) }
                                        } else {
                                            com.example.data.CloudinaryMediaHelper.optimizeImageUrl(remoteMediaUrl)
                                        }
                                        AsyncImage(
                                            model = optimizedPreviewUrl,
                                            contentDescription = "Full Media Preview",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(16.dp)
                                        )
                                    } else if (thumbBitmap != null) {
                                        androidx.compose.foundation.Image(
                                            bitmap = thumbBitmap.asImageBitmap(),
                                            contentDescription = "Full Snap Preview",
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(16.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { showFullSnapDialog = false },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .statusBarsPadding()
                                            .padding(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Close photo",
                                            tint = Color.White
                                        )
                                    }
                                    if (msg.text.isNotBlank()) {
                                        Surface(
                                            color = Color.Black.copy(alpha = 0.65f),
                                            shape = RoundedCornerShape(16.dp),
                                            modifier = Modifier
                                                .align(Alignment.BottomCenter)
                                                .navigationBarsPadding()
                                                .padding(20.dp)
                                        ) {
                                            Text(
                                                text = msg.text,
                                                color = Color.White,
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (isDirectSnap && (remoteMediaUrl != null || thumbBitmap != null)) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.testTag("direct_snap_bubble_${msg.id}")
                            ) {
                                Text(
                                    text = if (isVideoMedia) "🎥 Video" else "📸 Photo",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isMe) Color.White.copy(alpha = 0.88f) else MaterialTheme.colorScheme.primary
                                )
                                if (remoteMediaUrl != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(width = 190.dp, height = 240.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.Black.copy(alpha = 0.25f))
                                            .clickable { showFullSnapDialog = true }
                                    ) {
                                        val optimizedBubbleUrl = if (isVideoMedia) {
                                            com.example.data.CloudinaryMediaHelper.videoPosterUrl(remoteMediaUrl)
                                                .ifBlank { com.example.data.CloudinaryMediaHelper.optimizeImageUrl(remoteMediaUrl) }
                                        } else {
                                            com.example.data.CloudinaryMediaHelper.optimizeImageUrl(remoteMediaUrl)
                                        }
                                        AsyncImage(
                                            model = optimizedBubbleUrl,
                                            contentDescription = "Chat media",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        if (isVideoMedia) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color.Black.copy(alpha = 0.6f),
                                                modifier = Modifier
                                                    .align(Alignment.Center)
                                                    .size(44.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.PlayArrow,
                                                        contentDescription = "Play video",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(26.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else if (thumbBitmap != null) {
                                    androidx.compose.foundation.Image(
                                        bitmap = thumbBitmap.asImageBitmap(),
                                        contentDescription = "Snap photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(width = 190.dp, height = 240.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable { showFullSnapDialog = true }
                                    )
                                }
                                if (msg.storyPreviewCaption?.isNotBlank() == true && !msg.storyPreviewCaption.startsWith("📸") && !msg.storyPreviewCaption.startsWith("🎥")) {
                                    Text(
                                        text = msg.storyPreviewCaption,
                                        fontSize = 11.sp,
                                        color = if (isMe) Color.White.copy(alpha = 0.85f) else incomingText.copy(alpha = 0.78f)
                                    )
                                }
                                if (msg.text.isNotBlank()) {
                                    Text(
                                        text = msg.text,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = if (isMe) Color.White else incomingText
                                    )
                                }
                            }
                        } else {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.testTag("story_reaction_bubble_${msg.id}")
                            ) {
                                Text(
                                    text = if (isMe) "You reacted to their story" else "Reacted to your story",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isMe) Color.White.copy(alpha = 0.82f) else incomingText.copy(alpha = 0.65f)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isMe) Color.Black.copy(alpha = 0.18f)
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                        )
                                        .padding(6.dp)
                                ) {
                                    if (thumbBitmap != null) {
                                        androidx.compose.foundation.Image(
                                            bitmap = thumbBitmap.asImageBitmap(),
                                            contentDescription = "Story preview",
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 42.dp, height = 56.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                        )
                                    } else {
                                        Box(
                                            modifier = Modifier
                                                .size(width = 38.dp, height = 48.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    Brush.linearGradient(
                                                        listOf(Color(0xFF0E7C61), Color(0xFF3949AB))
                                                    )
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("✨", fontSize = 16.sp)
                                        }
                                    }
                                    Text(
                                        text = msg.storyPreviewCaption?.ifBlank { "Story" } ?: "Story",
                                        fontSize = 11.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (isMe) Color.White.copy(alpha = 0.92f) else incomingText.copy(alpha = 0.85f),
                                        modifier = Modifier.widthIn(max = 175.dp)
                                    )
                                }
                                Text(
                                    text = msg.text,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isMe) Color.White else incomingText
                                )
                            }
                        }
                    } else {
                        Text(
                            text = msg.text,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isHeartbeat) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isMe || isHeartbeat) Color.White else incomingText
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        modifier = Modifier.align(Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = clockLabel,
                            fontSize = 10.sp,
                            color = metaColor,
                            modifier = Modifier.testTag("msg_time_${msg.id}")
                        )
                        if (isMe) {
                            Text(
                                text = if (msg.isSeen) "✓✓" else "✓",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (msg.isSeen) seenTickColor else if (isHeartbeat) metaColor else Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.testTag("msg_seen_tick_${msg.id}")
                            )
                        }
                    }
                }
            }

            if (msg.reaction.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDarkWallpaper) Color(0xFF1E293B) else Color.White,
                    shadowElevation = 2.dp,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .align(if (isMe) Alignment.BottomStart else Alignment.BottomEnd)
                        .offset(x = if (isMe) (-4).dp else 4.dp, y = 10.dp)
                        .testTag("msg_reaction_${msg.id}")
                ) {
                    Text(
                        text = msg.reaction,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }

        if (isMe && isLastMyMessage && msg.isSeen) {
            Text(
                text = if (seenTimeLabel.isNotBlank()) "Seen • $seenTimeLabel" else "Seen",
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = if (isDarkWallpaper) Color(0xFF94A3B8) else Color(0xFF64748B),
                modifier = Modifier
                    .padding(end = 6.dp, top = 2.dp)
                    .testTag("last_msg_seen_label")
            )
        }
        }
    }
}
