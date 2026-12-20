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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
    BEAUTY("beauty", "✨ Beauty"),
    MOOD("mood", "🎬 Mood"),
    CUTE_AR("cute_ar", "🐰 Cute AR"),
    DESI("desi", "🪔 Desi")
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
    // 1. Beauty & True-Tone (8)
    IPHONE_TRUE_TONE(
        id = "true_tone",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "🍎",
        label = "True-Tone HD",
        fullTitle = "🍎 iPhone True-Tone HD",
        previewOverlayColor = 0xFFFFF4E6L,
        previewOverlayAlpha = 0.03f
    ),
    KOREAN_GLASS_SKIN(
        id = "korean_glass",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "✨",
        label = "Korean Glass",
        fullTitle = "✨ Korean Glass Skin",
        previewOverlayColor = 0xFFF3E5F5L,
        previewOverlayAlpha = 0.07f
    ),
    ROSE_PINK_GLOW(
        id = "rose_pink",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "🌸",
        label = "Rose Glow",
        fullTitle = "🌸 Rose Pink Glow",
        previewOverlayColor = 0xFFFFCDD2L,
        previewOverlayAlpha = 0.10f
    ),
    PEACH_CREAM(
        id = "peach_cream",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "🍑",
        label = "Peach Cream",
        fullTitle = "🍑 Peach & Cream",
        previewOverlayColor = 0xFFFFCCBCL,
        previewOverlayAlpha = 0.09f
    ),
    WARM_SUNLIGHT(
        id = "warm_sunlight",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "☀️",
        label = "Warm Sun",
        fullTitle = "☀️ Warm Sunlight",
        previewOverlayColor = 0xFFFFE082L,
        previewOverlayAlpha = 0.10f
    ),
    DEWY_FRESH(
        id = "dewy_fresh",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "💧",
        label = "Dewy Fresh",
        fullTitle = "💧 Dewy Fresh",
        previewOverlayColor = 0xFFE0F7FAL,
        previewOverlayAlpha = 0.08f
    ),
    SOFT_PORCELAIN(
        id = "soft_porcelain",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "🌟",
        label = "Porcelain",
        fullTitle = "🌟 Soft Porcelain",
        previewOverlayColor = 0xFFFFF8E1L,
        previewOverlayAlpha = 0.07f
    ),
    NATURAL_GLOW(
        id = "natural_glow",
        category = CameraFilterCategory.BEAUTY,
        badgeEmoji = "✨",
        label = "Natural Glow",
        fullTitle = "✨ Natural Glow",
        previewOverlayColor = 0xFFFFE8F0L,
        previewOverlayAlpha = 0.08f
    ),

    // 2. Mood & Cinematic (10)
    BOLLYWOOD_CINEMA(
        id = "bollywood_cinema",
        category = CameraFilterCategory.MOOD,
        badgeEmoji = "🎬",
        label = "Bollywood",
        fullTitle = "🎬 Bollywood Cinema",
        previewOverlayColor = 0xFFFFB74DL,
        previewOverlayAlpha = 0.10f
    ),
    GOLDEN_HOUR(
        id = "golden_hour",
        category = CameraFilterCategory.MOOD,
        badgeEmoji = "🌅",
        label = "Golden Hour",
        fullTitle = "🌅 Golden Hour",
        previewOverlayColor = 0xFFFFA726L,
        previewOverlayAlpha = 0.14f
    ),
    MIDNIGHT_AESTHETIC(
        id = "midnight",
        category = CameraFilterCategory.MOOD,
        badgeEmoji = "🌙",
        label = "Midnight",
        fullTitle = "🌙 Midnight Aesthetic",
        previewOverlayColor = 0xFF1A237EL,
        previewOverlayAlpha = 0.14f
    ),
    FRESH_EMERALD(
        id = "fresh_emerald",
        category = CameraFilterCategory.MOOD,
        badgeEmoji = "🌿",
        label = "Emerald",
        fullTitle = "🌿 Fresh Emerald",
        previewOverlayColor = 0xFF00897BL,
        previewOverlayAlpha = 0.11f
    ),
    RETRO_90S_VINTAGE(
        id = "retro_90s",
        category = CameraFilterCategory.MOOD,
        badgeEmoji = "🎞️",
        label = "90s Vintage",
        fullTitle = "🎞️ 90s Vintage",
        previewOverlayColor = 0xFFD7CCC8L,
        previewOverlayAlpha = 0.13f
    ),
    CLASSIC_BW(
        id = "classic_bw",
        category = CameraFilterCategory.MOOD,
        badgeEmoji = "🖤",
        label = "Classic B&W",
        fullTitle = "🖤 Classic B&W",
        previewOverlayColor = 0xFF000000L,
        previewOverlayAlpha = 0.05f
    ),
    SEPIA_NOSTALGIA(
        id = "sepia",
        category = CameraFilterCategory.MOOD,
        badgeEmoji = "🤎",
        label = "Sepia",
        fullTitle = "🤎 Sepia Nostalgia",
        previewOverlayColor = 0xFF8D6E63L,
        previewOverlayAlpha = 0.15f
    ),
    NEON_CYBER(
        id = "neon_cyber",
        category = CameraFilterCategory.MOOD,
        badgeEmoji = "💜",
        label = "Neon Cyber",
        fullTitle = "💜 Neon Cyber",
        previewOverlayColor = 0xFFAA00FFL,
        previewOverlayAlpha = 0.13f
    ),
    OCEAN_TEAL(
        id = "ocean_teal",
        category = CameraFilterCategory.MOOD,
        badgeEmoji = "🌊",
        label = "Ocean Teal",
        fullTitle = "🌊 Ocean Teal",
        previewOverlayColor = 0xFF00ACC1L,
        previewOverlayAlpha = 0.12f
    ),
    SUNSET_CORAL(
        id = "sunset_coral",
        category = CameraFilterCategory.MOOD,
        badgeEmoji = "🔥",
        label = "Sunset Coral",
        fullTitle = "🔥 Sunset Coral",
        previewOverlayColor = 0xFFFF7043L,
        previewOverlayAlpha = 0.13f
    ),

    // 3. Desi & Festive (4)
    DIWALI_SPARKLE(
        id = "diwali_sparkle",
        category = CameraFilterCategory.DESI,
        badgeEmoji = "🪔",
        label = "Diwali Sparkle",
        fullTitle = "🪔 Diwali Sparkle",
        previewOverlayColor = 0xFFFFCA28L,
        previewOverlayAlpha = 0.13f
    ),
    HOLI_COLORS(
        id = "holi_colors",
        category = CameraFilterCategory.DESI,
        badgeEmoji = "🎨",
        label = "Holi Colors",
        fullTitle = "🎨 Holi Colors",
        previewOverlayColor = 0xFFFF4081L,
        previewOverlayAlpha = 0.10f
    ),
    DIL_SE_SUKOON(
        id = "dil_se_sukoon",
        category = CameraFilterCategory.DESI,
        badgeEmoji = "❤️",
        label = "Dil Se Sukoon",
        fullTitle = "❤️ Dil Se Sukoon",
        previewOverlayColor = 0xFFE91E63L,
        previewOverlayAlpha = 0.09f
    ),
    MONSOON_RAIN(
        id = "monsoon_rain",
        category = CameraFilterCategory.DESI,
        badgeEmoji = "🌧️",
        label = "Monsoon Rain",
        fullTitle = "🌧️ Monsoon Rain",
        previewOverlayColor = 0xFF26A69AL,
        previewOverlayAlpha = 0.13f
    );

    companion object {
        fun forCategory(category: CameraFilterCategory): List<CameraLensFilter> =
            entries.filter { it.category == category }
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
    val anchor: ArFaceAnchor,
    val defaultX: Float,
    val defaultY: Float,
    val defaultScale: Float = 1f
) {
    QUEEN_CROWN("ar_crown", "👑", "Queen Crown", ArFaceAnchor.FOREHEAD, 0.5f, 0.23f, 1.05f),
    HEART_EYES("ar_heart_eyes", "😍", "Heart Eyes", ArFaceAnchor.EYES, 0.5f, 0.37f, 1.10f),
    COOL_GLASSES("ar_glasses", "🕶️", "Cool Glasses", ArFaceAnchor.EYES, 0.5f, 0.37f, 1.25f),
    BUNNY_EARS("ar_bunny", "🐰", "Bunny Ears", ArFaceAnchor.FOREHEAD, 0.5f, 0.20f, 1.15f),
    KITTY_WHISKERS("ar_kitty", "🐱", "Kitty Whiskers", ArFaceAnchor.NOSE_CHEEKS, 0.5f, 0.48f, 1.10f),
    GLOWING_BUTTERFLIES("ar_butterflies", "🦋", "Butterflies", ArFaceAnchor.AROUND_HEAD, 0.36f, 0.28f, 0.95f),
    ANGEL_HALO("ar_halo", "😇", "Angel Halo", ArFaceAnchor.FOREHEAD, 0.5f, 0.19f, 1.05f),
    FLOWER_CROWN("ar_flower_crown", "🌸", "Flower Crown", ArFaceAnchor.FOREHEAD, 0.5f, 0.23f, 1.05f),
    SPARKLE_CHEEKS("ar_sparkle_cheeks", "✨", "Sparkle Cheeks", ArFaceAnchor.CHEEKS_TOP, 0.5f, 0.47f, 1.0f)
}

