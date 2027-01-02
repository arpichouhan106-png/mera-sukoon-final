package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

const val OWNER_EMAIL = "arpichouhan106@gmail.com"
const val OWNER_PUBLIC_DISPLAY_NAME = "Official Host 👑"
const val OWNER_HOST_PIN = "2026"
const val FREE_DAILY_AI_LIMIT = 5
const val FREE_DAILY_POST_LIMIT = 2
const val STORY_LIFETIME_MS = 24L * 60L * 60L * 1000L
const val GUPSHUP_MESSAGE_LIFETIME_MS = 24L * 60L * 60L * 1000L
const val GUPSHUP_MESSAGE_MAX_COUNT = 100
const val VIP_FRAME_DURATION_MS = 24L * 60L * 60L * 1000L
const val GOLD_POST_HIGHLIGHT_MS = 2L * 60L * 60L * 1000L
const val VOICE_MAX_SECONDS = 25
const val VOICE_MAX_BASE64_LEN = 180_000
const val MIN_REWARD_WITHDRAWAL_RS = 51L
const val DEFAULT_LIKE_GOAL_PER_POST = 500L
const val FOUNDING_VIP_LIMIT = 50
const val FOUNDING_VIP_LIKE_GOAL_PER_POST = 250L
const val DEFAULT_POST_REWARD_RS = 51.0
const val DEFAULT_TALK_RATE_PER_MIN_RS = 0.05
const val DEFAULT_FREE_INTRO_MINUTES = 3L

const val ANONYMOUS_USER_SESSION_NAME = "Anjaan Saathi 🎭"
const val ANONYMOUS_LISTENER_SESSION_NAME = "Sukoon Listener 🎧"
const val ANONYMOUS_SESSION_HANDLE = "@private_sukoon"

fun effectivePostLikeGoal(baseGoal: Long, isFoundingVip: Boolean): Long {
    val safeBase = baseGoal.coerceAtLeast(1L)
    return if (isFoundingVip) minOf(safeBase, FOUNDING_VIP_LIKE_GOAL_PER_POST) else safeBase
}

val LISTENER_LANGUAGE_OPTIONS = listOf(
    "🇮🇳 Hindi",
    "🔤 Hinglish",
    "🇬🇧 English"
)

data class RewardsConfig(
    val likeGoalPerPost: Long = DEFAULT_LIKE_GOAL_PER_POST,
    val postRewardRs: Double = DEFAULT_POST_REWARD_RS,
    val talkRatePerMinRs: Double = DEFAULT_TALK_RATE_PER_MIN_RS,
    val minWithdrawalRs: Long = MIN_REWARD_WITHDRAWAL_RS,
    val freeIntroMinutes: Long = DEFAULT_FREE_INTRO_MINUTES
)

@Keep
@IgnoreExtraProperties
data class LiveSettings(
    val postLikeTarget: Int = 500,
    val postRewardAmount: Int = 51,
    val listenerRatePer10Min: Double = 0.50,
    val minWithdrawalAmount: Int = 51,
    val bannerEnabled: Boolean = false,
    val bannerText: String = "",
    val isRewardsClaimEnabled: Boolean = true,
    val isGupShupGamesEnabled: Boolean = true,
    @ServerTimestamp
    val updatedAt: Timestamp? = null,
    val updatedBy: String = ""
)

val LISTENER_MOOD_TOPICS = listOf(
    "❤️ Love & Romance",
    "🥺 Emotional & Deep Talk",
    "💔 Breakup & Heartbreak",
    "🤝 Relationship Advice",
    "🕊️ Zindagi & Sukoon",
    "😂 Comedy & Fun"
)

