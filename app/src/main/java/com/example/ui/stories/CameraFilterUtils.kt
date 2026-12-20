package com.example.ui.stories

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CameraFilterCategory(
    val id: String,
    val label: String
) {
    FOR_YOU("for_you", "✨ For You"),
    REALITY_HD("reality_hd", "🍎 Reality HD"),
    BEAUTY("beauty", "🌸 Beauty"),
    FRAMES("frames", "🖼️ Frames & Collage"),
    CUTE_AR("cute_ar", "🐰 Cute AR")
}

enum class CameraLensFilter(
    val id: String,
    val category: CameraFilterCategory,
    val badgeEmoji: String,
    val label: String,
    val fullTitle: String,
    val previewOverlayColor: Long,
    val previewOverlayAlpha: Float
) {
    // 1. Reality HD & Original
    ORIGINAL_CAMERA(
        id = "original_camera",
        category = CameraFilterCategory.REALITY_HD,
        badgeEmoji = "📷",
        label = "Original",
        fullTitle = "📷 Original (100% Real)",
        previewOverlayColor = 0x00000000L,
        previewOverlayAlpha = 0f
    ),
    IPHONE_TRUE_TONE(
        id = "true_tone",
        category = CameraFilterCategory.REALITY_HD,
        badgeEmoji = "🍎",
        label = "True-Tone HD",
        fullTitle = "🍎 iPhone True-Tone HD",
        previewOverlayColor = 0xFFFFF3E0L,
        previewOverlayAlpha = 0.06f
    ),
    GOLDEN_SUNLIGHT(
        id = "golden_sunlight",
        category = CameraFilterCategory.REALITY_HD,
        badgeEmoji = "☀️",
        label = "Golden Sun",
        fullTitle = "☀️ Golden Sunlight",
        previewOverlayColor = 0xFFFFA726L,
        previewOverlayAlpha = 0.16f
    ),
    BOLLYWOOD_CINEMA(
        id = "bollywood_cinema",
        category = CameraFilterCategory.REALITY_HD,
        badgeEmoji = "🎬",
        label = "Bollywood",
        fullTitle = "🎬 Bollywood Cinema",
        previewOverlayColor = 0xFFFF9800L,
        previewOverlayAlpha = 0.12f
    ),
    MIDNIGHT_AESTHETIC(
        id = "midnight_aesthetic",
        category = CameraFilterCategory.REALITY_HD,
        badgeEmoji = "🌙",
        label = "Midnight",
        fullTitle = "🌙 Midnight Aesthetic",
        previewOverlayColor = 0xFF1A237EL,
        previewOverlayAlpha = 0.18f
    ),
    EMERALD_NATURE(
        id = "emerald_nature",
        category = CameraFilterCategory.REALITY_HD,
        badgeEmoji = "🌿",
        label = "Emerald",
        fullTitle = "🌿 Emerald Nature",
        previewOverlayColor = 0xFF00C853L,
        previewOverlayAlpha = 0.12f
    ),
    VINTAGE_90S(
        id = "vintage_90s",
        category = CameraFilterCategory.REALITY_HD,
        badgeEmoji = "🎞️",
        label = "90s Vintage",
        fullTitle = "🎞️ 90s Vintage Film",
        previewOverlayColor = 0xFFD7CCC8L,
        previewOverlayAlpha = 0.16f
    ),
    NOIR_BW(
        id = "noir_bw",
        category = CameraFilterCategory.REALITY_HD,
        badgeEmoji = "🖤",
        label = "Noir B&W",
        fullTitle = "🖤 Noir B&W Contrast",
        previewOverlayColor = 0xFF000000L,
        previewOverlayAlpha = 0.14f
    ),
    WARM_SEPIA(
        id = "warm_sepia",
        category = CameraFilterCategory.REALITY_HD,
        badgeEmoji = "🤎",
        label = "Warm Sepia",
        fullTitle = "🤎 Warm Sepia Nostalgia",
        previewOverlayColor = 0xFF8D6E63L,
        previewOverlayAlpha = 0.22f
    ),

    // 2. Beauty & Soft Glow
    KOREAN_GLASS_SKIN(
        id = "korean_glass",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "✨",
        label = "Korean Glass",
        fullTitle = "✨ Korean Glass Skin",
        previewOverlayColor = 0xFFFFF8FCL,
        previewOverlayAlpha = 0.14f
    ),
    ROSE_PINK_BLUSH(
        id = "rose_pink_blush",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "🌸",
        label = "Rose Blush",
        fullTitle = "🌸 Rose Pink Blush",
        previewOverlayColor = 0xFFFF80ABL,
        previewOverlayAlpha = 0.15f
    ),
    PEACH_CREAM(
        id = "peach_cream",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "🍑",
        label = "Peach Cream",
        fullTitle = "🍑 Peach & Cream",
        previewOverlayColor = 0xFFFFAB91L,
        previewOverlayAlpha = 0.15f
    ),
    DEWY_FRESH(
        id = "dewy_fresh",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "💧",
        label = "Dewy Fresh",
        fullTitle = "💧 Dewy Fresh Glow",
        previewOverlayColor = 0xFF80DEAEL,
        previewOverlayAlpha = 0.12f
    ),
    NATURAL_GLOW(
        id = "natural_glow",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "🌟",
        label = "Natural Glow",
        fullTitle = "🌟 Natural Luminous Glow",
        previewOverlayColor = 0xFFFFE0B2L,
        previewOverlayAlpha = 0.12f
    ),

    // 3. Frames & Collage Modes
    FRAME_4GRID_BOOTH(
        id = "frame_4grid",
        category = CameraFilterCategory.FRAMES,
        badgeEmoji = "🎞️",
        label = "4-Grid Booth",
        fullTitle = "🎞️ 4-Grid Photo Booth",
        previewOverlayColor = 0xFF0F172AL,
        previewOverlayAlpha = 0.10f
    ),
    FRAME_POLAROID(
        id = "frame_polaroid",
        category = CameraFilterCategory.FRAMES,
        badgeEmoji = "🤍",
        label = "Polaroid",
        fullTitle = "🤍 Cute Polaroid Frame",
        previewOverlayColor = 0xFFFFF8E1L,
        previewOverlayAlpha = 0.06f
    ),
    FRAME_FLOATING_HEARTS(
        id = "frame_hearts",
        category = CameraFilterCategory.FRAMES,
        badgeEmoji = "💕",
        label = "Hearts Frame",
        fullTitle = "💕 Floating Hearts Frame",
        previewOverlayColor = 0xFFFF80ABL,
        previewOverlayAlpha = 0.10f
    ),
    FRAME_BLUE_BUTTERFLIES(
        id = "frame_butterflies",
        category = CameraFilterCategory.FRAMES,
        badgeEmoji = "🦋",
        label = "Butterflies",
        fullTitle = "🦋 Blue Butterflies Frame",
        previewOverlayColor = 0xFF40C4FFL,
        previewOverlayAlpha = 0.11f
    ),
    FRAME_DATE_MOOD_STAMP(
        id = "frame_timestamp",
        category = CameraFilterCategory.FRAMES,
        badgeEmoji = "📅",
        label = "Date & Mood",
        fullTitle = "📅 Aesthetic Date & Mood Stamp",
        previewOverlayColor = 0xFF101820L,
        previewOverlayAlpha = 0.07f
    );

    companion object {
        fun forCategory(category: CameraFilterCategory): List<CameraLensFilter> {
            return when (category) {
                CameraFilterCategory.FOR_YOU -> listOf(
                    ORIGINAL_CAMERA,
                    IPHONE_TRUE_TONE,
                    KOREAN_GLASS_SKIN,
                    ROSE_PINK_BLUSH,
                    GOLDEN_SUNLIGHT,
                    FRAME_POLAROID,
                    BOLLYWOOD_CINEMA,
                    FRAME_FLOATING_HEARTS,
                    MIDNIGHT_AESTHETIC
                )
                CameraFilterCategory.CUTE_AR -> emptyList()
                else -> entries.filter { it.category == category }
            }
        }
    }
}

