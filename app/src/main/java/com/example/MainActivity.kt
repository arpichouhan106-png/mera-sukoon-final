package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.AiChatHelper
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import com.example.data.GUPSHUP_ROOM_ID
import com.example.data.GUPSHUP_ROOM_TITLE
import com.example.data.GuestSessionStore
import com.example.data.MeraSukoonRepository
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.AdMobConfig
import com.example.ui.aichat.DilSeSaathiScreen
import com.example.ui.chat.ChatRoomScreen
import com.example.ui.chat.PrivateChatScreen
import com.example.ui.home.HomeScreen
import com.example.ui.host.HostPanelScreen
import com.example.ui.login.LoginScreen
import com.example.ui.profile.ProfileSetupScreen
import com.example.ui.theme.MeraSukoonTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private const val TAG = "AppCheckInit"
private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val debugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)
            if (!debugToken.isNullOrEmpty()) {
                val persistenceKey = FirebaseApp.getInstance().persistenceKey
                val prefs = context.getSharedPreferences(
                    "$DEBUG_STORE_PREFIX$persistenceKey",
                    Context.MODE_PRIVATE
                )
                // Synchronous commit() is required before DebugAppCheckProviderFactory reads it
                prefs.edit().putString(DEBUG_SECRET_KEY, debugToken).commit()
                Log.d(TAG, "App Check debug secret configured successfully.")
            } else {
                Log.w(TAG, "No debug token found in Intent extra.")
            }

            FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            val resId = context.resources.getIdentifier(RECAPTCHA_SITE_KEY_RES, "string", context.packageName)
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FirebaseApp.initializeApp(this)

        // STEP 1: Configure App Check & AdMob safely before any UI, ViewModels, or Firebase ops
        configureAppCheck(this, intent)
        AdMobConfig.initializeSafely(this)

        enableEdgeToEdge()

        val themePrefs = ThemePreferences(applicationContext)

        setContent {
            val savedDarkPref by themePrefs.isDarkMode.collectAsStateWithLifecycle(initialValue = null)
            val appLanguage by themePrefs.appLanguage.collectAsStateWithLifecycle(initialValue = "Hinglish")
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = savedDarkPref ?: systemDark
            val coroutineScope = rememberCoroutineScope()

            MeraSukoonTheme(darkTheme = isDarkTheme) {
                AppContent(
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = {
                        coroutineScope.launch {
                            themePrefs.setDarkMode(!isDarkTheme)
                        }
                    },
                    appLanguage = appLanguage,
                    onSelectLanguage = { lang ->
                        coroutineScope.launch {
                            themePrefs.setAppLanguage(lang)
                        }
                    }
                )
            }
        }
    }
}

@Composable
fun AppContent(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    appLanguage: String,
    onSelectLanguage: (String) -> Unit
) {
    val auth = remember { runCatching { Firebase.auth }.getOrNull() }
    val currentUser by (auth?.authStateFlow() ?: kotlinx.coroutines.flow.flowOf(null))
        .collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    val user = currentUser

    val context = androidx.compose.ui.platform.LocalContext.current
    val guestStore = remember(context) { GuestSessionStore(context) }

    var isGuestMode by remember { mutableStateOf(user == null && guestStore.isGuestActive()) }
    var loginInfoBanner by remember { mutableStateOf<String?>(null) }

    // If Google user signs in while in guest mode, automatically leave guest mode
    // (pendingMigrationGuestId remains set so MeraSukoonViewModel transfers old guest chats)
    LaunchedEffect(user?.uid) {
        if (user != null) {
            isGuestMode = false
        }
    }

    if (user == null && !isGuestMode) {
        LoginScreen(
            infoBanner = loginInfoBanner,
            onAuthSuccess = {
                loginInfoBanner = null
            },
            onGuestLogin = {
                loginInfoBanner = null
                guestStore.setGuestActive(true)
                isGuestMode = true
            }
        )
    } else {
        val guestSessionId = remember(guestStore) { guestStore.getOrCreateGuestId() }
        val sessionKey = user?.uid ?: guestSessionId
        key(sessionKey) {
            AuthenticatedApp(
                user = user,
                isGuestMode = user == null && isGuestMode,
                guestStore = guestStore,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                appLanguage = appLanguage,
                onSelectLanguage = onSelectLanguage,
                onExitToLogin = { banner ->
                    guestStore.setGuestActive(false)
                    isGuestMode = false
                    loginInfoBanner = banner
                }
            )
        }
    }
}

