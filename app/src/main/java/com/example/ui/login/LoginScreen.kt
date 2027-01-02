package com.example.ui.login

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AlternateEmail
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Shield
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import com.example.ui.components.AvatarBadge
import com.example.ui.profile.DpCropEditorDialog
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusEvent
import kotlinx.coroutines.launch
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
import com.example.auth.checkUsernameAvailability
import com.example.auth.completeNewAccountRegistration
import com.example.auth.findExistingGoogleAccount
import com.example.auth.getSecondaryFirebaseAuth
import com.example.auth.getSecondaryFirestore
import com.example.auth.isValidNewAccountUsername
import com.example.auth.onGoogleSignInClicked
import com.example.auth.rememberClassicGoogleSignInLauncher
import com.example.auth.sendPasswordResetForUsernameOrEmail
import com.example.auth.signInWithUsernameAndPasswordWithProfile
import com.example.auth.signOutUser
import com.example.data.SavedAccount
import com.example.data.SavedAccountsStore
import com.example.ui.language.EmeraldAuroraStarlightBackground
import com.example.ui.theme.SoftCoral
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

private enum class LoginScreenState {
    WELCOME,
    LOGIN,
    COMPLETE_PROFILE
}

@Composable
fun LoginScreen(
    infoBanner: String? = null,
    isAddingAnotherAccount: Boolean = false,
    onBackFromAddAccount: () -> Unit = {},
    onFreshLoginOrSignup: () -> Unit = {},
    onAuthSuccess: (user: FirebaseUser, preferredProfileId: String?, preferredUsername: String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val savedAccountsStore = remember(context) { SavedAccountsStore(context) }
    val activeAuth = if (isAddingAnotherAccount) {
        remember(context) { getSecondaryFirebaseAuth(context) }
    } else {
        remember { FirebaseAuth.getInstance() }
    }
    val activeDbProvider: () -> FirebaseFirestore? = {
        if (isAddingAnotherAccount) {
            runCatching { getSecondaryFirestore(context) }.getOrNull()
        } else {
            runCatching { FirebaseFirestore.getInstance() }.getOrNull()
        }
    }

    var screenState by remember { mutableStateOf(LoginScreenState.WELCOME) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var existingAccountUsername by remember { mutableStateOf<String?>(null) }
    var successBanner by remember { mutableStateOf<String?>(infoBanner) }

    // Login Form State & Saved Usernames
    var savedUsernamesList by remember { mutableStateOf(savedAccountsStore.getSavedUsernames()) }
    var loginUsername by remember { mutableStateOf(savedAccountsStore.getLastActiveUsername()) }
    var loginPassword by remember { mutableStateOf("") }
    var showLoginPassword by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var loginError by remember { mutableStateOf<String?>(null) }

    // Complete Profile Form State (After Google Sign-In)
    var verifiedGoogleUser by remember { mutableStateOf<FirebaseUser?>(null) }
    var fullNameInput by remember { mutableStateOf("") }
    var usernameInput by remember { mutableStateOf("") }
    var registerPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showRegisterPassword by remember { mutableStateOf(false) }
    var isCheckingUsername by remember { mutableStateOf(false) }
    var usernameAvailableStatus by remember { mutableStateOf<Boolean?>(null) } // true=available, false=taken
    var profileCreationError by remember { mutableStateOf<String?>(null) }
    var isRegistering by remember { mutableStateOf(false) }
    var registerAvatarBase64 by remember { mutableStateOf<String?>(null) }
    var isAdultConfirmed by remember { mutableStateOf<Boolean?>(null) }

    // Forgot Password Dialog State
    var showForgotPasswordDialog by remember { mutableStateOf(false) }
    var forgotInput by remember { mutableStateOf("") }
    var isSendingReset by remember { mutableStateOf(false) }
    var forgotError by remember { mutableStateOf<String?>(null) }
    var forgotSuccessResult by remember { mutableStateOf<ForgotPasswordLookupResult?>(null) }

    // Refresh saved usernames and auto-fill last active username when entering Login screen
    LaunchedEffect(screenState) {
        if (screenState == LoginScreenState.LOGIN) {
            val last = savedAccountsStore.getLastActiveUsername()
            if (loginUsername.isBlank() && last.isNotBlank()) {
                loginUsername = last
            }
            savedUsernamesList = savedAccountsStore.getSavedUsernames()
        }
    }

    // Debounced Username Availability Checker
    var usernameCheckJob by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(usernameInput) {
        usernameCheckJob?.cancel()
        val raw = usernameInput.trim()
        if (raw.length < 3) {
            usernameAvailableStatus = null
            isCheckingUsername = false
            return@LaunchedEffect
        }
        if (!isValidNewAccountUsername(raw)) {
            usernameAvailableStatus = false
            isCheckingUsername = false
            return@LaunchedEffect
        }
        isCheckingUsername = true
        usernameCheckJob = scope.launch {
            delay(400L) // debounce
            val db = activeDbProvider()
            val res = checkUsernameAvailability(db, raw)
            isCheckingUsername = false
            res.onSuccess { available ->
                usernameAvailableStatus = available
            }.onFailure {
                usernameAvailableStatus = null
            }
        }
    }

    // Handle back press depending on current screen state
    BackHandler(enabled = screenState != LoginScreenState.WELCOME || isAddingAnotherAccount) {
        if (screenState == LoginScreenState.WELCOME && isAddingAnotherAccount) {
            errorMessage = null
            existingAccountUsername = null
            loginError = null
            profileCreationError = null
            savedAccountsStore.setRegistrationPending(false)
            onBackFromAddAccount()
            return@BackHandler
        }
        if (screenState == LoginScreenState.COMPLETE_PROFILE) {
            signOutUser(credentialManager, scope, context = context, targetAuth = activeAuth)
            savedAccountsStore.setRegistrationPending(false)
            verifiedGoogleUser = null
        }
        screenState = LoginScreenState.WELCOME
        errorMessage = null
        existingAccountUsername = null
        loginError = null
        profileCreationError = null
    }

    // Direct Home for logged-in users (never auto-popup Google sign-in)
    LaunchedEffect(Unit) {
        val currentUser = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
        if (!isAddingAnotherAccount && currentUser != null && !savedAccountsStore.isLoggedOutExplicitly() && !savedAccountsStore.isRegistrationPending()) {
            val storedId = savedAccountsStore.getActiveUserId().ifBlank { currentUser.uid }
            val storedUsername = savedAccountsStore.getActiveUsername().ifBlank { null }
            onAuthSuccess(currentUser, storedId, storedUsername)
        }
    }

    val classicSignInLauncher = rememberClassicGoogleSignInLauncher(
        onAuthSuccess = { user ->
            handleGoogleVerificationAfterAuth(
                user = user,
                db = activeDbProvider(),
                credentialManager = credentialManager,
                savedAccountsStore = savedAccountsStore,
                scope = scope,
                onExistingAccountFound = { foundUsername ->
                    isLoading = false
                    val normalizedHandle = foundUsername.trim().let { raw ->
                        if (raw.isBlank()) ""
                        else if (raw.startsWith("@") || raw.startsWith("#")) raw
                        else "@$raw"
                    }
                    if (normalizedHandle.isNotBlank()) {
                        savedAccountsStore.recordActiveUsername(normalizedHandle)
                        existingAccountUsername = normalizedHandle
                        loginUsername = normalizedHandle
                        savedUsernamesList = savedAccountsStore.getSavedUsernames()
                    } else {
                        existingAccountUsername = null
                    }
                    signOutUser(credentialManager, scope, context = context, targetAuth = activeAuth)
                    savedAccountsStore.setRegistrationPending(false)
                    Toast.makeText(context, "Account already exists, please Login", Toast.LENGTH_LONG).show()
                    errorMessage = "Account already exists, please Login"
                    screenState = LoginScreenState.WELCOME
                },
                onNewAccountNeedsProfile = { newUser ->
                    isLoading = false
                    existingAccountUsername = null
                    verifiedGoogleUser = newUser
                    fullNameInput = newUser.displayName.orEmpty().take(30)
                    usernameInput = ""
                    registerPassword = ""
                    confirmPassword = ""
                    usernameAvailableStatus = null
                    profileCreationError = null
                    savedAccountsStore.setRegistrationPending(true)
                    screenState = LoginScreenState.COMPLETE_PROFILE
                },
                onError = { err ->
                    isLoading = false
                    existingAccountUsername = null
                    signOutUser(credentialManager, scope, context = context, targetAuth = activeAuth)
                    savedAccountsStore.setRegistrationPending(false)
                    errorMessage = err
                    screenState = LoginScreenState.WELCOME
                }
            )
        },
        onAuthError = { msg ->
            isLoading = false
            savedAccountsStore.setRegistrationPending(false)
            errorMessage = msg
        },
        onAuthCancelled = {
            isLoading = false
            savedAccountsStore.setRegistrationPending(false)
        },
        targetAuth = activeAuth
    )

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        when (screenState) {
            LoginScreenState.WELCOME -> {
                WelcomeScreenContent(
                    successBanner = successBanner,
                    errorMessage = errorMessage,
                    existingUsernameBadge = existingAccountUsername,
                    isLoading = isLoading,
                    showBackButton = isAddingAnotherAccount,
                    onBackClick = {
                        errorMessage = null
                        existingAccountUsername = null
                        loginError = null
                        profileCreationError = null
                        savedAccountsStore.setRegistrationPending(false)
                        onBackFromAddAccount()
                    },
                    onOpenLogin = {
                        errorMessage = null
                        successBanner = null
                        val targetHandle = existingAccountUsername?.takeIf { it.isNotBlank() }
                            ?: savedAccountsStore.getLastActiveUsername()
                        if (targetHandle.isNotBlank()) {
                            loginUsername = targetHandle
                        }
                        existingAccountUsername = null
                        savedUsernamesList = savedAccountsStore.getSavedUsernames()
                        screenState = LoginScreenState.LOGIN
                    },
                    onCreateNewAccountClick = {
                        errorMessage = null
                        existingAccountUsername = null
                        successBanner = null
                        isLoading = true
                        savedAccountsStore.setRegistrationPending(true)
                        onGoogleSignInClicked(
                            context = context,
                            credentialManager = credentialManager,
                            onAuthSuccess = { user ->
                                handleGoogleVerificationAfterAuth(
                                    user = user,
                                    db = activeDbProvider(),
                                    credentialManager = credentialManager,
                                    savedAccountsStore = savedAccountsStore,
                                    scope = scope,
                                    onExistingAccountFound = { foundUsername ->
                                        isLoading = false
                                        val normalizedHandle = foundUsername.trim().let { raw ->
                                            if (raw.isBlank()) ""
                                            else if (raw.startsWith("@") || raw.startsWith("#")) raw
                                            else "@$raw"
                                        }
                                        if (normalizedHandle.isNotBlank()) {
                                            savedAccountsStore.recordActiveUsername(normalizedHandle)
                                            existingAccountUsername = normalizedHandle
                                            loginUsername = normalizedHandle
                                            savedUsernamesList = savedAccountsStore.getSavedUsernames()
                                        } else {
                                            existingAccountUsername = null
                                        }
                                        signOutUser(credentialManager, scope, context = context, targetAuth = activeAuth)
                                        savedAccountsStore.setRegistrationPending(false)
                                        Toast.makeText(context, "Account already exists, please Login", Toast.LENGTH_LONG).show()
                                        errorMessage = "Account already exists, please Login"
                                        screenState = LoginScreenState.WELCOME
                                    },
                                    onNewAccountNeedsProfile = { newUser ->
                                        isLoading = false
                                        existingAccountUsername = null
                                        verifiedGoogleUser = newUser
                                        fullNameInput = newUser.displayName.orEmpty().take(30)
                                        usernameInput = ""
                                        registerPassword = ""
                                        confirmPassword = ""
                                        usernameAvailableStatus = null
                                        profileCreationError = null
                                        savedAccountsStore.setRegistrationPending(true)
                                        screenState = LoginScreenState.COMPLETE_PROFILE
                                    },
                                    onError = { err ->
                                        isLoading = false
                                        existingAccountUsername = null
                                        signOutUser(credentialManager, scope, context = context, targetAuth = activeAuth)
                                        savedAccountsStore.setRegistrationPending(false)
                                        errorMessage = err
                                        screenState = LoginScreenState.WELCOME
                                    }
                                )
                            },
                            onAuthError = { msg ->
                                isLoading = false
                                savedAccountsStore.setRegistrationPending(false)
                                errorMessage = msg
                            },
                            scope = scope,
                            onAuthCancelled = {
                                isLoading = false
                                savedAccountsStore.setRegistrationPending(false)
                            },
                            classicSignInLauncher = classicSignInLauncher,
                            forceAccountPicker = true,
                            targetAuth = activeAuth
                        )
                    }
                )
            }

            LoginScreenState.LOGIN -> {
                LoginScreenContent(
                    usernameInput = loginUsername,
                    onUsernameChange = {
                        loginUsername = it
                        loginError = null
                    },
                    savedUsernames = savedUsernamesList,
                    passwordInput = loginPassword,
                    onPasswordChange = {
                        loginPassword = it
                        loginError = null
                    },
                    showPassword = showLoginPassword,
                    onToggleShowPassword = { showLoginPassword = !showLoginPassword },
                    isSigningIn = isSigningIn,
                    loginError = loginError,
                    successBanner = successBanner,
                    onBackToWelcome = {
                        screenState = LoginScreenState.WELCOME
                        loginError = null
                    },
                    onForgotPasswordClick = {
                        forgotInput = loginUsername
                        forgotError = null
                        forgotSuccessResult = null
                        showForgotPasswordDialog = true
                    },
                    onLoginSubmit = {
                        isSigningIn = true
                        loginError = null
                        scope.launch {
                            val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                            val res = signInWithUsernameAndPasswordWithProfile(
                                db = db,
                                rawUsername = loginUsername,
                                password = loginPassword
                            )
                            isSigningIn = false
                            res.onSuccess { loginResult ->
                                val cleanHandle = if (loginUsername.startsWith("@")) loginUsername else "@$loginUsername"
                                savedAccountsStore.recordActiveUsername(cleanHandle)
                                savedAccountsStore.clearExplicitLogoutFlag()
                                savedAccountsStore.setRegistrationPending(false)
                                savedAccountsStore.saveReauthCredential(
                                    uid = loginResult.resolvedProfileId,
                                    email = loginResult.user.email.orEmpty(),
                                    password = loginPassword
                                )
                                savedAccountsStore.saveActiveSession(
                                    userId = loginResult.resolvedProfileId,
                                    username = loginResult.resolvedUsername,
                                    email = loginResult.user.email.orEmpty()
                                )
                                onFreshLoginOrSignup()
                                onAuthSuccess(
                                    loginResult.user,
                                    loginResult.resolvedProfileId,
                                    loginResult.resolvedUsername
                                )
                            }.onFailure { err ->
                                loginError = err.localizedMessage ?: "Incorrect password."
                            }
                        }
                    }
                )
            }

            LoginScreenState.COMPLETE_PROFILE -> {
                CompleteProfileScreenContent(
                    googleEmail = verifiedGoogleUser?.email.orEmpty(),
                    fullName = fullNameInput,
                    onFullNameChange = {
                        fullNameInput = it
                        profileCreationError = null
                    },
                    username = usernameInput,
                    onUsernameChange = {
                        usernameInput = it.lowercase().replace(" ", "").removePrefix("@")
                        profileCreationError = null
                    },
                    isCheckingUsername = isCheckingUsername,
                    usernameAvailableStatus = usernameAvailableStatus,
                    password = registerPassword,
                    onPasswordChange = {
                        registerPassword = it
                        profileCreationError = null
                    },
                    confirmPassword = confirmPassword,
                    onConfirmPasswordChange = {
                        confirmPassword = it
                        profileCreationError = null
                    },
                    showPassword = showRegisterPassword,
                    onToggleShowPassword = { showRegisterPassword = !showRegisterPassword },
                    isRegistering = isRegistering,
                    avatarBase64 = registerAvatarBase64,
                    onAvatarBase64Change = { registerAvatarBase64 = it },
                    isAdultConfirmed = isAdultConfirmed,
                    onAdultConfirmedChange = { confirmed ->
                        isAdultConfirmed = confirmed
                        profileCreationError = null
                    },
                    profileCreationError = profileCreationError,
                    onBack = {
                        signOutUser(credentialManager, scope, context = context, targetAuth = activeAuth)
                        savedAccountsStore.setRegistrationPending(false)
                        verifiedGoogleUser = null
                        registerAvatarBase64 = null
                        isAdultConfirmed = null
                        screenState = LoginScreenState.WELCOME
                    },
                    onSubmit = {
                        if (isAdultConfirmed != true) {
                            profileCreationError = "Ye app sirf 18+ users ke liye hai"
                            return@CompleteProfileScreenContent
                        }
                        isRegistering = true
                        profileCreationError = null
                        scope.launch {
                            val db = activeDbProvider()
                            val res = completeNewAccountRegistration(
                                db = db,
                                fullName = fullNameInput,
                                rawUsername = usernameInput,
                                password = registerPassword,
                                confirmPassword = confirmPassword,
                                avatarBase64 = registerAvatarBase64,
                                isAdultConfirmed = true,
                                targetAuth = activeAuth
                            )
                            if (res.isSuccess) {
                                val loginResult = res.getOrThrow()
                                val finalUser = if (isAddingAnotherAccount) {
                                    val email = loginResult.user.email.orEmpty().trim().lowercase()
                                    val handoff = runCatching {
                                        FirebaseAuth.getInstance()
                                            .signInWithEmailAndPassword(email, registerPassword)
                                            .await()
                                    }
                                    runCatching { activeAuth.signOut() }
                                    val primaryUser = handoff.getOrNull()?.user
                                    if (primaryUser == null) {
                                        isRegistering = false
                                        profileCreationError = handoff.exceptionOrNull()?.localizedMessage
                                            ?: "Account created, please login with @$usernameInput."
                                        return@launch
                                    }
                                    primaryUser
                                } else {
                                    loginResult.user
                                }
                                isRegistering = false
                                val cleanHandle = if (usernameInput.startsWith("@")) usernameInput else "@$usernameInput"
                                savedAccountsStore.recordActiveUsername(cleanHandle)
                                savedAccountsStore.clearExplicitLogoutFlag()
                                savedAccountsStore.setRegistrationPending(false)
                                savedAccountsStore.saveReauthCredential(
                                    uid = finalUser.uid,
                                    email = finalUser.email.orEmpty(),
                                    password = registerPassword
                                )
                                savedAccountsStore.saveActiveSession(
                                    userId = finalUser.uid,
                                    username = loginResult.resolvedUsername,
                                    email = finalUser.email.orEmpty()
                                )
                                onFreshLoginOrSignup()
                                onAuthSuccess(
                                    finalUser,
                                    finalUser.uid,
                                    loginResult.resolvedUsername
                                )
                            } else {
                                isRegistering = false
                                profileCreationError = res.exceptionOrNull()?.localizedMessage ?: "Account creation failed."
                            }
                        }
                    }
                )
            }
        }
    }

    if (showForgotPasswordDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isSendingReset) {
                    showForgotPasswordDialog = false
                    forgotSuccessResult = null
                }
            },
            modifier = Modifier.testTag("forgot_password_dialog"),
            icon = {
                Icon(
                    imageVector = if (forgotSuccessResult != null) Icons.Default.CheckCircle else Icons.Default.Email,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = {
                Text(
                    text = if (forgotSuccessResult != null) "Reset Link Sent! ✉️" else "Forgot Password?",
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
                    val successInfo = forgotSuccessResult
                    if (successInfo != null) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = successInfo.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                if (successInfo.savedUsername.isNotBlank()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "Username: ${successInfo.savedUsername}",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Text(
                            text = "Apna @Username ya registered Gmail daalein — aapka registered Gmail verify karke password reset link bhej diya jayega.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = forgotInput,
                            onValueChange = {
                                forgotInput = it
                                forgotError = null
                            },
                            label = { Text("@Username ya Gmail") },
                            placeholder = { Text("username ya name@gmail.com") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("forgot_password_input")
                        )

                        if (!forgotError.isNullOrBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = forgotError.orEmpty(),
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (forgotSuccessResult != null) {
                    Button(
                        onClick = {
                            showForgotPasswordDialog = false
                            forgotSuccessResult = null
                        },
                        modifier = Modifier.testTag("forgot_password_done_button")
                    ) {
                        Text("Back to Login", fontWeight = FontWeight.Bold)
                    }
                } else {
                    Button(
                        enabled = !isSendingReset && forgotInput.isNotBlank(),
                        onClick = {
                            isSendingReset = true
                            forgotError = null
                            scope.launch {
                                val db = runCatching { FirebaseFirestore.getInstance() }.getOrNull()
                                val res = sendPasswordResetForUsernameOrEmail(db, forgotInput)
                                isSendingReset = false
                                res.onSuccess { info ->
                                    forgotSuccessResult = info
                                    successBanner = info.message
                                    val foundHandle = info.savedUsername.orEmpty()
                                    if (foundHandle.isNotBlank()) {
                                        loginUsername = foundHandle
                                        savedAccountsStore.recordActiveUsername(foundHandle)
                                        savedUsernamesList = savedAccountsStore.getSavedUsernames()
                                    }
                                    Toast.makeText(context, info.message, Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    forgotError = err.localizedMessage ?: "Could not send password reset link."
                                }
                            }
                        },
                        modifier = Modifier.testTag("forgot_password_submit_button")
                    ) {
                        if (isSendingReset) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Send Reset Link", fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                if (forgotSuccessResult == null) {
                    TextButton(
                        enabled = !isSendingReset,
                        onClick = {
                            showForgotPasswordDialog = false
                            forgotSuccessResult = null
                        }
                    ) {
                        Text(com.example.data.LocalAppStrings.current.cancelLabel)
                    }
                }
            }
        )
    }
}

private fun handleGoogleVerificationAfterAuth(
    user: FirebaseUser,
    db: FirebaseFirestore? = runCatching { FirebaseFirestore.getInstance() }.getOrNull(),
    credentialManager: CredentialManager,
    savedAccountsStore: SavedAccountsStore,
    scope: kotlinx.coroutines.CoroutineScope,
    onExistingAccountFound: (existingUsername: String) -> Unit,
    onNewAccountNeedsProfile: (FirebaseUser) -> Unit,
    onError: (String) -> Unit
) {
    scope.launch {
        val uid = user.uid
        val email = user.email.orEmpty().trim()
        if (email.isBlank()) {
            onError("Verified Gmail address is missing on this Google account.")
            return@launch
        }
        val checkRes = findExistingGoogleAccount(db, uid, email)
        checkRes.onSuccess { match ->
            if (match.exists) {
                onExistingAccountFound(match.existingUsername)
            } else {
                onNewAccountNeedsProfile(user)
            }
        }.onFailure { err ->
            // If offline or check fails, protect security by denying unverified creation
            onError(err.localizedMessage ?: "Failed to verify account. Please try again.")
        }
    }
}

@Composable
private fun WelcomeScreenContent(
    successBanner: String?,
    errorMessage: String?,
    existingUsernameBadge: String? = null,
    isLoading: Boolean,
    showBackButton: Boolean = false,
    onBackClick: () -> Unit = {},
    onOpenLogin: () -> Unit,
    onCreateNewAccountClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("welcome_landing_screen")
    ) {
        EmeraldAuroraStarlightBackground()

        if (showBackButton) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(8.dp)
                    .testTag("add_account_back_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back to Profile",
                        tint = Color.White
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.weight(1.1f))

                // Only these two clean text lines centered above the buttons
                Text(
                    text = "Mera Sukoon - Chat & Dost",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 30.sp,
                        lineHeight = 36.sp,
                        letterSpacing = (-0.4).sp
                    ),
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "✨ Dil Se Dil Tak",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        letterSpacing = 0.6.sp
                    ),
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFFA7F3D0),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.weight(1.0f))

                if (!successBanner.isNullOrBlank()) {
                    Surface(
                        color = Color(0xFF0E7C61).copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, Color(0xFF6EE7B7).copy(alpha = 0.45f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Text(
                            text = successBanner,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                    ) {
                        Text(
                            text = if (!existingUsernameBadge.isNullOrBlank()) {
                                "$errorMessage ($existingUsernameBadge)"
                            } else {
                                errorMessage
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        )
                    }
                }

                if (isLoading) {
                    CircularProgressIndicator(
                        color = Color(0xFF34D399),
                        modifier = Modifier.size(44.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Verifying with Google...",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFA7F3D0)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                } else {
                    // Clean bottom Login and Create New Account buttons
                    Button(
                        onClick = onOpenLogin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("welcome_login_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF10B981),
                            contentColor = Color(0xFF022019)
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Login",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    OutlinedButton(
                        onClick = onCreateNewAccountClick,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("welcome_create_account_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.White.copy(alpha = 0.08f),
                            contentColor = Color.White
                        ),
                        border = BorderStroke(1.3.dp, Color(0xFF6EE7B7).copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = "G",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = SoftCoral
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Create New Account",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun LoginScreenContent(
    usernameInput: String,
    onUsernameChange: (String) -> Unit,
    savedUsernames: List<String> = emptyList(),
    passwordInput: String,
    onPasswordChange: (String) -> Unit,
    showPassword: Boolean,
    onToggleShowPassword: () -> Unit,
    isSigningIn: Boolean,
    loginError: String?,
    successBanner: String?,
    onBackToWelcome: () -> Unit,
    onForgotPasswordClick: () -> Unit,
    onLoginSubmit: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(30.dp))
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = CircleShape,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Key,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Welcome Back",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Apna @Username aur password daalkar login karein",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        if (!successBanner.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(18.dp))
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = successBanner,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        OutlinedTextField(
            value = usernameInput,
            onValueChange = onUsernameChange,
            label = { Text("@Username") },
            placeholder = { Text("username") },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Default.AlternateEmail, contentDescription = null)
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("login_username_input")
        )

        if (savedUsernames.size > 1) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                savedUsernames.forEach { handle ->
                    val isSelected = usernameInput.equals(handle, ignoreCase = true)
                    SuggestionChip(
                        onClick = { onUsernameChange(handle) },
                        label = {
                            Text(
                                text = handle,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.AlternateEmail,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            iconContentColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.testTag("saved_username_chip_${handle.removePrefix("@")}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = passwordInput,
            onValueChange = onPasswordChange,
            label = { Text("Password") },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Default.Lock, contentDescription = null)
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = onToggleShowPassword) {
                    Icon(
                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = null
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("login_password_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = onForgotPasswordClick,
                modifier = Modifier.testTag("login_forgot_password_button")
            ) {
                Text(
                    text = "Forgot Password?",
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (!loginError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = loginError,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(32.dp))

        Button(
            enabled = !isSigningIn && usernameInput.isNotBlank() && passwordInput.isNotBlank(),
            onClick = onLoginSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("login_submit_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (isSigningIn) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text("Login", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        }

        Spacer(modifier = Modifier.height(12.dp))

        TextButton(
            enabled = !isSigningIn,
            onClick = onBackToWelcome,
            modifier = Modifier.testTag("login_back_to_welcome_button")
        ) {
            Text("Back to Welcome")
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CompleteProfileScreenContent(
    googleEmail: String,
    fullName: String,
    onFullNameChange: (String) -> Unit,
    username: String,
    onUsernameChange: (String) -> Unit,
    isCheckingUsername: Boolean,
    usernameAvailableStatus: Boolean?,
    password: String,
    onPasswordChange: (String) -> Unit,
    confirmPassword: String,
    onConfirmPasswordChange: (String) -> Unit,
    showPassword: Boolean,
    onToggleShowPassword: () -> Unit,
    isRegistering: Boolean,
    avatarBase64: String?,
    onAvatarBase64Change: (String?) -> Unit,
    isAdultConfirmed: Boolean?,
    onAdultConfirmedChange: (Boolean) -> Unit,
    profileCreationError: String?,
    onBack: () -> Unit,
    onSubmit: () -> Unit
) {
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var dpPickerError by remember { mutableStateOf<String?>(null) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            dpPickerError = null
            pendingCropUri = uri
        }
    }

    pendingCropUri?.let { cropUri ->
        DpCropEditorDialog(
            sourceUri = cropUri,
            onCancel = { pendingCropUri = null },
            onSaveDp = { base64 ->
                onAvatarBase64Change(base64)
                dpPickerError = null
                pendingCropUri = null
            },
            onError = { errMsg ->
                dpPickerError = errMsg
                pendingCropUri = null
            }
        )
    }

    val scope = rememberCoroutineScope()
    val bringIntoViewRequester = remember { BringIntoViewRequester() }

    val isValidForm = fullName.trim().length >= 2 &&
        isValidNewAccountUsername(username) &&
        usernameAvailableStatus == true &&
        password.length >= 6 &&
        password == confirmPassword &&
        isAdultConfirmed == true

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Complete Your Profile ✨",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Verified Gmail: $googleEmail\nApni Profile DP, Full Name, unique @Username aur password set karein.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .testTag("register_dp_picker_avatar")
                .let { mod ->
                    mod
                }
        ) {
            AvatarBadge(
                avatarIndex = 0L,
                avatarBase64 = avatarBase64,
                size = 88.dp,
                showOnlineDot = false
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("register_pick_dp_button")
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = "Choose profile photo",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (avatarBase64.isNullOrBlank()) "Choose Profile DP" else "Change DP",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            if (!avatarBase64.isNullOrBlank()) {
                TextButton(
                    onClick = { onAvatarBase64Change(null) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("register_remove_dp_button")
                ) {
                    Text("Remove", fontSize = 12.sp)
                }
            }
        }
        if (!dpPickerError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = dpPickerError!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                textAlign = TextAlign.Center
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        OutlinedTextField(
            value = fullName,
            onValueChange = onFullNameChange,
            label = { Text("Full Name (Display Name)") },
            placeholder = { Text("Alice Verma") },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Default.Person, contentDescription = null)
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("register_fullname_input")
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = username,
            onValueChange = onUsernameChange,
            label = { Text("Unique @Username") },
            placeholder = { Text("username") },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Default.AlternateEmail, contentDescription = null)
            },
            trailingIcon = {
                if (isCheckingUsername) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else if (usernameAvailableStatus == true) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Available",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("register_username_input")
        )

        if (username.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            val helperText = when {
                !isValidNewAccountUsername(username) -> "Username must be 3–24 lowercase letters, numbers, or underscores without spaces."
                isCheckingUsername -> "Checking availability..."
                usernameAvailableStatus == true -> "Username @$username is available! 🎉"
                usernameAvailableStatus == false -> "Username @$username is already taken or invalid."
                else -> ""
            }
            val helperColor = if (usernameAvailableStatus == true) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            }
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall,
                color = helperColor,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = password,
            onValueChange = onPasswordChange,
            label = { Text("Password (min 6 characters)") },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Default.Lock, contentDescription = null)
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = onToggleShowPassword) {
                    Icon(
                        imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = null
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoViewRequester)
                .onFocusEvent { if (it.isFocused) scope.launch { bringIntoViewRequester.bringIntoView() } }
                .testTag("register_password_input")
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = confirmPassword,
            onValueChange = onConfirmPasswordChange,
            label = { Text("Confirm Password") },
            singleLine = true,
            leadingIcon = {
                Icon(Icons.Default.Lock, contentDescription = null)
            },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("register_confirm_password_input")
        )

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Kya aap 18+ hain?",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = isAdultConfirmed == true,
                    onClick = { onAdultConfirmedChange(true) },
                    label = { Text("Yes", fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("register_adult_yes_chip")
                )
                FilterChip(
                    selected = isAdultConfirmed == false,
                    onClick = { onAdultConfirmedChange(false) },
                    label = { Text("No", fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("register_adult_no_chip")
                )
            }
        }

        if (isAdultConfirmed == false) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Ye app sirf 18+ users ke liye hai",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .testTag("register_adult_blocked_message")
            )
        }

        if (!profileCreationError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = profileCreationError,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(12.dp),
                    textAlign = TextAlign.Center
                )
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        Button(
            enabled = !isRegistering && isValidForm,
            onClick = onSubmit,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("register_submit_button"),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (isRegistering) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(10.dp))
            }
            Text("Create Account & Start Chatting", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        TextButton(
            enabled = !isRegistering,
            onClick = onBack,
            modifier = Modifier.testTag("register_back_button")
        ) {
            Text("Cancel / Back to Welcome")
        }

        Spacer(modifier = Modifier.height(36.dp))
    }
}

@Composable
private fun Color.opacityCompat(alpha: Float): Color = this.copy(alpha = alpha)
