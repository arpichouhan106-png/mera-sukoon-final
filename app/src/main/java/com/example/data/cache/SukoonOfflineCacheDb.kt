package com.example.data.cache

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import com.example.data.DilKiBaatPost
import com.example.data.PrivateChat
import com.example.data.PrivateMessage
import com.example.data.ReelItem
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

private const val ROOM_CACHE_LIMIT = 15
private const val MAX_INLINE_BASE64_CACHE_LEN = 180_000

@Entity(tableName = "cached_feed_posts")
data class CachedFeedPostEntity(
    @PrimaryKey val id: String,
    val isGold: Boolean,
    val createdAtMs: Long,
    val cachedAtMs: Long,
    val payloadJson: String
)

@Entity(tableName = "cached_reels")
data class CachedReelEntity(
    @PrimaryKey val id: String,
    val createdAtMs: Long,
    val cachedAtMs: Long,
    val payloadJson: String
)

@Entity(tableName = "cached_private_chats")
data class CachedPrivateChatEntity(
    @PrimaryKey val id: String,
    val ownerUserId: String,
    val updatedAtMs: Long,
    val cachedAtMs: Long,
    val payloadJson: String
)

@Entity(tableName = "cached_private_messages")
data class CachedPrivateMessageEntity(
    @PrimaryKey val id: String,
    val chatId: String,
    val ownerUserId: String,
    val timestampMs: Long,
    val cachedAtMs: Long,
    val payloadJson: String
)

@Dao
interface SukoonCacheDao {
    @Query("SELECT * FROM cached_feed_posts ORDER BY isGold DESC, createdAtMs DESC LIMIT 15")
    suspend fun getLatestFeedPosts(): List<CachedFeedPostEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFeedPosts(items: List<CachedFeedPostEntity>)

    @Query("DELETE FROM cached_feed_posts")
    suspend fun clearFeedPosts()

    @Transaction
    suspend fun replaceLatestFeedPosts(items: List<CachedFeedPostEntity>) {
        clearFeedPosts()
        if (items.isNotEmpty()) {
            insertFeedPosts(items.take(ROOM_CACHE_LIMIT))
        }
    }

    @Query("SELECT * FROM cached_reels ORDER BY createdAtMs DESC LIMIT 15")
    suspend fun getLatestReels(): List<CachedReelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReels(items: List<CachedReelEntity>)

    @Query("DELETE FROM cached_reels")
    suspend fun clearReels()

    @Transaction
    suspend fun replaceLatestReels(items: List<CachedReelEntity>) {
        clearReels()
        if (items.isNotEmpty()) {
            insertReels(items.take(ROOM_CACHE_LIMIT))
        }
    }

    @Query("SELECT * FROM cached_private_chats WHERE ownerUserId = :ownerUserId ORDER BY updatedAtMs DESC LIMIT 15")
    suspend fun getLatestPrivateChats(ownerUserId: String): List<CachedPrivateChatEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrivateChats(items: List<CachedPrivateChatEntity>)

    @Query("DELETE FROM cached_private_chats WHERE ownerUserId = :ownerUserId")
    suspend fun clearPrivateChatsForUser(ownerUserId: String)

    @Transaction
    suspend fun replaceLatestPrivateChats(ownerUserId: String, items: List<CachedPrivateChatEntity>) {
        clearPrivateChatsForUser(ownerUserId)
        if (items.isNotEmpty()) {
            insertPrivateChats(items.take(ROOM_CACHE_LIMIT))
        }
    }

    @Query(
        "SELECT * FROM cached_private_messages " +
            "WHERE chatId = :chatId AND ownerUserId = :ownerUserId " +
            "ORDER BY timestampMs DESC LIMIT 15"
    )
    suspend fun getLatestPrivateMessagesDesc(chatId: String, ownerUserId: String): List<CachedPrivateMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrivateMessages(items: List<CachedPrivateMessageEntity>)

    @Query("DELETE FROM cached_private_messages WHERE chatId = :chatId AND ownerUserId = :ownerUserId")
    suspend fun clearPrivateMessagesForChat(chatId: String, ownerUserId: String)

    @Transaction
    suspend fun replaceLatestPrivateMessages(
        chatId: String,
        ownerUserId: String,
        items: List<CachedPrivateMessageEntity>
    ) {
        clearPrivateMessagesForChat(chatId, ownerUserId)
        if (items.isNotEmpty()) {
            insertPrivateMessages(items.takeLast(ROOM_CACHE_LIMIT))
        }
    }
}

