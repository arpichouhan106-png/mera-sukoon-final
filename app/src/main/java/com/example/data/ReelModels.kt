package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.PropertyName
import com.google.firebase.firestore.ServerTimestamp

const val REEL_STATUS_LIVE = "live"
const val REEL_STATUS_HIDDEN_REVIEW = "hidden_for_review"

const val REEL_MIN_DURATION_SEC = 1L
const val REEL_MAX_DURATION_SEC = 60L
const val REEL_DAILY_UPLOAD_LIMIT = 5
const val REEL_REPORT_HIDE_THRESHOLD = 3
const val REEL_DAY_WINDOW_MS = 24L * 60L * 60L * 1000L

const val REEL_REASON_COPYRIGHT = "Copyright"
const val REEL_REASON_DEEPFAKE_AI = "Deepfake / Fake AI"
const val REEL_REASON_SPAM_ABUSE = "Spam / Abuse"

val REEL_REPORT_REASONS = listOf(
    REEL_REASON_COPYRIGHT,
    REEL_REASON_DEEPFAKE_AI,
    REEL_REASON_SPAM_ABUSE
)

@Keep
@IgnoreExtraProperties
data class ReelItem(
    @DocumentId val id: String = "",
    val creatorId: String = "",
    val creatorName: String = "",
    val creatorUniqueId: String = "",
    val creatorAvatarIndex: Long = 0L,
    val creatorAvatarBase64: String? = null,
    val hideId: Boolean = true,
    val videoUrl: String = "",
    val thumbnailUrl: String = "",
    val caption: String = "",
    val durationSeconds: Long = 30L,
    val fileHash: String = "",
    val hashtags: List<String> = emptyList(),
    val category: String = "Sukoon",
    val audience: String = "Sabhi ke liye",
    @get:PropertyName("isAiGenerated")
    @PropertyName("isAiGenerated")
    val isAiGenerated: Boolean = false,
    val copyrightConfirmed: Boolean = true,
    val highQualityUpload: Boolean = false,
    val hideLikeShareCounts: Boolean = false,
    @get:PropertyName("isVideo")
    @PropertyName("isVideo")
    val isVideo: Boolean = true,
    val type: String = "reel",
    val status: String = REEL_STATUS_LIVE,
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val sharesCount: Long = 0L,
    val reportsCount: Long = 0L,
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun isLive(): Boolean = status == REEL_STATUS_LIVE
    fun isHiddenForReview(): Boolean = status == REEL_STATUS_HIDDEN_REVIEW
}

@Keep
@IgnoreExtraProperties
data class ReelComment(
    @DocumentId val id: String = "",
    val reelId: String = "",
    val userId: String = "",
    val userName: String = "",
    val userUniqueId: String = "",
    val userAvatarIndex: Long = 0L,
    val userAvatarBase64: String? = null,
    val hideId: Boolean = true,
    val text: String = "",
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ReelReport(
    @DocumentId val id: String = "",
    val reelId: String = "",
    val reporterUid: String = "",
    val reporterName: String = "",
    val reason: String = REEL_REASON_SPAM_ABUSE,
    val note: String = "",
    val createdAtMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)
