package com.example.ui.chat

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CHAT_ICEBREAKERS
import com.example.data.CHAT_MOOD_OPTIONS
import com.example.data.ChatWallpaperTheme
import kotlinx.coroutines.launch

fun triggerHeartbeatLubDubVibration(context: Context) {
    runCatching {
        val pattern = longArrayOf(0L, 90L, 110L, 140L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            val vibrator = manager?.defaultVibrator
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
        } else {
            @Suppress("DEPRECATION")
            val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator?.vibrate(VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(pattern, -1)
            }
        }
    }
}

fun ChatWallpaperTheme.isDarkWallpaper(): Boolean = this == ChatWallpaperTheme.STARRY_NIGHT

@Composable
fun ChatWallpaperBackground(
    theme: ChatWallpaperTheme,
    isDarkAppTheme: Boolean,
    modifier: Modifier = Modifier
) {
    val gradientColors = when (theme) {
        ChatWallpaperTheme.SUKOON_MINT -> if (isDarkAppTheme) {
            listOf(Color(0xFF0A1F1C), Color(0xFF0F2D27), Color(0xFF102421))
        } else {
            listOf(Color(0xFFECFDF5), Color(0xFFF3FBF8), Color(0xFFE6F7F1))
        }
        ChatWallpaperTheme.ISHQ_ROSE -> if (isDarkAppTheme) {
            listOf(Color(0xFF28121B), Color(0xFF1E1019), Color(0xFF2E1522))
        } else {
            listOf(Color(0xFFFFF1F5), Color(0xFFFFF7F9), Color(0xFFFCE7F3))
        }
        ChatWallpaperTheme.STARRY_NIGHT -> listOf(
            Color(0xFF090D1A),
            Color(0xFF111936),
            Color(0xFF0B132B)
        )
        ChatWallpaperTheme.SHAAM_E_CHAI -> if (isDarkAppTheme) {
            listOf(Color(0xFF231811), Color(0xFF1A120D), Color(0xFF2A1D14))
        } else {
            listOf(Color(0xFFFFF7ED), Color(0xFFFEF3C7).copy(alpha = 0.55f), Color(0xFFFDF2E9))
        }
        ChatWallpaperTheme.CLASSIC_CLEAN -> if (isDarkAppTheme) {
            listOf(Color(0xFF12151C), Color(0xFF171B24), Color(0xFF12151C))
        } else {
            listOf(Color(0xFFF8FAFC), Color(0xFFF1F5F9), Color(0xFFF8FAFC))
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradientColors))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            when (theme) {
                ChatWallpaperTheme.SUKOON_MINT -> {
                    val accent = Color(0xFF10B981).copy(alpha = if (isDarkAppTheme) 0.08f else 0.10f)
                    drawCircle(color = accent, radius = w * 0.28f, center = Offset(w * 0.15f, h * 0.16f))
                    drawCircle(color = accent, radius = w * 0.34f, center = Offset(w * 0.88f, h * 0.48f))
                    drawCircle(color = accent, radius = w * 0.22f, center = Offset(w * 0.24f, h * 0.82f))
                    drawCircle(
                        color = accent.copy(alpha = accent.alpha * 1.4f),
                        radius = w * 0.18f,
                        center = Offset(w * 0.78f, h * 0.18f),
                        style = Stroke(width = 2.dp.toPx())
                    )
                }
                ChatWallpaperTheme.ISHQ_ROSE -> {
                    val rose = Color(0xFFF43F5E).copy(alpha = if (isDarkAppTheme) 0.09f else 0.10f)
                    val blush = Color(0xFFEC4899).copy(alpha = if (isDarkAppTheme) 0.07f else 0.08f)
                    drawCircle(color = rose, radius = w * 0.30f, center = Offset(w * 0.82f, h * 0.18f))
                    drawCircle(color = blush, radius = w * 0.26f, center = Offset(w * 0.18f, h * 0.56f))
                    drawCircle(color = rose, radius = w * 0.24f, center = Offset(w * 0.72f, h * 0.86f))
                }
                ChatWallpaperTheme.STARRY_NIGHT -> {
                    val starPositions = listOf(
                        0.12f to 0.10f, 0.28f to 0.06f, 0.46f to 0.15f, 0.72f to 0.09f, 0.89f to 0.19f,
                        0.16f to 0.34f, 0.38f to 0.28f, 0.63f to 0.38f, 0.84f to 0.44f, 0.22f to 0.62f,
                        0.51f to 0.56f, 0.76f to 0.68f, 0.10f to 0.82f, 0.42f to 0.85f, 0.88f to 0.88f
                    )
                    starPositions.forEachIndexed { idx, (px, py) ->
                        val r = if (idx % 3 == 0) 2.5.dp.toPx() else 1.5.dp.toPx()
                        val alpha = if (idx % 2 == 0) 0.55f else 0.30f
                        drawCircle(
                            color = Color(0xFFE0E7FF).copy(alpha = alpha),
                            radius = r,
                            center = Offset(w * px, h * py)
                        )
                    }
                    drawCircle(
                        color = Color(0xFFFDE68A).copy(alpha = 0.10f),
                        radius = w * 0.18f,
                        center = Offset(w * 0.85f, h * 0.12f)
                    )
                }
                ChatWallpaperTheme.SHAAM_E_CHAI -> {
                    val amber = Color(0xFFF59E0B).copy(alpha = if (isDarkAppTheme) 0.08f else 0.10f)
                    drawCircle(color = amber, radius = w * 0.32f, center = Offset(w * 0.82f, h * 0.22f))
                    drawCircle(color = amber, radius = w * 0.24f, center = Offset(w * 0.20f, h * 0.74f))
                }
                ChatWallpaperTheme.CLASSIC_CLEAN -> {
                    val slate = Color(0xFF94A3B8).copy(alpha = 0.07f)
                    drawCircle(color = slate, radius = w * 0.22f, center = Offset(w * 0.88f, h * 0.15f))
                }
            }
        }
    }
}

