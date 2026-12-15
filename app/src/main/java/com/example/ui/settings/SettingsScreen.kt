package com.example.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import com.example.auth.hasPasswordProviderLinked
import com.example.auth.onGoogleSignInClicked
import com.example.auth.rememberClassicGoogleSignInLauncher
import com.example.auth.sendForgotPasswordResetEmail
import com.example.auth.setOrChangeAccountPassword
import com.example.data.SavedAccount
import com.example.data.UserPublicProfile
import com.example.data.appStringsFor
import com.example.data.languageDisplayName
import com.example.ui.ads.RewardedVideoAdDialog
import com.example.ui.components.AvatarBadge
import com.example.ui.components.DeleteAccountConfirmDialog
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    currentUid: String,
    currentAuthUid: String = "",
    currentEmail: String = "",
    currentProfile: UserPublicProfile?,
    @Suppress("UNUSED_PARAMETER")
    isGuestMode: Boolean = false,
    savedAccounts: List<SavedAccount>,
    isDarkTheme: Boolean,
    onToggleTheme: () -> Unit,
    notificationsEnabled: Boolean = true,
    onToggleNotifications: (Boolean) -> Unit = {},
    appLanguage: String,
    isDeletingAccount: Boolean,
    onOpenAccountsCenter: () -> Unit = {},
    onSwitchLinkedProfile: (SavedAccount) -> Unit = {},
    onCreateLinkedProfile: (
        nickname: String,
        requestedUsername: String,
        avatarIndex: Long,
        onResult: (Result<UserPublicProfile>) -> Unit
    ) -> Unit = { _, _, _, _ -> },
    onGoogleAccountAuthenticated: (String) -> Unit = {},
    onOpenLanguageSettings: () -> Unit,
    onOpenCommunityRules: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenProfile: (() -> Unit)? = null,
    hasActiveVipFrame: Boolean = false,
    onUnlockVipFrame: () -> Unit = {},
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val strings = remember(appLanguage) { appStringsFor(appLanguage) }
    val snackbarHostState = remember { SnackbarHostState() }

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAccountSwitcherSheet by remember { mutableStateOf(false) }
    var showVipRewardAdDialog by remember { mutableStateOf(false) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var currentPasswordInput by remember { mutableStateOf("") }
    var newPasswordInput by remember { mutableStateOf("") }
    var confirmPasswordInput by remember { mutableStateOf("") }
    var showCurrentPassword by remember { mutableStateOf(false) }
    var showNewPassword by remember { mutableStateOf(false) }
    var passwordDialogError by remember { mutableStateOf<String?>(null) }
    var isSavingPassword by remember { mutableStateOf(false) }
    var isSendingResetFromSettings by remember { mutableStateOf(false) }
    var passwordLinkedVersion by remember { mutableStateOf(0) }

    val classicGoogleLauncher = rememberClassicGoogleSignInLauncher(
        onAuthSuccess = { user ->
            onGoogleAccountAuthenticated(user.uid)
        },
        onAuthError = { err ->
            scope.launch { snackbarHostState.showSnackbar(err) }
        },
        onAuthCancelled = {}
    )

    fun launchGoogleAccountPicker() {
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { user ->
                onGoogleAccountAuthenticated(user.uid)
            },
            onAuthError = { err ->
                scope.launch { snackbarHostState.showSnackbar(err) }
            },
            scope = scope,
            onAuthCancelled = {},
            classicSignInLauncher = classicGoogleLauncher,
            forceAccountPicker = true
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            scope.launch {
                snackbarHostState.showSnackbar("System notification permission off hai. Android Settings se enable karein.")
            }
        }
    }

    fun handleNotificationsToggle(newValue: Boolean) {
        onToggleNotifications(newValue)
        if (newValue && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    if (showDeleteDialog) {
        DeleteAccountConfirmDialog(
            isDeleting = isDeletingAccount,
            isGuestMode = false,
            onConfirmDelete = onDeleteAccount,
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showAccountSwitcherSheet) {
        AccountSwitcherBottomSheet(
            currentUid = currentUid,
            currentAuthUid = currentAuthUid,
            currentEmail = currentEmail,
            currentProfile = currentProfile,
            savedAccounts = savedAccounts,
            onSelectSameAccountProfile = { targetAccount ->
                showAccountSwitcherSheet = false
                onSwitchLinkedProfile(targetAccount)
            },
            onSwitchGoogleAccount = {
                launchGoogleAccountPicker()
            },
            onCreateLinkedProfile = onCreateLinkedProfile,
            onDismiss = { showAccountSwitcherSheet = false }
        )
    }

    if (showVipRewardAdDialog) {
        RewardedVideoAdDialog(
            rewardTitle = "Watch 1 Ad to Unlock 24-Hour Golden VIP Profile Frame 👑",
            onRewardEarned = { onUnlockVipFrame() },
            onDismiss = { showVipRewardAdDialog = false }
        )
    }

    val isPasswordLinked = remember(currentUid, showPasswordDialog, passwordLinkedVersion) {
        hasPasswordProviderLinked(runCatching { Firebase.auth.currentUser }.getOrNull())
    }

    if (showPasswordDialog) {
        val displayHandle = currentProfile?.uniqueId?.ifBlank { "@username" } ?: "@username"
        AlertDialog(
            onDismissRequest = {
                if (!isSavingPassword && !isSendingResetFromSettings) {
                    showPasswordDialog = false
                }
            },
            icon = {
                Icon(
                    imageVector = Icons.Default.Password,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = if (isPasswordLinked) "Change Password" else strings.setChangePasswordTitle,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Account: $displayHandle • Password set karne ke baad aap Login screen par apne @username aur password se bhi sign in kar sakte hain.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp)
                        )
                    }

                    if (isPasswordLinked) {
                        OutlinedTextField(
                            value = currentPasswordInput,
                            onValueChange = {
                                currentPasswordInput = it
                                passwordDialogError = null
                            },
                            label = { Text("Current Password (agar maange)") },
                            singleLine = true,
                            visualTransformation = if (showCurrentPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            trailingIcon = {
                                IconButton(onClick = { showCurrentPassword = !showCurrentPassword }) {
                                    Icon(
                                        imageVector = if (showCurrentPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (showCurrentPassword) "Hide current password" else "Show current password"
                                    )
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("settings_current_password_input")
                        )
                    }

                    OutlinedTextField(
                        value = newPasswordInput,
                        onValueChange = {
                            newPasswordInput = it
                            passwordDialogError = null
                        },
                        label = { Text("New Password (min 6 chars)") },
                        singleLine = true,
                        visualTransformation = if (showNewPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showNewPassword = !showNewPassword }) {
                                Icon(
                                    imageVector = if (showNewPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showNewPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_new_password_input")
                    )

                    OutlinedTextField(
                        value = confirmPasswordInput,
                        onValueChange = {
                            confirmPasswordInput = it
                            passwordDialogError = null
                        },
                        label = { Text("Confirm Password") },
                        singleLine = true,
                        visualTransformation = if (showNewPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_confirm_password_input")
                    )

                    if (isPasswordLinked) {
                        TextButton(
                            enabled = !isSavingPassword && !isSendingResetFromSettings,
                            onClick = {
                                val targetLookup = currentProfile?.uniqueId?.takeIf { it.isNotBlank() }
                                    ?: runCatching { Firebase.auth.currentUser?.email.orEmpty() }.getOrDefault("")
                                isSendingResetFromSettings = true
                                passwordDialogError = null
                                scope.launch {
                                    val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                                    val res = sendForgotPasswordResetEmail(db, targetLookup)
                                    isSendingResetFromSettings = false
                                    res.onSuccess { targetEmail ->
                                        showPasswordDialog = false
                                        snackbarHostState.showSnackbar(
                                            "Password reset link $targetEmail par bhej diya gaya hai! Gmail Inbox check karein."
                                        )
                                    }.onFailure { err ->
                                        passwordDialogError = err.localizedMessage ?: "Reset email nahi bheji ja saki."
                                    }
                                }
                            },
                            modifier = Modifier.testTag("settings_forgot_password_button")
                        ) {
                            Text(
                                text = if (isSendingResetFromSettings) "Reset link bhej rahe hain..." else "Forgot Password? Gmail par reset link bhejein",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (!passwordDialogError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = passwordDialogError.orEmpty(),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isSavingPassword && !isSendingResetFromSettings,
                    onClick = {
                        when {
                            newPasswordInput.length < 6 -> {
                                passwordDialogError = "Password kam se kam 6 characters ka hona chahiye."
                            }
                            newPasswordInput != confirmPasswordInput -> {
                                passwordDialogError = "Dono password match nahi kar rahe hain."
                            }
                            else -> {
                                isSavingPassword = true
                                passwordDialogError = null
                                scope.launch {
                                    val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                                    val res = setOrChangeAccountPassword(
                                        db = db,
                                        currentDisplayUniqueId = currentProfile?.uniqueId.orEmpty(),
                                        newPassword = newPasswordInput,
                                        currentPasswordForReauth = currentPasswordInput,
                                        activeProfileId = currentUid
                                    )
                                    isSavingPassword = false
                                    res.onSuccess { savedHandle ->
                                        passwordLinkedVersion++
                                        showPasswordDialog = false
                                        snackbarHostState.showSnackbar(
                                            "Password set ho gaya! Ab aap $savedHandle aur password se bhi login kar sakte hain."
                                        )
                                    }.onFailure { err ->
                                        passwordDialogError = err.localizedMessage ?: "Password save nahi ho saka."
                                    }
                                }
                            }
                        }
                    },
                    modifier = Modifier.testTag("settings_save_password_button")
                ) {
                    if (isSavingPassword) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Save Password", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSavingPassword && !isSendingResetFromSettings,
                    onClick = { showPasswordDialog = false }
                ) {
                    Text("Cancel")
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
                    Text(strings.settingsTitle, fontWeight = FontWeight.Bold)
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.backLabel
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // a) Light / Dark Theme & b) Full-Screen Languages + Notifications + VIP Frame
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "App Preferences",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 18.dp, top = 16.dp, bottom = 6.dp)
                        )

                        // Light / Dark Theme
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("settings_theme_row")
                                .clickable { onToggleTheme() }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isDarkTheme) Icons.Default.DarkMode else Icons.Default.LightMode,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.themeTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isDarkTheme) strings.darkModeLabel else strings.lightModeLabel,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            Switch(
                                checked = isDarkTheme,
                                onCheckedChange = { onToggleTheme() },
                                modifier = Modifier.testTag("settings_theme_switch")
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                        // Full-Screen Languages Selector
                        SettingsItemRow(
                            icon = Icons.Default.Language,
                            title = strings.appLanguageTitle,
                            subtitle = languageDisplayName(appLanguage),
                            testTag = "settings_language_row",
                            onClick = onOpenLanguageSettings
                        )

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                        // Notifications ON/OFF Toggle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("settings_notifications_row")
                                .clickable { handleNotificationsToggle(!notificationsEnabled) }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (notificationsEnabled) {
                                    Icons.Default.NotificationsActive
                                } else {
                                    Icons.Default.NotificationsOff
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.notificationsTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (notificationsEnabled) {
                                        strings.notificationsOnSubtitle
                                    } else {
                                        strings.notificationsOffSubtitle
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline
                                )
                            }
                            Switch(
                                checked = notificationsEnabled,
                                onCheckedChange = { handleNotificationsToggle(it) },
                                modifier = Modifier.testTag("settings_notifications_switch")
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                        // 24h Golden VIP DP Frame (Rewarded Ad)
                        SettingsItemRow(
                            icon = Icons.Default.Star,
                            title = if (hasActiveVipFrame) "Golden VIP Frame Active 👑" else "24h Golden VIP Frame 👑",
                            subtitle = if (hasActiveVipFrame) {
                                "Aapki DP par 24 ghante tak Golden VIP ring chamak rahi hai"
                            } else {
                                "1 Rewarded Ad dekhkar 24h Golden VIP DP frame paayein"
                            },
                            testTag = "unlock_vip_frame_button",
                            onClick = {
                                if (!hasActiveVipFrame) {
                                    showVipRewardAdDialog = true
                                } else {
                                    scope.launch {
                                        snackbarHostState.showSnackbar("👑 Golden VIP Frame pehle se active hai!")
                                    }
                                }
                            }
                        )
                    }
                }

                // c) Community Rules & d) Privacy Policy (Full-Screen Views)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Safety & Legal",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 18.dp, top = 16.dp, bottom = 6.dp)
                        )

                        SettingsItemRow(
                            icon = Icons.Default.Shield,
                            title = strings.communityRulesTitle,
                            subtitle = strings.communityRulesSubtitle,
                            testTag = "settings_community_rules_row",
                            onClick = onOpenCommunityRules
                        )

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                        SettingsItemRow(
                            icon = Icons.Default.PrivacyTip,
                            title = strings.privacyPolicyTitle,
                            subtitle = strings.privacyPolicySubtitle,
                            testTag = "settings_privacy_policy_row",
                            onClick = onOpenPrivacyPolicy
                        )
                    }
                }

                // e) Login / Switch Account (Full-Screen) & Set / Change Password
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Accounts & Security",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 18.dp, top = 16.dp, bottom = 6.dp)
                        )
                        if (onOpenProfile != null) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("settings_my_profile_row")
                                    .clickable { onOpenProfile() }
                                    .padding(horizontal = 18.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarBadge(
                                    avatarIndex = currentProfile?.avatarIndex ?: 0L,
                                    avatarBase64 = currentProfile?.avatarBase64,
                                    size = 44.dp,
                                    showOnlineDot = true,
                                    isOnline = true,
                                    isVip = hasActiveVipFrame
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "My Profile",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${currentProfile?.nickname ?: "Dost"} • ${currentProfile?.uniqueId ?: "..."}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Open My Profile",
                                    tint = MaterialTheme.colorScheme.outline
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("settings_accounts_center_row")
                                .clickable { showAccountSwitcherSheet = true }
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarBadge(
                                avatarIndex = currentProfile?.avatarIndex ?: 0L,
                                avatarBase64 = currentProfile?.avatarBase64,
                                size = 44.dp,
                                showOnlineDot = true,
                                isOnline = true
                            )
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Switch Account",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${currentProfile?.nickname ?: "Dost"} (${currentProfile?.uniqueId ?: "..."}) • ${savedAccounts.size.coerceAtLeast(1)} saved",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.outline,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.outline
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                        SettingsItemRow(
                            icon = Icons.Default.Password,
                            title = strings.setChangePasswordTitle,
                            subtitle = if (isPasswordLinked) {
                                "${currentProfile?.uniqueId ?: "@username"} ke saath password linked hai"
                            } else {
                                "${currentProfile?.uniqueId ?: "@username"} login ke liye password set karein"
                            },
                            testTag = "settings_set_password_row",
                            onClick = {
                                currentPasswordInput = ""
                                newPasswordInput = ""
                                confirmPasswordInput = ""
                                showCurrentPassword = false
                                showNewPassword = false
                                passwordDialogError = null
                                showPasswordDialog = true
                            }
                        )
                    }
                }

                // f) Log Out & g) Delete Account (Red Row)
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "Session",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 18.dp, top = 16.dp, bottom = 6.dp)
                        )

                        SettingsItemRow(
                            icon = Icons.AutoMirrored.Filled.ExitToApp,
                            title = strings.signOutLabel,
                            subtitle = "Is device se safely log out karein",
                            testTag = "settings_sign_out_button",
                            onClick = onSignOut
                        )

                        HorizontalDivider(modifier = Modifier.padding(horizontal = 18.dp))

                        SettingsItemRow(
                            icon = Icons.Default.DeleteForever,
                            title = strings.deleteAccountLabel,
                            subtitle = "Profile, @username aur account data hamesha ke liye hatayein",
                            testTag = "settings_delete_account_button",
                            tint = MaterialTheme.colorScheme.error,
                            titleColor = MaterialTheme.colorScheme.error,
                            onClick = { showDeleteDialog = true }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsItemRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    titleColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .testTag(testTag)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = titleColor
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline
        )
    }
}