enum class ArFaceAnchor {
    FOREHEAD,
    EYES,
    NOSE_CHEEKS,
    CHEEKS_TOP,
    AROUND_HEAD
}

enum class ArStickerPreset(
    val id: String,
    val emoji: String,
    val label: String,
    val fullTitle: String,
    val anchor: ArFaceAnchor,
    val defaultX: Float,
    val defaultY: Float,
    val defaultScale: Float = 1f
) {
    BUNNY_EARS("ar_bunny", "🐰", "Bunny Ears", "🐰 Cute Bunny Ears", ArFaceAnchor.FOREHEAD, 0.5f, 0.21f, 1.25f),
    CHEEK_HEARTS("ar_cheek_hearts", "❤️", "Cheek Hearts", "❤️ Rosy Cheek Hearts", ArFaceAnchor.CHEEKS_TOP, 0.5f, 0.46f, 1.0f),
    HAIR_FLOWER("ar_flower", "🌸", "Hair Flower", "🌸 Side Hair Flower", ArFaceAnchor.AROUND_HEAD, 0.66f, 0.23f, 1.1f),
    GOLDEN_CROWN("ar_crown", "👑", "Golden Crown", "👑 Queen Golden Crown", ArFaceAnchor.FOREHEAD, 0.5f, 0.22f, 1.15f),
    RETRO_SUNGLASSES("ar_glasses", "🕶️", "Sunglasses", "🕶️ Retro Sunglasses", ArFaceAnchor.EYES, 0.5f, 0.37f, 1.35f)
}

