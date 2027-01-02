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
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ForgotPasswordLookupResult(
    val email: String,
    val displayEmail: String,
    val savedUsername: String = "",
    val message: String = ""
)

data class UsernameLookupMatch(
    val uid: String,
    val email: String,
    val username: String
)

data class PasswordLoginResult(
    val user: FirebaseUser,
    val resolvedProfileId: String,
    val resolvedUsername: String
)

private val VALID_USERNAME_REGEX = Regex("^[a-z0-9_]{3,24}$")

fun normalizeUsernameKey(raw: String): String {
    return raw.trim()
        .removePrefix("@")
        .removePrefix("#")
        .trim()
        .lowercase()
}

fun isValidNewAccountUsername(raw: String): Boolean {
    val trimmed = raw.trim().removePrefix("@")
    return trimmed == trimmed.lowercase() && !trimmed.contains(' ') && VALID_USERNAME_REGEX.matches(trimmed)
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

data class ExistingGoogleAccountMatch(
    val exists: Boolean,
    val existingUsername: String = ""
)

private fun extractUsernameHandleFromDoc(doc: com.google.firebase.firestore.DocumentSnapshot?): String {
    if (doc == null || !doc.exists()) return ""
    val rawUnique = doc.getString("uniqueId").orEmpty().trim()
    if (rawUnique.isNotBlank()) {
        return if (rawUnique.startsWith("@") || rawUnique.startsWith("#")) rawUnique else "@$rawUnique"
    }
    val rawUsername = doc.getString("username").orEmpty().ifBlank {
        doc.getString("usernameLower").orEmpty()
    }.trim()
    return if (rawUsername.isNotBlank()) "@${rawUsername.removePrefix("@")}" else ""
}

suspend fun findExistingGoogleAccount(
    db: FirebaseFirestore?,
    uid: String,
    email: String
): Result<ExistingGoogleAccountMatch> {
    if (db == null) {
        return Result.failure(IllegalStateException("Database unavailable. Please try again."))
    }
    return try {
        val userDoc = runCatching {
            db.collection("users").document(uid).get(Source.SERVER).await()
        }.getOrElse {
            db.collection("users").document(uid).get().await()
        }
        if (userDoc.exists()) {
            return Result.success(
                ExistingGoogleAccountMatch(
                    exists = true,
                    existingUsername = extractUsernameHandleFromDoc(userDoc)
                )
            )
        }

        val cleanEmail = email.trim()
        val lowerEmail = cleanEmail.lowercase()
        if (lowerEmail.isNotBlank()) {
            val emailLowerSnap = runCatching {
                db.collection("users")
                    .whereEqualTo("email", lowerEmail)
                    .limit(1)
                    .get(Source.SERVER)
                    .await()
            }.getOrElse {
                db.collection("users")
                    .whereEqualTo("email", lowerEmail)
                    .limit(1)
                    .get()
                    .await()
            }
            if (!emailLowerSnap.isEmpty) {
                return Result.success(
                    ExistingGoogleAccountMatch(
                        exists = true,
                        existingUsername = extractUsernameHandleFromDoc(emailLowerSnap.documents.firstOrNull())
                    )
                )
            }

            if (cleanEmail != lowerEmail) {
                val emailExact = runCatching {
                    db.collection("users")
                        .whereEqualTo("email", cleanEmail)
                        .limit(1)
                        .get(Source.SERVER)
                        .await()
                }.getOrElse {
                    db.collection("users")
                        .whereEqualTo("email", cleanEmail)
                        .limit(1)
                        .get()
                        .await()
                }
                if (!emailExact.isEmpty) {
                    return Result.success(
                        ExistingGoogleAccountMatch(
                            exists = true,
                            existingUsername = extractUsernameHandleFromDoc(emailExact.documents.firstOrNull())
                        )
                    )
                }
            }
        }

        val ownerMatch = runCatching {
            db.collection("users")
                .whereEqualTo("ownerUid", uid)
                .limit(1)
                .get(Source.SERVER)
                .await()
        }.getOrElse {
            db.collection("users")
                .whereEqualTo("ownerUid", uid)
                .limit(1)
                .get()
                .await()
        }
        if (!ownerMatch.isEmpty) {
            return Result.success(
                ExistingGoogleAccountMatch(
                    exists = true,
                    existingUsername = extractUsernameHandleFromDoc(ownerMatch.documents.firstOrNull())
                )
            )
        }
        Result.success(ExistingGoogleAccountMatch(exists = false))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to verify account status."))
    }
}

suspend fun checkGoogleAccountAlreadyExists(
    db: FirebaseFirestore?,
    uid: String,
    email: String
): Result<Boolean> {
    return findExistingGoogleAccount(db, uid, email).map { it.exists }
}

suspend fun checkUsernameAvailability(
    db: FirebaseFirestore?,
    rawUsername: String
): Result<Boolean> {
    val clean = normalizeUsernameKey(rawUsername)
    if (rawUsername.contains(' ')) {
        return Result.failure(IllegalArgumentException("Username cannot contain spaces."))
    }
    if (!VALID_USERNAME_REGEX.matches(clean)) {
        return Result.failure(
            IllegalArgumentException("Username must be 3–24 lowercase characters (a-z, 0-9, _).")
        )
    }
    if (db == null) {
        return Result.failure(IllegalStateException("Database unavailable. Please try again."))
    }
    return try {
        val byUsername = db.collection("users")
            .whereEqualTo("username", clean)
            .limit(1)
            .get()
            .await()
        if (!byUsername.isEmpty) {
            return Result.success(false)
        }

        val byUsernameLower = db.collection("users")
            .whereEqualTo("usernameLower", clean)
            .limit(1)
            .get()
            .await()
        if (!byUsernameLower.isEmpty) {
            return Result.success(false)
        }

        val uniqueDoc = db.collection("unique_ids").document(clean).get().await()
        if (uniqueDoc.exists()) {
            return Result.success(false)
        }

        val mapDoc = db.collection("usernames").document(clean).get().await()
        Result.success(!mapDoc.exists())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Could not check username availability."))
    }
}

suspend fun completeNewAccountRegistration(
    db: FirebaseFirestore?,
    fullName: String,
    rawUsername: String,
    password: String,
    confirmPassword: String,
    avatarBase64: String? = null,
    isAdultConfirmed: Boolean = false,
    targetAuth: FirebaseAuth = FirebaseAuth.getInstance()
): Result<PasswordLoginResult> {
    if (!isAdultConfirmed) {
        return Result.failure(IllegalArgumentException("Ye app sirf 18+ users ke liye hai"))
    }
    val trimmedName = fullName.trim()
    if (trimmedName.length < 2 || trimmedName.length > 30) {
        return Result.failure(IllegalArgumentException("Full Name must be between 2 and 30 characters."))
    }
    if (rawUsername.contains(' ')) {
        return Result.failure(IllegalArgumentException("Username cannot contain spaces."))
    }
    val cleanUsername = normalizeUsernameKey(rawUsername)
    if (!VALID_USERNAME_REGEX.matches(cleanUsername)) {
        return Result.failure(
            IllegalArgumentException("Username must be 3–24 lowercase letters, numbers, or underscores.")
        )
    }
    if (password.length < 6) {
        return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
    }
    if (password != confirmPassword) {
        return Result.failure(IllegalArgumentException("Passwords do not match."))
    }
    if (db == null) {
        return Result.failure(IllegalStateException("Database unavailable. Please try again."))
    }

    val user = runCatching { targetAuth.currentUser }.getOrNull()
        ?: return Result.failure(IllegalStateException("Google verification expired. Please try again."))
    val rawGoogleEmail = user.email?.trim().orEmpty()
    val googleEmail = rawGoogleEmail.lowercase()
    if (googleEmail.isBlank()) {
        return Result.failure(IllegalStateException("Verified Gmail address is missing on this Google account."))
    }

    return try {
        // 1. Re-verify Google UID / Gmail doesn't already exist
        val alreadyExists = checkGoogleAccountAlreadyExists(db, user.uid, rawGoogleEmail).getOrThrow()
        if (alreadyExists) {
            return Result.failure(IllegalStateException("Account already exists, please Login"))
        }

        // 2. Re-verify @username uniqueness
        val isAvailable = checkUsernameAvailability(db, cleanUsername).getOrThrow()
        if (!isAvailable) {
            return Result.failure(IllegalArgumentException("Username @$cleanUsername is already taken."))
        }

        // 3. Link Email/Password credential to the verified Google FirebaseAuth user
        val emailCredential = EmailAuthProvider.getCredential(googleEmail, password)
        if (!hasPasswordProviderLinked(user)) {
            try {
                user.linkWithCredential(emailCredential).await()
            } catch (collision: FirebaseAuthUserCollisionException) {
                user.updatePassword(password).await()
            } catch (authEx: FirebaseAuthException) {
                if (authEx.errorCode == "ERROR_PROVIDER_ALREADY_LINKED" ||
                    authEx.errorCode == "ERROR_CREDENTIAL_ALREADY_IN_USE"
                ) {
                    user.updatePassword(password).await()
                } else {
                    throw authEx
                }
            }
        } else {
            user.updatePassword(password).await()
        }

        // 4. Write users/{uid}, private/info, unique_ids/{username}, and usernames/{username}
        val uid = user.uid
        val displayHandle = "@$cleanUsername"
        val userRef = db.collection("users").document(uid)
        val privateRef = userRef.collection("private").document("info")
        val uniqueRef = db.collection("unique_ids").document(cleanUsername)
        val todayStr = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

        db.runTransaction { tx ->
            val existingUser = tx.get(userRef)
            if (existingUser.exists()) {
                throw IllegalStateException("Account already exists, please Login")
            }
            val existingUnique = tx.get(uniqueRef)
            if (existingUnique.exists()) {
                throw IllegalStateException("Username @$cleanUsername is already taken.")
            }

            val userDoc = mutableMapOf<String, Any>(
                "uid" to uid,
                "userId" to uid,
                "ownerUid" to uid,
                "email" to googleEmail.take(200),
                "name" to trimmedName,
                "nickname" to trimmedName,
                "nicknameLower" to trimmedName.lowercase(),
                "username" to cleanUsername,
                "uniqueId" to displayHandle,
                "usernameLower" to cleanUsername,
                "avatarIndex" to 0L,
                "online" to true,
                "showOnlineStatus" to true,
                "isCurrentlyOnline" to true,
                "lastActiveAt" to System.currentTimeMillis(),
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanAvatar = avatarBase64?.takeIf { it.isNotBlank() && it.length <= 360_000 }
            if (cleanAvatar != null) {
                userDoc["avatarBase64"] = cleanAvatar
            }
            tx.set(userRef, userDoc)

            tx.set(
                privateRef,
                mapOf(
                    "userId" to uid,
                    "email" to googleEmail.take(200),
                    "googleName" to (user.displayName ?: trimmedName).take(120),
                    "blockedUserIds" to emptyList<String>(),
                    "sukoonUnlocked" to false,
                    "extraMessagesUnlocked" to false,
                    "dailyAiCount" to 0L,
                    "dailyAiDate" to todayStr,
                    "isAdultConfirmed" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            tx.set(
                uniqueRef,
                mapOf(
                    "userId" to uid,
                    "uniqueId" to displayHandle,
                    "usernameLower" to cleanUsername,
                    "nickname" to trimmedName,
                    "nicknameLower" to trimmedName.lowercase(),
                    "avatarIndex" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }.await()

        saveUsernameEmailMapping(
            db = db,
            rawUsername = cleanUsername,
            uid = uid,
            email = googleEmail
        )

        Result.success(
            PasswordLoginResult(
                user = user,
                resolvedProfileId = uid,
                resolvedUsername = displayHandle
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthRecentLoginRequiredException) {
        Result.failure(
            IllegalStateException("Security verification expired. Please restart Create New Account.")
        )
    } catch (e: FirebaseAuthException) {
        Result.failure(IllegalStateException(friendlyAuthErrorMessage(e)))
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to complete account creation."))
    }
}

suspend fun saveUsernameEmailMapping(
    db: FirebaseFirestore,
    rawUsername: String,
    uid: String,
    email: String
): Result<Unit> {
    val key = normalizeUsernameKey(rawUsername)
    if (key.length < 3) {
        return Result.failure(IllegalArgumentException("Username must be at least 3 characters."))
    }
    val cleanEmail = email.trim().lowercase()
    if (cleanEmail.isBlank()) {
        return Result.failure(IllegalArgumentException("No linked Gmail found on this account."))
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
        Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to save username mapping."))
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
        return Result.failure(IllegalArgumentException("Password must be at least 6 characters."))
    }
    if (db == null) {
        return Result.failure(IllegalStateException("Firestore unavailable."))
    }
    val user = runCatching { Firebase.auth.currentUser }.getOrNull()
        ?: return Result.failure(IllegalStateException("Please sign in first."))
    val email = user.email?.trim().orEmpty()
    if (email.isBlank()) {
        return Result.failure(IllegalStateException("No Gmail linked to this account."))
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
            return Result.failure(IllegalArgumentException("Please set your @username in Edit Profile first."))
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
            IllegalStateException("Please enter your current password or log in again before changing password.")
        )
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        Result.failure(IllegalArgumentException("Incorrect current password."))
    } catch (e: FirebaseAuthUserCollisionException) {
        Result.failure(IllegalStateException("This Gmail is already linked with a password."))
    } catch (e: FirebaseAuthException) {
        Result.failure(IllegalStateException(friendlyAuthErrorMessage(e)))
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Failed to save password."))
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

suspend fun lookupUserEmailByUsername(
    db: FirebaseFirestore?,
    rawUsername: String
): Result<UsernameLookupMatch> {
    val clean = normalizeUsernameKey(rawUsername)
    if (clean.isEmpty()) {
        return Result.failure(IllegalArgumentException("Please enter your @Username."))
    }
    if (rawUsername.trim().contains(' ') || clean.length < 3) {
        return Result.failure(IllegalArgumentException("Username not found."))
    }
    if (db == null) {
        return Result.failure(IllegalStateException("Database unavailable. Please try again."))
    }
    return try {
        // 1. Primary query: users collection where username == clean
        val primarySnap = db.collection("users")
            .whereEqualTo("username", clean)
            .limit(1)
            .get()
            .await()
        if (!primarySnap.isEmpty) {
            val doc = primarySnap.documents.first()
            val email = doc.getString("email").orEmpty().trim()
            if (email.isNotBlank()) {
                return Result.success(
                    UsernameLookupMatch(
                        uid = doc.getString("uid").orEmpty().ifBlank { doc.id },
                        email = email,
                        username = clean
                    )
                )
            }
        }

        // 2. Fallback: users collection where usernameLower == clean
        val lowerSnap = runCatching {
            db.collection("users")
                .whereEqualTo("usernameLower", clean)
                .limit(1)
                .get()
                .await()
        }.getOrNull()
        if (lowerSnap != null && !lowerSnap.isEmpty) {
            val doc = lowerSnap.documents.first()
            val email = doc.getString("email").orEmpty().trim()
            if (email.isNotBlank()) {
                return Result.success(
                    UsernameLookupMatch(
                        uid = doc.getString("uid").orEmpty().ifBlank { doc.id },
                        email = email,
                        username = clean
                    )
                )
            }
        }

        // 3. Fallback: users collection where uniqueId == "@$clean"
        val handleSnap = runCatching {
            db.collection("users")
                .whereEqualTo("uniqueId", "@$clean")
                .limit(1)
                .get()
                .await()
        }.getOrNull()
        if (handleSnap != null && !handleSnap.isEmpty) {
            val doc = handleSnap.documents.first()
            val email = doc.getString("email").orEmpty().trim()
            if (email.isNotBlank()) {
                return Result.success(
                    UsernameLookupMatch(
                        uid = doc.getString("uid").orEmpty().ifBlank { doc.id },
                        email = email,
                        username = clean
                    )
                )
            }
        }

        // 4. Fallback: usernames/{clean} mapping for legacy accounts
        val mappingSnap = runCatching {
            db.collection("usernames").document(clean).get().await()
        }.getOrNull()
        val mappedEmail = mappingSnap?.getString("email").orEmpty().trim()
        val mappedUid = mappingSnap?.getString("uid").orEmpty().trim()
        if (mappingSnap != null && mappingSnap.exists() && mappedEmail.isNotBlank()) {
            return Result.success(
                UsernameLookupMatch(
                    uid = mappedUid,
                    email = mappedEmail,
                    username = clean
                )
            )
        }

        Result.failure(IllegalArgumentException("Username not found."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Username lookup failed."))
    }
}

suspend fun signInWithUsernameAndPasswordWithProfile(
    db: FirebaseFirestore?,
    rawUsername: String,
    password: String
): Result<PasswordLoginResult> {
    if (rawUsername.trim().isEmpty()) {
        return Result.failure(IllegalArgumentException("Please enter your @Username."))
    }
    if (password.isEmpty()) {
        return Result.failure(IllegalArgumentException("Please enter your password."))
    }
    val match = lookupUserEmailByUsername(db, rawUsername).getOrElse {
        return Result.failure(it)
    }

    return try {
        val authResult = FirebaseAuth.getInstance()
            .signInWithEmailAndPassword(match.email, password)
            .await()
        val user = authResult.user
        if (user != null) {
            val profileId = match.uid.ifBlank { user.uid }
            Result.success(
                PasswordLoginResult(
                    user = user,
                    resolvedProfileId = profileId,
                    resolvedUsername = "@${match.username}"
                )
            )
        } else {
            Result.failure(IllegalStateException("Login failed. Please try again."))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthInvalidUserException) {
        Result.failure(IllegalArgumentException("Username not found."))
    } catch (e: FirebaseAuthInvalidCredentialsException) {
        Result.failure(IllegalArgumentException("Incorrect password."))
    } catch (e: FirebaseAuthException) {
        Result.failure(IllegalStateException(friendlyAuthErrorMessage(e)))
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Login failed."))
    }
}

suspend fun sendPasswordResetForUsernameOrEmail(
    db: FirebaseFirestore?,
    rawUsernameOrEmail: String
): Result<ForgotPasswordLookupResult> {
    val trimmed = rawUsernameOrEmail.trim()
    if (trimmed.isEmpty()) {
        return Result.failure(IllegalArgumentException("Please enter your @Username or registered Gmail."))
    }

    val successMessage =
        "We’ve sent a secure password reset link to your Gmail. Open your inbox, tap the link to set a new password, and you’re right back in! ✨"
    val isEmailInput = trimmed.contains("@") && trimmed.contains(".") && !trimmed.startsWith("@")

    if (isEmailInput) {
        val cleanEmail = trimmed.lowercase()
        return try {
            FirebaseAuth.getInstance().sendPasswordResetEmail(cleanEmail).await()
            Result.success(
                ForgotPasswordLookupResult(
                    email = cleanEmail,
                    displayEmail = maskEmailForDisplay(cleanEmail),
                    savedUsername = "",
                    message = successMessage
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            Result.failure(IllegalArgumentException("No registered account found with this Gmail."))
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Result.failure(IllegalArgumentException("Please enter a valid Gmail address."))
        } catch (e: FirebaseAuthException) {
            Result.failure(IllegalStateException(friendlyAuthErrorMessage(e)))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.localizedMessage ?: "Could not send password reset link."))
        }
    }

    if (db == null) {
        return Result.failure(IllegalStateException("Database unavailable. Please try again."))
    }

    val match = lookupUserEmailByUsername(db, trimmed).getOrElse {
        return Result.failure(it)
    }
    val cleanEmail = match.email.trim().lowercase()
    val usernameTag = "@${match.username}"

    return try {
        FirebaseAuth.getInstance().sendPasswordResetEmail(cleanEmail).await()
        Result.success(
            ForgotPasswordLookupResult(
                email = cleanEmail,
                displayEmail = maskEmailForDisplay(cleanEmail),
                savedUsername = usernameTag,
                message = successMessage
            )
        )
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthInvalidUserException) {
        Result.failure(IllegalArgumentException("No registered account found with this Gmail."))
    } catch (e: FirebaseAuthException) {
        Result.failure(IllegalStateException(friendlyAuthErrorMessage(e)))
    } catch (e: Exception) {
        Result.failure(IllegalStateException(e.localizedMessage ?: "Could not send password reset link."))
    }
}

suspend fun sendForgotPasswordResetEmail(
    db: FirebaseFirestore?,
    rawUsernameOrEmail: String
): Result<String> {
    val res = sendPasswordResetForUsernameOrEmail(db, rawUsernameOrEmail)
    return res.map { it.email }
}

private fun friendlyAuthErrorMessage(e: FirebaseAuthException): String {
    return when (e.errorCode) {
        "ERROR_OPERATION_NOT_ALLOWED" ->
            "Email/Password sign-in is not enabled in Firebase Console."
        "ERROR_WEAK_PASSWORD" ->
            "Password must be at least 6 characters."
        "ERROR_WRONG_PASSWORD", "ERROR_INVALID_CREDENTIAL" ->
            "Incorrect password."
        "ERROR_TOO_MANY_REQUESTS" ->
            "Too many attempts. Please wait a moment and try again."
        else -> e.localizedMessage ?: "Authentication failed (${e.errorCode})."
    }
}
