package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OnlineGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class BuiltInAvatar(
    val index: Long,
    val emoji: String,
    val label: String,
    val startColor: Color,
    val endColor: Color
)

val BUILT_IN_AVATARS = listOf(
    BuiltInAvatar(1L, "☕", "Chai", Color(0xFF008069), Color(0xFF26A69A)),
    BuiltInAvatar(2L, "🪷", "Sukoon", Color(0xFFFF6B6B), Color(0xFFFF9E80)),
    BuiltInAvatar(3L, "🎬", "Filmy", Color(0xFF5C6BC0), Color(0xFF8E99F3)),
    BuiltInAvatar(4L, "🏏", "Cricket", Color(0xFF2E7D32), Color(0xFF66BB6A)),
    BuiltInAvatar(5L, "🎧", "Music", Color(0xFF8E24AA), Color(0xFFBA68C8)),
    BuiltInAvatar(6L, "✨", "Shayar", Color(0xFFEF6C00), Color(0xFFFFB74D))
)

object Base64BitmapCache {
    private val maxCacheKb: Int = (Runtime.getRuntime().maxMemory() / 1024L / 8L)
        .toInt()
        .coerceIn(4 * 1024, 24 * 1024)

    private val cache = object : LruCache<String, Bitmap>(maxCacheKb) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    // Memoized ImageBitmap thumbnails (<= 160x160) keyed by `uid + dpHash`
    private val imageBitmapCache = LruCache<String, ImageBitmap>(180)

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            cache.put(key, bitmap)
        }
    }

    fun getImageBitmap(key: String): ImageBitmap? = imageBitmapCache.get(key)

    fun putImageBitmap(key: String, imageBitmap: ImageBitmap) {
        imageBitmapCache.put(key, imageBitmap)
    }

    fun keyFor(base64: String): String {
        val len = base64.length
        val prefix = base64.take(24)
        val suffix = if (len > 24) base64.takeLast(24) else ""
        return "${len}_${base64.hashCode()}_${prefix}_$suffix"
    }

    fun thumbnailKey(ownerUid: String, base64: String): String {
        val dpHash = keyFor(base64)
        return if (ownerUid.isNotBlank()) "${ownerUid}_$dpHash" else dpHash
    }
}

private fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, maxDim: Int): Int {
    var inSampleSize = 1
    while (rawWidth / inSampleSize > maxDim * 2 || rawHeight / inSampleSize > maxDim * 2) {
        inSampleSize *= 2
    }
    return inSampleSize.coerceAtLeast(1)
}

private fun decodeScaledThumbnailBitmap(base64: String, maxSizePx: Int = 160): Bitmap? {
    return try {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        if (bytes.isEmpty()) return null
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val sampleSize = calculateInSampleSize(boundsOpts.outWidth, boundsOpts.outHeight, maxSizePx)
        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null
        if (decoded.width > maxSizePx || decoded.height > maxSizePx) {
            val ratio = maxSizePx.toFloat() / maxOf(decoded.width, decoded.height).toFloat()
            val targetW = (decoded.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * ratio).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(decoded, targetW, targetH, true)
            if (scaled !== decoded) runCatching { decoded.recycle() }
            scaled
        } else {
            decoded
        }
    } catch (_: Exception) {
        null
    }
}

fun decodeBase64Bitmap(base64: String?): Bitmap? {
    if (base64.isNullOrBlank()) return null
    val cacheKey = Base64BitmapCache.keyFor(base64)
    Base64BitmapCache.get(cacheKey)?.let { cached ->
        if (!cached.isRecycled) return cached
    }
    return decodeScaledThumbnailBitmap(base64, maxSizePx = 160)?.also { decoded ->
        Base64BitmapCache.put(cacheKey, decoded)
    }
}

suspend fun decodeBase64ThumbnailImageBitmap(
    ownerUid: String,
    base64: String,
    maxSizePx: Int = 160
): ImageBitmap? {
    val thumbKey = Base64BitmapCache.thumbnailKey(ownerUid, base64)
    Base64BitmapCache.getImageBitmap(thumbKey)?.let { return it }
    return withContext(Dispatchers.Default) {
        Base64BitmapCache.getImageBitmap(thumbKey)?.let { return@withContext it }
        val bmp = decodeScaledThumbnailBitmap(base64, maxSizePx = maxSizePx) ?: return@withContext null
        val img = bmp.asImageBitmap()
        Base64BitmapCache.putImageBitmap(thumbKey, img)
        img
    }
}

