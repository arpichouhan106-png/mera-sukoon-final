package com.example.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ConnectionStatus
import com.example.data.PrivateMessage
import com.example.data.UiState
import com.example.data.UserPublicProfile
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.AdMobConfig
import com.example.ui.ads.BannerAdView
import com.example.ui.ads.InterstitialAdDialog
import com.example.ui.components.AvatarBadge
import com.example.ui.components.GuestGoogleCenteredGate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivateChatScreen(
    viewModel: MeraSukoonViewModel,
    chatId: String,
    friendId: String,
    friendName: String,
    friendAvatarIndex: Long,
    friendUniqueId: String,
    onBack: () -> Unit
) {
    LaunchedEffect(chatId) {
        viewModel.setActivePrivateChat(chatId)
    }
    DisposableEffect(chatId) {
        onDispose { viewModel.setActivePrivateChat(null) }
    }

    val messagesState by viewModel.activePrivateMessages.collectAsState()
    val chatRequestsState by viewModel.chatRequests.collectAsState()
    val privateChatsState by viewModel.privateChats.collectAsState()
    val clearedTimestamps by viewModel.clearedTimestamps.collectAsState()
    val locallyDeletedIds by viewModel.locallyDeletedMessageIds.collectAsState()
    val statusBanner by viewModel.statusBannerMessage.collectAsState()
    val clearedAfter = clearedTimestamps[chatId] ?: 0L

    // Keep state references observed so connectionStatus updates reactively
    @Suppress("UNUSED_VARIABLE")
    val currentRequests = (chatRequestsState as? UiState.Success)?.data.orEmpty()
    @Suppress("UNUSED_VARIABLE")
    val currentChats = (privateChatsState as? UiState.Success)?.data.orEmpty()
    val (connStatus, connReq) = viewModel.connectionStateFor(friendId)
    val isConnected = connStatus == ConnectionStatus.ACCEPTED

    var friendProfile by remember { mutableStateOf<UserPublicProfile?>(null) }
    LaunchedEffect(friendId) {
        viewModel.fetchUserProfile(friendId) { friendProfile = it }
    }

    var inputText by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var showDeleteConvConfirm by remember { mutableStateOf(false) }
    var showUnfollowConfirm by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("Abusive or unwanted messages") }
    var selectedPrivateMsgForOptions by remember { mutableStateOf<PrivateMessage?>(null) }
    var showExitInterstitial by remember { mutableStateOf(false) }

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

    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBannerMessage()
        }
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
            title = { Text("Report $friendName") },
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
                    viewModel.reportUser(friendId, friendName, "PRIVATE_CHAT", chatId, reportReason)
                    showReportDialog = false
                }) {
                    Text("Submit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showReportDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConvConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConvConfirm = false },
            title = { Text("Delete Conversation?", fontWeight = FontWeight.Bold) },
            text = { Text("Kya aap $friendName ke saath poori conversation permanently delete karna chahte hain?") },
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
                TextButton(onClick = { showDeleteConvConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showUnfollowConfirm) {
        AlertDialog(
            onDismissRequest = { showUnfollowConfirm = false },
            title = { Text("Unfollow / Remove Friend?", fontWeight = FontWeight.Bold) },
            text = { Text("Kya aap $friendName ko Unfollow / Remove karna chahte hain? Personal messages band ho jayenge.") },
            confirmButton = {
                Button(
                    onClick = {
                        showUnfollowConfirm = false
                        viewModel.unfollowFriend(chatId) { onBack() }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Unfollow & Remove")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnfollowConfirm = false }) { Text("Cancel") }
            }
        )
    }

    selectedPrivateMsgForOptions?.let { msg ->
        val isMyMessage = msg.senderId == viewModel.currentUserId
        AlertDialog(
            onDismissRequest = { selectedPrivateMsgForOptions = null },
            title = { Text("Message Options") },
            text = { Text("\"${msg.text.take(60)}\"") },
            confirmButton = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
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
                    Text("Cancel")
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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AvatarBadge(
                            avatarIndex = friendProfile?.avatarIndex ?: friendAvatarIndex,
                            avatarBase64 = friendProfile?.avatarBase64,
                            size = 38.dp,
                            showOnlineDot = true,
                            isOnline = friendProfile?.online ?: false
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = friendProfile?.nickname ?: friendName,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Text(
                                text = "$friendUniqueId • ${if (friendProfile?.online == true) "Online" else "Offline"}",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { handleGracefulExit() }, modifier = Modifier.testTag("private_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = { showMenu = true }, modifier = Modifier.testTag("private_more_menu")) {
                        Icon(Icons.Default.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(
                        expanded = showMenu,
                        onDismissRequest = { showMenu = false }
                    ) {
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
                            text = { Text("Unfollow / Remove Friend") },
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
                BannerAdView()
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
                } else if (isConnected) {
                    VoiceChatInputBar(
                        inputText = inputText,
                        onInputTextChange = { inputText = it },
                        placeholder = "Apni baat likhein...",
                        inputTestTag = "private_message_input",
                        sendButtonTestTag = "private_send_button",
                        micButtonTestTag = "private_mic_button",
                        playbackController = playbackController,
                        onSendText = { msg ->
                            if (msg.isNotBlank()) {
                                val participants = listOf(viewModel.currentUserId, friendId).sorted()
                                viewModel.sendPrivateMessage(chatId, participants, msg) {
                                    inputText = ""
                                }
                            }
                        },
                        onSendVoice = { audioBase64, durationSec ->
                            val participants = listOf(viewModel.currentUserId, friendId).sorted()
                            viewModel.sendPrivateVoiceMessage(
                                chatId = chatId,
                                participantIds = participants,
                                audioBase64 = audioBase64,
                                durationSec = durationSec
                            )
                        },
                        onShowMessage = { msg -> viewModel.showStatusBanner(msg) }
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (viewModel.isGuestMode) {
                GuestGoogleCenteredGate()
            } else when (val state = messagesState) {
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
                    val visible = state.data.filter {
                        it.id !in locallyDeletedIds &&
                            (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= clearedAfter
                    }
                    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
                    LaunchedEffect(visible.size, imeBottom) {
                        if (visible.isNotEmpty()) {
                            listState.animateScrollToItem(visible.size - 1)
                        }
                    }

                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 10.dp)
                    ) {
                        items(visible, key = { it.id }) { msg ->
                            val isMe = msg.senderId == viewModel.currentUserId
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = if (isMe) Arrangement.End else Arrangement.Start
                            ) {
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
                                                onLongPress = { selectedPrivateMsgForOptions = msg }
                                            )
                                        }
                                ) {
                                    if (!msg.audioBase64.isNullOrBlank()) {
                                        VoiceMessageBubble(
                                            messageId = msg.id,
                                            audioBase64 = msg.audioBase64,
                                            durationSec = msg.durationSec,
                                            isMe = isMe,
                                            playbackController = playbackController,
                                            modifier = Modifier
                                                .widthIn(min = 200.dp, max = 248.dp)
                                                .padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    } else {
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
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
