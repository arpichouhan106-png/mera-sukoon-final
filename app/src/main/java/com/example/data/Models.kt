package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

const val OWNER_EMAIL = "arpichouhan106@gmail.com"
const val OWNER_HOST_PIN = "2026"
const val FREE_DAILY_AI_LIMIT = 5
const val FREE_DAILY_POST_LIMIT = 2
const val STORY_LIFETIME_MS = 24L * 60L * 60L * 1000L
const val VIP_FRAME_DURATION_MS = 24L * 60L * 60L * 1000L
const val GOLD_POST_HIGHLIGHT_MS = 2L * 60L * 60L * 1000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class ConnectionStatus {
    NONE,
    PENDING_SENT,
    PENDING_RECEIVED,
    ACCEPTED
}

@Keep
@IgnoreExtraProperties
data class UserPublicProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val userId: String = "",
    val ownerUid: String = "",
    val email: String = "",
    val name: String = "",
    val nickname: String = "",
    val nicknameLower: String = "",
    val username: String = "",
    val uniqueId: String = "",
    val usernameLower: String = "",
    val avatarIndex: Long = 0L,
    val avatarBase64: String? = null,
    val online: Boolean = true,
    val vipFrameUntilMs: Long = 0L,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasActiveVipFrame(nowMs: Long = System.currentTimeMillis()): Boolean = vipFrameUntilMs > nowMs
}