@Composable
fun AvatarBadge(
    avatarIndex: Long,
    avatarBase64: String? = null,
    size: Dp = 44.dp,
    showOnlineDot: Boolean = false,
    isOnline: Boolean = true,
    isVip: Boolean = false,
    modifier: Modifier = Modifier,
    cacheKey: String = "",
    showLoadingPlaceholder: Boolean = false
) {
    val thumbKey = remember(cacheKey, avatarBase64) {
        avatarBase64?.takeIf { it.isNotBlank() }?.let { Base64BitmapCache.thumbnailKey(cacheKey, it) }
    }
    var decodedImage by remember(thumbKey) {
        mutableStateOf(thumbKey?.let { Base64BitmapCache.getImageBitmap(it) })
    }
    LaunchedEffect(thumbKey, avatarBase64) {
        val raw = avatarBase64?.takeIf { it.isNotBlank() }
        if (raw == null || thumbKey == null) {
            decodedImage = null
            return@LaunchedEffect
        }
        Base64BitmapCache.getImageBitmap(thumbKey)?.let {
            decodedImage = it
            return@LaunchedEffect
        }
        decodedImage = decodeBase64ThumbnailImageBitmap(cacheKey, raw, maxSizePx = 160)
    }

    val preset = BUILT_IN_AVATARS.firstOrNull { it.index == avatarIndex }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        val innerPadding = if (isVip) (size.value * 0.055f).dp.coerceIn(2.dp, 3.5.dp) else 0.dp
        val imageModifier = Modifier
            .size(size - innerPadding * 2)
            .clip(CircleShape)

        val readyBitmap = decodedImage
        if (readyBitmap != null) {
            Image(
                bitmap = readyBitmap,
                contentDescription = "User avatar",
                contentScale = ContentScale.Crop,
                modifier = imageModifier
            )
        } else if (showLoadingPlaceholder) {
            Box(
                modifier = imageModifier.background(
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                )
            )
        } else {
            val brush = if (preset != null) {
                Brush.linearGradient(listOf(preset.startColor, preset.endColor))
            } else {
                Brush.linearGradient(listOf(Color(0xFF607D8B), Color(0xFF90A4AE)))
            }
            Box(
                modifier = imageModifier.background(brush),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = preset?.emoji ?: "😊",
                    fontSize = ((size - innerPadding * 2).value * 0.45f).sp
                )
            }
        }

        if (isVip) {
            val infiniteTransition = rememberInfiniteTransition(label = "vip_rotation")
            val angle by infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 6500, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "vip_ring_angle"
            )
            val vipSweepBrush = remember {
                Brush.sweepGradient(
                    listOf(
                        Color(0xFFFFD54F),
                        Color(0xFFFFA000),
                        Color(0xFFFFF9C4),
                        Color(0xFFFF8F00),
                        Color(0xFFFFE082),
                        Color(0xFFFFA000),
                        Color(0xFFFFD54F)
                    )
                )
            }
            val ringStroke = (size.value * 0.055f).dp.coerceIn(2.dp, 3.5.dp)
            val crownSize = (size.value * 0.32f).dp.coerceIn(14.dp, 28.dp)

            Box(
                modifier = Modifier
                    .size(size)
                    .rotate(angle)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(ringStroke, vipSweepBrush, CircleShape)
                )

                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = (-crownSize / 3f))
                        .size(crownSize)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFFFFD54F), Color(0xFFFF8F00))
                            )
                        )
                        .border(1.2.dp, Color.White, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "👑",
                        fontSize = (crownSize.value * 0.55f).sp.let { if (it.value < 7f) 7.sp else it }
                    )
                }
            }
        }

        if (showOnlineDot) {
            val dotSize = (size.value * 0.28f).dp.coerceAtLeast(10.dp)
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(if (isOnline) OnlineGreen else Color(0xFF9E9E9E))
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape)
            )
        }
    }
}

@Composable
fun FoundingVipBadge(
    vipNumber: Long = 0L,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val goldBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(Color(0xFFFFE082), Color(0xFFFFB300), Color(0xFFFFCA28))
        )
    }
    Surface(
        shape = RoundedCornerShape(if (compact) 8.dp else 12.dp),
        color = Color.Transparent,
        shadowElevation = if (compact) 1.dp else 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(if (compact) 8.dp else 12.dp))
            .background(goldBrush)
            .border(
                width = 0.8.dp,
                color = Color(0xFFFF8F00),
                shape = RoundedCornerShape(if (compact) 8.dp else 12.dp)
            )
            .testTag("founding_vip_badge")
    ) {
        Text(
            text = if (compact && vipNumber in 1L..50L) "👑 VIP #$vipNumber" else "👑 Founding 50 VIP",
            fontSize = if (compact) 9.sp else 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF4E3400),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 9.dp,
                vertical = if (compact) 2.dp else 4.dp
            )
        )
    }
}

@Composable
fun SundayVipWinnerBadge(
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val winnerBrush = remember {
        Brush.horizontalGradient(
            colors = listOf(Color(0xFFFFF8E1), Color(0xFFFFD54F), Color(0xFFFFE082))
        )
    }
    Surface(
        shape = RoundedCornerShape(if (compact) 8.dp else 12.dp),
        color = Color.Transparent,
        shadowElevation = if (compact) 1.dp else 2.dp,
        modifier = modifier
            .clip(RoundedCornerShape(if (compact) 8.dp else 12.dp))
            .background(winnerBrush)
            .border(
                width = 1.dp,
                color = Color(0xFFFFA000),
                shape = RoundedCornerShape(if (compact) 8.dp else 12.dp)
            )
            .testTag("sunday_vip_winner_badge")
    ) {
        Text(
            text = "🏆 Sunday VIP Winner",
            fontSize = if (compact) 9.sp else 11.sp,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFF5D3A00),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 9.dp,
                vertical = if (compact) 2.dp else 4.dp
            )
        )
    }
}
