package com.example.ui.login

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.auth.ForgotPasswordLookupResult
import com.example.auth.findLocalSavedAccount
import com.example.auth.lookupAccountForForgotPassword
import com.example.auth.onGoogleSignInClicked
import com.example.auth.rememberClassicGoogleSignInLauncher
import com.example.auth.sendForgotPasswordResetEmailWithDetails
import com.example.auth.signInWithUsernameAndPasswordWithProfile
import com.example.auth.signOutUser
import com.example.data.MeraSukoonRepository
import com.example.data.SavedAccount
import com.example.data.SavedAccountsStore
import com.example.ui.settings.AccountSwitcherBottomSheet
import com.example.ui.theme.SoftCoral
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    infoBanner: String? = null,
    onAuthSuccess: (user: FirebaseUser, preferredProfileId: String?, preferredUsername: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val savedAccountsStore = remember(context) { SavedAccountsStore(context) }
    val savedAccounts by savedAccountsStore.savedAccounts.collectAsState()

    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var localSuccessBanner by remember { mutableStateOf<String?>(null) }
    var pendingGoogleChooser by remember { mutableStateOf<Pair<FirebaseUser, List<SavedAccount>>?>(null) }

    var showPasswordLoginDialog by remember { mutableStateOf(false) }
    var usernameInput by remember { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var isSigningInWithPassword by remember { mutableStateOf(false) }
    var passwordLoginError by remember { mutableStateOf<String?>(null) }

    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var forgotInput by remember { mutableStateOf("") }
    var isLookingUpAccount by remember { mutableStateOf(false) }
    var isSendingResetEmail by remember { mutableStateOf(false) }
    var forgotPasswordError by remember { mutableStateOf<String?>(null) }
    var resolvedForgotAccount by remember { mutableStateOf<ForgotPasswordLookupResult?>(null) }

    fun handleGoogleAuthenticated(user: FirebaseUser) {
        isLoading = true
        errorMessage = null
        scope.launch {
            val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
            val email = user.email.orEmpty().trim()
            val remoteProfiles = MeraSukoonRepository.fetchLinkedProfilesForGoogleAccount(
                db = db,
                email = email,
                ownerUid = user.uid
            ).getOrNull().orEmpty()
            if (remoteProfiles.isNotEmpty()) {
                savedAccountsStore.mergeRemoteAccounts(
                    remoteProfiles = remoteProfiles,
                    fallbackEmail = email,
                    fallbackOwnerUid = user.uid
                )
            }
            val linkedCandidates = savedAccountsStore.getAccounts().filter { acc ->
                !acc.isGuest && !acc.uid.startsWith("guest_") && (
                    acc.ownerUid == user.uid ||
                        acc.uid == user.uid ||
                        (email.isNotBlank() && acc.email.equals(email, ignoreCase = true))
                    )
            }.distinctBy { it.uid }

            isLoading = false
            if (linkedCandidates.size >= 2) {
                pendingGoogleChooser = user to linkedCandidates
            } else {
                val sole = linkedCandidates.firstOrNull()
                val targetId = sole?.uid?.ifBlank { user.uid } ?: user.uid
                val targetHandle = sole?.uniqueId?.ifBlank { null }
                savedAccountsStore.clearExplicitLogoutFlag()
                savedAccountsStore.saveActiveSession(targetId, targetHandle.orEmpty(), email)
                onAuthSuccess(user, targetId, targetHandle)
            }
        }
    }

    val classicSignInLauncher = rememberClassicGoogleSignInLauncher(
        onAuthSuccess = { user ->
            handleGoogleAuthenticated(user)
        },
        onAuthError = { msg ->
            isLoading = false
            errorMessage = msg
        },
        onAuthCancelled = {
            isLoading = false
        }
    )

    // Open Home directly if already signed in and not explicitly logged out; never auto-open Google popup
    LaunchedEffect(Unit) {
        val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        if (currentUser != null && !savedAccountsStore.isLoggedOutExplicitly()) {
            val storedId = savedAccountsStore.getActiveUserId().ifBlank { currentUser.uid }
            val storedUsername = savedAccountsStore.getActiveUsername().ifBlank { null }
            onAuthSuccess(currentUser, storedId, storedUsername)
        }
    }

    pendingGoogleChooser?.let { (googleUser, candidates) ->
        val email = googleUser.email.orEmpty()
        AccountSwitcherBottomSheet(
            currentUid = "",
            currentAuthUid = googleUser.uid,
            currentEmail = email,
            currentProfile = null,
            savedAccounts = candidates,
            onSelectSameAccountProfile = { chosen ->
                pendingGoogleChooser = null
                savedAccountsStore.clearExplicitLogoutFlag()
                savedAccountsStore.saveActiveSession(chosen.uid, chosen.uniqueId, email)
                onAuthSuccess(googleUser, chosen.uid, chosen.uniqueId)
            },
            onSwitchGoogleAccount = {
                pendingGoogleChooser = null
                isLoading = true
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = { user -> handleGoogleAuthenticated(user) },
                    onAuthError = { msg ->
                        isLoading = false
                        errorMessage = msg
                    },
                    scope = scope,
                    onAuthCancelled = { isLoading = false },
                    classicSignInLauncher = classicSignInLauncher,
                    forceAccountPicker = true
                )
            },
            onCreateLinkedProfile = { nickname, requestedUsername, avatarIndex, onResult ->
                scope.launch {
                    val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                    val repo = MeraSukoonRepository(db = db, isGuestMode = false)
                    val res = repo.createLinkedProfileForCurrentAccount(
                        nickname = nickname,
                        requestedUsername = requestedUsername,
                        avatarIndex = avatarIndex
                    )
                    onResult(res)
                }
            },
            onDismiss = {
                pendingGoogleChooser = null
                signOutUser(credentialManager, scope, context = context)
            },
            allowCreateNewId = true,
            allowAddGoogleAccount = false,
            headerTitle = "Apni ID Chunein",
            headerSubtitle = if (email.isNotBlank()) {
                "$email par multiple @username IDs mile hain. Jis ID se login karna hai uspe tap karein."
            } else {
                "Apni ID par tap karke chat shuru karein."
            }
        )
    }

    if (showPasswordLoginDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isSigningInWithPassword) showPasswordLoginDialog = false
            },
            modifier = Modifier.testTag("username_password_login_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text("Login Your Account", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Apna @Username aur password daalkar apne existing account me seedha login karein.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = usernameInput,
                        onValueChange = {
                            usernameInput = it
                            passwordLoginError = null
                        },
                        label = { Text("@Username") },
                        placeholder = { Text("@arpi_01") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Default.AlternateEmail, contentDescription = null)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_username_input")
                    )

                    OutlinedTextField(
                        value = passwordInput,
                        onValueChange = {
                            passwordInput = it
                            passwordLoginError = null
                        },
                        label = { Text("Password") },
                        singleLine = true,
                        leadingIcon = {
                            Icon(Icons.Default.Lock, contentDescription = null)
                        },
                        visualTransformation = if (showPassword) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassword) "Hide password" else "Show password"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("login_password_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            enabled = !isSigningInWithPassword,
                            onClick = {
                                val initialLookup = usernameInput.trim()
                                forgotInput = initialLookup
                                forgotPasswordError = null
                                val localMatch = findLocalSavedAccount(savedAccounts, initialLookup)
                                resolvedForgotAccount = if (localMatch != null && localMatch.email.isNotBlank()) {
                                    ForgotPasswordLookupResult(
                                        email = localMatch.email,
                                        displayEmail = localMatch.email,
                                        savedUsername = localMatch.uniqueId.takeIf { it.isNotBlank() }
                                    )
                                } else {
                                    null
                                }
                                showPasswordLoginDialog = false
                                showForgotPasswordDialog = true
                            },
                            modifier = Modifier.testTag("forgot_password_button")
                        ) {
                            Text(
                                text = "Forgot Password?",
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (!passwordLoginError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = passwordLoginError.orEmpty(),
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
                    enabled = !isSigningInWithPassword,
                    onClick = {
                        isSigningInWithPassword = true
                        passwordLoginError = null
                        localSuccessBanner = null
                        errorMessage = null
                        scope.launch {
                            val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                            val res = signInWithUsernameAndPasswordWithProfile(
                                db = db,
                                rawUsername = usernameInput,
                                password = passwordInput
                            )
                            isSigningInWithPassword = false
                            res.onSuccess { loginResult ->
                                showPasswordLoginDialog = false
                                savedAccountsStore.clearExplicitLogoutFlag()
                                savedAccountsStore.saveActiveSession(
                                    userId = loginResult.resolvedProfileId,
                                    username = loginResult.resolvedUsername,
                                    email = loginResult.user.email.orEmpty()
                                )
                                onAuthSuccess(
                                    loginResult.user,
                                    loginResult.resolvedProfileId,
                                    loginResult.resolvedUsername
                                )
                            }.onFailure { err ->
                                passwordLoginError = err.localizedMessage ?: "Login nahi ho saka."
                            }
                        }
                    },
                    modifier = Modifier.testTag("username_password_submit_button")
                ) {
                    if (isSigningInWithPassword) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Login", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSigningInWithPassword,
                    onClick = { showPasswordLoginDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showForgotPasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isSendingResetEmail && !isLookingUpAccount) showForgotPasswordDialog = false
            },
            modifier = Modifier.testTag("forgot_password_dialog"),
            icon = {
                Icon(
                    imageVector = Icons.Default.Email,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text("Forgot Password?", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Apna Gmail ya @Username daalein — aapka saved @Username dikhega aur Gmail par password reset link bhej diya jayega.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = forgotInput,
                        onValueChange = { updated ->
                            forgotInput = updated
                            forgotPasswordError = null
                            val localMatch = findLocalSavedAccount(savedAccounts, updated)
                            resolvedForgotAccount = if (localMatch != null && localMatch.email.isNotBlank()) {
                                ForgotPasswordLookupResult(
                                    email = localMatch.email,
                                    displayEmail = localMatch.email,
                                    savedUsername = localMatch.uniqueId.takeIf { it.isNotBlank() }
                                )
                            } else {
                                null
                            }
                        },
                        label = { Text("Gmail ya @Username") },
                        placeholder = { Text("name@gmail.com ya @arpi_01") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_password_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            enabled = !isLookingUpAccount && !isSendingResetEmail && forgotInput.isNotBlank(),
                            onClick = {
                                isLookingUpAccount = true
                                forgotPasswordError = null
                                scope.launch {
                                    val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                                    val lookupRes = lookupAccountForForgotPassword(
                                        db = db,
                                        savedAccounts = savedAccounts,
                                        rawInput = forgotInput
                                    )
                                    isLookingUpAccount = false
                                    lookupRes.onSuccess { info ->
                                        resolvedForgotAccount = info
                                    }.onFailure { err ->
                                        resolvedForgotAccount = null
                                        forgotPasswordError = err.localizedMessage ?: "Account lookup failed."
                                    }
                                }
                            },
                            modifier = Modifier.testTag("forgot_password_lookup_button")
                        ) {
                            if (isLookingUpAccount) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Text("Show Saved @Username")
                        }
                    }

                    val foundInfo = resolvedForgotAccount
                    if (foundInfo != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("forgot_password_resolved_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Saved @Username: ${foundInfo.savedUsername ?: "Device par saved nahi mila (Gmail reset link bheja jayega)"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Text(
                                    text = "Linked Gmail: ${foundInfo.displayEmail}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }

                    if (!forgotPasswordError.isNullOrBlank()) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = forgotPasswordError.orEmpty(),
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
                    enabled = !isSendingResetEmail && !isLookingUpAccount,
                    onClick = {
                        isSendingResetEmail = true
                        forgotPasswordError = null
                        errorMessage = null
                        scope.launch {
                            val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                            val res = sendForgotPasswordResetEmailWithDetails(
                                db = db,
                                savedAccounts = savedAccounts,
                                rawUsernameOrEmail = forgotInput
                            )
                            isSendingResetEmail = false
                            res.onSuccess { info ->
                                resolvedForgotAccount = info
                                showForgotPasswordDialog = false
                                val handleNote = if (!info.savedUsername.isNullOrBlank()) {
                                    "Saved @Username: ${info.savedUsername} — "
                                } else {
                                    ""
                                }
                                localSuccessBanner =
                                    "${handleNote}Password reset link ${info.displayEmail} par bhej diya gaya hai! Apna Gmail Inbox / Spam folder check karein."
                            }.onFailure { err ->
                                forgotPasswordError = err.localizedMessage ?: "Reset email nahi bheji ja saki."
                            }
                        }
                    },
                    modifier = Modifier.testTag("forgot_password_submit_button")
                ) {
                    if (isSendingResetEmail) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text("Send Reset Link", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSendingResetEmail && !isLookingUpAccount,
                    onClick = { showForgotPasswordDialog = false }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Full-bleed edge-to-edge top hero artwork (extends cleanly behind status bar)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(265.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.sukoon_hero_art_1796368458999),
                    contentDescription = "Mera Sukoon evening chai atmosphere",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.25f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 22.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            text = "Sukoon Bhara Adda ✨",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Mera Sukoon - Chat & Dost",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Chai, GupShup aur Dil Ki Baat",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.92f)
                    )
                }
            }

            // Full-screen edge-to-edge body content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .weight(1f, fill = true)
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val effectiveBanner = localSuccessBanner ?: infoBanner
                if (!effectiveBanner.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp)
                    ) {
                        Text(
                            text = effectiveBanner,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = "Privacy protected",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "100% Privacy-First Chat",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Aapki real email aur Google naam kisi ko nahi dikhega. Login par apna Custom @Username chunein.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FeaturePill(
                        icon = Icons.Default.Lock,
                        label = "Hidden Email",
                        modifier = Modifier.weight(1f)
                    )
                    FeaturePill(
                        icon = Icons.Default.AlternateEmail,
                        label = "Custom @Username",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(16.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = errorMessage.orEmpty(),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(14.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f, fill = true))
                Spacer(modifier = Modifier.height(24.dp))

                if (isLoading) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Signing in safely...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    Button(
                        onClick = {
                            errorMessage = null
                            isLoading = true
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = credentialManager,
                                onAuthSuccess = { user ->
                                    handleGoogleAuthenticated(user)
                                },
                                onAuthError = { msg ->
                                    isLoading = false
                                    errorMessage = msg
                                },
                                scope = scope,
                                onAuthCancelled = {
                                    isLoading = false
                                },
                                classicSignInLauncher = classicSignInLauncher
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("google_signin_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                    ) {
                        Text(
                            text = "G",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SoftCoral
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Continue with Google",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedButton(
                        onClick = {
                            passwordLoginError = null
                            passwordInput = ""
                            showPassword = false
                            showPasswordLoginDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("username_password_login_open_button"),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Login Your Account",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FeaturePill(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
