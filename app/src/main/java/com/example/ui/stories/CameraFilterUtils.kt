package com.example.ui.stories

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.compose.ui.graphics.ColorMatrix as ComposeColorMatrix
import androidx.compose.ui.graphics.Path as ComposePath
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    FOR_YOU("for_you", "For You"),
    BEAUTY("beauty", "Beauty"),
    AESTHETIC("aesthetic", "Aesthetic"),
    FRAMES("frames", "Frames")
}

enum class CameraLensFilter(
    val id: String,
    val category: CameraFilterCategory,
    val shortBadge: String,
    val label: String,
    val fullTitle: String,
    val swatchStartColor: Long,
    val swatchEndColor: Long,
    val previewOverlayColor: Long,
    val previewOverlayAlpha: Float
) {
    ORIGINAL(
        id = "original",
        category = CameraFilterCategory.FOR_YOU,
        shortBadge = "RAW",
        label = "Original",
        fullTitle = "Original",
        swatchStartColor = 0xFF334155L,
        swatchEndColor = 0xFF0F172AL,
        previewOverlayColor = 0x00000000L,
        previewOverlayAlpha = 0f
    ),
    SUNDAY_LIVE_TIME(
        id = "sunday_live_time",
        category = CameraFilterCategory.FRAMES,
        shortBadge = "TIME",
        label = "Sunday Time",
        fullTitle = "Sunday Live Time",
        swatchStartColor = 0xFF0EA5E9L,
        swatchEndColor = 0xFF0369A1L,
        previewOverlayColor = 0xFFFFF8EEL,
        previewOverlayAlpha = 0.04f
    ),
    FOUR_GRID_COLLAGE(
        id = "four_grid_collage",
        category = CameraFilterCategory.FRAMES,
        shortBadge = "2x2",
        label = "4-Grid Collage",
        fullTitle = "4-Grid Collage",
        swatchStartColor = 0xFF475569L,
        swatchEndColor = 0xFF1E293BL,
        previewOverlayColor = 0xFF0F172AL,
        previewOverlayAlpha = 0.06f
    ),
    IPHONE_15_PRO_HDR(
        id = "iphone_15_pro_hdr",
        category = CameraFilterCategory.BEAUTY,
        shortBadge = "HDR",
        label = "15 Pro HDR",
        fullTitle = "iPhone 15 Pro HDR",
        swatchStartColor = 0xFFFDE68AL,
        swatchEndColor = 0xFFD97706L,
        previewOverlayColor = 0xFFFFF3E0L,
        previewOverlayAlpha = 0.05f
    ),
    DAZZLING(
        id = "dazzling",
        category = CameraFilterCategory.BEAUTY,
        shortBadge = "SUN",
        label = "Dazzling",
        fullTitle = "Dazzling",
        swatchStartColor = 0xFFFEF08AL,
        swatchEndColor = 0xFFF59E0BL,
        previewOverlayColor = 0xFFFFFFFFL,
        previewOverlayAlpha = 0.09f
    ),
    ULTRA_CLARITY_4K(
        id = "ultra_clarity_4k",
        category = CameraFilterCategory.BEAUTY,
        shortBadge = "4K",
        label = "4K Clarity",
        fullTitle = "4K Ultra Clarity",
        swatchStartColor = 0xFF2DD4BFL,
        swatchEndColor = 0xFF0F766EL,
        previewOverlayColor = 0x00000000L,
        previewOverlayAlpha = 0f
    ),
    KOREAN_GLASS_SKIN(
        id = "korean_glass_skin",
        category = CameraFilterCategory.BEAUTY,
        shortBadge = "GLOW",
        label = "Glass Skin",
        fullTitle = "Korean Glass Skin",
        swatchStartColor = 0xFFFCE7F3L,
        swatchEndColor = 0xFFF472B6L,
        previewOverlayColor = 0xFFFFF5FAL,
        previewOverlayAlpha = 0.13f
    ),
    NATURAL_GLOW(
        id = "natural_glow",
        category = CameraFilterCategory.BEAUTY,
        shortBadge = "RAD",
        label = "Natural Glow",
        fullTitle = "Natural Glow",
        swatchStartColor = 0xFFFED7AAL,
        swatchEndColor = 0xFFFB923CL,
        previewOverlayColor = 0xFFFFE0B2L,
        previewOverlayAlpha = 0.11f
    ),
    SOFT_BLUSH(
        id = "soft_blush",
        category = CameraFilterCategory.BEAUTY,
        shortBadge = "ROSE",
        label = "Soft Blush",
        fullTitle = "Soft Blush",
        swatchStartColor = 0xFFFBCFE8L,
        swatchEndColor = 0xFFEC4899L,
        previewOverlayColor = 0xFFFF80ABL,
        previewOverlayAlpha = 0.14f
    ),
    PEACH_CREAM(
        id = "peach_cream",
        category = CameraFilterCategory.BEAUTY,
        shortBadge = "PCH",
        label = "Peach Cream",
        fullTitle = "Peach Cream",
        swatchStartColor = 0xFFFFEDD5L,
        swatchEndColor = 0xFFF97316L,
        previewOverlayColor = 0xFFFFAB91L,
        previewOverlayAlpha = 0.14f
    ),
    GLOSSIER(
        id = "glossier",
        category = CameraFilterCategory.BEAUTY,
        shortBadge = "DEW",
        label = "Glossier",
        fullTitle = "Glossier",
        swatchStartColor = 0xFFE0F2FEL,
        swatchEndColor = 0xFF38BDF8L,
        previewOverlayColor = 0xFFE0F7FAL,
        previewOverlayAlpha = 0.11f
    ),
    SPARKLE_BOKEH(
        id = "sparkle_bokeh",
        category = CameraFilterCategory.AESTHETIC,
        shortBadge = "BKH",
        label = "Sparkle & Bokeh",
        fullTitle = "Sparkle & Bokeh",
        swatchStartColor = 0xFFFEF3C7L,
        swatchEndColor = 0xFFF59E0BL,
        previewOverlayColor = 0xFFFFF8E1L,
        previewOverlayAlpha = 0.08f
    ),
    GOLDEN_SUNSET(
        id = "golden_sunset",
        category = CameraFilterCategory.AESTHETIC,
        shortBadge = "GOLD",
        label = "Golden Sunset",
        fullTitle = "Golden Sunset",
        swatchStartColor = 0xFFFDBA74L,
        swatchEndColor = 0xFFEA580CL,
        previewOverlayColor = 0xFFFF9800L,
        previewOverlayAlpha = 0.16f
    ),
    VINTAGE_WARM(
        id = "vintage_warm",
        category = CameraFilterCategory.AESTHETIC,
        shortBadge = "FILM",
        label = "Vintage Warm",
        fullTitle = "Vintage Warm",
        swatchStartColor = 0xFFE7E5E4L,
        swatchEndColor = 0xFFA16207L,
        previewOverlayColor = 0xFFD97706L,
        previewOverlayAlpha = 0.13f
    ),
    NOSTALGIC_90S(
        id = "90sthetic",
        category = CameraFilterCategory.AESTHETIC,
        shortBadge = "90s",
        label = "90sthetic",
        fullTitle = "90sthetic",
        swatchStartColor = 0xFFD6D3D1L,
        swatchEndColor = 0xFF78716CL,
        previewOverlayColor = 0xFFD7CCC8L,
        previewOverlayAlpha = 0.17f
    ),
    LIGHT_LEAK(
        id = "light_leak",
        category = CameraFilterCategory.AESTHETIC,
        shortBadge = "LEAK",
        label = "Light Leak",
        fullTitle = "Light Leak",
        swatchStartColor = 0xFFFB7185L,
        swatchEndColor = 0xFFF97316L,
        previewOverlayColor = 0xFFFF7043L,
        previewOverlayAlpha = 0.08f
    ),
    VIGNETTE(
        id = "vignette",
        category = CameraFilterCategory.AESTHETIC,
        shortBadge = "VIGN",
        label = "Vignette",
        fullTitle = "Vignette",
        swatchStartColor = 0xFF475569L,
        swatchEndColor = 0xFF020617L,
        previewOverlayColor = 0xFF000000L,
        previewOverlayAlpha = 0.06f
    ),
    MIDNIGHT_BLUE(
        id = "midnight_blue",
        category = CameraFilterCategory.AESTHETIC,
        shortBadge = "NGHT",
        label = "Midnight Blue",
        fullTitle = "Midnight Blue",
        swatchStartColor = 0xFF6366F1L,
        swatchEndColor = 0xFF1E1B4BL,
        previewOverlayColor = 0xFF1A237EL,
        previewOverlayAlpha = 0.20f
    ),
    SHOWY_TEAL(
        id = "showy_teal",
        category = CameraFilterCategory.AESTHETIC,
        shortBadge = "TEAL",
        label = "Showy Teal",
        fullTitle = "Showy Teal",
        swatchStartColor = 0xFF14B8A6L,
        swatchEndColor = 0xFF0E7490L,
        previewOverlayColor = 0xFF00897BL,
        previewOverlayAlpha = 0.14f
    ),
    CLASSIC_NOIR_BW(
        id = "classic_noir_bw",
        category = CameraFilterCategory.AESTHETIC,
        shortBadge = "B&W",
        label = "Noir B&W",
        fullTitle = "Classic Noir B&W",
        swatchStartColor = 0xFF94A3B8L,
        swatchEndColor = 0xFF09090BL,
        previewOverlayColor = 0xFF000000L,
        previewOverlayAlpha = 0.12f
    );

    companion object {
        fun forCategory(category: CameraFilterCategory): List<CameraLensFilter> {
            return when (category) {
                CameraFilterCategory.FOR_YOU -> entries.toList()
                CameraFilterCategory.BEAUTY -> entries.filter { it.category == CameraFilterCategory.BEAUTY }
                CameraFilterCategory.AESTHETIC -> entries.filter { it.category == CameraFilterCategory.AESTHETIC }
                CameraFilterCategory.FRAMES -> listOf(
                    SUNDAY_LIVE_TIME,
                    FOUR_GRID_COLLAGE,
                    LIGHT_LEAK,
                    VIGNETTE
                )
            }
        }
    }
}

