package com.example.ui.confessions

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.stories.AlbumCoverArt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

val SUKOON_MOOD_TAGS = listOf(
    "✨ Sukoon",
    "❤️ Ishq",
    "💔 Dard",
    "🌙 Tanhaai",
    "🇮🇳 Deshbhakti"
)

fun moodTagToCategory(moodTag: String): String = when {
    moodTag.contains("Ishq", ignoreCase = true) -> "Ishq"
    moodTag.contains("Dard", ignoreCase = true) -> "Dard"
    moodTag.contains("Tanhaai", ignoreCase = true) -> "Tanhaai"
    moodTag.contains("Deshbhakti", ignoreCase = true) -> "Deshbhakti"
    else -> "Sukoon"
}

enum class SukoonBackgroundTheme(
    val id: String,
    val label: String,
    val emoji: String,
    val colors: List<Color>,
    val accentColor: Color
) {
    TIRANGA_WAVES(
        id = "TIRANGA_WAVES",
        label = "Tiranga Waves 🇮🇳",
        emoji = "🇮🇳",
        colors = listOf(Color(0xFFB84C0C), Color(0xFF1D3557), Color(0xFF0F5E2B)),
        accentColor = Color(0xFFFF9933)
    ),
    SHAAM_CHAI_MOON(
        id = "SHAAM_CHAI_MOON",
        label = "Shaam-e-Chai & Moon ☕🌙",
        emoji = "☕",
        colors = listOf(Color(0xFF2B193D), Color(0xFF5D2E46), Color(0xFF9E5A3E)),
        accentColor = Color(0xFFFFD580)
    ),
    BAARISH_NATURE(
        id = "BAARISH_NATURE",
        label = "Baarish & Nature 🌿",
        emoji = "🌿",
        colors = listOf(Color(0xFF0A2E2A), Color(0xFF134E4A), Color(0xFF1E6B5E)),
        accentColor = Color(0xFF80CBC4)
    ),
    ISHQ_SUNSET_VELVET(
        id = "ISHQ_SUNSET_VELVET",
        label = "Ishq Sunset Velvet ❤️",
        emoji = "❤️",
        colors = listOf(Color(0xFF3E081C), Color(0xFF7B1633), Color(0xFFB23A48)),
        accentColor = Color(0xFFFF8A9B)
    ),
    STARRY_MIDNIGHT(
        id = "STARRY_MIDNIGHT",
        label = "Starry Midnight ✨",
        emoji = "✨",
        colors = listOf(Color(0xFF090D1E), Color(0xFF161D42), Color(0xFF282B66)),
        accentColor = Color(0xFFC5CAE9)
    ),
    SUNEHRI_SUBAH(
        id = "SUNEHRI_SUBAH",
        label = "Sunehri Subah 🌅",
        emoji = "🌅",
        colors = listOf(Color(0xFF4B2118), Color(0xFF8E3B1F), Color(0xFFC66B27)),
        accentColor = Color(0xFFFFCC80)
    ),
    ROYAL_LAVENDER(
        id = "ROYAL_LAVENDER",
        label = "Royal Lavender 💜",
        emoji = "💜",
        colors = listOf(Color(0xFF251442), Color(0xFF4D297A), Color(0xFF784BA0)),
        accentColor = Color(0xFFE1BEE7)
    ),
    NEEL_SAGAR(
        id = "NEEL_SAGAR",
        label = "Neel Sagar 🌊",
        emoji = "🌊",
        colors = listOf(Color(0xFF081F33), Color(0xFF0F3D5E), Color(0xFF19647E)),
        accentColor = Color(0xFF81D4FA)
    ),
    CUSTOM_GALLERY(
        id = "CUSTOM_GALLERY",
        label = "Gallery Photo 🖼️",
        emoji = "🖼️",
        colors = listOf(Color(0xFF181C24), Color(0xFF232936), Color(0xFF12151C)),
        accentColor = Color(0xFF80CBC4)
    );

    companion object {
        val BUILTIN_THEMES = entries.filter { it != CUSTOM_GALLERY }
        fun fromId(id: String?): SukoonBackgroundTheme =
            entries.firstOrNull { it.id == id } ?: SHAAM_CHAI_MOON
    }
}

