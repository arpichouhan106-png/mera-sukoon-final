package com.example.data

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

const val GUEST_UID = "guest_local_user"
private const val REPO_TAG = "MeraSukoonRepo"

class MeraSukoonRepository(
    private val db: FirebaseFirestore?,
    private val auth: FirebaseAuth = Firebase.auth,
    val isGuestMode: Boolean = false,
    private val guestStore: GuestSessionStore? = null
) {
    constructor(context: Context, isGuestMode: Boolean = false) : this(
        db = runCatching { FirebaseFirestore.getInstance() }.getOrNull(),
        isGuestMode = isGuestMode,
        guestStore = GuestSessionStore(context)
    )

    private val guestId: String = guestStore?.getOrCreateGuestId() ?: GUEST_UID
    private val guestUniqueCode: String = guestStore?.getOrCreateUniqueId() ?: "#SUK${Random.nextInt(1000, 9999)}"

    private val guestDemoUsers = listOf(
        UserPublicProfile(
            id = "demo_chai_dost",
            userId = "demo_chai_dost",
            nickname = "ChaiLover_88",
            uniqueId = "#SUK8821",
            avatarIndex = 1L,
            online = true
        ),
        UserPublicProfile(
            id = "demo_shayar_kabir",
            userId = "demo_shayar_kabir",
            nickname = "Shayar_Kabir",
            uniqueId = "#SUK7742",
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

    fun pairIdFor(uid1: String, uid2: String): String {
        val sorted = listOf(uid1, uid2).sorted()
        return "${sorted[0]}_${sorted[1]}"
    }

    private fun requireDb(): FirebaseFirestore =
        db ?: throw IllegalStateException("Firestore unavailable.")

    private fun requireUserId(): String =
        if (isGuestMode) guestId
        else auth.currentUser?.uid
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
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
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
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("User not authenticated."))
        val userPath = "users/$uid"
        return try {
            val firestore = requireDb()
            val userRef = firestore.collection("users").document(uid)
            val userSnap = userRef.get().await()
            val privateRef = userRef.collection("private").document("info")
            val privateSnap = privateRef.get().await()

            var isNewUser = false

            if (!userSnap.exists()) {
                isNewUser = true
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
                val publicPayload = mapOf(
                    "userId" to uid,
                    "nickname" to defaultNickname,
                    "uniqueId" to chosenCode,
                    "avatarIndex" to 0L,
                    "online" to true,
                    "lastSeenAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                userRef.set(publicPayload).await()

                val uniquePayload = mapOf(
                    "userId" to uid,
                    "uniqueId" to chosenCode,
                    "nickname" to defaultNickname,
                    "avatarIndex" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                firestore.collection("unique_ids").document(chosenKey).set(uniquePayload).await()
            } else {
                userRef.update(
                    mapOf(
                        "online" to true,
                        "lastSeenAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (!privateSnap.exists()) {
                val privatePayload = mapOf(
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
                privateRef.set(privatePayload).await()
            }

            Result.success(isNewUser)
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
                    .snapshots()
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
                    "avatarIndex" to guestProfile.avatarIndex,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (!guestProfile.avatarBase64.isNullOrBlank()) {
                    updates["avatarBase64"] = guestProfile.avatarBase64
                }
                runCatching {
                    firestore.collection("users").document(uid).update(updates).await()
                    val cleanKey = currentUniqueId.removePrefix("#")
                    if (cleanKey.isNotBlank()) {
                        firestore.collection("unique_ids").document(cleanKey).update(
                            mapOf(
                                "nickname" to guestProfile.nickname,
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
        if (isGuestMode || db == null) {
            guestPublicProfile.value = guestPublicProfile.value?.copy(online = online, updatedAt = Timestamp.now())
            return Result.success(Unit)
        }
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        val path = "users/$uid"
        return try {
            requireDb().collection("users").document(uid).update(
                mapOf(
                    "online" to online,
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

    suspend fun updateProfile(
        uniqueId: String,
        nickname: String,
        avatarIndex: Long,
        avatarBase64: String?,
        removeCustomPhoto: Boolean
    ): Result<Unit> {
        val trimmed = nickname.trim().take(30)
        if (trimmed.length < 2) {
            return Result.failure(IllegalArgumentException("Nickname kam se kam 2 letters ka hona chahiye."))
        }
        if (avatarIndex !in 0L..6L) {
            return Result.failure(IllegalArgumentException("Invalid avatar selection."))
        }
        if (isGuestMode || db == null) {
            guestStore?.saveGuestProfile(
                nickname = trimmed,
                avatarIndex = avatarIndex,
                avatarBase64 = avatarBase64,
                removeCustomPhoto = removeCustomPhoto,
                markCustom = true
            )
            val current = guestPublicProfile.value
            if (current != null) {
                guestPublicProfile.value = current.copy(
                    nickname = trimmed,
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
            val updates = mutableMapOf<String, Any>(
                "nickname" to trimmed,
                "avatarIndex" to avatarIndex,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (removeCustomPhoto) {
                updates["avatarBase64"] = FieldValue.delete()
            } else if (!avatarBase64.isNullOrBlank()) {
                require(avatarBase64.length <= 45000) { "Photo is too large." }
                updates["avatarBase64"] = avatarBase64
            }

            firestore.collection("users").document(uid).update(updates).await()

            val uniqueKey = uniqueId.removePrefix("#")
            if (uniqueKey.isNotBlank()) {
                firestore.collection("unique_ids").document(uniqueKey).update(
                    mapOf(
                        "nickname" to trimmed,
                        "avatarIndex" to avatarIndex,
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

    suspend fun resetProfileToDefault(uniqueId: String): Result<Unit> {
        val guestName = "Dost_${Random.nextInt(100, 999)}"
        return updateProfile(
            uniqueId = uniqueId,
            nickname = guestName,
            avatarIndex = 0L,
            avatarBase64 = null,
            removeCustomPhoto = true
        )
    }

    suspend fun searchUserByUniqueId(rawInput: String): Result<UserPublicProfile?> {
        val cleaned = rawInput.trim().uppercase().removePrefix("#")
        if (!cleaned.matches(Regex("^SUK[0-9]{4,6}$"))) {
            return Result.failure(IllegalArgumentException("Valid Unique ID daalein (jaise #SUK4821)"))
        }
        if (isGuestMode || db == null) {
            val codeWithHash = "#$cleaned"
            val match = (guestDemoUsers + listOfNotNull(guestPublicProfile.value))
                .firstOrNull { it.uniqueId.equals(codeWithHash, ignoreCase = true) }
            return Result.success(match)
        }
        val path = "unique_ids/$cleaned"
        return try {
            requireUserId()
            val firestore = requireDb()
            val lookup = firestore.collection("unique_ids").document(cleaned).get().await()
            if (!lookup.exists()) {
                return Result.success(null)
            }
            val targetUid = lookup.getString("userId") ?: return Result.success(null)
            val userSnap = firestore.collection("users").document(targetUid).get().await()
            val profile = userSnap.toObject(UserPublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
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
            val snap = requireDb().collection("users").document(targetUserId).get().await()
            Result.success(snap.toObject(UserPublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    fun observeRoomMessages(roomId: String): Flow<List<RoomMessage>> {
        if (db == null) {
            return guestRoomMessages.map { it[roomId].orEmpty() }
        }
        return flow {
            val uid = requireUserId()
            val path = "rooms/$roomId/messages"
            val firestoreFlow = requireDb().collection("rooms").document(roomId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limitToLast(100)
                .snapshots()
                .map { snap -> snap.toObjects(RoomMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            if (isGuestMode) {
                emitAll(
                    firestoreFlow.catch { err ->
                        Log.w(REPO_TAG, "Guest room stream fallback: ${err.message}")
                        emitAll(guestRoomMessages.map { it[roomId].orEmpty() })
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
        messageId: String = UUID.randomUUID().toString()
    ): Result<Unit> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || trimmed.length > 1000) {
            return Result.failure(IllegalArgumentException("Message 1 se 1000 characters ke beech hona chahiye."))
        }
        if (ProfanityFilter.containsProfanity(trimmed)) {
            return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."))
        }
        val uid = requireUserId()
        if (isGuestMode) {
            val newMsg = RoomMessage(
                id = messageId,
                senderId = uid,
                senderName = profile.nickname.ifBlank { "Dost" },
                senderUniqueId = profile.uniqueId,
                senderAvatarIndex = profile.avatarIndex,
                senderAvatarBase64 = profile.avatarBase64,
                text = trimmed,
                roomId = roomId,
                createdAt = Timestamp.now()
            )
            val currentMap = guestRoomMessages.value.toMutableMap()
            currentMap[roomId] = currentMap[roomId].orEmpty() + newMsg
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
                "senderName" to profile.nickname.ifBlank { "Dost" },
                "senderUniqueId" to profile.uniqueId,
                "senderAvatarIndex" to profile.avatarIndex,
                "text" to trimmed,
                "roomId" to roomId,
                "createdAt" to FieldValue.serverTimestamp()
            )
            if (!profile.avatarBase64.isNullOrBlank() && profile.avatarBase64.length <= 45000) {
                payload["senderAvatarBase64"] = profile.avatarBase64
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
            val path = "private_chats"
            emitAll(
                requireDb().collection("private_chats")
                    .whereArrayContains("participantIds", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(PrivateChat::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    }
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
            val path = "chat_requests"
            emitAll(
                requireDb().collection("chat_requests")
                    .whereArrayContains("participantIds", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(ChatRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                    }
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

            val payload = mapOf(
                "participantIds" to sortedIds,
                "requesterId" to uid,
                "requesterName" to myProfile.nickname.ifBlank { "Dost" },
                "requesterUniqueId" to myProfile.uniqueId,
                "requesterAvatarIndex" to myProfile.avatarIndex,
                "receiverId" to targetProfile.userId,
                "receiverName" to targetProfile.nickname.ifBlank { "Dost" },
                "receiverUniqueId" to targetProfile.uniqueId,
                "receiverAvatarIndex" to targetProfile.avatarIndex,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            reqRef.set(payload).await()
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
            val firestore = requireDb()
            require(request.receiverId == uid) { "Sirf receiver hi request accept kar sakta hai." }
            firestore.collection("chat_requests").document(pairId).update(
                mapOf(
                    "status" to "ACCEPTED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val chatRef = firestore.collection("private_chats").document(pairId)
            val chatSnap = chatRef.get().await()
            if (!chatSnap.exists()) {
                val sortedIds = request.participantIds.ifEmpty { listOf(request.requesterId, request.receiverId).sorted() }
                val u1IsRequester = request.requesterId == sortedIds[0]
                val payload = mapOf(
                    "participantIds" to sortedIds,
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
                path = chatRef.path
                chatRef.set(payload).await()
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

    suspend fun unfollowOrRemoveFriend(pairId: String): Result<Unit> {
        if (isGuestMode || db == null) {
            guestChatRequests.value = guestChatRequests.value.filter { it.id != pairId }
            guestPrivateChats.value = guestPrivateChats.value.filter { it.id != pairId }
            val msgCopy = guestPrivateMessages.value.toMutableMap()
            msgCopy.remove(pairId)
            guestPrivateMessages.value = msgCopy
            return Result.success(Unit)
        }
        var path = "chat_requests/$pairId"
        return try {
            requireUserId()
            val firestore = requireDb()
            val reqRef = firestore.collection("chat_requests").document(pairId)
            if (reqRef.get().await().exists()) {
                reqRef.delete().await()
            }
            deletePrivateConversation(pairId)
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
            requireUserId()
            val firestore = requireDb()
            val msgsRef = firestore.collection("private_chats").document(chatId).collection("messages")
            val msgSnaps = msgsRef.get().await()
            for (doc in msgSnaps.documents) {
                path = doc.reference.path
                doc.reference.delete().await()
            }
            val chatRef = firestore.collection("private_chats").document(chatId)
            if (chatRef.get().await().exists()) {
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

    suspend fun createOrGetPrivateChat(myProfile: UserPublicProfile, friendProfile: UserPublicProfile): Result<String> {
        if (friendProfile.userId == myProfile.userId) {
            return Result.failure(IllegalArgumentException("Aap khud ke saath private chat nahi shuru kar sakte."))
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
                    lastMessage = "Dosti ki shuruwat! ✨",
                    lastSenderId = GUEST_UID,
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
            val chatRef = requireDb().collection("private_chats").document(chatId)
            val snap = chatRef.get().await()
            if (!snap.exists()) {
                val u1 = if (myProfile.userId == sortedIds[0]) myProfile else friendProfile
                val u2 = if (myProfile.userId == sortedIds[0]) friendProfile else myProfile
                val payload = mapOf(
                    "participantIds" to sortedIds,
                    "user1Id" to u1.userId,
                    "user1Name" to u1.nickname,
                    "user1UniqueId" to u1.uniqueId,
                    "user1AvatarIndex" to u1.avatarIndex,
                    "user2Id" to u2.userId,
                    "user2Name" to u2.nickname,
                    "user2UniqueId" to u2.uniqueId,
                    "user2AvatarIndex" to u2.avatarIndex,
                    "lastMessage" to "Dosti ki shuruwat! ✨",
                    "lastSenderId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                chatRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observePrivateMessages(chatId: String): Flow<List<PrivateMessage>> {
        if (isGuestMode || db == null) {
            return guestPrivateMessages.map { it[chatId].orEmpty() }
        }
        return flow {
            val uid = requireUserId()
            val path = "private_chats/$chatId/messages"
            emitAll(
                requireDb().collection("private_chats").document(chatId).collection("messages")
                    .whereArrayContains("participantIds", uid)
                    .snapshots()
                    .map { snap ->
                        snap.toObjects(PrivateMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            .sortedBy { it.createdAt?.toDate()?.time ?: Long.MAX_VALUE }
                    }
                    .handleStreamErrors(OperationType.LIST, path, uid)
            )
        }
    }

    suspend fun sendPrivateMessage(
        chatId: String,
        participantIds: List<String>,
        myProfile: UserPublicProfile,
        rawText: String,
        messageId: String = UUID.randomUUID().toString()
    ): Result<Unit> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || trimmed.length > 1000) {
            return Result.failure(IllegalArgumentException("Message 1 se 1000 characters ke beech hona chahiye."))
        }
        if (ProfanityFilter.containsProfanity(trimmed)) {
            return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."))
        }
        if (isGuestMode || db == null) {
            val req = guestChatRequests.value.firstOrNull { it.id == chatId }
            if (req != null && req.status != "ACCEPTED") {
                return Result.failure(IllegalStateException("Private message bhejne ke liye pehle Follow / Chat Request accept hona zaroori hai."))
            }
            val newMsg = PrivateMessage(
                id = messageId,
                chatId = chatId,
                participantIds = participantIds,
                senderId = GUEST_UID,
                senderName = myProfile.nickname.ifBlank { "Dost" },
                text = trimmed,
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
            val reqSnap = firestore.collection("chat_requests").document(chatId).get().await()
            if (reqSnap.exists() && reqSnap.getString("status") != "ACCEPTED") {
                return Result.failure(IllegalStateException("Private message bhejne ke liye pehle Follow / Chat Request accept hona zaroori hai."))
            }
            val msgRef = firestore.collection("private_chats").document(chatId).collection("messages").document(messageId)
            path = msgRef.path
            val msgPayload = mapOf(
                "chatId" to chatId,
                "participantIds" to participantIds,
                "senderId" to uid,
                "senderName" to myProfile.nickname.ifBlank { "Dost" },
                "text" to trimmed,
                "createdAt" to FieldValue.serverTimestamp()
            )
            msgRef.set(msgPayload).await()

            firestore.collection("private_chats").document(chatId).update(
                mapOf(
                    "lastMessage" to trimmed,
                    "lastSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp()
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

    fun observeHostThread(targetUserId: String): Flow<HostChatThread?> {
        if (db == null) return guestHostThread
        return flow {
            val uid = requireUserId()
            val path = "host_chats/$targetUserId"
            val firestoreFlow = requireDb().collection("host_chats").document(targetUserId)
                .snapshots()
                .map { snap -> snap.toObject(HostChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            if (isGuestMode) {
                emitAll(
                    firestoreFlow.catch { err ->
                        Log.w(REPO_TAG, "Guest host thread fallback: ${err.message}")
                        emitAll(guestHostThread)
                    }
                )
            } else {
                emitAll(firestoreFlow.handleStreamErrors(OperationType.GET, path, uid))
            }
        }
    }

    fun observeHostMessages(targetUserId: String): Flow<List<HostChatMessage>> {
        if (db == null) return guestHostMessages
        return flow {
            val uid = requireUserId()
            val path = "host_chats/$targetUserId/messages"
            val firestoreFlow = requireDb().collection("host_chats").document(targetUserId).collection("messages")
                .orderBy("createdAt", Query.Direction.ASCENDING)
                .limitToLast(100)
                .snapshots()
                .map { snap ->
                    val msgs = snap.toObjects(HostChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    if (isGuestMode && msgs.isNotEmpty()) {
                        guestHostMessages.value = msgs
                        guestStore?.saveCachedHostMessages(msgs)
                    }
                    msgs
                }
            if (isGuestMode) {
                emitAll(
                    firestoreFlow.catch { err ->
                        Log.w(REPO_TAG, "Guest host messages fallback: ${err.message}")
                        emitAll(guestHostMessages)
                    }
                )
            } else {
                emitAll(firestoreFlow.handleStreamErrors(OperationType.LIST, path, uid))
            }
        }
    }

    fun observeAllHostThreads(): Flow<List<HostChatThread>> {
        if (isGuestMode || db == null) return flowOf(emptyList())
        return flow {
            val uid = requireUserId()
            val path = "host_chats"
            emitAll(
                requireDb().collection("host_chats")
                    .orderBy("updatedAt", Query.Direction.DESCENDING)
                    .snapshots()
                    .map { snap -> snap.toObjects(HostChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                    .handleStreamErrors(OperationType.LIST, path, uid)
            )
        }
    }

    suspend fun sendUserHostMessage(
        myProfile: UserPublicProfile,
        style: String,
        rawText: String,
        messageId: String = UUID.randomUUID().toString()
    ): Result<String> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty() || trimmed.length > 2000) {
            return Result.failure(IllegalArgumentException("Message 1 se 2000 characters ke beech hona chahiye."))
        }
        if (ProfanityFilter.containsProfanity(trimmed)) {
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
            msgRef.set(
                mapOf(
                    "userId" to uid,
                    "senderId" to uid,
                    "senderName" to myProfile.nickname.ifBlank { "Dost" },
                    "senderRole" to "USER",
                    "style" to style,
                    "text" to trimmed,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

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

    suspend fun setHostMode(targetUserId: String, mode: String): Result<Unit> {
        if (isGuestMode || db == null) return Result.success(Unit)
        val path = "host_chats/$targetUserId"
        return try {
            requireUserId()
            require(mode == "AI" || mode == "HUMAN") { "Invalid mode" }
            requireDb().collection("host_chats").document(targetUserId).update(
                mapOf(
                    "mode" to mode,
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

            threadRef.update(
                mapOf(
                    "lastMessage" to trimmed,
                    "lastMessageBy" to "OWNER",
                    "lastReplyAt" to FieldValue.serverTimestamp(),
                    "unreadForOwner" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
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

            // 2. Delete unique ID lookup entry
            val cleanUniqueKey = uniqueId?.removePrefix("#").orEmpty()
            if (cleanUniqueKey.isNotBlank()) {
                val uniqueRef = firestore.collection("unique_ids").document(cleanUniqueKey)
                if (uniqueRef.get().await().exists()) {
                    path = uniqueRef.path
                    uniqueRef.delete().await()
                }
            }

            // 3. Delete private PII & public profile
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
}
