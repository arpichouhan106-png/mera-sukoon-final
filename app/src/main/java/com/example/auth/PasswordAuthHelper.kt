package com.example.auth

import android.util.Patterns
import com.example.data.SavedAccount
import com.google.firebase.Firebase
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

data class ForgotPasswordLookupResult(
    val email: String,
    val displayEmail: String,
    val savedUsername: String?
)

fun normalizeUsernameKey(raw: String): String {
    return raw.trim()
        .removePrefix("@")
        .removePrefix("#")
        .trim()
        .lowercase()
}

fun hasPasswordProviderLinked(user: FirebaseUser?): Boolean {
    return user?.providerData?.any { it.providerId == EmailAuthProvider.PROVIDER_ID } == true
}

fun maskEmailForDisplay(email: String): String {
    val parts = email.trim().split("@")
    if (parts.size != 2) return email
    val local = parts[0]
    val domain = parts[1]
    val prefix = local.take(2)
    val stars = "*".repeat((local.length - prefix.length).coerceIn(2, 5))
    return "$prefix$stars@$domain"
}

suspend fun saveUsernameEmailMapping(
    db: FirebaseFirestore,
    rawUsername: String,
    uid: String,
    email: String
): Result<Unit> {
    val key = normalizeUsernameKey(rawUsername)
    if (key.length < 3) {
        return Result.failure(IllegalArgumentException("Username kam se kam 3 characters ka hona chahiye."))
    }
    val cleanEmail = email.trim()
    if (cleanEmail.isBlank()) {
        return Result.failure(IllegalArgumentException("Account me koi linked Gmail nahi mila."))
    }
    return try {
        db.collection("usernames").document(key).set(
            mapOf(
                "uid" to uid,
                "email" to cleanEmail,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Username mapping save nahi ho saki."))
    }
}

suspend fun setOrChangeAccountPassword(
    db: FirebaseFirestore?,
    currentDisplayUniqueId: String,
    newPassword: String,
    currentPasswordForReauth: String = "",
    activeProfileId: String = ""
): Result<String> {
    if (newPassword.length < 6) {
        return Result.failure(IllegalArgumentException("Password kam se kam 6 characters ka hona chahiye."))
    }
    if (db == null) {
        return Result.failure(IllegalStateException("Firestore unavailable hai."))
    }
    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
        ?: return Result.failure(IllegalStateException("Pehle Google se sign in karein."))
    val email = user.email?.trim().orEmpty()
    if (email.isBlank()) {
        return Result.failure(IllegalStateException("Is account ke saath koi Gmail linked nahi hai."))
    }

    return try {
        val targetProfileId = activeProfileId.ifBlank { user.uid }
        val resolvedUniqueId = currentDisplayUniqueId.ifBlank {
            runCatching {
                db.collection("users").document(targetProfileId).get().await().getString("uniqueId").orEmpty()
            }.getOrDefault("")
        }
        val key = normalizeUsernameKey(resolvedUniqueId)
        if (key.length < 3) {
            return Result.failure(IllegalArgumentException("Pehle Edit Profile me apna @username set karein."))
        }

        val alreadyLinked = hasPasswordProviderLinked(user)
        if (!alreadyLinked) {
            val credential = EmailAuthProvider.getCredential(email, newPassword)
            user.linkWithCredential(credential).await()
        } else {
            if (currentPasswordForReauth.isNotBlank()) {
                val reauthCred = EmailAuthProvider.getCredential(email, currentPasswordForReauth)
                user.reauthenticate(reauthCred).await()
            }
            user.updatePassword(newPassword).await()
        }

        // Save/refresh usernames/{username} -> { uid, email }
        saveUsernameEmailMapping(
            db = db,
            rawUsername = key,
            uid = targetProfileId,
            email = email
        ).getOrThrow()

        val displayHandle = if (resolvedUniqueId.startsWith("@") || resolvedUniqueId.startsWith("#")) {
            resolvedUniqueId
        } else {
            "@$key"
        }
        Result.success(displayHandle)
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthRecentLoginRequiredException) {
        Result.failure(
            IllegalStateException("Security ke liye current password daalein ya Google se dubara login karke password change karein.")
        )
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        Result.failure(IllegalArgumentException("Current password galat hai. Kripya sahi password daalein."))
    } catch (e: FirebaseAuthUserCollisionException) {
        Result.failure(IllegalStateException("Yeh Gmail pehle se password account ke saath linked hai."))
    } catch (e: FirebaseAuthException) {
        Result.failure(IllegalStateException(friendlyAuthErrorMessage(e)))
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Password save nahi ho saka."))
    }
}

fun findLocalSavedAccount(
    savedAccounts: List<SavedAccount>,
    rawInput: String
): SavedAccount? {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) return null
    val registered = savedAccounts.filter { !it.isGuest }
    if (Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
        return registered.firstOrNull {
            it.email.trim().equals(trimmed, ignoreCase = true)
        }
    }
    val key = normalizeUsernameKey(trimmed)
    if (key.length < 3) return null
    return registered.firstOrNull {
        normalizeUsernameKey(it.uniqueId) == key
    }
}

suspend fun lookupEmailForUsernameOrEmail(
    db: FirebaseFirestore?,
    rawInput: String
): Result<Pair<String, Boolean>> {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
        return Result.failure(IllegalArgumentException("Kripya apna @username ya Gmail daalein."))
    }
    if (Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
        return Result.success(trimmed to false)
    }
    if (db == null) {
        return Result.failure(IllegalStateException("Database unavailable hai. Kripya thodi der baad try karein."))
    }
    val key = normalizeUsernameKey(trimmed)
    if (key.length < 3) {
        return Result.failure(IllegalArgumentException("Sahi @username daalein (kam se kam 3 characters)."))
    }
    return try {
        val snap = db.collection("usernames").document(key).get().await()
        val email = snap.getString("email").orEmpty().trim()
        if (!snap.exists() || email.isBlank()) {
            Result.failure(
                IllegalArgumentException(
                    "Is @username ('$trimmed') ke liye password abhi set nahi hai. Pehle 'Continue with Google' se login karke Settings > Set / Change Password me password set karein."
                )
            )
        } else {
            Result.success(email to true)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "@username lookup failed."))
    }
}

