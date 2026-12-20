package com.example.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.ANONYMOUS_ROOM_DISPLAY_NAME
import com.example.data.ConnectionStatus
import com.example.data.GUPSHUP_MESSAGE_LIFETIME_MS
import com.example.data.GUPSHUP_MESSAGE_MAX_COUNT
import com.example.data.RoomMessage
import com.example.data.UiState
import com.example.data.UserPublicProfile
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.AdMobConfig
import com.example.ui.ads.InterstitialAdDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.components.AvatarBadge
import com.example.ui.components.CommunityRulesDialog
import com.example.ui.components.FoundingVipBadge
import com.example.ui.components.GuestGoogleGateDialog
import com.example.ui.components.SundayVipWinnerBadge
import com.example.ui.profile.FullHdDpViewerDialog
import com.example.ui.stories.MeraSukoonProCamera
import kotlinx.coroutines.delay

private const val GUPSHUP_PERIODIC_AD_INTERVAL_MS = 12 * 60 * 1000L // 12 minutes
private const val TYPING_IDLE_BREAK_MS = 8_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatRoomScreen(
    viewModel: MeraSukoonViewModel,
    roomId: String,
    roomTitle: String,
    onBack: () -> Unit,
    onOpenAiChat: () -> Unit,
    onStartPrivateChat: (String, String, String, Long, String) -> Unit
) {
    LaunchedEffect(roomId) {
        viewModel.setActiveRoom(roomId)
    }
    DisposableEffect(roomId) {
        onDispose { viewModel.setActiveRoom(null) }
    }

    val roomMessagesState by viewModel.activeRoomMessages.collectAsState()
    val privateInfoState by viewModel.myPrivateInfo.collectAsState()
    val privateChatsState by viewModel.privateChats.collectAsState()
    val chatRequestsState by viewModel.chatRequests.collectAsState()
    val clearedTimestamps by viewModel.clearedTimestamps.collectAsState()
    val locallyDeletedIds by viewModel.locallyDeletedMessageIds.collectAsState()
    val migratedGuestIds by viewModel.migratedGuestIds.collectAsState()
    val statusBanner by viewModel.statusBannerMessage.collectAsState()

    val blockedIds = (privateInfoState as? UiState.Success)?.data?.blockedUserIds.orEmpty()
    val clearedAfter = clearedTimestamps[roomId] ?: 0L

    var inputText by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showRulesDialog by remember { mutableStateOf(false) }
    var showOwnerClearRoomDialog by remember { mutableStateOf(false) }
    var selectedMessageForProfile by remember { mutableStateOf<RoomMessage?>(null) }
    var selectedMessageForOptions by remember { mutableStateOf<RoomMessage?>(null) }
    var replyingToRoomMessage by remember { mutableStateOf<RoomMessage?>(null) }
    var showReportDialogFor by remember { mutableStateOf<Pair<String, String>?>(null) }
    var reportReason by remember { mutableStateOf("Abusive or spam messages") }
    var showExitInterstitial by remember { mutableStateOf(false) }
    var showPeriodicInterstitial by remember { mutableStateOf(false) }
    var showGuestGoogleGate by remember { mutableStateOf(false) }
    var selectedVoiceEffect by remember { mutableStateOf(MagicVoiceEffect.NORMAL) }
    var showMagicVoicePicker by remember { mutableStateOf(false) }
    var showProCamera by remember { mutableStateOf(false) }
    var lastTypingAtMs by remember { mutableLongStateOf(0L) }
    var elapsedActiveRoomMs by remember { mutableLongStateOf(0L) }
    var isRoomResumed by remember { mutableStateOf(true) }
    var currentWallTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isAnonymousMode by remember { mutableStateOf(false) }
    var antakshariWinnerUserId by remember { mutableStateOf("") }
    var antakshariWinnerName by remember { mutableStateOf("") }
    val senderProfilesCache = remember { mutableStateMapOf<String, UserPublicProfile?>() }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isRoomResumed = true
                Lifecycle.Event.ON_PAUSE -> isRoomResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(isRoomResumed) {
        while (isRoomResumed) {
            currentWallTimeMs = System.currentTimeMillis()
            delay(60_000L)
        }
    }

    fun handleGracefulExit() {
        if (AdMobConfig.shouldShowExitInterstitial()) {
            showExitInterstitial = true
        } else {
            onBack()
        }
    }

    BackHandler { handleGracefulExit() }

    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val playbackController = rememberVoicePlaybackController(
        onError = { msg -> viewModel.showStatusBanner(msg) }
    )

    // Safe 12-minute periodic interstitial timer while active in GupShup Room
    LaunchedEffect(
        isRoomResumed,
        showPeriodicInterstitial,
        showExitInterstitial,
        showRulesDialog,
        showGuestGoogleGate,
        selectedMessageForProfile,
        selectedMessageForOptions,
        showReportDialogFor
    ) {
        val anyDialogOpen = showRulesDialog ||
            showGuestGoogleGate ||
            selectedMessageForProfile != null ||
            selectedMessageForOptions != null ||
            showReportDialogFor != null
        while (isRoomResumed && !showPeriodicInterstitial && !showExitInterstitial) {
            delay(1_000L)
            elapsedActiveRoomMs += 1_000L
            if (elapsedActiveRoomMs >= GUPSHUP_PERIODIC_AD_INTERVAL_MS && !anyDialogOpen) {
                val idleSinceTyping = inputText.isBlank() ||
                    (System.currentTimeMillis() - lastTypingAtMs) >= TYPING_IDLE_BREAK_MS
                val audioQuiet = !playbackController.isPlaying
                if (idleSinceTyping && audioQuiet) {
                    showPeriodicInterstitial = true
                    break
                }
            }
        }
    }

    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBannerMessage()
        }
    }

    if (showGuestGoogleGate) {
        GuestGoogleGateDialog(onDismiss = { showGuestGoogleGate = false })
    }

    if (showRulesDialog) {
        CommunityRulesDialog(onDismiss = { showRulesDialog = false })
    }

    if (showOwnerClearRoomDialog) {
        AlertDialog(
            onDismissRequest = { showOwnerClearRoomDialog = false },
            title = {
                Text(
                    text = "🧹 Clear Room Chat",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text("Kya aap GupShup Room ke sabhi purane messages saaf karna chahti hain?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showOwnerClearRoomDialog = false
                        viewModel.clearRoomMessagesForEveryone(roomId)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error
                    ),
                    modifier = Modifier.testTag("confirm_owner_clear_room_button")
                ) {
                    Text("Saaf Karein", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showOwnerClearRoomDialog = false },
                    modifier = Modifier.testTag("cancel_owner_clear_room_button")
                ) {
                    Text("Cancel")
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

    if (showPeriodicInterstitial) {
        InterstitialAdDialog(
            onDismiss = {
                showPeriodicInterstitial = false
                elapsedActiveRoomMs = 0L
            }
        )
    }

    var fullHdMsgDpPreview by remember { mutableStateOf<RoomMessage?>(null) }
    fullHdMsgDpPreview?.let { msgPreview ->
        FullHdDpViewerDialog(
            nickname = msgPreview.senderName,
            uniqueId = msgPreview.senderUniqueId,
            avatarIndex = msgPreview.senderAvatarIndex,
            avatarBase64 = msgPreview.senderAvatarBase64,
            onDismiss = { fullHdMsgDpPreview = null }
        )
    }

    // Mini-Profile Card (ONLY Nickname, DP, Unique ID — Instagram Follow/Request gated)
    selectedMessageForProfile?.let { msg ->
        // Re-read chatRequestsState so button reflects live request state
        @Suppress("UNUSED_VARIABLE")
        val requests = (chatRequestsState as? UiState.Success)?.data.orEmpty()
        val (connStatus, connReq) = viewModel.connectionStateFor(msg.senderId)

        Dialog(onDismissRequest = { selectedMessageForProfile = null }) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val modalSenderProfile = senderProfilesCache[msg.senderId]
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { fullHdMsgDpPreview = msg }
                    ) {
                        AvatarBadge(
                            avatarIndex = msg.senderAvatarIndex,
                            avatarBase64 = msg.senderAvatarBase64,
                            size = 76.dp,
                            showOnlineDot = true,
                            isOnline = true,
                            isVip = modalSenderProfile?.hasGoldenVipLook() == true
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = msg.senderName,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (modalSenderProfile?.isFoundingVip == true || modalSenderProfile?.isSundayVipWinner == true) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (modalSenderProfile.isFoundingVip) {
                                FoundingVipBadge(vipNumber = modalSenderProfile.vipNumber, compact = true)
                            }
                            if (modalSenderProfile.isSundayVipWinner) {
                                SundayVipWinnerBadge(compact = true)
                            }
                        }
                    }
                    Text(
                        text = msg.senderUniqueId,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    val friendProfile = UserPublicProfile(
                        userId = msg.senderId,
                        nickname = msg.senderName,
                        uniqueId = msg.senderUniqueId,
                        avatarIndex = msg.senderAvatarIndex,
                        avatarBase64 = msg.senderAvatarBase64
                    )

                    when (connStatus) {
                        ConnectionStatus.ACCEPTED -> {
                            Button(
                                onClick = {
                                    selectedMessageForProfile = null
                                    viewModel.startPrivateChatWith(friendProfile) { chatId ->
                                        onStartPrivateChat(
                                            chatId,
                                            msg.senderId,
                                            msg.senderName,
                                            msg.senderAvatarIndex,
                                            msg.senderUniqueId
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mini_profile_private_chat_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Open Private Chat 💬")
                            }
                        }
                        ConnectionStatus.PENDING_SENT -> {
                            Text(
                                text = "Follow / Chat Request Pending...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            if (connReq != null) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.declineOrCancelRequest(connReq.id)
                                        selectedMessageForProfile = null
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
                                    selectedMessageForProfile = null
                                    if (connReq != null) {
                                        viewModel.acceptFollowRequest(connReq) { chatId ->
                                            onStartPrivateChat(
                                                chatId,
                                                msg.senderId,
                                                msg.senderName,
                                                msg.senderAvatarIndex,
                                                msg.senderUniqueId
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mini_profile_accept_request_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Accept Request & Chat 🤝")
                            }
                        }
                        ConnectionStatus.NONE -> {
                            Button(
                                onClick = {
                                    selectedMessageForProfile = null
                                    if (viewModel.isGuestMode) {
                                        showGuestGoogleGate = true
                                    } else {
                                        viewModel.sendFollowRequest(friendProfile)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mini_profile_private_chat_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (viewModel.isGuestMode) "Follow" else "Follow / Chat Request Bhejein 🤝")
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        TextButton(onClick = {
                            val target = msg.senderId to msg.senderName
                            selectedMessageForProfile = null
                            showReportDialogFor = target
                        }) {
                            Text("Report", color = MaterialTheme.colorScheme.error)
                        }
                        TextButton(onClick = {
                            viewModel.blockUser(msg.senderId)
                            selectedMessageForProfile = null
                        }) {
                            Text("Block", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { selectedMessageForProfile = null }) {
                        Text("Close")
                    }
                }
            }
        }
    }

    showReportDialogFor?.let { (targetUid, targetName) ->
        AlertDialog(
            onDismissRequest = { showReportDialogFor = null },
            title = { Text("Report $targetName") },
            text = {
                Column {
                    Text("Kripya report ka kaaran likhein:", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        singleLine = false,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.reportUser(targetUid, targetName, "PUBLIC_ROOM", roomId, reportReason)
                    showReportDialogFor = null
                }) {
                    Text("Submit Report")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialogFor = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    selectedMessageForOptions?.let { msg ->
        val isMyMessage = msg.senderId == viewModel.currentUserId || msg.senderId in migratedGuestIds
        AlertDialog(
            onDismissRequest = { selectedMessageForOptions = null },
            title = { Text("Message Options") },
            text = { Text("\"${MagicVoiceEffect.stripTag(msg.text).take(60)}\"") },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = {
                            replyingToRoomMessage = msg
                            selectedMessageForOptions = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("room_reply_button")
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
                                viewModel.deleteMessageForEveryone(roomId, msg.id, isRoom = true)
                                selectedMessageForOptions = null
                            },
                            modifier = Modifier.fillMaxWidth().testTag("delete_for_everyone_button")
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
                            selectedMessageForOptions = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("delete_for_me_button")
                    ) {
                        Text("Delete for Me")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedMessageForOptions = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showProCamera) {
        val acceptedChats = remember(privateChatsState, blockedIds, viewModel.currentUserId) {
            (privateChatsState as? UiState.Success)?.data.orEmpty().filter { chat ->
                val otherId = if (chat.user1Id == viewModel.currentUserId) chat.user2Id else chat.user1Id
                otherId.isNotBlank() && otherId !in blockedIds
            }
        }
        val availableFriends = remember(acceptedChats, viewModel.currentUserId) {
            acceptedChats.map { chat ->
                val isU1 = chat.user1Id == viewModel.currentUserId
                val friendId = if (isU1) chat.user2Id else chat.user1Id
                val friendName = (if (isU1) chat.user2Name else chat.user1Name).ifBlank { "Dost" }
                val handle = (if (isU1) chat.user2UniqueId else chat.user1UniqueId).trim()
                friendId to if (handle.isNotBlank()) "$friendName ($handle)" else friendName
            }.distinctBy { it.first }
        }
        MeraSukoonProCamera(
            remainingPostsToday = viewModel.remainingDailyPostsAndStories(),
            acceptedChats = acceptedChats,
            currentUserId = viewModel.currentUserId,
            availableFriends = availableFriends,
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
            onShowMessage = { msg -> viewModel.showStatusBanner(msg) },
            onDismiss = { showProCamera = false }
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
                    Column {
                        Text(roomTitle, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            text = if (isAnonymousMode) {
                                "🎭 Gupt Mode Active • Identity Hidden"
                            } else {
                                "Live Public Room • Tap user to Follow"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { handleGracefulExit() }, modifier = Modifier.testTag("room_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val isOwnerUser = viewModel.isOwner || 
                        viewModel.currentUserEmail.trim().equals("arpichouhan106@gmail.com", true) ||
                        runCatching { com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.email }.getOrNull()?.trim()?.equals("arpichouhan106@gmail.com", true) == true
                    if (isOwnerUser) {
                        TextButton(
                            onClick = { showOwnerClearRoomDialog = true },
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("owner_clear_room_button")
                        ) {
                            Text(
                                text = "🧹 Clear",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                    IconButton(
                        onClick = { showRulesDialog = true },
                        modifier = Modifier.testTag("community_rules_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = "Community Rules"
                        )
                    }
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.testTag("room_more_menu")) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
                        val lastOtherSender = (roomMessagesState as? UiState.Success)?.data
                            ?.lastOrNull { it.senderId != viewModel.currentUserId }
                        DropdownMenuItem(
                            text = { Text("Community Rules (Suraksha Niyam)") },
                            onClick = {
                                showMenu = false
                                showRulesDialog = true
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Clear Chat") },
                            onClick = {
                                showMenu = false
                                viewModel.clearChatLocally(roomId)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Report User") },
                            onClick = {
                                showMenu = false
                                if (lastOtherSender != null) {
                                    val reportTargetName = if (lastOtherSender.isGuptAnonymous()) {
                                        ANONYMOUS_ROOM_DISPLAY_NAME
                                    } else {
                                        lastOtherSender.senderName
                                    }
                                    showReportDialogFor = lastOtherSender.senderId to reportTargetName
                                } else {
                                    showReportDialogFor = "room_general" to roomTitle
                                }
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Block User", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                showMenu = false
                                if (lastOtherSender != null) {
                                    viewModel.blockUser(lastOtherSender.senderId)
                                }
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
                if (showMagicVoicePicker) {
                    MagicVoiceSelectorStrip(
                        selectedEffect = selectedVoiceEffect,
                        onSelectEffect = { effect ->
                            selectedVoiceEffect = effect
                        },
                        onDismiss = { showMagicVoicePicker = false }
                    )
                }
                replyingToRoomMessage?.let { quoted ->
                    val isOwnQuoted = quoted.senderId == viewModel.currentUserId || quoted.senderId in migratedGuestIds
                    val quotedName = when {
                        isOwnQuoted -> "You"
                        quoted.isGuptAnonymous() -> ANONYMOUS_ROOM_DISPLAY_NAME
                        else -> quoted.senderName
                    }
                    QuotedReplyPreviewBar(
                        senderName = quotedName,
                        replyText = MagicVoiceEffect.stripTag(quoted.text),
                        onCancel = { replyingToRoomMessage = null }
                    )
                }
                VoiceChatInputBar(
                    inputText = inputText,
                    onInputTextChange = {
                        inputText = it
                        lastTypingAtMs = System.currentTimeMillis()
                    },
                    placeholder = "Hindi ya Hinglish mein likhein...",
                    inputTestTag = "room_message_input",
                    sendButtonTestTag = "room_send_button",
                    micButtonTestTag = "room_mic_button",
                    playbackController = playbackController,
                    previewPitch = selectedVoiceEffect.pitch,
                    previewSpeed = selectedVoiceEffect.speed,
                    voiceEffectLabel = selectedVoiceEffect.shortBadgeLabel,
                    magicVoiceAccessory = {
                        val isFxActive = selectedVoiceEffect != MagicVoiceEffect.NORMAL
                        Surface(
                            shape = CircleShape,
                            color = if (isFxActive || showMagicVoicePicker) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isFxActive || showMagicVoicePicker) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable(
                                    role = Role.Button,
                                    onClickLabel = "Magic Voice Changer"
                                ) { showMagicVoicePicker = !showMagicVoicePicker }
                                .semantics {
                                    contentDescription = "Magic Voice Changer (${selectedVoiceEffect.displayName})"
                                }
                                .testTag("room_magic_voice_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (isFxActive) selectedVoiceEffect.emoji else "🎭",
                                    fontSize = 19.sp
                                )
                            }
                        }
                    },
                    onSendText = { msg ->
                        if (msg.isNotBlank()) {
                            val quoted = replyingToRoomMessage
                            val isOwnQuoted = quoted != null && (quoted.senderId == viewModel.currentUserId || quoted.senderId in migratedGuestIds)
                            val qText = quoted?.let { MagicVoiceEffect.stripTag(it.text) }.orEmpty()
                            val qSender = quoted?.let {
                                when {
                                    isOwnQuoted -> "You"
                                    it.isGuptAnonymous() -> ANONYMOUS_ROOM_DISPLAY_NAME
                                    else -> it.senderName
                                }
                            }.orEmpty()
                            viewModel.sendRoomMessage(
                                roomId = roomId,
                                text = msg,
                                replyToText = qText,
                                replyToSenderName = qSender,
                                isAnonymous = isAnonymousMode
                            ) {
                                inputText = ""
                                replyingToRoomMessage = null
                            }
                        }
                    },
                    onSendVoice = { audioBase64, durationSec ->
                        viewModel.sendRoomVoiceMessage(
                            roomId = roomId,
                            audioBase64 = audioBase64,
                            durationSec = durationSec,
                            voiceEffectTag = selectedVoiceEffect.tagCode,
                            isAnonymous = isAnonymousMode
                        )
                        showMagicVoicePicker = false
                    },
                    onShowMessage = { msg -> viewModel.showStatusBanner(msg) },
                    onOpenCamera = if (!viewModel.isGuestMode) {
                        { showProCamera = true }
                    } else null
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // 1-Tap Show My @ID vs Gupt (Anonymous) Mode Toggle Pill
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val showIdSelected = !isAnonymousMode
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (showIdSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                Color.Transparent
                            },
                            shadowElevation = if (showIdSelected) 2.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(role = Role.RadioButton) {
                                    isAnonymousMode = false
                                }
                                .testTag("room_identity_toggle_show_id")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "👤 Show @ID",
                                    fontSize = 13.sp,
                                    fontWeight = if (showIdSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (showIdSelected) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        val guptSelected = isAnonymousMode
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = if (guptSelected) {
                                Color(0xFF5E35B1)
                            } else {
                                Color.Transparent
                            },
                            shadowElevation = if (guptSelected) 2.dp else 0.dp,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(24.dp))
                                .clickable(role = Role.RadioButton) {
                                    isAnonymousMode = true
                                }
                                .testTag("room_identity_toggle_gupt")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "🎭 Gupt Mode",
                                    fontSize = 13.sp,
                                    fontWeight = if (guptSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (guptSelected) {
                                        Color.White
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (isAnonymousMode) {
                    Text(
                        text = "Gupt Mode ON • Messages posted as $ANONYMOUS_ROOM_DISPLAY_NAME",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF5E35B1),
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(start = 10.dp, top = 4.dp)
                    )
                }
            }

            // Clean Community Rules banner at top of GupShup Room
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp)
                    .clickable { showRulesDialog = true }
                    .testTag("gupshup_rules_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Suraksha Niyam: Gali-galoch aur personal number share karna mana hai.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                    Text(
                        text = "Rules",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                }
            }

            // Expandable Real-Time Multiplayer Live Games bar (Quiz, Antakshari + Voice Mic, Tambola)
            val liveSettings by viewModel.liveSettings.collectAsState()
            val myProfileState by viewModel.myPublicProfile.collectAsState()
            val currentPlayerName = (myProfileState as? UiState.Success)?.data?.publicDisplayName()?.takeIf { it.isNotBlank() } ?: "Dost"
            if (liveSettings.isGupShupGamesEnabled) {
                GupShupGamesBar(
                    roomId = roomId,
                    currentUserId = viewModel.currentUserId,
                    currentUserName = currentPlayerName,
                    isGuestMode = viewModel.isGuestMode,
                    isRoomResumed = isRoomResumed,
                    isAnonymousMode = isAnonymousMode,
                    onAntakshariWinnerUpdated = { wId, wName ->
                        antakshariWinnerUserId = wId
                        antakshariWinnerName = wName
                    },
                    onShareToRoom = { shareText ->
                        viewModel.sendRoomMessage(
                            roomId = roomId,
                            text = shareText,
                            isAnonymous = isAnonymousMode
                        )
                    },
                    onSendVoiceToRoom = { audioBase64, durationSec, effectTag ->
                        viewModel.sendRoomVoiceMessage(
                            roomId = roomId,
                            audioBase64 = audioBase64,
                            durationSec = durationSec,
                            voiceEffectTag = effectTag,
                            isAnonymous = isAnonymousMode
                        )
                    },
                    onShowMessage = { msg -> viewModel.showStatusBanner(msg) }
                )
            }

            when (val state = roomMessagesState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(state.message, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(16.dp))
                    }
                }
                is UiState.Success -> {
                    val expiryCutoffMs = currentWallTimeMs - GUPSHUP_MESSAGE_LIFETIME_MS
                    val visibleMessages = state.data.filter { msg ->
                        val msgTimeMs = msg.effectiveCreatedAtMs(currentWallTimeMs)
                        msg.id !in locallyDeletedIds &&
                            msg.senderId !in blockedIds &&
                            msgTimeMs >= clearedAfter &&
                            msgTimeMs >= expiryCutoffMs
                    }.takeLast(GUPSHUP_MESSAGE_MAX_COUNT)

                    val hasOtherOnline = visibleMessages.any { it.senderId != viewModel.currentUserId }
                    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)

                    LaunchedEffect(visibleMessages.size, imeBottom) {
                        if (visibleMessages.isNotEmpty()) {
                            listState.animateScrollToItem(visibleMessages.size - 1)
                        }
                    }

                    if (!hasOtherOnline) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .testTag("empty_room_saathi_banner")
                                .clickable(onClick = onOpenAiChat)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Abhi koi user online nahi hai? Dil Se Sukoon se dil ki baat karein! ✨",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    if (visibleMessages.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Is room mein pehla message bhejein aur GupShup shuru karein! ☕",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.outline,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(24.dp)
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .padding(horizontal = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(vertical = 10.dp)
                        ) {
                            items(visibleMessages, key = { it.id }) { msg ->
                                val isMe = msg.senderId == viewModel.currentUserId || msg.senderId in migratedGuestIds
                                val isAnonMsg = msg.isGuptAnonymous()
                                val cachedSenderProfile = if (!isAnonMsg) senderProfilesCache[msg.senderId] else null
                                LaunchedEffect(msg.senderId, isAnonMsg) {
                                    if (!isAnonMsg && msg.senderId.isNotBlank() && !senderProfilesCache.containsKey(msg.senderId)) {
                                        viewModel.fetchUserProfile(msg.senderId) { loaded ->
                                            senderProfilesCache[msg.senderId] = loaded
                                        }
                                    }
                                }
                                val isLiveWinner = (!isAnonMsg && antakshariWinnerUserId.isNotBlank() && msg.senderId == antakshariWinnerUserId) ||
                                    (isAnonMsg && antakshariWinnerName == ANONYMOUS_ROOM_DISPLAY_NAME)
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
                                                        replyingToRoomMessage = msg
                                                    }
                                                    dragOffsetPx = 0f
                                                },
                                                onDragCancel = { dragOffsetPx = 0f },
                                                onHorizontalDrag = { _, dragAmount ->
                                                    dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(0f, maxSwipePx)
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
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .offset { IntOffset(dragOffsetPx.roundToInt(), 0) },
                                        horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start,
                                        verticalAlignment = Alignment.Bottom
                                    ) {
                                        if (!isMe) {
                                            if (isAnonMsg) {
                                                Surface(
                                                    shape = CircleShape,
                                                    color = Color(0xFFEDE7F6),
                                                    border = BorderStroke(1.dp, Color(0xFF5E35B1).copy(alpha = 0.45f)),
                                                    modifier = Modifier
                                                        .padding(end = 6.dp)
                                                        .size(32.dp)
                                                        .clip(CircleShape)
                                                        .clickable {
                                                            viewModel.showStatusBanner("Yeh $ANONYMOUS_ROOM_DISPLAY_NAME hain — Gupt Mode active hai.")
                                                        }
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(text = "🎭", fontSize = 15.sp)
                                                    }
                                                }
                                            } else {
                                                AvatarBadge(
                                                    avatarIndex = msg.senderAvatarIndex,
                                                    avatarBase64 = msg.senderAvatarBase64,
                                                    size = 32.dp,
                                                    isVip = cachedSenderProfile?.hasGoldenVipLook() == true,
                                                    modifier = Modifier
                                                        .padding(end = 6.dp)
                                                        .clickable { selectedMessageForProfile = msg }
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(
                                                topStart = 16.dp,
                                                topEnd = 16.dp,
                                                bottomStart = if (isMe) 16.dp else 4.dp,
                                                bottomEnd = if (isMe) 4.dp else 16.dp
                                            ),
                                            color = if (isMe) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                                            tonalElevation = 1.dp,
                                            modifier = Modifier
                                                .widthIn(max = 280.dp)
                                                .pointerInput(msg.id) {
                                                    detectTapGestures(
                                                        onLongPress = { selectedMessageForOptions = msg }
                                                    )
                                                }
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                                if (!isMe) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        if (isAnonMsg) {
                                                            Text(
                                                                text = ANONYMOUS_ROOM_DISPLAY_NAME,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color(0xFF5E35B1),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier.weight(1f, fill = false)
                                                            )
                                                        } else {
                                                            Text(
                                                                text = "${msg.senderName} (${msg.senderUniqueId})",
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = MaterialTheme.colorScheme.primary,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis,
                                                                modifier = Modifier
                                                                    .weight(1f, fill = false)
                                                                    .clickable {
                                                                        selectedMessageForProfile = msg
                                                                    }
                                                            )
                                                            if (cachedSenderProfile?.isFoundingVip == true) {
                                                                FoundingVipBadge(
                                                                    vipNumber = cachedSenderProfile.vipNumber,
                                                                    compact = true
                                                                )
                                                            }
                                                            if (cachedSenderProfile?.isSundayVipWinner == true) {
                                                                SundayVipWinnerBadge(compact = true)
                                                            }
                                                        }
                                                        if (isLiveWinner) {
                                                            Surface(
                                                                shape = RoundedCornerShape(8.dp),
                                                                color = Color(0xFFFFF8E1),
                                                                border = BorderStroke(1.dp, Color(0xFFFFB300)),
                                                                modifier = Modifier.testTag("room_live_winner_badge")
                                                            ) {
                                                                Text(
                                                                    text = "🏆 Live Winner",
                                                                    fontSize = 9.sp,
                                                                    fontWeight = FontWeight.ExtraBold,
                                                                    color = Color(0xFF6D4C00),
                                                                    maxLines = 1,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                } else if (isAnonMsg || isLiveWinner) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        if (isAnonMsg) {
                                                            Text(
                                                                text = "$ANONYMOUS_ROOM_DISPLAY_NAME (You)",
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = Color(0xFF5E35B1),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        if (isLiveWinner) {
                                                            Surface(
                                                                shape = RoundedCornerShape(8.dp),
                                                                color = Color(0xFFFFF8E1),
                                                                border = BorderStroke(1.dp, Color(0xFFFFB300)),
                                                                modifier = Modifier.testTag("room_live_winner_badge")
                                                            ) {
                                                                Text(
                                                                    text = "🏆 Live Winner",
                                                                    fontSize = 9.sp,
                                                                    fontWeight = FontWeight.ExtraBold,
                                                                    color = Color(0xFF6D4C00),
                                                                    maxLines = 1,
                                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(2.dp))
                                                }
                                                if (msg.replyToText.isNotBlank()) {
                                                    QuotedReplyBubbleHeader(
                                                        senderName = msg.replyToSenderName,
                                                        replyText = msg.replyToText,
                                                        isMe = false,
                                                        isDarkWallpaper = false
                                                    )
                                                }
                                                if (!msg.audioBase64.isNullOrBlank()) {
                                                    val voiceFx = MagicVoiceEffect.parseFromText(msg.text)
                                                    VoiceMessageBubble(
                                                        messageId = msg.id,
                                                        audioBase64 = msg.audioBase64,
                                                        durationSec = msg.durationSec,
                                                        isMe = isMe,
                                                        playbackController = playbackController,
                                                        voicePitch = voiceFx.pitch,
                                                        voiceSpeed = voiceFx.speed,
                                                        voiceEffectLabel = voiceFx.shortBadgeLabel,
                                                        modifier = Modifier.widthIn(min = 200.dp, max = 248.dp)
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
                }
            }
        }
    }
}