@Database(
    entities = [
        CachedFeedPostEntity::class,
        CachedReelEntity::class,
        CachedPrivateChatEntity::class,
        CachedPrivateMessageEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class SukoonOfflineCacheDatabase : RoomDatabase() {
    abstract fun cacheDao(): SukoonCacheDao
}

class SukoonOfflineCacheRepository private constructor(
    private val dao: SukoonCacheDao
) {
    suspend fun getLatestFeedPosts(): List<DilKiBaatPost> = withContext(Dispatchers.IO) {
        runCatching {
            dao.getLatestFeedPosts().mapNotNull { entity ->
                decodeFeedPost(entity.payloadJson)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveFeedPosts(posts: List<DilKiBaatPost>) = withContext(Dispatchers.IO) {
        if (posts.isEmpty()) return@withContext
        val nowMs = System.currentTimeMillis()
        val entities = posts
            .asSequence()
            .filter { it.id.isNotBlank() }
            .take(ROOM_CACHE_LIMIT)
            .map { post ->
                CachedFeedPostEntity(
                    id = post.id,
                    isGold = post.isGoldHighlighted(nowMs),
                    createdAtMs = post.createdAtMs,
                    cachedAtMs = nowMs,
                    payloadJson = encodeFeedPost(post)
                )
            }
            .toList()
        runCatching { dao.replaceLatestFeedPosts(entities) }
    }

    suspend fun getLatestReels(): List<ReelItem> = withContext(Dispatchers.IO) {
        runCatching {
            dao.getLatestReels().mapNotNull { entity ->
                decodeReelItem(entity.payloadJson)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun saveReels(reels: List<ReelItem>) = withContext(Dispatchers.IO) {
        if (reels.isEmpty()) return@withContext
        val nowMs = System.currentTimeMillis()
        val entities = reels
            .asSequence()
            .filter { it.id.isNotBlank() }
            .take(ROOM_CACHE_LIMIT)
            .map { reel ->
                CachedReelEntity(
                    id = reel.id,
                    createdAtMs = reel.createdAtMs,
                    cachedAtMs = nowMs,
                    payloadJson = encodeReelItem(reel)
                )
            }
            .toList()
        runCatching { dao.replaceLatestReels(entities) }
    }

    suspend fun getLatestPrivateChats(ownerUserId: String): List<PrivateChat> = withContext(Dispatchers.IO) {
        if (ownerUserId.isBlank()) return@withContext emptyList()
        runCatching {
            dao.getLatestPrivateChats(ownerUserId).mapNotNull { entity ->
                decodePrivateChat(entity.payloadJson)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun savePrivateChats(ownerUserId: String, chats: List<PrivateChat>) = withContext(Dispatchers.IO) {
        if (ownerUserId.isBlank() || chats.isEmpty()) return@withContext
        val nowMs = System.currentTimeMillis()
        val entities = chats
            .asSequence()
            .filter { it.id.isNotBlank() }
            .take(ROOM_CACHE_LIMIT)
            .map { chat ->
                val updatedMs = chat.updatedAt?.toDate()?.time
                    ?: chat.createdAt?.toDate()?.time
                    ?: nowMs
                CachedPrivateChatEntity(
                    id = chat.id,
                    ownerUserId = ownerUserId,
                    updatedAtMs = updatedMs,
                    cachedAtMs = nowMs,
                    payloadJson = encodePrivateChat(chat, updatedMs)
                )
            }
            .toList()
        runCatching { dao.replaceLatestPrivateChats(ownerUserId, entities) }
    }

    suspend fun getLatestPrivateMessages(chatId: String, ownerUserId: String): List<PrivateMessage> =
        withContext(Dispatchers.IO) {
            if (chatId.isBlank() || ownerUserId.isBlank()) return@withContext emptyList()
            runCatching {
                dao.getLatestPrivateMessagesDesc(chatId, ownerUserId)
                    .mapNotNull { decodePrivateMessage(it.payloadJson) }
                    .sortedBy { it.effectiveTimestampMs().takeIf { ms -> ms > 0L } ?: Long.MAX_VALUE }
            }.getOrDefault(emptyList())
        }

    suspend fun savePrivateMessages(
        chatId: String,
        ownerUserId: String,
        messages: List<PrivateMessage>
    ) = withContext(Dispatchers.IO) {
        if (chatId.isBlank() || ownerUserId.isBlank() || messages.isEmpty()) return@withContext
        val nowMs = System.currentTimeMillis()
        val entities = messages
            .filter { it.id.isNotBlank() }
            .takeLast(ROOM_CACHE_LIMIT)
            .map { msg ->
                val tsMs = msg.effectiveTimestampMs().takeIf { it > 0L } ?: nowMs
                CachedPrivateMessageEntity(
                    id = msg.id,
                    chatId = chatId,
                    ownerUserId = ownerUserId,
                    timestampMs = tsMs,
                    cachedAtMs = nowMs,
                    payloadJson = encodePrivateMessage(msg, tsMs)
                )
            }
        runCatching { dao.replaceLatestPrivateMessages(chatId, ownerUserId, entities) }
    }

    companion object {
        @Volatile
        private var instance: SukoonOfflineCacheRepository? = null

        fun getInstance(context: Context): SukoonOfflineCacheRepository {
            return instance ?: synchronized(this) {
                instance ?: run {
                    val db = Room.databaseBuilder(
                        context.applicationContext,
                        SukoonOfflineCacheDatabase::class.java,
                        "mera_sukoon_offline_cache.db"
                    )
                        .fallbackToDestructiveMigration(dropAllTables = true)
                        .build()
                    SukoonOfflineCacheRepository(db.cacheDao()).also { instance = it }
                }
            }
        }
    }
}

private fun String?.boundForCache(): String? =
    this?.takeIf { it.isNotBlank() && it.length <= MAX_INLINE_BASE64_CACHE_LEN }

private fun List<String>.toJsonArray(): JSONArray = JSONArray().apply {
    forEach { put(it) }
}

private fun JSONArray?.toStringList(): List<String> {
    if (this == null) return emptyList()
    val out = ArrayList<String>(length())
    for (i in 0 until length()) {
        val value = optString(i)
        if (value.isNotBlank()) out.add(value)
    }
    return out
}

private fun encodeFeedPost(post: DilKiBaatPost): String = JSONObject().apply {
    put("id", post.id)
    put("authorId", post.authorId)
    put("displayAlias", post.displayAlias)
    put("text", post.text)
    put("category", post.category)
    put("moodTag", post.moodTag)
    put("bgThemeId", post.bgThemeId)
    put("customImageBase64", post.customImageBase64.boundForCache() ?: "")
    put("particleEffect", post.particleEffect)
    put("fontStyle", post.fontStyle)
    put("musicTitle", post.musicTitle ?: "")
    put("musicArtist", post.musicArtist ?: "")
    put("musicCoverUrl", post.musicCoverUrl ?: "")
    put("musicUrl", post.musicUrl ?: "")
    put("musicAudioBase64", post.musicAudioBase64.boundForCache() ?: "")
    put("musicStartMs", post.musicStartMs)
    put("musicDurationMs", post.musicDurationMs)
    put("musicShowLyrics", post.musicShowLyrics)
    put("musicLyricsText", post.musicLyricsText ?: "")
    put("musicFontStyle", post.musicFontStyle)
    put("heartUserIds", post.heartUserIds.toJsonArray())
    put("hugUserIds", post.hugUserIds.toJsonArray())
    put("sparkleUserIds", post.sparkleUserIds.toJsonArray())
    put("shareCount", post.shareCount)
    put("goldHighlightUntilMs", post.goldHighlightUntilMs)
    put("rewardClaimed", post.rewardClaimed)
    put("postType", post.postType)
    put("visibility", post.visibility)
    put("mediaType", post.mediaType)
    put("videoDurationMs", post.videoDurationMs)
    put("mediaUrl", post.mediaUrl ?: "")
    put("scale", post.scale.toDouble())
    put("offsetX", post.offsetX.toDouble())
    put("offsetY", post.offsetY.toDouble())
    put("authorDisplayName", post.authorDisplayName)
    put("authorUsername", post.authorUsername)
    put("authorAvatarIndex", post.authorAvatarIndex)
    put("authorAvatarBase64", post.authorAvatarBase64.boundForCache() ?: "")
    put("createdAtMs", post.createdAtMs)
}.toString()

private fun decodeFeedPost(raw: String): DilKiBaatPost? = runCatching {
    val obj = JSONObject(raw)
    val createdAtMs = obj.optLong("createdAtMs", 0L)
    DilKiBaatPost(
        id = obj.optString("id"),
        authorId = obj.optString("authorId"),
        displayAlias = obj.optString("displayAlias", "Ek Anjaan Saathi"),
        text = obj.optString("text"),
        category = obj.optString("category", "Dil Ki Baat"),
        moodTag = obj.optString("moodTag"),
        bgThemeId = obj.optString("bgThemeId"),
        customImageBase64 = obj.optString("customImageBase64").takeIf { it.isNotBlank() },
        particleEffect = obj.optString("particleEffect", "NONE"),
        fontStyle = obj.optString("fontStyle", "POETIC_ITALIC"),
        musicTitle = obj.optString("musicTitle").takeIf { it.isNotBlank() },
        musicArtist = obj.optString("musicArtist").takeIf { it.isNotBlank() },
        musicCoverUrl = obj.optString("musicCoverUrl").takeIf { it.isNotBlank() },
        musicUrl = obj.optString("musicUrl").takeIf { it.isNotBlank() },
        musicAudioBase64 = obj.optString("musicAudioBase64").takeIf { it.isNotBlank() },
        musicStartMs = obj.optLong("musicStartMs", 0L),
        musicDurationMs = obj.optLong("musicDurationMs", 15_000L),
        musicShowLyrics = obj.optBoolean("musicShowLyrics", false),
        musicLyricsText = obj.optString("musicLyricsText").takeIf { it.isNotBlank() },
        musicFontStyle = obj.optString("musicFontStyle", "POETIC_ITALIC"),
        heartUserIds = obj.optJSONArray("heartUserIds").toStringList(),
        hugUserIds = obj.optJSONArray("hugUserIds").toStringList(),
        sparkleUserIds = obj.optJSONArray("sparkleUserIds").toStringList(),
        shareCount = obj.optLong("shareCount", 0L),
        goldHighlightUntilMs = obj.optLong("goldHighlightUntilMs", 0L),
        rewardClaimed = obj.optBoolean("rewardClaimed", false),
        postType = obj.optString("postType", "dil_ki_baat"),
        visibility = obj.optString("visibility", "public"),
        mediaType = obj.optString("mediaType"),
        videoDurationMs = obj.optLong("videoDurationMs", 0L),
        mediaUrl = obj.optString("mediaUrl").takeIf { it.isNotBlank() },
        scale = obj.optDouble("scale", 1.0).toFloat(),
        offsetX = obj.optDouble("offsetX", 0.0).toFloat(),
        offsetY = obj.optDouble("offsetY", 0.0).toFloat(),
        authorDisplayName = obj.optString("authorDisplayName"),
        authorUsername = obj.optString("authorUsername"),
        authorAvatarIndex = obj.optLong("authorAvatarIndex", 0L),
        authorAvatarBase64 = obj.optString("authorAvatarBase64").takeIf { it.isNotBlank() },
        createdAtMs = createdAtMs,
        createdAt = createdAtMs.takeIf { it > 0L }?.let { Timestamp(Date(it)) }
    )
}.getOrNull()

internal fun encodeReelItem(reel: ReelItem): String = JSONObject().apply {
    put("id", reel.id)
    put("creatorId", reel.creatorId)
    put("creatorName", reel.creatorName)
    put("creatorUniqueId", reel.creatorUniqueId)
    put("creatorAvatarIndex", reel.creatorAvatarIndex)
    put("creatorAvatarBase64", reel.creatorAvatarBase64.boundForCache() ?: "")
    put("videoUrl", reel.videoUrl)
    put("thumbnailUrl", reel.thumbnailUrl)
    put("caption", reel.caption)
    put("durationSeconds", reel.durationSeconds)
    put("fileHash", reel.fileHash)
    put("hashtags", reel.hashtags.toJsonArray())
    put("category", reel.category)
    put("audience", reel.audience)
    put("isAiGenerated", reel.isAiGenerated)
    put("copyrightConfirmed", reel.copyrightConfirmed)
    put("highQualityUpload", reel.highQualityUpload)
    put("hideLikeShareCounts", reel.hideLikeShareCounts)
    put("isVideo", reel.isVideo)
    put("type", reel.type)
    put("status", reel.status)
    put("likesCount", reel.likesCount)
    put("commentsCount", reel.commentsCount)
    put("sharesCount", reel.sharesCount)
    put("reportsCount", reel.reportsCount)
    put("createdAtMs", reel.createdAtMs)
}.toString()

internal fun decodeReelItem(raw: String): ReelItem? = runCatching {
    val obj = JSONObject(raw)
    val createdAtMs = obj.optLong("createdAtMs", 0L)
    ReelItem(
        id = obj.optString("id"),
        creatorId = obj.optString("creatorId"),
        creatorName = obj.optString("creatorName"),
        creatorUniqueId = obj.optString("creatorUniqueId"),
        creatorAvatarIndex = obj.optLong("creatorAvatarIndex", 0L),
        creatorAvatarBase64 = obj.optString("creatorAvatarBase64").takeIf { it.isNotBlank() },
        videoUrl = obj.optString("videoUrl"),
        thumbnailUrl = obj.optString("thumbnailUrl"),
        caption = obj.optString("caption"),
        durationSeconds = obj.optLong("durationSeconds", 30L),
        fileHash = obj.optString("fileHash"),
        hashtags = obj.optJSONArray("hashtags").toStringList(),
        category = obj.optString("category", "Sukoon"),
        audience = obj.optString("audience", "Sabhi ke liye"),
        isAiGenerated = obj.optBoolean("isAiGenerated", false),
        copyrightConfirmed = obj.optBoolean("copyrightConfirmed", true),
        highQualityUpload = obj.optBoolean("highQualityUpload", false),
        hideLikeShareCounts = obj.optBoolean("hideLikeShareCounts", false),
        isVideo = obj.optBoolean("isVideo", true),
        type = obj.optString("type", "reel"),
        status = obj.optString("status", "live"),
        likesCount = obj.optLong("likesCount", 0L),
        commentsCount = obj.optLong("commentsCount", 0L),
        sharesCount = obj.optLong("sharesCount", 0L),
        reportsCount = obj.optLong("reportsCount", 0L),
        createdAtMs = createdAtMs,
        createdAt = createdAtMs.takeIf { it > 0L }?.let { Timestamp(Date(it)) }
    )
}.getOrNull()

private fun encodePrivateChat(chat: PrivateChat, updatedAtMs: Long): String = JSONObject().apply {
    put("id", chat.id)
    put("participantIds", chat.participantIds.toJsonArray())
    put("ownerUids", chat.ownerUids.toJsonArray())
    put("user1Id", chat.user1Id)
    put("user1Name", chat.user1Name)
    put("user1UniqueId", chat.user1UniqueId)
    put("user1AvatarIndex", chat.user1AvatarIndex)
    put("user2Id", chat.user2Id)
    put("user2Name", chat.user2Name)
    put("user2UniqueId", chat.user2UniqueId)
    put("user2AvatarIndex", chat.user2AvatarIndex)
    put("status", chat.status)
    put("lastMessage", chat.lastMessage)
    put("lastSenderId", chat.lastSenderId)
    put("listenerChat", chat.listenerChat)
    put("listenerId", chat.listenerId)
    put("listenerMood", chat.listenerMood)
    put("lastHeartbeatAt", chat.lastHeartbeatAt)
    put("heartbeatFromUid", chat.heartbeatFromUid)
    put("lastGestureEmoji", chat.lastGestureEmoji)
    put("lastGestureLabel", chat.lastGestureLabel)
    put("lastGestureAt", chat.lastGestureAt)
    put("gestureFromUid", chat.gestureFromUid)
    put("lastMoodEmoji", chat.lastMoodEmoji)
    put("lastMoodText", chat.lastMoodText)
    put("lastMoodAt", chat.lastMoodAt)
    put("moodFromUid", chat.moodFromUid)
    put("updatedAtMs", updatedAtMs)
}.toString()

private fun decodePrivateChat(raw: String): PrivateChat? = runCatching {
    val obj = JSONObject(raw)
    val updatedAtMs = obj.optLong("updatedAtMs", 0L)
    val ts = updatedAtMs.takeIf { it > 0L }?.let { Timestamp(Date(it)) }
    PrivateChat(
        id = obj.optString("id"),
        participantIds = obj.optJSONArray("participantIds").toStringList(),
        ownerUids = obj.optJSONArray("ownerUids").toStringList(),
        user1Id = obj.optString("user1Id"),
        user1Name = obj.optString("user1Name"),
        user1UniqueId = obj.optString("user1UniqueId"),
        user1AvatarIndex = obj.optLong("user1AvatarIndex", 0L),
        user2Id = obj.optString("user2Id"),
        user2Name = obj.optString("user2Name"),
        user2UniqueId = obj.optString("user2UniqueId"),
        user2AvatarIndex = obj.optLong("user2AvatarIndex", 0L),
        status = obj.optString("status", "ACCEPTED"),
        lastMessage = obj.optString("lastMessage"),
        lastSenderId = obj.optString("lastSenderId"),
        listenerChat = obj.optBoolean("listenerChat", false),
        listenerId = obj.optString("listenerId"),
        listenerMood = obj.optString("listenerMood"),
        lastHeartbeatAt = obj.optLong("lastHeartbeatAt", 0L),
        heartbeatFromUid = obj.optString("heartbeatFromUid"),
        lastGestureEmoji = obj.optString("lastGestureEmoji"),
        lastGestureLabel = obj.optString("lastGestureLabel"),
        lastGestureAt = obj.optLong("lastGestureAt", 0L),
        gestureFromUid = obj.optString("gestureFromUid"),
        lastMoodEmoji = obj.optString("lastMoodEmoji"),
        lastMoodText = obj.optString("lastMoodText"),
        lastMoodAt = obj.optLong("lastMoodAt", 0L),
        moodFromUid = obj.optString("moodFromUid"),
        createdAt = ts,
        updatedAt = ts
    )
}.getOrNull()

private fun encodePrivateMessage(msg: PrivateMessage, timestampMs: Long): String = JSONObject().apply {
    put("id", msg.id)
    put("chatId", msg.chatId)
    put("participantIds", msg.participantIds.toJsonArray())
    put("ownerUids", msg.ownerUids.toJsonArray())
    put("senderId", msg.senderId)
    put("senderName", msg.senderName)
    put("text", msg.text)
    put("audioBase64", msg.audioBase64.boundForCache() ?: "")
    put("durationSec", msg.durationSec)
    put("timestamp", timestampMs)
    put("isSeen", msg.isSeen)
    put("seenAt", msg.seenAt)
    put("reaction", msg.reaction)
    put("messageType", msg.messageType)
    put("type", msg.type)
    put("mediaUrl", msg.mediaUrl ?: "")
    put("storyId", msg.storyId ?: "")
    put("storyPreviewCaption", msg.storyPreviewCaption ?: "")
    put("storyThumbnailBase64", msg.storyThumbnailBase64.boundForCache() ?: "")
    put("callType", msg.callType)
    put("callerId", msg.callerId)
    put("receiverId", msg.receiverId)
    put("callStatus", msg.callStatus)
    put("status", msg.status)
    put("replyToText", msg.replyToText)
    put("replyToSenderName", msg.replyToSenderName)
}.toString()

private fun decodePrivateMessage(raw: String): PrivateMessage? = runCatching {
    val obj = JSONObject(raw)
    val tsMs = obj.optLong("timestamp", 0L)
    PrivateMessage(
        id = obj.optString("id"),
        chatId = obj.optString("chatId"),
        participantIds = obj.optJSONArray("participantIds").toStringList(),
        ownerUids = obj.optJSONArray("ownerUids").toStringList(),
        senderId = obj.optString("senderId"),
        senderName = obj.optString("senderName"),
        text = obj.optString("text"),
        audioBase64 = obj.optString("audioBase64").takeIf { it.isNotBlank() },
        durationSec = obj.optLong("durationSec", 0L),
        timestamp = tsMs,
        isSeen = obj.optBoolean("isSeen", false),
        seenAt = obj.optLong("seenAt", 0L),
        reaction = obj.optString("reaction"),
        messageType = obj.optString("messageType", "text"),
        type = obj.optString("type"),
        mediaUrl = obj.optString("mediaUrl").takeIf { it.isNotBlank() },
        storyId = obj.optString("storyId").takeIf { it.isNotBlank() },
        storyPreviewCaption = obj.optString("storyPreviewCaption").takeIf { it.isNotBlank() },
        storyThumbnailBase64 = obj.optString("storyThumbnailBase64").takeIf { it.isNotBlank() },
        callType = obj.optString("callType"),
        callerId = obj.optString("callerId"),
        receiverId = obj.optString("receiverId"),
        callStatus = obj.optString("callStatus"),
        status = obj.optString("status"),
        replyToText = obj.optString("replyToText"),
        replyToSenderName = obj.optString("replyToSenderName"),
        createdAt = tsMs.takeIf { it > 0L }?.let { Timestamp(Date(it)) }
    )
}.getOrNull()
