package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.example.data.cache.cacheFirstSnapshots
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random

const val GUEST_UID = "guest_local_user"
private const val REPO_TAG = "MeraSukoonRepo"
private const val PAGINATION_PAGE_SIZE = 15L

class MeraSukoonRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth = Firebase.auth,
    val isGuestMode: Boolean = false,
    private val guestStore: GuestSessionStore? = null,
    private val activeUserIdOverride: String = ""
) {
    constructor(context: Context, isGuestMode: Boolean = false) : this(
        db = com.example.data.cache.FirestoreCacheConfig.getConfiguredFirestore(),
        isGuestMode = isGuestMode,
        guestStore = GuestSessionStore(context),
        activeUserIdOverride = ""
    )

    private val guestId: String = guestStore?.getOrCreateGuestId() ?: GUEST_UID
    private val guestUniqueCode: String = guestStore?.getOrCreateUniqueId() ?: "#SUK${Random.nextInt(1000, 9999)}"

    private val guestDemoUsers = listOf(
        UserPublicProfile(
            id = "demo_chai_dost",
            userId = "demo_chai_dost",
            nickname = "ChaiLover_88",
            nicknameLower = "chailover_88",
            uniqueId = "@chailover",
            usernameLower = "chailover",
            avatarIndex = 1L,
            online = true
        ),
        UserPublicProfile(
            id = "demo_shayar_kabir",
            userId = "demo_shayar_kabir",
            nickname = "Shayar_Kabir",
            nicknameLower = "shayar_kabir",
            uniqueId = "@shayar_kabir",
            usernameLower = "shayar_kabir",
            avatarIndex = 4L,
            online = true
        )
    )

    private val guestPublicProfile = MutableStateFlow<UserPublicProfile?>(
        guestStore?.loadGuestPublicProfile() ?: UserPublicProfile(
            id = guestId,
            userId = guestId,
            nickname = "Dost_${Random.nextInt(100, 999)}",
            uniqueId = guestUniqueCode,
            avatarIndex = 0L,
            online = true,
            lastSeenAt = Timestamp.now(),
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
    )

    private val guestPrivateInfo = MutableStateFlow<UserPrivateInfo?>(
        UserPrivateInfo(
            id = "info",
            userId = guestId,
            email = "",
            googleName = "",
            blockedUserIds = emptyList(),
            sukoonUnlocked = false,
            extraMessagesUnlocked = false,
            dailyAiCount = 0L,
            dailyAiDate = todayDateString(),
            dailyStoryPostDate = guestStore?.getDailyStoryPostDate() ?: todayDateString(),
            dailyPostCount = guestStore?.getDailyPostCount() ?: 0L,
            extraPostBonus = guestStore?.getExtraPostBonus() ?: 0L,
            createdAt = Timestamp.now(),
            updatedAt = Timestamp.now()
        )
    )

    private val guestRoomMessages = MutableStateFlow<Map<String, List<RoomMessage>>>(emptyMap())

    private val guestChatRequests = MutableStateFlow<List<ChatRequest>>(emptyList())
    private val guestPrivateChats = MutableStateFlow<List<PrivateChat>>(emptyList())
    private val guestPrivateMessages = MutableStateFlow<Map<String, List<PrivateMessage>>>(emptyMap())
    private val guestHostThread = MutableStateFlow<HostChatThread?>(null)
    private val guestHostMessages = MutableStateFlow<List<HostChatMessage>>(
        guestStore?.loadCachedHostMessages() ?: emptyList()
    )
    private val guestStories = MutableStateFlow<List<StoryItem>>(emptyList())
    private val guestConfessions = MutableStateFlow<List<DilKiBaatPost>>(emptyList())
    private val guestRewardClaims = MutableStateFlow<List<RewardClaim>>(emptyList())
    private val guestLiveRequests = MutableStateFlow<List<LiveListenerRequest>>(emptyList())
    private val guestGlobalNotice = MutableStateFlow<GlobalNotice?>(null)
    private val guestLiveSettings = MutableStateFlow(LiveSettings())
    private val guestHostPhotoBase64 = MutableStateFlow<String?>(null)
    private val guestOwnerEscalations = MutableStateFlow<List<OwnerEscalationNotification>>(emptyList())

    private class PrivateChatPaginationState {
        val extraMessages = MutableStateFlow<List<PrivateMessage>>(emptyList())
        @Volatile var lastVisibleDoc: DocumentSnapshot? = null
        @Volatile var hasMore: Boolean = true
        @Volatile var useCreatedAtDescOrder: Boolean = true
        val isLoadingMore = AtomicBoolean(false)

        fun reset() {
            extraMessages.value = emptyList()
            lastVisibleDoc = null
            hasMore = true
            useCreatedAtDescOrder = true
        }
    }

    private val privateChatPagination = ConcurrentHashMap<String, PrivateChatPaginationState>()

    private val extraFeedPosts = MutableStateFlow<List<DilKiBaatPost>>(emptyList())
    @Volatile private var lastConfessionDoc: DocumentSnapshot? = null
    @Volatile private var hasMoreConfessions: Boolean = true
    @Volatile private var lastFeedPostDoc: DocumentSnapshot? = null
    @Volatile private var hasMoreFeedPosts: Boolean = true
    @Volatile private var lastFeedReelPostDoc: DocumentSnapshot? = null
    @Volatile private var hasMoreFeedReelPosts: Boolean = true
    private val isLoadingMoreFeed = AtomicBoolean(false)

    fun resetFeedPagination() {
        extraFeedPosts.value = emptyList()
        lastConfessionDoc = null
        hasMoreConfessions = true
        lastFeedPostDoc = null
        hasMoreFeedPosts = true
        lastFeedReelPostDoc = null
        hasMoreFeedReelPosts = true
    }

    fun pairIdFor(uid1: String, uid2: String): String {
        val sorted = listOf(uid1, uid2).sorted()
        return "${sorted[0]}_${sorted[1]}"
    }

    private fun uniqueKeyFromDisplay(displayId: String): String {
        val trimmed = displayId.trim()
        return when {
            trimmed.startsWith("@") -> trimmed.removePrefix("@").lowercase()
            trimmed.startsWith("#") -> trimmed.removePrefix("#").uppercase()
            trimmed.uppercase().matches(Regex("^SUK[0-9]{4,6}$")) -> trimmed.uppercase()
            else -> trimmed.lowercase()
        }
    }

    fun normalizeCustomUsername(rawInput: String): Result<Pair<String, String>> {
        val trimmed = rawInput.trim()
        val legacyCheck = trimmed.removePrefix("#").uppercase()
        if (trimmed.startsWith("#") && legacyCheck.matches(Regex("^SUK[0-9]{4,6}$"))) {
            return Result.success("#$legacyCheck" to legacyCheck)
        }
        val clean = trimmed.removePrefix("@").lowercase()
        if (clean.length < 3 || clean.length > 24) {
            return Result.failure(
                IllegalArgumentException("Username 3 se 24 characters ke beech hona chahiye (jaise @arpi_01 ya chailover).")
            )
        }
        if (!clean.matches(Regex("^[a-z0-9_]{3,24}$"))) {
            return Result.failure(
                IllegalArgumentException("Username me sirf a-z, 0-9 aur _ (underscore) use karein (bina space ke).")
            )
        }
        if (ProfanityFilter.containsProfanity(clean)) {
            return Result.failure(
                IllegalArgumentException("Kripya shisht username chunein.")
            )
        }
        return Result.success("@$clean" to clean)
    }

    private fun requireDb(): FirebaseFirestore =
        db ?: throw IllegalStateException("Firestore unavailable.")

    private fun effectiveUidOrNull(): String? {
        if (isGuestMode) return guestId
        val authUid = auth.currentUser?.uid ?: return null
        return activeUserIdOverride.takeIf { it.isNotBlank() } ?: authUid
    }

    private fun requireUserId(): String =
        if (isGuestMode) guestId
        else effectiveUidOrNull()
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")

    fun todayDateString(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    private fun <T> Flow<T>.handleStreamErrors(
        operationType: OperationType,
        path: String,
        uid: String
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && effectiveUidOrNull() == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    suspend fun ensureUserBootstrapped(email: String, googleName: String): Result<Boolean> {
        if (isGuestMode) {
            val isFirstTimeGuest = !(guestStore?.isProfileCompleted() ?: false)
            return Result.success(isFirstTimeGuest)
        }
        if (db == null) {
            return Result.failure(IllegalStateException("Firestore unavailable."))
        }
        val authUid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not authenticated."))
        val uid = effectiveUidOrNull() ?: authUid
        val userPath = "users/$uid"
        return try {
            val firestore = requireDb()
            val userRef = firestore.collection("users").document(uid)
            // Always check Firestore server first so returning users never get overwritten due to empty cache
            val userSnap = runCatching { userRef.get(Source.SERVER).await() }
                .getOrElse { userRef.get().await() }

            val cleanEmail = email.trim().ifBlank { auth.currentUser?.email.orEmpty().trim() }.lowercase()
            val isAdminEmail = cleanEmail.equals(OWNER_EMAIL, ignoreCase = true) || uid == "owner_uid_999"

            if (!userSnap.exists()) {
                if (isAdminEmail) {
                    val adminNick = OWNER_PUBLIC_DISPLAY_NAME
                    val adminHandle = "official_host"
                    val adminPayload = mutableMapOf<String, Any>(
                        "uid" to uid,
                        "userId" to uid,
                        "ownerUid" to authUid,
                        "name" to adminNick,
                        "nickname" to adminNick,
                        "nicknameLower" to adminNick.lowercase(),
                        "username" to adminHandle,
                        "uniqueId" to "@$adminHandle",
                        "usernameLower" to adminHandle,
                        "avatarIndex" to 0L,
                        "online" to false,
                        "showOnlineStatus" to false,
                        "isCurrentlyOnline" to false,
                        "lastActiveAt" to System.currentTimeMillis(),
                        "listenerMode" to false,
                        "listenerStatus" to "BUSY",
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanEmail.isNotBlank()) {
                        adminPayload["email"] = cleanEmail.take(200)
                    }
                    userRef.set(adminPayload).await()
                    val privateRef = userRef.collection("private").document("info")
                    if (!privateRef.get().await().exists()) {
                        privateRef.set(
                            mapOf(
                                "userId" to uid,
                                "email" to cleanEmail.take(200),
                                "googleName" to googleName.take(120),
                                "blockedUserIds" to emptyList<String>(),
                                "sukoonUnlocked" to true,
                                "extraMessagesUnlocked" to true,
                                "dailyAiCount" to 0L,
                                "dailyAiDate" to todayDateString(),
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    return Result.success(false)
                }
                // Brand-new Google user: do NOT pre-create Dost_XXX / #SUK... yet;
                // open ProfileSetupScreen first so they choose their own Nickname, Custom Username, and DP.
                return Result.success(true)
            }

            // Returning Google user: preserve existing Nickname, Custom Username, DP, and chats!
            val existingNick = userSnap.getString("nickname").orEmpty()
            val existingUnique = userSnap.getString("uniqueId").orEmpty()
            val existingShowStatus = userSnap.getBoolean("showOnlineStatus") ?: !isAdminEmail
            val loginUpdates = mutableMapOf<String, Any>(
                "online" to (!isAdminEmail && existingShowStatus),
                "isCurrentlyOnline" to !isAdminEmail,
                "lastActiveAt" to System.currentTimeMillis(),
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (userSnap.getBoolean("showOnlineStatus") == null) {
                loginUpdates["showOnlineStatus"] = !isAdminEmail
            }
            if (isAdminEmail) {
                loginUpdates["listenerMode"] = false
                loginUpdates["listenerStatus"] = "BUSY"
            }
            if (userSnap.getString("uid").isNullOrBlank()) {
                loginUpdates["uid"] = uid
            }
            if (userSnap.getString("ownerUid").isNullOrBlank()) {
                loginUpdates["ownerUid"] = authUid
            }
            if (userSnap.getString("email").isNullOrBlank() && cleanEmail.isNotBlank()) {
                loginUpdates["email"] = cleanEmail.take(200)
            }
            if (userSnap.getString("name").isNullOrBlank() && existingNick.length >= 2) {
                loginUpdates["name"] = existingNick.trim().take(30)
            }
            if (userSnap.getString("nicknameLower").isNullOrBlank() && existingNick.length >= 2) {
                loginUpdates["nicknameLower"] = existingNick.trim().lowercase()
            }
            if (existingUnique.isNotBlank()) {
                val cleanLower = existingUnique.removePrefix("@").removePrefix("#").lowercase()
                if (userSnap.getString("usernameLower").isNullOrBlank()) {
                    loginUpdates["usernameLower"] = cleanLower
                }
                if (existingUnique.startsWith("@") && userSnap.getString("username").isNullOrBlank()) {
                    loginUpdates["username"] = cleanLower
                }
            }
            userRef.update(loginUpdates).await()

            val privateRef = userRef.collection("private").document("info")
            val privateSnap = privateRef.get().await()
            if (!privateSnap.exists()) {
                val privatePayload = mapOf(
                    "userId" to uid,
                    "email" to cleanEmail.take(200),
                    "googleName" to googleName.take(120),
                    "blockedUserIds" to emptyList<String>(),
                    "sukoonUnlocked" to false,
                    "extraMessagesUnlocked" to false,
                    "dailyAiCount" to 0L,
                    "dailyAiDate" to todayDateString(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                privateRef.set(privatePayload).await()
            }

            Result.success(false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    suspend fun createDefaultGoogleProfileIfMissing(email: String, googleName: String): Result<Unit> {
        if (isGuestMode || db == null) return Result.success(Unit)
        val authUid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not authenticated."))
        val uid = effectiveUidOrNull() ?: authUid
        val userPath = "users/$uid"
        return try {
            val firestore = requireDb()
            val userRef = firestore.collection("users").document(uid)
            val userSnap = runCatching { userRef.get(Source.SERVER).await() }
                .getOrElse { userRef.get().await() }

            if (!userSnap.exists()) {
                var chosenCode = ""
                var chosenKey = ""
                for (attempt in 0 until 6) {
                    val digits = Random.nextInt(1000, 9999)
                    val key = "SUK$digits"
                    val lookupSnap = firestore.collection("unique_ids").document(key).get().await()
                    if (!lookupSnap.exists()) {
                        chosenKey = key
                        chosenCode = "#$key"
                        break
                    }
                }
                if (chosenKey.isEmpty()) {
                    val digits = Random.nextInt(100000, 999999)
                    chosenKey = "SUK$digits"
                    chosenCode = "#$chosenKey"
                }

                val defaultNickname = "Dost_${Random.nextInt(100, 999)}"
                val cleanEmail = email.trim().ifBlank { auth.currentUser?.email.orEmpty().trim() }.lowercase()
                val publicPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "ownerUid" to authUid,
                    "nickname" to defaultNickname,
                    "nicknameLower" to defaultNickname.lowercase(),
                    "uniqueId" to chosenCode,
                    "usernameLower" to chosenKey.lowercase(),
                    "avatarIndex" to 0L,
                    "online" to true,
                    "showOnlineStatus" to true,
                    "isCurrentlyOnline" to true,
                    "lastActiveAt" to System.currentTimeMillis(),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (cleanEmail.isNotBlank()) {
                    publicPayload["email"] = cleanEmail.take(200)
                }
                userRef.set(publicPayload).await()

                val uniquePayload = mapOf(
                    "userId" to uid,
                    "uniqueId" to chosenCode,
                    "usernameLower" to chosenKey.lowercase(),
                    "nickname" to defaultNickname,
                    "nicknameLower" to defaultNickname.lowercase(),
                    "avatarIndex" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                firestore.collection("unique_ids").document(chosenKey).set(uniquePayload).await()
                runCatching { assignFoundingVipIfEligible(uid) }
            }

            val privateRef = userRef.collection("private").document("info")
            val privateSnap = privateRef.get().await()
            if (!privateSnap.exists()) {
                privateRef.set(
                    mapOf(
                        "userId" to uid,
                        "email" to email.take(200),
                        "googleName" to googleName.take(120),
                        "blockedUserIds" to emptyList<String>(),
                        "sukoonUnlocked" to false,
                        "extraMessagesUnlocked" to false,
                        "dailyAiCount" to 0L,
                        "dailyAiDate" to todayDateString(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, userPath)
            Result.failure(e)
        }
    }

    fun observePublicProfile(userId: String): Flow<UserPublicProfile?> {
        if (isGuestMode || db == null) return guestPublicProfile
        return flow {
            val uid = requireUserId()
            val path = "users/$userId"
            emitAll(
                requireDb().collection("users").document(userId)
                    .cacheFirstSnapshots()
                    .map { snap -> snap.toObject(UserPublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .handleStreamErrors(OperationType.GET, path, uid)
            )
        }
    }

    suspend fun migrateGuestDataToGoogleUser(isNewGoogleUser: Boolean): Result<Boolean> {
        if (isGuestMode || db == null) return Result.success(false)
        val uid = auth.currentUser?.uid ?: return Result.success(false)
        val store = guestStore ?: return Result.success(false)
        val pendingGuestId = store.getPendingMigrationGuestId() ?: return Result.success(false)
        if (pendingGuestId == uid) {
            store.markMigrationCompleted(pendingGuestId)
            return Result.success(false)
        }

        return try {
            val firestore = requireDb()
            val userSnap = firestore.collection("users").document(uid).get().await()
            val googleProfile = userSnap.toObject(UserPublicProfile::class.java)
            var currentGoogleName = googleProfile?.nickname ?: "Dost"
            var currentUniqueId = googleProfile?.uniqueId ?: "#SUK0000"
            var currentAvatarIdx = googleProfile?.avatarIndex ?: 0L

            // 1. Copy Guest custom profile to brand new Google account if customized
            if (isNewGoogleUser && store.hasCustomProfile()) {
                val guestProfile = store.loadGuestPublicProfile()
                val updates = mutableMapOf<String, Any>(
                    "nickname" to guestProfile.nickname,
                    "nicknameLower" to guestProfile.nickname.trim().lowercase(),
                    "avatarIndex" to guestProfile.avatarIndex,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!guestProfile.avatarBase64.isNullOrBlank()) {
                    updates["avatarBase64"] = guestProfile.avatarBase64
                }
                val oldKey = uniqueKeyFromDisplay(currentUniqueId)
                var migratedUniqueId = currentUniqueId
                if (guestProfile.uniqueId.startsWith("@")) {
                    val guestKey = uniqueKeyFromDisplay(guestProfile.uniqueId)
                    val takenSnap = runCatching {
                        firestore.collection("unique_ids").document(guestKey).get().await()
                    }.getOrNull()
                    if (takenSnap != null && !takenSnap.exists()) {
                        updates["uniqueId"] = guestProfile.uniqueId
                        updates["usernameLower"] = guestKey.lowercase()
                        migratedUniqueId = guestProfile.uniqueId
                    }
                }
                runCatching {
                    firestore.collection("users").document(uid).update(updates).await()
                    val newKey = uniqueKeyFromDisplay(migratedUniqueId)
                    if (newKey != oldKey && newKey.isNotBlank()) {
                        firestore.collection("unique_ids").document(newKey).set(
                            mapOf(
                                "userId" to uid,
                                "uniqueId" to migratedUniqueId,
                                "usernameLower" to newKey.lowercase(),
                                "nickname" to guestProfile.nickname,
                                "nicknameLower" to guestProfile.nickname.trim().lowercase(),
                                "avatarIndex" to guestProfile.avatarIndex,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                        if (oldKey.isNotBlank()) {
                            runCatching { firestore.collection("unique_ids").document(oldKey).delete().await() }
                        }
                        currentUniqueId = migratedUniqueId
                    } else if (oldKey.isNotBlank()) {
                        firestore.collection("unique_ids").document(oldKey).update(
                            mapOf(
                                "nickname" to guestProfile.nickname,
                                "nicknameLower" to guestProfile.nickname.trim().lowercase(),
                                "avatarIndex" to guestProfile.avatarIndex,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                    currentGoogleName = guestProfile.nickname
                    currentAvatarIdx = guestProfile.avatarIndex
                }
            }

            // 2. Collect Guest host_chats messages from Firestore + local cache
            val guestThreadRef = firestore.collection("host_chats").document(pendingGuestId)
            val guestThreadSnap = runCatching { guestThreadRef.get().await() }.getOrNull()
            val firestoreGuestMsgs = runCatching {
                guestThreadRef.collection("messages")
                    .orderBy("createdAt", Query.Direction.ASCENDING)
                    .get().await()
                    .toObjects(HostChatMessage::class.java)
            }.getOrDefault(emptyList())

            val localGuestMsgs = store.loadCachedHostMessages()
            val seenIds = HashSet<String>()
            val combinedMsgs = ArrayList<HostChatMessage>()
            (firestoreGuestMsgs + localGuestMsgs).sortedBy { it.createdAt?.toDate()?.time ?: 0L }.forEach { msg ->
                if (msg.id.isNotBlank() && seenIds.add(msg.id)) {
                    combinedMsgs.add(msg)
                }
            }

            if (combinedMsgs.isEmpty()) {
                store.markMigrationCompleted(pendingGuestId)
                return Result.success(false)
            }

            val googleThreadRef = firestore.collection("host_chats").document(uid)
            val googleThreadSnap = googleThreadRef.get().await()
            val lastMsg = combinedMsgs.last()
            val resolvedStyle = lastMsg.style
                ?: guestThreadSnap?.getString("aiStyle")
                ?: "Dil Se Sukoon"
            val resolvedMode = guestThreadSnap?.getString("mode") ?: "AI"

            if (!googleThreadSnap.exists()) {
                googleThreadRef.set(
                    mapOf(
                        "userId" to uid,
                        "userName" to currentGoogleName,
                        "userUniqueId" to currentUniqueId,
                        "userAvatarIndex" to currentAvatarIdx,
                        "mode" to resolvedMode,
                        "aiStyle" to resolvedStyle,
                        "lastMessage" to lastMsg.text.take(2000),
                        "lastMessageBy" to lastMsg.senderRole,
                        "lastUserMessageAt" to FieldValue.serverTimestamp(),
                        "unreadForOwner" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                googleThreadRef.update(
                    mapOf(
                        "lastMessage" to lastMsg.text.take(2000),
                        "lastMessageBy" to lastMsg.senderRole,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            for (msg in combinedMsgs) {
                val targetMsgRef = googleThreadRef.collection("messages").document(msg.id)
                val existingSnap = runCatching { targetMsgRef.get().await() }.getOrNull()
                if (existingSnap == null || !existingSnap.exists()) {
                    val payload = mutableMapOf<String, Any>(
                        "userId" to uid,
                        "senderId" to if (msg.senderRole == "USER") uid else msg.senderId,
                        "senderName" to if (msg.senderRole == "USER") currentGoogleName else msg.senderName,
                        "senderRole" to msg.senderRole,
                        "text" to msg.text,
                        "createdAt" to (msg.createdAt ?: FieldValue.serverTimestamp())
                    )
                    if (!msg.style.isNullOrBlank()) {
                        payload["style"] = msg.style
                    }
                    if (!msg.audioBase64.isNullOrBlank()) {
                        payload["audioBase64"] = msg.audioBase64
                        payload["durationSec"] = msg.durationSec.coerceIn(0L, VOICE_MAX_SECONDS.toLong())
                    }
                    if (msg.senderRole == "OWNER" && firestoreGuestMsgs.any { it.id == msg.id }) {
                        payload["migratedFromGuestId"] = pendingGuestId
                    }
                    runCatching { targetMsgRef.set(payload).await() }
                        .onFailure { Log.w(REPO_TAG, "Migration message copy warning ${msg.id}", it) }
                }
            }

            // Clean up old guest host_chats document so Owner inbox stays clean without duplicates
            runCatching {
                val oldMsgs = guestThreadRef.collection("messages").get().await()
                for (doc in oldMsgs.documents) {
                    doc.reference.delete().await()
                }
                if (guestThreadSnap?.exists() == true) {
                    guestThreadRef.delete().await()
                }
            }

            store.markMigrationCompleted(pendingGuestId)
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "Guest migration failed", e)
            Result.failure(e)
        }
    }

    fun observePrivateInfo(userId: String): Flow<UserPrivateInfo?> {
        if (isGuestMode || db == null) return guestPrivateInfo
        return flow {
            val uid = requireUserId()
            val path = "users/$userId/private/info"
            emitAll(
                requireDb().collection("users").document(userId).collection("private").document("info")
                    .snapshots()
                    .map { snap -> snap.toObject(UserPrivateInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .handleStreamErrors(OperationType.GET, path, uid)
            )
        }
    }

    suspend fun updateOnlineStatus(online: Boolean): Result<Unit> {
        val nowMs = System.currentTimeMillis()
        if (isGuestMode || db == null) {
            guestPublicProfile.value = guestPublicProfile.value?.copy(
                online = online,
                isCurrentlyOnline = online,
                lastActiveAt = nowMs,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        val uid = effectiveUidOrNull() ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "online" to online,
                    "isCurrentlyOnline" to online,
                    "lastActiveAt" to nowMs,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePresenceLifecycle(
        isCurrentlyOnline: Boolean,
        showOnlineStatus: Boolean
    ): Result<Unit> {
        val nowMs = System.currentTimeMillis()
        if (isGuestMode || db == null) {
            guestPublicProfile.value = guestPublicProfile.value?.copy(
                online = isCurrentlyOnline && showOnlineStatus,
                isCurrentlyOnline = isCurrentlyOnline,
                showOnlineStatus = showOnlineStatus,
                lastActiveAt = nowMs,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        val uid = effectiveUidOrNull() ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "isCurrentlyOnline" to isCurrentlyOnline,
                    "online" to (isCurrentlyOnline && showOnlineStatus),
                    "lastActiveAt" to nowMs,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateShowOnlineStatus(
        showOnlineStatus: Boolean,
        isCurrentlyOnline: Boolean
    ): Result<Unit> {
        val nowMs = System.currentTimeMillis()
        if (isGuestMode || db == null) {
            guestPublicProfile.value = guestPublicProfile.value?.copy(
                showOnlineStatus = showOnlineStatus,
                isCurrentlyOnline = isCurrentlyOnline,
                online = showOnlineStatus && isCurrentlyOnline,
                lastActiveAt = nowMs,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        val uid = effectiveUidOrNull() ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "showOnlineStatus" to showOnlineStatus,
                    "isCurrentlyOnline" to isCurrentlyOnline,
                    "online" to (showOnlineStatus && isCurrentlyOnline),
                    "lastActiveAt" to nowMs,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePrivateAccount(isPrivateAccount: Boolean): Result<Unit> {
        if (isGuestMode || db == null) {
            guestPublicProfile.value = guestPublicProfile.value?.copy(
                isPrivateAccount = isPrivateAccount,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        val uid = effectiveUidOrNull() ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "isPrivateAccount" to isPrivateAccount,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(
        uniqueId: String,
        nickname: String,
        avatarIndex: Long,
        avatarBase64: String?,
        removeCustomPhoto: Boolean,
        requestedUniqueId: String = ""
    ): Result<Unit> {
        val trimmed = nickname.trim().take(30)
        if (trimmed.length < 2) {
            return Result.failure(IllegalArgumentException("Nickname kam se kam 2 letters ka hona chahiye."))
        }
        if (avatarIndex !in 0L..6L) {
            return Result.failure(IllegalArgumentException("Invalid avatar selection."))
        }

        val currentKey = uniqueKeyFromDisplay(uniqueId)
        val (targetDisplayId, targetKey) = if (requestedUniqueId.isNotBlank()) {
            val normalized = normalizeCustomUsername(requestedUniqueId)
            if (normalized.isFailure) {
                return Result.failure(normalized.exceptionOrNull()!!)
            }
            normalized.getOrThrow()
        } else {
            if (uniqueId.isBlank() && !isGuestMode) {
                return Result.failure(
                    IllegalArgumentException("Kripya apna unique username daalein (kam se kam 3 characters, jaise @arpi_01).")
                )
            }
            if (uniqueId.startsWith("@")) {
                return Result.failure(
                    IllegalArgumentException("Kripya apna unique username daalein (kam se kam 3 characters).")
                )
            }
            val fallbackId = uniqueId.ifBlank { "#SUK${Random.nextInt(1000, 9999)}" }
            fallbackId to uniqueKeyFromDisplay(fallbackId)
        }
        val targetLowerKey = targetKey.lowercase()

        if (isGuestMode || db == null) {
            val takenDemo = guestDemoUsers.firstOrNull {
                it.userId != guestId &&
                    (it.usernameLower.equals(targetLowerKey, ignoreCase = true) ||
                        it.uniqueId.removePrefix("@").removePrefix("#").equals(targetLowerKey, ignoreCase = true))
            }
            if (takenDemo != null) {
                return Result.failure(
                    IllegalArgumentException("Yeh username '$targetDisplayId' pehle se kisi aur ne le rakha hai. Kripya koi doosra username chunein.")
                )
            }
            guestStore?.saveGuestProfile(
                nickname = trimmed,
                avatarIndex = avatarIndex,
                avatarBase64 = avatarBase64,
                removeCustomPhoto = removeCustomPhoto,
                markCustom = true,
                uniqueId = targetDisplayId
            )
            val current = guestPublicProfile.value
            if (current != null) {
                guestPublicProfile.value = current.copy(
                    nickname = trimmed,
                    nicknameLower = trimmed.lowercase(),
                    uniqueId = targetDisplayId,
                    usernameLower = targetLowerKey,
                    avatarIndex = avatarIndex,
                    avatarBase64 = if (removeCustomPhoto) null else (avatarBase64 ?: current.avatarBase64),
                    updatedAt = Timestamp.now()
                )
            }
            return Result.success(Unit)
        }

        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            val firestore = requireDb()

            if (!avatarBase64.isNullOrBlank() && !removeCustomPhoto) {
                require(avatarBase64.length <= 360_000) { "Photo is too large." }
            }

            // Pre-check uniqueness in unique_ids and users collections
            val lookupRef = firestore.collection("unique_ids").document(targetKey)
            val lookupSnap = lookupRef.get().await()
            if (lookupSnap.exists() && lookupSnap.getString("userId") != uid) {
                return Result.failure(
                    IllegalArgumentException("Yeh username '$targetDisplayId' pehle se kisi aur ne le rakha hai. Kripya koi doosra username chunein.")
                )
            }

            val dupUsersSnap = runCatching {
                firestore.collection("users")
                    .whereEqualTo("usernameLower", targetLowerKey)
                    .limit(5)
                    .get()
                    .await()
            }.getOrNull()
            if (dupUsersSnap != null && dupUsersSnap.documents.any { it.id != uid }) {
                return Result.failure(
                    IllegalArgumentException("Yeh username '$targetDisplayId' pehle se kisi aur ne le rakha hai. Kripya koi doosra username chunein.")
                )
            }

            val userRef = firestore.collection("users").document(uid)
            val privateRef = userRef.collection("private").document("info")
            val oldLookupRef = if (currentKey.isNotBlank() && currentKey != targetKey) {
                firestore.collection("unique_ids").document(currentKey)
            } else {
                null
            }
            val currentAuthUid = auth.currentUser?.uid ?: uid
            val currentAuthEmail = auth.currentUser?.email.orEmpty().trim().lowercase()
            val currentAuthName = auth.currentUser?.displayName.orEmpty()

            firestore.runTransaction { tx ->
                val existingUserSnap = tx.get(userRef)
                val existingPrivateSnap = tx.get(privateRef)
                val newSnap = tx.get(lookupRef)
                val oldSnap = if (oldLookupRef != null) tx.get(oldLookupRef) else null

                if (newSnap.exists() && newSnap.getString("userId") != uid) {
                    throw IllegalStateException(
                        "Yeh username '$targetDisplayId' pehle se kisi aur ne le rakha hai. Kripya koi doosra username chunein."
                    )
                }

                if (!existingUserSnap.exists()) {
                    val createPayload = mutableMapOf<String, Any>(
                        "uid" to uid,
                        "userId" to uid,
                        "ownerUid" to currentAuthUid,
                        "name" to trimmed,
                        "nickname" to trimmed,
                        "nicknameLower" to trimmed.lowercase(),
                        "uniqueId" to targetDisplayId,
                        "username" to targetLowerKey,
                        "usernameLower" to targetLowerKey,
                        "avatarIndex" to avatarIndex,
                        "online" to true,
                        "showOnlineStatus" to true,
                        "isCurrentlyOnline" to true,
                        "lastActiveAt" to System.currentTimeMillis(),
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (currentAuthEmail.isNotBlank()) {
                        createPayload["email"] = currentAuthEmail.take(200)
                    }
                    if (!avatarBase64.isNullOrBlank() && !removeCustomPhoto) {
                        createPayload["avatarBase64"] = avatarBase64
                    }
                    tx.set(userRef, createPayload)
                } else {
                    val userUpdates = mutableMapOf<String, Any>(
                        "name" to trimmed,
                        "nickname" to trimmed,
                        "nicknameLower" to trimmed.lowercase(),
                        "uniqueId" to targetDisplayId,
                        "username" to targetLowerKey,
                        "usernameLower" to targetLowerKey,
                        "avatarIndex" to avatarIndex,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (existingUserSnap.getString("uid").isNullOrBlank()) {
                        userUpdates["uid"] = uid
                    }
                    if (existingUserSnap.getString("ownerUid").isNullOrBlank()) {
                        userUpdates["ownerUid"] = currentAuthUid
                    }
                    if (existingUserSnap.getString("email").isNullOrBlank() && currentAuthEmail.isNotBlank()) {
                        userUpdates["email"] = currentAuthEmail.take(200)
                    }
                    if (removeCustomPhoto) {
                        userUpdates["avatarBase64"] = FieldValue.delete()
                    } else if (!avatarBase64.isNullOrBlank()) {
                        userUpdates["avatarBase64"] = avatarBase64
                    }
                    tx.update(userRef, userUpdates)
                }

                if (!existingPrivateSnap.exists()) {
                    tx.set(
                        privateRef,
                        mapOf(
                            "userId" to uid,
                            "email" to currentAuthEmail.take(200),
                            "googleName" to currentAuthName.take(120),
                            "blockedUserIds" to emptyList<String>(),
                            "sukoonUnlocked" to false,
                            "extraMessagesUnlocked" to false,
                            "dailyAiCount" to 0L,
                            "dailyAiDate" to todayDateString(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (!newSnap.exists()) {
                    tx.set(
                        lookupRef,
                        mapOf(
                            "userId" to uid,
                            "uniqueId" to targetDisplayId,
                            "usernameLower" to targetLowerKey,
                            "nickname" to trimmed,
                            "nicknameLower" to trimmed.lowercase(),
                            "avatarIndex" to avatarIndex,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.update(
                        lookupRef,
                        mapOf(
                            "nickname" to trimmed,
                            "nicknameLower" to trimmed.lowercase(),
                            "usernameLower" to targetLowerKey,
                            "avatarIndex" to avatarIndex,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                if (oldSnap != null && oldSnap.exists() && oldSnap.getString("userId") == uid) {
                    tx.delete(oldSnap.reference)
                }
            }.await()

            if (targetDisplayId != uniqueId) {
                runCatching {
                    val hostRef = firestore.collection("host_chats").document(uid)
                    if (hostRef.get().await().exists()) {
                        hostRef.update(
                            mapOf(
                                "userName" to trimmed,
                                "userUniqueId" to targetDisplayId,
                                "userAvatarIndex" to avatarIndex,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    }
                }
            }

            // Keep usernames/{username} -> { uid, email } mapping synced if user already set a password or had a previous mapping
            val oldUsernameKey = com.example.auth.normalizeUsernameKey(uniqueId)
            val newUsernameKey = com.example.auth.normalizeUsernameKey(targetDisplayId)
            if (newUsernameKey.length >= 3 && currentAuthEmail.isNotBlank()) {
                runCatching {
                    val hasPassword = com.example.auth.hasPasswordProviderLinked(auth.currentUser)
                    val oldMapRef = if (oldUsernameKey.length >= 3) {
                        firestore.collection("usernames").document(oldUsernameKey)
                    } else null
                    val oldMapExists = oldMapRef != null &&
                        oldMapRef.get().await().let { it.exists() && it.getString("uid") == uid }
                    if (hasPassword || oldMapExists) {
                        com.example.auth.saveUsernameEmailMapping(
                            db = firestore,
                            rawUsername = newUsernameKey,
                            uid = uid,
                            email = currentAuthEmail
                        )
                        if (oldMapRef != null && oldUsernameKey != newUsernameKey && oldMapExists) {
                            oldMapRef.delete().await()
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: IllegalStateException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun resetProfileToDefault(uniqueId: String): Result<Unit> {
        val guestName = "Dost_${Random.nextInt(100, 999)}"
        return updateProfile(
            uniqueId = uniqueId,
            nickname = guestName,
            avatarIndex = 0L,
            avatarBase64 = null,
            removeCustomPhoto = true,
            requestedUniqueId = uniqueId
        )
    }

    private fun safeUserProfileFromSnapshot(doc: DocumentSnapshot): UserPublicProfile? {
        if (!doc.exists()) return null
        val parsed = runCatching {
            doc.toObject(
                UserPublicProfile::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        }.getOrNull()
        if (parsed != null) {
            return if (parsed.userId.isBlank()) parsed.copy(id = doc.id, userId = doc.id) else parsed
        }
        val uid = doc.getString("userId")?.takeIf { it.isNotBlank() } ?: doc.id
        val nickname = doc.getString("nickname")?.takeIf { it.isNotBlank() }
            ?: doc.getString("name")?.takeIf { it.isNotBlank() }
            ?: return null
        val rawUsername = doc.getString("usernameLower")?.takeIf { it.isNotBlank() }
            ?: doc.getString("username")?.takeIf { it.isNotBlank() }
            ?: ""
        val uniqueId = doc.getString("uniqueId")?.takeIf { it.isNotBlank() }
            ?: if (rawUsername.isNotBlank()) "@$rawUsername" else "#SUK0000"
        return UserPublicProfile(
            id = doc.id,
            userId = uid,
            ownerUid = doc.getString("ownerUid").orEmpty(),
            email = doc.getString("email").orEmpty(),
            nickname = nickname,
            nicknameLower = doc.getString("nicknameLower").orEmpty().ifBlank { nickname.lowercase() },
            uniqueId = uniqueId,
            usernameLower = rawUsername.lowercase(),
            avatarIndex = (doc.get("avatarIndex") as? Number)?.toLong() ?: 0L,
            avatarBase64 = doc.getString("avatarBase64"),
            online = doc.getBoolean("online") ?: false,
            showOnlineStatus = doc.getBoolean("showOnlineStatus") ?: true,
            isCurrentlyOnline = doc.getBoolean("isCurrentlyOnline") ?: false,
            lastActiveAt = (doc.get("lastActiveAt") as? Number)?.toLong() ?: 0L,
            vipFrameUntilMs = (doc.get("vipFrameUntilMs") as? Number)?.toLong() ?: 0L
        )
    }

    suspend fun searchUsers(rawInput: String): Result<List<UserPublicProfile>> {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return Result.success(emptyList())
        }
        val rawLower = trimmed.lowercase()
        val cleanHandle = rawLower.removePrefix("@").removePrefix("#").trim()
        if (cleanHandle.isEmpty()) {
            return Result.success(emptyList())
        }

        if (isGuestMode || db == null) {
            val pool = (guestDemoUsers + listOfNotNull(guestPublicProfile.value)).distinctBy { it.userId }
            val matches = pool.filter { user ->
                !user.isOwnerAccount() && (
                    user.nickname.contains(trimmed, ignoreCase = true) ||
                        user.nickname.contains(cleanHandle, ignoreCase = true) ||
                        user.uniqueId.contains(cleanHandle, ignoreCase = true) ||
                        user.usernameLower.contains(cleanHandle, ignoreCase = true)
                    )
            }
            return Result.success(matches)
        }

        val path = "users"
        return try {
            requireUserId()
            val firestore = requireDb()
            val merged = LinkedHashMap<String, UserPublicProfile>()
            var lastListError: Throwable? = null

            // 1. Exact lookup on unique_ids and usernames (supports both @username and #SUKXXXX)
            val candidateKeys = buildList {
                add(cleanHandle)
                if (cleanHandle.startsWith("suk")) add(cleanHandle.uppercase())
            }.distinct()
            for (key in candidateKeys) {
                runCatching {
                    val lookup = firestore.collection("unique_ids").document(key).get().await()
                    val targetUid = if (lookup.exists()) lookup.getString("userId") else null
                    val resolvedUid = targetUid?.takeIf { it.isNotBlank() } ?: run {
                        val unameDoc = firestore.collection("usernames").document(key.lowercase()).get().await()
                        if (unameDoc.exists()) unameDoc.getString("uid") else null
                    }
                    if (!resolvedUid.isNullOrBlank()) {
                        val userSnap = firestore.collection("users").document(resolvedUid).get().await()
                        safeUserProfileFromSnapshot(userSnap)?.let { profile ->
                            merged[profile.userId] = profile
                        }
                    }
                }
            }

            // 2. Prefix search on nicknameLower (case-insensitive, with and without @/#)
            for (nickPrefix in listOf(rawLower, cleanHandle).distinct()) {
                runCatching {
                    val nickSnaps = firestore.collection("users")
                        .whereGreaterThanOrEqualTo("nicknameLower", nickPrefix)
                        .whereLessThanOrEqualTo("nicknameLower", nickPrefix + "\uf8ff")
                        .limit(25)
                        .get()
                        .await()
                    nickSnaps.documents.forEach { doc ->
                        safeUserProfileFromSnapshot(doc)?.let { profile ->
                            merged[profile.userId] = profile
                        }
                    }
                }.onFailure { lastListError = it }
            }

            // 3. Prefix search on usernameLower, username, and uniqueId
            runCatching {
                val handleSnaps = firestore.collection("users")
                    .whereGreaterThanOrEqualTo("usernameLower", cleanHandle)
                    .whereLessThanOrEqualTo("usernameLower", cleanHandle + "\uf8ff")
                    .limit(25)
                    .get()
                    .await()
                handleSnaps.documents.forEach { doc ->
                    safeUserProfileFromSnapshot(doc)?.let { profile ->
                        merged[profile.userId] = profile
                    }
                }
            }.onFailure { lastListError = it }

            runCatching {
                val usernameSnaps = firestore.collection("users")
                    .whereGreaterThanOrEqualTo("username", cleanHandle)
                    .whereLessThanOrEqualTo("username", cleanHandle + "\uf8ff")
                    .limit(25)
                    .get()
                    .await()
                usernameSnaps.documents.forEach { doc ->
                    safeUserProfileFromSnapshot(doc)?.let { profile ->
                        merged[profile.userId] = profile
                    }
                }
            }

            val atPrefix = "@$cleanHandle"
            runCatching {
                val uniqueIdSnaps = firestore.collection("users")
                    .whereGreaterThanOrEqualTo("uniqueId", atPrefix)
                    .whereLessThanOrEqualTo("uniqueId", atPrefix + "\uf8ff")
                    .limit(25)
                    .get()
                    .await()
                uniqueIdSnaps.documents.forEach { doc ->
                    safeUserProfileFromSnapshot(doc)?.let { profile ->
                        merged[profile.userId] = profile
                    }
                }
            }

            // 4. Bounded recent users scan for partial substring matches & legacy profiles
            fun collectMatchesFromDocs(docs: List<DocumentSnapshot>) {
                docs.forEach { doc ->
                    val profile = safeUserProfileFromSnapshot(doc) ?: return@forEach
                    val rawUsernameField = doc.getString("username").orEmpty()
                    val rawNameField = doc.getString("name").orEmpty()
                    val matchesName = profile.nickname.contains(cleanHandle, ignoreCase = true) ||
                        profile.nicknameLower.contains(cleanHandle, ignoreCase = true) ||
                        rawNameField.contains(cleanHandle, ignoreCase = true)
                    val matchesHandle = profile.uniqueId.contains(cleanHandle, ignoreCase = true) ||
                        profile.usernameLower.contains(cleanHandle, ignoreCase = true) ||
                        rawUsernameField.contains(cleanHandle, ignoreCase = true)
                    if (matchesName || matchesHandle) {
                        merged[profile.userId] = profile
                    }
                }
            }

            runCatching {
                val recentSnaps = firestore.collection("users")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .limit(100)
                    .get()
                    .await()
                collectMatchesFromDocs(recentSnaps.documents)
            }.onFailure { err ->
                lastListError = err
                runCatching {
                    val snaps = firestore.collection("users").limit(100).get().await()
                    collectMatchesFromDocs(snaps.documents)
                    lastListError = null
                }
            }

            if (merged.isEmpty() && lastListError != null) {
                throw lastListError!!
            }

            val sorted = merged.values
                .filterNot { it.isOwnerAccount() }
                .sortedWith(
                    compareBy<UserPublicProfile>(
                        { profile ->
                            val handleOnly = profile.uniqueId.removePrefix("@").removePrefix("#").lowercase()
                            when {
                                handleOnly == cleanHandle || profile.usernameLower.lowercase() == cleanHandle -> 0
                                profile.nickname.equals(trimmed, ignoreCase = true) ||
                                    profile.nickname.equals(cleanHandle, ignoreCase = true) -> 1
                                handleOnly.startsWith(cleanHandle) ||
                                    profile.usernameLower.lowercase().startsWith(cleanHandle) ||
                                    profile.nickname.startsWith(cleanHandle, ignoreCase = true) -> 2
                                else -> 3
                            }
                        },
                        { !it.effectiveIsOnline() },
                        { it.nickname.lowercase() }
                    )
                )
            Result.success(sorted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun searchUserByUniqueId(rawInput: String): Result<UserPublicProfile?> {
        return searchUsers(rawInput).map { it.firstOrNull() }
    }

    suspend fun fetchUserPublicProfile(targetUserId: String): Result<UserPublicProfile?> {
        if (isGuestMode || db == null) {
            val match = (guestDemoUsers + listOfNotNull(guestPublicProfile.value))
                .firstOrNull { it.userId == targetUserId }
            return Result.success(match)
        }
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            val docRef = requireDb().collection("users").document(targetUserId)
            val snap = try {
                docRef.get().await()
            } catch (e: CancellationException) {
                throw e
            } catch (networkErr: Exception) {
                docRef.get(Source.CACHE).await()
            }
            Result.success(snap.toObject(UserPublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun observeUserPublicProfile(targetUserId: String): Flow<UserPublicProfile?> {
        if (targetUserId.isBlank()) return flowOf(null)
        if (isGuestMode || db == null) {
            return guestPublicProfile.map { own ->
                (guestDemoUsers + listOfNotNull(own)).firstOrNull { it.userId == targetUserId }
            }
        }
        return flow {
            val uid = requireUserId()
            val path = "users/$targetUserId"
            emitAll(
                requireDb().collection("users").document(targetUserId)
                    .cacheFirstSnapshots()
                    .map { snap ->
                        if (snap.exists()) {
                            snap.toObject(UserPublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        } else null
                    }
                    .catch { err ->
                        val fsErr = generateSequence(err) { it.cause }.filterIsInstance<FirebaseFirestoreException>().firstOrNull()
                        if (fsErr == null && err is CancellationException) throw err
                        Log.w(REPO_TAG, "observeUserPublicProfile($path, $uid) warning: ${err.message}")
                        emit(null)
                    }
            )
        }
    }

    private fun List<RoomMessage>.filterActiveRecentRoomMessages(nowMs: Long = System.currentTimeMillis()): List<RoomMessage> {
        val cutoffMs = nowMs - GUPSHUP_MESSAGE_LIFETIME_MS
        return filter { msg -> msg.effectiveCreatedAtMs(nowMs) >= cutoffMs }
            .sortedBy { it.effectiveCreatedAtMs(nowMs) }
            .takeLast(GUPSHUP_MESSAGE_MAX_COUNT)
    }

    fun observeRoomMessages(roomId: String): Flow<List<RoomMessage>> {
        if (db == null) {
            return guestRoomMessages.map { it[roomId].orEmpty().filterActiveRecentRoomMessages() }
        }
        return flow {
            val uid = requireUserId()
            val path = "rooms/$roomId/messages"
            val firestoreFlow = requireDb().collection("rooms").document(roomId).collection("messages")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(GUPSHUP_MESSAGE_MAX_COUNT.toLong())
                .snapshots()
                .map { snap ->
                    snap.toObjects(RoomMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filterActiveRecentRoomMessages()
                }
                .flowOn(Dispatchers.Default)
            if (isGuestMode) {
                emitAll(
                    firestoreFlow.catch { err ->
                        Log.w(REPO_TAG, "Guest room stream fallback: ${err.message}")
                        emitAll(guestRoomMessages.map { it[roomId].orEmpty().filterActiveRecentRoomMessages() })
                    }
                )
            } else {
                emitAll(firestoreFlow.handleStreamErrors(OperationType.LIST, path, uid))
            }
        }
    }

    suspend fun deleteRoomMessage(roomId: String, messageId: String): Result<Unit> {
        if (isGuestMode) {
            val currentMap = guestRoomMessages.value.toMutableMap()
            currentMap[roomId] = currentMap[roomId].orEmpty().filter { it.id != messageId }
            guestRoomMessages.value = currentMap
        }
        if (db == null) return Result.success(Unit)
        return try {
            requireDb().collection("rooms").document(roomId).collection("messages").document(messageId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (isGuestMode) {
                Log.w(REPO_TAG, "Guest room delete warning: ${e.message}")
                Result.success(Unit)
            } else {
                Result.failure(e)
            }
        }
    }

    suspend fun clearRoomMessages(roomId: String): Result<Int> {
        if (isGuestMode) {
            val currentMap = guestRoomMessages.value.toMutableMap()
            val count = currentMap[roomId].orEmpty().size
            currentMap[roomId] = emptyList()
            guestRoomMessages.value = currentMap
            if (db == null) return Result.success(count)
        }
        val firestore = db ?: return Result.success(0)
        val currentEmail = auth.currentUser?.email?.trim().orEmpty()
        if (!currentEmail.equals(OWNER_EMAIL, ignoreCase = true)) {
            return Result.failure(SecurityException("Only Owner can clear public room messages."))
        }
        val path = "rooms/$roomId/messages"
        return try {
            var totalDeleted = 0
            val messagesRef = firestore.collection("rooms").document(roomId).collection("messages")
            while (true) {
                val snap = messagesRef.limit(400).get().await()
                if (snap.isEmpty) break
                val batch = firestore.batch()
                snap.documents.forEach { doc -> batch.delete(doc.reference) }
                batch.commit().await()
                totalDeleted += snap.size()
                if (snap.size() < 400) break
            }
            Result.success(totalDeleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun autoCleanRoomMessages(roomId: String): Int {
        if (roomId.isBlank()) return 0
        val nowMs = System.currentTimeMillis()
        val cutoffMs = nowMs - GUPSHUP_MESSAGE_LIFETIME_MS
        val cutoffTs = Timestamp(Date(cutoffMs))

        val currentMap = guestRoomMessages.value.toMutableMap()
        val localList = currentMap[roomId].orEmpty()
        if (localList.isNotEmpty()) {
            val prunedLocal = localList.filterActiveRecentRoomMessages(nowMs)
            if (prunedLocal.size != localList.size) {
                currentMap[roomId] = prunedLocal
                guestRoomMessages.value = currentMap
            }
        }

        val firestore = db ?: return 0
        val currentUser = auth.currentUser
        val isSignedInUser = currentUser != null
        val isOwnerAdmin = currentUser?.email?.trim()?.equals(OWNER_EMAIL, ignoreCase = true) == true
        val myUid = currentUser?.uid ?: guestId

        return try {
            val messagesRef = firestore.collection("rooms").document(roomId).collection("messages")
            val toDelete = LinkedHashMap<String, DocumentReference>()

            val expiredSnap = messagesRef
                .whereLessThan("createdAt", cutoffTs)
                .limit(150)
                .get()
                .await()

            for (doc in expiredSnap.documents) {
                val senderId = doc.getString("senderId").orEmpty()
                val canDeleteExpired = isSignedInUser || senderId.startsWith("guest_")
                if (canDeleteExpired) {
                    toDelete[doc.id] = doc.reference
                }
            }

            val recentSnap = messagesRef
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(200)
                .get()
                .await()

            if (recentSnap.documents.size > GUPSHUP_MESSAGE_MAX_COUNT) {
                recentSnap.documents.drop(GUPSHUP_MESSAGE_MAX_COUNT).forEach { doc ->
                    val createdMs = doc.getTimestamp("createdAt")?.toDate()?.time ?: nowMs
                    val senderId = doc.getString("senderId").orEmpty()
                    val isExpired = createdMs <= cutoffMs
                    val canDeleteOverflow = if (isExpired) {
                        isSignedInUser || senderId.startsWith("guest_")
                    } else {
                        isOwnerAdmin ||
                            (isSignedInUser && senderId == myUid) ||
                            (!isSignedInUser && senderId.startsWith("guest_"))
                    }
                    if (canDeleteOverflow) {
                        toDelete[doc.id] = doc.reference
                    }
                }
            }

            if (toDelete.isEmpty()) return 0
            var deletedCount = 0
            toDelete.values.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                chunk.forEach { ref -> batch.delete(ref) }
                batch.commit().await()
                deletedCount += chunk.size
            }
            deletedCount
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "autoCleanRoomMessages($roomId) skipped: ${e.message}")
            0
        }
    }

    suspend fun deletePrivateMessage(chatId: String, messageId: String): Result<Unit> {
        if (isGuestMode || db == null) {
            val mapCopy = guestPrivateMessages.value.toMutableMap()
            mapCopy[chatId] = mapCopy[chatId].orEmpty().filter { it.id != messageId }
            guestPrivateMessages.value = mapCopy
            return Result.success(Unit)
        }
        return try {
            requireDb().collection("private_chats").document(chatId).collection("messages").document(messageId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
    suspend fun sendRoomMessage(
        roomId: String,
        profile: UserPublicProfile,
        rawText: String,
        messageId: String = UUID.randomUUID().toString(),
        audioBase64: String? = null,
        durationSec: Long = 0L,
        replyToText: String = "",
        replyToSenderName: String = "",
        isAnonymous: Boolean = false
    ): Result<Unit> {
        val cleanReplyText = replyToText.trim().take(300)
        val cleanReplySender = replyToSenderName.trim().take(60)
        val isVoice = !audioBase64.isNullOrBlank()
        val safeDuration = durationSec.coerceIn(0L, VOICE_MAX_SECONDS.toLong())
        val trimmed = if (isVoice) {
            rawText.trim().ifEmpty { "🎤 Voice message (${formatAudioDuration(safeDuration)})" }
        } else {
            rawText.trim()
        }
        if (isVoice) {
            if (audioBase64!!.length > VOICE_MAX_BASE64_LEN) {
                return Result.failure(IllegalArgumentException("Voice note bahut badi hai (max $VOICE_MAX_SECONDS sec)."))
            }
            if (durationSec !in 1L..VOICE_MAX_SECONDS.toLong()) {
                return Result.failure(IllegalArgumentException("Voice message 1 se $VOICE_MAX_SECONDS seconds ke beech hona chahiye."))
            }
        } else {
            if (trimmed.isEmpty() || trimmed.length > 1000) {
                return Result.failure(IllegalArgumentException("Message 1 se 1000 characters ke beech hona chahiye."))
            }
            if (ProfanityFilter.containsProfanity(trimmed)) {
                return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."))
            }
        }
        val uid = requireUserId()
        val effectiveSenderName = if (isAnonymous) ANONYMOUS_ROOM_DISPLAY_NAME else profile.publicDisplayName()
        val effectiveUniqueId = if (isAnonymous) ANONYMOUS_ROOM_UNIQUE_ID else profile.uniqueId
        val effectiveAvatarIndex = if (isAnonymous) 0L else profile.avatarIndex
        val effectiveAvatarBase64 = if (isAnonymous) null else profile.avatarBase64
        if (isGuestMode) {
            val newMsg = RoomMessage(
                id = messageId,
                senderId = uid,
                senderName = effectiveSenderName,
                senderUniqueId = effectiveUniqueId,
                senderAvatarIndex = effectiveAvatarIndex,
                senderAvatarBase64 = effectiveAvatarBase64,
                text = trimmed,
                audioBase64 = audioBase64,
                durationSec = if (isVoice) safeDuration else 0L,
                roomId = roomId,
                replyToText = cleanReplyText,
                replyToSenderName = cleanReplySender,
                createdAt = Timestamp.now()
            )
            val currentMap = guestRoomMessages.value.toMutableMap()
            currentMap[roomId] = (currentMap[roomId].orEmpty() + newMsg).filterActiveRecentRoomMessages()
            guestRoomMessages.value = currentMap
        }
        if (db == null) {
            return if (isGuestMode) Result.success(Unit) else Result.failure(IllegalStateException("Firestore unavailable."))
        }
        var path = "rooms/$roomId/messages"
        return try {
            val msgRef = requireDb().collection("rooms").document(roomId).collection("messages").document(messageId)
            path = msgRef.path
            val payload = mutableMapOf<String, Any>(
                "senderId" to uid,
                "senderName" to effectiveSenderName,
                "senderUniqueId" to effectiveUniqueId,
                "senderAvatarIndex" to effectiveAvatarIndex,
                "text" to trimmed,
                "roomId" to roomId,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!effectiveAvatarBase64.isNullOrBlank() && effectiveAvatarBase64.length <= 360_000) {
                payload["senderAvatarBase64"] = effectiveAvatarBase64
            }
            if (isVoice) {
                payload["audioBase64"] = audioBase64!!
                payload["durationSec"] = safeDuration
            }
            if (cleanReplyText.isNotBlank()) {
                payload["replyToText"] = cleanReplyText
                payload["replyToSenderName"] = cleanReplySender
            }
            msgRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isGuestMode) {
                Log.w(REPO_TAG, "Guest room Firestore write fallback: ${e.message}")
                Result.success(Unit)
            } else {
                handleFirestoreError(e, OperationType.CREATE, path)
                Result.failure(e)
            }
        }
    }

    fun observeMyPrivateChats(): Flow<List<PrivateChat>> {
        if (isGuestMode || db == null) {
            return guestPrivateChats
        }
        return flow {
            val uid = requireUserId()
            val authUid = auth.currentUser?.uid ?: uid
            val path = "private_chats"
            val query = if (uid == authUid) {
                requireDb().collection("private_chats")
                    .whereArrayContains("participantIds", uid)
            } else {
                requireDb().collection("private_chats")
                    .whereArrayContains("ownerUids", authUid)
            }
            emitAll(
                query.cacheFirstSnapshots()
                    .map { snap ->
                        snap.toObjects(PrivateChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .filter { uid in it.participantIds }
                            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    }
                    .flowOn(Dispatchers.Default)
                    .handleStreamErrors(OperationType.LIST, path, uid)
            )
        }
    }

    // --- Instagram-Style Follow & Chat Request System ---

    fun observeChatRequests(): Flow<List<ChatRequest>> {
        if (isGuestMode || db == null) {
            return guestChatRequests
        }
        return flow {
            val uid = requireUserId()
            val authUid = auth.currentUser?.uid ?: uid
            val path = "chat_requests"
            val query = if (uid == authUid) {
                requireDb().collection("chat_requests")
                    .whereArrayContains("participantIds", uid)
            } else {
                requireDb().collection("chat_requests")
                    .whereArrayContains("ownerUids", authUid)
            }
            emitAll(
                query.snapshots()
                    .map { snap ->
                        snap.toObjects(ChatRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .filter { uid in it.participantIds }
                            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    }
                    .flowOn(Dispatchers.Default)
                    .handleStreamErrors(OperationType.LIST, path, uid)
            )
        }
    }

    suspend fun sendChatRequest(
        myProfile: UserPublicProfile,
        targetProfile: UserPublicProfile
    ): Result<String> {
        if (targetProfile.userId == myProfile.userId) {
            return Result.failure(IllegalArgumentException("Aap khud ko request nahi bhej sakte."))
        }
        if (targetProfile.isOwnerAccount()) {
            return Result.failure(IllegalArgumentException("Official Host se baat karne ke liye Dil Se Sukoon ❤️ tab use karein."))
        }
        if (isGuestMode || db == null) {
            val sortedIds = listOf(GUEST_UID, targetProfile.userId).sorted()
            val pairId = "${sortedIds[0]}_${sortedIds[1]}"
            val existing = guestChatRequests.value.firstOrNull { it.id == pairId }
            if (existing != null) {
                if (existing.status == "PENDING" && existing.receiverId == GUEST_UID) {
                    acceptChatRequest(existing)
                    return Result.success("ACCEPTED")
                }
                return Result.success(existing.status)
            }
            val newReq = ChatRequest(
                id = pairId,
                participantIds = sortedIds,
                requesterId = GUEST_UID,
                requesterName = myProfile.nickname.ifBlank { "Dost" },
                requesterUniqueId = myProfile.uniqueId,
                requesterAvatarIndex = myProfile.avatarIndex,
                receiverId = targetProfile.userId,
                receiverName = targetProfile.nickname.ifBlank { "Dost" },
                receiverUniqueId = targetProfile.uniqueId,
                receiverAvatarIndex = targetProfile.avatarIndex,
                status = "PENDING",
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            guestChatRequests.value = listOf(newReq) + guestChatRequests.value
            return Result.success("PENDING")
        }

        var path = "chat_requests"
        return try {
            val uid = requireUserId()
            val firestore = requireDb()
            val sortedIds = listOf(uid, targetProfile.userId).sorted()
            val pairId = "${sortedIds[0]}_${sortedIds[1]}"
            path = "chat_requests/$pairId"
            val reqRef = firestore.collection("chat_requests").document(pairId)
            val snap = reqRef.get().await()
            if (snap.exists()) {
                val existing = snap.toObject(ChatRequest::class.java)
                if (existing != null && existing.status == "PENDING" && existing.receiverId == uid) {
                    acceptChatRequest(existing)
                    return Result.success("ACCEPTED")
                }
                return Result.success(existing?.status ?: "PENDING")
            }

            val myOwnerUid = auth.currentUser?.uid ?: uid
            val targetOwnerUid = targetProfile.ownerUid.ifBlank {
                runCatching {
                    firestore.collection("users").document(targetProfile.userId).get().await().getString("ownerUid")
                }.getOrNull().orEmpty().ifBlank { targetProfile.userId }
            }
            val ownerUids = listOf(myOwnerUid, targetOwnerUid).filter { it.isNotBlank() }.distinct()

            val payload = mapOf(
                "participantIds" to sortedIds,
                "ownerUids" to ownerUids,
                "requesterId" to uid,
                "requesterName" to myProfile.publicDisplayName(),
                "requesterUniqueId" to myProfile.uniqueId,
                "requesterAvatarIndex" to myProfile.avatarIndex,
                "receiverId" to targetProfile.userId,
                "receiverName" to targetProfile.publicDisplayName(),
                "receiverUniqueId" to targetProfile.uniqueId,
                "receiverAvatarIndex" to targetProfile.avatarIndex,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            reqRef.set(payload).await()
            if (targetProfile.userId.isNotBlank() && targetProfile.userId != uid) {
                val resolved = resolveSenderProfileForNotification(myProfile)
                val handle = if (resolved?.isOwnerAccount() == true) OWNER_PUBLIC_DISPLAY_NAME else "@${formatSenderHandle(resolved)}"
                sendUserNotification(
                    targetUserId = targetProfile.userId,
                    type = "FOLLOW_REQUEST",
                    senderProfile = resolved,
                    title = "New Follow Request 🤝",
                    body = "$handle sent you a chat/follow request"
                )
            }
            Result.success("PENDING")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun acceptChatRequest(request: ChatRequest): Result<String> {
        val pairId = request.id.ifBlank { pairIdFor(request.requesterId, request.receiverId) }
        if (isGuestMode || db == null) {
            guestChatRequests.value = guestChatRequests.value.map {
                if (it.id == pairId) it.copy(status = "ACCEPTED", updatedAt = Timestamp.now()) else it
            }
            val myProf = guestPublicProfile.value ?: UserPublicProfile(userId = GUEST_UID, nickname = "Dost", uniqueId = guestUniqueCode)
            val otherProf = UserPublicProfile(
                userId = request.requesterId,
                nickname = request.requesterName,
                uniqueId = request.requesterUniqueId,
                avatarIndex = request.requesterAvatarIndex
            )
            createOrGetPrivateChat(myProf, otherProf)
            return Result.success(pairId)
        }
        var path = "chat_requests/$pairId"
        return try {
            val uid = requireUserId()
            val myOwnerUid = auth.currentUser?.uid ?: uid
            val firestore = requireDb()
            require(request.receiverId == uid) { "Sirf receiver hi request accept kar sakta hai." }
            val mergedOwners = (request.ownerUids + myOwnerUid + request.requesterId).filter { it.isNotBlank() }.distinct()
            val reqRef = firestore.collection("chat_requests").document(pairId)
            val chatRef = firestore.collection("private_chats").document(pairId)
            val sortedIds = request.participantIds.ifEmpty { listOf(request.requesterId, request.receiverId).sorted() }
            val u1IsRequester = request.requesterId == sortedIds[0]
            val chatPayload = mapOf(
                "participantIds" to sortedIds,
                "ownerUids" to mergedOwners,
                "user1Id" to if (u1IsRequester) request.requesterId else request.receiverId,
                "user1Name" to if (u1IsRequester) request.requesterName else request.receiverName,
                "user1UniqueId" to if (u1IsRequester) request.requesterUniqueId else request.receiverUniqueId,
                "user1AvatarIndex" to if (u1IsRequester) request.requesterAvatarIndex else request.receiverAvatarIndex,
                "user2Id" to if (u1IsRequester) request.receiverId else request.requesterId,
                "user2Name" to if (u1IsRequester) request.receiverName else request.requesterName,
                "user2UniqueId" to if (u1IsRequester) request.receiverUniqueId else request.requesterUniqueId,
                "user2AvatarIndex" to if (u1IsRequester) request.receiverAvatarIndex else request.requesterAvatarIndex,
                "lastMessage" to "Follow Request Accepted! Ab aap chat kar sakte hain 🤝",
                "lastSenderId" to uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            path = "$pairId (transaction)"
            firestore.runTransaction { tx ->
                val reqSnap = tx.get(reqRef)
                val chatSnap = tx.get(chatRef)
                if (reqSnap.exists() && reqSnap.getString("status") == "PENDING") {
                    tx.update(
                        reqRef,
                        mapOf(
                            "status" to "ACCEPTED",
                            "ownerUids" to mergedOwners,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                if (!chatSnap.exists()) {
                    tx.set(chatRef, chatPayload)
                }
                null
            }.await()
            if (request.requesterId.isNotBlank() && request.requesterId != uid) {
                val myProfileSnap = runCatching {
                    firestore.collection("users").document(uid).get().await()
                        .toObject(UserPublicProfile::class.java)
                }.getOrNull()
                val resolved = resolveSenderProfileForNotification(myProfileSnap)
                val handle = if (resolved?.isOwnerAccount() == true) OWNER_PUBLIC_DISPLAY_NAME else "@${formatSenderHandle(resolved)}"
                sendUserNotification(
                    targetUserId = request.requesterId,
                    type = "NEW_FOLLOWER",
                    senderProfile = resolved,
                    title = "New Follower / Accepted 🎉",
                    body = "$handle accepted your follow request"
                )
            }
            Result.success(pairId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun declineOrCancelChatRequest(pairId: String): Result<Unit> {
        if (isGuestMode || db == null) {
            guestChatRequests.value = guestChatRequests.value.filter { it.id != pairId }
            return Result.success(Unit)
        }
        val path = "chat_requests/$pairId"
        return try {
            requireUserId()
            requireDb().collection("chat_requests").document(pairId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun unfollowOnly(
        pairId: String,
        targetUserId: String? = null,
        myProfile: UserPublicProfile? = null
    ): Result<Unit> {
        if (isGuestMode || db == null) {
            guestChatRequests.value = guestChatRequests.value.filter { it.id != pairId }
            return Result.success(Unit)
        }
        val path = "chat_requests/$pairId"
        return try {
            val uid = requireUserId()
            val firestore = requireDb()
            val reqRef = firestore.collection("chat_requests").document(pairId)
            val reqSnap = reqRef.get().await()
            val resolvedTargetUid = targetUserId?.takeIf { it.isNotBlank() }
                ?: run {
                    val p1 = reqSnap.getString("requesterId").orEmpty()
                    val p2 = reqSnap.getString("receiverId").orEmpty()
                    when (uid) {
                        p1 -> p2
                        p2 -> p1
                        else -> pairId.split("_").firstOrNull { it.isNotBlank() && it != uid }.orEmpty()
                    }
                }
            if (reqSnap.exists()) {
                reqRef.delete().await()
            }
            if (resolvedTargetUid.isNotBlank() && resolvedTargetUid != uid) {
                val resolved = resolveSenderProfileForNotification(myProfile)
                val handle = formatSenderHandle(resolved)
                sendUserNotification(
                    targetUserId = resolvedTargetUid,
                    type = "UNFOLLOWED",
                    senderProfile = resolved,
                    title = "Follower Update",
                    body = "@$handle unfollowed you"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun unfollowOrRemoveFriend(
        pairId: String,
        targetUserId: String? = null,
        myProfile: UserPublicProfile? = null
    ): Result<Unit> {
        if (isGuestMode || db == null) {
            guestChatRequests.value = guestChatRequests.value.filter { it.id != pairId }
            guestPrivateChats.value = guestPrivateChats.value.filter { it.id != pairId }
            val msgCopy = guestPrivateMessages.value.toMutableMap()
            msgCopy.remove(pairId)
            guestPrivateMessages.value = msgCopy
            return Result.success(Unit)
        }
        val path = "chat_requests/$pairId"
        return try {
            val uid = requireUserId()
            val firestore = requireDb()
            val reqRef = firestore.collection("chat_requests").document(pairId)
            val reqSnap = reqRef.get().await()
            val resolvedTargetUid = targetUserId?.takeIf { it.isNotBlank() }
                ?: run {
                    val p1 = reqSnap.getString("requesterId").orEmpty()
                    val p2 = reqSnap.getString("receiverId").orEmpty()
                    when (uid) {
                        p1 -> p2
                        p2 -> p1
                        else -> pairId.split("_").firstOrNull { it.isNotBlank() && it != uid }.orEmpty()
                    }
                }
            if (reqSnap.exists()) {
                reqRef.delete().await()
            }
            deletePrivateConversation(pairId)
            if (resolvedTargetUid.isNotBlank() && resolvedTargetUid != uid) {
                val resolved = resolveSenderProfileForNotification(myProfile)
                val handle = formatSenderHandle(resolved)
                sendUserNotification(
                    targetUserId = resolvedTargetUid,
                    type = "UNFOLLOWED",
                    senderProfile = resolved,
                    title = "Follower Update",
                    body = "@$handle unfollowed / disconnected"
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePrivateConversation(chatId: String): Result<Unit> {
        if (isGuestMode || db == null) {
            guestPrivateChats.value = guestPrivateChats.value.filter { it.id != chatId }
            val msgCopy = guestPrivateMessages.value.toMutableMap()
            msgCopy.remove(chatId)
            guestPrivateMessages.value = msgCopy
            return Result.success(Unit)
        }
        var path = "private_chats/$chatId"
        return try {
            val uid = requireUserId()
            val authUid = auth.currentUser?.uid ?: uid
            val firestore = requireDb()
            val msgsRef = firestore.collection("private_chats").document(chatId).collection("messages")
            val msgQuery = if (uid == authUid) {
                msgsRef.whereArrayContains("participantIds", uid)
            } else {
                msgsRef.whereArrayContains("ownerUids", authUid)
            }
            val msgDocs = runCatching { msgQuery.get().await().documents }.getOrDefault(emptyList())
            for (chunk in msgDocs.chunked(400)) {
                val batchRes = runCatching {
                    val batch = firestore.batch()
                    chunk.forEach { batch.delete(it.reference) }
                    batch.commit().await()
                }
                if (batchRes.isFailure) {
                    for (doc in chunk) {
                        runCatching { doc.reference.delete().await() }
                    }
                }
            }
            val chatRef = firestore.collection("private_chats").document(chatId)
            val chatSnap = runCatching { chatRef.get().await() }.getOrNull()
            if (chatSnap == null || chatSnap.exists()) {
                path = chatRef.path
                chatRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createOrGetPrivateChat(
        myProfile: UserPublicProfile,
        friendProfile: UserPublicProfile,
        listenerChat: Boolean = false,
        listenerId: String = "",
        listenerMood: String = "",
        initialConsentStatus: String = "pending",
        initiatorUid: String = ""
    ): Result<String> {
        if (friendProfile.userId == myProfile.userId) {
            return Result.failure(IllegalArgumentException("Aap khud ke saath private chat nahi shuru kar sakte."))
        }
        if (friendProfile.isOwnerAccount()) {
            return Result.failure(IllegalArgumentException("Official Host se baat karne ke liye Dil Se Sukoon ❤️ tab use karein."))
        }
        if (isGuestMode || db == null) {
            val sortedIds = listOf(GUEST_UID, friendProfile.userId).sorted()
            val chatId = "${sortedIds[0]}_${sortedIds[1]}"
            if (guestPrivateChats.value.none { it.id == chatId }) {
                val u1 = if (GUEST_UID == sortedIds[0]) myProfile else friendProfile
                val u2 = if (GUEST_UID == sortedIds[0]) friendProfile else myProfile
                val chat = PrivateChat(
                    id = chatId,
                    participantIds = sortedIds,
                    user1Id = u1.userId,
                    user1Name = u1.nickname,
                    user1UniqueId = u1.uniqueId,
                    user1AvatarIndex = u1.avatarIndex,
                    user2Id = u2.userId,
                    user2Name = u2.nickname,
                    user2UniqueId = u2.uniqueId,
                    user2AvatarIndex = u2.avatarIndex,
                    lastMessage = if (listenerChat) "🎧 Live Sukoon session shuru! ($listenerMood)" else "Dosti ki shuruwat! ✨",
                    lastSenderId = GUEST_UID,
                    listenerChat = listenerChat,
                    listenerId = listenerId,
                    listenerMood = listenerMood,
                    consentStatus = if (listenerChat) "interested" else initialConsentStatus.ifBlank { "pending" },
                    initiatorUid = initiatorUid.ifBlank { GUEST_UID },
                    createdAt = Timestamp.now(),
                    updatedAt = Timestamp.now()
                )
                guestPrivateChats.value = listOf(chat) + guestPrivateChats.value
            }
            return Result.success(chatId)
        }
        var path = "private_chats"
        return try {
            val uid = requireUserId()
            require(friendProfile.userId != uid) { "Aap khud ke saath private chat nahi shuru kar sakte." }
            val sortedIds = listOf(uid, friendProfile.userId).sorted()
            val chatId = "${sortedIds[0]}_${sortedIds[1]}"
            path = "private_chats/$chatId"
            val firestore = requireDb()
            val chatRef = firestore.collection("private_chats").document(chatId)
            val snap = chatRef.get().await()
            if (!snap.exists()) {
                val u1 = if (myProfile.userId == sortedIds[0]) myProfile else friendProfile
                val u2 = if (myProfile.userId == sortedIds[0]) friendProfile else myProfile
                val myOwnerUid = auth.currentUser?.uid ?: uid
                val otherOwnerUid = friendProfile.ownerUid.ifBlank {
                    runCatching {
                        firestore.collection("users").document(friendProfile.userId).get().await().getString("ownerUid")
                    }.getOrNull().orEmpty().ifBlank { friendProfile.userId }
                }
                val ownerUids = listOf(myOwnerUid, otherOwnerUid).filter { it.isNotBlank() }.distinct()
                val payload = mutableMapOf<String, Any>(
                    "participantIds" to sortedIds,
                    "ownerUids" to ownerUids,
                    "user1Id" to u1.userId,
                    "user1Name" to u1.publicDisplayName(),
                    "user1UniqueId" to u1.uniqueId,
                    "user1AvatarIndex" to u1.avatarIndex,
                    "user2Id" to u2.userId,
                    "user2Name" to u2.publicDisplayName(),
                    "user2UniqueId" to u2.uniqueId,
                    "user2AvatarIndex" to u2.avatarIndex,
                    "lastMessage" to if (listenerChat) "🎧 Live Sukoon session shuru! ($listenerMood)" else "Dosti ki shuruwat! ✨",
                    "lastSenderId" to uid,
                    "consentStatus" to if (listenerChat) "interested" else initialConsentStatus.ifBlank { "pending" },
                    "initiatorUid" to initiatorUid.ifBlank { uid },
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (listenerChat) {
                    payload["listenerChat"] = true
                    payload["listenerId"] = listenerId
                    payload["listenerMood"] = listenerMood.take(80)
                }
                chatRef.set(payload).await()
            } else if (listenerChat) {
                runCatching {
                    chatRef.update(
                        mapOf(
                            "listenerChat" to true,
                            "listenerId" to listenerId,
                            "listenerMood" to listenerMood.take(80),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePrivateMessages(chatId: String): Flow<List<PrivateMessage>> {
        if (isGuestMode || db == null) {
            return guestPrivateMessages.map { it[chatId].orEmpty() }
        }
        return flow {
            val uid = requireUserId()
            val authUid = auth.currentUser?.uid ?: uid
            val path = "private_chats/$chatId/messages"
            val msgCol = requireDb().collection("private_chats").document(chatId).collection("messages")
            val baseQuery = if (uid == authUid) {
                msgCol.whereArrayContains("participantIds", uid)
            } else {
                msgCol.whereArrayContains("ownerUids", authUid)
            }
            val pageState = privateChatPagination.computeIfAbsent(chatId) { PrivateChatPaginationState() }
            pageState.reset()

            val firstPageFlow = callbackFlow {
                val worker = Dispatchers.IO.limitedParallelism(1)
                var currentRegistration: ListenerRegistration? = null

                fun attachListener(orderedByCreatedAt: Boolean) {
                    currentRegistration?.remove()
                    val query = if (orderedByCreatedAt) {
                        baseQuery.orderBy("createdAt", Query.Direction.DESCENDING).limit(PAGINATION_PAGE_SIZE)
                    } else {
                        baseQuery.limit(PAGINATION_PAGE_SIZE)
                    }
                    // Render cached chat & call history messages immediately on Dispatchers.IO
                    launch(worker) {
                        val cachedSnap = runCatching { query.get(Source.CACHE).await() }.getOrNull()
                        if (cachedSnap != null && !cachedSnap.isEmpty) {
                            val docs = cachedSnap.documents
                            if (pageState.lastVisibleDoc == null && docs.isNotEmpty()) {
                                pageState.lastVisibleDoc = docs.lastOrNull()
                                pageState.hasMore = docs.size >= PAGINATION_PAGE_SIZE.toInt()
                            }
                            val parsed = cachedSnap.toObjects(
                                PrivateMessage::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                            if (parsed.isNotEmpty()) {
                                trySend(parsed)
                            }
                        }
                    }
                    currentRegistration = query.addSnapshotListener(MetadataChanges.INCLUDE) { snap, error ->
                        if (error != null) {
                            if (orderedByCreatedAt && error.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                                Log.w(REPO_TAG, "Private messages index missing; falling back to limit(15) without orderBy")
                                pageState.useCreatedAtDescOrder = false
                                pageState.lastVisibleDoc = null
                                pageState.hasMore = true
                                attachListener(orderedByCreatedAt = false)
                                return@addSnapshotListener
                            }
                            close(error)
                            return@addSnapshotListener
                        }
                        if (snap == null) return@addSnapshotListener
                        val isFromCache = snap.metadata.isFromCache
                        launch(worker) {
                            val docs = snap.documents
                            val parsed = snap.toObjects(
                                PrivateMessage::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )
                            if (!isFromCache) {
                                if (docs.isNotEmpty()) {
                                    pageState.lastVisibleDoc = docs.lastOrNull()
                                    pageState.hasMore = docs.size >= PAGINATION_PAGE_SIZE.toInt()
                                } else {
                                    pageState.hasMore = false
                                }
                                trySend(parsed)
                            } else if (parsed.isNotEmpty()) {
                                if (pageState.lastVisibleDoc == null && docs.isNotEmpty()) {
                                    pageState.lastVisibleDoc = docs.lastOrNull()
                                    pageState.hasMore = docs.size >= PAGINATION_PAGE_SIZE.toInt()
                                }
                                trySend(parsed)
                            }
                        }
                    }
                }

                attachListener(orderedByCreatedAt = true)
                awaitClose { currentRegistration?.remove() }
            }.flowOn(Dispatchers.IO)

            emitAll(
                combine(firstPageFlow, pageState.extraMessages) { firstPage, extraPage ->
                    val byId = LinkedHashMap<String, PrivateMessage>(extraPage.size + firstPage.size)
                    extraPage.forEach { msg ->
                        if (msg.id.isNotBlank()) byId[msg.id] = msg
                    }
                    firstPage.forEach { msg ->
                        if (msg.id.isNotBlank()) byId[msg.id] = msg
                    }
                    byId.values
                        .filter { uid in it.participantIds }
                        .sortedBy { it.effectiveTimestampMs().takeIf { ms -> ms > 0L } ?: Long.MAX_VALUE }
                }
                    .flowOn(Dispatchers.Default)
                    .handleStreamErrors(OperationType.LIST, path, uid)
            )
        }
    }

    suspend fun loadMorePrivateMessages(chatId: String): Boolean {
        if (isGuestMode || db == null || chatId.isBlank()) return false
        val pageState = privateChatPagination[chatId] ?: return false
        if (!pageState.hasMore) return false
        val cursor = pageState.lastVisibleDoc ?: return false
        if (!pageState.isLoadingMore.compareAndSet(false, true)) return false
        return try {
            val uid = effectiveUidOrNull() ?: return false
            val authUid = auth.currentUser?.uid ?: uid
            val msgCol = requireDb().collection("private_chats").document(chatId).collection("messages")
            val baseQuery = if (uid == authUid) {
                msgCol.whereArrayContains("participantIds", uid)
            } else {
                msgCol.whereArrayContains("ownerUids", authUid)
            }
            val query = if (pageState.useCreatedAtDescOrder) {
                baseQuery.orderBy("createdAt", Query.Direction.DESCENDING)
                    .startAfter(cursor)
                    .limit(PAGINATION_PAGE_SIZE)
            } else {
                baseQuery.startAfter(cursor)
                    .limit(PAGINATION_PAGE_SIZE)
            }
            val snap = query.get().await()
            val docs = snap.documents
            pageState.lastVisibleDoc = docs.lastOrNull()
            pageState.hasMore = docs.size >= PAGINATION_PAGE_SIZE.toInt()
            if (docs.isNotEmpty()) {
                val parsed = withContext(Dispatchers.Default) {
                    snap.toObjects(
                        PrivateMessage::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.id.isNotBlank() && uid in it.participantIds }
                }
                if (parsed.isNotEmpty()) {
                    val existing = pageState.extraMessages.value
                    val merged = LinkedHashMap<String, PrivateMessage>(existing.size + parsed.size)
                    existing.forEach { if (it.id.isNotBlank()) merged[it.id] = it }
                    parsed.forEach { merged[it.id] = it }
                    pageState.extraMessages.value = merged.values.toList()
                }
            }
            docs.isNotEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "loadMorePrivateMessages failed for $chatId: ${e.message}")
            false
        } finally {
            pageState.isLoadingMore.set(false)
        }
    }

    suspend fun sendPrivateMessage(
        chatId: String,
        participantIds: List<String>,
        myProfile: UserPublicProfile,
        rawText: String,
        messageId: String = UUID.randomUUID().toString(),
        audioBase64: String? = null,
        durationSec: Long = 0L,
        messageType: String = if (!audioBase64.isNullOrBlank()) "voice" else "text",
        storyId: String? = null,
        storyPreviewCaption: String? = null,
        storyThumbnailBase64: String? = null,
        mediaUrl: String? = null,
        replyToText: String = "",
        replyToSenderName: String = ""
    ): Result<Unit> {
        val cleanReplyText = replyToText.trim().take(300)
        val cleanReplySender = replyToSenderName.trim().take(60)
        val isVoice = !audioBase64.isNullOrBlank()
        val safeDuration = durationSec.coerceIn(0L, VOICE_MAX_SECONDS.toLong())
        val cleanMediaUrl = mediaUrl?.trim()?.takeIf {
            it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
        }
        val trimmed = when {
            isVoice -> rawText.trim().ifEmpty { "🎤 Voice message (${formatAudioDuration(safeDuration)})" }
            cleanMediaUrl != null -> rawText.trim().ifEmpty {
                if (messageType == "video") "🎥 Video" else "📸 Photo"
            }
            else -> rawText.trim()
        }
        val cleanType = when {
            isVoice -> "voice"
            messageType == "image" -> "image"
            messageType == "video" -> "video"
            messageType == "call_log" -> "call_log"
            messageType == "heartbeat" -> "heartbeat"
            messageType == "gesture" -> "gesture"
            messageType == "story_reaction" -> "story_reaction"
            else -> "text"
        }
        val cleanStoryId = storyId?.trim()?.takeIf { it.isNotBlank() }?.take(128)
        val cleanStoryCaption = storyPreviewCaption?.trim()?.takeIf { it.isNotBlank() }?.take(240)
        val cleanStoryThumb = storyThumbnailBase64?.takeIf { it.isNotBlank() && it.length <= 160_000 }
            ?: cleanMediaUrl?.take(160_000)
        val nowMs = System.currentTimeMillis()
        if (isVoice) {
            if (audioBase64!!.length > VOICE_MAX_BASE64_LEN) {
                return Result.failure(IllegalArgumentException("Voice note bahut badi hai (max $VOICE_MAX_SECONDS sec)."))
            }
            if (durationSec !in 1L..VOICE_MAX_SECONDS.toLong()) {
                return Result.failure(IllegalArgumentException("Voice message 1 se $VOICE_MAX_SECONDS seconds ke beech hona chahiye."))
            }
        } else {
            if (trimmed.isEmpty() || trimmed.length > 1000) {
                return Result.failure(IllegalArgumentException("Message 1 se 1000 characters ke beech hona chahiye."))
            }
            if (ProfanityFilter.containsProfanity(trimmed)) {
                return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."))
            }
        }
        if (isGuestMode || db == null) {
            val req = guestChatRequests.value.firstOrNull { it.id == chatId }
            if (cleanType != "story_reaction" && req != null && req.status != "ACCEPTED") {
                return Result.failure(IllegalStateException("Private message bhejne ke liye pehle Follow / Chat Request accept hona zaroori hai."))
            }
            val newMsg = PrivateMessage(
                id = messageId,
                chatId = chatId,
                participantIds = participantIds,
                senderId = GUEST_UID,
                senderName = myProfile.publicDisplayName(),
                text = trimmed,
                audioBase64 = audioBase64,
                durationSec = if (isVoice) safeDuration else 0L,
                timestamp = nowMs,
                isSeen = false,
                seenAt = 0L,
                reaction = "",
                messageType = cleanType,
                mediaUrl = cleanMediaUrl,
                storyId = cleanStoryId,
                storyPreviewCaption = cleanStoryCaption,
                storyThumbnailBase64 = cleanStoryThumb,
                replyToText = cleanReplyText,
                replyToSenderName = cleanReplySender,
                createdAt = Timestamp.now()
            )
            val mapCopy = guestPrivateMessages.value.toMutableMap()
            mapCopy[chatId] = mapCopy[chatId].orEmpty() + newMsg
            guestPrivateMessages.value = mapCopy
            guestPrivateChats.value = guestPrivateChats.value.map { chat ->
                if (chat.id == chatId) {
                    chat.copy(lastMessage = trimmed, lastSenderId = GUEST_UID, updatedAt = Timestamp.now())
                } else chat
            }
            return Result.success(Unit)
        }
        var path = "private_chats/$chatId/messages"
        return try {
            val uid = requireUserId()
            val firestore = requireDb()
            val chatSnap = firestore.collection("private_chats").document(chatId).get().await()
            val consent = chatSnap.getString("consentStatus").orEmpty()
            val chatInitiator = chatSnap.getString("initiatorUid").orEmpty()
            if (consent == "not_interested" && chatInitiator.isNotBlank() && uid == chatInitiator) {
                return Result.failure(IllegalStateException("Is chat mein aage message band hain"))
            }
            val chatOwnerUids = (chatSnap.get("ownerUids") as? List<*>)?.filterIsInstance<String>().orEmpty()
            val chatParticipants = (chatSnap.get("participantIds") as? List<*>)?.filterIsInstance<String>().orEmpty()
            val safeParticipantIds = chatParticipants.ifEmpty { participantIds }
            val myOwnerUid = auth.currentUser?.uid ?: uid
            val ownerUids = (chatOwnerUids + myOwnerUid + safeParticipantIds).filter { it.isNotBlank() }.distinct()
            val msgRef = firestore.collection("private_chats").document(chatId).collection("messages").document(messageId)
            path = msgRef.path
            val msgPayload = mutableMapOf<String, Any>(
                "chatId" to chatId,
                "participantIds" to safeParticipantIds,
                "ownerUids" to ownerUids,
                "senderId" to uid,
                "senderName" to myProfile.publicDisplayName(),
                "text" to trimmed,
                "timestamp" to nowMs,
                "isSeen" to false,
                "seenAt" to 0L,
                "reaction" to "",
                "messageType" to cleanType,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (isVoice) {
                msgPayload["audioBase64"] = audioBase64!!
                msgPayload["durationSec"] = safeDuration
            }
            if (cleanMediaUrl != null) {
                msgPayload["mediaUrl"] = cleanMediaUrl
            }
            if (cleanType == "story_reaction" || cleanType == "image" || cleanType == "video") {
                val resolvedStoryId = cleanStoryId ?: if (cleanType == "video") "direct_snap_video" else if (cleanMediaUrl != null) "direct_snap" else null
                if (resolvedStoryId != null) msgPayload["storyId"] = resolvedStoryId
                if (cleanStoryCaption != null) msgPayload["storyPreviewCaption"] = cleanStoryCaption
                if (cleanStoryThumb != null) msgPayload["storyThumbnailBase64"] = cleanStoryThumb
            }
            if (cleanType == "call_log") {
                msgPayload["callType"] = storyId.orEmpty().ifBlank { "audio" }
                msgPayload["callerId"] = replyToText.orEmpty()
                msgPayload["receiverId"] = replyToSenderName.orEmpty()
                msgPayload["callStatus"] = storyThumbnailBase64.orEmpty().ifBlank { "calling" }
            }
            if (cleanReplyText.isNotBlank() && cleanType != "call_log") {
                msgPayload["replyToText"] = cleanReplyText
                msgPayload["replyToSenderName"] = cleanReplySender
            }
            try {
                msgRef.set(msgPayload).await()
            } catch (permErr: FirebaseFirestoreException) {
                if (permErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED && cleanMediaUrl != null) {
                    val ruleSafePayload = mutableMapOf<String, Any>(
                        "chatId" to chatId,
                        "participantIds" to safeParticipantIds,
                        "ownerUids" to ownerUids,
                        "senderId" to uid,
                        "senderName" to myProfile.publicDisplayName(),
                        "text" to trimmed,
                        "timestamp" to nowMs,
                        "isSeen" to false,
                        "seenAt" to 0L,
                        "reaction" to "",
                        "messageType" to "story_reaction",
                        "storyId" to (cleanStoryId ?: if (cleanType == "video") "direct_snap_video" else "direct_snap"),
                        "storyPreviewCaption" to (cleanStoryCaption ?: trimmed.take(240)),
                        "storyThumbnailBase64" to cleanMediaUrl.take(160_000),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                    if (cleanReplyText.isNotBlank()) {
                        ruleSafePayload["replyToText"] = cleanReplyText
                        ruleSafePayload["replyToSenderName"] = cleanReplySender
                    }
                    msgRef.set(ruleSafePayload).await()
                } else {
                    throw permErr
                }
            }

            firestore.collection("private_chats").document(chatId).update(
                mapOf(
                    "lastMessage" to trimmed,
                    "lastSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            // Ordinary 1-on-1 chat messages & story reactions stay inside Meri Chats.
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateChatConsentStatus(
        chatId: String,
        consentStatus: String
    ): Result<Unit> {
        val cleanStatus = consentStatus.trim().lowercase()
        if (cleanStatus != "interested" && cleanStatus != "not_interested") {
            return Result.failure(IllegalArgumentException("Invalid consent status"))
        }
        if (isGuestMode || db == null) {
            guestPrivateChats.value = guestPrivateChats.value.map { chat ->
                if (chat.id == chatId) chat.copy(consentStatus = cleanStatus, updatedAt = Timestamp.now()) else chat
            }
            return Result.success(Unit)
        }
        val path = "private_chats/$chatId"
        return try {
            requireDb().collection("private_chats").document(chatId).update(
                mapOf(
                    "consentStatus" to cleanStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markPrivateMessagesSeen(chatId: String, messageIds: List<String>): Result<Unit> {
        val cleanIds = messageIds.filter { it.isNotBlank() }.distinct()
        if (chatId.isBlank() || cleanIds.isEmpty()) return Result.success(Unit)
        val nowMs = System.currentTimeMillis()
        if (isGuestMode || db == null) {
            val mapCopy = guestPrivateMessages.value.toMutableMap()
            mapCopy[chatId] = mapCopy[chatId].orEmpty().map { msg ->
                if (msg.id in cleanIds && !msg.isSeen) msg.copy(isSeen = true, seenAt = nowMs) else msg
            }
            guestPrivateMessages.value = mapCopy
            return Result.success(Unit)
        }
        val path = "private_chats/$chatId/messages"
        return try {
            requireUserId()
            val firestore = requireDb()
            cleanIds.chunked(400).forEach { chunk ->
                val batch = firestore.batch()
                val colRef = firestore.collection("private_chats").document(chatId).collection("messages")
                chunk.forEach { msgId ->
                    batch.update(
                        colRef.document(msgId),
                        mapOf(
                            "isSeen" to true,
                            "seenAt" to nowMs
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "markPrivateMessagesSeen warning ($path): ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun updatePreferredAppLanguage(languageCode: String): Result<Unit> {
        val cleanLang = languageCode.trim().take(40).ifBlank { "Hindi" }
        if (isGuestMode || db == null) {
            guestPublicProfile.value = guestPublicProfile.value?.copy(
                preferredAppLanguage = cleanLang,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        val uid = requireUserId()
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "preferredAppLanguage" to cleanLang,
                    "selectedLanguage" to cleanLang,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "Failed to save preferredAppLanguage to Firestore", e)
            Result.failure(e)
        }
    }

    suspend fun updateUserLiveMood(
        mood: String,
        chatId: String? = null,
        moodEmoji: String = "",
        moodText: String = ""
    ): Result<Unit> {
        val cleanEmoji = moodEmoji.trim().take(16)
        val cleanText = moodText.trim().take(50)
        val combinedFromParts = listOf(cleanEmoji, cleanText).filter { it.isNotBlank() }.joinToString(" ")
        val cleanMood = mood.trim().ifBlank { combinedFromParts }.take(80).ifBlank { "🌿 Sukoon" }
        val resolvedEmoji = cleanEmoji.ifBlank {
            val firstToken = cleanMood.substringBefore(" ").trim()
            if (firstToken.isNotEmpty() && !firstToken[0].isLetterOrDigit()) firstToken.take(16) else "✨"
        }
        val resolvedText = cleanText.ifBlank {
            val remainder = if (cleanMood.contains(" ")) cleanMood.substringAfter(" ").trim() else ""
            remainder.ifBlank { if (resolvedEmoji == cleanMood) "Mood" else cleanMood }.take(50)
        }
        val nowMs = System.currentTimeMillis()
        if (isGuestMode || db == null) {
            guestPublicProfile.value = guestPublicProfile.value?.copy(
                liveMood = cleanMood,
                updatedAt = Timestamp.now()
            )
            if (!chatId.isNullOrBlank()) {
                guestPrivateChats.value = guestPrivateChats.value.map { chat ->
                    if (chat.id == chatId) {
                        chat.copy(
                            lastMoodEmoji = resolvedEmoji,
                            lastMoodText = resolvedText,
                            lastMoodAt = nowMs,
                            moodFromUid = GUEST_UID,
                            updatedAt = Timestamp.now()
                        )
                    } else chat
                }
            }
            return Result.success(Unit)
        }
        val uid = requireUserId()
        val path = "users/$uid"
        return try {
            val firestore = requireDb()
            firestore.collection("users").document(uid).update(
                mapOf(
                    "liveMood" to cleanMood,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            if (!chatId.isNullOrBlank()) {
                runCatching {
                    firestore.collection("private_chats").document(chatId).update(
                        mapOf(
                            "lastMoodEmoji" to resolvedEmoji,
                            "lastMoodText" to resolvedText,
                            "lastMoodAt" to nowMs,
                            "moodFromUid" to uid,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun sendHeartbeatTouch(
        chatId: String,
        participantIds: List<String>,
        myProfile: UserPublicProfile,
        messageId: String = UUID.randomUUID().toString()
    ): Result<Unit> = sendChatGesture(
        chatId = chatId,
        participantIds = participantIds,
        myProfile = myProfile,
        gesture = CHAT_GESTURE_OPTIONS.first(),
        messageId = messageId
    )

    suspend fun sendChatGesture(
        chatId: String,
        participantIds: List<String>,
        myProfile: UserPublicProfile,
        gesture: ChatGestureOption,
        messageId: String = UUID.randomUUID().toString()
    ): Result<Unit> {
        val nowMs = System.currentTimeMillis()
        val msgType = if (gesture.id == "heartbeat") "heartbeat" else "gesture"
        if (isGuestMode || db == null) {
            guestPrivateChats.value = guestPrivateChats.value.map { chat ->
                if (chat.id == chatId) {
                    chat.copy(
                        lastHeartbeatAt = nowMs,
                        heartbeatFromUid = GUEST_UID,
                        lastGestureEmoji = gesture.emoji,
                        lastGestureLabel = gesture.label,
                        lastGestureAt = nowMs,
                        gestureFromUid = GUEST_UID,
                        lastMessage = gesture.messageText,
                        lastSenderId = GUEST_UID,
                        updatedAt = Timestamp.now()
                    )
                } else chat
            }
            return sendPrivateMessage(
                chatId = chatId,
                participantIds = participantIds,
                myProfile = myProfile,
                rawText = gesture.messageText,
                messageId = messageId,
                messageType = msgType
            )
        }
        val path = "private_chats/$chatId"
        return try {
            val uid = requireUserId()
            val firestore = requireDb()
            firestore.collection("private_chats").document(chatId).update(
                mapOf(
                    "lastHeartbeatAt" to nowMs,
                    "heartbeatFromUid" to uid,
                    "lastGestureEmoji" to gesture.emoji.take(16),
                    "lastGestureLabel" to gesture.label.take(40),
                    "lastGestureAt" to nowMs,
                    "gestureFromUid" to uid,
                    "lastMessage" to gesture.messageText,
                    "lastSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            sendPrivateMessage(
                chatId = chatId,
                participantIds = participantIds,
                myProfile = myProfile,
                rawText = gesture.messageText,
                messageId = messageId,
                messageType = msgType
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun togglePrivateMessageReaction(
        chatId: String,
        messageId: String,
        reactionEmoji: String
    ): Result<Unit> {
        if (chatId.isBlank() || messageId.isBlank()) return Result.success(Unit)
        val cleanReaction = reactionEmoji.trim().take(16)
        if (isGuestMode || db == null) {
            val mapCopy = guestPrivateMessages.value.toMutableMap()
            mapCopy[chatId] = mapCopy[chatId].orEmpty().map { msg ->
                if (msg.id == messageId) msg.copy(reaction = cleanReaction) else msg
            }
            guestPrivateMessages.value = mapCopy
            return Result.success(Unit)
        }
        val path = "private_chats/$chatId/messages/$messageId"
        return try {
            requireUserId()
            requireDb().collection("private_chats").document(chatId)
                .collection("messages").document(messageId)
                .update("reaction", cleanReaction)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun parseHostChatThreadSafe(doc: DocumentSnapshot): HostChatThread? {
        return try {
            val parsed = doc.toObject(HostChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (parsed != null) {
                parsed.copy(id = doc.id, userId = parsed.userId.ifBlank { doc.id })
            } else null
        } catch (e: Exception) {
            try {
                val data = doc.data ?: return null
                HostChatThread(
                    id = doc.id,
                    userId = (data["userId"] as? String)?.ifBlank { doc.id } ?: doc.id,
                    userName = (data["userName"] as? String) ?: "Dost",
                    userUniqueId = (data["userUniqueId"] as? String) ?: "",
                    userAvatarIndex = (data["userAvatarIndex"] as? Number)?.toLong() ?: 0L,
                    mode = (data["mode"] as? String) ?: "AI",
                    aiStyle = (data["aiStyle"] as? String) ?: "Dil Se Sukoon",
                    lastMessage = (data["lastMessage"] as? String) ?: "",
                    lastMessageBy = (data["lastMessageBy"] as? String) ?: "USER",
                    lastUserMessageAt = doc.getTimestamp("lastUserMessageAt"),
                    lastReplyAt = doc.getTimestamp("lastReplyAt"),
                    unreadForOwner = (data["unreadForOwner"] as? Number)?.toLong() ?: 0L,
                    escalatedFromListener = (data["escalatedFromListener"] as? Boolean) ?: false,
                    createdAt = doc.getTimestamp("createdAt"),
                    updatedAt = doc.getTimestamp("updatedAt")
                )
            } catch (e2: Exception) {
                Log.w(REPO_TAG, "Failed to parse host thread ${doc.id}", e2)
                null
            }
        }
    }

    private fun parseHostChatMessageSafe(doc: DocumentSnapshot): HostChatMessage? {
        return try {
            val parsed = doc.toObject(HostChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            if (parsed != null) {
                parsed.copy(id = doc.id)
            } else null
        } catch (e: Exception) {
            try {
                val data = doc.data ?: return null
                HostChatMessage(
                    id = doc.id,
                    userId = (data["userId"] as? String) ?: "",
                    senderId = (data["senderId"] as? String) ?: "",
                    senderName = (data["senderName"] as? String) ?: "",
                    senderRole = (data["senderRole"] as? String) ?: "USER",
                    style = data["style"] as? String,
                    text = (data["text"] as? String) ?: "",
                    audioBase64 = data["audioBase64"] as? String,
                    durationSec = (data["durationSec"] as? Number)?.toLong() ?: 0L,
                    createdAt = doc.getTimestamp("createdAt")
                )
            } catch (e2: Exception) {
                Log.w(REPO_TAG, "Failed to parse host message ${doc.id}", e2)
                null
            }
        }
    }

    fun observeHostThread(targetUserId: String): Flow<HostChatThread?> {
        if (db == null) return guestHostThread
        return flow {
            val firestoreFlow = requireDb().collection("host_chats").document(targetUserId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else parseHostChatThreadSafe(snap)
                }
                .catch { err ->
                    Log.w(REPO_TAG, "observeHostThread error: ${err.message}", err)
                    if (isGuestMode) emitAll(guestHostThread) else emit(null)
                }
            emitAll(firestoreFlow)
        }
    }

    fun observeHostMessages(targetUserId: String): Flow<List<HostChatMessage>> {
        if (db == null) return guestHostMessages
        return flow {
            val firestoreFlow = requireDb().collection("host_chats").document(targetUserId).collection("messages")
                .limit(100)
                .snapshots()
                .map { snap ->
                    val msgs = snap.documents.mapNotNull { doc ->
                        parseHostChatMessageSafe(doc)
                    }.sortedBy { msg ->
                        msg.createdAt?.toDate()?.time ?: 0L
                    }
                    if (isGuestMode && msgs.isNotEmpty()) {
                        guestHostMessages.value = msgs
                        guestStore?.saveCachedHostMessages(msgs)
                    }
                    msgs
                }
                .flowOn(Dispatchers.Default)
                .catch { err ->
                    Log.w(REPO_TAG, "observeHostMessages error: ${err.message}", err)
                    if (isGuestMode) {
                        emitAll(guestHostMessages)
                    } else {
                        emit(emptyList())
                    }
                }
            emitAll(firestoreFlow)
        }
    }

    fun observeAllHostThreads(): Flow<List<HostChatThread>> {
        if (isGuestMode || db == null) return flowOf(emptyList())
        return flow {
            val firestoreFlow = requireDb().collection("host_chats")
                .snapshots()
                .map { snap ->
                    snap.documents.mapNotNull { doc ->
                        parseHostChatThreadSafe(doc)
                    }.sortedByDescending { thread ->
                        thread.updatedAt?.toDate()?.time
                            ?: thread.lastUserMessageAt?.toDate()?.time
                            ?: thread.createdAt?.toDate()?.time
                            ?: 0L
                    }
                }
                .flowOn(Dispatchers.Default)
                .catch { err ->
                    Log.w(REPO_TAG, "observeAllHostThreads error: ${err.message}", err)
                    emit(emptyList())
                }
            emitAll(firestoreFlow)
        }
    }

    suspend fun sendUserHostMessage(
        myProfile: UserPublicProfile,
        style: String,
        rawText: String,
        messageId: String = UUID.randomUUID().toString(),
        audioBase64: String? = null,
        durationSec: Long = 0L
    ): Result<String> {
        val isVoice = !audioBase64.isNullOrBlank()
        val safeDuration = durationSec.coerceIn(0L, VOICE_MAX_SECONDS.toLong())
        if (isVoice && audioBase64!!.length > VOICE_MAX_BASE64_LEN) {
            return Result.failure(IllegalArgumentException("Voice note size limit ($VOICE_MAX_SECONDS seconds) se zyada hai."))
        }
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || trimmed.length > 2000) {
            return Result.failure(IllegalArgumentException("Message 1 se 2000 characters ke beech hona chahiye."))
        }
        if (!isVoice && ProfanityFilter.containsProfanity(trimmed)) {
            return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."))
        }
        val uid = requireUserId()
        if (isGuestMode) {
            guestStore?.markPendingMigration()
            guestHostThread.value = HostChatThread(
                id = uid,
                userId = uid,
                userName = myProfile.nickname.ifBlank { "Dost" },
                userUniqueId = myProfile.uniqueId,
                userAvatarIndex = myProfile.avatarIndex,
                mode = guestHostThread.value?.mode ?: "AI",
                aiStyle = style,
                lastMessage = trimmed,
                lastMessageBy = "USER",
                lastUserMessageAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            val msg = HostChatMessage(
                id = messageId,
                userId = uid,
                senderId = uid,
                senderName = myProfile.nickname.ifBlank { "Dost" },
                senderRole = "USER",
                style = style,
                text = trimmed,
                audioBase64 = if (isVoice) audioBase64 else null,
                durationSec = if (isVoice) safeDuration else 0L,
                createdAt = Timestamp.now()
            )
            val updated = guestHostMessages.value + msg
            guestHostMessages.value = updated
            guestStore?.saveCachedHostMessages(updated)
        }
        if (db == null) {
            return if (isGuestMode) Result.success("AI") else Result.failure(IllegalStateException("Firestore unavailable."))
        }
        var path = "host_chats"
        return try {
            val firestore = requireDb()
            val threadRef = firestore.collection("host_chats").document(uid)
            path = threadRef.path
            val threadSnap = threadRef.get().await()
            val activeMode: String

            if (!threadSnap.exists()) {
                activeMode = "AI"
                threadRef.set(
                    mapOf(
                        "userId" to uid,
                        "userName" to myProfile.nickname.ifBlank { "Dost" },
                        "userUniqueId" to myProfile.uniqueId,
                        "userAvatarIndex" to myProfile.avatarIndex,
                        "mode" to "AI",
                        "aiStyle" to style,
                        "lastMessage" to trimmed,
                        "lastMessageBy" to "USER",
                        "lastUserMessageAt" to FieldValue.serverTimestamp(),
                        "unreadForOwner" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                activeMode = threadSnap.getString("mode") ?: "AI"
                threadRef.update(
                    mapOf(
                        "userName" to myProfile.nickname.ifBlank { "Dost" },
                        "userUniqueId" to myProfile.uniqueId,
                        "userAvatarIndex" to myProfile.avatarIndex,
                        "aiStyle" to style,
                        "lastMessage" to trimmed,
                        "lastMessageBy" to "USER",
                        "lastUserMessageAt" to FieldValue.serverTimestamp(),
                        "unreadForOwner" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val msgRef = threadRef.collection("messages").document(messageId)
            path = msgRef.path
            val msgPayload = mutableMapOf<String, Any>(
                "userId" to uid,
                "senderId" to uid,
                "senderName" to myProfile.nickname.ifBlank { "Dost" },
                "senderRole" to "USER",
                "style" to style,
                "text" to trimmed,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (isVoice) {
                msgPayload["audioBase64"] = audioBase64!!
                msgPayload["durationSec"] = safeDuration
            }
            msgRef.set(msgPayload).await()

            Result.success(activeMode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isGuestMode) {
                Log.w(REPO_TAG, "Guest host_chats Firestore write fallback: ${e.message}")
                Result.success("AI")
            } else {
                handleFirestoreError(e, OperationType.WRITE, path)
                Result.failure(e)
            }
        }
    }

    suspend fun saveAiHostReply(
        userId: String,
        style: String,
        replyText: String,
        messageId: String = UUID.randomUUID().toString()
    ): Result<Unit> {
        val trimmed = replyText.trim().take(2000)
        if (trimmed.isEmpty()) return Result.success(Unit)
        val effectiveUid = if (isGuestMode) guestId else userId
        if (isGuestMode) {
            val msg = HostChatMessage(
                id = messageId,
                userId = effectiveUid,
                senderId = "saathi",
                senderName = "Dil Se Sukoon",
                senderRole = "AI",
                style = style,
                text = trimmed,
                createdAt = Timestamp.now()
            )
            val updated = guestHostMessages.value + msg
            guestHostMessages.value = updated
            guestStore?.saveCachedHostMessages(updated)
            guestHostThread.value = guestHostThread.value?.copy(
                lastMessage = trimmed,
                lastMessageBy = "AI",
                lastReplyAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
        }
        if (db == null) {
            return if (isGuestMode) Result.success(Unit) else Result.failure(IllegalStateException("Firestore unavailable."))
        }
        var path = "host_chats/$effectiveUid/messages"
        return try {
            requireUserId()
            val threadRef = requireDb().collection("host_chats").document(effectiveUid)
            val msgRef = threadRef.collection("messages").document(messageId)
            path = msgRef.path
            msgRef.set(
                mapOf(
                    "userId" to effectiveUid,
                    "senderId" to "saathi",
                    "senderName" to "Dil Se Sukoon",
                    "senderRole" to "AI",
                    "style" to style,
                    "text" to trimmed,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            threadRef.update(
                mapOf(
                    "lastMessage" to trimmed,
                    "lastMessageBy" to "AI",
                    "lastReplyAt" to FieldValue.serverTimestamp(),
                    "unreadForOwner" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isGuestMode) {
                Log.w(REPO_TAG, "Guest AI reply Firestore write fallback: ${e.message}")
                Result.success(Unit)
            } else {
                handleFirestoreError(e, OperationType.CREATE, path)
                Result.failure(e)
            }
        }
    }

    suspend fun getHostChatModeOrDefault(targetUserId: String): String {
        if (isGuestMode || db == null || targetUserId.isBlank()) return "AI"
        return runCatching {
            val snap = requireDb().collection("host_chats").document(targetUserId).get().await()
            snap.getString("mode")?.takeIf { it == "AI" || it == "HUMAN" } ?: "AI"
        }.getOrDefault("AI")
    }

    suspend fun setHostMode(targetUserId: String, mode: String): Result<Unit> {
        if (isGuestMode || db == null) return Result.success(Unit)
        val path = "host_chats/$targetUserId"
        return try {
            requireUserId()
            require(mode == "AI" || mode == "HUMAN") { "Invalid mode" }
            val threadRef = requireDb().collection("host_chats").document(targetUserId)
            val threadSnap = runCatching { threadRef.get().await() }.getOrNull()
            if (threadSnap == null || !threadSnap.exists()) {
                threadRef.set(
                    mapOf(
                        "userId" to targetUserId,
                        "userName" to "Dost",
                        "userUniqueId" to "",
                        "userAvatarIndex" to 0L,
                        "mode" to mode,
                        "aiStyle" to "Dil Se Sukoon",
                        "lastMessage" to "",
                        "lastMessageBy" to "AI",
                        "unreadForOwner" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                threadRef.update(
                    mapOf(
                        "mode" to mode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHostMessage(userId: String, messageId: String): Result<Unit> {
        val effectiveUid = if (isGuestMode) guestId else userId
        if (isGuestMode) {
            val updated = guestHostMessages.value.filter { it.id != messageId }
            guestHostMessages.value = updated
            guestStore?.saveCachedHostMessages(updated)
        }
        if (db == null) return Result.success(Unit)
        return try {
            requireDb().collection("host_chats").document(effectiveUid).collection("messages").document(messageId).delete().await()
            Result.success(Unit)
        } catch (e: Exception) {
            if (isGuestMode) Result.success(Unit) else Result.failure(e)
        }
    }

    suspend fun deleteHostConversation(userId: String): Result<Unit> {
        val effectiveUid = if (isGuestMode) guestId else userId
        if (isGuestMode) {
            guestHostMessages.value = emptyList()
            guestHostThread.value = null
            guestStore?.saveCachedHostMessages(emptyList())
        }
        if (db == null) return Result.success(Unit)
        var path = "host_chats/$effectiveUid"
        return try {
            requireUserId()
            val firestore = requireDb()
            val msgsRef = firestore.collection("host_chats").document(effectiveUid).collection("messages")
            val snaps = msgsRef.get().await()
            for (doc in snaps.documents) {
                path = doc.reference.path
                doc.reference.delete().await()
            }
            val threadRef = firestore.collection("host_chats").document(effectiveUid)
            if (threadRef.get().await().exists()) {
                path = threadRef.path
                threadRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isGuestMode) {
                Log.w(REPO_TAG, "Guest deleteHostConversation warning: ${e.message}")
                Result.success(Unit)
            } else {
                handleFirestoreError(e, OperationType.DELETE, path)
                Result.failure(e)
            }
        }
    }

    suspend fun sendOwnerHostReply(targetUserId: String, rawText: String): Result<Unit> {
        if (isGuestMode || db == null) return Result.success(Unit)
        var path = "host_chats/$targetUserId/messages"
        return try {
            val uid = requireUserId()
            val trimmed = rawText.trim()
            require(trimmed.isNotEmpty() && trimmed.length <= 2000) { "Reply cannot be empty." }
            val threadRef = requireDb().collection("host_chats").document(targetUserId)
            val msgRef = threadRef.collection("messages").document()
            path = msgRef.path
            msgRef.set(
                mapOf(
                    "userId" to targetUserId,
                    "senderId" to uid,
                    "senderName" to "Dil Se Sukoon (Owner)",
                    "senderRole" to "OWNER",
                    "text" to trimmed,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val threadSnap = runCatching { threadRef.get().await() }.getOrNull()
            if (threadSnap == null || !threadSnap.exists()) {
                threadRef.set(
                    mapOf(
                        "userId" to targetUserId,
                        "userName" to "Dost",
                        "userUniqueId" to "",
                        "userAvatarIndex" to 0L,
                        "mode" to "HUMAN",
                        "aiStyle" to "Dil Se Sukoon",
                        "lastMessage" to trimmed,
                        "lastMessageBy" to "OWNER",
                        "lastReplyAt" to FieldValue.serverTimestamp(),
                        "unreadForOwner" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                threadRef.update(
                    mapOf(
                        "lastMessage" to trimmed,
                        "lastMessageBy" to "OWNER",
                        "lastReplyAt" to FieldValue.serverTimestamp(),
                        "unreadForOwner" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAiQuotaAndRewards(
        sukoonUnlocked: Boolean? = null,
        extraMessagesUnlocked: Boolean? = null,
        incrementDailyCount: Boolean = false,
        currentPrivateInfo: UserPrivateInfo? = null
    ): Result<Unit> {
        if (isGuestMode || db == null) {
            val current = guestPrivateInfo.value ?: return Result.success(Unit)
            val today = todayDateString()
            val prevCount = if (current.dailyAiDate == today) current.dailyAiCount else 0L
            guestPrivateInfo.value = current.copy(
                sukoonUnlocked = sukoonUnlocked ?: current.sukoonUnlocked,
                extraMessagesUnlocked = extraMessagesUnlocked ?: current.extraMessagesUnlocked,
                dailyAiDate = if (incrementDailyCount) today else current.dailyAiDate,
                dailyAiCount = if (incrementDailyCount) prevCount + 1L else current.dailyAiCount,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/private/info"
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (sukoonUnlocked != null) {
                updates["sukoonUnlocked"] = sukoonUnlocked
            }
            if (extraMessagesUnlocked != null) {
                updates["extraMessagesUnlocked"] = extraMessagesUnlocked
            }
            if (incrementDailyCount) {
                val today = todayDateString()
                val prevDate = currentPrivateInfo?.dailyAiDate ?: ""
                val prevCount = if (prevDate == today) currentPrivateInfo?.dailyAiCount ?: 0L else 0L
                updates["dailyAiDate"] = today
                updates["dailyAiCount"] = prevCount + 1L
            }
            requireDb().collection("users").document(uid).collection("private").document("info")
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun blockUser(targetUserId: String): Result<Unit> {
        if (isGuestMode || db == null) {
            val current = guestPrivateInfo.value ?: return Result.success(Unit)
            guestPrivateInfo.value = current.copy(
                blockedUserIds = (current.blockedUserIds + targetUserId).distinct(),
                updatedAt = Timestamp.now()
            )
            val pairId = pairIdFor(guestId, targetUserId)
            guestChatRequests.value = guestChatRequests.value.filter { it.id != pairId }
            guestPrivateChats.value = guestPrivateChats.value.filter { it.id != pairId }
            return Result.success(Unit)
        }
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/private/info"
            requireDb().collection("users").document(uid).collection("private").document("info")
                .update(
                    mapOf(
                        "blockedUserIds" to FieldValue.arrayUnion(targetUserId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            val pairId = pairIdFor(uid, targetUserId)
            runCatching { unfollowOrRemoveFriend(pairId) }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun unblockUser(targetUserId: String): Result<Unit> {
        if (isGuestMode || db == null) {
            val current = guestPrivateInfo.value ?: return Result.success(Unit)
            guestPrivateInfo.value = current.copy(
                blockedUserIds = current.blockedUserIds.filterNot { it == targetUserId },
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/private/info"
            requireDb().collection("users").document(uid).collection("private").document("info")
                .update(
                    mapOf(
                        "blockedUserIds" to FieldValue.arrayRemove(targetUserId),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reportUser(
        reportedUserId: String,
        reportedUserName: String,
        contextType: String,
        contextId: String,
        reason: String
    ): Result<Unit> {
        if (isGuestMode || db == null) {
            return Result.success(Unit)
        }
        var path = "reports"
        return try {
            val uid = requireUserId()
            val ref = requireDb().collection("reports").document()
            path = ref.path
            ref.set(
                mapOf(
                    "reporterId" to uid,
                    "reportedUserId" to reportedUserId,
                    "reportedUserName" to reportedUserName.take(40),
                    "contextType" to contextType,
                    "contextId" to contextId,
                    "reason" to reason.trim().take(500).ifBlank { "Inappropriate behavior" },
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteMyAccountData(uniqueId: String?): Result<Unit> {
        if (isGuestMode) {
            runCatching { deleteHostConversation(guestId) }
            guestPrivateChats.value = emptyList()
            guestPrivateMessages.value = emptyMap()
            guestHostThread.value = null
            guestHostMessages.value = emptyList()
            guestPublicProfile.value = null
            guestPrivateInfo.value = null
            guestStore?.clearAllGuestData()
            return Result.success(Unit)
        }
        if (db == null) {
            return Result.failure(IllegalStateException("Firestore unavailable."))
        }
        var path = "users"
        return try {
            val uid = requireUserId()
            val firestore = requireDb()

            // 1. Delete Dil Se Saathi host thread messages & thread doc
            val hostMessagesRef = firestore.collection("host_chats").document(uid).collection("messages")
            val hostMsgSnaps = hostMessagesRef.get().await()
            for (doc in hostMsgSnaps.documents) {
                path = doc.reference.path
                doc.reference.delete().await()
            }
            val hostThreadRef = firestore.collection("host_chats").document(uid)
            if (hostThreadRef.get().await().exists()) {
                path = hostThreadRef.path
                hostThreadRef.delete().await()
            }

            // 2. Delete unique ID lookup entry & username-to-email mapping
            val cleanUniqueKey = uniqueId?.let { uniqueKeyFromDisplay(it) }.orEmpty()
            if (cleanUniqueKey.isNotBlank()) {
                val uniqueRef = firestore.collection("unique_ids").document(cleanUniqueKey)
                if (uniqueRef.get().await().exists()) {
                    path = uniqueRef.path
                    uniqueRef.delete().await()
                }
                val usernameMapKey = com.example.auth.normalizeUsernameKey(cleanUniqueKey)
                if (usernameMapKey.length >= 3) {
                    runCatching {
                        val mapRef = firestore.collection("usernames").document(usernameMapKey)
                        val snap = mapRef.get().await()
                        if (snap.exists() && snap.getString("uid") == uid) {
                            mapRef.delete().await()
                        }
                    }
                }
            }

            // 3. Delete user's stories and Dil Ki Baat confessions
            runCatching {
                val storySnaps = firestore.collection("stories").whereEqualTo("authorId", uid).get().await()
                for (doc in storySnaps.documents) {
                    doc.reference.delete().await()
                }
            }
            runCatching {
                val confessionSnaps = firestore.collection("confessions").whereEqualTo("authorId", uid).get().await()
                for (doc in confessionSnaps.documents) {
                    doc.reference.delete().await()
                }
            }

            // 4. Delete private PII & public profile
            val privateRef = firestore.collection("users").document(uid).collection("private").document("info")
            if (privateRef.get().await().exists()) {
                path = privateRef.path
                privateRef.delete().await()
            }
            val userRef = firestore.collection("users").document(uid)
            if (userRef.get().await().exists()) {
                path = userRef.path
                userRef.delete().await()
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- 24-Hour Personal Stories (Base64 photo or Text/Shayari — NO Firebase Storage) ---

    fun observeActiveStories(limitCount: Int = 20): Flow<List<StoryItem>> {
        val safeLimit = limitCount.coerceIn(10, 100).toLong()
        if (isGuestMode || db == null) {
            return guestStories.map { list ->
                val now = System.currentTimeMillis()
                list.filter { it.expiresAtMs > now }
                    .sortedBy { it.createdAtMs }
                    .takeLast(safeLimit.toInt())
            }
        }
        return flow {
            val uid = requireUserId()
            val authUid = auth.currentUser?.uid ?: uid
            val firestore = requireDb()
            val storiesCol = firestore.collection("stories")
            val publicFlow = storiesCol
                .whereEqualTo("visibility", "EVERYONE")
                .limit(safeLimit)
                .snapshots()
                .map { it.toObjects(StoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .handleStreamErrors(OperationType.LIST, "stories", uid)

            val ownQuery = if (uid == authUid) {
                storiesCol.whereEqualTo("authorId", uid).limit(safeLimit)
            } else {
                storiesCol.whereEqualTo("ownerUid", authUid).limit(safeLimit)
            }
            val ownFlow = ownQuery
                .snapshots()
                .map { snap ->
                    snap.toObjects(StoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.authorId == uid }
                }
                .handleStreamErrors(OperationType.LIST, "stories", uid)

            val followersQuery = if (uid == authUid) {
                storiesCol.whereArrayContains("allowedViewerIds", uid).limit(safeLimit)
            } else {
                storiesCol.whereArrayContains("allowedOwnerUids", authUid).limit(safeLimit)
            }
            val followersFlow = followersQuery
                .snapshots()
                .map { snap ->
                    snap.toObjects(StoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { uid in it.allowedViewerIds }
                }
                .handleStreamErrors(OperationType.LIST, "stories", uid)

            emitAll(
                combine(publicFlow, ownFlow, followersFlow) { pubList, ownList, folList ->
                    val now = System.currentTimeMillis()
                    val merged = LinkedHashMap<String, StoryItem>()
                    (pubList + ownList + folList).forEach { story ->
                        if (story.id.isNotBlank() && story.expiresAtMs > now) {
                            val hiddenFromMe = story.authorId != uid && uid in story.hiddenFromUserIds
                            val closeFriendsBlocked = story.closeFriendsOnly &&
                                story.authorId != uid &&
                                uid !in story.allowedViewerIds
                            if (!hiddenFromMe && !closeFriendsBlocked) {
                                merged[story.id] = story
                            }
                        }
                    }
                    merged.values.sortedBy { it.createdAtMs }
                }.flowOn(Dispatchers.Default)
            )
        }
    }

    fun firestoreInstanceOrNull(): FirebaseFirestore? = if (isGuestMode) null else db

    suspend fun createStory(
        myProfile: UserPublicProfile,
        storyType: String,
        imageBase64: String? = null,
        imageUrl: String? = null,
        isAiGenerated: Boolean = false,
        aiStyleName: String? = null,
        videoBase64: String? = null,
        videoChunks: List<String> = emptyList(),
        videoDurationMs: Long = 0L,
        musicTitle: String? = null,
        musicArtist: String? = null,
        musicCoverUrl: String? = null,
        musicUrl: String? = null,
        musicAudioBase64: String? = null,
        musicStartMs: Long = 0L,
        musicDurationMs: Long = 0L,
        musicShowLyrics: Boolean = false,
        musicLyricsText: String? = null,
        musicFontStyle: String = "POETIC_ITALIC",
        overlayText: String? = null,
        overlayTextColor: Long = 0xFFFFFFFFL,
        overlayTextFont: String = "CLASSIC_SANS",
        overlayTextX: Double = 0.5,
        overlayTextY: Double = 0.5,
        caption: String,
        bgStyleIndex: Long,
        visibility: String,
        allowedViewerIds: List<String>,
        allowedOwnerUids: List<String> = emptyList(),
        mentionedUserIds: List<String> = emptyList(),
        mentionedUsernames: List<String> = emptyList(),
        originalAuthorUsername: String = "",
        originalAuthorName: String = "",
        saveToArchive: Boolean = true,
        closeFriendsOnly: Boolean = false,
        hiddenFromUserIds: List<String> = emptyList(),
        allowReplies: String = "EVERYONE",
        allowShareToStory: Boolean = true,
        allowShareAsMessage: Boolean = true,
        overlayTextScale: Double = 1.0,
        overlayTextRotation: Double = 0.0,
        overlayTextBgBox: Boolean = false,
        overlayTextAlign: String = "CENTER",
        overlayStickersJson: String = "",
        drawStrokesJson: String = "",
        captureMode: String = "NORMAL"
    ): Result<Unit> {
        val cleanType = when (storyType) {
            "PHOTO" -> "PHOTO"
            "VIDEO" -> "VIDEO"
            else -> "TEXT"
        }
        val cleanCaption = caption.trim().take(300)
        val cleanOverlay = overlayText?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
        if (cleanType == "TEXT" && cleanCaption.isEmpty()) {
            return Result.failure(IllegalArgumentException("Kripya apni shayari ya status text likhein."))
        }
        if (cleanType == "PHOTO") {
            if (imageBase64.isNullOrBlank() && imageUrl.isNullOrBlank()) {
                return Result.failure(IllegalArgumentException("Kripya ek photo select karein."))
            }
            if (!imageBase64.isNullOrBlank() && imageBase64.length > 750_000) {
                return Result.failure(IllegalArgumentException("Story photo size limit se badi hai. Kripya doosri photo chunein."))
            }
        }
        if (cleanType == "VIDEO") {
            if (videoBase64.isNullOrBlank() && videoChunks.isEmpty()) {
                return Result.failure(IllegalArgumentException("Kripya ek video select karein."))
            }
            if (!videoBase64.isNullOrBlank() && videoBase64.length > 760_000) {
                return Result.failure(IllegalArgumentException("Video size limit se bada hai."))
            }
            if (videoChunks.size > 40) {
                return Result.failure(IllegalArgumentException("Video 60 second limit ya size se badi hai."))
            }
            if (videoDurationMs > 60_000L) {
                return Result.failure(IllegalArgumentException("Video max 60 seconds ki hi post ki ja sakti hai."))
            }
        }
        if (cleanCaption.isNotEmpty() && ProfanityFilter.containsProfanity(cleanCaption)) {
            return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."))
        }
        if (!cleanOverlay.isNullOrEmpty() && ProfanityFilter.containsProfanity(cleanOverlay)) {
            return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."))
        }

        val cleanVisibility = if (visibility == "FOLLOWERS") "FOLLOWERS" else "EVERYONE"
        val cleanAllowed = if (cleanVisibility == "FOLLOWERS") allowedViewerIds.distinct().take(200) else emptyList()
        val nowMs = System.currentTimeMillis()
        val expiresAtMs = nowMs + STORY_LIFETIME_MS
        val storyId = UUID.randomUUID().toString()
        val safeBg = bgStyleIndex.coerceIn(0L, 10L)
        val safeMusicAudio = musicAudioBase64?.takeIf { it.isNotBlank() && it.length <= 500_000 }
        val safeDurationMs = videoDurationMs.coerceIn(0L, 60_000L)
        val safeX = overlayTextX.coerceIn(0.05, 0.95)
        val safeY = overlayTextY.coerceIn(0.08, 0.92)

        val cleanFont = overlayTextFont.trim().take(32).ifBlank { "CLASSIC_SANS" }

        val uid = requireUserId()
        if (isGuestMode || db == null) {
            val stitchedGuestVideo = videoBase64 ?: videoChunks.joinToString("").takeIf { it.isNotBlank() }
            val item = StoryItem(
                id = storyId,
                authorId = uid,
                authorName = myProfile.publicDisplayName(),
                authorUniqueId = myProfile.uniqueId.ifBlank { "#SUK0000" },
                authorAvatarIndex = myProfile.avatarIndex,
                authorAvatarBase64 = myProfile.avatarBase64,
                authorVipUntilMs = myProfile.vipFrameUntilMs,
                authorIsFoundingVip = myProfile.isFoundingVip,
                authorIsSundayVipWinner = myProfile.isSundayVipWinner,
                storyType = cleanType,
                imageBase64 = if (cleanType == "PHOTO") imageBase64 else null,
                imageUrl = if (cleanType == "PHOTO") imageUrl?.take(500) else null,
                isAiGenerated = if (cleanType == "PHOTO") isAiGenerated else false,
                aiStyleName = if (cleanType == "PHOTO" && isAiGenerated) aiStyleName?.take(60) else null,
                videoBase64 = if (cleanType == "VIDEO") stitchedGuestVideo else null,
                videoChunkCount = 0L,
                videoDurationMs = safeDurationMs,
                musicTitle = musicTitle?.take(100),
                musicArtist = musicArtist?.take(80),
                musicCoverUrl = musicCoverUrl?.take(500),
                musicUrl = musicUrl?.take(500),
                musicAudioBase64 = safeMusicAudio,
                musicStartMs = musicStartMs.coerceIn(0L, 3_600_000L),
                musicDurationMs = musicDurationMs.coerceIn(0L, 420_000L),
                musicShowLyrics = musicShowLyrics,
                musicLyricsText = musicLyricsText?.trim()?.take(240)?.takeIf { musicShowLyrics && it.isNotBlank() },
                musicFontStyle = musicFontStyle.trim().take(32).ifBlank { "POETIC_ITALIC" },
                overlayText = cleanOverlay,
                overlayTextColor = overlayTextColor,
                overlayTextFont = cleanFont,
                overlayTextX = safeX,
                overlayTextY = safeY,
                caption = cleanCaption,
                bgStyleIndex = safeBg,
                visibility = cleanVisibility,
                allowedViewerIds = cleanAllowed,
                viewerIds = emptyList(),
                likes = emptyList(),
                mentionedUserIds = mentionedUserIds.filter { it.isNotBlank() && it != uid }.distinct().take(20),
                mentionedUsernames = mentionedUsernames.map { it.trim().removePrefix("@").take(40) }.filter { it.isNotBlank() }.distinct().take(20),
                originalAuthorUsername = originalAuthorUsername.trim().removePrefix("@").take(60),
                originalAuthorName = originalAuthorName.trim().take(60),
                saveToArchive = saveToArchive,
                closeFriendsOnly = closeFriendsOnly,
                hiddenFromUserIds = hiddenFromUserIds.distinct().take(200),
                allowReplies = allowReplies,
                allowShareToStory = allowShareToStory,
                allowShareAsMessage = allowShareAsMessage,
                overlayTextScale = overlayTextScale.coerceIn(0.5, 3.0),
                overlayTextRotation = overlayTextRotation,
                overlayTextBgBox = overlayTextBgBox,
                overlayTextAlign = overlayTextAlign,
                overlayStickersJson = overlayStickersJson,
                drawStrokesJson = drawStrokesJson,
                captureMode = captureMode,
                createdAtMs = nowMs,
                expiresAtMs = expiresAtMs,
                createdAt = Timestamp.now()
            )
            guestStories.value = guestStories.value + item
            return Result.success(Unit)
        }

        var path = "stories"
        return try {
            val authUid = com.google.firebase.auth.FirebaseAuth.getInstance().currentUser?.uid
                ?.takeIf { it.isNotBlank() }
                ?: return Result.failure(
                    IllegalStateException("Story upload ke liye login zaroori hai (auth uid missing at stories/$storyId).")
                )
            val firestore = requireDb()
            val ref = firestore.collection("stories").document(storyId)
            path = ref.path
            val safeAuthorName = myProfile.publicDisplayName()
                .trim()
                .take(30)
                .ifBlank { "Dost" }
                .let { if (it.length < 2) "$it." else it }
            val rawHandle = myProfile.uniqueId.trim()
            val safeAuthorUniqueId = when {
                rawHandle.matches(Regex("^#SUK[0-9]{4,6}$")) -> rawHandle
                rawHandle.matches(Regex("^@[a-z0-9_]{3,24}$")) -> rawHandle
                else -> "#SUK0000"
            }
            val cleanAllowedOwners = if (cleanVisibility == "FOLLOWERS") {
                (cleanAllowed + allowedOwnerUids).filter { it.isNotBlank() }.distinct().take(400)
            } else emptyList()
            val payload = mutableMapOf<String, Any>(
                "authorId" to uid,
                "ownerUid" to authUid,
                "authorUid" to authUid,
                "userId" to authUid,
                "uid" to authUid,
                "authorName" to safeAuthorName,
                "authorUniqueId" to safeAuthorUniqueId,
                "authorAvatarIndex" to myProfile.avatarIndex.coerceIn(0L, 6L),
                "authorVipUntilMs" to myProfile.vipFrameUntilMs.coerceAtLeast(0L),
                "authorIsFoundingVip" to myProfile.isFoundingVip,
                "authorIsSundayVipWinner" to myProfile.isSundayVipWinner,
                "storyType" to cleanType,
                "caption" to cleanCaption,
                "bgStyleIndex" to safeBg,
                "visibility" to cleanVisibility,
                "allowedViewerIds" to cleanAllowed,
                "allowedOwnerUids" to cleanAllowedOwners,
                "viewerIds" to emptyList<String>(),
                "likes" to emptyList<String>(),
                "mentionedUserIds" to mentionedUserIds.filter { it.isNotBlank() && it != uid }.distinct().take(20),
                "mentionedUsernames" to mentionedUsernames.map { it.trim().removePrefix("@").take(40) }.filter { it.isNotBlank() }.distinct().take(20),
                "saveToArchive" to saveToArchive,
                "closeFriendsOnly" to closeFriendsOnly,
                "hiddenFromUserIds" to hiddenFromUserIds.distinct().take(200),
                "allowReplies" to allowReplies,
                "allowShareToStory" to allowShareToStory,
                "allowShareAsMessage" to allowShareAsMessage,
                "replyCount" to 0L,
                "shareCount" to 0L,
                "overlayTextScale" to overlayTextScale.coerceIn(0.5, 3.0),
                "overlayTextRotation" to overlayTextRotation,
                "overlayTextBgBox" to overlayTextBgBox,
                "overlayTextAlign" to overlayTextAlign,
                "overlayStickersJson" to overlayStickersJson.take(120_000),
                "drawStrokesJson" to drawStrokesJson.take(80_000),
                "captureMode" to captureMode.take(24),
                "createdAtMs" to nowMs,
                "expiresAtMs" to expiresAtMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val cleanOrigHandle = originalAuthorUsername.trim().removePrefix("@").take(60)
            val cleanOrigName = originalAuthorName.trim().take(60)
            if (cleanOrigHandle.isNotBlank()) payload["originalAuthorUsername"] = cleanOrigHandle
            if (cleanOrigName.isNotBlank()) payload["originalAuthorName"] = cleanOrigName
            // Keep total Firestore doc comfortably under 1 MiB
            val mediaSize = (imageBase64?.length ?: 0) + (videoBase64?.length ?: 0) + (safeMusicAudio?.length ?: 0)
            val maxSafeAvatarChars = (850_000 - mediaSize).coerceAtLeast(0).coerceAtMost(360_000)
            if (!myProfile.avatarBase64.isNullOrBlank() && myProfile.avatarBase64.length <= maxSafeAvatarChars) {
                payload["authorAvatarBase64"] = myProfile.avatarBase64
            }
            if (cleanType == "PHOTO") {
                if (!imageBase64.isNullOrBlank()) {
                    payload["imageBase64"] = imageBase64
                }
                val cleanImageUrl = imageUrl?.trim()?.take(500)?.takeIf { it.startsWith("https://", ignoreCase = true) }
                if (cleanImageUrl != null) {
                    payload["imageUrl"] = cleanImageUrl
                    payload["mediaUrl"] = cleanImageUrl
                }
                if (isAiGenerated) {
                    payload["isAiGenerated"] = true
                    val cleanStyle = aiStyleName?.trim()?.take(60)?.takeIf { it.isNotEmpty() }
                    if (cleanStyle != null) payload["aiStyleName"] = cleanStyle
                }
            }
            if (cleanType == "VIDEO") {
                payload["videoDurationMs"] = safeDurationMs
                if (!videoBase64.isNullOrBlank()) {
                    payload["videoBase64"] = videoBase64
                    payload["videoChunkCount"] = 0L
                } else {
                    payload["videoChunkCount"] = videoChunks.size.toLong()
                }
            }
            if (!musicTitle.isNullOrBlank()) {
                payload["musicTitle"] = musicTitle.take(100)
                if (!musicArtist.isNullOrBlank()) payload["musicArtist"] = musicArtist.take(80)
                if (!musicCoverUrl.isNullOrBlank()) payload["musicCoverUrl"] = musicCoverUrl.take(500)
                if (!musicUrl.isNullOrBlank()) payload["musicUrl"] = musicUrl.take(500)
                if (!safeMusicAudio.isNullOrBlank()) payload["musicAudioBase64"] = safeMusicAudio
                if (musicStartMs > 0L) payload["musicStartMs"] = musicStartMs.coerceIn(0L, 3_600_000L)
                if (musicDurationMs > 0L) payload["musicDurationMs"] = musicDurationMs.coerceIn(0L, 420_000L)
                val cleanLyrics = musicLyricsText?.trim()?.take(240)?.takeIf { musicShowLyrics && it.isNotBlank() }
                payload["musicShowLyrics"] = musicShowLyrics
                if (cleanLyrics != null) payload["musicLyricsText"] = cleanLyrics
                val cleanMusicFont = musicFontStyle.trim().take(32).ifBlank { "POETIC_ITALIC" }
                payload["musicFontStyle"] = cleanMusicFont
            }
            if (!cleanOverlay.isNullOrBlank()) {
                payload["overlayText"] = cleanOverlay
                payload["overlayTextColor"] = overlayTextColor
                payload["overlayTextFont"] = cleanFont
                payload["overlayTextX"] = safeX
                payload["overlayTextY"] = safeY
            }

            ref.set(payload).await()

            if (cleanType == "VIDEO" && videoBase64.isNullOrBlank() && videoChunks.isNotEmpty()) {
                videoChunks.forEachIndexed { idx, chunkData ->
                    val chunkRef = ref.collection("video_chunks").document("chunk_$idx")
                    chunkRef.set(
                        mapOf(
                            "authorId" to uid,
                            "chunkIndex" to idx,
                            "data" to chunkData,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            val detail = e.localizedMessage?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
            Result.failure(IllegalStateException("Story save failed at $path: $detail", e))
        }
    }

    suspend fun markStoryViewed(storyId: String): Result<Unit> {
        val uid = requireUserId()
        if (isGuestMode || db == null) {
            guestStories.value = guestStories.value.map { story ->
                if (story.id == storyId && uid !in story.viewerIds) {
                    story.copy(viewerIds = story.viewerIds + uid)
                } else story
            }
            return Result.success(Unit)
        }
        val path = "stories/$storyId"
        return try {
            requireDb().collection("stories").document(storyId)
                .update("viewerIds", FieldValue.arrayUnion(uid))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleStoryLike(storyId: String, senderProfile: UserPublicProfile? = null): Result<Boolean> {
        val uid = requireUserId()
        if (isGuestMode || db == null) {
            var nowLiked = false
            guestStories.value = guestStories.value.map { story ->
                if (story.id == storyId) {
                    val isLiked = uid in story.likes
                    nowLiked = !isLiked
                    val newLikes = if (isLiked) story.likes - uid else story.likes + uid
                    story.copy(likes = newLikes)
                } else story
            }
            return Result.success(nowLiked)
        }
        val path = "stories/$storyId"
        return try {
            val docRef = requireDb().collection("stories").document(storyId)
            val snapshot = docRef.get().await()
            val existingLikes = (snapshot.get("likes") as? List<*>)?.filterIsInstance<String>().orEmpty()
            val isLiked = uid in existingLikes
            if (isLiked) {
                docRef.update("likes", FieldValue.arrayRemove(uid)).await()
                Result.success(false)
            } else {
                docRef.update("likes", FieldValue.arrayUnion(uid)).await()
                val authorId = snapshot.getString("authorId").orEmpty()
                if (authorId.isNotBlank() && authorId != uid) {
                    val resolved = resolveSenderProfileForNotification(senderProfile)
                    val handle = if (resolved?.isOwnerAccount() == true) OWNER_PUBLIC_DISPLAY_NAME else "@${formatSenderHandle(resolved)}"
                    sendUserNotification(
                        targetUserId = authorId,
                        type = "STORY_LIKE",
                        senderProfile = resolved,
                        title = "Story Liked ❤️",
                        body = "$handle liked your story"
                    )
                }
                Result.success(true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteStory(storyId: String): Result<Unit> {
        if (isGuestMode || db == null) {
            guestStories.value = guestStories.value.filter { it.id != storyId }
            return Result.success(Unit)
        }
        val path = "stories/$storyId"
        return try {
            requireUserId()
            val storyRef = requireDb().collection("stories").document(storyId)
            runCatching {
                val chunks = storyRef.collection("video_chunks").get().await()
                chunks.documents.forEach { it.reference.delete().await() }
            }
            storyRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateStoryOverlays15Min(
        storyId: String,
        caption: String,
        overlayText: String?,
        overlayTextAlign: String = "CENTER",
        overlayTextBgBox: Boolean = false
    ): Result<Unit> {
        val nowMs = System.currentTimeMillis()
        val cleanCaption = caption.trim().take(300)
        val cleanOverlay = overlayText?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
        if (isGuestMode || db == null) {
            guestStories.value = guestStories.value.map { story ->
                if (story.id == storyId && (nowMs - story.createdAtMs) <= 15L * 60L * 1000L) {
                    story.copy(
                        caption = cleanCaption,
                        overlayText = cleanOverlay,
                        overlayTextAlign = overlayTextAlign,
                        overlayTextBgBox = overlayTextBgBox,
                        lastEditedAtMs = nowMs
                    )
                } else story
            }
            return Result.success(Unit)
        }
        val path = "stories/$storyId"
        return try {
            val uid = requireUserId()
            val ref = requireDb().collection("stories").document(storyId)
            val snap = ref.get().await()
            if (snap.getString("authorId") != uid) {
                return Result.failure(IllegalStateException("Sirf apni story edit kar sakte hain."))
            }
            val createdMs = snap.getLong("createdAtMs") ?: 0L
            if (createdMs <= 0L || (nowMs - createdMs) > 15L * 60L * 1000L) {
                return Result.failure(IllegalStateException("15-minute edit window samapt ho gaya hai."))
            }
            // Strictly update overlay/caption fields only — NEVER reset viewerIds, likes, replyCount, or shareCount
            val updates = mapOf<String, Any?>(
                "caption" to cleanCaption,
                "overlayText" to (cleanOverlay ?: ""),
                "overlayTextAlign" to overlayTextAlign,
                "overlayTextBgBox" to overlayTextBgBox,
                "lastEditedAtMs" to nowMs
            )
            ref.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementStoryReplyCount(storyId: String) {
        if (storyId.isBlank()) return
        if (isGuestMode || db == null) {
            guestStories.value = guestStories.value.map {
                if (it.id == storyId) it.copy(replyCount = it.replyCount + 1L) else it
            }
            return
        }
        runCatching {
            requireDb().collection("stories").document(storyId)
                .update("replyCount", FieldValue.increment(1L))
                .await()
        }
    }

    suspend fun incrementStoryShareCount(storyId: String) {
        if (storyId.isBlank()) return
        if (isGuestMode || db == null) {
            guestStories.value = guestStories.value.map {
                if (it.id == storyId) it.copy(shareCount = it.shareCount + 1L) else it
            }
            return
        }
        runCatching {
            requireDb().collection("stories").document(storyId)
                .update("shareCount", FieldValue.increment(1L))
                .await()
        }
    }

    // --- Dil Ki Baat (Anonymous Confession Wall) ---

    private fun documentToDilKiBaatPost(
        doc: DocumentSnapshot,
        defaultPostType: String = "media_post"
    ): DilKiBaatPost? {
        if (!doc.exists()) return null
        return runCatching {
            val createdTimestamp = doc.get("createdAt") as? Timestamp
            val createdNumberMs = (doc.get("createdAt") as? Number)?.toLong() ?: 0L
            val resolvedCreatedAtMs = doc.getLong("createdAtMs")
                ?: createdNumberMs.takeIf { it > 0L }
                ?: createdTimestamp?.toDate()?.time
                ?: 0L
            val authorId = doc.getString("authorId")?.takeIf { it.isNotBlank() }
                ?: doc.getString("uid")?.takeIf { it.isNotBlank() }
                ?: doc.getString("creatorId").orEmpty()
            val username = doc.getString("authorUsername")?.takeIf { it.isNotBlank() }
                ?: doc.getString("username")?.takeIf { it.isNotBlank() }
                ?: doc.getString("creatorUniqueId").orEmpty()
            val displayName = doc.getString("authorDisplayName")?.takeIf { it.isNotBlank() }
                ?: doc.getString("creatorName")?.takeIf { it.isNotBlank() }
                ?: username.ifBlank { "Dost" }
            val textBody = doc.getString("text")?.takeIf { it.isNotBlank() }
                ?: doc.getString("caption").orEmpty()
            val resolvedMediaUrl = doc.getString("mediaUrl")?.takeIf { it.isNotBlank() }
                ?: doc.getString("videoUrl")?.takeIf { it.isNotBlank() }
            val resolvedPostType = doc.getString("postType")?.takeIf { it.isNotBlank() }
                ?: if (resolvedMediaUrl != null || !doc.getString("mediaType").isNullOrBlank()) "media_post" else defaultPostType

            DilKiBaatPost(
                id = doc.id,
                authorId = authorId,
                displayAlias = doc.getString("displayAlias")?.ifBlank { "Ek Anjaan Saathi" } ?: "Ek Anjaan Saathi",
                text = textBody,
                category = doc.getString("category")?.ifBlank { "Media Post" } ?: "Media Post",
                moodTag = doc.getString("moodTag").orEmpty(),
                bgThemeId = doc.getString("bgThemeId")?.ifBlank { "SHAAM_CHAI_MOON" } ?: "SHAAM_CHAI_MOON",
                customImageBase64 = doc.getString("customImageBase64"),
                particleEffect = doc.getString("particleEffect")?.ifBlank { "NONE" } ?: "NONE",
                fontStyle = doc.getString("fontStyle")?.ifBlank { "POETIC_ITALIC" } ?: "POETIC_ITALIC",
                musicTitle = doc.getString("musicTitle"),
                musicArtist = doc.getString("musicArtist"),
                musicCoverUrl = doc.getString("musicCoverUrl"),
                musicUrl = doc.getString("musicUrl"),
                musicAudioBase64 = doc.getString("musicAudioBase64"),
                musicStartMs = doc.getLong("musicStartMs") ?: 0L,
                musicDurationMs = doc.getLong("musicDurationMs") ?: 15_000L,
                musicShowLyrics = doc.getBoolean("musicShowLyrics") ?: false,
                musicLyricsText = doc.getString("musicLyricsText"),
                musicFontStyle = doc.getString("musicFontStyle")?.ifBlank { "POETIC_ITALIC" } ?: "POETIC_ITALIC",
                heartUserIds = (doc.get("heartUserIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                hugUserIds = (doc.get("hugUserIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                sparkleUserIds = (doc.get("sparkleUserIds") as? List<*>)?.filterIsInstance<String>().orEmpty(),
                shareCount = doc.getLong("shareCount") ?: 0L,
                goldHighlightUntilMs = doc.getLong("goldHighlightUntilMs") ?: 0L,
                rewardClaimed = doc.getBoolean("rewardClaimed") ?: false,
                postType = resolvedPostType,
                visibility = doc.getString("visibility")?.ifBlank { "public" } ?: "public",
                mediaType = doc.getString("mediaType").orEmpty(),
                videoBase64 = doc.getString("videoBase64"),
                videoDurationMs = doc.getLong("videoDurationMs") ?: 0L,
                mediaUrl = resolvedMediaUrl,
                scale = (doc.getDouble("scale") ?: 1.0).toFloat(),
                offsetX = (doc.getDouble("offsetX") ?: 0.0).toFloat(),
                offsetY = (doc.getDouble("offsetY") ?: 0.0).toFloat(),
                authorDisplayName = displayName,
                authorUsername = username,
                authorAvatarIndex = doc.getLong("authorAvatarIndex") ?: doc.getLong("creatorAvatarIndex") ?: 0L,
                authorAvatarBase64 = doc.getString("authorAvatarBase64"),
                createdAtMs = resolvedCreatedAtMs,
                createdAt = createdTimestamp ?: resolvedCreatedAtMs.takeIf { it > 0L }?.let { Timestamp(Date(it)) }
            )
        }.getOrNull()
    }

    fun observeConfessions(limitCount: Int = PAGINATION_PAGE_SIZE.toInt()): Flow<List<DilKiBaatPost>> {
        val safeLimit = limitCount.coerceIn(1, PAGINATION_PAGE_SIZE.toInt()).toLong()
        if (isGuestMode || db == null) {
            return guestConfessions.map { list ->
                list.sortedWith(
                    compareByDescending<DilKiBaatPost> { it.isGoldHighlighted() }
                        .thenByDescending { it.createdAtMs }
                )
            }
        }
        return flow {
            val uid = requireUserId()
            val firestore = requireDb()
            val path = "confessions"
            val confessionsFlow = firestore.collection("confessions")
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .snapshots()
                .map { snap ->
                    if (lastConfessionDoc == null && snap.documents.isNotEmpty()) {
                        lastConfessionDoc = snap.documents.lastOrNull()
                        hasMoreConfessions = snap.documents.size >= safeLimit.toInt()
                    } else if (snap.documents.isEmpty()) {
                        hasMoreConfessions = false
                    }
                    snap.documents.mapNotNull { doc ->
                        runCatching {
                            doc.toObject(DilKiBaatPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        }.getOrNull() ?: documentToDilKiBaatPost(doc, defaultPostType = "dil_ki_baat")
                    }
                }
                .handleStreamErrors(OperationType.LIST, path, uid)

            val postsFlow = firestore.collection("posts")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(safeLimit)
                .snapshots()
                .map { snap ->
                    if (lastFeedPostDoc == null && snap.documents.isNotEmpty()) {
                        lastFeedPostDoc = snap.documents.lastOrNull()
                        hasMoreFeedPosts = snap.documents.size >= safeLimit.toInt()
                    } else if (snap.documents.isEmpty()) {
                        hasMoreFeedPosts = false
                    }
                    snap.documents.mapNotNull { doc ->
                        documentToDilKiBaatPost(doc, defaultPostType = "media_post")
                    }
                }
                .catch { emit(emptyList()) }

            val reelsMediaPostsFlow = firestore.collection("reels")
                .whereEqualTo("type", "media_post")
                .limit(safeLimit)
                .snapshots()
                .map { snap ->
                    if (lastFeedReelPostDoc == null && snap.documents.isNotEmpty()) {
                        lastFeedReelPostDoc = snap.documents.lastOrNull()
                        hasMoreFeedReelPosts = snap.documents.size >= safeLimit.toInt()
                    } else if (snap.documents.isEmpty()) {
                        hasMoreFeedReelPosts = false
                    }
                    snap.documents.mapNotNull { doc ->
                        documentToDilKiBaatPost(doc, defaultPostType = "media_post")
                    }
                }
                .catch { emit(emptyList()) }

            emitAll(
                combine(confessionsFlow, postsFlow, reelsMediaPostsFlow, extraFeedPosts) { confList, postList, reelPostList, extraList ->
                    val byId = LinkedHashMap<String, DilKiBaatPost>()
                    extraList.forEach { item ->
                        if (item.id.isNotBlank()) byId[item.id] = item
                    }
                    (postList + reelPostList + confList).forEach { item ->
                        if (item.id.isNotBlank()) byId[item.id] = item
                    }
                    byId.values.sortedWith(
                        compareByDescending<DilKiBaatPost> { it.isGoldHighlighted() }
                            .thenByDescending { it.createdAtMs }
                    )
                }.flowOn(Dispatchers.Default)
            )
        }
    }

    suspend fun loadMoreConfessionsPage(): Boolean {
        if (isGuestMode || db == null) return false
        if (!hasMoreConfessions && !hasMoreFeedPosts && !hasMoreFeedReelPosts) return false
        if (!isLoadingMoreFeed.compareAndSet(false, true)) return false
        return try {
            val firestore = requireDb()
            val newlyLoaded = mutableListOf<DilKiBaatPost>()

            val confCursor = lastConfessionDoc
            if (hasMoreConfessions && confCursor != null) {
                runCatching {
                    val snap = firestore.collection("confessions")
                        .orderBy("createdAtMs", Query.Direction.DESCENDING)
                        .startAfter(confCursor)
                        .limit(PAGINATION_PAGE_SIZE)
                        .get()
                        .await()
                    lastConfessionDoc = snap.documents.lastOrNull()
                    hasMoreConfessions = snap.documents.size >= PAGINATION_PAGE_SIZE.toInt()
                    withContext(Dispatchers.Default) {
                        snap.documents.mapNotNull { doc ->
                            runCatching {
                                doc.toObject(DilKiBaatPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            }.getOrNull() ?: documentToDilKiBaatPost(doc, defaultPostType = "dil_ki_baat")
                        }
                    }
                }.onSuccess { newlyLoaded += it }
            }

            val postCursor = lastFeedPostDoc
            if (hasMoreFeedPosts && postCursor != null) {
                runCatching {
                    val snap = firestore.collection("posts")
                        .orderBy("createdAt", Query.Direction.DESCENDING)
                        .startAfter(postCursor)
                        .limit(PAGINATION_PAGE_SIZE)
                        .get()
                        .await()
                    lastFeedPostDoc = snap.documents.lastOrNull()
                    hasMoreFeedPosts = snap.documents.size >= PAGINATION_PAGE_SIZE.toInt()
                    withContext(Dispatchers.Default) {
                        snap.documents.mapNotNull { doc ->
                            documentToDilKiBaatPost(doc, defaultPostType = "media_post")
                        }
                    }
                }.onSuccess { newlyLoaded += it }
            }

            val reelPostCursor = lastFeedReelPostDoc
            if (hasMoreFeedReelPosts && reelPostCursor != null) {
                runCatching {
                    val snap = firestore.collection("reels")
                        .whereEqualTo("type", "media_post")
                        .startAfter(reelPostCursor)
                        .limit(PAGINATION_PAGE_SIZE)
                        .get()
                        .await()
                    lastFeedReelPostDoc = snap.documents.lastOrNull()
                    hasMoreFeedReelPosts = snap.documents.size >= PAGINATION_PAGE_SIZE.toInt()
                    withContext(Dispatchers.Default) {
                        snap.documents.mapNotNull { doc ->
                            documentToDilKiBaatPost(doc, defaultPostType = "media_post")
                        }
                    }
                }.onSuccess { newlyLoaded += it }
            }

            if (newlyLoaded.isNotEmpty()) {
                val existing = extraFeedPosts.value
                val merged = LinkedHashMap<String, DilKiBaatPost>(existing.size + newlyLoaded.size)
                existing.forEach { if (it.id.isNotBlank()) merged[it.id] = it }
                newlyLoaded.forEach { if (it.id.isNotBlank()) merged[it.id] = it }
                extraFeedPosts.value = merged.values.toList()
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "loadMoreConfessionsPage failed: ${e.message}")
            false
        } finally {
            isLoadingMoreFeed.set(false)
        }
    }

    suspend fun createConfession(
        rawText: String,
        category: String,
        moodTag: String = "✨ Sukoon",
        bgThemeId: String = "SHAAM_CHAI_MOON",
        customImageBase64: String? = null,
        particleEffect: String = "NONE",
        fontStyle: String = "POETIC_ITALIC",
        musicTitle: String? = null,
        musicArtist: String? = null,
        musicCoverUrl: String? = null,
        musicUrl: String? = null,
        musicAudioBase64: String? = null,
        musicStartMs: Long = 0L,
        musicDurationMs: Long = 15_000L,
        musicShowLyrics: Boolean = false,
        musicLyricsText: String? = null,
        musicFontStyle: String = "POETIC_ITALIC"
    ): Result<String> {
        val trimmed = rawText.trim()
        if (trimmed.length < 2 || trimmed.length > 600) {
            return Result.failure(IllegalArgumentException("Dil ki baat 2 se 600 characters ke beech honi chahiye."))
        }
        if (ProfanityFilter.containsProfanity(trimmed)) {
            return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."))
        }
        val cleanCategory = category.trim().ifBlank { "Dil Ki Baat" }.take(30)
        val cleanMoodTag = moodTag.trim().ifBlank { "✨ Sukoon" }.take(40)
        val cleanThemeId = bgThemeId.trim().ifBlank { "SHAAM_CHAI_MOON" }.take(40)
        val cleanEffect = particleEffect.trim().uppercase().takeIf {
            it in setOf("NONE", "HEARTS", "BUBBLES", "FLOWERS", "FIREFLIES", "RAINDROPS")
        } ?: "NONE"
        val cleanFont = fontStyle.trim().uppercase().takeIf {
            it in setOf("POETIC_ITALIC", "MODERN_BOLD", "CLASSIC_SERIF", "CURSIVE")
        } ?: "POETIC_ITALIC"
        val cleanImage = customImageBase64?.takeIf { it.isNotBlank() && it.length <= 320_000 }
        val cleanMusicTitle = musicTitle?.trim()?.takeIf { it.isNotBlank() }?.take(120)
        val cleanMusicArtist = musicArtist?.trim()?.takeIf { it.isNotBlank() }?.take(100)
        val cleanMusicCover = musicCoverUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500)
        val cleanMusicUrl = musicUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500)
        val cleanMusicAudioBase64 = musicAudioBase64?.takeIf { it.isNotBlank() && it.length <= 450_000 }
        val cleanMusicStart = musicStartMs.coerceIn(0L, 3_600_000L)
        val cleanMusicDur = musicDurationMs.coerceIn(3_000L, 420_000L)
        val cleanMusicLyrics = musicLyricsText?.trim()?.take(240)?.takeIf { musicShowLyrics && it.isNotBlank() }
        val cleanMusicShowLyrics = musicShowLyrics && cleanMusicLyrics != null
        val cleanMusicFont = musicFontStyle.trim().take(32).ifBlank { "POETIC_ITALIC" }

        val nowMs = System.currentTimeMillis()
        val confessionId = UUID.randomUUID().toString()
        val uid = requireUserId()

        if (isGuestMode || db == null) {
            val post = DilKiBaatPost(
                id = confessionId,
                authorId = uid,
                displayAlias = "Ek Anjaan Saathi",
                text = trimmed,
                category = cleanCategory,
                moodTag = cleanMoodTag,
                bgThemeId = cleanThemeId,
                customImageBase64 = cleanImage,
                particleEffect = cleanEffect,
                fontStyle = cleanFont,
                musicTitle = cleanMusicTitle,
                musicArtist = cleanMusicArtist,
                musicCoverUrl = cleanMusicCover,
                musicUrl = cleanMusicUrl,
                musicAudioBase64 = cleanMusicAudioBase64,
                musicStartMs = cleanMusicStart,
                musicDurationMs = cleanMusicDur,
                musicShowLyrics = cleanMusicShowLyrics,
                musicLyricsText = cleanMusicLyrics,
                musicFontStyle = cleanMusicFont,
                goldHighlightUntilMs = 0L,
                postType = "dil_ki_baat",
                visibility = "public",
                createdAtMs = nowMs,
                createdAt = Timestamp.now()
            )
            guestConfessions.value = listOf(post) + guestConfessions.value
            return Result.success(confessionId)
        }

        val path = "confessions/$confessionId"
        return try {
            val basePayload = hashMapOf<String, Any>(
                "authorId" to uid,
                "displayAlias" to "Ek Anjaan Saathi",
                "text" to trimmed,
                "category" to cleanCategory,
                "moodTag" to cleanMoodTag,
                "bgThemeId" to cleanThemeId,
                "particleEffect" to cleanEffect,
                "fontStyle" to cleanFont,
                "heartUserIds" to emptyList<String>(),
                "hugUserIds" to emptyList<String>(),
                "sparkleUserIds" to emptyList<String>(),
                "shareCount" to 0L,
                "goldHighlightUntilMs" to 0L,
                "createdAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (cleanImage != null) basePayload["customImageBase64"] = cleanImage
            if (cleanMusicTitle != null && (cleanMusicUrl != null || cleanMusicAudioBase64 != null)) {
                basePayload["musicTitle"] = cleanMusicTitle
                if (cleanMusicArtist != null) basePayload["musicArtist"] = cleanMusicArtist
                if (cleanMusicCover != null) basePayload["musicCoverUrl"] = cleanMusicCover
                if (cleanMusicUrl != null) basePayload["musicUrl"] = cleanMusicUrl
                if (cleanMusicAudioBase64 != null) basePayload["musicAudioBase64"] = cleanMusicAudioBase64
                basePayload["musicStartMs"] = cleanMusicStart
                basePayload["musicDurationMs"] = cleanMusicDur
                basePayload["musicShowLyrics"] = cleanMusicShowLyrics
                if (cleanMusicLyrics != null) basePayload["musicLyricsText"] = cleanMusicLyrics
                basePayload["musicFontStyle"] = cleanMusicFont
            }
            val fullPayload = HashMap(basePayload).apply {
                put("postType", "dil_ki_baat")
                put("visibility", "public")
            }
            try {
                requireDb().collection("confessions").document(confessionId).set(fullPayload).await()
            } catch (permErr: FirebaseFirestoreException) {
                if (permErr.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                    // Fallback strictly for public written Dil Ki Baat if live Console rules haven't added optional postType/visibility keys yet
                    requireDb().collection("confessions").document(confessionId).set(basePayload).await()
                } else {
                    throw permErr
                }
            }
            Result.success(confessionId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun createMediaPost(
        myProfile: UserPublicProfile,
        isPrivateAccount: Boolean,
        mediaType: String,
        caption: String,
        imageBase64: String? = null,
        videoBase64: String? = null,
        videoDurationMs: Long = 0L,
        mediaUrl: String? = null,
        scale: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
        musicTitle: String? = null,
        musicArtist: String? = null,
        musicCoverUrl: String? = null,
        musicUrl: String? = null,
        musicAudioBase64: String? = null,
        musicStartMs: Long = 0L,
        musicDurationMs: Long = 0L,
        musicShowLyrics: Boolean = false,
        musicLyricsText: String? = null,
        musicFontStyle: String = "POETIC_ITALIC"
    ): Result<String> {
        val cleanMediaType = mediaType.trim().uppercase().takeIf { it == "PHOTO" || it == "VIDEO" }
            ?: return Result.failure(IllegalArgumentException("Invalid media type."))
        val cleanMediaUrl = mediaUrl?.trim()?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        val cleanImage = imageBase64?.takeIf { it.isNotBlank() && it.length <= 320_000 }
        val cleanVideo = videoBase64?.takeIf { it.isNotBlank() && it.length <= 760_000 }
        if (cleanMediaUrl == null) {
            if (cleanMediaType == "PHOTO" && cleanImage == null) {
                return Result.failure(IllegalArgumentException("Photo size bahut bada hai ya load nahi hui."))
            }
            if (cleanMediaType == "VIDEO" && cleanVideo == null) {
                return Result.failure(IllegalArgumentException("Video compress nahi ho saki. Chhoti clip try karein."))
            }
        }
        val cleanScale = scale.coerceIn(0.5f, 3.5f)
        val cleanOffsetX = if (offsetX.isFinite()) offsetX.coerceIn(-2000f, 2000f) else 0f
        val cleanOffsetY = if (offsetY.isFinite()) offsetY.coerceIn(-2000f, 2000f) else 0f
        val cleanCaption = caption.trim().take(600).ifBlank {
            if (cleanMediaType == "VIDEO") "Shared a video" else "Shared a photo"
        }
        if (ProfanityFilter.containsProfanity(cleanCaption)) {
            return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."))
        }
        val visibilityValue = if (isPrivateAccount) "private" else "public"
        val cleanDisplayName = myProfile.publicDisplayName().trim().take(40).ifBlank { "Dost" }
        val cleanUsername = myProfile.uniqueId.trim().take(40)
        val cleanAvatarBase64 = myProfile.avatarBase64?.takeIf { it.isNotBlank() && it.length <= 360_000 }
        val cleanMusicTitle = musicTitle?.trim()?.takeIf { it.isNotBlank() }?.take(120)
        val cleanMusicArtist = musicArtist?.trim()?.takeIf { it.isNotBlank() }?.take(100)
        val cleanMusicCover = musicCoverUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500)
        val cleanMusicUrl = musicUrl?.trim()?.takeIf { it.isNotBlank() }?.take(500)
        val cleanMusicAudioBase64 = musicAudioBase64?.takeIf { it.isNotBlank() && it.length <= 450_000 }
        val cleanMusicStart = musicStartMs.coerceIn(0L, 3_600_000L)
        val cleanMusicDur = musicDurationMs.coerceIn(0L, 60_000L)
        val cleanMusicLyrics = musicLyricsText?.trim()?.take(240)?.takeIf { musicShowLyrics && it.isNotBlank() }
        val cleanMusicShowLyrics = musicShowLyrics && cleanMusicLyrics != null
        val cleanMusicFont = musicFontStyle.trim().take(32).ifBlank { "POETIC_ITALIC" }

        val nowMs = System.currentTimeMillis()
        val postId = UUID.randomUUID().toString()
        val uid = requireUserId()

        if (isGuestMode || db == null) {
            val post = DilKiBaatPost(
                id = postId,
                authorId = uid,
                displayAlias = "Ek Anjaan Saathi",
                text = cleanCaption,
                category = "Media Post",
                moodTag = if (isPrivateAccount) "Private Post" else "Public Post",
                bgThemeId = "SHAAM_CHAI_MOON",
                customImageBase64 = if (cleanMediaType == "PHOTO") cleanImage else null,
                particleEffect = "NONE",
                fontStyle = "MODERN_BOLD",
                musicTitle = cleanMusicTitle,
                musicArtist = cleanMusicArtist,
                musicCoverUrl = cleanMusicCover,
                musicUrl = cleanMusicUrl,
                musicAudioBase64 = cleanMusicAudioBase64,
                musicStartMs = cleanMusicStart,
                musicDurationMs = cleanMusicDur,
                musicShowLyrics = cleanMusicShowLyrics,
                musicLyricsText = cleanMusicLyrics,
                musicFontStyle = cleanMusicFont,
                goldHighlightUntilMs = 0L,
                postType = "media_post",
                visibility = visibilityValue,
                mediaType = cleanMediaType,
                videoBase64 = if (cleanMediaType == "VIDEO") cleanVideo else null,
                videoDurationMs = if (cleanMediaType == "VIDEO") videoDurationMs.coerceIn(0L, 60_000L) else 0L,
                mediaUrl = cleanMediaUrl,
                scale = cleanScale,
                offsetX = cleanOffsetX,
                offsetY = cleanOffsetY,
                authorDisplayName = cleanDisplayName,
                authorUsername = cleanUsername,
                authorAvatarIndex = myProfile.avatarIndex,
                authorAvatarBase64 = cleanAvatarBase64,
                createdAtMs = nowMs,
                createdAt = Timestamp.now()
            )
            guestConfessions.value = listOf(post) + guestConfessions.value
            return Result.success(postId)
        }

        val authUid = auth.currentUser?.uid?.takeIf { it.isNotBlank() } ?: uid
        var path = "posts/$postId"
        return try {
            val firestore = requireDb()
            val minimalPostsPayload = hashMapOf<String, Any>(
                "uid" to authUid,
                "username" to cleanUsername,
                "mediaUrl" to (cleanMediaUrl ?: ""),
                "mediaType" to cleanMediaType,
                "caption" to cleanCaption,
                "createdAt" to nowMs
            )
            val fullPostsPayload = HashMap(minimalPostsPayload).apply {
                put("authorId", authUid)
                put("authorUsername", cleanUsername)
                put("authorDisplayName", cleanDisplayName)
                put("authorAvatarIndex", myProfile.avatarIndex)
                put("postType", "media_post")
                put("visibility", visibilityValue)
                put("text", cleanCaption)
                put("category", "Media Post")
                put("moodTag", if (isPrivateAccount) "Private Post" else "Public Post")
                put("scale", cleanScale.toDouble())
                put("offsetX", cleanOffsetX.toDouble())
                put("offsetY", cleanOffsetY.toDouble())
                put("heartUserIds", emptyList<String>())
                put("hugUserIds", emptyList<String>())
                put("sparkleUserIds", emptyList<String>())
                put("shareCount", 0L)
                put("rewardClaimed", false)
                put("createdAtMs", nowMs)
                if (cleanAvatarBase64 != null) put("authorAvatarBase64", cleanAvatarBase64)
                if (cleanMediaType == "VIDEO") {
                    put("videoDurationMs", videoDurationMs.coerceIn(0L, 60_000L))
                }
                if (cleanMusicTitle != null && (cleanMusicUrl != null || cleanMusicAudioBase64 != null)) {
                    put("musicTitle", cleanMusicTitle)
                    if (cleanMusicArtist != null) put("musicArtist", cleanMusicArtist)
                    if (cleanMusicCover != null) put("musicCoverUrl", cleanMusicCover)
                    if (cleanMusicUrl != null) put("musicUrl", cleanMusicUrl)
                    if (cleanMusicAudioBase64 != null) put("musicAudioBase64", cleanMusicAudioBase64)
                    put("musicStartMs", cleanMusicStart)
                    put("musicDurationMs", cleanMusicDur)
                    put("musicShowLyrics", cleanMusicShowLyrics)
                    if (cleanMusicLyrics != null) put("musicLyricsText", cleanMusicLyrics)
                    put("musicFontStyle", cleanMusicFont)
                }
            }

            try {
                firestore.collection("posts").document(postId).set(fullPostsPayload).await()
            } catch (permErr: FirebaseFirestoreException) {
                if (permErr.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw permErr
                try {
                    firestore.collection("posts").document(postId).set(minimalPostsPayload).await()
                } catch (permErr2: FirebaseFirestoreException) {
                    if (permErr2.code != FirebaseFirestoreException.Code.PERMISSION_DENIED) throw permErr2
                    path = "reels/$postId"
                    val reelsMediaPayload = hashMapOf<String, Any>(
                        "uid" to authUid,
                        "creatorId" to authUid,
                        "username" to cleanUsername,
                        "creatorName" to cleanDisplayName,
                        "creatorUniqueId" to cleanUsername.ifBlank { "@user" },
                        "creatorAvatarIndex" to myProfile.avatarIndex,
                        "mediaUrl" to (cleanMediaUrl ?: ""),
                        "videoUrl" to (cleanMediaUrl ?: ""),
                        "mediaType" to cleanMediaType,
                        "caption" to cleanCaption,
                        "type" to "media_post",
                        "status" to "POST",
                        "visibility" to visibilityValue,
                        "scale" to cleanScale.toDouble(),
                        "offsetX" to cleanOffsetX.toDouble(),
                        "offsetY" to cleanOffsetY.toDouble(),
                        "createdAt" to nowMs,
                        "createdAtMs" to nowMs
                    )
                    firestore.collection("reels").document(postId).set(reelsMediaPayload).await()
                }
            }
            Result.success(postId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleConfessionReaction(
        confessionId: String,
        reactionField: String,
        currentlyActive: Boolean
    ): Result<Unit> {
        val allowedField = when (reactionField) {
            "heartUserIds", "hugUserIds", "sparkleUserIds" -> reactionField
            else -> return Result.failure(IllegalArgumentException("Invalid reaction type"))
        }
        val uid = requireUserId()
        if (isGuestMode || db == null) {
            guestConfessions.value = guestConfessions.value.map { post ->
                if (post.id != confessionId) post
                else when (allowedField) {
                    "heartUserIds" -> post.copy(
                        heartUserIds = if (currentlyActive) post.heartUserIds - uid else (post.heartUserIds + uid).distinct()
                    )
                    "hugUserIds" -> post.copy(
                        hugUserIds = if (currentlyActive) post.hugUserIds - uid else (post.hugUserIds + uid).distinct()
                    )
                    else -> post.copy(
                        sparkleUserIds = if (currentlyActive) post.sparkleUserIds - uid else (post.sparkleUserIds + uid).distinct()
                    )
                }
            }
            return Result.success(Unit)
        }
        val path = "confessions/$confessionId"
        return try {
            val firestore = requireDb()
            val op = if (currentlyActive) FieldValue.arrayRemove(uid) else FieldValue.arrayUnion(uid)
            val confRef = firestore.collection("confessions").document(confessionId)
            val confSnap = runCatching { confRef.get().await() }.getOrNull()
            if (confSnap?.exists() == true) {
                confRef.update(allowedField, op).await()
            } else {
                val postRef = firestore.collection("posts").document(confessionId)
                val postSnap = runCatching { postRef.get().await() }.getOrNull()
                if (postSnap?.exists() == true) {
                    postRef.update(allowedField, op).await()
                } else {
                    firestore.collection("reels").document(confessionId).update(allowedField, op).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementConfessionShareCount(confessionId: String): Result<Unit> {
        if (confessionId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid confession ID"))
        }
        if (isGuestMode || db == null) {
            guestConfessions.value = guestConfessions.value.map { post ->
                if (post.id == confessionId) post.copy(shareCount = post.shareCount + 1L) else post
            }
            return Result.success(Unit)
        }
        val path = "confessions/$confessionId"
        return try {
            requireUserId()
            val firestore = requireDb()
            val confRef = firestore.collection("confessions").document(confessionId)
            val confSnap = runCatching { confRef.get().await() }.getOrNull()
            if (confSnap?.exists() == true) {
                confRef.update("shareCount", FieldValue.increment(1)).await()
            } else {
                val postRef = firestore.collection("posts").document(confessionId)
                val postSnap = runCatching { postRef.get().await() }.getOrNull()
                if (postSnap?.exists() == true) {
                    postRef.update("shareCount", FieldValue.increment(1)).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun highlightConfessionGold(confessionId: String): Result<Unit> {
        val untilMs = System.currentTimeMillis() + GOLD_POST_HIGHLIGHT_MS
        if (isGuestMode || db == null) {
            guestConfessions.value = guestConfessions.value.map { post ->
                if (post.id == confessionId) post.copy(goldHighlightUntilMs = untilMs) else post
            }
            return Result.success(Unit)
        }
        val path = "confessions/$confessionId"
        return try {
            requireUserId()
            requireDb().collection("confessions").document(confessionId)
                .update("goldHighlightUntilMs", untilMs)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteConfession(confessionId: String): Result<Unit> {
        if (isGuestMode || db == null) {
            val target = guestConfessions.value.firstOrNull { it.id == confessionId }
            if (target?.rewardClaimed == true) {
                return Result.failure(IllegalStateException("🏆 Featured Winner post ko delete nahi kiya ja sakta."))
            }
            guestConfessions.value = guestConfessions.value.filter { it.id != confessionId }
            return Result.success(Unit)
        }
        val path = "confessions/$confessionId"
        return try {
            requireUserId()
            val firestore = requireDb()
            val confRef = firestore.collection("confessions").document(confessionId)
            val snap = runCatching { confRef.get().await() }.getOrNull()
            if (snap?.exists() == true) {
                if (snap.getBoolean("rewardClaimed") == true) {
                    return Result.failure(IllegalStateException("🏆 Featured Winner post ko delete nahi kiya ja sakta."))
                }
                confRef.delete().await()
            } else {
                val postRef = firestore.collection("posts").document(confessionId)
                val postSnap = runCatching { postRef.get().await() }.getOrNull()
                if (postSnap?.exists() == true) {
                    postRef.delete().await()
                } else {
                    firestore.collection("reels").document(confessionId).delete().await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Daily Story / Dil Ki Baat Quota & Rewarded Ad Unlocks ---

    suspend fun incrementDailyStoryOrPostCount(currentPrivateInfo: UserPrivateInfo?): Result<Unit> {
        val today = todayDateString()
        val isSameDay = currentPrivateInfo?.dailyStoryPostDate == today
        val newCount = (if (isSameDay) currentPrivateInfo?.dailyPostCount ?: 0L else 0L) + 1L
        val keptBonus = if (isSameDay) currentPrivateInfo?.extraPostBonus ?: 0L else 0L

        if (isGuestMode || db == null) {
            guestStore?.saveDailyPostQuota(today, newCount, keptBonus)
            guestPrivateInfo.value = (guestPrivateInfo.value ?: UserPrivateInfo(id = "info", userId = guestId)).copy(
                dailyStoryPostDate = today,
                dailyPostCount = newCount,
                extraPostBonus = keptBonus,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/private/info"
            requireDb().collection("users").document(uid).collection("private").document("info")
                .update(
                    mapOf(
                        "dailyStoryPostDate" to today,
                        "dailyPostCount" to newCount,
                        "extraPostBonus" to keptBonus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun grantExtraDailyPostsReward(currentPrivateInfo: UserPrivateInfo?): Result<Unit> {
        val today = todayDateString()
        val isSameDay = currentPrivateInfo?.dailyStoryPostDate == today
        val currentCount = if (isSameDay) currentPrivateInfo?.dailyPostCount ?: 0L else 0L
        val newBonus = (if (isSameDay) currentPrivateInfo?.extraPostBonus ?: 0L else 0L) + 3L

        if (isGuestMode || db == null) {
            guestStore?.saveDailyPostQuota(today, currentCount, newBonus)
            guestPrivateInfo.value = (guestPrivateInfo.value ?: UserPrivateInfo(id = "info", userId = guestId)).copy(
                dailyStoryPostDate = today,
                dailyPostCount = currentCount,
                extraPostBonus = newBonus,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid/private/info"
            requireDb().collection("users").document(uid).collection("private").document("info")
                .update(
                    mapOf(
                        "dailyStoryPostDate" to today,
                        "dailyPostCount" to currentCount,
                        "extraPostBonus" to newBonus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun unlockVipProfileFrame(): Result<Long> {
        val untilMs = System.currentTimeMillis() + VIP_FRAME_DURATION_MS
        if (isGuestMode || db == null) {
            guestStore?.setVipFrameUntilMs(untilMs)
            guestPublicProfile.value = guestPublicProfile.value?.copy(
                vipFrameUntilMs = untilMs,
                updatedAt = Timestamp.now()
            )
            return Result.success(untilMs)
        }
        var path = "users"
        return try {
            val uid = requireUserId()
            path = "users/$uid"
            requireDb().collection("users").document(uid)
                .update(
                    mapOf(
                        "vipFrameUntilMs" to untilMs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(untilMs)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Central Firestore Real-Time Notifications (Spark-Plan Compatible) ---

    private fun formatSenderHandle(profile: UserPublicProfile?): String {
        val rawUnique = profile?.uniqueId?.trim().orEmpty()
        val cleanUnique = rawUnique.removePrefix("@").removePrefix("#").trim()
        if (cleanUnique.isNotBlank()) return cleanUnique
        val rawNick = profile?.nickname?.trim().orEmpty().replace(" ", "_").lowercase()
        return rawNick.ifBlank { "dost" }
    }

    private suspend fun resolveSenderProfileForNotification(senderProfile: UserPublicProfile?): UserPublicProfile? {
        if (senderProfile != null && senderProfile.uniqueId.isNotBlank()) return senderProfile
        val senderUid = effectiveUidOrNull() ?: return senderProfile
        return runCatching {
            requireDb().collection("users").document(senderUid).get().await()
                .toObject(UserPublicProfile::class.java)
        }.getOrNull() ?: senderProfile
    }

    suspend fun sendUserNotification(
        targetUserId: String,
        type: String,
        senderProfile: UserPublicProfile?,
        title: String,
        body: String
    ) {
        if (isGuestMode || db == null) return
        if (type == "CHAT_MESSAGE" || type == "STORY_REPLY" || type == "STORY_MENTION") return
        val senderUid = effectiveUidOrNull() ?: return
        if (targetUserId.isBlank() || targetUserId == senderUid) return
        runCatching {
            val resolved = resolveSenderProfileForNotification(senderProfile)
            val senderName = resolved?.publicDisplayName()
                ?.ifBlank { resolved.uniqueId }
                .orEmpty()
                .ifBlank { "Dost" }
                .take(60)
            val safeHandle = if (resolved?.isOwnerAccount() == true) OWNER_PUBLIC_DISPLAY_NAME else formatSenderHandle(resolved)
            val safeBody = if (resolved?.isOwnerAccount() == true && body.contains("Arpita", ignoreCase = true)) {
                body.replace("Arpita", safeHandle, ignoreCase = true)
            } else body
            val notifId = UUID.randomUUID().toString()
            val payload = mapOf(
                "type" to type,
                "senderUid" to senderUid,
                "senderName" to senderName,
                "title" to title.take(100),
                "body" to safeBody.take(300),
                "timestamp" to FieldValue.serverTimestamp(),
                "isRead" to false
            )
            requireDb()
                .collection("notifications")
                .document(targetUserId)
                .collection("items")
                .document(notifId)
                .set(payload)
                .await()
        }.onFailure { err ->
            Log.w(REPO_TAG, "Failed to write notification ($type) for $targetUserId", err)
        }
    }

    suspend fun sendStoryReplyNotification(
        targetUserId: String,
        senderProfile: UserPublicProfile?,
        replyText: String
    ) {
        // Story replies are routed directly inside Meri Chats, never into the Notification Bell.
    }

    suspend fun sendPostLikeNotification(
        targetUserId: String,
        senderProfile: UserPublicProfile?
    ) {
        val resolved = resolveSenderProfileForNotification(senderProfile)
        val handle = if (resolved?.isOwnerAccount() == true) OWNER_PUBLIC_DISPLAY_NAME else "@${formatSenderHandle(resolved)}"
        sendUserNotification(
            targetUserId = targetUserId,
            type = "POST_LIKE",
            senderProfile = resolved,
            title = "Dil Ki Baat Liked ❤️",
            body = "$handle liked your Dil Ki Baat post ❤️"
        )
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeUnreadNotifications(): Flow<List<UserNotificationItem>> {
        if (isGuestMode || db == null) {
            return flowOf(emptyList())
        }
        return callbackFlow {
            val uid = effectiveUidOrNull()
            if (uid.isNullOrBlank()) {
                trySend(emptyList())
                close()
                return@callbackFlow
            }
            val worker = Dispatchers.Default.limitedParallelism(1)
            val registration = requireDb().collection("notifications")
                .document(uid)
                .collection("items")
                .whereEqualTo("isRead", false)
                .addSnapshotListener(com.google.firebase.firestore.MetadataChanges.EXCLUDE) { snap, error ->
                    if (error != null) {
                        Log.w(REPO_TAG, "observeUnreadNotifications error: ${error.message}")
                        return@addSnapshotListener
                    }
                    launch(worker) {
                        val items = snap?.documents.orEmpty().mapNotNull { doc ->
                            val isRead = doc.getBoolean("isRead") ?: false
                            val type = doc.getString("type").orEmpty()
                            val title = doc.getString("title").orEmpty()
                            if (isRead ||
                                type == "CHAT_MESSAGE" ||
                                type == "STORY_REPLY" ||
                                type == "STORY_MENTION" ||
                                title.contains("New Message", ignoreCase = true) ||
                                title.contains("New Story Reply", ignoreCase = true) ||
                                title.contains("mention", ignoreCase = true)
                            ) return@mapNotNull null
                            UserNotificationItem(
                                id = doc.id,
                                type = type,
                                senderUid = doc.getString("senderUid").orEmpty(),
                                senderName = doc.getString("senderName").orEmpty(),
                                title = title,
                                body = doc.getString("body").orEmpty(),
                                timestamp = doc.getTimestamp("timestamp"),
                                isRead = false
                            )
                        }.sortedByDescending { it.timestamp?.toDate()?.time ?: 0L }
                        trySend(items)
                    }
                }
            awaitClose { registration.remove() }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllNotifications(): Flow<List<UserNotificationItem>> {
        if (isGuestMode || db == null) {
            return flowOf(emptyList())
        }
        return callbackFlow {
            val uid = effectiveUidOrNull()
            if (uid.isNullOrBlank()) {
                trySend(emptyList())
                close()
                return@callbackFlow
            }
            val worker = Dispatchers.Default.limitedParallelism(1)
            val registration = requireDb().collection("notifications")
                .document(uid)
                .collection("items")
                .limit(100)
                .addSnapshotListener(com.google.firebase.firestore.MetadataChanges.EXCLUDE) { snap, error ->
                    if (error != null) {
                        Log.w(REPO_TAG, "observeAllNotifications error: ${error.message}")
                        return@addSnapshotListener
                    }
                    launch(worker) {
                        val items = snap?.documents.orEmpty().mapNotNull { doc ->
                            val type = doc.getString("type").orEmpty()
                            val title = doc.getString("title").orEmpty()
                            if (type == "CHAT_MESSAGE" ||
                                type == "STORY_REPLY" ||
                                type == "STORY_MENTION" ||
                                title.contains("New Message", ignoreCase = true) ||
                                title.contains("New Story Reply", ignoreCase = true) ||
                                title.contains("mention", ignoreCase = true)
                            ) return@mapNotNull null
                            UserNotificationItem(
                                id = doc.id,
                                type = type,
                                senderUid = doc.getString("senderUid").orEmpty(),
                                senderName = doc.getString("senderName").orEmpty(),
                                title = title,
                                body = doc.getString("body").orEmpty(),
                                timestamp = doc.getTimestamp("timestamp"),
                                isRead = doc.getBoolean("isRead") ?: false
                            )
                        }.sortedByDescending { it.timestamp?.toDate()?.time ?: 0L }
                        trySend(items)
                    }
                }
            awaitClose { registration.remove() }
        }
    }

    suspend fun markNotificationRead(notificationId: String) {
        if (isGuestMode || db == null || notificationId.isBlank()) return
        val uid = effectiveUidOrNull() ?: return
        runCatching {
            requireDb().collection("notifications")
                .document(uid)
                .collection("items")
                .document(notificationId)
                .update("isRead", true)
                .await()
        }.onFailure { err ->
            Log.w(REPO_TAG, "Failed to mark notification $notificationId as read", err)
        }
    }

    suspend fun markAllNotificationsRead() {
        if (isGuestMode || db == null) return
        val uid = effectiveUidOrNull() ?: return
        runCatching {
            val firestore = requireDb()
            val unreadSnap = firestore.collection("notifications")
                .document(uid)
                .collection("items")
                .whereEqualTo("isRead", false)
                .get()
                .await()
            if (unreadSnap.isEmpty) return
            val batch = firestore.batch()
            unreadSnap.documents.forEach { doc ->
                batch.update(doc.reference, "isRead", true)
            }
            batch.commit().await()
        }.onFailure { err ->
            Log.w(REPO_TAG, "Failed to mark all notifications as read", err)
        }
    }

    suspend fun createLinkedProfileForCurrentAccount(
        nickname: String,
        requestedUsername: String,
        avatarIndex: Long = 0L,
        avatarBase64: String? = null
    ): Result<UserPublicProfile> {
        if (db == null) return Result.failure(IllegalStateException("Firestore unavailable."))
        val currentUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("User not authenticated."))
        val authUid = currentUser.uid
        val authEmail = currentUser.email.orEmpty().trim().lowercase()
        val authName = currentUser.displayName.orEmpty()

        val trimmedNick = nickname.trim().take(30)
        if (trimmedNick.length < 2) {
            return Result.failure(IllegalArgumentException("Nickname kam se kam 2 letters ka hona chahiye."))
        }
        if (avatarIndex !in 0L..6L) {
            return Result.failure(IllegalArgumentException("Invalid avatar selection."))
        }
        val normalized = normalizeCustomUsername(requestedUsername)
        if (normalized.isFailure) {
            return Result.failure(normalized.exceptionOrNull()!!)
        }
        val (targetDisplayId, targetKey) = normalized.getOrThrow()
        val targetLowerKey = targetKey.lowercase()
        val newProfileId = "${authUid}_${System.currentTimeMillis()}"
        var path = "users/$newProfileId"

        return try {
            val firestore = requireDb()
            val lookupRef = firestore.collection("unique_ids").document(targetKey)
            val lookupSnap = lookupRef.get().await()
            if (lookupSnap.exists()) {
                return Result.failure(
                    IllegalArgumentException("Yeh username '$targetDisplayId' pehle se kisi aur ne le rakha hai. Kripya koi doosra username chunein.")
                )
            }
            val dupUsersSnap = runCatching {
                firestore.collection("users")
                    .whereEqualTo("usernameLower", targetLowerKey)
                    .limit(5)
                    .get()
                    .await()
            }.getOrNull()
            if (dupUsersSnap != null && !dupUsersSnap.isEmpty) {
                return Result.failure(
                    IllegalArgumentException("Yeh username '$targetDisplayId' pehle se kisi aur ne le rakha hai. Kripya koi doosra username chunein.")
                )
            }

            val userRef = firestore.collection("users").document(newProfileId)
            val privateRef = userRef.collection("private").document("info")

            firestore.runTransaction { tx ->
                val newSnap = tx.get(lookupRef)
                if (newSnap.exists()) {
                    throw IllegalStateException(
                        "Yeh username '$targetDisplayId' pehle se kisi aur ne le rakha hai. Kripya koi doosra username chunein."
                    )
                }
                val createPayload = mutableMapOf<String, Any>(
                    "uid" to newProfileId,
                    "userId" to newProfileId,
                    "ownerUid" to authUid,
                    "name" to trimmedNick,
                    "nickname" to trimmedNick,
                    "nicknameLower" to trimmedNick.lowercase(),
                    "uniqueId" to targetDisplayId,
                    "username" to targetLowerKey,
                    "usernameLower" to targetLowerKey,
                    "avatarIndex" to avatarIndex,
                    "online" to true,
                    "showOnlineStatus" to true,
                    "isCurrentlyOnline" to true,
                    "lastActiveAt" to System.currentTimeMillis(),
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (authEmail.isNotBlank()) {
                    createPayload["email"] = authEmail.take(200)
                }
                if (!avatarBase64.isNullOrBlank() && avatarBase64.length <= 360_000) {
                    createPayload["avatarBase64"] = avatarBase64
                }
                tx.set(userRef, createPayload)

                tx.set(
                    privateRef,
                    mapOf(
                        "userId" to newProfileId,
                        "email" to authEmail.take(200),
                        "googleName" to authName.take(120),
                        "blockedUserIds" to emptyList<String>(),
                        "sukoonUnlocked" to false,
                        "extraMessagesUnlocked" to false,
                        "dailyAiCount" to 0L,
                        "dailyAiDate" to todayDateString(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.set(
                    lookupRef,
                    mapOf(
                        "userId" to newProfileId,
                        "uniqueId" to targetDisplayId,
                        "usernameLower" to targetLowerKey,
                        "nickname" to trimmedNick,
                        "nicknameLower" to trimmedNick.lowercase(),
                        "avatarIndex" to avatarIndex,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            val newUsernameKey = com.example.auth.normalizeUsernameKey(targetDisplayId)
            if (newUsernameKey.length >= 3 && authEmail.isNotBlank() &&
                com.example.auth.hasPasswordProviderLinked(currentUser)
            ) {
                runCatching {
                    com.example.auth.saveUsernameEmailMapping(
                        db = firestore,
                        rawUsername = newUsernameKey,
                        uid = newProfileId,
                        email = authEmail
                    )
                }
            }

            runCatching { assignFoundingVipIfEligible(newProfileId) }

            Result.success(
                UserPublicProfile(
                    id = newProfileId,
                    userId = newProfileId,
                    ownerUid = authUid,
                    email = authEmail,
                    nickname = trimmedNick,
                    nicknameLower = trimmedNick.lowercase(),
                    uniqueId = targetDisplayId,
                    usernameLower = targetLowerKey,
                    avatarIndex = avatarIndex,
                    avatarBase64 = avatarBase64,
                    online = true
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalArgumentException) {
            Result.failure(e)
        } catch (e: IllegalStateException) {
            Result.failure(e)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    companion object {
        suspend fun fetchLinkedProfilesForGoogleAccount(
            db: FirebaseFirestore?,
            email: String,
            ownerUid: String
        ): Result<List<UserPublicProfile>> {
            if (db == null) return Result.success(emptyList())
            val merged = LinkedHashMap<String, UserPublicProfile>()
            return try {
                val cleanEmail = email.trim()
                if (cleanEmail.isNotBlank()) {
                    runCatching {
                        val byEmail = db.collection("users")
                            .whereEqualTo("email", cleanEmail)
                            .limit(20)
                            .get()
                            .await()
                        byEmail.toObjects(
                            UserPublicProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).forEach { profile ->
                            val id = profile.userId.ifBlank { profile.id }
                            if (id.isNotBlank()) merged[id] = profile
                        }
                    }
                    val lowerEmail = cleanEmail.lowercase()
                    if (lowerEmail != cleanEmail) {
                        runCatching {
                            val byLower = db.collection("users")
                                .whereEqualTo("email", lowerEmail)
                                .limit(20)
                                .get()
                                .await()
                            byLower.toObjects(
                                UserPublicProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            ).forEach { profile ->
                                val id = profile.userId.ifBlank { profile.id }
                                if (id.isNotBlank()) merged[id] = profile
                            }
                        }
                    }
                }
                if (ownerUid.isNotBlank()) {
                    runCatching {
                        val byOwner = db.collection("users")
                            .whereEqualTo("ownerUid", ownerUid)
                            .limit(20)
                            .get()
                            .await()
                        byOwner.toObjects(
                            UserPublicProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).forEach { profile ->
                            val id = profile.userId.ifBlank { profile.id }
                            if (id.isNotBlank()) merged[id] = profile
                        }
                    }
                    if (!merged.containsKey(ownerUid)) {
                        runCatching {
                            val primarySnap = db.collection("users").document(ownerUid).get().await()
                            primarySnap.toObject(
                                UserPublicProfile::class.java,
                                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                            )?.let { profile ->
                                val id = profile.userId.ifBlank { profile.id }
                                if (id.isNotBlank()) merged[id] = profile
                            }
                        }
                    }
                }
                Result.success(merged.values.toList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    // ==================== LISTENER MODE, AUTO-ROUTING, RATING & WALLET ====================

    suspend fun updateListenerSettings(
        listenerMode: Boolean,
        listenerStatus: String,
        listenerTopics: List<String>,
        listenerLanguages: List<String> = emptyList()
    ): Result<Unit> {
        val cleanStatus = if (listenerStatus == "BUSY") "BUSY" else "ONLINE"
        val cleanTopics = listenerTopics.distinct().take(10)
        val cleanLanguages = listenerLanguages.distinct().take(5)
        if (isGuestMode || db == null) {
            guestPublicProfile.value = guestPublicProfile.value?.copy(
                listenerMode = listenerMode,
                listenerStatus = cleanStatus,
                listenerTopics = cleanTopics,
                listenerLanguages = cleanLanguages,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        val uid = requireUserId()
        val path = "users/$uid"
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "listenerMode" to listenerMode,
                    "listenerStatus" to cleanStatus,
                    "listenerTopics" to cleanTopics,
                    "listenerLanguages" to cleanLanguages,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveUpiId(upiId: String): Result<Unit> {
        val cleaned = upiId.trim().take(120)
        if (cleaned.length < 3 || !cleaned.contains("@")) {
            return Result.failure(IllegalArgumentException("Valid UPI ID daalein (jaise: name@okaxis)."))
        }
        if (isGuestMode || db == null) {
            guestPublicProfile.value = guestPublicProfile.value?.copy(
                upiId = cleaned,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        val uid = requireUserId()
        val path = "users/$uid"
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "upiId" to cleaned,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementOwnListenerSessions(delta: Long = 1L): Result<Unit> {
        if (delta <= 0L) return Result.success(Unit)
        if (isGuestMode || db == null) {
            val cur = guestPublicProfile.value
            if (cur != null) {
                guestPublicProfile.value = cur.copy(
                    listenerSessionsCount = cur.listenerSessionsCount + delta,
                    updatedAt = Timestamp.now()
                )
            }
            return Result.success(Unit)
        }
        val uid = requireUserId()
        val path = "users/$uid"
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "listenerSessionsCount" to FieldValue.increment(delta),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun incrementOwnPaidTalkMinutes(delta: Long = 1L): Result<Unit> {
        if (delta <= 0L) return Result.success(Unit)
        if (isGuestMode || db == null) {
            val cur = guestPublicProfile.value
            if (cur != null) {
                guestPublicProfile.value = cur.copy(
                    paidTalkMinutes = cur.paidTalkMinutes + delta,
                    updatedAt = Timestamp.now()
                )
            }
            return Result.success(Unit)
        }
        val uid = requireUserId()
        val path = "users/$uid"
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "paidTalkMinutes" to FieldValue.increment(delta),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun rateListener(listenerUid: String, stars: Int): Result<Double> {
        val clampedStars = stars.coerceIn(1, 5)
        if (listenerUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Listener ID invalid hai."))
        }
        if (isGuestMode || db == null) {
            return Result.success(clampedStars.toDouble())
        }
        val myUid = requireUserId()
        if (myUid == listenerUid) {
            return Result.failure(IllegalArgumentException("Aap khud ko rate nahi kar sakte."))
        }
        val firestore = requireDb()
        val targetRef = firestore.collection("users").document(listenerUid)
        val path = targetRef.path
        return try {
            val newAverage = firestore.runTransaction { tx ->
                val snap = tx.get(targetRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Listener profile nahi mili.")
                }
                val isListener = snap.getBoolean("listenerMode") ?: false
                if (!isListener) {
                    throw IllegalStateException("Is user ka Listener Mode active nahi hai.")
                }
                val prevSum = snap.getLong("ratingSum") ?: 0L
                val prevCount = snap.getLong("ratingCount") ?: 0L
                val nextCount = prevCount + 1L
                val nextSum = prevSum + clampedStars.toLong()
                val avg = kotlin.math.round((nextSum.toDouble() / nextCount.toDouble()) * 10.0) / 10.0
                tx.update(
                    targetRef,
                    mapOf(
                        "ratingSum" to nextSum,
                        "ratingCount" to nextCount,
                        "listenerRating" to avg,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                avg
            }.await()
            Result.success(newAverage)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeMyRewardClaims(): Flow<List<RewardClaim>> {
        if (isGuestMode || db == null) {
            return guestRewardClaims
        }
        return flow {
            val uid = requireUserId()
            val path = "reward_claims"
            emitAll(
                requireDb().collection("reward_claims")
                    .whereEqualTo("uid", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(RewardClaim::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.timestamp?.toDate()?.time ?: 0L }
                    }
                    .flowOn(Dispatchers.Default)
                    .handleStreamErrors(OperationType.LIST, path, uid)
            )
        }
    }

    suspend fun submitRewardClaim(
        myProfile: UserPublicProfile,
        upiId: String,
        amount: Long,
        sessionsCount: Long,
        likesCount: Long,
        minWithdrawalRs: Long = MIN_REWARD_WITHDRAWAL_RS,
        postIds: List<String> = emptyList(),
        paidTalkMinutes: Long = 0L
    ): Result<String> {
        val cleanUpi = upiId.trim().take(120)
        val cleanPostIds = postIds.filter { it.isNotBlank() }.distinct().take(50)
        if (cleanUpi.length < 3 || !cleanUpi.contains("@")) {
            return Result.failure(IllegalArgumentException("Pehle apni valid UPI ID save karein."))
        }
        if (amount < minWithdrawalRs) {
            return Result.failure(IllegalArgumentException("Minimum withdrawal ₹$minWithdrawalRs hai."))
        }
        if (isGuestMode || db == null) {
            val claim = RewardClaim(
                id = UUID.randomUUID().toString(),
                uid = GUEST_UID,
                username = myProfile.uniqueId,
                email = "",
                upiId = cleanUpi,
                amount = amount,
                sessionsCount = sessionsCount,
                likesCount = likesCount,
                listenerRating = myProfile.computedListenerRating(),
                postIds = cleanPostIds,
                paidTalkMinutes = paidTalkMinutes,
                status = "pending",
                timestamp = Timestamp.now()
            )
            guestRewardClaims.value = listOf(claim) + guestRewardClaims.value
            if (cleanPostIds.isNotEmpty()) {
                val idSet = cleanPostIds.toSet()
                guestConfessions.value = guestConfessions.value.map { post ->
                    if (post.id in idSet) post.copy(rewardClaimed = true) else post
                }
            }
            return Result.success(claim.id)
        }
        val uid = requireUserId()
        val email = (myProfile.email.ifBlank { auth.currentUser?.email.orEmpty() }).take(200)
        val firestore = requireDb()
        val docRef = firestore.collection("reward_claims").document()
        val path = docRef.path
        return try {
            val payload = hashMapOf<String, Any>(
                "uid" to uid,
                "username" to myProfile.uniqueId.ifBlank { myProfile.publicDisplayName() }.take(60),
                "userName" to myProfile.publicDisplayName().take(60),
                "email" to email,
                "upiId" to cleanUpi,
                "amount" to amount,
                "sessionsCount" to sessionsCount.coerceAtLeast(0L),
                "likesCount" to likesCount.coerceAtLeast(0L),
                "listenerRating" to myProfile.computedListenerRating(),
                "postIds" to cleanPostIds,
                "paidTalkMinutes" to paidTalkMinutes.coerceAtLeast(0L),
                "status" to "pending",
                "timestamp" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            cleanPostIds.forEach { postId ->
                runCatching {
                    firestore.collection("confessions").document(postId)
                        .update("rewardClaimed", true)
                        .await()
                }
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeOnlineListeners(): Flow<List<UserPublicProfile>> {
        if (isGuestMode || db == null) {
            return flowOf(guestDemoUsers)
        }
        val path = "users"
        return requireDb().collection("users")
            .whereEqualTo("listenerMode", true)
            .limit(100)
            .snapshots()
            .map { snap ->
                snap.toObjects(UserPublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filterNot { it.isOwnerAccount() }
                    .sortedWith(
                        compareByDescending<UserPublicProfile> { it.effectiveIsOnline() && it.listenerStatus == "ONLINE" }
                            .thenByDescending { it.computedListenerRating() }
                            .thenByDescending { it.listenerSessionsCount }
                    )
            }
            .flowOn(Dispatchers.Default)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(REPO_TAG, "observeOnlineListeners warning: ${err.message}")
                emit(emptyList())
            }
    }

    suspend fun createLiveListenerRequest(
        myProfile: UserPublicProfile,
        mood: String
    ): Result<String> {
        val cleanMood = mood.trim().ifBlank { "🌿 Zindagi & Sukoon" }.take(80)
        val hideId = myProfile.hideIdInSukoon
        val displayReqName = if (hideId) ANONYMOUS_USER_SESSION_NAME else myProfile.nickname.ifBlank { "Dost" }.take(40)
        val displayReqUnique = if (hideId) ANONYMOUS_SESSION_HANDLE else myProfile.uniqueId.ifBlank { "#SUK0000" }
        val displayReqAvatarIdx = if (hideId) 0L else myProfile.avatarIndex.coerceIn(0L, 6L)
        if (isGuestMode || db == null) {
            val req = LiveListenerRequest(
                id = UUID.randomUUID().toString(),
                requesterId = GUEST_UID,
                requesterName = displayReqName,
                requesterUniqueId = displayReqUnique,
                requesterAvatarIndex = displayReqAvatarIdx,
                mood = cleanMood,
                status = "waiting",
                createdAtMs = System.currentTimeMillis(),
                createdAt = Timestamp.now(),
                updatedAt = Timestamp.now()
            )
            guestLiveRequests.value = listOf(req) + guestLiveRequests.value
            return Result.success(req.id)
        }
        val uid = requireUserId()
        val docRef = requireDb().collection("live_listener_requests").document()
        val path = docRef.path
        return try {
            val payload = mutableMapOf<String, Any>(
                "requesterId" to uid,
                "requesterName" to displayReqName,
                "requesterUniqueId" to displayReqUnique,
                "requesterAvatarIndex" to displayReqAvatarIdx,
                "mood" to cleanMood,
                "status" to "waiting",
                "createdAtMs" to System.currentTimeMillis(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!hideId && !myProfile.avatarBase64.isNullOrBlank() && myProfile.avatarBase64.length <= 360_000) {
                payload["requesterAvatarBase64"] = myProfile.avatarBase64
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeLiveListenerRequest(requestId: String): Flow<LiveListenerRequest?> {
        if (requestId.isBlank()) return flowOf(null)
        if (isGuestMode || db == null) {
            return guestLiveRequests.map { list -> list.firstOrNull { it.id == requestId } }
        }
        val docRef = requireDb().collection("live_listener_requests").document(requestId)
        return docRef.snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(LiveListenerRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(REPO_TAG, "observeLiveListenerRequest error: ${err.message}")
                emit(null)
            }
    }

    fun observeWaitingListenerRequests(): Flow<List<LiveListenerRequest>> {
        if (isGuestMode || db == null) {
            return guestLiveRequests.map { list -> list.filter { it.status == "waiting" } }
        }
        val uid = requireUserId()
        return requireDb().collection("live_listener_requests")
            .whereEqualTo("status", "waiting")
            .limit(50)
            .snapshots()
            .map { snap ->
                val nowMs = System.currentTimeMillis()
                snap.toObjects(LiveListenerRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .filter { req ->
                        req.requesterId != uid &&
                            req.status == "waiting" &&
                            (nowMs - req.createdAtMs) <= 60_000L
                    }
                    .sortedByDescending { it.createdAtMs }
            }
            .flowOn(Dispatchers.Default)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(REPO_TAG, "observeWaitingListenerRequests error: ${err.message}")
                emit(emptyList())
            }
    }

    suspend fun acceptLiveListenerRequest(
        myProfile: UserPublicProfile,
        request: LiveListenerRequest
    ): Result<String> {
        if (isGuestMode || db == null) {
            val chatId = pairIdFor(GUEST_UID, request.requesterId)
            return Result.success(chatId)
        }
        val uid = requireUserId()
        if (request.requesterId == uid) {
            return Result.failure(IllegalArgumentException("Apni hi request accept nahi kar sakte."))
        }
        val firestore = requireDb()
        val reqRef = firestore.collection("live_listener_requests").document(request.id)
        val chatId = pairIdFor(uid, request.requesterId)
        val path = reqRef.path
        return try {
            firestore.runTransaction { tx ->
                val snap = tx.get(reqRef)
                if (!snap.exists()) {
                    throw IllegalStateException("Ye live request ab available nahi hai.")
                }
                val currentStatus = snap.getString("status") ?: ""
                if (currentStatus != "waiting") {
                    throw IllegalStateException("Kisi aur saathi ne ye request pehle hi accept kar li hai.")
                }
                val acceptedName = if (myProfile.hideIdInSukoon) {
                    ANONYMOUS_LISTENER_SESSION_NAME
                } else {
                    myProfile.nickname.ifBlank { "Saathi" }.take(40)
                }
                tx.update(
                    reqRef,
                    mapOf(
                        "status" to "matched",
                        "acceptedByUid" to uid,
                        "acceptedByName" to acceptedName,
                        "chatId" to chatId,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            // Clear any conflicting PENDING chat_request so private_chats/{chatId}/messages opens immediately
            runCatching {
                val chatReqRef = firestore.collection("chat_requests").document(chatId)
                val chatReqSnap = chatReqRef.get().await()
                if (chatReqSnap.exists() && chatReqSnap.getString("status") != "ACCEPTED") {
                    val receiver = chatReqSnap.getString("receiverId") ?: ""
                    if (receiver == uid) {
                        chatReqRef.update(
                            mapOf(
                                "status" to "ACCEPTED",
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        ).await()
                    } else {
                        chatReqRef.delete().await()
                    }
                }
            }

            val reqIsAnon = request.requesterUniqueId == ANONYMOUS_SESSION_HANDLE
            val requesterProfile = UserPublicProfile(
                userId = request.requesterId,
                nickname = if (reqIsAnon) ANONYMOUS_USER_SESSION_NAME else request.requesterName.ifBlank { "Dost" },
                uniqueId = if (reqIsAnon) ANONYMOUS_SESSION_HANDLE else request.requesterUniqueId.ifBlank { "#SUK0000" },
                avatarIndex = if (reqIsAnon) 0L else request.requesterAvatarIndex,
                avatarBase64 = if (reqIsAnon) null else request.requesterAvatarBase64
            )
            val listenerEffectiveProfile = if (myProfile.hideIdInSukoon) {
                myProfile.copy(
                    nickname = ANONYMOUS_LISTENER_SESSION_NAME,
                    uniqueId = ANONYMOUS_SESSION_HANDLE,
                    avatarIndex = 0L,
                    avatarBase64 = null
                )
            } else myProfile
            createOrGetPrivateChat(
                myProfile = listenerEffectiveProfile,
                friendProfile = requesterProfile,
                listenerChat = true,
                listenerId = uid,
                listenerMood = request.mood
            ).getOrThrow()

            // Award +1 session credit to the Listener who accepted
            runCatching {
                incrementOwnListenerSessions(1L)
            }

            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLiveListenerRequestStatus(requestId: String, status: String): Result<Unit> {
        val cleanStatus = if (status == "timeout") "timeout" else "cancelled"
        if (requestId.isBlank()) return Result.success(Unit)
        if (isGuestMode || db == null) {
            guestLiveRequests.value = guestLiveRequests.value.map {
                if (it.id == requestId) it.copy(status = cleanStatus) else it
            }
            return Result.success(Unit)
        }
        val path = "live_listener_requests/$requestId"
        return try {
            requireDb().collection("live_listener_requests").document(requestId).update(
                mapOf(
                    "status" to cleanStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "updateLiveListenerRequestStatus warning ($path): ${e.message}")
            Result.failure(e)
        }
    }

    // ==================== OWNER ESCALATION, MODERATION & MASTER CONTROL PANEL ====================

    suspend fun escalateListenerChatToOwner(
        myProfile: UserPublicProfile,
        listenerProfile: UserPublicProfile?,
        userMessagePreview: String,
        mood: String = "",
        chatId: String = ""
    ): Result<Unit> {
        val nowMs = System.currentTimeMillis()
        val displayName = myProfile.publicDisplayName().take(60)
        val preview = userMessagePreview.trim().ifBlank { "Mujhe abhi Sukoon Listener se baat karni hai" }.take(250)
        val listenerName = listenerProfile?.publicDisplayName().orEmpty().take(60)
        val notifBody = "$displayName ko abhi baat karni hai${if (mood.isNotBlank()) " ($mood)" else ""}"

        if (isGuestMode || db == null) {
            val esc = OwnerEscalationNotification(
                id = UUID.randomUUID().toString(),
                toEmail = OWNER_EMAIL,
                type = "owner_listener_escalation",
                title = "🔔 Direct Listener Request",
                message = notifBody,
                isRead = false,
                timestamp = nowMs,
                userId = myProfile.userId,
                userName = displayName,
                userUniqueId = myProfile.uniqueId,
                chatId = chatId,
                listenerId = listenerProfile?.userId.orEmpty(),
                listenerName = listenerName,
                mood = mood,
                createdAt = Timestamp.now()
            )
            guestOwnerEscalations.value = listOf(esc) + guestOwnerEscalations.value
            return Result.success(Unit)
        }

        val uid = requireUserId()
        val firestore = requireDb()
        var path = "owner_notifications"
        return try {
            // 1. Route conversation directly to Owner's Host Inbox while preserving Owner's manual Auto-Reply toggle
            val threadRef = firestore.collection("host_chats").document(uid)
            val threadSnap = runCatching { threadRef.get().await() }.getOrNull()
            val existingMode = threadSnap?.getString("mode")?.takeIf { it == "AI" || it == "HUMAN" } ?: "AI"
            val escalatedText = "🔔 [Listener Escalation${if (mood.isNotBlank()) " • $mood" else ""}]: $preview"
            if (threadSnap == null || !threadSnap.exists()) {
                path = threadRef.path
                threadRef.set(
                    mapOf(
                        "userId" to uid,
                        "userName" to myProfile.nickname.ifBlank { "Dost" }.take(30),
                        "userUniqueId" to myProfile.uniqueId.ifBlank { "#SUK0000" },
                        "userAvatarIndex" to myProfile.avatarIndex.coerceIn(0L, 6L),
                        "mode" to "AI",
                        "aiStyle" to "Dil Se Sukoon",
                        "lastMessage" to escalatedText,
                        "lastMessageBy" to "USER",
                        "lastUserMessageAt" to FieldValue.serverTimestamp(),
                        "unreadForOwner" to 1L,
                        "escalatedFromListener" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                path = threadRef.path
                threadRef.update(
                    mapOf(
                        "userName" to myProfile.nickname.ifBlank { "Dost" }.take(30),
                        "userUniqueId" to myProfile.uniqueId.ifBlank { "#SUK0000" },
                        "userAvatarIndex" to myProfile.avatarIndex.coerceIn(0L, 6L),
                        "mode" to existingMode,
                        "lastMessage" to escalatedText,
                        "lastMessageBy" to "USER",
                        "lastUserMessageAt" to FieldValue.serverTimestamp(),
                        "unreadForOwner" to FieldValue.increment(1L),
                        "escalatedFromListener" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            val msgRef = threadRef.collection("messages").document()
            path = msgRef.path
            msgRef.set(
                mapOf(
                    "userId" to uid,
                    "senderId" to uid,
                    "senderName" to displayName.take(40),
                    "senderRole" to "USER",
                    "style" to "Dil Se Sukoon",
                    "text" to escalatedText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 2. Write live escalation notification for Official Host
            val notifRef = firestore.collection("owner_notifications").document()
            path = notifRef.path
            notifRef.set(
                mapOf(
                    "toEmail" to OWNER_EMAIL,
                    "type" to "owner_listener_escalation",
                    "title" to "🔔 Direct Listener Request",
                    "message" to notifBody.take(500),
                    "isRead" to false,
                    "timestamp" to nowMs,
                    "userId" to uid,
                    "userName" to displayName,
                    "userUniqueId" to myProfile.uniqueId.take(40),
                    "chatId" to chatId.take(260),
                    "listenerId" to listenerProfile?.userId.orEmpty().take(128),
                    "listenerName" to listenerName,
                    "mood" to mood.take(80),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "escalateListenerChatToOwner error ($path): ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun submitHelpCenterTicket(
        myProfile: UserPublicProfile,
        categoryTag: String,
        rawMessage: String
    ): Result<Unit> {
        val cleanTag = categoryTag.trim().ifBlank { "🐛 App mein Kami / Bug" }.take(60)
        val trimmed = rawMessage.trim().take(1000)
        if (trimmed.length < 6) {
            return Result.failure(IllegalArgumentException("Kripya apni samasya kam se kam 6 characters mein likhein."))
        }
        val nowMs = System.currentTimeMillis()
        val displayName = myProfile.publicDisplayName().ifBlank { "Dost" }.take(60)
        val safeThreadName = myProfile.nickname.trim().ifBlank { "Dost" }.let {
            if (it.length < 2) "Dost" else it.take(30)
        }
        val safeSenderName = displayName.let { if (it.length < 2) "Dost" else it.take(40) }
        val safeUniqueId = myProfile.uniqueId.ifBlank { "#SUK0000" }.take(40)
        val ticketText = "🆘 [Help Center • $cleanTag]: $trimmed".take(1950)
        val ackText = "⏳ Aapka message darj ho gaya hai — Official Host 👑 24 se 48 ghante ke andar aapko jawab denge."

        if (isGuestMode || db == null) {
            val esc = OwnerEscalationNotification(
                id = UUID.randomUUID().toString(),
                toEmail = OWNER_EMAIL,
                type = "owner_listener_escalation",
                title = "🆘 Help & Bug • ${cleanTag.take(40)}",
                message = "$displayName: $trimmed".take(500),
                isRead = false,
                timestamp = nowMs,
                userId = myProfile.userId,
                userName = displayName,
                userUniqueId = safeUniqueId,
                chatId = "help_center",
                listenerId = "support",
                listenerName = "Help Center",
                mood = cleanTag.take(80),
                createdAt = Timestamp.now()
            )
            guestOwnerEscalations.value = listOf(esc) + guestOwnerEscalations.value
            return Result.success(Unit)
        }

        val uid = requireUserId()
        val firestore = requireDb()
        var path = "host_chats/$uid"
        return try {
            val threadRef = firestore.collection("host_chats").document(uid)
            val threadSnap = runCatching { threadRef.get().await() }.getOrNull()
            if (threadSnap == null || !threadSnap.exists()) {
                threadRef.set(
                    mapOf(
                        "userId" to uid,
                        "userName" to safeThreadName,
                        "userUniqueId" to safeUniqueId,
                        "userAvatarIndex" to myProfile.avatarIndex.coerceIn(0L, 6L),
                        "mode" to "HUMAN",
                        "aiStyle" to "Dil Se Sukoon",
                        "lastMessage" to ticketText,
                        "lastMessageBy" to "USER",
                        "lastUserMessageAt" to FieldValue.serverTimestamp(),
                        "unreadForOwner" to 1L,
                        "escalatedFromListener" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                threadRef.update(
                    mapOf(
                        "userName" to safeThreadName,
                        "userUniqueId" to safeUniqueId,
                        "userAvatarIndex" to myProfile.avatarIndex.coerceIn(0L, 6L),
                        "mode" to "HUMAN",
                        "lastMessage" to ticketText,
                        "lastMessageBy" to "USER",
                        "lastUserMessageAt" to FieldValue.serverTimestamp(),
                        "unreadForOwner" to FieldValue.increment(1L),
                        "escalatedFromListener" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            // 1. User's Help Center ticket message
            val userMsgRef = threadRef.collection("messages").document()
            path = userMsgRef.path
            userMsgRef.set(
                mapOf(
                    "userId" to uid,
                    "senderId" to uid,
                    "senderName" to safeSenderName,
                    "senderRole" to "USER",
                    "style" to "Dil Se Sukoon",
                    "text" to ticketText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 2. Automatic 24-48h acknowledgment message (senderRole=AI complies with Firestore rules)
            val ackMsgRef = threadRef.collection("messages").document()
            path = ackMsgRef.path
            ackMsgRef.set(
                mapOf(
                    "userId" to uid,
                    "senderId" to "official_host_ack",
                    "senderName" to "Official Host 👑",
                    "senderRole" to "AI",
                    "style" to "Dil Se Sukoon",
                    "text" to ackText,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // 3. Dedicated Owner alert routed into Help & Bug Reports section
            val notifRef = firestore.collection("owner_notifications").document()
            path = notifRef.path
            notifRef.set(
                mapOf(
                    "toEmail" to OWNER_EMAIL,
                    "type" to "owner_listener_escalation",
                    "title" to "🆘 Help & Bug • ${cleanTag.take(40)}",
                    "message" to "$displayName: $trimmed".take(500),
                    "isRead" to false,
                    "timestamp" to nowMs,
                    "userId" to uid,
                    "userName" to displayName,
                    "userUniqueId" to safeUniqueId,
                    "chatId" to "help_center",
                    "listenerId" to "support",
                    "listenerName" to "Help Center",
                    "mood" to cleanTag.take(80),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "submitHelpCenterTicket error ($path): ${e.message}")
            Result.failure(e)
        }
    }

    fun observeOwnerEscalations(): Flow<List<OwnerEscalationNotification>> {
        if (isGuestMode || db == null) return guestOwnerEscalations
        return requireDb().collection("owner_notifications")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(OwnerEscalationNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.copy(id = doc.id)
                    }.getOrNull()
                }.sortedByDescending { it.timestamp }
            }
            .flowOn(Dispatchers.Default)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(REPO_TAG, "observeOwnerEscalations warning: ${err.message}")
                emit(emptyList())
            }
    }

    suspend fun markOwnerEscalationRead(notifId: String) {
        if (notifId.isBlank()) return
        if (isGuestMode || db == null) {
            guestOwnerEscalations.value = guestOwnerEscalations.value.map {
                if (it.id == notifId) it.copy(isRead = true) else it
            }
            return
        }
        runCatching {
            requireDb().collection("owner_notifications").document(notifId)
                .update("isRead", true)
                .await()
        }.onFailure { err ->
            Log.w(REPO_TAG, "markOwnerEscalationRead warning: ${err.message}")
        }
    }

    fun observeAllUsersForOwner(): Flow<List<UserPublicProfile>> {
        if (isGuestMode || db == null) return flowOf(guestDemoUsers)
        return requireDb().collection("users")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(UserPublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.let { prof -> prof.copy(id = doc.id, userId = prof.userId.ifBlank { doc.id }) }
                    }.getOrNull()
                }.sortedByDescending {
                    it.updatedAt?.toDate()?.time ?: it.createdAt?.toDate()?.time ?: 0L
                }
            }
            .flowOn(Dispatchers.Default)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(REPO_TAG, "observeAllUsersForOwner warning: ${err.message}")
                emit(emptyList())
            }
    }

    suspend fun setUserBlockedByOwner(targetUserId: String, blocked: Boolean): Result<Unit> {
        if (targetUserId.isBlank() || isGuestMode || db == null) return Result.success(Unit)
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            requireDb().collection("users").document(targetUserId)
                .update(
                    mapOf(
                        "blockedByOwner" to blocked,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun setUserListenerByOwner(targetUserId: String, enabled: Boolean): Result<Unit> {
        if (targetUserId.isBlank() || isGuestMode || db == null) return Result.success(Unit)
        val path = "users/$targetUserId"
        return try {
            requireUserId()
            requireDb().collection("users").document(targetUserId)
                .update(
                    mapOf(
                        "listenerMode" to enabled,
                        "listenerStatus" to (if (enabled) "ONLINE" else "BUSY"),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeAllRewardClaimsForOwner(): Flow<List<RewardClaim>> {
        if (isGuestMode || db == null) return guestRewardClaims
        return requireDb().collection("reward_claims")
            .snapshots()
            .map { snap ->
                snap.documents.mapNotNull { doc ->
                    runCatching {
                        doc.toObject(RewardClaim::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?.copy(id = doc.id)
                    }.getOrNull()
                }.sortedWith(
                    compareBy<RewardClaim> {
                        when (it.status.lowercase(Locale.US)) {
                            "pending" -> 0
                            "paid" -> 1
                            else -> 2
                        }
                    }.thenByDescending { it.timestamp?.toDate()?.time ?: 0L }
                )
            }
            .flowOn(Dispatchers.Default)
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(REPO_TAG, "observeAllRewardClaimsForOwner warning: ${err.message}")
                emit(emptyList())
            }
    }

    suspend fun updateRewardClaimStatus(claimId: String, newStatus: String): Result<Unit> {
        val cleanStatus = newStatus.trim().lowercase(Locale.US)
        if (claimId.isBlank() || cleanStatus !in listOf("pending", "paid", "rejected")) {
            return Result.failure(IllegalArgumentException("Invalid payout status"))
        }
        if (isGuestMode || db == null) {
            var postIdsToLock = emptyList<String>()
            guestRewardClaims.value = guestRewardClaims.value.map {
                if (it.id == claimId) {
                    postIdsToLock = it.postIds
                    it.copy(status = cleanStatus)
                } else it
            }
            if (cleanStatus == "paid" && postIdsToLock.isNotEmpty()) {
                val idSet = postIdsToLock.toSet()
                guestConfessions.value = guestConfessions.value.map { post ->
                    if (post.id in idSet) post.copy(rewardClaimed = true) else post
                }
            }
            return Result.success(Unit)
        }
        val path = "reward_claims/$claimId"
        return try {
            requireUserId()
            val firestore = requireDb()
            val claimRef = firestore.collection("reward_claims").document(claimId)
            claimRef.update("status", cleanStatus).await()
            if (cleanStatus == "paid") {
                runCatching {
                    val claimSnap = claimRef.get().await()
                    val claimedPostIds = (claimSnap.get("postIds") as? List<*>)
                        ?.mapNotNull { it as? String }
                        ?.filter { it.isNotBlank() }
                        .orEmpty()
                    claimedPostIds.forEach { postId ->
                        runCatching {
                            firestore.collection("confessions").document(postId)
                                .update("rewardClaimed", true)
                                .await()
                        }
                    }
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeLiveSettings(): Flow<LiveSettings> {
        if (isGuestMode || db == null) return guestLiveSettings
        return requireDb().collection("app_config").document("live_settings")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) {
                    LiveSettings()
                } else {
                    val postLikeTarget = (snap.getLong("postLikeTarget") ?: 500L).toInt().coerceAtLeast(1)
                    val postRewardAmount = (snap.getLong("postRewardAmount") ?: 51L).toInt().coerceAtLeast(1)
                    val listenerRate = (snap.getDouble("listenerRatePer10Min") ?: snap.getLong("listenerRatePer10Min")?.toDouble() ?: 0.50).coerceAtLeast(0.0)
                    val minWithdrawal = (snap.getLong("minWithdrawalAmount") ?: 51L).toInt().coerceAtLeast(1)
                    val bannerEnabled = snap.getBoolean("bannerEnabled") ?: false
                    val bannerText = snap.getString("bannerText").orEmpty()
                    val isRewardsClaimEnabled = snap.getBoolean("isRewardsClaimEnabled") ?: true
                    val isGupShupGamesEnabled = snap.getBoolean("isGupShupGamesEnabled") ?: true
                    val updatedAt = snap.getTimestamp("updatedAt")
                    val updatedBy = snap.getString("updatedBy").orEmpty()
                    LiveSettings(
                        postLikeTarget = postLikeTarget,
                        postRewardAmount = postRewardAmount,
                        listenerRatePer10Min = listenerRate,
                        minWithdrawalAmount = minWithdrawal,
                        bannerEnabled = bannerEnabled,
                        bannerText = bannerText,
                        isRewardsClaimEnabled = isRewardsClaimEnabled,
                        isGupShupGamesEnabled = isGupShupGamesEnabled,
                        updatedAt = updatedAt,
                        updatedBy = updatedBy
                    )
                }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(REPO_TAG, "observeLiveSettings warning: ${err.message}")
                emit(LiveSettings())
            }
    }

    suspend fun updateLiveSettings(settings: LiveSettings): Result<Unit> {
        if (isGuestMode || db == null) {
            guestLiveSettings.value = settings
            return Result.success(Unit)
        }
        val path = "app_config/live_settings"
        return try {
            requireUserId()
            val data = mapOf(
                "postLikeTarget" to settings.postLikeTarget,
                "postRewardAmount" to settings.postRewardAmount,
                "listenerRatePer10Min" to settings.listenerRatePer10Min,
                "minWithdrawalAmount" to settings.minWithdrawalAmount,
                "bannerEnabled" to settings.bannerEnabled,
                "bannerText" to settings.bannerText.take(500),
                "isRewardsClaimEnabled" to settings.isRewardsClaimEnabled,
                "isGupShupGamesEnabled" to settings.isGupShupGamesEnabled,
                "updatedBy" to OWNER_EMAIL,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            requireDb().collection("app_config").document("live_settings")
                .set(data, SetOptions.merge())
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeRewardsConfig(): Flow<RewardsConfig> {
        if (isGuestMode || db == null) return flowOf(RewardsConfig())
        return requireDb().collection("app_config").document("rewards")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) RewardsConfig()
                else {
                    val likeGoal = (snap.getLong("likeGoalPerPost") ?: DEFAULT_LIKE_GOAL_PER_POST).coerceAtLeast(1L)
                    val postReward = (snap.getDouble("postRewardRs") ?: snap.getLong("postRewardRs")?.toDouble() ?: DEFAULT_POST_REWARD_RS).coerceAtLeast(0.0)
                    val talkRate = (snap.getDouble("talkRatePerMinRs") ?: snap.getLong("talkRatePerMinRs")?.toDouble() ?: DEFAULT_TALK_RATE_PER_MIN_RS).coerceAtLeast(0.0)
                    val minWithdraw = (snap.getLong("minWithdrawalRs") ?: MIN_REWARD_WITHDRAWAL_RS).coerceAtLeast(1L)
                    val freeIntro = (snap.getLong("freeIntroMinutes") ?: DEFAULT_FREE_INTRO_MINUTES).coerceAtLeast(0L)
                    RewardsConfig(
                        likeGoalPerPost = likeGoal,
                        postRewardRs = postReward,
                        talkRatePerMinRs = talkRate,
                        minWithdrawalRs = minWithdraw,
                        freeIntroMinutes = freeIntro
                    )
                }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(REPO_TAG, "observeRewardsConfig warning: ${err.message}")
                emit(RewardsConfig())
            }
    }

    fun observeGlobalNotice(): Flow<GlobalNotice?> {
        if (isGuestMode || db == null) return guestGlobalNotice
        return requireDb().collection("app_config").document("global_notice")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else runCatching {
                    snap.toObject(GlobalNotice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?.copy(id = snap.id)
                }.getOrNull()
            }
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(REPO_TAG, "observeGlobalNotice warning: ${err.message}")
                emit(null)
            }
    }

    suspend fun publishGlobalNotice(message: String): Result<Unit> {
        val cleanMsg = message.trim().take(500)
        if (cleanMsg.isEmpty()) {
            return Result.failure(IllegalArgumentException("Notice message khali nahi ho sakta."))
        }
        if (isGuestMode || db == null) {
            guestGlobalNotice.value = GlobalNotice(
                id = "global_notice",
                message = cleanMsg,
                isActive = true,
                updatedBy = OWNER_EMAIL,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        val path = "app_config/global_notice"
        return try {
            requireUserId()
            requireDb().collection("app_config").document("global_notice")
                .set(
                    mapOf(
                        "message" to cleanMsg,
                        "isActive" to true,
                        "updatedBy" to OWNER_EMAIL,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun clearGlobalNotice(): Result<Unit> {
        if (isGuestMode || db == null) {
            guestGlobalNotice.value = GlobalNotice(
                id = "global_notice",
                message = "",
                isActive = false,
                updatedBy = OWNER_EMAIL,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        val path = "app_config/global_notice"
        return try {
            requireUserId()
            requireDb().collection("app_config").document("global_notice")
                .set(
                    mapOf(
                        "message" to "",
                        "isActive" to false,
                        "updatedBy" to OWNER_EMAIL,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeOfficialHostPhotoBase64(): Flow<String?> {
        if (isGuestMode || db == null) return guestHostPhotoBase64
        return requireDb().collection("app_config").document("host_profile")
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.getString("photoBase64")?.takeIf { it.isNotBlank() }
                    ?: snap.getString("avatarBase64")?.takeIf { it.isNotBlank() }
            }
            .catch { err ->
                if (err is CancellationException) throw err
                Log.w(REPO_TAG, "observeOfficialHostPhotoBase64 warning: ${err.message}")
                emit(null)
            }
    }

    suspend fun updateOfficialHostPhoto(photoBase64: String): Result<Unit> {
        val cleaned = photoBase64.trim()
        if (cleaned.isBlank() || cleaned.length > 240_000) {
            return Result.failure(IllegalArgumentException("DP photo bahut badi hai (max 150KB)."))
        }
        if (isGuestMode || db == null) {
            guestHostPhotoBase64.value = cleaned
            return Result.success(Unit)
        }
        val uid = requireUserId()
        val firestore = requireDb()
        return try {
            firestore.collection("app_config").document("host_profile")
                .set(
                    mapOf(
                        "photoBase64" to cleaned,
                        "avatarBase64" to cleaned,
                        "updatedBy" to OWNER_EMAIL,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            runCatching {
                firestore.collection("users").document(uid)
                    .update(
                        mapOf(
                            "photoBase64" to cleaned,
                            "avatarBase64" to cleaned,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
            }
            guestHostPhotoBase64.value = cleaned
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_config/host_profile")
            Result.failure(e)
        }
    }

    suspend fun updateHideIdInSukoon(hidden: Boolean): Result<Unit> {
        if (isGuestMode || db == null) {
            guestPublicProfile.value = guestPublicProfile.value?.copy(
                hideIdInSukoon = hidden,
                updatedAt = Timestamp.now()
            )
            return Result.success(Unit)
        }
        val uid = effectiveUidOrNull() ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "hideIdInSukoon" to hidden,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun ensureFoundingVipBackfillIfEligible(): Result<Boolean> {
        if (isGuestMode || db == null) return Result.success(false)
        val uid = effectiveUidOrNull() ?: return Result.success(false)
        return assignFoundingVipIfEligible(uid)
    }

    suspend fun assignFoundingVipIfEligible(uid: String): Result<Boolean> {
        if (isGuestMode || db == null || uid.isBlank()) return Result.success(false)
        return try {
            val firestore = requireDb()
            val userRef = firestore.collection("users").document(uid)
            val userSnap = runCatching { userRef.get().await() }.getOrNull() ?: return Result.success(false)
            if (!userSnap.exists()) return Result.success(false)
            val alreadyVip = userSnap.getBoolean("isFoundingVip") == true
            val existingVipNum = userSnap.getLong("vipNumber") ?: 0L
            if (alreadyVip && existingVipNum in 1L..FOUNDING_VIP_LIMIT.toLong()) {
                return Result.success(true)
            }

            val earlyUsersSnap = firestore.collection("users")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limit(FOUNDING_VIP_LIMIT.toLong())
                .get()
                .await()

            val orderedIds = earlyUsersSnap.documents.map { it.id }
            val rankIndex = orderedIds.indexOf(uid)
            if (rankIndex in 0 until FOUNDING_VIP_LIMIT) {
                val vipNumber = (rankIndex + 1).toLong()
                userRef.update(
                    mapOf(
                        "isFoundingVip" to true,
                        "vipNumber" to vipNumber,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                return Result.success(true)
            }
            Result.success(false)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(REPO_TAG, "assignFoundingVipIfEligible skipped: ${e.message}")
            Result.success(false)
        }
    }

    suspend fun pickSundayFoundingVipWinner(allUsers: List<UserPublicProfile>): Result<UserPublicProfile> {
        if (isGuestMode || db == null) {
            return Result.failure(IllegalStateException("Admin cloud access required."))
        }
        val firestore = requireDb()
        val adminUid = effectiveUidOrNull() ?: auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Owner authentication required."))

        val nowMs = System.currentTimeMillis()
        val cal = java.util.Calendar.getInstance()
        val currentWeekKey = "${cal.get(java.util.Calendar.YEAR)}-W${cal.get(java.util.Calendar.WEEK_OF_YEAR)}"
        val sevenDaysAgoMs = nowMs - 7L * 24L * 60L * 60L * 1000L

        val eligibleVips = allUsers.filter { user ->
            user.userId.isNotBlank() &&
                user.isFoundingVip &&
                !user.blockedByOwner &&
                !user.isOwnerAccount()
        }
        if (eligibleVips.isEmpty()) {
            return Result.failure(IllegalStateException("Abhi koi eligible Founding 50 VIP user nahi hai."))
        }

        val activeNotLastWinner = eligibleVips.filter {
            !it.isSundayVipWinner && (it.online || it.isCurrentlyOnline || it.lastActiveAt >= sevenDaysAgoMs)
        }
        val pool = when {
            activeNotLastWinner.isNotEmpty() -> activeNotLastWinner
            eligibleVips.any { !it.isSundayVipWinner } -> eligibleVips.filter { !it.isSundayVipWinner }
            else -> eligibleVips
        }
        val winner = pool[Random.nextInt(pool.size)]

        return try {
            val batch = firestore.batch()
            // Clear any previous Sunday VIP winner badges
            allUsers.filter { it.isSundayVipWinner && it.userId != winner.userId }.forEach { oldWinner ->
                batch.update(
                    firestore.collection("users").document(oldWinner.userId),
                    mapOf(
                        "isSundayVipWinner" to false,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            // Mark the new Sunday VIP Winner
            batch.update(
                firestore.collection("users").document(winner.userId),
                mapOf(
                    "isSundayVipWinner" to true,
                    "sundayVipWinnerAtMs" to nowMs,
                    "sundayVipWeekKey" to currentWeekKey,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Send system notification bar alert to the lucky winner
            val notifRef = firestore.collection("notifications")
                .document(winner.userId)
                .collection("items")
                .document("sunday_vip_${currentWeekKey}_${nowMs}")
            batch.set(
                notifRef,
                mapOf(
                    "senderUid" to adminUid,
                    "senderName" to "Mera Sukoon Official",
                    "type" to "SUNDAY_VIP_WINNER",
                    "title" to "🏆 Badhai ho! Aap hain Sunday VIP Winner!",
                    "body" to "Founding 50 Lucky Draw me aapka naam nikla hai! Aapko 🏆 Sunday VIP Winner golden badge mil gaya hai!",
                    "isRead" to false,
                    "timestamp" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(
                winner.copy(
                    isSundayVipWinner = true,
                    sundayVipWinnerAtMs = nowMs,
                    sundayVipWeekKey = currentWeekKey
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/${winner.userId}")
            Result.failure(e)
        }
    }
}