data class TrackedFaceAnchors(
    val centerX: Float,
    val foreheadY: Float,
    val eyesX: Float,
    val eyesY: Float,
    val noseX: Float,
    val noseY: Float,
    val leftCheekX: Float,
    val rightCheekX: Float,
    val cheeksY: Float,
    val faceWidthNorm: Float,
    val headTiltDeg: Float
)

fun extractTrackedFaceAnchors(
    face: Face,
    imageWidth: Int,
    imageHeight: Int,
    rotationDegrees: Int,
    isFrontCamera: Boolean
): TrackedFaceAnchors {
    val rotated = rotationDegrees == 90 || rotationDegrees == 270
    val uprightW = (if (rotated) imageHeight else imageWidth).toFloat().coerceAtLeast(1f)
    val uprightH = (if (rotated) imageWidth else imageHeight).toFloat().coerceAtLeast(1f)

    fun mapX(rawX: Float): Float {
        val norm = (rawX / uprightW).coerceIn(0.05f, 0.95f)
        return if (isFrontCamera) (1f - norm) else norm
    }

    fun mapY(rawY: Float): Float = (rawY / uprightH).coerceIn(0.05f, 0.95f)

    val box = face.boundingBox
    val centerX = mapX(box.exactCenterX())
    val faceWidthNorm = (box.width().toFloat() / uprightW).coerceIn(0.18f, 0.82f)
    val foreheadY = mapY(box.top - box.height() * 0.12f)

    val leftEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
    val rightEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
    val eyesX = if (leftEye != null && rightEye != null) {
        mapX((leftEye.x + rightEye.x) / 2f)
    } else centerX
    val eyesY = if (leftEye != null && rightEye != null) {
        mapY((leftEye.y + rightEye.y) / 2f)
    } else mapY(box.top + box.height() * 0.37f)

    val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
    val noseX = if (nose != null) mapX(nose.x) else centerX
    val noseY = if (nose != null) mapY(nose.y) else mapY(box.exactCenterY())

    val leftCheek = face.getLandmark(FaceLandmark.LEFT_CHEEK)?.position
    val rightCheek = face.getLandmark(FaceLandmark.RIGHT_CHEEK)?.position
    val leftCheekX = if (leftCheek != null) mapX(leftCheek.x) else (centerX - faceWidthNorm * 0.24f).coerceIn(0.08f, 0.92f)
    val rightCheekX = if (rightCheek != null) mapX(rightCheek.x) else (centerX + faceWidthNorm * 0.24f).coerceIn(0.08f, 0.92f)
    val cheeksY = if (leftCheek != null && rightCheek != null) {
        mapY((leftCheek.y + rightCheek.y) / 2f)
    } else ((eyesY + noseY) / 2f + 0.04f).coerceIn(0.12f, 0.88f)

    val tilt = if (isFrontCamera) -face.headEulerAngleZ else face.headEulerAngleZ
    return TrackedFaceAnchors(
        centerX = centerX,
        foreheadY = foreheadY,
        eyesX = eyesX,
        eyesY = eyesY,
        noseX = noseX,
        noseY = noseY,
        leftCheekX = leftCheekX,
        rightCheekX = rightCheekX,
        cheeksY = cheeksY,
        faceWidthNorm = faceWidthNorm,
        headTiltDeg = tilt.coerceIn(-35f, 35f)
    )
}

fun resolveStickerPositionWithFace(
    preset: ArStickerPreset,
    face: TrackedFaceAnchors?
): Triple<Float, Float, Float> {
    if (face == null) return Triple(preset.defaultX, preset.defaultY, preset.defaultScale)
    val scale = (face.faceWidthNorm / 0.40f).coerceIn(0.75f, 1.55f) * preset.defaultScale
    return when (preset.anchor) {
        ArFaceAnchor.FOREHEAD -> Triple(face.centerX, face.foreheadY, scale)
        ArFaceAnchor.EYES -> Triple(face.eyesX, face.eyesY, scale)
        ArFaceAnchor.NOSE_CHEEKS -> Triple(face.noseX, face.noseY, scale)
        ArFaceAnchor.CHEEKS_TOP -> Triple(face.noseX, face.cheeksY, scale)
        ArFaceAnchor.AROUND_HEAD -> Triple(
            (face.centerX + face.faceWidthNorm * 0.34f).coerceIn(0.12f, 0.88f),
            (face.foreheadY + 0.03f).coerceIn(0.12f, 0.85f),
            scale
        )
    }
}

val SUKOON_MOOD_STICKERS = listOf(
    "✨ Sukoon Mood",
    "🌙 Peaceful Night",
    "☕ Chai & Sukoon",
    "💖 Dil Khush",
    "🎧 Music Mode"
)

data class CameraStickerOverlay(
    val id: String,
    val emoji: String,
    val text: String,
    val isArFace: Boolean,
    val isPill: Boolean,
    val xNorm: Float,
    val yNorm: Float,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f,
    val dualCheekHalfSpread: Float = 0f
)

