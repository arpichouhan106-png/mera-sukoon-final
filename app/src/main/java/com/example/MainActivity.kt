package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.ai.AiChatHelper
import com.example.notifications.NotificationDeepLink
import com.example.notifications.OwnerAlertBackgroundService
import com.example.notifications.SukoonNotificationHelper
import com.example.auth.authStateFlow
import com.example.auth.signOutUser
import androidx.compose.runtime.CompositionLocalProvider
import com.example.data.ChatRequest
import com.example.data.ConnectionStatus
import com.example.data.GUPSHUP_ROOM_ID
import com.example.data.GUPSHUP_ROOM_TITLE
import com.example.data.GuestSessionStore
import com.example.data.LocalAppStrings
import com.example.data.MeraSukoonRepository
import com.example.data.PrivateChat
import com.example.data.ReelItem
import com.example.data.SavedAccount
import com.example.data.SavedAccountsStore
import com.example.data.ThemePreferences
import com.example.data.UiState
import com.example.data.UploadProgressManager
import com.example.data.UserPublicProfile
import com.example.data.appStringsFor
import com.example.ui.components.GlobalUploadProgressBar
import com.example.ui.FollowConnectionItem
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.AdMobConfig
import com.example.ui.aichat.DilSeSaathiScreen
import com.example.ui.chat.ChatRoomScreen
import com.example.ui.chat.IncomingCallDialog
import com.example.ui.chat.LiveCallScreenDialog
import com.example.ui.chat.PrivateChatScreen
import com.example.ui.home.HomeScreen
import com.example.ui.host.AdminControlScreen
import com.example.ui.host.HostPanelScreen
import com.example.ui.language.LanguageSelectionScreen
import com.example.ui.login.LoginScreen
import com.example.ui.notifications.NotificationsScreen
import com.example.ui.profile.EarningsWalletScreen
import com.example.ui.profile.ProfileSettingsScreen
import com.example.ui.profile.ProfileSetupScreen
import com.example.ui.reels.CreatorProfileScreen
import com.example.ui.reels.ReelUploadScreen
import com.example.ui.reels.ReelsFeedView
import com.example.ui.settings.AccountsSettingsScreen
import com.example.ui.settings.CommunityRulesScreen
import com.example.ui.settings.LanguageSettingsScreen
import com.example.ui.settings.PrivacyPolicyScreen
import com.example.ui.settings.SettingsScreen
import com.example.ui.splash.AnimatedSplashScreen
import com.example.ui.support.HelpCenterScreen
import com.example.ui.theme.MeraSukoonTheme
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.example.data.cache.FirestoreCacheConfig
import com.google.firebase.firestore.FirebaseFirestore
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    private var showSplash by mutableStateOf(true)
    private var isFirebaseReady by mutableStateOf(false)
    private var deferredInitStarted = false
    private var pendingDeepLink by mutableStateOf<NotificationDeepLink?>(null)
    private var incomingSharedMedia by mutableStateOf<Pair<String, Uri>?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Always start with the Animated Splash Screen on launch; only skip if recreating for a config change
        if (savedInstanceState?.getBoolean(KEY_SPLASH_COMPLETED) == true) {
            showSplash = false
        }

        if (savedInstanceState == null) {
            parseIncomingSharedMedia(this, intent)?.let { shared ->
                incomingSharedMedia = shared
                showSplash = false
            }
        }

        pendingDeepLink = SukoonNotificationHelper.parseDeepLink(intent)
        SukoonNotificationHelper.clearDeepLinkExtras(intent)

        enableEdgeToEdge()

        val debugToken = if (BuildConfig.DEBUG) intent?.getStringExtra(DEBUG_TOKEN_EXTRA) else null
        val themePrefs = ThemePreferences(applicationContext)

        setContent {
            val savedDarkPref by themePrefs.isDarkMode.collectAsStateWithLifecycle()
            val appLanguage by themePrefs.appLanguage.collectAsStateWithLifecycle()
            val currentAppStrings = remember(appLanguage) { appStringsFor(appLanguage) }
            val notificationsEnabled by themePrefs.notificationsEnabled.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val isDarkTheme = savedDarkPref ?: systemDark

            CompositionLocalProvider(LocalAppStrings provides currentAppStrings) {
                MeraSukoonTheme(darkTheme = isDarkTheme) {
                    Crossfade(
                        targetState = showSplash || !isFirebaseReady,
                        animationSpec = tween(durationMillis = 450),
                        label = "splash_to_app_transition"
                    ) { splashVisible ->
                        if (splashVisible) {
                            AnimatedSplashScreen(
                                onSplashFinished = { showSplash = false }
                            )
                        } else {
                            AppContent(
                                isDarkTheme = isDarkTheme,
                                onToggleTheme = {
                                    themePrefs.setDarkMode(!isDarkTheme)
                                },
                                notificationsEnabled = notificationsEnabled,
                                onToggleNotifications = { enabled ->
                                    themePrefs.setNotificationsEnabled(enabled)
                                },
                                themePrefs = themePrefs,
                                appLanguage = appLanguage,
                                onSelectLanguage = { lang ->
                                    themePrefs.setPreferredAppLanguage(lang)
                                },
                                pendingDeepLink = pendingDeepLink,
                                onConsumeDeepLink = { pendingDeepLink = null },
                                incomingSharedMedia = incomingSharedMedia,
                                onConsumeIncomingSharedMedia = { incomingSharedMedia = null }
                            )
                        }
                    }
                }
            }
        }

        // Defer Firebase, AppCheck, Firestore cache, notification channels, reminders, and AdMob until after first frame
        window.decorView.post {
            startDeferredStartupInit(debugToken)
        }
    }

    private fun startDeferredStartupInit(debugToken: String?) {
        if (deferredInitStarted) return
        deferredInitStarted = true
        val appCtx = applicationContext
        val tokenIntent = debugToken?.takeIf { it.isNotEmpty() }?.let { token ->
            Intent().putExtra(DEBUG_TOKEN_EXTRA, token)
        }
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                if (FirebaseApp.getApps(appCtx).isEmpty()) {
                    FirebaseApp.initializeApp(appCtx)
                }
                FirestoreCacheConfig.getConfiguredFirestore()
                configureAppCheck(appCtx, tokenIntent)
            }.onFailure { err ->
                Log.e(TAG, "Deferred Firebase startup init failed", err)
            }
            withContext(Dispatchers.Main) {
                isFirebaseReady = true
            }
            runCatching {
                SukoonNotificationHelper.ensureNotificationChannel(appCtx)
                SukoonNotificationHelper.ensureAlertsNotificationChannel(appCtx)
                SukoonNotificationHelper.ensureHostServiceChannel(appCtx)
                SukoonNotificationHelper.ensureOwnerEscalationsChannel(appCtx)
                SukoonNotificationHelper.ensureAntakshariChannel(appCtx)
                SukoonNotificationHelper.ensureCallsNotificationChannel(appCtx)
                com.example.notifications.AntakshariReminderScheduler.scheduleDailyReminders(appCtx)
            }.onFailure { err ->
                Log.w(TAG, "Deferred notification setup warning: ${err.message}")
            }
            runCatching {
                AdMobConfig.initializeSafely(appCtx)
            }.onFailure { err ->
                Log.w(TAG, "Deferred AdMob init warning: ${err.message}")
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        parseIncomingSharedMedia(this, intent)?.let { shared ->
            showSplash = false
            incomingSharedMedia = shared
        }
        val link = SukoonNotificationHelper.parseDeepLink(intent)
        if (link != null) {
            showSplash = false
            pendingDeepLink = link
            SukoonNotificationHelper.clearDeepLinkExtras(intent)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (!showSplash && isChangingConfigurations) {
            outState.putBoolean(KEY_SPLASH_COMPLETED, true)
        }
    }

    companion object {
        private const val KEY_SPLASH_COMPLETED = "splash_completed"
    }
}