enum class SukoonParticleEffect(
    val id: String,
    val label: String
) {
    NONE("NONE", "None"),
    HEARTS("HEARTS", "Floating Hearts ❤️"),
    BUBBLES("BUBBLES", "Soap Bubbles 🫧"),
    FLOWERS("FLOWERS", "Falling Flowers 🌸"),
    FIREFLIES("FIREFLIES", "Glowing Fireflies ✨"),
    RAINDROPS("RAINDROPS", "Soothing Raindrops 🌧️");

    companion object {
        fun fromId(id: String?): SukoonParticleEffect =
            entries.firstOrNull { it.id == id } ?: NONE
    }
}

enum class SukoonFontStyle(
    val id: String,
    val label: String,
    val fontFamily: FontFamily,
    val fontStyle: FontStyle,
    val fontWeight: FontWeight
) {
    POETIC_ITALIC("POETIC_ITALIC", "Poetic Italic", FontFamily.Serif, FontStyle.Italic, FontWeight.Medium),
    MODERN_BOLD("MODERN_BOLD", "Modern Bold", FontFamily.SansSerif, FontStyle.Normal, FontWeight.Bold),
    CLASSIC_SERIF("CLASSIC_SERIF", "Classic Serif", FontFamily.Serif, FontStyle.Normal, FontWeight.Normal),
    CURSIVE("CURSIVE", "Cursive", FontFamily.Cursive, FontStyle.Normal, FontWeight.Medium);

    fun toTextStyle(baseSizeSp: Float = 16f): TextStyle = TextStyle(
        fontFamily = fontFamily,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontSize = baseSizeSp.sp,
        lineHeight = (baseSizeSp * 1.45f).sp
    )

    companion object {
        fun fromId(id: String?): SukoonFontStyle =
            entries.firstOrNull { it.id == id } ?: POETIC_ITALIC
    }
}

private data class ParticleSeed(
    val xFrac: Float,
    val yOffset: Float,
    val speedMul: Float,
    val sizeDp: Float,
    val swayAmp: Float,
    val swayFreq: Float,
    val phaseRad: Float,
    val tintVariant: Int
)

private val DETERMINISTIC_PARTICLES: List<ParticleSeed> = List(20) { i ->
    val f = (i + 1) / 20f
    ParticleSeed(
        xFrac = ((i * 37 + 13) % 94) / 100f + 0.03f,
        yOffset = ((i * 53 + 7) % 100) / 100f,
        speedMul = 0.65f + ((i * 19) % 7) * 0.12f,
        sizeDp = 6f + ((i * 11) % 9) * 1.6f,
        swayAmp = 10f + ((i * 23) % 16),
        swayFreq = 1.5f + ((i * 7) % 4) * 0.6f,
        phaseRad = f * 6.283f,
        tintVariant = i % 3
    )
}