@Composable
private fun AuthenticatedApp(
    user: FirebaseUser?,
    isGuestMode: Boolean,
    guestStore: GuestSessionStore,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    appLanguage: String,
    onSelectLanguage: (String) -> Unit,
    onExitToLogin: (String?) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()
    val sessionKey = user?.uid ?: guestStore.getOrCreateGuestId()

    val viewModel: MeraSukoonViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                MeraSukoonViewModel(
                    repository = MeraSukoonRepository(
                        db = db,
                        isGuestMode = isGuestMode || user == null,
                        guestStore = guestStore
                    ),
                    aiHelper = AiChatHelper(),
                    currentUserId = sessionKey,
                    currentUserEmail = user?.email.orEmpty(),
                    currentUserGoogleName = user?.displayName.orEmpty(),
                    guestStore = guestStore
                )
            }
        }
    )

    val showInitialProfileSetup by viewModel.showInitialProfileSetup.collectAsStateWithLifecycle()
    val profileState by viewModel.myPublicProfile.collectAsStateWithLifecycle()
    val myProfile = (profileState as? UiState.Success)?.data

    if (profileState is UiState.Loading) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }

    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val profileSaveError by viewModel.profileSaveError.collectAsStateWithLifecycle()

    if (showInitialProfileSetup) {
        ProfileSetupScreen(
            profile = myProfile,
            isEditingExisting = false,
            isGuestMode = isGuestMode,
            isSaving = isSavingProfile,
            saveErrorMessage = profileSaveError,
            onClearSaveError = { viewModel.clearProfileSaveError() },
            appLanguage = appLanguage,
            onSelectLanguage = onSelectLanguage,
            onSave = { nickname, customUsername, avatarIndex, avatarBase64, removePhoto ->
                viewModel.saveProfile(nickname, customUsername, avatarIndex, avatarBase64, removePhoto) {}
            },
            onResetToDefault = { viewModel.dismissInitialProfileSetup() },
            onSkipOrBack = { viewModel.dismissInitialProfileSetup() }
        )
        return
    }

    val navController = rememberNavController()

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                viewModel = viewModel,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                appLanguage = appLanguage,
                onSelectLanguage = onSelectLanguage,
                onSignOut = {
                    viewModel.setOnline(false)
                    if (isGuestMode) {
                        onExitToLogin(null)
                    } else {
                        signOutUser(credentialManager, scope)
                    }
                },
                onDeleteAccount = {
                    viewModel.deleteMyAccount(
                        onFinishSignOut = {
                            if (!isGuestMode) {
                                signOutUser(credentialManager, scope)
                            }
                        },
                        onCompleted = { msg ->
                            onExitToLogin(msg)
                        }
                    )
                },
                onOpenChatRoom = { roomId, roomTitle ->
                    val encodedTitle = Uri.encode(roomTitle)
                    navController.navigate("chat_room/$roomId/$encodedTitle")
                },
                onOpenPrivateChat = { chatId, friendId, friendName, friendAvatar, friendUnique ->
                    val encName = Uri.encode(friendName)
                    val encUnique = Uri.encode(friendUnique)
                    navController.navigate("private_chat/$chatId/$friendId/$encName/$friendAvatar/$encUnique")
                },
                onOpenAiChat = { style ->
                    val encStyle = Uri.encode(style ?: "")
                    navController.navigate("ai_chat?style=$encStyle")
                },
                onOpenHostPanel = {
                    if (viewModel.isOwner) {
                        navController.navigate("host_panel")
                    }
                },
                onEditProfile = {
                    navController.navigate("edit_profile")
                }
            )
        }

        composable("edit_profile") {
            val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
            val privateChatsState by viewModel.privateChats.collectAsStateWithLifecycle()
            val chatRequestsState by viewModel.chatRequests.collectAsStateWithLifecycle()
            val acceptedChats = (privateChatsState as? UiState.Success)?.data.orEmpty()
            val allRequests = (chatRequestsState as? UiState.Success)?.data.orEmpty()
            val acceptedList = acceptedChats.map { chat ->
                val isU1 = chat.user1Id == viewModel.currentUserId
                com.example.ui.FollowConnectionItem(
                    pairId = chat.id,
                    userId = if (isU1) chat.user2Id else chat.user1Id,
                    nickname = if (isU1) chat.user2Name else chat.user1Name,
                    uniqueId = if (isU1) chat.user2UniqueId else chat.user1UniqueId,
                    avatarIndex = if (isU1) chat.user2AvatarIndex else chat.user1AvatarIndex,
                    isPending = false
                )
            }
            val pendingIncoming = allRequests.filter {
                it.status == "PENDING" && it.receiverId == viewModel.currentUserId
            }.map { req ->
                com.example.ui.FollowConnectionItem(
                    pairId = req.id,
                    userId = req.requesterId,
                    nickname = req.requesterName,
                    uniqueId = req.requesterUniqueId,
                    avatarIndex = req.requesterAvatarIndex,
                    isPending = true,
                    request = req
                )
            }
            val pendingOutgoing = allRequests.filter {
                it.status == "PENDING" && it.requesterId == viewModel.currentUserId
            }.map { req ->
                com.example.ui.FollowConnectionItem(
                    pairId = req.id,
                    userId = req.receiverId,
                    nickname = req.receiverName,
                    uniqueId = req.receiverUniqueId,
                    avatarIndex = req.receiverAvatarIndex,
                    isPending = true,
                    request = req
                )
            }
            ProfileSetupScreen(
                profile = myProfile,
                isEditingExisting = true,
                isGuestMode = isGuestMode,
                isDeletingAccount = isDeletingAccount,
                isSaving = isSavingProfile,
                saveErrorMessage = profileSaveError,
                onClearSaveError = { viewModel.clearProfileSaveError() },
                appLanguage = appLanguage,
                onSelectLanguage = onSelectLanguage,
                followers = (acceptedList + pendingIncoming).distinctBy { it.userId },
                following = (acceptedList + pendingOutgoing).distinctBy { it.userId },
                onAcceptFollowerRequest = { item ->
                    item.request?.let { viewModel.acceptFollowRequest(it) }
                },
                onRemoveConnection = { item ->
                    if (item.isPending) {
                        viewModel.declineOrCancelRequest(item.pairId)
                    } else {
                        viewModel.unfollowFriend(item.pairId)
                    }
                },
                onSave = { nickname, customUsername, avatarIndex, avatarBase64, removePhoto ->
                    viewModel.saveProfile(nickname, customUsername, avatarIndex, avatarBase64, removePhoto) {
                        navController.popBackStack()
                    }
                },
                onResetToDefault = {
                    viewModel.resetProfileToDefault {
                        navController.popBackStack()
                    }
                },
                onDeleteAccount = {
                    viewModel.deleteMyAccount(
                        onFinishSignOut = {
                            if (!isGuestMode) {
                                signOutUser(credentialManager, scope)
                            }
                        },
                        onCompleted = { msg ->
                            onExitToLogin(msg)
                        }
                    )
                },
                onSkipOrBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "chat_room/{roomId}/{roomTitle}",
            arguments = listOf(
                navArgument("roomId") { type = NavType.StringType },
                navArgument("roomTitle") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val roomId = backStackEntry.arguments?.getString("roomId") ?: GUPSHUP_ROOM_ID
            val roomTitle = Uri.decode(backStackEntry.arguments?.getString("roomTitle") ?: GUPSHUP_ROOM_TITLE)
            ChatRoomScreen(
                viewModel = viewModel,
                roomId = roomId,
                roomTitle = roomTitle,
                onBack = { navController.popBackStack() },
                onOpenAiChat = { navController.navigate("ai_chat") },
                onStartPrivateChat = { chatId, friendId, friendName, friendAvatar, friendUnique ->
                    val encName = Uri.encode(friendName)
                    val encUnique = Uri.encode(friendUnique)
                    navController.navigate("private_chat/$chatId/$friendId/$encName/$friendAvatar/$encUnique")
                }
            )
        }

        composable(
            route = "private_chat/{chatId}/{friendId}/{friendName}/{friendAvatar}/{friendUnique}",
            arguments = listOf(
                navArgument("chatId") { type = NavType.StringType },
                navArgument("friendId") { type = NavType.StringType },
                navArgument("friendName") { type = NavType.StringType },
                navArgument("friendAvatar") { type = NavType.LongType },
                navArgument("friendUnique") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val chatId = backStackEntry.arguments?.getString("chatId") ?: ""
            val friendId = backStackEntry.arguments?.getString("friendId") ?: ""
            val friendName = Uri.decode(backStackEntry.arguments?.getString("friendName") ?: "Dost")
            val friendAvatar = backStackEntry.arguments?.getLong("friendAvatar") ?: 0L
            val friendUnique = Uri.decode(backStackEntry.arguments?.getString("friendUnique") ?: "#SUK0000")

            PrivateChatScreen(
                viewModel = viewModel,
                chatId = chatId,
                friendId = friendId,
                friendName = friendName,
                friendAvatarIndex = friendAvatar,
                friendUniqueId = friendUnique,
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "ai_chat?style={style}",
            arguments = listOf(
                navArgument("style") {
                    type = NavType.StringType
                    defaultValue = ""
                    nullable = true
                }
            )
        ) { backStackEntry ->
            val rawStyle = backStackEntry.arguments?.getString("style").orEmpty()
            val initialStyle = Uri.decode(rawStyle).ifBlank { null }
            DilSeSaathiScreen(
                viewModel = viewModel,
                initialStyle = initialStyle,
                onBack = { navController.popBackStack() }
            )
        }

        composable("host_panel") {
            HostPanelScreen(
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