val SUKOON_MOOD_STICKERS = listOf(
    "Sukoon Mood",
    "Peaceful Night",
    "Chai & Sukoon",
    "Dil Khush",
    "Music Mode"
)

data class CameraStickerOverlay(
    val id: String,
    val text: String,
    val xNorm: Float,
    val yNorm: Float,
    val scale: Float = 1f,
    val rotationDeg: Float = 0f
)

fun currentFormattedClockSticker(): String {
    return SimpleDateFormat("h:mm a", Locale.ENGLISH)
        .format(Date())
        .replace("AM", "am")
        .replace("PM", "pm")
}

fun currentFormattedSundayLiveTime(): String {
    val raw = SimpleDateFormat("EEEE h:mm a", Locale.ENGLISH).format(Date())
    return raw.replace("AM", "am").replace("PM", "pm")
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
        CameraLensFilter.ORIGINAL -> ColorMatrix()
        CameraLensFilter.SUNDAY_LIVE_TIME ->
            toneContrastMatrix(1.06f, 1.05f, 1.02f, 1.01f, 0.98f, 4f, 2f, 0f)
        CameraLensFilter.FOUR_GRID_COLLAGE ->
            toneContrastMatrix(1.06f, 1.10f, 1.02f, 1.02f, 1.02f, 2f, 2f, 2f)
        CameraLensFilter.IPHONE_15_PRO_HDR ->
            toneContrastMatrix(1.14f, 1.12f, 1.03f, 1.01f, 0.97f, 5f, 2f, -3f)
        CameraLensFilter.DAZZLING ->
            toneContrastMatrix(1.16f, 1.06f, 1.06f, 1.05f, 1.04f, 22f, 22f, 20f)
        CameraLensFilter.ULTRA_CLARITY_4K ->
            toneContrastMatrix(1.22f, 1.24f, 1.01f, 1.01f, 1.01f, -4f, -4f, -4f)
        CameraLensFilter.KOREAN_GLASS_SKIN ->
            toneContrastMatrix(1.04f, 0.93f, 1.05f, 1.04f, 1.07f, 26f, 24f, 28f)
        CameraLensFilter.NATURAL_GLOW ->
            toneContrastMatrix(1.14f, 0.98f, 1.07f, 1.03f, 0.97f, 20f, 15f, 8f)
        CameraLensFilter.SOFT_BLUSH ->
            toneContrastMatrix(1.10f, 1.00f, 1.14f, 0.95f, 1.05f, 18f, 4f, 12f)
        CameraLensFilter.PEACH_CREAM ->
            toneContrastMatrix(1.12f, 0.97f, 1.13f, 1.04f, 0.89f, 22f, 14f, 2f)
        CameraLensFilter.GLOSSIER ->
            toneContrastMatrix(1.12f, 1.04f, 1.02f, 1.04f, 1.08f, 16f, 18f, 22f)
        CameraLensFilter.SPARKLE_BOKEH ->
            toneContrastMatrix(1.12f, 1.03f, 1.05f, 1.03f, 1.02f, 10f, 8f, 12f)
        CameraLensFilter.GOLDEN_SUNSET ->
            toneContrastMatrix(1.26f, 1.09f, 1.18f, 1.02f, 0.74f, 20f, 6f, -14f)
        CameraLensFilter.VINTAGE_WARM ->
            toneContrastMatrix(0.86f, 0.95f, 1.12f, 1.03f, 0.82f, 18f, 12f, 0f)
        CameraLensFilter.NOSTALGIC_90S ->
            toneContrastMatrix(0.74f, 0.88f, 1.06f, 1.01f, 0.92f, 24f, 20f, 18f)
        CameraLensFilter.LIGHT_LEAK ->
            toneContrastMatrix(1.14f, 1.08f, 1.08f, 1.00f, 0.92f, 8f, 2f, -4f)
        CameraLensFilter.VIGNETTE ->
            toneContrastMatrix(1.04f, 1.12f, 1.01f, 1.00f, 0.99f, -2f, -2f, -2f)
        CameraLensFilter.MIDNIGHT_BLUE ->
            toneContrastMatrix(0.88f, 1.18f, 0.80f, 0.92f, 1.22f, -14f, -6f, 22f)
        CameraLensFilter.SHOWY_TEAL ->
            toneContrastMatrix(1.24f, 1.15f, 0.90f, 1.10f, 1.14f, -8f, 8f, 14f)
        CameraLensFilter.CLASSIC_NOIR_BW ->
            toneContrastMatrix(0f, 1.34f, 1f, 1f, 1f, -6f, -6f, -6f)
    }
}