@Composable
fun SukoonLiveParticleCanvas(
    effect: SukoonParticleEffect,
    modifier: Modifier = Modifier
) {
    if (effect == SukoonParticleEffect.NONE) return

    val infiniteTransition = rememberInfiniteTransition(label = "sukoon_particles")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particle_phase"
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        when (effect) {
            SukoonParticleEffect.NONE -> Unit
            SukoonParticleEffect.HEARTS -> {
                DETERMINISTIC_PARTICLES.forEach { p ->
                    val progress = (p.yOffset + phase * p.speedMul) % 1f
                    val y = h * (1.08f - progress * 1.18f)
                    val x = (p.xFrac * w) + sin((progress * p.swayFreq * 2f * PI + p.phaseRad).toDouble()).toFloat() * p.swayAmp
                    val alpha = fadeEdgeAlpha(progress, maxAlpha = 0.62f)
                    val color = when (p.tintVariant) {
                        0 -> Color(0xFFFF6B8B)
                        1 -> Color(0xFFFF9AA2)
                        else -> Color(0xFFFFB7C5)
                    }.copy(alpha = alpha)
                    drawMiniHeart(Offset(x, y), p.sizeDp.dp.toPx() * 0.9f, color)
                }
            }
            SukoonParticleEffect.BUBBLES -> {
                DETERMINISTIC_PARTICLES.forEach { p ->
                    val progress = (p.yOffset + phase * p.speedMul * 0.85f) % 1f
                    val y = h * (1.08f - progress * 1.18f)
                    val x = (p.xFrac * w) + sin((progress * p.swayFreq * 2f * PI + p.phaseRad).toDouble()).toFloat() * (p.swayAmp * 0.85f)
                    val radius = (p.sizeDp * 0.72f).dp.toPx()
                    val alpha = fadeEdgeAlpha(progress, maxAlpha = 0.45f)
                    val tint = when (p.tintVariant) {
                        0 -> Color(0xFFE0F7FA)
                        1 -> Color(0xFFF8BBD0)
                        else -> Color(0xFFD1C4E9)
                    }
                    drawCircle(
                        color = tint.copy(alpha = alpha * 0.25f),
                        radius = radius,
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = alpha * 0.85f),
                        radius = radius,
                        center = Offset(x, y),
                        style = Stroke(width = 1.2.dp.toPx())
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = alpha),
                        radius = radius * 0.22f,
                        center = Offset(x - radius * 0.34f, y - radius * 0.34f)
                    )
                }
            }
            SukoonParticleEffect.FLOWERS -> {
                DETERMINISTIC_PARTICLES.forEach { p ->
                    val progress = (p.yOffset + phase * p.speedMul * 0.8f) % 1f
                    val y = h * (-0.08f + progress * 1.16f)
                    val x = (p.xFrac * w) + sin((progress * p.swayFreq * 2f * PI + p.phaseRad).toDouble()).toFloat() * (p.swayAmp * 1.1f)
                    val alpha = fadeEdgeAlpha(progress, maxAlpha = 0.65f)
                    val petalColor = when (p.tintVariant) {
                        0 -> Color(0xFFFFB7C5)
                        1 -> Color(0xFFFFD1DC)
                        else -> Color(0xFFFFE0B2)
                    }.copy(alpha = alpha)
                    val rotDeg = (progress * 260f + p.phaseRad * 57f) % 360f
                    drawMiniBlossom(Offset(x, y), p.sizeDp.dp.toPx() * 0.75f, rotDeg, petalColor)
                }
            }
            SukoonParticleEffect.FIREFLIES -> {
                DETERMINISTIC_PARTICLES.forEach { p ->
                    val progress = (p.yOffset + phase * p.speedMul * 0.6f) % 1f
                    val x = (p.xFrac * w) + cos((progress * 2f * PI + p.phaseRad).toDouble()).toFloat() * (p.swayAmp * 1.4f)
                    val y = (p.yOffset * h * 0.82f + h * 0.08f) +
                        sin((progress * p.swayFreq * 2f * PI + p.phaseRad).toDouble()).toFloat() * 18.dp.toPx()
                    val pulse = 0.35f + 0.65f * ((sin((phase * 6f * PI + p.phaseRad).toDouble()).toFloat() + 1f) * 0.5f)
                    val coreR = (p.sizeDp * 0.22f).dp.toPx()
                    val glowColor = if (p.tintVariant == 0) Color(0xFFFFE082) else Color(0xFFA5F3FC)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(glowColor.copy(alpha = 0.7f * pulse), Color.Transparent),
                            center = Offset(x, y),
                            radius = coreR * 4.2f
                        ),
                        radius = coreR * 4.2f,
                        center = Offset(x, y)
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.9f * pulse),
                        radius = coreR,
                        center = Offset(x, y)
                    )
                }
            }
            SukoonParticleEffect.RAINDROPS -> {
                DETERMINISTIC_PARTICLES.forEachIndexed { idx, p ->
                    val progress = (p.yOffset + phase * (p.speedMul * 2.2f)) % 1f
                    val startY = h * (-0.12f + progress * 1.24f)
                    val startX = ((p.xFrac * w) + progress * 16.dp.toPx()) % w
                    val dropLen = (12f + (idx % 4) * 5f).dp.toPx()
                    val alpha = fadeEdgeAlpha(progress, maxAlpha = 0.50f)
                    drawLine(
                        color = Color(0xFFB2EBF2).copy(alpha = alpha),
                        start = Offset(startX, startY),
                        end = Offset(startX - 3.dp.toPx(), startY + dropLen),
                        strokeWidth = 1.4.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    if (progress > 0.88f) {
                        val rippleProgress = (progress - 0.88f) / 0.12f
                        drawCircle(
                            color = Color(0xFFE0F7FA).copy(alpha = (1f - rippleProgress) * 0.35f),
                            radius = (4f + rippleProgress * 9f).dp.toPx(),
                            center = Offset(startX, h * 0.94f),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                }
            }
        }
    }
}

