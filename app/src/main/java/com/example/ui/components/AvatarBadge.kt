package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.OnlineGreen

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

fun decodeBase64Bitmap(base64: String?): Bitmap? {
    if (base64.isNullOrBlank()) return null
    return try {
        val bytes = Base64.decode(base64, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    }
}

@Composable
fun AvatarBadge(
    avatarIndex: Long,
    avatarBase64: String? = null,
    size: Dp = 44.dp,
    showOnlineDot: Boolean = false,
    isOnline: Boolean = true,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(avatarBase64) { decodeBase64Bitmap(avatarBase64) }
    val preset = BUILT_IN_AVATARS.firstOrNull { it.index == avatarIndex }

    Box(modifier = modifier.size(size)) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "User avatar",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
            )
        } else {
            val brush = if (preset != null) {
                Brush.linearGradient(listOf(preset.startColor, preset.endColor))
            } else {
                Brush.linearGradient(listOf(Color(0xFF607D8B), Color(0xFF90A4AE)))
            }
            Box(
                modifier = Modifier
                    .size(size)
                    .clip(CircleShape)
                    .background(brush),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = preset?.emoji ?: "😊",
                    fontSize = (size.value * 0.45f).sp
                )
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