fun currentFormattedClockSticker(): String {
    return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
}

fun currentFormattedDateTimestamp(): String {
    return SimpleDateFormat("dd MMM yyyy • hh:mm a", Locale.getDefault()).format(Date())
}

private fun toneContrastMatrix(
    saturation: Float,
    contrast: Float,
    rGain: Float = 1f,
    gGain: Float = 1f,
    bGain: Float = 1f,
    rBias: Float = 0f,
    gBias: Float = 0f,
    bBias: Float = 0f
): ColorMatrix {
    val sat = ColorMatrix().apply { setSaturation(saturation) }
    val baseShift = (1f - contrast) * 128f
    val tone = ColorMatrix(
        floatArrayOf(
            contrast * rGain, 0f, 0f, 0f, baseShift + rBias,
            0f, contrast * gGain, 0f, 0f, baseShift + gBias,
            0f, 0f, contrast * bGain, 0f, baseShift + bBias,
            0f, 0f, 0f, 1f, 0f
        )
    )
    return ColorMatrix().apply {
        postConcat(sat)
        postConcat(tone)
    }
}

fun buildAndroidColorMatrix(filter: CameraLensFilter): ColorMatrix {
    return when (filter) {
        CameraLensFilter.ORIGINAL_CAMERA -> ColorMatrix() // 100% raw reality
        CameraLensFilter.IPHONE_TRUE_TONE ->
            toneContrastMatrix(1.12f, 1.09f, 1.03f, 1.01f, 0.96f, 6f, 2f, -4f)
        CameraLensFilter.GOLDEN_SUNLIGHT ->
            toneContrastMatrix(1.24f, 1.08f, 1.16f, 1.03f, 0.78f, 18f, 6f, -12f)
        CameraLensFilter.BOLLYWOOD_CINEMA ->
            toneContrastMatrix(1.22f, 1.20f, 1.10f, 1.02f, 0.88f, 8f, 2f, -8f)
        CameraLensFilter.MIDNIGHT_AESTHETIC ->
            toneContrastMatrix(0.88f, 1.18f, 0.84f, 0.92f, 1.18f, -12f, -8f, 18f)
        CameraLensFilter.EMERALD_NATURE ->
            toneContrastMatrix(1.28f, 1.10f, 0.88f, 1.15f, 0.96f, -6f, 12f, -2f)
        CameraLensFilter.VINTAGE_90S ->
            toneContrastMatrix(0.76f, 0.92f, 1.08f, 1.02f, 0.86f, 18f, 12f, 4f)
        CameraLensFilter.NOIR_BW ->
            toneContrastMatrix(0f, 1.32f, 1f, 1f, 1f, -4f, -4f, -4f)
        CameraLensFilter.WARM_SEPIA -> {
            val sepia = ColorMatrix().apply {
                setSaturation(0f)
                postConcat(
                    ColorMatrix(
                        floatArrayOf(
                            1.18f, 0f, 0f, 0f, 18f,
                            0f, 0.96f, 0f, 0f, 4f,
                            0f, 0f, 0.72f, 0f, -14f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
            sepia
        }

        // Beauty & Glow Lenses
        CameraLensFilter.KOREAN_GLASS_SKIN ->
            toneContrastMatrix(1.06f, 0.96f, 1.04f, 1.03f, 1.06f, 24f, 22f, 26f)
        CameraLensFilter.ROSE_PINK_BLUSH ->
            toneContrastMatrix(1.12f, 1.02f, 1.14f, 0.95f, 1.06f, 18f, 2f, 12f)
        CameraLensFilter.PEACH_CREAM ->
            toneContrastMatrix(1.14f, 1.00f, 1.12f, 1.03f, 0.88f, 20f, 10f, -4f)
        CameraLensFilter.DEWY_FRESH ->
            toneContrastMatrix(1.10f, 1.05f, 0.94f, 1.04f, 1.12f, 6f, 10f, 16f)
        CameraLensFilter.NATURAL_GLOW ->
            toneContrastMatrix(1.14f, 0.98f, 1.05f, 1.03f, 1.00f, 22f, 18f, 12f)

        // Subtle crisp boost on frames
        CameraLensFilter.FRAME_POLAROID ->
            toneContrastMatrix(1.06f, 1.06f, 1.02f, 1.01f, 0.97f, 6f, 4f, 0f)
        CameraLensFilter.FRAME_FLOATING_HEARTS ->
            toneContrastMatrix(1.10f, 1.03f, 1.08f, 0.98f, 1.04f, 10f, 2f, 6f)
        CameraLensFilter.FRAME_BLUE_BUTTERFLIES ->
            toneContrastMatrix(1.08f, 1.05f, 0.95f, 1.02f, 1.12f, 0f, 4f, 12f)
        CameraLensFilter.FRAME_4GRID_BOOTH ->
            toneContrastMatrix(1.05f, 1.12f, 1.02f, 1.02f, 1.02f, 2f, 2f, 2f)
        CameraLensFilter.FRAME_DATE_MOOD_STAMP ->
            toneContrastMatrix(1.08f, 1.08f, 1.03f, 1.01f, 0.97f, 4f, 2f, -2f)
    }
}

fun buildComposeColorMatrix(filter: CameraLensFilter): ComposeColorMatrix {
    return ComposeColorMatrix(buildAndroidColorMatrix(filter).array)
}

@Composable
fun LensFrameOverlay(
    filter: CameraLensFilter,
    modifier: Modifier = Modifier
) {
    if (filter.category != CameraFilterCategory.FRAMES) return

    Box(modifier = modifier.fillMaxSize()) {
        when (filter) {
            CameraLensFilter.FRAME_POLAROID -> {
                // Full Polaroid white border with classic thicker bottom chin & caption
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 22.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .align(Alignment.TopCenter)
                            .background(ComposeColor.White, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(14.dp)
                            .align(Alignment.CenterStart)
                            .background(ComposeColor.White)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(14.dp)
                            .align(Alignment.CenterEnd)
                            .background(ComposeColor.White)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(64.dp)
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 0.dp)
                            .background(ComposeColor.White, RoundedCornerShape(bottomStart = 8.dp, bottomEnd = 8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "🤍 Mera Sukoon • ${currentFormattedDateTimestamp()}",
                            color = ComposeColor(0xFF1E293B),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            CameraLensFilter.FRAME_FLOATING_HEARTS -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                        .border(
                            width = 3.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    ComposeColor(0xFFFF4081),
                                    ComposeColor(0xFFFF80AB),
                                    ComposeColor(0xFFF50057)
                                )
                            ),
                            shape = RoundedCornerShape(24.dp)
                        )
                )
                Text("💕", fontSize = 36.sp, modifier = Modifier.align(Alignment.TopStart).padding(start = 20.dp, top = 76.dp))
                Text("💖", fontSize = 34.sp, modifier = Modifier.align(Alignment.TopEnd).padding(end = 20.dp, top = 76.dp))
                Text("💗", fontSize = 30.sp, modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 180.dp))
                Text("💘", fontSize = 30.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 180.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ComposeColor(0xAA880E4F),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 78.dp)
                ) {
                    Text(
                        text = "✨ Dil Se Sukoon ✨",
                        color = ComposeColor.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                    )
                }
            }

            CameraLensFilter.FRAME_BLUE_BUTTERFLIES -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                        .border(
                            width = 3.dp,
                            brush = Brush.linearGradient(
                                listOf(ComposeColor(0xFF00E5FF), ComposeColor(0xFF2979FF), ComposeColor(0xFF7C4DFF))
                            ),
                            shape = RoundedCornerShape(24.dp)
                        )
                )
                Text("🦋", fontSize = 36.sp, modifier = Modifier.align(Alignment.TopStart).padding(start = 20.dp, top = 76.dp))
                Text("✨", fontSize = 30.sp, modifier = Modifier.align(Alignment.TopEnd).padding(end = 22.dp, top = 78.dp))
                Text("🦋", fontSize = 32.sp, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 22.dp, bottom = 180.dp))
                Text("💠", fontSize = 26.sp, modifier = Modifier.align(Alignment.BottomStart).padding(start = 22.dp, bottom = 182.dp))
            }

            CameraLensFilter.FRAME_4GRID_BOOTH -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(10.dp)
                            .border(3.dp, ComposeColor.White.copy(alpha = 0.8f), RoundedCornerShape(14.dp))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .background(ComposeColor.White.copy(alpha = 0.78f))
                            .align(Alignment.Center)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(3.dp)
                            .background(ComposeColor.White.copy(alpha = 0.78f))
                            .align(Alignment.Center)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = ComposeColor(0xBB0F172A),
                        modifier = Modifier.align(Alignment.TopCenter).padding(top = 78.dp)
                    ) {
                        Text(
                            text = "🎞️ 4-GRID PHOTO BOOTH",
                            color = ComposeColor.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            CameraLensFilter.FRAME_DATE_MOOD_STAMP -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ComposeColor(0xBA0F172A),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 18.dp, bottom = 190.dp)
                ) {
                    Text(
                        text = "📅 ${currentFormattedDateTimestamp()}\n✨ Sukoon Mood",
                        color = ComposeColor(0xFFFFD54F),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            else -> Unit
        }
    }
}