data class TrackedFaceAnchors(
    val centerX: Float,
    val foreheadY: Float,
    val eyesX: Float,
    val eyesY: Float,
    val noseX: Float,
    val noseY: Float,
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
    val faceWidthNorm = (box.width().toFloat() / uprightW).coerceIn(0.18f, 0.80f)
    val foreheadY = mapY(box.top - box.height() * 0.10f)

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

    val tilt = if (isFrontCamera) -face.headEulerAngleZ else face.headEulerAngleZ
    return TrackedFaceAnchors(
        centerX = centerX,
        foreheadY = foreheadY,
        eyesX = eyesX,
        eyesY = eyesY,
        noseX = noseX,
        noseY = noseY,
        faceWidthNorm = faceWidthNorm,
        headTiltDeg = tilt.coerceIn(-35f, 35f)
    )
}

fun resolveStickerPositionWithFace(
    preset: ArStickerPreset,
    face: TrackedFaceAnchors?
): Triple<Float, Float, Float> {
    if (face == null) return Triple(preset.defaultX, preset.defaultY, preset.defaultScale)
    val scale = (face.faceWidthNorm / 0.42f).coerceIn(0.75f, 1.45f) * preset.defaultScale
    return when (preset.anchor) {
        ArFaceAnchor.FOREHEAD -> Triple(face.centerX, face.foreheadY, scale)
        ArFaceAnchor.EYES -> Triple(face.eyesX, face.eyesY, scale)
        ArFaceAnchor.NOSE_CHEEKS -> Triple(face.noseX, face.noseY, scale)
        ArFaceAnchor.CHEEKS_TOP -> Triple(face.noseX, (face.eyesY + face.noseY) / 2f + 0.03f, scale)
        ArFaceAnchor.AROUND_HEAD -> Triple((face.centerX - 0.14f).coerceIn(0.12f, 0.88f), (face.foreheadY - 0.02f).coerceIn(0.12f, 0.85f), scale)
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
    val rotationDeg: Float = 0f
)

fun currentFormattedClockSticker(): String {
    return SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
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
        // Beauty & True-Tone (8)
        CameraLensFilter.IPHONE_TRUE_TONE ->
            toneContrastMatrix(1.08f, 1.07f, rGain = 1.01f, bGain = 0.985f, rBias = 4f, gBias = 1.5f, bBias = -3f)
        CameraLensFilter.KOREAN_GLASS_SKIN ->
            toneContrastMatrix(1.04f, 0.99f, rGain = 1.02f, gGain = 1.01f, bGain = 1.03f, rBias = 12f, gBias = 11f, bBias = 14f)
        CameraLensFilter.ROSE_PINK_GLOW ->
            toneContrastMatrix(1.09f, 1.01f, rGain = 1.06f, gGain = 0.98f, bGain = 1.03f, rBias = 10f, gBias = 2f, bBias = 6f)
        CameraLensFilter.PEACH_CREAM ->
            toneContrastMatrix(1.10f, 1.00f, rGain = 1.07f, gGain = 1.02f, bGain = 0.93f, rBias = 12f, gBias = 6f, bBias = -2f)
        CameraLensFilter.WARM_SUNLIGHT ->
            toneContrastMatrix(1.15f, 1.06f, rGain = 1.08f, gGain = 1.04f, bGain = 0.90f, rBias = 10f, gBias = 6f, bBias = -6f)
        CameraLensFilter.DEWY_FRESH ->
            toneContrastMatrix(1.07f, 1.04f, rGain = 0.97f, gGain = 1.02f, bGain = 1.06f, rBias = 4f, gBias = 7f, bBias = 10f)
        CameraLensFilter.SOFT_PORCELAIN ->
            toneContrastMatrix(0.96f, 0.97f, rGain = 1.01f, gGain = 1.01f, bGain = 1.01f, rBias = 11f, gBias = 10f, bBias = 11f)
        CameraLensFilter.NATURAL_GLOW ->
            toneContrastMatrix(1.10f, 0.98f, rGain = 1.02f, gGain = 1.01f, bGain = 1.00f, rBias = 16f, gBias = 13f, bBias = 9f)

        // Mood & Cinematic (10)
        CameraLensFilter.BOLLYWOOD_CINEMA ->
            toneContrastMatrix(1.18f, 1.15f, rGain = 1.06f, gGain = 1.01f, bGain = 0.92f, rBias = 6f, gBias = 1f, bBias = -4f)
        CameraLensFilter.GOLDEN_HOUR ->
            toneContrastMatrix(1.16f, 1.05f, rGain = 1.12f, gGain = 1.02f, bGain = 0.84f, rBias = 12f, gBias = 4f, bBias = -6f)
        CameraLensFilter.MIDNIGHT_AESTHETIC ->
            toneContrastMatrix(0.92f, 1.14f, rGain = 0.88f, gGain = 0.94f, bGain = 1.12f, rBias = -8f, gBias = -4f, bBias = 12f)
        CameraLensFilter.FRESH_EMERALD ->
            toneContrastMatrix(1.12f, 1.06f, rGain = 0.90f, gGain = 1.08f, bGain = 1.00f, rBias = -4f, gBias = 8f, bBias = 3f)
        CameraLensFilter.RETRO_90S_VINTAGE ->
            toneContrastMatrix(0.76f, 0.92f, rGain = 1.02f, gGain = 0.99f, bGain = 0.88f, rBias = 14f, gBias = 11f, bBias = 14f)
        CameraLensFilter.CLASSIC_BW ->
            toneContrastMatrix(0f, 1.18f)
        CameraLensFilter.SEPIA_NOSTALGIA -> {
            val sat = ColorMatrix().apply { setSaturation(0f) }
            val sepia = ColorMatrix(
                floatArrayOf(
                    1.12f, 0f, 0f, 0f, 16f,
                    0f, 0.95f, 0f, 0f, 6f,
                    0f, 0f, 0.72f, 0f, -10f,
                    0f, 0f, 0f, 1f, 0f
                )
            )
            ColorMatrix().apply {
                postConcat(sat)
                postConcat(sepia)
            }
        }
        CameraLensFilter.NEON_CYBER ->
            toneContrastMatrix(1.26f, 1.14f, rGain = 1.10f, gGain = 0.90f, bGain = 1.14f, rBias = 6f, gBias = -6f, bBias = 12f)
        CameraLensFilter.OCEAN_TEAL ->
            toneContrastMatrix(1.10f, 1.07f, rGain = 0.88f, gGain = 1.04f, bGain = 1.10f, rBias = -6f, gBias = 5f, bBias = 10f)
        CameraLensFilter.SUNSET_CORAL ->
            toneContrastMatrix(1.20f, 1.08f, rGain = 1.14f, gGain = 0.96f, bGain = 0.88f, rBias = 14f, gBias = 2f, bBias = -5f)

        // Desi & Festive (4)
        CameraLensFilter.DIWALI_SPARKLE ->
            toneContrastMatrix(1.18f, 1.09f, rGain = 1.12f, gGain = 1.05f, bGain = 0.84f, rBias = 14f, gBias = 8f, bBias = -8f)
        CameraLensFilter.HOLI_COLORS ->
            toneContrastMatrix(1.36f, 1.08f, rGain = 1.04f, gGain = 1.02f, bGain = 1.04f, rBias = 4f, gBias = 2f, bBias = 4f)
        CameraLensFilter.DIL_SE_SUKOON ->
            toneContrastMatrix(1.14f, 1.04f, rGain = 1.08f, gGain = 0.98f, bGain = 1.00f, rBias = 10f, gBias = 2f, bBias = 4f)
        CameraLensFilter.MONSOON_RAIN ->
            toneContrastMatrix(0.88f, 1.10f, rGain = 0.90f, gGain = 1.02f, bGain = 1.09f, rBias = -4f, gBias = 4f, bBias = 12f)
    }
}

