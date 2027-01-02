package com.example.data

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

private const val LIVE_REELS_PAGE_SIZE = 15L

/**
 * Isolated Firestore repository strictly for the new `reels` and `reel_reports` collections.
 * Never touches `users`, `chats`, `stories`, `confessions` (Dil Ki Baat), or `app_config/live_settings`.
 */
class ReelsRepository(
    private val db: FirebaseFirestore?,
    val isGuestMode: Boolean,
    private val currentUserId: String
) {
    private val guestReels = MutableStateFlow<List<ReelItem>>(emptyList())
    private val guestLikes = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    private val guestComments = MutableStateFlow<Map<String, List<ReelComment>>>(emptyMap())
    private val guestReports = MutableStateFlow<List<ReelReport>>(emptyList())

    private val _hasCompletedInitialServerSync = MutableStateFlow(isGuestMode || db == null)
    val hasCompletedInitialServerSync: StateFlow<Boolean> = _hasCompletedInitialServerSync.asStateFlow()

    private val extraLiveReels = MutableStateFlow<List<ReelItem>>(emptyList())
    @Volatile private var lastLiveReelDoc: DocumentSnapshot? = null
    @Volatile private var hasMoreLiveReels: Boolean = true
    private val isLoadingMoreLiveReels = AtomicBoolean(false)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeLiveReels(limitCount: Long = LIVE_REELS_PAGE_SIZE): Flow<List<ReelItem>> {
        val safeLimit = limitCount.coerceIn(1L, LIVE_REELS_PAGE_SIZE)
        if (isGuestMode || db == null) {
            _hasCompletedInitialServerSync.value = true
            return guestReels.map { list ->
                list.filter { it.status == REEL_STATUS_LIVE }.sortedByDescending { it.createdAtMs }
            }.flowOn(Dispatchers.Default)
        }
        lastLiveReelDoc = null
        hasMoreLiveReels = true
        extraLiveReels.value = emptyList()
        val firstPageFlow = callbackFlow {
            val worker = Dispatchers.IO.limitedParallelism(1)
            val baseQuery = db.collection("reels")
                .whereEqualTo("status", REEL_STATUS_LIVE)
                .limit(safeLimit)

            // Emit cached Reels immediately via Source.CACHE on Dispatchers.IO
            launch(worker) {
                val cachedSnap = runCatching { baseQuery.get(Source.CACHE).await() }.getOrNull()
                if (cachedSnap != null && !cachedSnap.isEmpty) {
                    val docs = cachedSnap.documents
                    if (lastLiveReelDoc == null && docs.isNotEmpty()) {
                        lastLiveReelDoc = docs.lastOrNull()
                        hasMoreLiveReels = docs.size >= safeLimit.toInt()
                    }
                    val parsed = cachedSnap.toObjects(
                        ReelItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                    if (parsed.isNotEmpty()) {
                        trySend(parsed)
                    }
                }
            }

            // Sync real-time updates silently in background using MetadataChanges.INCLUDE
            val registration = baseQuery
                .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                    if (err != null) {
                        // Never wipe cached Reels on transient/offline snapshot errors
                        return@addSnapshotListener
                    }
                    if (snap == null) return@addSnapshotListener
                    val isFromCache = snap.metadata.isFromCache
                    launch(worker) {
                        val docs = snap.documents
                        val parsed = snap.toObjects(
                            ReelItem::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                        if (!isFromCache) {
                            if (docs.isNotEmpty()) {
                                lastLiveReelDoc = docs.lastOrNull()
                                hasMoreLiveReels = docs.size >= safeLimit.toInt()
                            } else {
                                hasMoreLiveReels = false
                            }
                            _hasCompletedInitialServerSync.value = true
                            trySend(parsed)
                        } else if (parsed.isNotEmpty()) {
                            if (lastLiveReelDoc == null && docs.isNotEmpty()) {
                                lastLiveReelDoc = docs.lastOrNull()
                                hasMoreLiveReels = docs.size >= safeLimit.toInt()
                            }
                            trySend(parsed)
                        }
                    }
                }
            awaitClose { registration.remove() }
        }.flowOn(Dispatchers.IO)
        return combine(firstPageFlow, extraLiveReels) { firstPage, extraPage ->
            val byId = LinkedHashMap<String, ReelItem>(extraPage.size + firstPage.size)
            extraPage.forEach { reel ->
                if (reel.id.isNotBlank() && reel.status == REEL_STATUS_LIVE) {
                    byId[reel.id] = reel
                }
            }
            firstPage.forEach { reel ->
                if (reel.id.isNotBlank() && reel.status == REEL_STATUS_LIVE) {
                    byId[reel.id] = reel
                }
            }
            byId.values.sortedByDescending { it.createdAtMs }
        }.flowOn(Dispatchers.Default)
    }

    suspend fun loadMoreLiveReels(): Boolean {
        if (isGuestMode || db == null || !hasMoreLiveReels) return false
        val cursor = lastLiveReelDoc ?: return false
        if (!isLoadingMoreLiveReels.compareAndSet(false, true)) return false
        return try {
            val snap = db.collection("reels")
                .whereEqualTo("status", REEL_STATUS_LIVE)
                .startAfter(cursor)
                .limit(LIVE_REELS_PAGE_SIZE)
                .get()
                .await()
            val docs = snap.documents
            lastLiveReelDoc = docs.lastOrNull()
            hasMoreLiveReels = docs.size >= LIVE_REELS_PAGE_SIZE.toInt()
            if (docs.isNotEmpty()) {
                val parsed = withContext(Dispatchers.Default) {
                    snap.toObjects(
                        ReelItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).filter { it.id.isNotBlank() && it.status == REEL_STATUS_LIVE }
                }
                if (parsed.isNotEmpty()) {
                    val existing = extraLiveReels.value
                    val merged = LinkedHashMap<String, ReelItem>(existing.size + parsed.size)
                    existing.forEach { if (it.id.isNotBlank()) merged[it.id] = it }
                    parsed.forEach { merged[it.id] = it }
                    extraLiveReels.value = merged.values.toList()
                }
            }
            docs.isNotEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        } finally {
            isLoadingMoreLiveReels.set(false)
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCreatorLiveReels(creatorId: String): Flow<List<ReelItem>> {
        if (creatorId.isBlank()) return MutableStateFlow(emptyList())
        if (isGuestMode || db == null) {
            return guestReels.map { list ->
                list.filter { it.creatorId == creatorId && it.status == REEL_STATUS_LIVE }
                    .sortedByDescending { it.createdAtMs }
            }.flowOn(Dispatchers.Default)
        }
        return callbackFlow {
            val worker = Dispatchers.IO.limitedParallelism(1)
            val query = db.collection("reels")
                .whereEqualTo("creatorId", creatorId)
            launch(worker) {
                val cachedSnap = runCatching { query.get(Source.CACHE).await() }.getOrNull()
                if (cachedSnap != null && !cachedSnap.isEmpty) {
                    val parsed = cachedSnap.toObjects(
                        ReelItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                        .filter { it.status == REEL_STATUS_LIVE }
                        .sortedByDescending { it.createdAtMs }
                    if (parsed.isNotEmpty()) {
                        trySend(parsed)
                    }
                }
            }
            val registration = query
                .addSnapshotListener(MetadataChanges.INCLUDE) { snap, err ->
                    if (err != null || snap == null) {
                        return@addSnapshotListener
                    }
                    val isFromCache = snap.metadata.isFromCache
                    launch(worker) {
                        val parsed = snap.toObjects(
                            ReelItem::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                            .filter { it.status == REEL_STATUS_LIVE }
                            .sortedByDescending { it.createdAtMs }
                        if (!isFromCache || parsed.isNotEmpty()) {
                            trySend(parsed)
                        }
                    }
                }
            awaitClose { registration.remove() }
        }.flowOn(Dispatchers.IO)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllReelsForAdmin(limitCount: Long = 100L): Flow<List<ReelItem>> {
        if (isGuestMode || db == null) {
            return guestReels.map { list -> list.sortedByDescending { it.createdAtMs } }
                .flowOn(Dispatchers.Default)
        }
        return callbackFlow {
            val worker = Dispatchers.Default.limitedParallelism(1)
            val registration = db.collection("reels")
                .limit(limitCount)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    launch(worker) {
                        val parsed = snap?.toObjects(
                            ReelItem::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).orEmpty().sortedWith(
                            compareByDescending<ReelItem> { it.isHiddenForReview() }
                                .thenByDescending { it.reportsCount }
                                .thenByDescending { it.isAiGenerated }
                                .thenByDescending { it.createdAtMs }
                        )
                        trySend(parsed)
                    }
                }
            awaitClose { registration.remove() }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeAllReelReportsForAdmin(limitCount: Long = 200L): Flow<List<ReelReport>> {
        if (isGuestMode || db == null) {
            return guestReports.map { list -> list.sortedByDescending { it.createdAtMs } }
                .flowOn(Dispatchers.Default)
        }
        return callbackFlow {
            val worker = Dispatchers.Default.limitedParallelism(1)
            val registration = db.collection("reel_reports")
                .limit(limitCount)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    launch(worker) {
                        val parsed = snap?.toObjects(
                            ReelReport::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).orEmpty().sortedByDescending { it.createdAtMs }
                        trySend(parsed)
                    }
                }
            awaitClose { registration.remove() }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeReelComments(reelId: String): Flow<List<ReelComment>> {
        if (reelId.isBlank()) return MutableStateFlow(emptyList())
        if (isGuestMode || db == null) {
            return guestComments.map { map ->
                map[reelId].orEmpty().sortedByDescending { it.createdAtMs }
            }.flowOn(Dispatchers.Default)
        }
        return callbackFlow {
            val worker = Dispatchers.Default.limitedParallelism(1)
            val registration = db.collection("reels")
                .document(reelId)
                .collection("comments")
                .orderBy("createdAtMs", Query.Direction.DESCENDING)
                .limit(100)
                .addSnapshotListener { snap, err ->
                    if (err != null) {
                        trySend(emptyList())
                        return@addSnapshotListener
                    }
                    launch(worker) {
                        val parsed = snap?.toObjects(
                            ReelComment::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).orEmpty()
                        trySend(parsed)
                    }
                }
            awaitClose { registration.remove() }
        }
    }

    suspend fun fetchLikedReelIdsForUser(reelIds: List<String>, uid: String = currentUserId): Set<String> {
        if (reelIds.isEmpty() || uid.isBlank()) return emptySet()
        if (isGuestMode || db == null) {
            return reelIds.filter { guestLikes.value[it]?.contains(uid) == true }.toSet()
        }
        return coroutineScope {
            reelIds.distinct().take(60).map { reelId ->
                async {
                    val exists = runCatching {
                        db.collection("reels")
                            .document(reelId)
                            .collection("likes")
                            .document(uid)
                            .get()
                            .await()
                            .exists()
                    }.getOrDefault(false)
                    if (exists) reelId else null
                }
            }.awaitAll().filterNotNull().toSet()
        }
    }

    suspend fun isDuplicateFileHash(fileHash: String): Boolean {
        val cleanHash = fileHash.trim().lowercase()
        if (cleanHash.isBlank()) return false
        if (isGuestMode || db == null) {
            return guestReels.value.any { it.fileHash.equals(cleanHash, ignoreCase = true) }
        }
        return try {
            val snap = db.collection("reels")
                .whereEqualTo("fileHash", cleanHash)
                .limit(1)
                .get()
                .await()
            !snap.isEmpty
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun getMyUploadsCountLast24h(uid: String = currentUserId): Int {
        if (uid.isBlank()) return 0
        val cutoffMs = System.currentTimeMillis() - REEL_DAY_WINDOW_MS
        if (isGuestMode || db == null) {
            return guestReels.value.count { it.creatorId == uid && it.createdAtMs >= cutoffMs }
        }
        return try {
            val snap = db.collection("reels")
                .whereEqualTo("creatorId", uid)
                .get()
                .await()
            snap.documents.count { doc ->
                val createdMs = doc.getLong("createdAtMs") ?: 0L
                createdMs >= cutoffMs
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
    }

    suspend fun publishReel(
        creatorProfile: UserPublicProfile,
        videoUrl: String,
        thumbnailUrl: String,
        caption: String,
        durationSeconds: Long,
        fileHash: String,
        hashtags: List<String> = emptyList(),
        category: String = "Sukoon",
        audience: String = "Sabhi ke liye",
        isAiGenerated: Boolean,
        copyrightConfirmed: Boolean,
        highQualityUpload: Boolean = false,
        hideLikeShareCounts: Boolean = false,
        hideId: Boolean = true
    ): Result<String> {
        if (isGuestMode || db == null) {
            return Result.failure(IllegalStateException("Reels upload karne ke liye Google account se sign in karein."))
        }
        if (!copyrightConfirmed) {
            return Result.failure(IllegalArgumentException("Kripya copyright declaration checkbox tick karein."))
        }
        val cleanVideoUrl = videoUrl.trim()
        if (!cleanVideoUrl.startsWith("https://", ignoreCase = true) || cleanVideoUrl.contains("base64", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("Kripya valid external HTTPS video URL daalein (Base64 allowed nahi hai)."))
        }
        val cleanThumbUrl = thumbnailUrl.trim()
        if (cleanThumbUrl.isNotEmpty() && (!cleanThumbUrl.startsWith("https://", ignoreCase = true) || cleanThumbUrl.contains("base64", ignoreCase = true))) {
            return Result.failure(IllegalArgumentException("Thumbnail URL valid HTTPS link hona chahiye."))
        }
        if (durationSeconds !in REEL_MIN_DURATION_SEC..REEL_MAX_DURATION_SEC) {
            return Result.failure(IllegalArgumentException("Reel duration 1 se 60 second ke beech honi chahiye."))
        }
        val cleanCaption = caption.trim().take(300)
        if (cleanCaption.isNotEmpty() && ProfanityFilter.containsProfanity(cleanCaption)) {
            return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein. Abusive words blocked hain."))
        }
        val cleanHash = fileHash.trim().lowercase()
        if (cleanHash.length < 32) {
            return Result.failure(IllegalArgumentException("Valid SHA-256 file hash required hai. Kripya video verify karein."))
        }

        val uid = currentUserId.ifBlank { creatorProfile.userId }
        if (uid.isBlank()) {
            return Result.failure(IllegalStateException("User login verify nahi ho saka."))
        }

        // Duplicate SHA-256 hash check before saving
        if (isDuplicateFileHash(cleanHash)) {
            return Result.failure(IllegalStateException("Yeh video pehle se uploaded hai (duplicate SHA-256 hash detected)."))
        }

        // 24-hour per-user upload limit (max 5 reels)
        val recentCount = getMyUploadsCountLast24h(uid)
        if (recentCount >= REEL_DAILY_UPLOAD_LIMIT) {
            return Result.failure(IllegalStateException("24 ghante mein max $REEL_DAILY_UPLOAD_LIMIT reels hi upload kar sakte hain. Kripya baad mein try karein."))
        }

        val reelId = UUID.randomUUID().toString()
        val nowMs = System.currentTimeMillis()
        val payload = hashMapOf<String, Any>(
            "creatorId" to uid,
            "creatorName" to if (hideId) "Ajnabi Sathi" else creatorProfile.publicDisplayName(),
            "creatorUniqueId" to if (hideId) "@ajnabisathi" else creatorProfile.uniqueId.ifBlank { "@user" },
            "creatorAvatarIndex" to if (hideId) 0L else creatorProfile.avatarIndex,
            "hideId" to hideId,
            "videoUrl" to cleanVideoUrl,
            "thumbnailUrl" to cleanThumbUrl,
            "caption" to cleanCaption,
            "durationSeconds" to durationSeconds,
            "fileHash" to cleanHash,
            "hashtags" to hashtags.filter { it.isNotBlank() }.take(10),
            "category" to category.ifBlank { "Sukoon" },
            "audience" to audience.ifBlank { "Sabhi ke liye" },
            "isAiGenerated" to isAiGenerated,
            "copyrightConfirmed" to true,
            "highQualityUpload" to highQualityUpload,
            "hideLikeShareCounts" to hideLikeShareCounts,
            "isVideo" to true,
            "type" to "reel",
            "status" to REEL_STATUS_LIVE,
            "likesCount" to 0L,
            "commentsCount" to 0L,
            "sharesCount" to 0L,
            "reportsCount" to 0L,
            "createdAtMs" to nowMs,
            "createdAt" to FieldValue.serverTimestamp()
        )
        val safeAvatar = if (hideId) null else creatorProfile.avatarBase64?.takeIf { it.isNotBlank() && it.length <= 240_000 }
        if (safeAvatar != null) {
            payload["creatorAvatarBase64"] = safeAvatar
        }

        return try {
            db.collection("reels").document(reelId).set(payload).await()
            Result.success(reelId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun toggleReelLike(reelId: String): Result<Boolean> {
        if (reelId.isBlank() || currentUserId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid reel or user"))
        }
        if (isGuestMode || db == null) {
            val currentSet = guestLikes.value[reelId].orEmpty()
            val willLike = currentUserId !in currentSet
            guestLikes.value = guestLikes.value + (reelId to if (willLike) currentSet + currentUserId else currentSet - currentUserId)
            guestReels.value = guestReels.value.map { r ->
                if (r.id == reelId) r.copy(likesCount = (r.likesCount + if (willLike) 1L else -1L).coerceAtLeast(0L))
                else r
            }
            return Result.success(willLike)
        }
        return try {
            val reelRef = db.collection("reels").document(reelId)
            val likeRef = reelRef.collection("likes").document(currentUserId)
            val nowLiked = db.runTransaction { tx ->
                val reelSnap = tx.get(reelRef)
                val likeSnap = tx.get(likeRef)
                val currentCount = (reelSnap.getLong("likesCount") ?: 0L).coerceAtLeast(0L)
                if (likeSnap.exists()) {
                    tx.delete(likeRef)
                    tx.update(reelRef, "likesCount", (currentCount - 1L).coerceAtLeast(0L))
                    false
                } else {
                    tx.set(
                        likeRef,
                        mapOf(
                            "userId" to currentUserId,
                            "createdAtMs" to System.currentTimeMillis(),
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    )
                    tx.update(reelRef, "likesCount", currentCount + 1L)
                    true
                }
            }.await()
            Result.success(nowLiked)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addReelComment(
        reelId: String,
        rawText: String,
        hideId: Boolean = true,
        commenterProfile: UserPublicProfile
    ): Result<Unit> {
        val cleanText = rawText.trim().take(400)
        if (cleanText.isEmpty()) {
            return Result.failure(IllegalArgumentException("Kripya comment likhein."))
        }
        if (ProfanityFilter.containsProfanity(cleanText)) {
            return Result.failure(IllegalArgumentException("Kripya shisht bhasha ka upyog karein."))
        }
        if (reelId.isBlank() || currentUserId.isBlank()) {
            return Result.failure(IllegalStateException("Sign in required."))
        }
        val commentId = UUID.randomUUID().toString()
        val nowMs = System.currentTimeMillis()
        if (isGuestMode || db == null) {
            val comment = ReelComment(
                id = commentId,
                reelId = reelId,
                userId = currentUserId,
                userName = if (hideId) "Ajnabi Sathi" else commenterProfile.publicDisplayName(),
                userUniqueId = if (hideId) "@ajnabisathi" else commenterProfile.uniqueId,
                userAvatarIndex = if (hideId) 0L else commenterProfile.avatarIndex,
                userAvatarBase64 = if (hideId) null else commenterProfile.avatarBase64,
                hideId = hideId,
                text = cleanText,
                createdAtMs = nowMs,
                createdAt = Timestamp.now()
            )
            guestComments.value = guestComments.value + (reelId to (listOf(comment) + guestComments.value[reelId].orEmpty()))
            guestReels.value = guestReels.value.map { r ->
                if (r.id == reelId) r.copy(commentsCount = r.commentsCount + 1L) else r
            }
            return Result.success(Unit)
        }
        return try {
            val reelRef = db.collection("reels").document(reelId)
            val commentRef = reelRef.collection("comments").document(commentId)
            val payload = hashMapOf<String, Any>(
                "reelId" to reelId,
                "userId" to currentUserId,
                "userName" to if (hideId) "Ajnabi Sathi" else commenterProfile.publicDisplayName(),
                "userUniqueId" to if (hideId) "@ajnabisathi" else commenterProfile.uniqueId.ifBlank { "@user" },
                "userAvatarIndex" to if (hideId) 0L else commenterProfile.avatarIndex,
                "hideId" to hideId,
                "text" to cleanText,
                "createdAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            val safeAvatar = if (hideId) null else commenterProfile.avatarBase64?.takeIf { it.isNotBlank() && it.length <= 160_000 }
            if (safeAvatar != null) {
                payload["userAvatarBase64"] = safeAvatar
            }
            val batch = db.batch()
            batch.set(commentRef, payload)
            batch.update(reelRef, "commentsCount", FieldValue.increment(1))
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Saves one report per (reelId, reporterUid) into `reel_reports`.
     * When 3 distinct users report the same reel, automatically marks status = "hidden_for_review".
     */
    suspend fun reportReel(
        reelId: String,
        reason: String,
        note: String,
        reporterProfile: UserPublicProfile
    ): Result<Boolean> {
        if (reelId.isBlank() || currentUserId.isBlank()) {
            return Result.failure(IllegalStateException("Report submit karne ke liye login karein."))
        }
        val cleanReason = reason.takeIf { it in REEL_REPORT_REASONS } ?: REEL_REASON_SPAM_ABUSE
        val cleanNote = note.trim().take(240)
        val reportDocId = "${reelId}_$currentUserId"
        val nowMs = System.currentTimeMillis()

        val firestore = db
        if (isGuestMode || firestore == null) {
            val existing = guestReports.value.filterNot { it.id == reportDocId }
            val newReport = ReelReport(
                id = reportDocId,
                reelId = reelId,
                reporterUid = currentUserId,
                reporterName = reporterProfile.publicDisplayName(),
                reason = cleanReason,
                note = cleanNote,
                createdAtMs = nowMs,
                createdAt = Timestamp.now()
            )
            val updatedReports = existing + newReport
            guestReports.value = updatedReports
            val distinctCount = updatedReports.filter { it.reelId == reelId }.map { it.reporterUid }.distinct().size
            val autoHidden = distinctCount >= REEL_REPORT_HIDE_THRESHOLD
            guestReels.value = guestReels.value.map { r ->
                if (r.id == reelId) {
                    r.copy(
                        reportsCount = distinctCount.toLong(),
                        status = if (autoHidden) REEL_STATUS_HIDDEN_REVIEW else r.status
                    )
                } else r
            }
            return Result.success(autoHidden)
        }

        return try {
            val reportPayload = hashMapOf<String, Any>(
                "reelId" to reelId,
                "reporterUid" to currentUserId,
                "reporterName" to reporterProfile.publicDisplayName(),
                "reason" to cleanReason,
                "note" to cleanNote,
                "createdAtMs" to nowMs,
                "createdAt" to FieldValue.serverTimestamp()
            )
            firestore.collection("reel_reports").document(reportDocId).set(reportPayload).await()

            // Count distinct reporters for this reel; hide automatically at >= 3 distinct users
            val reportSnap = firestore.collection("reel_reports")
                .whereEqualTo("reelId", reelId)
                .get()
                .await()
            val distinctReporters = reportSnap.documents
                .mapNotNull { it.getString("reporterUid")?.takeIf(String::isNotBlank) }
                .distinct()
                .size
            val autoHidden = distinctReporters >= REEL_REPORT_HIDE_THRESHOLD
            val updateMap = mutableMapOf<String, Any>(
                "reportsCount" to distinctReporters.toLong()
            )
            if (autoHidden) {
                updateMap["status"] = REEL_STATUS_HIDDEN_REVIEW
            }
            runCatching {
                firestore.collection("reels").document(reelId).update(updateMap).await()
            }
            Result.success(autoHidden)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun restoreReelForAdmin(reelId: String): Result<Unit> {
        if (reelId.isBlank()) return Result.failure(IllegalArgumentException("Invalid reel ID"))
        val firestore = db
        if (isGuestMode || firestore == null) {
            guestReports.value = guestReports.value.filterNot { it.reelId == reelId }
            guestReels.value = guestReels.value.map { r ->
                if (r.id == reelId) r.copy(status = REEL_STATUS_LIVE, reportsCount = 0L) else r
            }
            return Result.success(Unit)
        }
        return try {
            val batch = firestore.batch()
            batch.update(
                firestore.collection("reels").document(reelId),
                mapOf(
                    "status" to REEL_STATUS_LIVE,
                    "reportsCount" to 0L
                )
            )
            // Clear resolved reports so the restored reel stays live unless newly reported
            val oldReports = runCatching {
                firestore.collection("reel_reports").whereEqualTo("reelId", reelId).get().await()
            }.getOrNull()
            oldReports?.documents?.forEach { doc ->
                batch.delete(doc.reference)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteReelForAdminOrCreator(reelId: String): Result<Unit> {
        if (reelId.isBlank()) return Result.failure(IllegalArgumentException("Invalid reel ID"))
        val firestore = db
        if (isGuestMode || firestore == null) {
            guestReels.value = guestReels.value.filterNot { it.id == reelId }
            guestReports.value = guestReports.value.filterNot { it.reelId == reelId }
            guestLikes.value = guestLikes.value - reelId
            guestComments.value = guestComments.value - reelId
            return Result.success(Unit)
        }
        return try {
            val reelRef = firestore.collection("reels").document(reelId)
            // Best-effort cleanup of related reports
            runCatching {
                val reports = firestore.collection("reel_reports").whereEqualTo("reelId", reelId).get().await()
                if (!reports.isEmpty) {
                    val repBatch = firestore.batch()
                    reports.documents.forEach { repBatch.delete(it.reference) }
                    repBatch.commit().await()
                }
            }
            reelRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun incrementReelShareCount(reelId: String): Result<Unit> {
        if (reelId.isBlank()) return Result.failure(IllegalArgumentException("Invalid reel ID"))
        val firestore = db
        if (isGuestMode || firestore == null) {
            guestReels.value = guestReels.value.map { r ->
                if (r.id == reelId) r.copy(sharesCount = r.sharesCount + 1L) else r
            }
            return Result.success(Unit)
        }
        return try {
            firestore.collection("reels")
                .document(reelId)
                .update("sharesCount", FieldValue.increment(1))
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