suspend fun renderFilteredSnapBitmap(
    context: Context,
    uri: Uri,
    filter: CameraLensFilter,
    stickers: List<CameraStickerOverlay>
): Bitmap? = withContext(Dispatchers.IO) {
    val src = loadFullHdStoryBitmap(context, uri) ?: return@withContext null
    return@withContext applyFilterAndStickersToBitmap(src, filter, stickers)
}

fun applyFilterAndStickersToBitmap(
    source: Bitmap,
    filter: CameraLensFilter,
    stickers: List<CameraStickerOverlay>,
    recycleSource: Boolean = true
): Bitmap {
    val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(buildAndroidColorMatrix(filter))
    }

    if (filter == CameraLensFilter.FRAME_4GRID_BOOTH) {
        // Draw crisp 2x2 photo booth grid directly onto the bitmap
        val halfW = source.width / 2f
        val halfH = source.height / 2f
        val q1 = RectF(0f, 0f, halfW, halfH)
        val q2 = RectF(halfW, 0f, source.width.toFloat(), halfH)
        val q3 = RectF(0f, halfH, halfW, source.height.toFloat())
        val q4 = RectF(halfW, halfH, source.width.toFloat(), source.height.toFloat())
        canvas.drawBitmap(source, null, q1, paint)
        canvas.drawBitmap(source, null, q2, paint)
        canvas.drawBitmap(source, null, q3, paint)
        canvas.drawBitmap(source, null, q4, paint)
    } else {
        canvas.drawBitmap(source, 0f, 0f, paint)
    }

    if (recycleSource && source != out) {
        runCatching { source.recycle() }
    }

    if (filter.category == CameraFilterCategory.FRAMES) {
        drawFrameOverlayOnCanvas(canvas, out.width.toFloat(), out.height.toFloat(), filter)
    }
    if (stickers.isNotEmpty()) {
        drawStickersOnCanvas(canvas, out.width.toFloat(), out.height.toFloat(), stickers)
    }
    return out
}