private fun fadeEdgeAlpha(progress: Float, maxAlpha: Float): Float {
    val edge = when {
        progress < 0.12f -> progress / 0.12f
        progress > 0.86f -> (1f - progress) / 0.14f
        else -> 1f
    }.coerceIn(0f, 1f)
    return edge * maxAlpha
}

private fun DrawScope.drawMiniHeart(center: Offset, sizePx: Float, color: Color) {
    val path = Path().apply {
        val half = sizePx * 0.5f
        moveTo(center.x, center.y + half * 0.65f)
        cubicTo(
            center.x - sizePx * 0.85f, center.y + half * 0.05f,
            center.x - half * 0.9f, center.y - half * 0.85f,
            center.x, center.y - half * 0.25f
        )
        cubicTo(
            center.x + half * 0.9f, center.y - half * 0.85f,
            center.x + sizePx * 0.85f, center.y + half * 0.05f,
            center.x, center.y + half * 0.65f
        )
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawMiniBlossom(center: Offset, radius: Float, rotDeg: Float, color: Color) {
    rotate(degrees = rotDeg, pivot = center) {
        for (i in 0 until 5) {
            val angle = (i * 72.0) * PI / 180.0
            val px = center.x + cos(angle).toFloat() * radius * 0.52f
            val py = center.y + sin(angle).toFloat() * radius * 0.52f
            drawCircle(color = color, radius = radius * 0.42f, center = Offset(px, py))
        }
        drawCircle(color = Color(0xFFFFF59D).copy(alpha = color.alpha), radius = radius * 0.26f, center = center)
    }
}

@Composable
fun SukoonCardBackgroundLayer(
    theme: SukoonBackgroundTheme,
    customImageBase64: String?,
    modifier: Modifier = Modifier
) {
    val decodedBitmap = remember(customImageBase64) {
        decodeConfessionPhotoBitmap(customImageBase64)
    }

    Box(modifier = modifier) {
        if (theme == SukoonBackgroundTheme.CUSTOM_GALLERY && decodedBitmap != null) {
            Image(
                bitmap = decodedBitmap.asImageBitmap(),
                contentDescription = "Custom Card Background",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(6.dp) else Modifier)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.Black.copy(alpha = 0.48f),
                                Color.Black.copy(alpha = 0.64f)
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(theme.colors))
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                when (theme) {
                    SukoonBackgroundTheme.TIRANGA_WAVES -> {
                        val saffronWave = Path().apply {
                            moveTo(0f, 0f)
                            lineTo(w, 0f)
                            lineTo(w, h * 0.28f)
                            quadraticTo(w * 0.5f, h * 0.40f, 0f, h * 0.25f)
                            close()
                        }
                        drawPath(saffronWave, Color(0xFFFF9933).copy(alpha = 0.34f))
                        val greenWave = Path().apply {
                            moveTo(0f, h * 0.74f)
                            quadraticTo(w * 0.5f, h * 0.62f, w, h * 0.76f)
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                        drawPath(greenWave, Color(0xFF138808).copy(alpha = 0.38f))
                        // Subtle Ashoka Chakra watermark
                        val c = Offset(w * 0.84f, h * 0.50f)
                        val r = minOf(w, h) * 0.16f
                        drawCircle(Color.White.copy(alpha = 0.13f), radius = r, center = c, style = Stroke(width = 2.dp.toPx()))
                        for (s in 0 until 12) {
                            val a = (s * 30.0) * PI / 180.0
                            drawLine(
                                color = Color.White.copy(alpha = 0.11f),
                                start = c,
                                end = Offset(c.x + cos(a).toFloat() * r, c.y + sin(a).toFloat() * r),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                    }
                    SukoonBackgroundTheme.SHAAM_CHAI_MOON -> {
                        val moonC = Offset(w * 0.84f, h * 0.22f)
                        drawCircle(Color(0xFFFFE082).copy(alpha = 0.22f), radius = 26.dp.toPx(), center = moonC)
                        drawCircle(Color(0xFFFFF8E1).copy(alpha = 0.30f), radius = 15.dp.toPx(), center = moonC)
                        drawCircle(theme.colors[1], radius = 13.dp.toPx(), center = Offset(moonC.x + 5.dp.toPx(), moonC.y - 4.dp.toPx()))
                    }
                    SukoonBackgroundTheme.STARRY_MIDNIGHT -> {
                        for (i in 0 until 18) {
                            val sx = ((i * 47 + 19) % 94) / 100f * w
                            val sy = ((i * 29 + 11) % 88) / 100f * h
                            drawCircle(Color.White.copy(alpha = if (i % 3 == 0) 0.45f else 0.24f), radius = (1.1f + (i % 3) * 0.6f).dp.toPx(), center = Offset(sx, sy))
                        }
                    }
                    SukoonBackgroundTheme.SUNEHRI_SUBAH -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(Color(0xFFFFD54F).copy(alpha = 0.32f), Color.Transparent),
                                center = Offset(w * 0.82f, h * 0.25f),
                                radius = w * 0.48f
                            ),
                            radius = w * 0.48f,
                            center = Offset(w * 0.82f, h * 0.25f)
                        )
                    }
                    else -> {
                        drawCircle(
                            brush = Brush.radialGradient(
                                listOf(theme.accentColor.copy(alpha = 0.18f), Color.Transparent),
                                center = Offset(w * 0.85f, h * 0.2f),
                                radius = w * 0.55f
                            ),
                            radius = w * 0.55f,
                            center = Offset(w * 0.85f, h * 0.2f)
                        )
                    }
                }
            }
            // Soft readability scrim
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.22f))
            )
        }
    }
}