@Composable
fun AppContent(
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    notificationsEnabled: Boolean,
    onToggleNotifications: (Boolean) -> Unit,
    themePrefs: ThemePreferences,
    appLanguage: String,
    onSelectLanguage: (String) -> Unit,
    pendingDeepLink: NotificationDeepLink?,
    onConsumeDeepLink: () -> Unit,
    incomingSharedMedia: Pair<String, Uri>? = null,
    onConsumeIncomingSharedMedia: () -> Unit = {}
) {
    val auth = remember { runCatching { Firebase.auth }.getOrNull() }
    val currentUser by (auth?.authStateFlow() ?: kotlinx.coroutines.flow.flowOf(null))
        .collectAsStateWithLifecycle(initialValue = auth?.currentUser)
    val user = currentUser

    val context = androidx.compose.ui.platform.LocalContext.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val appScope = rememberCoroutineScope()
    val guestStore = remember(context) { GuestSessionStore(context) }
    val savedAccountsStore = remember(context) { SavedAccountsStore(context) }
    val savedAccounts by savedAccountsStore.savedAccounts.collectAsStateWithLifecycle()

    var isExplicitlyLoggedOut by remember { mutableStateOf(savedAccountsStore.isLoggedOutExplicitly()) }
    var isAuthenticatedSession by remember {
        mutableStateOf(
            auth?.currentUser != null &&
                !savedAccountsStore.isLoggedOutExplicitly() &&
                !savedAccountsStore.isRegistrationPending()
        )
    }
    var activeProfileId by remember { mutableStateOf(savedAccountsStore.getActiveUserId()) }
    var loginInfoBanner by remember { mutableStateOf<String?>(null) }
    var lastObservedUserUid by remember { mutableStateOf(user?.uid) }
    var isAddingAnotherAccount by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        guestStore.setGuestActive(false)
    }

    // Sync activeProfileId only when already inside an authenticated session (never during Create New Account verification)
    LaunchedEffect(user?.uid) {
        val currentUid = user?.uid
        if (currentUid == null) {
            isAuthenticatedSession = false
        } else if (
            currentUid != lastObservedUserUid &&
            isAuthenticatedSession &&
            !isExplicitlyLoggedOut &&
            !savedAccountsStore.isRegistrationPending() &&
            !isAddingAnotherAccount
        ) {
            activeProfileId = currentUid
            savedAccountsStore.saveActiveSession(currentUid, "", user.email.orEmpty())
        }
        lastObservedUserUid = currentUid
    }

    LaunchedEffect(user?.uid, user?.email, isExplicitlyLoggedOut, isAuthenticatedSession) {
        if (user == null || isExplicitlyLoggedOut || !isAuthenticatedSession) {
            OwnerAlertBackgroundService.stop(context)
        }
    }

    var requireLanguageSelection by remember { mutableStateOf(false) }

    if (user == null || isExplicitlyLoggedOut || !isAuthenticatedSession) {
        LoginScreen(
            infoBanner = loginInfoBanner,
            onFreshLoginOrSignup = {
                if (!themePrefs.hasSelectedLanguage()) {
                    requireLanguageSelection = true
                }
            },
            onAuthSuccess = { loggedInUser, preferredProfileId, preferredUsername ->
                loginInfoBanner = null
                val resolvedProfileId = preferredProfileId?.takeIf { it.isNotBlank() } ?: loggedInUser.uid
                savedAccountsStore.clearExplicitLogoutFlag()
                savedAccountsStore.saveActiveSession(
                    userId = resolvedProfileId,
                    username = preferredUsername.orEmpty(),
                    email = loggedInUser.email.orEmpty()
                )
                activeProfileId = resolvedProfileId
                lastObservedUserUid = loggedInUser.uid
                isExplicitlyLoggedOut = false
                isAuthenticatedSession = true
            }
        )
    } else {
        val sessionKey = activeProfileId.ifBlank { user.uid }
        Box(modifier = Modifier.fillMaxSize()) {
            key(sessionKey) {
                AuthenticatedApp(
                    user = user,
                    activeProfileId = sessionKey,
                    guestStore = guestStore,
                    savedAccountsStore = savedAccountsStore,
                    savedAccounts = savedAccounts,
                    isDarkTheme = isDarkTheme,
                    onToggleTheme = onToggleTheme,
                    notificationsEnabled = notificationsEnabled,
                    onToggleNotifications = onToggleNotifications,
                    themePrefs = themePrefs,
                    appLanguage = appLanguage,
                    onSelectLanguage = onSelectLanguage,
                    requireLanguageSelection = requireLanguageSelection,
                    onLanguageSelectionCompleted = { requireLanguageSelection = false },
                    pendingDeepLink = pendingDeepLink,
                    onConsumeDeepLink = onConsumeDeepLink,
                    incomingSharedMedia = incomingSharedMedia,
                    onConsumeIncomingSharedMedia = onConsumeIncomingSharedMedia,
                    onSwitchActiveProfile = { targetAccount ->
                        val targetUid = targetAccount.uid.ifBlank { user.uid }
                        savedAccountsStore.clearExplicitLogoutFlag()
                        savedAccountsStore.saveActiveSession(
                            userId = targetUid,
                            username = targetAccount.uniqueId,
                            email = targetAccount.email.ifBlank { user.email.orEmpty() }
                        )
                        lastObservedUserUid = Firebase.auth.currentUser?.uid
                        activeProfileId = targetUid
                    },
                    onGoogleAccountSelected = { newAuthUid ->
                        savedAccountsStore.clearExplicitLogoutFlag()
                        savedAccountsStore.saveActiveSession(
                            userId = newAuthUid,
                            username = "",
                            email = Firebase.auth.currentUser?.email.orEmpty()
                        )
                        lastObservedUserUid = Firebase.auth.currentUser?.uid
                        activeProfileId = newAuthUid
                    },
                    onStartAddAnotherAccount = {
                        isAddingAnotherAccount = true
                    },
                    onExitToLogin = { banner ->
                        savedAccountsStore.markExplicitLogout()
                        isAddingAnotherAccount = false
                        isExplicitlyLoggedOut = true
                        isAuthenticatedSession = false
                        activeProfileId = ""
                        loginInfoBanner = banner
                    }
                )
            }

            if (isAddingAnotherAccount) {
                LoginScreen(
                    infoBanner = null,
                    isAddingAnotherAccount = true,
                    onBackFromAddAccount = {
                        isAddingAnotherAccount = false
                    },
                    onFreshLoginOrSignup = {
                        if (!themePrefs.hasSelectedLanguage()) {
                            requireLanguageSelection = true
                        }
                    },
                    onAuthSuccess = { loggedInUser, preferredProfileId, preferredUsername ->
                        loginInfoBanner = null
                        val resolvedProfileId = preferredProfileId?.takeIf { it.isNotBlank() } ?: loggedInUser.uid
                        savedAccountsStore.clearExplicitLogoutFlag()
                        savedAccountsStore.saveActiveSession(
                            userId = resolvedProfileId,
                            username = preferredUsername.orEmpty(),
                            email = loggedInUser.email.orEmpty()
                        )
                        lastObservedUserUid = loggedInUser.uid
                        activeProfileId = resolvedProfileId
                        isAddingAnotherAccount = false
                        isExplicitlyLoggedOut = false
                        isAuthenticatedSession = true
                    }
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedApp(
    user: FirebaseUser,
    activeProfileId: String,
    guestStore: GuestSessionStore,
    savedAccountsStore: SavedAccountsStore,
    savedAccounts: List<SavedAccount>,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    notificationsEnabled: Boolean,
    onToggleNotifications: (Boolean) -> Unit,
    themePrefs: ThemePreferences,
    appLanguage: String,
    onSelectLanguage: (String) -> Unit,
    requireLanguageSelection: Boolean = false,
    onLanguageSelectionCompleted: () -> Unit = {},
    pendingDeepLink: NotificationDeepLink?,
    onConsumeDeepLink: () -> Unit,
    incomingSharedMedia: Pair<String, Uri>? = null,
    onConsumeIncomingSharedMedia: () -> Unit = {},
    onSwitchActiveProfile: (SavedAccount) -> Unit,
    onGoogleAccountSelected: (String) -> Unit,
    onStartAddAnotherAccount: () -> Unit,
    onExitToLogin: (String?) -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val scope = rememberCoroutineScope()
    val sessionKey = activeProfileId.ifBlank { user.uid }

    val viewModel: MeraSukoonViewModel = viewModel(
        key = sessionKey,
        factory = viewModelFactory {
            initializer {
                val db = FirestoreCacheConfig.getConfiguredFirestore()
                MeraSukoonViewModel(
                    repository = MeraSukoonRepository(
                        db = db,
                        isGuestMode = false,
                        guestStore = guestStore,
                        activeUserIdOverride = sessionKey
                    ),
                    aiHelper = AiChatHelper(),
                    currentUserId = sessionKey,
                    currentUserEmail = user.email.orEmpty(),
                    currentUserGoogleName = user.displayName.orEmpty(),
                    guestStore = guestStore,
                    appContext = context.applicationContext
                )
            }
        }
    )

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.onAppLifecycleStart()
                Lifecycle.Event.ON_RESUME -> viewModel.setAppInForeground(true)
                Lifecycle.Event.ON_PAUSE -> viewModel.setAppInForeground(false)
                Lifecycle.Event.ON_STOP -> {
                    val isChangingConfig = (context as? android.app.Activity)?.isChangingConfigurations == true
                    if (!isChangingConfig) {
                        viewModel.onAppLifecycleStop()
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val isCheckingBootstrap by viewModel.isCheckingBootstrap.collectAsStateWithLifecycle()
    val bootstrapError by viewModel.bootstrapError.collectAsStateWithLifecycle()
    val showInitialProfileSetup by viewModel.showInitialProfileSetup.collectAsStateWithLifecycle()
    val profileState by viewModel.myPublicProfile.collectAsStateWithLifecycle()
    val myProfile = (profileState as? UiState.Success)?.data

    // Keep the multi-account list & persistent session synced with the active profile
    LaunchedEffect(
        myProfile?.userId,
        myProfile?.nickname,
        myProfile?.uniqueId,
        myProfile?.avatarIndex,
        myProfile?.avatarBase64,
        myProfile?.ownerUid,
        user.uid,
        user.email
    ) {
        val profile = myProfile ?: return@LaunchedEffect
        val accountUid = profile.userId.ifBlank { sessionKey }
        val resolvedEmail = profile.email.ifBlank { user.email.orEmpty() }
        val resolvedOwner = profile.ownerUid.ifBlank { user.uid }
        savedAccountsStore.upsertAccount(
            SavedAccount(
                uid = accountUid,
                isGuest = false,
                nickname = profile.nickname.ifBlank { "Dost" },
                uniqueId = profile.uniqueId.ifBlank { "#SUK0000" },
                avatarIndex = profile.avatarIndex,
                avatarBase64 = profile.avatarBase64,
                email = resolvedEmail,
                ownerUid = resolvedOwner
            )
        )
        if (!savedAccountsStore.isLoggedOutExplicitly()) {
            savedAccountsStore.saveActiveSession(
                userId = accountUid,
                username = profile.uniqueId,
                email = resolvedEmail
            )
        }
    }

    // Never block authenticated users behind a full-screen spinner; render immediately from cache while syncing in background.

    if (bootstrapError != null && myProfile == null && !showInitialProfileSetup) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Profile load karne me samasya aayi",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = bootstrapError.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { viewModel.retryBootstrap() }) {
                        Text("Retry")
                    }
                    OutlinedButton(onClick = {
                        onExitToLogin(null)
                        signOutUser(credentialManager, scope, context = context)
                    }) {
                        Text("Sign Out")
                    }
                }
            }
        }
        return
    }

    val isSavingProfile by viewModel.isSavingProfile.collectAsStateWithLifecycle()
    val profileSaveError by viewModel.profileSaveError.collectAsStateWithLifecycle()

    if (showInitialProfileSetup && !viewModel.isOwner) {
        LaunchedEffect(Unit) {
            onExitToLogin("Please tap 'Create New Account' to complete your profile.")
            signOutUser(credentialManager, scope, context = context)
        }
        Box(modifier = Modifier.fillMaxSize())
        return
    }

    if (myProfile?.blockedByOwner == true && !viewModel.isOwner) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Account Suspended",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Aapka account community guidelines ke tahat temporarily block kiya gaya hai.",
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                OutlinedButton(onClick = {
                    onExitToLogin(null)
                    signOutUser(credentialManager, scope, context = context)
                }) {
                    Text("Sign Out")
                }
            }
        }
        return
    }

    if (viewModel.isOwner) {
        val ownerNotifPermissionLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) {
            OwnerAlertBackgroundService.startIfOwner(context)
        }
        LaunchedEffect(viewModel.isOwner) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !SukoonNotificationHelper.hasNotificationPermission(context) &&
                !themePrefs.hasPromptedNotifications()
            ) {
                themePrefs.markPromptedNotifications()
                ownerNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                OwnerAlertBackgroundService.startIfOwner(context)
            }
        }
        AdminControlScreen(
            viewModel = viewModel,
            onLogout = {
                OwnerAlertBackgroundService.stop(context)
                viewModel.setOnline(false)
                onExitToLogin(null)
                signOutUser(credentialManager, scope, context = context)
            }
        )
        return
    }

    LaunchedEffect(Unit) {
        OwnerAlertBackgroundService.stop(context)
    }

    val navController = rememberNavController()
    var requestedHomeTab by remember { mutableStateOf<Int?>(null) }
    var pendingPickerStoryMedia by remember { mutableStateOf<Pair<String, Uri>?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            viewModel.showStatusBanner("Notifications off hain. Aap Settings se kabhi bhi ON kar sakte hain.")
        }
    }

    var showNotificationRationale by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !SukoonNotificationHelper.hasNotificationPermission(context) &&
                !themePrefs.hasPromptedNotifications()
        )
    }

    if (showNotificationRationale && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AlertDialog(
            onDismissRequest = {
                themePrefs.markPromptedNotifications()
                showNotificationRationale = false
            },
            icon = {
                Icon(
                    imageVector = Icons.Default.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text("Notifications On Karein? 🔔", fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "Naye personal messages, voice notes aur Follow Requests ki alert turant paane ke liye notification permission allow karein."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        themePrefs.markPromptedNotifications()
                        showNotificationRationale = false
                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                ) {
                    Text("Allow Notifications", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        themePrefs.markPromptedNotifications()
                        showNotificationRationale = false
                    }
                ) {
                    Text("Abhi Nahi")
                }
            }
        )
    }

    LaunchedEffect(pendingDeepLink) {
        val link = pendingDeepLink ?: return@LaunchedEffect
        when (link) {
            is NotificationDeepLink.FollowRequests -> {
                requestedHomeTab = 0
                navController.navigate("home") {
                    launchSingleTop = true
                    popUpTo("home") { inclusive = false }
                }
            }
            is NotificationDeepLink.NotificationsCenter -> {
                navController.navigate("notifications") {
                    launchSingleTop = true
                }
            }
            is NotificationDeepLink.GupShupRoom -> {
                requestedHomeTab = 1
                navController.navigate("home") {
                    launchSingleTop = true
                    popUpTo("home") { inclusive = false }
                }
                val encTitle = Uri.encode(com.example.notifications.AntakshariReminderScheduler.GUPSHUP_ROOM_TITLE)
                navController.navigate("chat_room/${com.example.notifications.AntakshariReminderScheduler.GUPSHUP_ROOM_ID}/$encTitle") {
                    launchSingleTop = true
                }
            }
            is NotificationDeepLink.PrivateChat -> {
                requestedHomeTab = 0
                navController.navigate("home") {
                    launchSingleTop = true
                    popUpTo("home") { inclusive = false }
                }
                val encName = Uri.encode(link.friendName)
                val encUnique = Uri.encode(link.friendUniqueId)
                navController.navigate("private_chat/${link.chatId}/${link.friendId}/$encName/${link.friendAvatarIndex}/$encUnique") {
                    launchSingleTop = true
                }
            }
        }
        onConsumeDeepLink()
    }

    val initialDestination = remember(sessionKey) {
        when {
            viewModel.isOwner -> "host_panel"
            !themePrefs.hasCompletedLanguageSelection(activeProfileId) -> "language_selection"
            else -> "home"
        }
    }

    val incomingCallSession by viewModel.incomingCallSession.collectAsStateWithLifecycle()
    val activeCallSession by viewModel.activeCallSession.collectAsStateWithLifecycle()
    val callErrorMessage by viewModel.callErrorMessage.collectAsStateWithLifecycle()
    val uploadProgressState by UploadProgressManager.state.collectAsStateWithLifecycle()

    Box(modifier = Modifier.fillMaxSize()) {
    NavHost(navController = navController, startDestination = initialDestination) {
        composable("language_selection") {
            LanguageSelectionScreen(
                initialSelectedCode = themePrefs.getPreferredAppLanguage(),
                onContinue = { selectedLang ->
                    themePrefs.setPreferredAppLanguage(selectedLang.code)
                    themePrefs.markLanguageSelectionCompleted(activeProfileId, selectedLang.code)
                    onSelectLanguage(selectedLang.code)
                    viewModel.savePreferredAppLanguage(selectedLang.code)
                    onLanguageSelectionCompleted()
                    navController.navigate("home") {
                        popUpTo("language_selection") { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }

        composable("home") {
            HomeScreen(
                viewModel = viewModel,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                appLanguage = appLanguage,
                onSelectLanguage = onSelectLanguage,
                requestedTab = requestedHomeTab,
                onRequestedTabConsumed = { requestedHomeTab = null },
                incomingSharedMedia = pendingPickerStoryMedia ?: incomingSharedMedia,
                onConsumeIncomingSharedMedia = {
                    if (pendingPickerStoryMedia != null) {
                        pendingPickerStoryMedia = null
                    } else {
                        onConsumeIncomingSharedMedia()
                    }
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
                        navController.navigate("host_panel") { launchSingleTop = true }
                    }
                },
                onOpenProfileSettings = {
                    navController.navigate("profile_settings")
                },
                onOpenSettings = {
                    navController.navigate("settings")
                },
                onOpenNotifications = {
                    navController.navigate("notifications")
                },
                onOpenReelUpload = {
                    navController.navigate("reel_upload") { launchSingleTop = true }
                },
                onOpenCreatorProfile = { creatorId ->
                    if (creatorId.isNotBlank()) {
                        val encId = Uri.encode(creatorId)
                        navController.navigate("creator_profile/$encId") { launchSingleTop = true }
                    }
                }
            )
        }

        composable("notifications") {
            val notificationsState by viewModel.notificationsList.collectAsStateWithLifecycle()
            val unreadCount by viewModel.unreadNotificationCount.collectAsStateWithLifecycle()
            val chatRequestsState by viewModel.chatRequests.collectAsStateWithLifecycle()
            val privateInfoState by viewModel.myPrivateInfo.collectAsStateWithLifecycle()
            val optAccepted by viewModel.optimisticAcceptedRequests.collectAsStateWithLifecycle()
            val optRemoved by viewModel.optimisticRemovedRequestIds.collectAsStateWithLifecycle()
            val pendingFollowBack by viewModel.pendingFollowBackUserIds.collectAsStateWithLifecycle()
            val followingIds by viewModel.acceptedFollowerIds.collectAsStateWithLifecycle()
            val blockedIds = (privateInfoState as? UiState.Success)?.data?.blockedUserIds.orEmpty()
            val pendingIncomingRequests = remember(chatRequestsState, blockedIds, optAccepted, optRemoved, viewModel.currentUserId) {
                (chatRequestsState as? UiState.Success)?.data.orEmpty().filter {
                    it.status == "PENDING" &&
                        it.receiverId == viewModel.currentUserId &&
                        it.requesterId !in blockedIds &&
                        it.id !in optAccepted &&
                        it.id !in optRemoved
                }
            }
            val recentlyAcceptedRequests = remember(optAccepted, viewModel.currentUserId) {
                optAccepted.values
                    .filter { it.receiverId == viewModel.currentUserId }
                    .toList()
            }
            val ownerEscalations by viewModel.ownerEscalations.collectAsStateWithLifecycle()
            NotificationsScreen(
                notificationsState = notificationsState,
                unreadCount = unreadCount,
                incomingRequests = pendingIncomingRequests,
                recentlyAcceptedRequests = recentlyAcceptedRequests,
                pendingFollowBackUserIds = pendingFollowBack,
                followingUserIds = followingIds,
                ownerEscalations = if (viewModel.isOwner) ownerEscalations else emptyList(),
                onFetchUserProfile = { uid, cb -> viewModel.fetchUserProfile(uid, cb) },
                onAcceptRequest = { req -> viewModel.acceptFollowRequest(req) },
                onRejectRequest = { req -> viewModel.declineOrCancelRequest(req.id) },
                onFollowBack = { req ->
                    viewModel.followBackUser(
                        targetUserId = req.requesterId,
                        uniqueId = req.requesterUniqueId,
                        avatarIndex = req.requesterAvatarIndex
                    )
                },
                onMarkRead = { notifId -> viewModel.markNotificationAsRead(notifId) },
                onMarkAllRead = { viewModel.markAllNotificationsAsRead() },
                onMarkEscalationRead = { escId -> viewModel.markOwnerEscalationRead(escId) },
                onBack = { navController.popBackStack() }
            )
        }

        composable("profile_settings") {
            val privateInfoState by viewModel.myPrivateInfo.collectAsStateWithLifecycle()
            @Suppress("UNUSED_VARIABLE")
            val privForQuota = (privateInfoState as? UiState.Success)?.data
            val privateChatsState by viewModel.privateChats.collectAsStateWithLifecycle()
            val chatRequestsState by viewModel.chatRequests.collectAsStateWithLifecycle()
            val myDilKiBaatLikes by viewModel.myDilKiBaatLikes.collectAsStateWithLifecycle()
            val estimatedRewardBalance by viewModel.estimatedRewardBalance.collectAsStateWithLifecycle()
            val myRewardClaims by viewModel.myRewardClaims.collectAsStateWithLifecycle()
            val acceptedChats = (privateChatsState as? UiState.Success)?.data.orEmpty()
            val allRequests = (chatRequestsState as? UiState.Success)?.data.orEmpty()
            val optAccepted by viewModel.optimisticAcceptedRequests.collectAsStateWithLifecycle()
            val optRemoved by viewModel.optimisticRemovedRequestIds.collectAsStateWithLifecycle()
            val pendingFollowBack by viewModel.pendingFollowBackUserIds.collectAsStateWithLifecycle()
            val (followers, following) = remember(acceptedChats, allRequests, optAccepted, optRemoved, viewModel.currentUserId) {
                buildFollowConnections(viewModel.currentUserId, acceptedChats, allRequests, optAccepted, optRemoved)
            }
            val availableFriendsForStory = remember(followers, following) {
                (followers + following)
                    .distinctBy { it.userId }
                    .filter { it.userId.isNotBlank() }
                    .map { item ->
                        val name = item.nickname.ifBlank { "Dost" }
                        val handle = item.uniqueId.trim()
                        val label = if (handle.isNotBlank()) "$name ($handle)" else name
                        item.userId to label
                    }
            }

            ProfileSettingsScreen(
                profile = myProfile,
                currentUid = sessionKey,
                currentAuthUid = user.uid,
                currentEmail = user.email.orEmpty(),
                savedAccounts = savedAccounts,
                isGuestMode = false,
                followers = followers,
                following = following,
                pendingFollowBackUserIds = pendingFollowBack,
                acceptedChats = acceptedChats,
                availableFriends = availableFriendsForStory,
                remainingPostsToday = viewModel.remainingDailyPostsAndStories(),
                myDilKiBaatLikes = myDilKiBaatLikes,
                estimatedRewardBalance = estimatedRewardBalance,
                myRewardClaims = myRewardClaims,
                onSearchUsers = { q -> viewModel.searchMentionableUsers(q) },
                onSaveListenerSettings = { mode, status, topics, languages ->
                    viewModel.saveListenerSettings(mode, status, topics, languages)
                },
                onSaveUpiId = { upi ->
                    viewModel.saveUpiId(upi)
                },
                onWithdrawToUpi = { upi ->
                    viewModel.withdrawToUpi(upi)
                },
                onAcceptFollowerRequest = { item ->
                    item.request?.let { viewModel.acceptFollowRequest(it) }
                },
                onFollowBackUser = { item ->
                    viewModel.followBackUser(
                        targetUserId = item.userId,
                        uniqueId = item.uniqueId,
                        avatarIndex = item.avatarIndex
                    )
                },
                onRemoveConnection = { item ->
                    if (item.isPending) {
                        viewModel.declineOrCancelRequest(item.pairId)
                    } else {
                        viewModel.unfollowFriend(item.pairId)
                    }
                },
                onEditProfile = {
                    navController.navigate("edit_profile")
                },
                onSwitchSavedAccount = { targetAccount ->
                    viewModel.setOnline(false)
                    onSwitchActiveProfile(targetAccount)
                },
                onAddAnotherGmailAccount = {
                    onStartAddAnotherAccount()
                },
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
                onUnlockExtraPostsReward = { viewModel.unlockExtraDailyPostsReward() },
                onShowMessage = { msg -> viewModel.showStatusBanner(msg) },
                onBack = { navController.popBackStack() },
                onOpenSettings = {
                    navController.navigate("settings")
                },
                onOpenEarningsWallet = {
                    navController.navigate("earnings_wallet")
                },
                onOpenHelpCenter = {
                    navController.navigate("help_center")
                },
                myLiveReels = viewModel.myLiveReels.collectAsStateWithLifecycle().value,
                myMediaPosts = viewModel.myMediaPosts.collectAsStateWithLifecycle().value,
                onOpenReelUpload = {
                    navController.navigate("reel_upload") { launchSingleTop = true }
                },
                onOpenReelPlayer = { reel ->
                    val encReelId = Uri.encode(reel.id.ifBlank { "_" })
                    val encCreatorId = Uri.encode(viewModel.currentUserId.ifBlank { "_" })
                    navController.navigate("reel_player/creator/$encReelId/$encCreatorId") { launchSingleTop = true }
                }
            )
        }

        composable("help_center") {
            HelpCenterScreen(
                onSubmitTicket = { categoryTag, message, onResult ->
                    viewModel.submitHelpCenterTicket(categoryTag, message, onResult)
                },
                onOpenSupportChat = {
                    val encStyle = Uri.encode("Dil Se Sukoon")
                    navController.navigate("ai_chat?style=$encStyle") {
                        launchSingleTop = true
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable("earnings_wallet") {
            DisposableEffect(Unit) {
                viewModel.setConfessionsFeedActive(true)
                onDispose { viewModel.setConfessionsFeedActive(false) }
            }
            val myDilKiBaatPosts by viewModel.myDilKiBaatPosts.collectAsStateWithLifecycle()
            val likeGameCoins by viewModel.likeGameCoins.collectAsStateWithLifecycle()
            val paidTalkMinutes by viewModel.paidTalkMinutes.collectAsStateWithLifecycle()
            val estimatedRewardBalanceDouble by viewModel.estimatedRewardBalanceDouble.collectAsStateWithLifecycle()
            val rewardsConfig by viewModel.rewardsConfig.collectAsStateWithLifecycle()
            val liveSettings by viewModel.liveSettings.collectAsStateWithLifecycle()
            val myRewardClaims by viewModel.myRewardClaims.collectAsStateWithLifecycle()
            EarningsWalletScreen(
                profile = myProfile,
                isGuestMode = false,
                myDilKiBaatPosts = myDilKiBaatPosts,
                likeGameCoins = likeGameCoins,
                paidTalkMinutes = paidTalkMinutes,
                estimatedRewardBalanceDouble = estimatedRewardBalanceDouble,
                rewardsConfig = rewardsConfig,
                liveSettings = liveSettings,
                myRewardClaims = myRewardClaims,
                onSaveUpiId = { upi -> viewModel.saveUpiId(upi) },
                onWithdrawToUpi = { upi -> viewModel.withdrawToUpi(upi) },
                onBack = { navController.popBackStack() }
            )
        }

        composable("settings") {
            val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
            val prefOnlineVisibility by themePrefs.onlineVisibilityEnabled.collectAsState()
            val privateInfoState by viewModel.myPrivateInfo.collectAsStateWithLifecycle()
            val isPrivateAccount by viewModel.isPrivateAccount.collectAsStateWithLifecycle()
            val blockedUserIds = (privateInfoState as? com.example.data.UiState.Success)?.data?.blockedUserIds.orEmpty()
            SettingsScreen(
                currentUid = sessionKey,
                currentAuthUid = user.uid,
                currentEmail = user.email.orEmpty(),
                currentProfile = myProfile,
                isGuestMode = false,
                savedAccounts = savedAccounts,
                isDarkTheme = isDarkTheme,
                onToggleTheme = onToggleTheme,
                notificationsEnabled = notificationsEnabled,
                onToggleNotifications = onToggleNotifications,
                onlineVisibilityEnabled = myProfile?.showOnlineStatus ?: prefOnlineVisibility,
                onToggleOnlineVisibility = { enabled ->
                    viewModel.toggleOnlineVisibility(enabled)
                },
                isPrivateAccount = isPrivateAccount,
                onTogglePrivateAccount = { enabled ->
                    viewModel.togglePrivateAccount(enabled)
                },
                blockedUserIds = blockedUserIds,
                onLoadBlockedUserProfile = { targetUid, cb ->
                    viewModel.fetchUserProfile(targetUid, cb)
                },
                onUnblockUser = { targetUid, displayName ->
                    viewModel.unblockUser(targetUid, displayName)
                },
                appLanguage = appLanguage,
                isDeletingAccount = isDeletingAccount,
                onOpenAccountsCenter = {
                    navController.navigate("accounts_settings")
                },
                onSwitchLinkedProfile = { targetAccount ->
                    viewModel.setOnline(false)
                    onSwitchActiveProfile(targetAccount)
                },
                onCreateLinkedProfile = { nickname, requestedUsername, avatarIndex, onResult ->
                    viewModel.createLinkedAccountId(nickname, requestedUsername, avatarIndex, onResult)
                },
                onGoogleAccountAuthenticated = { uid ->
                    onGoogleAccountSelected(uid)
                },
                onOpenLanguageSettings = {
                    navController.navigate("language_settings")
                },
                onOpenCommunityRules = {
                    navController.navigate("community_rules")
                },
                onOpenPrivacyPolicy = {
                    navController.navigate("privacy_policy")
                },
                onOpenHelpCenter = {
                    navController.navigate("help_center")
                },
                onOpenProfile = {
                    navController.navigate("profile_settings")
                },
                hasActiveVipFrame = myProfile?.hasActiveVipFrame() == true,
                onUnlockVipFrame = {
                    viewModel.unlockGoldenVipFrame()
                },
                onSignOut = {
                    viewModel.setOnline(false)
                    onExitToLogin(null)
                    signOutUser(credentialManager, scope, context = context)
                },
                onDeleteAccount = {
                    val userEmail = user.email.orEmpty()
                    val otherLinked = savedAccounts.filter { acc ->
                        !acc.isGuest && acc.uid != sessionKey && (
                            acc.ownerUid == user.uid ||
                                acc.uid == user.uid ||
                                (userEmail.isNotBlank() && acc.email.equals(userEmail, ignoreCase = true))
                            )
                    }
                    viewModel.deleteMyAccount(
                        hasOtherLinkedAccounts = otherLinked.isNotEmpty(),
                        onFinishSignOut = {
                            onExitToLogin(null)
                            signOutUser(credentialManager, scope, context = context)
                        },
                        onCompleted = { msg ->
                            savedAccountsStore.removeAccount(sessionKey)
                            if (otherLinked.isNotEmpty()) {
                                onSwitchActiveProfile(otherLinked.first())
                                viewModel.showStatusBanner(msg)
                            } else {
                                onExitToLogin(msg)
                            }
                        }
                    )
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable("language_settings") {
            LanguageSettingsScreen(
                appLanguage = appLanguage,
                onSelectLanguage = onSelectLanguage,
                onBack = { navController.popBackStack() }
            )
        }

        composable("accounts_settings") {
            AccountsSettingsScreen(
                currentUid = sessionKey,
                currentAuthUid = user.uid,
                currentEmail = user.email.orEmpty(),
                currentProfile = myProfile,
                savedAccounts = savedAccounts,
                appLanguage = appLanguage,
                onSwitchLinkedProfile = { targetAccount ->
                    viewModel.setOnline(false)
                    onSwitchActiveProfile(targetAccount)
                    navController.popBackStack()
                },
                onCreateLinkedProfile = { nickname, requestedUsername, avatarIndex, onResult ->
                    viewModel.createLinkedAccountId(nickname, requestedUsername, avatarIndex, onResult)
                },
                onGoogleAccountAuthenticated = { uid ->
                    onGoogleAccountSelected(uid)
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable("community_rules") {
            CommunityRulesScreen(
                appLanguage = appLanguage,
                onBack = { navController.popBackStack() }
            )
        }

        composable("privacy_policy") {
            PrivacyPolicyScreen(
                appLanguage = appLanguage,
                onBack = { navController.popBackStack() }
            )
        }

        composable("edit_profile") {
            val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()
            val privateChatsState by viewModel.privateChats.collectAsStateWithLifecycle()
            val chatRequestsState by viewModel.chatRequests.collectAsStateWithLifecycle()
            val acceptedChats = (privateChatsState as? UiState.Success)?.data.orEmpty()
            val allRequests = (chatRequestsState as? UiState.Success)?.data.orEmpty()
            val (followers, following) = remember(acceptedChats, allRequests, viewModel.currentUserId) {
                buildFollowConnections(viewModel.currentUserId, acceptedChats, allRequests)
            }
            ProfileSetupScreen(
                profile = myProfile,
                isEditingExisting = true,
                isGuestMode = false,
                isDeletingAccount = isDeletingAccount,
                isSaving = isSavingProfile,
                saveErrorMessage = profileSaveError,
                onClearSaveError = { viewModel.clearProfileSaveError() },
                appLanguage = appLanguage,
                onSelectLanguage = onSelectLanguage,
                followers = followers,
                following = following,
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
                    val userEmail = user.email.orEmpty()
                    val otherLinked = savedAccounts.filter { acc ->
                        !acc.isGuest && acc.uid != sessionKey && (
                            acc.ownerUid == user.uid ||
                                acc.uid == user.uid ||
                                (userEmail.isNotBlank() && acc.email.equals(userEmail, ignoreCase = true))
                            )
                    }
                    viewModel.deleteMyAccount(
                        hasOtherLinkedAccounts = otherLinked.isNotEmpty(),
                        onFinishSignOut = {
                            onExitToLogin(null)
                            signOutUser(credentialManager, scope, context = context)
                        },
                        onCompleted = { msg ->
                            savedAccountsStore.removeAccount(sessionKey)
                            if (otherLinked.isNotEmpty()) {
                                onSwitchActiveProfile(otherLinked.first())
                                viewModel.showStatusBanner(msg)
                            } else {
                                onExitToLogin(msg)
                            }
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
                onBack = { navController.popBackStack() },
                onSwitchToHostAi = { mood ->
                    val style = if (mood.contains("Comedy", ignoreCase = true)) "Comedy Dost" else "Dil Se Sukoon"
                    val encStyle = Uri.encode(style)
                    navController.navigate("ai_chat?style=$encStyle") {
                        popUpTo("home")
                    }
                }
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
                showBackButton = navController.previousBackStackEntry != null,
                onBack = {
                    if (navController.previousBackStackEntry != null) {
                        navController.popBackStack()
                    }
                },
                onSwitchToUserView = {
                    navController.navigate("home") {
                        launchSingleTop = true
                    }
                }
            )
        }

        composable("reel_upload") {
            LaunchedEffect(Unit) {
                viewModel.refreshMyReelUploadsQuota()
            }
            val uploadsUsedToday by viewModel.myReelUploadsLast24h.collectAsStateWithLifecycle()
            ReelUploadScreen(
                uploadsUsedToday = uploadsUsedToday,
                onCheckDuplicateHash = { hash -> viewModel.checkDuplicateReelHash(hash) },
                onPublishReel = { videoUrl, thumbUrl, caption, durationSec, fileHash, hashtags, cat, aud, isAi, copyrightOk, hq, hideCounts, hideId, onResult ->
                    viewModel.publishReel(
                        videoUrl = videoUrl,
                        thumbnailUrl = thumbUrl,
                        caption = caption,
                        durationSeconds = durationSec,
                        fileHash = fileHash,
                        hashtags = hashtags,
                        category = cat,
                        audience = aud,
                        isAiGenerated = isAi,
                        copyrightConfirmed = copyrightOk,
                        highQualityUpload = hq,
                        hideLikeShareCounts = hideCounts,
                        hideId = hideId,
                        onResult = onResult
                    )
                },
                onOpenStoryWithMedia = { mediaType, uri ->
                    pendingPickerStoryMedia = mediaType to uri
                    requestedHomeTab = 0
                    navController.popBackStack()
                },
                onBack = { navController.popBackStack() },
                onPublished = {
                    requestedHomeTab = 4
                    navController.popBackStack()
                }
            )
        }

        composable(
            route = "creator_profile/{creatorId}",
            arguments = listOf(navArgument("creatorId") { type = NavType.StringType })
        ) { backStackEntry ->
            val creatorId = Uri.decode(backStackEntry.arguments?.getString("creatorId").orEmpty())
            val creatorCtx = androidx.compose.ui.platform.LocalContext.current
            var creatorProfile by remember(creatorId) {
                mutableStateOf<UserPublicProfile?>(
                    if (creatorId.isNotBlank()) {
                        com.example.data.FriendProfileCache.get(creatorCtx, creatorId)?.toUserPublicProfile()
                    } else null
                )
            }
            LaunchedEffect(creatorId) {
                if (creatorId.isNotBlank()) {
                    viewModel.fetchUserProfile(creatorId) { prof ->
                        if (prof != null) creatorProfile = prof
                    }
                }
            }
            val creatorReelsFlow = remember(creatorId) { viewModel.observeCreatorLiveReels(creatorId) }
            val creatorLiveReels by creatorReelsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            val allConfessionsState by viewModel.confessions.collectAsStateWithLifecycle()
            val privateChatsState by viewModel.privateChats.collectAsStateWithLifecycle()
            val chatRequestsState by viewModel.chatRequests.collectAsStateWithLifecycle()
            val isSelfProfile = creatorId == viewModel.currentUserId

            val creatorMediaPosts = remember(allConfessionsState, creatorId) {
                (allConfessionsState as? UiState.Success)?.data
                    ?.filter { it.authorId == creatorId && it.isMediaPost() && it.isLive() }
                    ?.sortedByDescending { it.createdAtMs }
                    .orEmpty()
            }

            val connectionStatus = remember(privateChatsState, chatRequestsState, creatorId) {
                if (creatorId.isBlank() || isSelfProfile) ConnectionStatus.NONE
                else viewModel.connectionStateFor(creatorId).first
            }

            val optAcceptedSelf by viewModel.optimisticAcceptedRequests.collectAsStateWithLifecycle()
            val optRemovedSelf by viewModel.optimisticRemovedRequestIds.collectAsStateWithLifecycle()
            val (selfFollowersCount, selfFollowingCount) = remember(privateChatsState, chatRequestsState, optAcceptedSelf, optRemovedSelf, viewModel.currentUserId, isSelfProfile) {
                if (isSelfProfile) {
                    val accepted = (privateChatsState as? UiState.Success)?.data.orEmpty()
                    val reqs = (chatRequestsState as? UiState.Success)?.data.orEmpty()
                    val (f, fl) = buildFollowConnections(viewModel.currentUserId, accepted, reqs, optAcceptedSelf, optRemovedSelf)
                    f.count { !it.isPending } to fl.size
                } else {
                    0 to 0
                }
            }

            val targetProfile = remember(creatorProfile, creatorLiveReels, creatorId) {
                creatorProfile ?: UserPublicProfile(
                    id = creatorId,
                    userId = creatorId,
                    nickname = creatorLiveReels.firstOrNull()?.creatorName?.ifBlank { "Creator" } ?: "Creator",
                    uniqueId = creatorLiveReels.firstOrNull()?.creatorUniqueId.orEmpty(),
                    avatarIndex = creatorLiveReels.firstOrNull()?.creatorAvatarIndex ?: 0L,
                    avatarBase64 = creatorLiveReels.firstOrNull()?.creatorAvatarBase64
                )
            }

            CreatorProfileScreen(
                creatorId = creatorId,
                creatorProfile = creatorProfile,
                creatorLiveReels = creatorLiveReels,
                creatorMediaPosts = creatorMediaPosts,
                isSelf = isSelfProfile,
                connectionStatus = connectionStatus,
                followersCount = selfFollowersCount,
                followingCount = selfFollowingCount,
                onToggleFollow = {
                    viewModel.toggleFollowCreatorFromReel(
                        ReelItem(
                            creatorId = creatorId,
                            creatorName = targetProfile.publicDisplayName(),
                            creatorUniqueId = targetProfile.uniqueId,
                            creatorAvatarIndex = targetProfile.avatarIndex,
                            creatorAvatarBase64 = targetProfile.avatarBase64
                        )
                    )
                },
                onMessageUser = {
                    if (viewModel.isGuestMode) {
                        viewModel.showStatusBanner("Message bhejne ke liye Google account se sign in karein.")
                    } else if (creatorId.isNotBlank() && !isSelfProfile) {
                        viewModel.startPrivateChatWith(targetProfile) { chatId ->
                            val encName = Uri.encode(targetProfile.publicDisplayName())
                            val encUnique = Uri.encode(targetProfile.uniqueId.ifBlank { "#SUK0000" })
                            navController.navigate("private_chat/$chatId/$creatorId/$encName/${targetProfile.avatarIndex}/$encUnique") {
                                launchSingleTop = true
                            }
                        }
                    }
                },
                onEditProfile = {
                    navController.navigate("edit_profile") { launchSingleTop = true }
                },
                onOpenReelPlayer = { reel ->
                    val encReelId = Uri.encode(reel.id.ifBlank { "_" })
                    val encCreatorId = Uri.encode(creatorId.ifBlank { "_" })
                    navController.navigate("reel_player/creator/$encReelId/$encCreatorId") { launchSingleTop = true }
                },
                onOpenUpload = {
                    navController.navigate("reel_upload") { launchSingleTop = true }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = "reel_player/{mode}/{initialReelId}/{creatorId}",
            arguments = listOf(
                navArgument("mode") { type = NavType.StringType },
                navArgument("initialReelId") { type = NavType.StringType },
                navArgument("creatorId") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val mode = backStackEntry.arguments?.getString("mode").orEmpty()
            val rawReelId = Uri.decode(backStackEntry.arguments?.getString("initialReelId").orEmpty())
            val initialReelId = rawReelId.takeIf { it.isNotBlank() && it != "_" }
            val rawCreatorId = Uri.decode(backStackEntry.arguments?.getString("creatorId").orEmpty())
            val creatorId = rawCreatorId.takeIf { it.isNotBlank() && it != "_" }.orEmpty()

            val feedReels by viewModel.liveReels.collectAsStateWithLifecycle()
            val hasCompletedInitialReelServerSync by viewModel.hasCompletedInitialReelServerSync.collectAsStateWithLifecycle()
            val adminReels by viewModel.allReelsForAdmin.collectAsStateWithLifecycle()
            val creatorReelsFlow = remember(creatorId) { viewModel.observeCreatorLiveReels(creatorId) }
            val creatorReels by creatorReelsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
            val likedReelIds by viewModel.myLikedReelIds.collectAsStateWithLifecycle()
            val followingIds by viewModel.acceptedFollowerIds.collectAsStateWithLifecycle()
            val pendingFollowIds by viewModel.pendingFollowUserIds.collectAsStateWithLifecycle()
            val connectedFriendChats by viewModel.connectedFriendChats.collectAsStateWithLifecycle()
            val friendProfiles = remember { mutableStateMapOf<String, com.example.data.UserPublicProfile?>() }

            val reelsToDisplay = when (mode) {
                "creator" -> creatorReels
                "admin" -> adminReels
                else -> feedReels
            }
            LaunchedEffect(reelsToDisplay.map { it.id }) {
                if (reelsToDisplay.isNotEmpty()) {
                    viewModel.refreshLikedReelIds(reelsToDisplay)
                }
            }

            val searchUserResults by viewModel.searchResults.collectAsStateWithLifecycle()
            val confessionsForSearchState by viewModel.confessions.collectAsStateWithLifecycle()
            val postsForSearch = remember(confessionsForSearchState) {
                (confessionsForSearchState as? UiState.Success)?.data
                    ?.filter { it.isMediaPost() && it.isLive() }
                    .orEmpty()
            }

            ReelsFeedView(
                reels = reelsToDisplay,
                likedReelIds = likedReelIds,
                hasCompletedInitialServerSync = if (mode == "creator" || mode == "admin") true else hasCompletedInitialReelServerSync,
                isOwner = viewModel.isOwner,
                isGuestMode = viewModel.isGuestMode,
                currentUserId = viewModel.currentUserId,
                followingIds = followingIds,
                pendingFollowIds = pendingFollowIds,
                friendIds = followingIds,
                connectedFriendChats = connectedFriendChats,
                friendProfiles = friendProfiles,
                initialReelId = initialReelId,
                showBackButton = true,
                applyNavigationBarPadding = true,
                onBack = { navController.popBackStack() },
                onOpenUpload = { navController.navigate("reel_upload") { launchSingleTop = true } },
                onOpenCreatorProfile = { cid ->
                    if (cid.isNotBlank()) {
                        val enc = Uri.encode(cid)
                        navController.navigate("creator_profile/$enc") { launchSingleTop = true }
                    }
                },
                onOpenAdminReview = {
                    if (viewModel.isOwner) {
                        navController.navigate("host_panel") { launchSingleTop = true }
                    }
                },
                onToggleLike = { reel -> viewModel.toggleReelLike(reel) },
                onToggleFollowCreator = { reel -> viewModel.toggleFollowCreatorFromReel(reel) },
                observeComments = { reelId -> viewModel.observeReelComments(reelId) },
                onPostComment = { reelId, text, hideId, onDone -> viewModel.postReelComment(reelId, text, hideId, onDone) },
                onShareToFriend = { reel, chat, onDone -> viewModel.shareReelToFriend(reel, chat, onDone) },
                onExternalShare = { reel -> viewModel.incrementReelShareCount(reel.id) },
                onDeleteReel = { reel -> viewModel.deleteOwnReel(reel) },
                onSubmitReport = { reelId, reason, note -> viewModel.reportReel(reelId, reason, note) },
                onLoadFriendProfile = { fid ->
                    if (!friendProfiles.containsKey(fid)) {
                        viewModel.fetchUserProfile(fid) { loaded ->
                            friendProfiles[fid] = loaded
                        }
                    }
                },
                onLoadMoreReels = {
                    if (mode != "creator" && mode != "admin") {
                        viewModel.loadMoreReels()
                    }
                },
                postsForSearch = postsForSearch,
                searchUserResults = searchUserResults,
                onSearchUsersQuery = { q ->
                    if (q.isBlank()) viewModel.clearSearchResults() else viewModel.searchUsers(q)
                },
                onToggleFollowUser = { u ->
                    viewModel.toggleFollowCreatorFromReel(
                        ReelItem(
                            creatorId = u.userId.ifBlank { u.id },
                            creatorName = u.nickname,
                            creatorUniqueId = u.uniqueId,
                            creatorAvatarIndex = u.avatarIndex,
                            creatorAvatarBase64 = u.avatarBase64
                        )
                    )
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (activeCallSession == null) {
        incomingCallSession?.let { incoming ->
            IncomingCallDialog(
                callSession = incoming,
                onAccept = { viewModel.acceptIncomingCall(incoming) },
                onDecline = { viewModel.declineIncomingCall(incoming.id) },
                onPermissionDenied = { msg ->
                    viewModel.showStatusBanner(msg)
                    viewModel.declineIncomingCall(incoming.id)
                }
            )
        }
    }

    GlobalUploadProgressBar(
        state = uploadProgressState,
        modifier = Modifier.align(Alignment.TopCenter)
    )
    }

    activeCallSession?.let { active ->
        val firestore = viewModel.firestoreForMedia()
        if (firestore != null) {
            LiveCallScreenDialog(
                callSession = active,
                currentUserId = viewModel.currentUserId,
                firestore = firestore,
                onEndCall = { remoteTriggered ->
                    viewModel.endCall(active.id, remoteTriggered = remoteTriggered)
                },
                onSignalingError = { errMsg ->
                    viewModel.reportCallError(errMsg)
                }
            )
        }
    }

    callErrorMessage?.let { errMsg ->
        AlertDialog(
            onDismissRequest = { viewModel.clearCallError() },
            title = { Text("Call Error", fontWeight = FontWeight.Bold) },
            text = { Text(errMsg) },
            confirmButton = {
                Button(onClick = { viewModel.clearCallError() }) {
                    Text("OK")
                }
            }
        )
    }
}

private fun buildFollowConnections(
    currentUserId: String,
    acceptedChats: List<PrivateChat>,
    allRequests: List<ChatRequest>,
    optimisticAccepted: Map<String, ChatRequest> = emptyMap(),
    optimisticRemovedIds: Set<String> = emptySet()
): Pair<List<FollowConnectionItem>, List<FollowConnectionItem>> {
    val acceptedList = acceptedChats.map { chat ->
        val isU1 = chat.user1Id == currentUserId
        FollowConnectionItem(
            pairId = chat.id,
            userId = if (isU1) chat.user2Id else chat.user1Id,
            nickname = if (isU1) chat.user2Name else chat.user1Name,
            uniqueId = if (isU1) chat.user2UniqueId else chat.user1UniqueId,
            avatarIndex = if (isU1) chat.user2AvatarIndex else chat.user1AvatarIndex,
            isPending = false
        )
    }
    val optimisticAcceptedFollowers = optimisticAccepted.values
        .filter { it.receiverId == currentUserId && it.id !in optimisticRemovedIds }
        .map { req ->
            FollowConnectionItem(
                pairId = req.id,
                userId = req.requesterId,
                nickname = req.requesterName,
                uniqueId = req.requesterUniqueId,
                avatarIndex = req.requesterAvatarIndex,
                isPending = false,
                request = req
            )
        }
    val pendingIncoming = allRequests.filter {
        it.status == "PENDING" &&
            it.receiverId == currentUserId &&
            it.id !in optimisticAccepted &&
            it.id !in optimisticRemovedIds
    }.map { req ->
        FollowConnectionItem(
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
        it.status == "PENDING" &&
            it.requesterId == currentUserId &&
            it.id !in optimisticRemovedIds
    }.map { req ->
        FollowConnectionItem(
            pairId = req.id,
            userId = req.receiverId,
            nickname = req.receiverName,
            uniqueId = req.receiverUniqueId,
            avatarIndex = req.receiverAvatarIndex,
            isPending = true,
            request = req
        )
    }
    val followers = (acceptedList + optimisticAcceptedFollowers + pendingIncoming).distinctBy { it.userId }
    val following = (acceptedList + pendingOutgoing).distinctBy { it.userId }
    return followers to following
}

private fun parseIncomingSharedMedia(context: Context, intent: Intent?): Pair<String, Uri>? {
    if (intent == null || intent.action != Intent.ACTION_SEND) return null
    val mime = intent.type.orEmpty().lowercase()
    val mediaType = when {
        mime.startsWith("image/") -> "PHOTO"
        mime.startsWith("video/") -> "VIDEO"
        else -> return null
    }
    val streamUri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
    } else {
        @Suppress("DEPRECATION")
        intent.getParcelableExtra(Intent.EXTRA_STREAM)
    }
    if (streamUri == null) return null

    return try {
        val ext = when {
            mime.contains("png") -> "png"
            mime.contains("webp") -> "webp"
            mime.startsWith("video/") -> "mp4"
            else -> "jpg"
        }
        val dir = File(context.cacheDir, "incoming_share").apply { mkdirs() }
        // Clean old incoming files older than 24h so cache stays bounded
        val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        dir.listFiles()?.forEach { f -> if (f.lastModified() < cutoff) f.delete() }
        val target = File(dir, "shared_${System.currentTimeMillis()}.$ext")
        val copied = context.contentResolver.openInputStream(streamUri)?.use { input ->
            FileOutputStream(target).use { output ->
                input.copyTo(output)
            }
            true
        } == true
        if (copied && target.length() > 0L) {
            mediaType to Uri.fromFile(target)
        } else {
            target.delete()
            null
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to copy incoming shared media", e)
        null
    }
}