@Keep
@IgnoreExtraProperties
data class UserPrivateInfo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val googleName: String = "",
    val blockedUserIds: List<String> = emptyList(),
    val sukoonUnlocked: Boolean = false,
    val extraMessagesUnlocked: Boolean = false,
    val dailyAiCount: Long = 0L,
    val dailyAiDate: String = "",
    val dailyStoryPostDate: String = "",
    val dailyPostCount: Long = 0L,
    val extraPostBonus: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class UniqueIdEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val uniqueId: String = "",
    val usernameLower: String = "",
    val nickname: String = "",
    val nicknameLower: String = "",
    val avatarIndex: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RoomMessage(
    @DocumentId val id: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderUniqueId: String = "",
    val senderAvatarIndex: Long = 0L,
    val senderAvatarBase64: String? = null,
    val text: String = "",
    val audioBase64: String? = null,
    val durationSec: Long = 0L,
    val roomId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatRequest(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val ownerUids: List<String> = emptyList(),
    val requesterId: String = "",
    val requesterName: String = "",
    val requesterUniqueId: String = "",
    val requesterAvatarIndex: Long = 0L,
    val receiverId: String = "",
    val receiverName: String = "",
    val receiverUniqueId: String = "",
    val receiverAvatarIndex: Long = 0L,
    val status: String = "PENDING", // "PENDING" or "ACCEPTED"
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateChat(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val ownerUids: List<String> = emptyList(),
    val user1Id: String = "",
    val user1Name: String = "",
    val user1UniqueId: String = "",
    val user1AvatarIndex: Long = 0L,
    val user2Id: String = "",
    val user2Name: String = "",
    val user2UniqueId: String = "",
    val user2AvatarIndex: Long = 0L,
    val status: String = "ACCEPTED",
    val lastMessage: String = "",
    val lastSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PrivateMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val participantIds: List<String> = emptyList(),
    val ownerUids: List<String> = emptyList(),
    val senderId: String = "",
    val senderName: String = "",
    val text: String = "",
    val audioBase64: String? = null,
    val durationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HostChatThread(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val userUniqueId: String = "",
    val userAvatarIndex: Long = 0L,
    val mode: String = "AI", // "AI" or "HUMAN"
    val aiStyle: String = "Dil Se Sukoon",
    val lastMessage: String = "",
    val lastMessageBy: String = "USER", // "USER", "AI", "OWNER"
    @ServerTimestamp val lastUserMessageAt: Timestamp? = null,
    @ServerTimestamp val lastReplyAt: Timestamp? = null,
    val unreadForOwner: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HostChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderRole: String = "USER", // "USER", "AI", "OWNER"
    val style: String? = null,
    val text: String = "",
    val audioBase64: String? = null,
    val durationSec: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class SavedAccount(
    val uid: String,
    val isGuest: Boolean = false,
    val nickname: String,
    val uniqueId: String,
    val avatarIndex: Long = 0L,
    val avatarBase64: String? = null,
    val email: String = "",
    val ownerUid: String = "",
    val lastUsedAt: Long = System.currentTimeMillis()
)

@Keep
@IgnoreExtraProperties
data class StoryItem(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val ownerUid: String = "",
    val authorName: String = "",
    val authorUniqueId: String = "",
    val authorAvatarIndex: Long = 0L,
    val authorAvatarBase64: String? = null,
    val authorVipUntilMs: Long = 0L,
    val storyType: String = "TEXT", // "PHOTO", "VIDEO", or "TEXT"
    val imageBase64: String? = null,
    val videoBase64: String? = null,
    val videoChunkCount: Long = 0L,
    val videoDurationMs: Long = 0L,
    val musicTitle: String? = null,
    val musicArtist: String? = null,
    val musicCoverUrl: String? = null,
    val musicUrl: String? = null,
    val musicAudioBase64: String? = null,
    val musicStartMs: Long = 0L,
    val musicDurationMs: Long = 0L,
    val musicShowLyrics: Boolean = false,
    val musicLyricsText: String? = null,
    val musicFontStyle: String = "POETIC_ITALIC",
    val overlayText: String? = null,
    val overlayTextColor: Long = 0xFFFFFFFFL,
    val overlayTextFont: String = "CLASSIC_SANS",
    val overlayTextX: Double = 0.5,
    val overlayTextY: Double = 0.5,
    val caption: String = "",
    val bgStyleIndex: Long = 0L,
    val visibility: String = "EVERYONE", // "EVERYONE" or "FOLLOWERS"
    val allowedViewerIds: List<String> = emptyList(),
    val allowedOwnerUids: List<String> = emptyList(),
    val viewerIds: List<String> = emptyList(),
    val likes: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
    val expiresAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DilKiBaatPost(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val displayAlias: String = "Ek Anjaan Saathi",
    val text: String = "",
    val category: String = "Dil Ki Baat",
    val moodTag: String = "",
    val bgThemeId: String = "",
    val customImageBase64: String? = null,
    val particleEffect: String = "NONE",
    val fontStyle: String = "POETIC_ITALIC",
    val musicTitle: String? = null,
    val musicArtist: String? = null,
    val musicCoverUrl: String? = null,
    val musicUrl: String? = null,
    val musicAudioBase64: String? = null,
    val musicStartMs: Long = 0L,
    val musicDurationMs: Long = 15_000L,
    val musicShowLyrics: Boolean = false,
    val musicLyricsText: String? = null,
    val musicFontStyle: String = "POETIC_ITALIC",
    val heartUserIds: List<String> = emptyList(),
    val hugUserIds: List<String> = emptyList(),
    val sparkleUserIds: List<String> = emptyList(),
    val goldHighlightUntilMs: Long = 0L,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isGoldHighlighted(nowMs: Long = System.currentTimeMillis()): Boolean = goldHighlightUntilMs > nowMs
    fun hasMusic(): Boolean = !musicTitle.isNullOrBlank() && (!musicUrl.isNullOrBlank() || !musicAudioBase64.isNullOrBlank())
}

@Keep
@IgnoreExtraProperties
data class UserNotificationItem(
    @DocumentId val id: String = "",
    val type: String = "",
    val senderUid: String = "",
    val senderName: String = "",
    val title: String = "",
    val body: String = "",
    @ServerTimestamp val timestamp: Timestamp? = null,
    val isRead: Boolean = false
)

data class ChatRoomInfo(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val emoji: String
)

const val GUPSHUP_ROOM_ID = "room_gupshup"
const val GUPSHUP_ROOM_TITLE = "GupShup Room"

val PUBLIC_CHAT_ROOMS = listOf(
    ChatRoomInfo(
        id = GUPSHUP_ROOM_ID,
        title = GUPSHUP_ROOM_TITLE,
        subtitle = "Sabhi doston ka ek live adda — chai, shayari, filmy baatein aur dil se gupshup!",
        badge = "Live",
        emoji = "💬"
    )
)

fun formatAudioDuration(seconds: Long): String {
    val clamped = seconds.coerceAtLeast(0L)
    val mins = clamped / 60L
    val secs = clamped % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}
