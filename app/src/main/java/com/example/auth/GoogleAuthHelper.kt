package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "Auth"
private const val SECONDARY_APP_NAME = "mera_sukoon_add_account"

fun getOrCreateSecondaryApp(context: Context): FirebaseApp {
    val appContext = context.applicationContext
    return FirebaseApp.getApps(appContext).firstOrNull { it.name == SECONDARY_APP_NAME }
        ?: FirebaseApp.initializeApp(appContext, FirebaseApp.getInstance().options, SECONDARY_APP_NAME)
}

fun getSecondaryFirebaseAuth(context: Context): FirebaseAuth =
    FirebaseAuth.getInstance(getOrCreateSecondaryApp(context))

fun getSecondaryFirestore(context: Context): FirebaseFirestore =
    FirebaseFirestore.getInstance(getOrCreateSecondaryApp(context))

private fun getWebClientId(context: Context): String {
    return try {
        val id = context.getString(R.string.default_web_client_id)
        if (id.isNotBlank()) id else "https://googleusercontent.com"
    } catch (_: Exception) {
        "https://googleusercontent.com"
    }
}

private fun buildClassicGoogleSignInClient(context: Context): GoogleSignInClient {
    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestIdToken(getWebClientId(context))
        .requestEmail()
        .build()
    return GoogleSignIn.getClient(context, gso)
}

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun rememberClassicGoogleSignInLauncher(
    onAuthSuccess: (FirebaseUser) -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {},
    targetAuth: FirebaseAuth = Firebase.auth
): ActivityResultLauncher<Intent> {
    val scope = rememberCoroutineScope()
    val currentOnAuthSuccess by rememberUpdatedState(onAuthSuccess)
    val currentOnAuthError by rememberUpdatedState(onAuthError)
    val currentOnAuthCancelled by rememberUpdatedState(onAuthCancelled)
    val currentTargetAuth by rememberUpdatedState(targetAuth)

    return rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        handleClassicGoogleSignInResult(
            resultCode = result.resultCode,
            data = result.data,
            scope = scope,
            onAuthSuccess = currentOnAuthSuccess,
            onAuthError = currentOnAuthError,
            onAuthCancelled = currentOnAuthCancelled,
            targetAuth = currentTargetAuth
        )
    }
}

fun handleClassicGoogleSignInResult(
    resultCode: Int,
    data: Intent?,
    scope: CoroutineScope,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onAuthError: (String) -> Unit,
    onAuthCancelled: () -> Unit = {},
    targetAuth: FirebaseAuth = Firebase.auth
) {
    if (resultCode == Activity.RESULT_CANCELED && data == null) {
        onAuthCancelled()
        return
    }
    scope.launch {
        try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken.isNullOrBlank()) {
                onAuthError("Google Sign-In failed: missing ID token.")
                return@launch
            }
            val result = targetAuth.signInWithCredential(
                GoogleAuthProvider.getCredential(idToken, null)
            ).await()
            val user = result.user
            if (user != null) {
                onAuthSuccess(user)
            } else {
                onAuthError("Google Sign-In completed without a Firebase user.")
            }
        } catch (e: ApiException) {
            if (e.statusCode == GoogleSignInStatusCodes.SIGN_IN_CANCELLED ||
                e.statusCode == CommonStatusCodes.CANCELED
            ) {
                Log.w(TAG, "Classic Google Sign-In cancelled (${e.statusCode})")
                onAuthCancelled()
            } else {
                Log.e(TAG, "Classic Google Sign-In failed with status=${e.statusCode}", e)
                onAuthError(e.localizedMessage ?: "Google Sign-In failed (${e.statusCode})")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Classic Google Sign-In failed", e)
            onAuthError(e.localizedMessage ?: "Sign in failed")
        }
    }
}

private suspend fun launchClassicGoogleSignIn(
    activity: Activity,
    launcher: ActivityResultLauncher<Intent>,
    onAuthError: (String) -> Unit
) {
    try {
        val client = buildClassicGoogleSignInClient(activity)
        runCatching { client.signOut().await() }
        launcher.launch(client.signInIntent)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(TAG, "Failed to launch classic GoogleSignInClient", e)
        onAuthError(e.localizedMessage ?: "Sign in failed")
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    val existing = runCatching { Firebase.auth.currentUser }.getOrNull()
    if (existing != null) {
        onAuthSuccess(existing)
        return
    }
    val clientId = getWebClientId(context)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()
    scope.launch {
        try {
            val cred = withTimeoutOrNull(2500L) {
                credentialManager.getCredential(context, request).credential
            }
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val result = Firebase.auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val user = result.user
                if (user != null) onAuthSuccess(user) else onUnauthenticated()
            } else {
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: (FirebaseUser) -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
    classicSignInLauncher: ActivityResultLauncher<Intent>? = null,
    forceAccountPicker: Boolean = false,
    targetAuth: FirebaseAuth = Firebase.auth
) {
    val activity = context as? Activity
    if (activity == null) {
        onAuthError("Unable to launch Google Sign-In without an Activity context.")
        return
    }
    val clientId = getWebClientId(activity)
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(false)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(false)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            if (forceAccountPicker) {
                runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                runCatching { buildClassicGoogleSignInClient(activity).signOut().await() }
            }
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val result = targetAuth.signInWithCredential(
                    GoogleAuthProvider.getCredential(token, null)
                ).await()
                val user = result.user
                if (user != null) {
                    onAuthSuccess(user)
                } else {
                    onAuthError("Google Sign-In completed without a Firebase user.")
                }
            } else if (classicSignInLauncher != null) {
                launchClassicGoogleSignIn(activity, classicSignInLauncher, onAuthError)
            } else {
                onAuthError("Unexpected credential type received.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No credentials available in Credential Manager; launching classic GoogleSignInClient fallback", e)
            if (classicSignInLauncher != null) {
                launchClassicGoogleSignIn(activity, classicSignInLauncher, onAuthError)
            } else {
                onAuthError(e.localizedMessage ?: "No credentials available")
            }
        } catch (e: Exception) {
            Log.w(TAG, "Credential Manager sign-in failed; attempting classic GoogleSignInClient fallback", e)
            if (classicSignInLauncher != null) {
                launchClassicGoogleSignIn(activity, classicSignInLauncher, onAuthError)
            } else {
                onAuthError(e.localizedMessage ?: "Sign in failed")
            }
        }
    }
}

fun signOutUser(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {},
    context: Context? = null,
    targetAuth: FirebaseAuth = Firebase.auth
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
                if (context != null) {
                    runCatching { buildClassicGoogleSignInClient(context).signOut().await() }
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                targetAuth.signOut()
                onSignOutComplete()
            }
        }
    }
}