fun buildComposeColorMatrix(filter: CameraLensFilter): ComposeColorMatrix {
    return ComposeColorMatrix(buildAndroidColorMatrix(filter).array)
}

val PRO_CAMERA_CORE_FILTERS: List<CameraLensFilter> = listOf(
    CameraLensFilter.ORIGINAL,
    CameraLensFilter.NATURAL_GLOW,
    CameraLensFilter.GOLDEN_SUNSET,
    CameraLensFilter.ULTRA_CLARITY_4K,
    CameraLensFilter.VINTAGE_WARM,
    CameraLensFilter.CLASSIC_NOIR_BW
)

fun proFilterDisplayName(filter: CameraLensFilter): String = when (filter) {
    CameraLensFilter.ORIGINAL -> "Normal"
    CameraLensFilter.NATURAL_GLOW -> "Soft Glow"
    CameraLensFilter.GOLDEN_SUNSET -> "Golden"
    CameraLensFilter.ULTRA_CLARITY_4K -> "Crisp"
    CameraLensFilter.VINTAGE_WARM -> "Film"
    CameraLensFilter.CLASSIC_NOIR_BW -> "B&W"
    else -> filter.label
}

@Composable
fun LiveEffectOverlay(
    filter: CameraLensFilter,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxSize()) {
        when (filter) {
            CameraLensFilter.SUNDAY_LIVE_TIME -> {
                Text(
                    text = currentFormattedSundayLiveTime(),
                    style = TextStyle(
                        color = ComposeColor.White,
                        fontSize = 30.sp,
                        fontFamily = FontFamily.Serif,
                        fontStyle = FontStyle.Italic,
                        fontWeight = FontWeight.Medium,
                        shadow = Shadow(
                            color = ComposeColor.Black.copy(alpha = 0.65f),
                            offset = Offset(0f, 4f),
                            blurRadius = 12f
                        )
                    ),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 74.dp)
                )
            }

            CameraLensFilter.FOUR_GRID_COLLAGE -> {
                Box(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .border(2.dp, ComposeColor.White.copy(alpha = 0.82f))
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .background(ComposeColor.White.copy(alpha = 0.82f))
                            .align(Alignment.Center)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .width(2.dp)
                            .background(ComposeColor.White.copy(alpha = 0.82f))
                            .align(Alignment.Center)
                    )
                }
            }

            CameraLensFilter.KOREAN_GLASS_SKIN,
            CameraLensFilter.NATURAL_GLOW,
            CameraLensFilter.GLOSSIER -> {
                ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                    val center = if (filter == CameraLensFilter.GLOSSIER) {
                        Offset(size.width * 0.82f, size.height * 0.16f)
                    } else {
                        Offset(size.width * 0.50f, size.height * 0.25f)
                    }
                    val glowColor = when (filter) {
                        CameraLensFilter.KOREAN_GLASS_SKIN -> ComposeColor(0x66FFF0F6)
                        CameraLensFilter.GLOSSIER -> ComposeColor(0x55E0F7FA)
                        else -> ComposeColor(0x55FFE0B2)
                    }
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor, ComposeColor.Transparent),
                            center = center,
                            radius = size.maxDimension * 0.65f
                        ),
                        center = center,
                        radius = size.maxDimension * 0.65f
                    )
                }
            }

            CameraLensFilter.SPARKLE_BOKEH -> {
                ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                    val orbs = listOf(
                        Triple(0.14f, 0.18f, 0.055f),
                        Triple(0.86f, 0.22f, 0.07f),
                        Triple(0.18f, 0.72f, 0.06f),
                        Triple(0.84f, 0.66f, 0.05f),
                        Triple(0.72f, 0.14f, 0.035f),
                        Triple(0.24f, 0.34f, 0.032f)
                    )
                    orbs.forEach { (nx, ny, nr) ->
                        val c = Offset(size.width * nx, size.height * ny)
                        val r = size.minDimension * nr
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    ComposeColor(0x70FFF8E1),
                                    ComposeColor(0x28FFD54F),
                                    ComposeColor.Transparent
                                ),
                                center = c,
                                radius = r
                            ),
                            center = c,
                            radius = r
                        )
                    }
                    val stars = listOf(
                        Triple(0.16f, 0.24f, 16f),
                        Triple(0.82f, 0.19f, 20f),
                        Triple(0.20f, 0.64f, 14f),
                        Triple(0.86f, 0.56f, 18f),
                        Triple(0.76f, 0.34f, 12f)
                    )
                    stars.forEach { (nx, ny, r) ->
                        val cx = size.width * nx
                        val cy = size.height * ny
                        val inner = r * 0.24f
                        val starPath = ComposePath().apply {
                            moveTo(cx, cy - r)
                            lineTo(cx + inner, cy - inner)
                            lineTo(cx + r, cy)
                            lineTo(cx + inner, cy + inner)
                            lineTo(cx, cy + r)
                            lineTo(cx - inner, cy + inner)
                            lineTo(cx - r, cy)
                            lineTo(cx - inner, cy - inner)
                            close()
                        }
                        drawPath(starPath, ComposeColor.White.copy(alpha = 0.82f))
                    }
                }
            }

            CameraLensFilter.LIGHT_LEAK -> {
                ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ComposeColor(0x99FF6D00),
                                ComposeColor(0x4DFF4081),
                                ComposeColor.Transparent
                            ),
                            center = Offset(0f, size.height * 0.12f),
                            radius = size.maxDimension * 0.58f
                        )
                    )
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ComposeColor(0x70FFAB40),
                                ComposeColor(0x28FF5252),
                                ComposeColor.Transparent
                            ),
                            center = Offset(size.width, size.height * 0.84f),
                            radius = size.maxDimension * 0.48f
                        )
                    )
                }
            }

            CameraLensFilter.VIGNETTE,
            CameraLensFilter.NOSTALGIC_90S,
            CameraLensFilter.CLASSIC_NOIR_BW -> {
                val edgeAlpha = when (filter) {
                    CameraLensFilter.VIGNETTE -> 0.72f
                    CameraLensFilter.CLASSIC_NOIR_BW -> 0.42f
                    else -> 0.34f
                }
                ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            0.42f to ComposeColor.Transparent,
                            0.78f to ComposeColor.Black.copy(alpha = edgeAlpha * 0.45f),
                            1.0f to ComposeColor.Black.copy(alpha = edgeAlpha),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = size.maxDimension * 0.62f
                        )
                    )
                }
            }

            CameraLensFilter.GOLDEN_SUNSET -> {
                ComposeCanvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ComposeColor(0x55FFB300),
                                ComposeColor.Transparent
                            ),
                            center = Offset(size.width * 0.85f, size.height * 0.15f),
                            radius = size.maxDimension * 0.60f
                        )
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

    if (filter == CameraLensFilter.FOUR_GRID_COLLAGE) {
        val halfW = source.width / 2f
        val halfH = source.height / 2f
        canvas.drawBitmap(source, null, RectF(0f, 0f, halfW, halfH), paint)
        canvas.drawBitmap(source, null, RectF(halfW, 0f, source.width.toFloat(), halfH), paint)
        canvas.drawBitmap(source, null, RectF(0f, halfH, halfW, source.height.toFloat()), paint)
        canvas.drawBitmap(source, null, RectF(halfW, halfH, source.width.toFloat(), source.height.toFloat()), paint)
    } else {
        canvas.drawBitmap(source, 0f, 0f, paint)
    }

    if (recycleSource && source != out) {
        runCatching { source.recycle() }
    }

    drawEffectOverlayOnCanvas(canvas, out.width.toFloat(), out.height.toFloat(), filter)
    if (stickers.isNotEmpty()) {
        drawStickersOnCanvas(canvas, out.width.toFloat(), out.height.toFloat(), stickers)
    }
    return out
}