private fun drawFrameOverlayOnCanvas(
    canvas: Canvas,
    width: Float,
    height: Float,
    filter: CameraLensFilter
) {
    val shortSide = min(width, height).coerceAtLeast(320f)
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = shortSide * 0.010f
    }
    val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = shortSide * 0.095f
    }
    val margin = shortSide * 0.03f
    val rect = RectF(margin, margin, width - margin, height - margin)
    val radius = shortSide * 0.05f

    when (filter) {
        CameraLensFilter.FRAME_POLAROID -> {
            val whitePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            val sideBorder = shortSide * 0.042f
            val bottomChin = shortSide * 0.165f
            // Top, Left, Right, and thicker Bottom Polaroid frame bars
            canvas.drawRect(0f, 0f, width, sideBorder, whitePaint)
            canvas.drawRect(0f, 0f, sideBorder, height, whitePaint)
            canvas.drawRect(width - sideBorder, 0f, width, height, whitePaint)
            canvas.drawRect(0f, height - bottomChin, width, height, whitePaint)

            val captionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(30, 41, 59)
                textAlign = Paint.Align.CENTER
                textSize = shortSide * 0.038f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val baseline = height - bottomChin / 2f - (captionPaint.ascent() + captionPaint.descent()) / 2f
            canvas.drawText(
                "🤍 Mera Sukoon • ${currentFormattedDateTimestamp()}",
                width / 2f,
                baseline,
                captionPaint
            )
        }

        CameraLensFilter.FRAME_FLOATING_HEARTS -> {
            borderPaint.color = Color.argb(215, 255, 64, 129)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
            canvas.drawText("💕", width * 0.14f, height * 0.13f, emojiPaint)
            canvas.drawText("💖", width * 0.86f, height * 0.13f, emojiPaint)
            canvas.drawText("💗", width * 0.14f, height * 0.86f, emojiPaint)
            canvas.drawText("💘", width * 0.86f, height * 0.86f, emojiPaint)
        }

        CameraLensFilter.FRAME_BLUE_BUTTERFLIES -> {
            borderPaint.color = Color.argb(215, 0, 212, 255)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
            canvas.drawText("🦋", width * 0.14f, height * 0.13f, emojiPaint)
            canvas.drawText("✨", width * 0.86f, height * 0.13f, emojiPaint)
            canvas.drawText("🦋", width * 0.86f, height * 0.86f, emojiPaint)
            canvas.drawText("💠", width * 0.14f, height * 0.86f, emojiPaint)
        }

        CameraLensFilter.FRAME_4GRID_BOOTH -> {
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(225, 255, 255, 255)
                strokeWidth = (shortSide * 0.012f).coerceAtLeast(4f)
            }
            canvas.drawLine(0f, height / 2f, width, height / 2f, linePaint)
            canvas.drawLine(width / 2f, 0f, width / 2f, height, linePaint)
            borderPaint.color = Color.argb(225, 255, 255, 255)
            canvas.drawRect(0f, 0f, width, height, borderPaint)
        }

        CameraLensFilter.FRAME_DATE_MOOD_STAMP -> {
            val stampPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(195, 15, 23, 42)
            }
            val stampTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(255, 213, 79)
                textAlign = Paint.Align.LEFT
                textSize = shortSide * 0.036f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val line1 = "📅 ${currentFormattedDateTimestamp()}"
            val line2 = "✨ Sukoon Mood"
            val w1 = stampTextPaint.measureText(line1)
            val w2 = stampTextPaint.measureText(line2)
            val boxW = max(w1, w2) + shortSide * 0.08f
            val fm = stampTextPaint.fontMetrics
            val lineH = fm.descent - fm.ascent
            val boxH = lineH * 2.3f + shortSide * 0.05f
            val left = width * 0.06f
            val bottom = height * 0.90f
            val stampRect = RectF(left, bottom - boxH, left + boxW, bottom)
            canvas.drawRoundRect(stampRect, shortSide * 0.025f, shortSide * 0.025f, stampPaint)
            canvas.drawText(line1, left + shortSide * 0.04f, stampRect.top + shortSide * 0.045f - fm.ascent, stampTextPaint)
            canvas.drawText(line2, left + shortSide * 0.04f, stampRect.top + shortSide * 0.055f + lineH * 1.15f - fm.ascent, stampTextPaint)
        }

        else -> Unit
    }
}