fun listenerTopicMatches(selectedTopic: String, listenerTopics: List<String>): Boolean {
    if (listenerTopics.isEmpty()) return true
    val normalize: (String) -> String = { raw ->
        raw.replace(Regex("[^a-zA-Z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase()
    }
    val normSelected = normalize(selectedTopic)
    return listenerTopics.any { candidate ->
        val normCand = normalize(candidate)
        normCand == normSelected ||
            normCand.contains(normSelected) ||
            normSelected.contains(normCand) ||
            (normSelected.contains("relationship") && normCand.contains("relationship"))
    }
}

val CHAT_MOOD_OPTIONS = listOf(
    "😊 Khush",
    "🥺 Yaad aa rahi hai",
    "❤️ Pyaar",
    "🤝 Bestie Vibe",
    "😴 Thaka hua",
    "🌿 Sukoon"
)

val CHAT_ICEBREAKERS = listOf(
    "👋 Kaise ho?",
    "🌿 Aaj ka din kaisa raha?",
    "☕ Chai hui ya nahi?",
    "🥺 Yaad aa rahi thi",
    "✨ Ek baat bataun?"
)

val CHAT_REACTION_EMOJIS = listOf("❤️", "😂", "🥺", "🔥", "💓")

data class ChatGestureOption(
    val id: String,
    val emoji: String,
    val label: String,
    val messageText: String
)

val CHAT_GESTURE_OPTIONS = listOf(
    ChatGestureOption("heartbeat", "💓", "Heartbeat", "💓 Sent a Heartbeat Touch"),
    ChatGestureOption("hug", "🤗", "Warm Hug", "🤗 Sent a Warm Hug"),
    ChatGestureOption("rose", "🌹", "Rose", "🌹 Sent you a Rose"),
    ChatGestureOption("miss", "🥺", "Miss You", "🥺 Miss You Touch"),
    ChatGestureOption("chai", "☕", "Chai Invite", "☕ Sent a Chai Invite"),
    ChatGestureOption("highfive", "🙌", "High-Five", "🙌 Sent a High-Five!")
)

val CUSTOM_TOUCH_EMOJIS = listOf(
    "❤️", "😘", "🥰", "😍",
    "😭", "🔥", "🎉", "🍫",
    "🌙", "💫", "🧸", "💐",
    "🤝", "🥳", "😇", "💖"
)

val CUSTOM_MOOD_EMOJIS = listOf(
    "😊", "🥺", "❤️", "😘",
    "🤗", "😢", "😴", "🔥",
    "🌿", "☕", "🎉", "😡"
)

enum class ChatWallpaperTheme(val label: String) {
    SUKOON_MINT("🌿 Sukoon Mint"),
    ISHQ_ROSE("🌸 Ishq Rose"),
    STARRY_NIGHT("🌙 Starry Night"),
    SHAAM_E_CHAI("☕ Shaam-e-Chai"),
    CLASSIC_CLEAN("✨ Classic Clean");

    companion object {
        fun fromName(raw: String?): ChatWallpaperTheme =
            entries.firstOrNull { it.name == raw } ?: SUKOON_MINT
    }
}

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
    val showOnlineStatus: Boolean = true,
    val isCurrentlyOnline: Boolean = false,
    val lastActiveAt: Long = 0L,
    val vipFrameUntilMs: Long = 0L,
    val listenerMode: Boolean = false,
    val listenerStatus: String = "ONLINE", // "ONLINE" or "BUSY"
    val listenerTopics: List<String> = emptyList(),
    val listenerLanguages: List<String> = emptyList(),
    val listenerRating: Double = 0.0,
    val ratingSum: Long = 0L,
    val ratingCount: Long = 0L,
    val listenerSessionsCount: Long = 0L,
    val paidTalkMinutes: Long = 0L,
    val upiId: String = "",
    val liveMood: String = "🌿 Sukoon",
    val preferredAppLanguage: String = "",
    val blockedByOwner: Boolean = false,
    val hideIdInSukoon: Boolean = false,
    @get:PropertyName("isPrivateAccount")
    @PropertyName("isPrivateAccount")
    val isPrivateAccount: Boolean = false,
    @get:PropertyName("isFoundingVip")
    @PropertyName("isFoundingVip")
    val isFoundingVip: Boolean = false,
    val vipNumber: Long = 0L,
    @get:PropertyName("isSundayVipWinner")
    @PropertyName("isSundayVipWinner")
    val isSundayVipWinner: Boolean = false,
    val sundayVipWinnerAtMs: Long = 0L,
    val sundayVipWeekKey: String = "",
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun hasActiveVipFrame(nowMs: Long = System.currentTimeMillis()): Boolean =
        vipFrameUntilMs > nowMs || isFoundingVip || isSundayVipWinner
    fun hasGoldenVipLook(nowMs: Long = System.currentTimeMillis()): Boolean =
        isFoundingVip || isSundayVipWinner || vipFrameUntilMs > nowMs
    fun computedListenerRating(): Double =
        if (ratingCount > 0L) (ratingSum.toDouble() / ratingCount.toDouble()).coerceIn(0.0, 5.0)
        else listenerRating.coerceIn(0.0, 5.0)
    fun isOwnerAccount(): Boolean =
        email.trim().equals(OWNER_EMAIL, ignoreCase = true) || userId == "owner_uid_999" || ownerUid == "owner_uid_999"
    fun publicDisplayName(): String =
        if (isOwnerAccount()) OWNER_PUBLIC_DISPLAY_NAME
        else nickname.ifBlank { name.ifBlank { "Dost" } }

    fun effectiveIsOnline(): Boolean = showOnlineStatus && isCurrentlyOnline

    fun resolvedLastActiveAtMs(): Long = when {
        lastActiveAt > 0L -> lastActiveAt
        lastSeenAt != null -> lastSeenAt.toDate().time
        updatedAt != null -> updatedAt.toDate().time
        else -> 0L
    }

    fun formatPresenceStatus(nowMs: Long = System.currentTimeMillis()): String? {
        if (!showOnlineStatus) return null
        if (isCurrentlyOnline) return "🟢 Active now"
        val ts = resolvedLastActiveAtMs()
        if (ts <= 0L) return "Last seen recently"
        val diffMs = (nowMs - ts).coerceAtLeast(0L)
        val mins = diffMs / 60_000L
        val hours = diffMs / 3_600_000L
        val days = diffMs / 86_400_000L
        return when {
            mins < 1L -> "Last seen Just now"
            mins < 60L -> "Last seen ${mins}m ago"
            hours < 24L -> "Last seen ${hours}h ago"
            else -> "Last seen ${days}d ago"
        }
    }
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
    val isAdultConfirmed: Boolean = false,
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

const val ANONYMOUS_ROOM_DISPLAY_NAME = "Ek Anjaan Saathi 🎭"
const val ANONYMOUS_ROOM_UNIQUE_ID = "@gupt_saathi"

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
    val replyToText: String = "",
    val replyToSenderName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun effectiveCreatedAtMs(fallbackMs: Long = System.currentTimeMillis()): Long =
        createdAt?.toDate()?.time ?: fallbackMs

    fun isGuptAnonymous(): Boolean =
        senderUniqueId == ANONYMOUS_ROOM_UNIQUE_ID || senderName == ANONYMOUS_ROOM_DISPLAY_NAME
}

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
    val listenerChat: Boolean = false,
    val listenerId: String = "",
    val listenerMood: String = "",
    val lastHeartbeatAt: Long = 0L,
    val heartbeatFromUid: String = "",
    val lastGestureEmoji: String = "",
    val lastGestureLabel: String = "",
    val lastGestureAt: Long = 0L,
    val gestureFromUid: String = "",
    val lastMoodEmoji: String = "",
    val lastMoodText: String = "",
    val lastMoodAt: Long = 0L,
    val moodFromUid: String = "",
    val consentStatus: String = "",
    val initiatorUid: String = "",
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
    val timestamp: Long = 0L,
    @get:PropertyName("isSeen")
    @PropertyName("isSeen")
    val isSeen: Boolean = false,
    val seenAt: Long = 0L,
    val reaction: String = "",
    val messageType: String = "text", // "text", "voice", "heartbeat", "gesture", "story_reaction", "image", "video", "call_log"
    val type: String = "",
    val mediaUrl: String? = null,
    val storyId: String? = null,
    val storyPreviewCaption: String? = null,
    val storyThumbnailBase64: String? = null,
    val callType: String = "", // "audio" or "video"
    val callerId: String = "",
    val receiverId: String = "",
    val callStatus: String = "", // "calling", "ended", "missed"
    val status: String = "",
    val replyToText: String = "",
    val replyToSenderName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun effectiveTimestampMs(): Long = timestamp.takeIf { it > 0L } ?: (createdAt?.toDate()?.time ?: 0L)
}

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
    val escalatedFromListener: Boolean = false,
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
    val authorIsFoundingVip: Boolean = false,
    val authorIsSundayVipWinner: Boolean = false,
    val storyType: String = "TEXT", // "PHOTO", "VIDEO", or "TEXT"
    val imageBase64: String? = null,
    val imageUrl: String? = null,
    val mediaUrl: String? = null,
    val isAiGenerated: Boolean = false,
    val aiStyleName: String? = null,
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
    val mentionedUserIds: List<String> = emptyList(),
    val mentionedUsernames: List<String> = emptyList(),
    val originalAuthorUsername: String = "",
    val originalAuthorName: String = "",
    val saveToArchive: Boolean = true,
    val closeFriendsOnly: Boolean = false,
    val hiddenFromUserIds: List<String> = emptyList(),
    val allowReplies: String = "EVERYONE", // "EVERYONE", "FOLLOWING_BACK", "OFF"
    val allowShareToStory: Boolean = true,
    val allowShareAsMessage: Boolean = true,
    val replyCount: Long = 0L,
    val shareCount: Long = 0L,
    val overlayTextScale: Double = 1.0,
    val overlayTextRotation: Double = 0.0,
    val overlayTextBgBox: Boolean = false,
    val overlayTextAlign: String = "CENTER",
    val overlayStickersJson: String = "",
    val drawStrokesJson: String = "",
    val captureMode: String = "NORMAL",
    val lastEditedAtMs: Long = 0L,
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
    val shareCount: Long = 0L,
    val goldHighlightUntilMs: Long = 0L,
    val rewardClaimed: Boolean = false,
    val postType: String = "dil_ki_baat",
    val visibility: String = "public",
    val mediaType: String = "",
    val videoBase64: String? = null,
    val videoDurationMs: Long = 0L,
    val mediaUrl: String? = null,
    val scale: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val authorDisplayName: String = "",
    val authorUsername: String = "",
    val authorAvatarIndex: Long = 0L,
    val authorAvatarBase64: String? = null,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isGoldHighlighted(nowMs: Long = System.currentTimeMillis()): Boolean = goldHighlightUntilMs > nowMs
    fun hasMusic(): Boolean = !musicTitle.isNullOrBlank() && (!musicUrl.isNullOrBlank() || !musicAudioBase64.isNullOrBlank())
    fun isMediaPost(): Boolean = postType.equals("media_post", ignoreCase = true)
    fun isWrittenDilKiBaat(): Boolean = !isMediaPost()
    fun isPrivateVisibility(): Boolean = visibility.equals("private", ignoreCase = true)
    fun isLive(): Boolean = true
    val caption: String get() = text
    val imageBase64: String? get() = customImageBase64
    val likesCount: Long get() = heartUserIds.size.toLong()
}