@Composable
fun ConfessionMiniMusicPlayerBar(
    title: String,
    artist: String?,
    coverUrl: String?,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color.Black.copy(alpha = 0.36f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AlbumCoverArt(coverUrl = coverUrl, size = 36.dp)
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        imageVector = Icons.Default.GraphicEq,
                        contentDescription = null,
                        tint = if (isPlaying) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.75f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = title,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!artist.isNullOrBlank()) {
                    Text(
                        text = artist,
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.testTag("confession_music_toggle_button")
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(if (isPlaying) Color(0xFF26A69A) else Color.White.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isPlaying) "Pause Music" else "Play Music",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

fun decodeConfessionPhotoBitmap(base64: String?): Bitmap? {
    if (base64.isNullOrBlank()) return null
    return runCatching {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }.getOrNull()
}

suspend fun compressConfessionGalleryPhotoToBase64(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        var working: Bitmap? = null
        try {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxDim = max(info.size.width, info.size.height)
                    if (maxDim > 720) {
                        val scale = 720f / maxDim.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * scale).roundToInt().coerceAtLeast(1),
                            (info.size.height * scale).roundToInt().coerceAtLeast(1)
                        )
                    }
                }
            } else {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } ?: return@withContext null

            val maxSide = max(raw.width, raw.height)
            working = if (maxSide > 720) {
                val scale = 720f / maxSide.toFloat()
                Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).roundToInt().coerceAtLeast(1),
                    (raw.height * scale).roundToInt().coerceAtLeast(1),
                    true
                ).also { if (it != raw) raw.recycle() }
            } else {
                raw
            }

            val baos = ByteArrayOutputStream()
            var quality = 76
            working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            while (baos.size() > 205_000 && quality > 42) {
                baos.reset()
                quality -= 8
                working.compress(Bitmap.CompressFormat.JPEG, quality, baos)
            }
            val encoded = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
            if (encoded.length <= 315_000) encoded else null
        } catch (_: Exception) {
            null
        } finally {
            runCatching { working?.recycle() }
        }
    }