private fun drawStickersOnCanvas(
    canvas: Canvas,
    width: Float,
    height: Float,
    stickers: List<CameraStickerOverlay>
) {
    val shortSide = min(width, height).coerceAtLeast(320f)
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        setShadowLayer(8f, 0f, 3f, Color.argb(170, 0, 0, 0))
    }
    val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(185, 16, 24, 32)
    }
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (shortSide * 0.003f).coerceAtLeast(2f)
        color = Color.argb(150, 255, 255, 255)
    }

    stickers.forEach { sticker ->
        val cx = (sticker.xNorm.coerceIn(0.08f, 0.92f)) * width
        val cy = (sticker.yNorm.coerceIn(0.08f, 0.92f)) * height
        canvas.save()
        if (kotlin.math.abs(sticker.rotationDeg) > 0.5f) {
            canvas.rotate(sticker.rotationDeg, cx, cy)
        }
        if (sticker.isArFace && sticker.id == ArStickerPreset.CHEEK_HEARTS.id) {
            val spreadPx = (sticker.dualCheekHalfSpread.takeIf { it > 0.02f } ?: 0.13f) * width
            textPaint.textSize = shortSide * 0.10f * sticker.scale.coerceIn(0.6f, 1.8f)
            val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText("❤️", (cx - spreadPx).coerceIn(width * 0.06f, width * 0.94f), cy - yOffset, textPaint)
            canvas.drawText("❤️", (cx + spreadPx).coerceIn(width * 0.06f, width * 0.94f), cy - yOffset, textPaint)
        } else if (sticker.isArFace || !sticker.isPill) {
            textPaint.textSize = shortSide * 0.15f * sticker.scale.coerceIn(0.6f, 1.8f)
            val yOffset = (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(sticker.emoji, cx, cy - yOffset, textPaint)
        } else {
            val label = sticker.text.ifBlank { sticker.emoji }
            textPaint.textSize = shortSide * 0.042f
            val textWidth = textPaint.measureText(label)
            val padH = shortSide * 0.036f
            val padV = shortSide * 0.022f
            val boxW = textWidth + padH * 2f
            val fm = textPaint.fontMetrics
            val boxH = (fm.descent - fm.ascent) + padV * 2f
            val rect = RectF(cx - boxW / 2f, cy - boxH / 2f, cx + boxW / 2f, cy + boxH / 2f)
            val radius = boxH / 2f
            canvas.drawRoundRect(rect, radius, radius, pillPaint)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
            val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(label, cx, baseline, textPaint)
        }
        canvas.restore()
    }
}

/**
 * Compresses captured/gallery HD photo to strictly < 180 KB JPEG so Story upload NEVER fails.
 */
suspend fun encodeBitmapForStoryBase64(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
    try {
        val baos = ByteArrayOutputStream()
        var working = bitmap
        // Step 1: Ensure max dimension fits comfortably in Full HD (1280px max long edge keeps detail crisp under 180 KB)
        val maxEdge = max(working.width, working.height)
        if (maxEdge > 1280) {
            val ratio = 1280f / maxEdge.toFloat()
            val targetW = (working.width * ratio).roundToInt().coerceAtLeast(320)
            val targetH = (working.height * ratio).roundToInt().coerceAtLeast(320)
            working = Bitmap.createScaledBitmap(working, targetW, targetH, true)
        }

        var quality = 88
        working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        while (baos.size() > 175_000 && quality > 48) {
            baos.reset()
            quality -= 6
            working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        }

        var scalePass = 0
        while (baos.size() > 175_000 && scalePass < 3) {
            scalePass++
            val nextW = (working.width * 0.80f).roundToInt().coerceAtLeast(480)
            val nextH = (working.height * 0.80f).roundToInt().coerceAtLeast(480)
            val scaled = Bitmap.createScaledBitmap(working, nextW, nextH, true)
            if (working != bitmap) runCatching { working.recycle() }
            working = scaled
            baos.reset()
            working.compress(Bitmap.CompressFormat.JPEG, 76, baos)
            var q2 = 76
            while (baos.size() > 175_000 && q2 > 45) {
                baos.reset()
                q2 -= 7
                working.compress(Bitmap.CompressFormat.JPEG, q2, baos)
            }
        }

        val bytes = baos.toByteArray()
        if (working != bitmap) runCatching { working.recycle() }
        if (bytes.size > 180_000) {
            return@withContext null
        }
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        b64.takeIf { it.length <= 260_000 }
    } catch (_: Exception) {
        null
    }
}