fun canViewDilKiBaatFeedPost(
    post: DilKiBaatPost,
    currentUserId: String,
    acceptedFollowerIds: Set<String>
): Boolean {
    if (post.isMediaPost()) return false
    if (!post.isPrivateVisibility()) return true
    if (currentUserId.isBlank()) return false
    if (post.authorId == currentUserId) return true
    return post.authorId in acceptedFollowerIds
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

@Keep
@IgnoreExtraProperties
data class RewardClaim(
    @DocumentId val id: String = "",
    val uid: String = "",
    val username: String = "",
    val userName: String = "",
    val email: String = "",
    val upiId: String = "",
    val amount: Long = 0L,
    val sessionsCount: Long = 0L,
    val likesCount: Long = 0L,
    val listenerRating: Double = 0.0,
    val postIds: List<String> = emptyList(),
    val paidTalkMinutes: Long = 0L,
    val status: String = "pending",
    @ServerTimestamp val timestamp: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GlobalNotice(
    @DocumentId val id: String = "",
    val message: String = "",
    @get:PropertyName("isActive")
    @PropertyName("isActive")
    val isActive: Boolean = false,
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class HostProfileConfig(
    @DocumentId val id: String = "host_profile",
    val photoBase64: String = "",
    val updatedBy: String = OWNER_EMAIL,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OwnerEscalationNotification(
    @DocumentId val id: String = "",
    val toEmail: String = OWNER_EMAIL,
    val type: String = "owner_listener_escalation",
    val title: String = "",
    val message: String = "",
    @get:PropertyName("isRead")
    @PropertyName("isRead")
    val isRead: Boolean = false,
    val timestamp: Long = 0L,
    val userId: String = "",
    val userName: String = "",
    val userUniqueId: String = "",
    val chatId: String = "",
    val listenerId: String = "",
    val listenerName: String = "",
    val mood: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveListenerRequest(
    @DocumentId val id: String = "",
    val requesterId: String = "",
    val requesterName: String = "",
    val requesterUniqueId: String = "",
    val requesterAvatarIndex: Long = 0L,
    val requesterAvatarBase64: String? = null,
    val mood: String = "",
    val status: String = "waiting", // "waiting", "matched", "timeout", "cancelled"
    val acceptedByUid: String = "",
    val acceptedByName: String = "",
    val chatId: String = "",
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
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

@Keep
@IgnoreExtraProperties
data class CallSession(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val callerId: String = "",
    val callerName: String = "",
    val callerAvatarIndex: Long = 0L,
    val receiverId: String = "",
    val receiverName: String = "",
    val receiverAvatarIndex: Long = 0L,
    val type: String = "audio", // "audio" or "video"
    val callType: String = "audio", // legacy fallback
    val status: String = "ringing", // "ringing", "connected", "ended"
    val offer: Map<String, String>? = null,
    val answer: Map<String, String>? = null,
    val offerSdp: String = "",
    val offerType: String = "",
    val answerSdp: String = "",
    val answerType: String = "",
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun effectiveCallType(): String = type.ifBlank { callType }.ifBlank { "audio" }
}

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

fun formatChatClockTime(epochMs: Long): String {
    if (epochMs <= 0L) return ""
    return SimpleDateFormat("hh:mm a", Locale.ENGLISH).format(Date(epochMs))
}

fun formatChatDateLabel(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
    if (epochMs <= 0L) return "Today"
    val targetCal = Calendar.getInstance().apply { timeInMillis = epochMs }
    val todayCal = Calendar.getInstance().apply { timeInMillis = nowMs }
    val yesterdayCal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        add(Calendar.DAY_OF_YEAR, -1)
    }
    return when {
        targetCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR) &&
            targetCal.get(Calendar.DAY_OF_YEAR) == todayCal.get(Calendar.DAY_OF_YEAR) -> "Today"
        targetCal.get(Calendar.YEAR) == yesterdayCal.get(Calendar.YEAR) &&
            targetCal.get(Calendar.DAY_OF_YEAR) == yesterdayCal.get(Calendar.DAY_OF_YEAR) -> "Yesterday"
        else -> SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(epochMs))
    }
}
