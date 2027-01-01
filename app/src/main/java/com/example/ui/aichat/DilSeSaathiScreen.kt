package com.example.ui.aichat

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ai.SaathiStyle
import com.example.data.HostChatMessage
import com.example.data.UiState
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.AdMobConfig
import com.example.ui.ads.BannerAdView
import com.example.ui.ads.InterstitialAdDialog
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.chat.VoiceChatInputBar
import com.example.ui.chat.VoiceMessageBubble
import com.example.ui.chat.rememberVoicePlaybackController
import com.example.ui.components.AvatarBadge

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DilSeSaathiScreen(
    viewModel: MeraSukoonViewModel,
    initialStyle: String? = null,
    onBack: () -> Unit
) {
    val messagesState by viewModel.myHostMessages.collectAsState()
    val hostThreadState by viewModel.myHostThread.collectAsState()
    val privateInfoState by viewModel.myPrivateInfo.collectAsState()
    val profileState by viewModel.myPublicProfile.collectAsState()
    val streamingText by viewModel.streamingAiText.collectAsState()
    val isGenerating by viewModel.isAiGenerating.collectAsState()
    val aiError by viewModel.aiErrorMessage.collectAsState()
    val statusBanner by viewModel.statusBannerMessage.collectAsState()
    val clearedTimestamps by viewModel.clearedTimestamps.collectAsState()
    val locallyDeletedIds by viewModel.locallyDeletedMessageIds.collectAsState()
    val clearedAfter = clearedTimestamps["dil_se_saathi"] ?: 0L

    val priv = (privateInfoState as? UiState.Success)?.data
    val myProfile = (profileState as? UiState.Success)?.data
    val isExtraUnlocked = priv?.extraMessagesUnlocked == true
    val remainingMessages = viewModel.remainingFreeMessagesToday()

    var selectedStyle by remember {
        mutableStateOf(
            initialStyle?.takeIf { it.isNotBlank() } ?: SaathiStyle.SUKOON.label
        )
    }
    var inputText by remember { mutableStateOf("") }
    var showMenu by remember { mutableStateOf(false) }
    var showDeleteConvConfirm by remember { mutableStateOf(false) }
    var selectedMessageForOptions by remember { mutableStateOf<HostChatMessage?>(null) }
    var showRewardAdDialog by remember { mutableStateOf(false) }
    var rewardTitle by remember { mutableStateOf("Watch Rewarded Ad for Unlimited Dil Se Sukoon Messages") }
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

    if (showRewardAdDialog) {
        RewardedVideoAdDialog(
            rewardTitle = rewardTitle,
            onRewardEarned = {
                viewModel.unlockSukoonReward()
            },
            onDismiss = { showRewardAdDialog = false }
        )
    }

    if (showDeleteConvConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConvConfirm = false },
            title = { Text("Delete Conversation?", fontWeight = FontWeight.Bold) },
            text = { Text("Kya aap Dil Se Sukoon ki poori conversation permanently delete karna chahte hain?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConvConfirm = false
                        viewModel.deleteDilSeConversation()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete Conversation")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConvConfirm = false }) {
                    Text(com.example.data.LocalAppStrings.current.cancelLabel)
                }
            }
        )
    }

    selectedMessageForOptions?.let { msg ->
        val isMyMessage = msg.senderRole == "USER"
        AlertDialog(
            onDismissRequest = { selectedMessageForOptions = null },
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
                                viewModel.deleteMessageForEveryone(
                                    roomIdOrChatId = "",
                                    messageId = msg.id,
                                    isRoom = false,
                                    isHostChat = true
                                )
                                selectedMessageForOptions = null
                            },
                            modifier = Modifier.fillMaxWidth().testTag("saathi_delete_for_everyone_button")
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
                        modifier = Modifier.fillMaxWidth().testTag("saathi_delete_for_me_button")
                    ) {
                        Text("Delete for Me")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedMessageForOptions = null }) {
                    Text(com.example.data.LocalAppStrings.current.cancelLabel)
                }
            }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("dil_se_sukoon_full_screen")
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_sukoon_wallpaper_1797791057849),
            contentDescription = "Sukoon wallpaper background",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.78f))
        )
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Edge-to-Edge Top Header with statusBarsPadding inside primary surface
            Surface(
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { handleGracefulExit() },
                        modifier = Modifier.testTag("saathi_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                    val officialHostPhoto by viewModel.officialHostPhotoBase64.collectAsState()
                    AvatarBadge(
                        avatarIndex = 2L,
                        avatarBase64 = officialHostPhoto,
                        size = 38.dp,
                        showOnlineDot = true,
                        isOnline = true
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    val hostMode = (hostThreadState as? UiState.Success)?.data?.mode ?: "AI"
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Dil Se Sukoon",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            maxLines = 1
                        )
                        Text(
                            text = when {
                                remainingMessages == Int.MAX_VALUE -> "🟢 24x7 Dil Se Sukoon • Live"
                                else -> "🟢 24x7 Dil Se Sukoon • Live • $remainingMessages free"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f),
                            maxLines = 1
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("saathi_more_menu")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More options")
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Clear Chat") },
                                onClick = {
                                    showMenu = false
                                    viewModel.clearChatLocally("dil_se_saathi")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Conversation", color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showMenu = false
                                    showDeleteConvConfirm = true
                                }
                            )
                        }
                    }
                }
            }

            // Adaptive Banner Ad cleanly placed directly below header
            BannerAdView()

            if (!aiError.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = aiError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.clearAiError() }) {
                            Text("Dismiss")
                        }
                    }
                }
            }

            val rawMessages = (messagesState as? UiState.Success)?.data.orEmpty()
            val messages = rawMessages.filter {
                it.id !in locallyDeletedIds &&
                    (it.createdAt?.toDate()?.time ?: System.currentTimeMillis()) >= clearedAfter
            }
            val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
            LaunchedEffect(messages.size, isGenerating, imeBottom) {
                val lastIndex = messages.size + (if (isGenerating) 1 else 0)
                if (lastIndex > 0) {
                    listState.animateScrollToItem(lastIndex)
                }
            }
            LaunchedEffect(streamingText) {
                if (isGenerating && !streamingText.isNullOrEmpty()) {
                    listState.scrollToItem(messages.size + 1)
                }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 10.dp)
            ) {
                item(key = "welcome_header", contentType = "welcome_header") {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            val userName = myProfile?.nickname?.takeIf { it.isNotBlank() } ?: "Dost"
                            Text(
                                text = "✨ Namaste $userName! Main hoon Dil Se Sukoon.",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }

                items(
                    items = messages,
                    key = { it.id },
                    contentType = { it.senderRole.ifBlank { "ai_msg" } }
                ) { msg ->
                    val isMe = msg.senderRole == "USER"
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
                                .widthIn(max = 290.dp)
                                .pointerInput(msg.id) {
                                    detectTapGestures(
                                        onLongPress = { selectedMessageForOptions = msg }
                                    )
                                }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                if (!isMe) {
                                    Text(
                                        text = "Dil Se Sukoon",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                }
                                if (!msg.audioBase64.isNullOrBlank()) {
                                    VoiceMessageBubble(
                                        messageId = msg.id,
                                        audioBase64 = msg.audioBase64,
                                        durationSec = msg.durationSec,
                                        isMe = isMe,
                                        playbackController = playbackController,
                                        modifier = Modifier.widthIn(min = 200.dp, max = 252.dp)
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

                if (isGenerating) {
                    item {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                tonalElevation = 1.dp,
                                modifier = Modifier.widthIn(max = 290.dp)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "Dil Se Sukoon",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    if (!streamingText.isNullOrBlank()) {
                                        Text(
                                            text = streamingText.orEmpty(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    } else {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "Dil se soch raha hai...",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Mood Chips + Input Bar (never clipped, stays cleanly above nav bar & IME)
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SaathiStyle.entries.forEach { style ->
                            FilterChip(
                                selected = selectedStyle == style.label,
                                onClick = { selectedStyle = style.label },
                                label = {
                                    Text("${style.badgeEmoji} ${style.label}", fontSize = 12.sp)
                                },
                                modifier = Modifier.testTag("style_chip_${style.name.lowercase()}")
                            )
                        }
                    }

                    if (!isExtraUnlocked && remainingMessages <= 0) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Daily free messages used!",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = {
                                        rewardTitle = "Watch Rewarded Video Ad to Unlock Unlimited Messages"
                                        showRewardAdDialog = true
                                    },
                                    modifier = Modifier.testTag("watch_rewarded_ad_button")
                                ) {
                                    Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Unlock Free", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    VoiceChatInputBar(
                        inputText = inputText,
                        onInputTextChange = { inputText = it },
                        placeholder = "Dil ki baat share karein...",
                        inputTestTag = "saathi_message_input",
                        sendButtonTestTag = "saathi_send_button",
                        micButtonTestTag = "saathi_mic_button",
                        playbackController = playbackController,
                        enabled = !isGenerating,
                        onSendText = { msg ->
                            if (msg.isNotBlank() && !isGenerating) {
                                viewModel.sendDilSeMessage(
                                    style = selectedStyle,
                                    text = msg,
                                    onNeedRewardAd = {
                                        rewardTitle = "Watch Rewarded Video Ad to Unlock Extra Daily Messages"
                                        showRewardAdDialog = true
                                    },
                                    onSent = { inputText = "" }
                                )
                            }
                        },
                        onSendVoice = { audioBase64, durationSec ->
                            if (!isGenerating) {
                                viewModel.sendDilSeVoiceMessage(
                                    style = selectedStyle,
                                    audioBase64 = audioBase64,
                                    durationSec = durationSec,
                                    onNeedRewardAd = {
                                        rewardTitle = "Watch Rewarded Video Ad to Unlock Extra Daily Messages"
                                        showRewardAdDialog = true
                                    }
                                )
                            }
                        },
                        onShowMessage = { msg -> viewModel.showStatusBanner(msg) }
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .imePadding()
                .padding(bottom = 84.dp)
        )
    }
}