suspend fun lookupAccountForForgotPassword(
    db: FirebaseFirestore?,
    savedAccounts: List<SavedAccount>,
    rawInput: String
): Result<ForgotPasswordLookupResult> {
    val trimmed = rawInput.trim()
    if (trimmed.isEmpty()) {
        return Result.failure(IllegalArgumentException("Kripya apna Gmail ya @Username daalein."))
    }
    val localMatch = findLocalSavedAccount(savedAccounts, trimmed)
    if (Patterns.EMAIL_ADDRESS.matcher(trimmed).matches()) {
        val savedHandle = localMatch?.uniqueId?.takeIf { it.isNotBlank() }
        return Result.success(
            ForgotPasswordLookupResult(
                email = trimmed,
                displayEmail = trimmed,
                savedUsername = savedHandle
            )
        )
    }

    val key = normalizeUsernameKey(trimmed)
    if (key.length < 3) {
        return Result.failure(IllegalArgumentException("Sahi @username ya Gmail daalein (kam se kam 3 characters)."))
    }

    if (db != null) {
        try {
            val snap = db.collection("usernames").document(key).get().await()
            val email = snap.getString("email").orEmpty().trim()
            if (snap.exists() && email.isNotBlank()) {
                val handle = localMatch?.uniqueId?.takeIf { it.isNotBlank() } ?: "@$key"
                return Result.success(
                    ForgotPasswordLookupResult(
                        email = email,
                        displayEmail = maskEmailForDisplay(email),
                        savedUsername = handle
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fall through to local fallback check if offline/unavailable
        }
    }

    val localEmail = localMatch?.email?.trim().orEmpty()
    if (localEmail.isNotBlank()) {
        val handle = localMatch?.uniqueId?.takeIf { it.isNotBlank() } ?: "@$key"
        return Result.success(
            ForgotPasswordLookupResult(
                email = localEmail,
                displayEmail = maskEmailForDisplay(localEmail),
                savedUsername = handle
            )
        )
    }

    return Result.failure(
        IllegalArgumentException(
            "Is @username ('$trimmed') ke liye password abhi set nahi hai. Pehle 'Continue with Google' se login karke Settings > Set / Change Password me password set karein."
        )
    )
}

data class PasswordLoginResult(
    val user: FirebaseUser,
    val resolvedProfileId: String,
    val resolvedUsername: String
)

suspend fun signInWithUsernameAndPasswordWithProfile(
    db: FirebaseFirestore?,
    rawUsername: String,
    password: String
): Result<PasswordLoginResult> {
    if (rawUsername.trim().isEmpty()) {
        return Result.failure(IllegalArgumentException("Kripya apna @username daalein."))
    }
    if (password.isEmpty()) {
        return Result.failure(IllegalArgumentException("Kripya apna password daalein."))
    }
    val emailRes = lookupEmailForUsernameOrEmail(db, rawUsername)
    val email = emailRes.getOrElse { return Result.failure(it) }.first
    val key = normalizeUsernameKey(rawUsername)
    val mappedProfileId = if (db != null && key.length >= 3) {
        runCatching {
            db.collection("usernames").document(key).get().await().getString("uid").orEmpty()
        }.getOrDefault("")
    } else ""

    return try {
        val authResult = FirebaseAuth.getInstance().signInWithEmailAndPassword(email, password).await()
        val user = authResult.user
        if (user != null) {
            val profileId = mappedProfileId.ifBlank { user.uid }
            val resolvedUsername = if (key.length >= 3) "@$key" else ""
            Result.success(
                PasswordLoginResult(
                    user = user,
                    resolvedProfileId = profileId,
                    resolvedUsername = resolvedUsername
                )
            )
        } else {
            Result.failure(IllegalStateException("Login complete nahi ho saka."))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthInvalidUserException) {
        Result.failure(IllegalArgumentException("Yeh account ab available nahi hai."))
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        Result.failure(IllegalArgumentException("Galat password ya account! Sahi password daalein ya 'Forgot Password?' use karein."))
    } catch (e: FirebaseAuthException) {
        Result.failure(IllegalStateException(friendlyAuthErrorMessage(e)))
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Login failed."))
    }
}

suspend fun signInWithUsernameAndPassword(
    db: FirebaseFirestore?,
    rawUsername: String,
    password: String
): Result<FirebaseUser> =
    signInWithUsernameAndPasswordWithProfile(db, rawUsername, password).map { it.user }

suspend fun sendForgotPasswordResetEmail(
    db: FirebaseFirestore?,
    rawUsernameOrEmail: String
): Result<String> {
    val lookup = lookupEmailForUsernameOrEmail(db, rawUsernameOrEmail)
    val (email, resolvedFromUsername) = lookup.getOrElse { return Result.failure(it) }

    return try {
        FirebaseAuth.getInstance().sendPasswordResetEmail(email).await()
        val displayTarget = if (resolvedFromUsername) maskEmailForDisplay(email) else email
        Result.success(displayTarget)
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthInvalidUserException) {
        Result.failure(IllegalArgumentException("Is Gmail ke saath koi registered account nahi mila."))
    } catch (e: FirebaseAuthException) {
        Result.failure(IllegalStateException(friendlyAuthErrorMessage(e)))
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Password reset email nahi bheji ja saki."))
    }
}

suspend fun sendForgotPasswordResetEmailWithDetails(
    db: FirebaseFirestore?,
    savedAccounts: List<SavedAccount>,
    rawUsernameOrEmail: String
): Result<ForgotPasswordLookupResult> {
    val lookup = lookupAccountForForgotPassword(db, savedAccounts, rawUsernameOrEmail)
    val info = lookup.getOrElse { return Result.failure(it) }

    return try {
        FirebaseAuth.getInstance().sendPasswordResetEmail(info.email).await()
        Result.success(info)
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthInvalidUserException) {
        Result.failure(IllegalArgumentException("Is Gmail ke saath koi registered account nahi mila."))
    } catch (e: FirebaseAuthException) {
        Result.failure(IllegalStateException(friendlyAuthErrorMessage(e)))
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Password reset email nahi bheji ja saki."))
    }
}

private fun friendlyAuthErrorMessage(e: FirebaseAuthException): String {
    return when (e.errorCode) {
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "Firebase Console me Email/Password sign-in provider enable karein."
        "ERROR_WEAK_PASSWORD" ->
            "Password kam se kam 6 characters ka hona chahiye."
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
            "Galat password ya credentials. Kripya dubara check karein."
        "ERROR_TOO_MANY_REQUESTS" ->
            "Bahut zyada attempts ho gaye hain. Kripya thodi der baad try karein."
        else -> e.localizedMessage ?: "Authentication failed (${e.errorCode})."
    }
}