@Composable
fun LiveMoodChatBar(
    friendName: String,
    friendMood: String,
    myMood: String,
    isDarkSurface: Boolean,
    onClickMyMood: () -> Unit
) {
    val barBg = if (isDarkSurface) {
        Color(0xFF141C2E).copy(alpha = 0.92f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    }
    val textColor = if (isDarkSurface) Color(0xFFE2E8F0) else MaterialTheme.colorScheme.onSurface
    Surface(
        color = barBg,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (isDarkSurface) Color(0xFF1E293B) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Text(
                    text = "${friendName.substringBefore(" ").take(10)}: $friendMood",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onClickMyMood)
                    .testTag("my_live_mood_pill")
            ) {
                Text(
                    text = "My Mood: $myMood",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}

@Composable
fun QuickIcebreakerBar(
    onSendIcebreaker: (String) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        contentPadding = PaddingValues(horizontal = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(CHAT_ICEBREAKERS) { idx, starter ->
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onSendIcebreaker(starter) }
                    .testTag("icebreaker_chip_$idx")
            ) {
                Text(
                    text = starter,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                )
            }
        }
    }
}

@Composable
fun DateSeparatorPill(
    label: String,
    isDarkWallpaper: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (isDarkWallpaper) Color(0xFF1E293B).copy(alpha = 0.88f)
            else MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
            tonalElevation = 1.dp,
            border = BorderStroke(
                1.dp,
                if (isDarkWallpaper) Color.White.copy(alpha = 0.12f)
                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isDarkWallpaper) Color(0xFFCBD5E1) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
fun HeartbeatPulseOverlay(
    pulseTrigger: Int,
    modifier: Modifier = Modifier
) {
    val scale = remember { Animatable(0.4f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(pulseTrigger) {
        if (pulseTrigger <= 0) return@LaunchedEffect
        scale.snapTo(0.45f)
        alpha.snapTo(0.95f)
        // Lub-Dub double bounce animation
        launch {
            scale.animateTo(1.35f, animationSpec = tween(220, easing = FastOutSlowInEasing))
            scale.animateTo(1.0f, animationSpec = tween(130))
            scale.animateTo(1.7f, animationSpec = tween(260, easing = FastOutSlowInEasing))
            scale.animateTo(2.1f, animationSpec = tween(450))
        }
        launch {
            alpha.animateTo(0.95f, animationSpec = tween(550))
            alpha.animateTo(0f, animationSpec = tween(510))
        }
    }

    AnimatedVisibility(
        visible = pulseTrigger > 0 && alpha.value > 0.02f,
        enter = fadeIn(tween(80)),
        exit = fadeOut(tween(150)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(140.dp)
                    .scale(scale.value)
                    .alpha(alpha.value * 0.35f)
                    .clip(CircleShape)
                    .background(Color(0xFFE91E63))
            )
            Text(
                text = "💓",
                fontSize = 68.sp,
                modifier = Modifier
                    .scale(scale.value)
                    .alpha(alpha.value)
            )
        }
    }
}

@Composable
fun LiveMoodPickerDialog(
    currentMood: String,
    onSelectMood: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Apna Live Chat Mood Chunein ✨",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CHAT_MOOD_OPTIONS.forEachIndexed { idx, mood ->
                    val selected = mood == currentMood
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectMood(mood)
                                onDismiss()
                            }
                            .testTag("mood_option_$idx")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = mood,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Text(
                                    text = "Active ✓",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
fun ChatWallpaperPickerDialog(
    currentTheme: ChatWallpaperTheme,
    onSelectTheme: (ChatWallpaperTheme) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "🎨 Sukoon Chat Wallpaper",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ChatWallpaperTheme.entries.forEach { theme ->
                    val selected = theme == currentTheme
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelectTheme(theme)
                                onDismiss()
                            }
                            .testTag("wallpaper_option_${theme.name}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = theme.label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                            if (selected) {
                                Text(
                                    text = "Selected ✓",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done")
            }
        }
    )
}