private fun drawEffectOverlayOnCanvas(
    canvas: Canvas,
    width: Float,
    height: Float,
    filter: CameraLensFilter
) {
    val shortSide = min(width, height).coerceAtLeast(320f)
    val maxSide = max(width, height).coerceAtLeast(320f)

    when (filter) {
        CameraLensFilter.SUNDAY_LIVE_TIME -> {
            val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textAlign = Paint.Align.CENTER
                textSize = shortSide * 0.082f
                typeface = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
                setShadowLayer(12f, 0f, 4f, Color.argb(175, 0, 0, 0))
            }
            canvas.drawText(
                currentFormattedSundayLiveTime(),
                width / 2f,
                height * 0.16f,
                timePaint
            )
        }

        CameraLensFilter.FOUR_GRID_COLLAGE -> {
            val stroke = (shortSide * 0.008f).coerceAtLeast(3f)
            val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 255, 255, 255)
                strokeWidth = stroke
            }
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 255, 255, 255)
                style = Paint.Style.STROKE
                strokeWidth = stroke
            }
            canvas.drawLine(0f, height / 2f, width, height / 2f, linePaint)
            canvas.drawLine(width / 2f, 0f, width / 2f, height, linePaint)
            canvas.drawRect(0f, 0f, width, height, borderPaint)
        }

        CameraLensFilter.KOREAN_GLASS_SKIN,
        CameraLensFilter.NATURAL_GLOW,
        CameraLensFilter.GLOSSIER -> {
            val cx = if (filter == CameraLensFilter.GLOSSIER) width * 0.82f else width * 0.50f
            val cy = if (filter == CameraLensFilter.GLOSSIER) height * 0.16f else height * 0.25f
            val radius = maxSide * 0.65f
            val centerColor = when (filter) {
                CameraLensFilter.KOREAN_GLASS_SKIN -> Color.argb(95, 255, 240, 246)
                CameraLensFilter.GLOSSIER -> Color.argb(80, 224, 247, 250)
                else -> Color.argb(85, 255, 224, 178)
            }
            val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, radius,
                    intArrayOf(centerColor, Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, radius, glowPaint)
        }

        CameraLensFilter.SPARKLE_BOKEH -> {
            val orbs = listOf(
                Triple(0.14f, 0.18f, 0.055f),
                Triple(0.86f, 0.22f, 0.07f),
                Triple(0.18f, 0.72f, 0.06f),
                Triple(0.84f, 0.66f, 0.05f),
                Triple(0.72f, 0.14f, 0.035f),
                Triple(0.24f, 0.34f, 0.032f)
            )
            orbs.forEach { (nx, ny, nr) ->
                val cx = width * nx
                val cy = height * ny
                val r = shortSide * nr
                val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = RadialGradient(
                        cx, cy, r,
                        intArrayOf(
                            Color.argb(115, 255, 248, 225),
                            Color.argb(45, 255, 213, 79),
                            Color.TRANSPARENT
                        ),
                        floatArrayOf(0f, 0.6f, 1f),
                        Shader.TileMode.CLAMP
                    )
                }
                canvas.drawCircle(cx, cy, r, orbPaint)
            }
            val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(215, 255, 255, 255)
                style = Paint.Style.FILL
            }
            val stars = listOf(
                Triple(0.16f, 0.24f, 0.022f),
                Triple(0.82f, 0.19f, 0.028f),
                Triple(0.20f, 0.64f, 0.019f),
                Triple(0.86f, 0.56f, 0.024f),
                Triple(0.76f, 0.34f, 0.017f)
            )
            stars.forEach { (nx, ny, nr) ->
                val cx = width * nx
                val cy = height * ny
                val r = shortSide * nr
                val inner = r * 0.24f
                val path = Path().apply {
                    moveTo(cx, cy - r)
                    lineTo(cx + inner, cy - inner)
                    lineTo(cx + r, cy)
                    lineTo(cx + inner, cy + inner)
                    lineTo(cx, cy + r)
                    lineTo(cx - inner, cy + inner)
                    lineTo(cx - r, cy)
                    lineTo(cx - inner, cy - inner)
                    close()
                }
                canvas.drawPath(path, starPaint)
            }
        }

        CameraLensFilter.LIGHT_LEAK -> {
            val leak1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    0f, height * 0.12f, maxSide * 0.58f,
                    intArrayOf(
                        Color.argb(150, 255, 109, 0),
                        Color.argb(75, 255, 64, 129),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.45f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            val leak2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width, height * 0.84f, maxSide * 0.48f,
                    intArrayOf(
                        Color.argb(115, 255, 171, 64),
                        Color.argb(40, 255, 82, 82),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width, height, leak1)
            canvas.drawRect(0f, 0f, width, height, leak2)
        }

        CameraLensFilter.VIGNETTE,
        CameraLensFilter.NOSTALGIC_90S,
        CameraLensFilter.CLASSIC_NOIR_BW -> {
            val edgeAlpha = when (filter) {
                CameraLensFilter.VIGNETTE -> 185
                CameraLensFilter.CLASSIC_NOIR_BW -> 110
                else -> 88
            }
            val vigPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width / 2f, height / 2f, maxSide * 0.62f,
                    intArrayOf(
                        Color.TRANSPARENT,
                        Color.argb((edgeAlpha * 0.45f).roundToInt(), 0, 0, 0),
                        Color.argb(edgeAlpha, 0, 0, 0)
                    ),
                    floatArrayOf(0.42f, 0.78f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width, height, vigPaint)
        }

        CameraLensFilter.GOLDEN_SUNSET -> {
            val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    width * 0.85f, height * 0.15f, maxSide * 0.60f,
                    intArrayOf(Color.argb(85, 255, 179, 0), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, width, height, sunPaint)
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
        val label = sticker.text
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
            Result.success("Photo Gallery mein save ho gayi!")
        } else {
            @Suppress("DEPRECATION")
            val savedUrl = MediaStore.Images.Media.insertImage(
                resolver,
                bitmap,
                fileName,
                "Mera Sukoon Snap"
            )
            if (savedUrl != null) {
                Result.success("Photo Gallery mein save ho gayi!")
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
            Result.success("Video Gallery mein save ho gayi!")
        } else {
            Result.failure(IllegalStateException("Android 10+ par direct gallery save supported hai."))
        }
    } catch (e: Exception) {
        Result.failure(e)
    }
}