suspend fun encodeBitmapForChatThumbBase64(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
    try {
        val maxDim = 640
        val scale = min(
            maxDim.toFloat() / max(bitmap.width, 1),
            maxDim.toFloat() / max(bitmap.height, 1)
        ).coerceAtMost(1f)
        var working = if (scale < 0.99f) {
            Bitmap.createScaledBitmap(
                bitmap,
                (bitmap.width * scale).roundToInt().coerceAtLeast(160),
                (bitmap.height * scale).roundToInt().coerceAtLeast(160),
                true
            )
        } else {
            bitmap
        }
        val baos = ByteArrayOutputStream()
        var quality = 82
        working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        while (baos.size() > 105_000 && quality > 42) {
            baos.reset()
            quality -= 8
            working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
        }
        var b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        if (b64.length > 152_000) {
            val smaller = Bitmap.createScaledBitmap(
                working,
                (working.width * 0.72f).roundToInt().coerceAtLeast(160),
                (working.height * 0.72f).roundToInt().coerceAtLeast(160),
                true
            )
            if (working != bitmap) runCatching { working.recycle() }
            working = smaller
            baos.reset()
            working.compress(Bitmap.CompressFormat.JPEG, 70, baos)
            b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        }
        if (working != bitmap) runCatching { working.recycle() }
        b64.takeIf { it.length <= 156_000 }
    } catch (_: Exception) {
        null
    }
}

suspend fun extractFilteredVideoThumbBase64(
    context: Context,
    videoUri: Uri,
    filter: CameraLensFilter,
    stickers: List<CameraStickerOverlay>
): String? = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, videoUri)
        val rawFrame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: retriever.frameAtTime
            ?: return@withContext null
        val filtered = applyFilterAndStickersToBitmap(rawFrame, filter, stickers, recycleSource = true)
        val b64 = encodeBitmapForChatThumbBase64(filtered)
        runCatching { filtered.recycle() }
        b64
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

suspend fun savePhotoToDeviceGallery(
    context: Context,
    bitmap: Bitmap
): Result<String> = withContext(Dispatchers.IO) {
    try {
        val fileName = "MeraSukoon_${System.currentTimeMillis()}.jpg"
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Mera Sukoon")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Gallery mein save nahi ho saka."))
            resolver.openOutputStream(uri)?.use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)
            } ?: return@withContext Result.failure(IllegalStateException("Output stream unavailable."))
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            Result.success("Photo Gallery mein save ho gayi! 🖼️")
        } else {
            @Suppress("DEPRECATION")
            val savedUrl = MediaStore.Images.Media.insertImage(
                resolver,
                bitmap,
                fileName,
                "Mera Sukoon Snap"
            )
            if (savedUrl != null) {
                Result.success("Photo Gallery mein save ho gayi! 🖼️")
            } else {
                Result.failure(IllegalStateException("Gallery permission ya storage unavailable hai."))
            }
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}

suspend fun saveVideoToDeviceGallery(
    context: Context,
    sourceUri: Uri
): Result<String> = withContext(Dispatchers.IO) {
    try {
        val fileName = "MeraSukoon_Vid_${System.currentTimeMillis()}.mp4"
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/Mera Sukoon")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val destUri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: return@withContext Result.failure(IllegalStateException("Video Gallery mein save nahi ho saki."))
            resolver.openInputStream(sourceUri)?.use { input ->
                resolver.openOutputStream(destUri)?.use { output ->
                    input.copyTo(output)
                } ?: return@withContext Result.failure(IllegalStateException("Output stream unavailable."))
            } ?: return@withContext Result.failure(IllegalStateException("Video source unavailable."))
            values.clear()
            values.put(MediaStore.Video.Media.IS_PENDING, 0)
            resolver.update(destUri, values, null, null)
            Result.success("Video Gallery mein save ho gayi! 🎥")
        } else {
            Result.failure(IllegalStateException("Android 10+ par direct gallery save supported hai."))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}
