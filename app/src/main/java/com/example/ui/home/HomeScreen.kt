package com.example.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.R
import com.example.ai.SaathiStyle
import com.example.data.ChatRequest
import com.example.data.ConnectionStatus
import com.example.data.PUBLIC_CHAT_ROOMS
import com.example.data.PrivateChat
import com.example.data.UiState
import com.example.data.UserPublicProfile
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.InterstitialAdDialog
import com.example.ui.components.AvatarBadge
import com.example.ui.components.CommunityRulesDialog
import com.example.ui.components.DeleteAccountConfirmDialog
import com.example.ui.components.GuestGoogleCenteredGate
import com.example.ui.components.GuestGoogleGateDialog
import com.example.ui.components.PrivacyPolicyDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: MeraSukoonViewModel,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    appLanguage: String = "Hinglish",
    onSelectLanguage: (String) -> Unit = {},
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    onOpenChatRoom: (String, String) -> Unit,
    onOpenPrivateChat: (String, String, String, Long, String) -> Unit,
    onOpenAiChat: (String?) -> Unit,
    onOpenHostPanel: () -> Unit,
    onEditProfile: () -> Unit
) {
    // Tab 0: GupShup Room | Tab 1: Dil Se Sukoon | Tab 2: Meri Chats
    var selectedTab by remember { mutableIntStateOf(0) }
    val profileState by viewModel.myPublicProfile.collectAsState()
    val privateChatsState by viewModel.privateChats.collectAsState()
    val chatRequestsState by viewModel.chatRequests.collectAsState()
    val privateInfoState by viewModel.myPrivateInfo.collectAsState()
    val statusBanner by viewModel.statusBannerMessage.collectAsState()
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsState()

    val myProfile = (profileState as? UiState.Success)?.data
    val blockedIds = (privateInfoState as? UiState.Success)?.data?.blockedUserIds.orEmpty()
    val allRequests = (chatRequestsState as? UiState.Success)?.data.orEmpty()
    val incomingRequests = allRequests.filter {
        it.status == "PENDING" && it.receiverId == viewModel.currentUserId && it.requesterId !in blockedIds
    }
    val sentRequests = allRequests.filter {
        it.status == "PENDING" && it.requesterId == viewModel.currentUserId && it.receiverId !in blockedIds
    }

    var showProfileMenu by remember { mutableStateOf(false) }
    var showPrivacyPolicyDialog by remember { mutableStateOf(false) }
    var showRulesDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showGuestGoogleDialog by remember { mutableStateOf(false) }
    var confirmActionDialog by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(statusBanner) {
        statusBanner?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearBannerMessage()
        }
    }

    var pendingNavigationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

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

    if (showPrivacyPolicyDialog) {
        PrivacyPolicyDialog(
            selectedLanguage = appLanguage,
            onSelectLanguage = onSelectLanguage,
            onDismiss = { showPrivacyPolicyDialog = false }
        )
    }

    if (showRulesDialog) {
        CommunityRulesDialog(onDismiss = { showRulesDialog = false })
    }

    if (showDeleteAccountDialog) {
        DeleteAccountConfirmDialog(
            isDeleting = isDeletingAccount,
            isGuestMode = viewModel.isGuestMode,
            onConfirmDelete = { onDeleteAccount() },
            onDismiss = { showDeleteAccountDialog = false }
        )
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

    if (pendingNavigationAction != null) {
        InterstitialAdDialog(
            onDismiss = {
                val action = pendingNavigationAction
                pendingNavigationAction = null
                action?.invoke()
            }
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
                    AvatarBadge(
                        avatarIndex = foundUser.avatarIndex,
                        avatarBase64 = foundUser.avatarBase64,
                        size = 76.dp,
                        showOnlineDot = true,
                        isOnline = foundUser.online
                    )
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
                    Text(
                        text = if (foundUser.online) "Online now" else "Offline",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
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
                                            pendingNavigationAction = {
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
                    Column {
                        Text(
                            text = "Mera Sukoon",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${myProfile?.nickname ?: "Dost"} • ${myProfile?.uniqueId ?: "..."}${if (viewModel.isGuestMode) " (Guest)" else ""}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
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

                    Box {
                        IconButton(
                            onClick = { showProfileMenu = true },
                            modifier = Modifier.testTag("edit_profile_icon_button")
                        ) {
                            AvatarBadge(
                                avatarIndex = myProfile?.avatarIndex ?: 0L,
                                avatarBase64 = myProfile?.avatarBase64,
                                size = 34.dp,
                                showOnlineDot = true,
                                isOnline = true
                            )
                        }

                        DropdownMenu(
                            expanded = showProfileMenu,
                            onDismissRequest = { showProfileMenu = false },
                            modifier = Modifier.testTag("profile_settings_menu")
                        ) {
                            val acceptedCount = (privateChatsState as? UiState.Success)?.data?.size ?: 0
                            val followerCount = acceptedCount + incomingRequests.size
                            val followingCount = acceptedCount + sentRequests.size
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = myProfile?.nickname ?: "Dost",
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = myProfile?.uniqueId ?: "#SUK...",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = "$followerCount Followers • $followingCount Following",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.outline
                                        )
                                    }
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Person, contentDescription = null)
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onEditProfile()
                                },
                                modifier = Modifier.testTag("profile_menu_edit")
                            )
                            DropdownMenuItem(
                                text = { Text("Edit Nickname & DP") },
                                leadingIcon = {
                                    Icon(Icons.Default.Edit, contentDescription = null)
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onEditProfile()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Community Rules") },
                                leadingIcon = {
                                    Icon(Icons.Default.Shield, contentDescription = null)
                                },
                                onClick = {
                                    showProfileMenu = false
                                    showRulesDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Privacy Policy") },
                                leadingIcon = {
                                    Icon(Icons.Default.PrivacyTip, contentDescription = null)
                                },
                                onClick = {
                                    showProfileMenu = false
                                    showPrivacyPolicyDialog = true
                                },
                                modifier = Modifier.testTag("profile_menu_privacy_policy")
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Delete My Account",
                                        color = MaterialTheme.colorScheme.error,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.DeleteForever,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showProfileMenu = false
                                    showDeleteAccountDialog = true
                                },
                                modifier = Modifier.testTag("profile_menu_delete_account")
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(if (viewModel.isGuestMode) "Exit Guest / Google Login" else "Sign Out")
                                },
                                leadingIcon = {
                                    Icon(Icons.AutoMirrored.Filled.ExitToApp, contentDescription = null)
                                },
                                onClick = {
                                    showProfileMenu = false
                                    onSignOut()
                                },
                                modifier = Modifier.testTag("sign_out_button")
                            )
                        }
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
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp
            ) {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Forum, contentDescription = "GupShup Room") },
                    label = { Text("GupShup") },
                    modifier = Modifier.testTag("tab_chat_rooms")
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Favorite, contentDescription = "Dil Se Sukoon") },
                    label = { Text("Dil Se Sukoon") },
                    modifier = Modifier.testTag("tab_dil_se_saathi")
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = {
                        BadgedBox(
                            badge = {
                                if (incomingRequests.isNotEmpty()) {
                                    Badge { Text("${incomingRequests.size}") }
                                }
                            }
                        ) {
                            Icon(Icons.Default.People, contentDescription = "Meri Chats")
                        }
                    },
                    label = { Text("Meri Chats") },
                    modifier = Modifier.testTag("tab_meri_chats")
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when (selectedTab) {
                0 -> {
                    // Tab 0: Single Live Public Room ('GupShup Room')
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(vertical = 16.dp)
                    ) {
                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("🫖", fontSize = 28.sp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(
                                            text = "Ek Live Public Adda",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Sabhi users ek saath GupShup Room me judte hain — naye dost banayein aur sukoon bhari baatein karein.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        items(PUBLIC_CHAT_ROOMS, key = { it.id }) { room ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("room_card_${room.id}")
                                    .clickable {
                                        pendingNavigationAction = {
                                            onOpenChatRoom(room.id, room.title)
                                        }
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
                                            pendingNavigationAction = {
                                                onOpenChatRoom(room.id, room.title)
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth().height(48.dp),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text("Join GupShup Room 💬", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }

                        item {
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showRulesDialog = true }
                                    .testTag("home_community_rules_card")
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Shield,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Community Rules (Suraksha Niyam)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "Gali-galoch aur personal phone number share karna sakht mana hai. Niyam padhne ke liye tap karein.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Default.ChevronRight,
                                        contentDescription = "Read rules",
                                        tint = MaterialTheme.colorScheme.outline
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    // Tab 1 (Second Main Tab): Dil Se Sukoon (Gemini AI + Live Owner)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Card(
                            shape = RoundedCornerShape(24.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(170.dp)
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
                                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f))
                                                )
                                            )
                                    )
                                    Row(
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AvatarBadge(
                                            avatarIndex = 2L,
                                            size = 54.dp,
                                            showOnlineDot = true,
                                            isOnline = true
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(
                                                text = "Dil Se Sukoon",
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                            Text(
                                                text = "Always Online • Gemini AI + Live Owner",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = Color.White.copy(alpha = 0.9f)
                                            )
                                        }
                                    }
                                }

                                Column(modifier = Modifier.padding(20.dp)) {
                                    Text(
                                        text = "Kabhi akela lage, dil bhari ho ya pyari baatein karni ho — Dil Se Sukoon aapki har baat samajhkar naya aur emotional jawaab deta hai, aur mauka milne par Owner bhi live judte hain.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    Spacer(modifier = Modifier.height(16.dp))

                                    Text(
                                        text = "Apna Mood & Style Chunein:",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )

                                    Spacer(modifier = Modifier.height(10.dp))

                                    SaathiStyle.entries.forEach { style ->
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 4.dp)
                                                .clickable { onOpenAiChat(style.label) },
                                            shape = RoundedCornerShape(14.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(14.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(style.badgeEmoji, fontSize = 22.sp)
                                                Spacer(modifier = Modifier.width(12.dp))
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = style.label,
                                                        style = MaterialTheme.typography.titleMedium,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                    Text(
                                                        text = style.subtitle,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.outline
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.Default.ChevronRight,
                                                    contentDescription = "Open ${style.label}"
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(16.dp))

                                    Button(
                                        onClick = { onOpenAiChat(null) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(52.dp)
                                            .testTag("open_dil_se_saathi_button"),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Icon(Icons.Default.Favorite, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Dil Se Baat Shuru Karein ✨", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    // Tab 2: Meri Chats (Direct Google Sign-In Gate for Guests; Chat Requests + Friends for Google users)
                    if (viewModel.isGuestMode) {
                        GuestGoogleCenteredGate()
                    } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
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
                            placeholder = { Text("Search by Name or Username (@id)") },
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
                                            Text("Find", fontWeight = FontWeight.Bold)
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
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            is UiState.Error -> {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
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
                                val filteredSearchUsers = searchResults.filter { it.userId !in blockedIds }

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
                                                        text = "Chat Requests (Accept / Reject)",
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
                                            text = "Meri Chats (Accepted Friends)",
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
                                            PrivateChatRow(
                                                chat = chat,
                                                myUid = viewModel.currentUserId,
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
                }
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
    val isOnline = cachedFriendProfile?.online ?: false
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
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                showOnlineDot = true,
                isOnline = isOnline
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
                Text(
                    text = chat.lastMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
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
                showOnlineDot = true,
                isOnline = user.online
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
