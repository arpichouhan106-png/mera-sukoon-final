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
                    profileCreationError = profileCreationError,
                    onBack = {
                        signOutUser(credentialManager, scope, context = context, targetAuth = activeAuth)
                        savedAccountsStore.setRegistrationPending(false)
                        verifiedGoogleUser = null
                        screenState = LoginScreenState.WELCOME
                    },
                    onSubmit = {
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
                            placeholder = { Text("@arpi_01 ya name@gmail.com") },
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
                        Text("Cancel")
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
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(280.dp)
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
                                Color.Black.copy(alpha = 0.75f)
                            )
                        )
                    )
            )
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
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.45f)),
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
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 24.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primary.opacityCompat(0.9f),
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

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .weight(1f, fill = true)
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!successBanner.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Text(
                        text = successBanner,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp),
                        textAlign = TextAlign.Center
                    )
                }
            }

            Surface(
                color = MaterialTheme.colorScheme.primaryContainer.opacityCompat(0.45f),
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
                            contentDescription = null,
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
                            text = "Aapki real email kisi ko nahi dikhegi. Safe @Username aur password se chat karein.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(14.dp),
                        textAlign = TextAlign.Center
                    )
                }
                if (!existingUsernameBadge.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("welcome_existing_username_box")
                    ) {
                        Text(
                            text = existingUsernameBadge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                            textAlign = TextAlign.Center
                        )
                    }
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
                    text = "Verifying with Google...",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.outline
                )
                Spacer(modifier = Modifier.height(16.dp))
            } else {
                // Strict 2-button system: Login and Create New Account
                Button(
                    onClick = onOpenLogin,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("welcome_login_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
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
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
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
                        fontWeight = FontWeight.Bold
                    )
                }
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
            placeholder = { Text("@arpi_01") },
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
    profileCreationError: String?,
    onBack: () -> Unit,
    onSubmit: () -> Unit
) {
    val isValidForm = fullName.trim().length >= 2 &&
        isValidNewAccountUsername(username) &&
        usernameAvailableStatus == true &&
        password.length >= 6 &&
        password == confirmPassword

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp)
            .statusBarsPadding()
            .navigationBarsPadding(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Complete Your Profile ✨",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Verified Gmail: $googleEmail\nApna Full Name, unique @Username aur password set karein.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(24.dp))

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
            placeholder = { Text("arpi_01") },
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

        Spacer(modifier = Modifier.height(12.dp))

        TextButton(
            enabled = !isRegistering,
            onClick = onBack,
            modifier = Modifier.testTag("register_back_button")
        ) {
            Text("Cancel / Back to Welcome")
        }
    }
}

@Composable
private fun Color.opacityCompat(alpha: Float): Color = this.copy(alpha = alpha)
