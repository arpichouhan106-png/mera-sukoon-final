package com.example.data

import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl

/**
 * Shared media optimization helper for Cloudinary videos/images and fast-start ExoPlayer buffering.
 */
object CloudinaryMediaHelper {
    const val FAST_VIDEO_TRANSFORM = "f_mp4,q_auto:eco,w_720"
    const val INSTANT_POSTER_TRANSFORM = "so_0,w_540,f_jpg,q_70"
    const val FAST_IMAGE_TRANSFORM = "f_auto,q_auto:eco,w_720"

    private const val CLOUDINARY_VIDEO_MARKER = "/video/upload/"
    private const val CLOUDINARY_IMAGE_MARKER = "/image/upload/"
    private val VERSION_SEGMENT_REGEX = Regex("""^v\d+/""")

    /**
     * Rewrites a Cloudinary video URL to a fast-start compressed MP4 (720p eco).
     * Non-Cloudinary or blank URLs are returned as-is.
     */
    fun optimizeVideoUrl(rawUrl: String?): String {
        val url = rawUrl?.trim().orEmpty()
        if (url.isBlank()) return ""
        if (!url.contains("res.cloudinary.com", ignoreCase = true)) return url
        val idx = url.indexOf(CLOUDINARY_VIDEO_MARKER, ignoreCase = true)
        if (idx < 0) return url
        val prefix = url.substring(0, idx + CLOUDINARY_VIDEO_MARKER.length)
        val remainder = url.substring(idx + CLOUDINARY_VIDEO_MARKER.length)
        if (remainder.startsWith("$FAST_VIDEO_TRANSFORM/", ignoreCase = true)) return url
        return "$prefix$FAST_VIDEO_TRANSFORM/$remainder"
    }

    /**
     * Derives an instant first-frame JPG poster URL from a Cloudinary video URL:
     * `.../video/upload/so_0,w_540,f_jpg,q_70/<public_id>.jpg`
     * Returns empty string for non-Cloudinary or blank URLs.
     */
    fun videoPosterUrl(rawUrl: String?): String {
        val url = rawUrl?.trim().orEmpty()
        if (url.isBlank()) return ""
        if (!url.contains("res.cloudinary.com", ignoreCase = true)) return ""
        val idx = url.indexOf(CLOUDINARY_VIDEO_MARKER, ignoreCase = true)
        if (idx < 0) return ""
        val prefix = url.substring(0, idx + CLOUDINARY_VIDEO_MARKER.length)
        var remainder = url.substring(idx + CLOUDINARY_VIDEO_MARKER.length)
            .substringBefore('?')
            .substringBefore('#')

        // Strip any existing transformation segments before the version segment or public_id
        val versionMatch = Regex("""(?:^|/)v\d+/""").find(remainder)
        if (versionMatch != null) {
            remainder = remainder.substring(versionMatch.range.last + 1)
        } else {
            val segments = remainder.split('/').filter { it.isNotBlank() }
            if (segments.size > 1 && segments.first().contains(',')) {
                remainder = segments.drop(1).joinToString("/")
            }
        }
        remainder = VERSION_SEGMENT_REGEX.replace(remainder, "")

        val dotIdx = remainder.lastIndexOf('.')
        val publicId = if (dotIdx > remainder.lastIndexOf('/')) {
            remainder.substring(0, dotIdx)
        } else {
            remainder
        }.trimStart('/')

        if (publicId.isBlank()) return ""
        return "$prefix$INSTANT_POSTER_TRANSFORM/$publicId.jpg"
    }

    /**
     * Rewrites a Cloudinary image URL to lightweight auto-format (WebP/AVIF) eco quality (max width 720).
     * Non-Cloudinary or blank URLs are returned as-is.
     */
    fun optimizeImageUrl(rawUrl: String?): String {
        val url = rawUrl?.trim().orEmpty()
        if (url.isBlank()) return ""
        if (!url.contains("res.cloudinary.com", ignoreCase = true)) return url
        val idx = url.indexOf(CLOUDINARY_IMAGE_MARKER, ignoreCase = true)
        if (idx < 0) return url
        val prefix = url.substring(0, idx + CLOUDINARY_IMAGE_MARKER.length)
        val remainder = url.substring(idx + CLOUDINARY_IMAGE_MARKER.length)
        if (remainder.startsWith("$FAST_IMAGE_TRANSFORM/", ignoreCase = true)) return url
        return "$prefix$FAST_IMAGE_TRANSFORM/$remainder"
    }

    /**
     * Fast-start ExoPlayer LoadControl shared across Reels, Stories, Posts, and audio previews.
     */
    @OptIn(UnstableApi::class)
    fun buildFastLoadControl(): DefaultLoadControl =
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                2500, // minBufferMs
                8000, // maxBufferMs
                600,  // bufferForPlaybackMs
                1200  // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
}