fun buildComposeColorMatrix(filter: CameraLensFilter): ComposeColorMatrix {
    return ComposeColorMatrix(buildAndroidColorMatrix(filter).array)
}

@Composable
fun DesiFilterFrameOverlay(
    filter: CameraLensFilter,
    modifier: Modifier = Modifier
) {
    if (filter.category != CameraFilterCategory.DESI) return

    Box(modifier = modifier.fillMaxSize()) {
        when (filter) {
            CameraLensFilter.DIWALI_SPARKLE -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .border(
                            width = 2.dp,
                            brush = Brush.linearGradient(
                                listOf(ComposeColor(0xFFFFD54F), ComposeColor(0xFFFF7043), ComposeColor(0xFFFFD54F))
                            ),
                            shape = RoundedCornerShape(22.dp)
                        )
                )
                Text("🪔", fontSize = 32.sp, modifier = Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 74.dp))
                Text("✨", fontSize = 28.sp, modifier = Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 74.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ComposeColor(0x993E2723),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 74.dp)
                ) {
                    Text(
                        text = "✨ Shubh Deepavali ✨",
                        color = ComposeColor(0xFFFFE082),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            CameraLensFilter.HOLI_COLORS -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .border(
                            width = 2.5.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    ComposeColor(0xFFFF4081),
                                    ComposeColor(0xFFFFD54F),
                                    ComposeColor(0xFF00E5FF),
                                    ComposeColor(0xFF69F0AE)
                                )
                            ),
                            shape = RoundedCornerShape(22.dp)
                        )
                )
                Text("🎨", fontSize = 30.sp, modifier = Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 74.dp))
                Text("🌈", fontSize = 30.sp, modifier = Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 74.dp))
            }

            CameraLensFilter.DIL_SE_SUKOON -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp)
                        .border(
                            width = 1.5.dp,
                            brush = Brush.linearGradient(
                                listOf(ComposeColor(0xFF26A69A), ComposeColor(0xFFFF4081))
                            ),
                            shape = RoundedCornerShape(22.dp)
                        )
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ComposeColor(0x88004D40),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 74.dp)
                ) {
                    Text(
                        text = "❤️ Dil Se Sukoon ✨",
                        color = ComposeColor.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            CameraLensFilter.MONSOON_RAIN -> {
                Text("🌧️", fontSize = 30.sp, modifier = Modifier.align(Alignment.TopStart).padding(start = 18.dp, top = 74.dp))
                Text("☔", fontSize = 28.sp, modifier = Modifier.align(Alignment.TopEnd).padding(end = 18.dp, top = 74.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ComposeColor(0x880D2B36),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 74.dp)
                ) {
                    Text(
                        text = "🌧️ Monsoon Chai & Sukoon",
                        color = ComposeColor(0xFFB2EBF2),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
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
    canvas.drawBitmap(source, 0f, 0f, paint)
    if (recycleSource && source != out) {
        runCatching { source.recycle() }
    }

    if (filter.category == CameraFilterCategory.DESI) {
        drawDesiFrameOverlayOnCanvas(canvas, out.width.toFloat(), out.height.toFloat(), filter)
    }
    if (stickers.isNotEmpty()) {
        drawStickersOnCanvas(canvas, out.width.toFloat(), out.height.toFloat(), stickers)
    }
    return out
}

private fun drawDesiFrameOverlayOnCanvas(
    canvas: Canvas,
    width: Float,
    height: Float,
    filter: CameraLensFilter
) {
    val shortSide = min(width, height).coerceAtLeast(320f)
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = shortSide * 0.008f
    }
    val emojiPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = shortSide * 0.09f
    }
    val margin = shortSide * 0.03f
    val rect = RectF(margin, margin, width - margin, height - margin)
    val radius = shortSide * 0.05f

    when (filter) {
        CameraLensFilter.DIWALI_SPARKLE -> {
            borderPaint.color = Color.argb(190, 255, 213, 79)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
            canvas.drawText("🪔", width * 0.14f, height * 0.12f, emojiPaint)
            canvas.drawText("✨", width * 0.86f, height * 0.12f, emojiPaint)
        }
        CameraLensFilter.HOLI_COLORS -> {
            borderPaint.color = Color.argb(190, 255, 64, 129)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
            canvas.drawText("🎨", width * 0.14f, height * 0.12f, emojiPaint)
            canvas.drawText("🌈", width * 0.86f, height * 0.12f, emojiPaint)
        }
        CameraLensFilter.DIL_SE_SUKOON -> {
            borderPaint.color = Color.argb(175, 38, 166, 154)
            canvas.drawRoundRect(rect, radius, radius, borderPaint)
            canvas.drawText("❤️", width * 0.14f, height * 0.12f, emojiPaint)
            canvas.drawText("✨", width * 0.86f, height * 0.12f, emojiPaint)
        }
        CameraLensFilter.MONSOON_RAIN -> {
            canvas.drawText("🌧️", width * 0.14f, height * 0.12f, emojiPaint)
            canvas.drawText("☔", width * 0.86f, height * 0.12f, emojiPaint)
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
        color = Color.argb(175, 16, 24, 32)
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
        if (sticker.isArFace || !sticker.isPill) {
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

suspend fun encodeBitmapForStoryBase64(bitmap: Bitmap): String? = withContext(Dispatchers.IO) {
    try {
        val baos = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        var quality = 88
        bitmap.compress(format, quality, baos)
        while (baos.size() > 390_000 && quality > 64) {
            baos.reset()
            quality -= 6
            bitmap.compress(format, quality, baos)
        }
        var working = bitmap
        if (baos.size() > 520_000) {
            val w = (working.width * 0.85f).roundToInt().coerceAtLeast(720)
            val h = (working.height * 0.85f).roundToInt().coerceAtLeast(720)
            working = Bitmap.createScaledBitmap(working, w, h, true)
            baos.reset()
            working.compress(Bitmap.CompressFormat.JPEG, 82, baos)
            if (working != bitmap) runCatching { working.recycle() }
        }
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
        b64.takeIf { it.length <= 740_000 }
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
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        val baos = ByteArrayOutputStream()
        var quality = 82
        working.compress(format, quality, baos)
        while (baos.size() > 105_000 && quality > 42) {
            baos.reset()
            quality -= 8
            working.compress(format, quality, baos)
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
                bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)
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
