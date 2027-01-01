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
import androidx.compose.foundation.lazy.items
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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextAlign
import com.example.data.CHAT_GESTURE_OPTIONS
import com.example.data.CHAT_ICEBREAKERS
import com.example.data.CHAT_MOOD_OPTIONS
import com.example.data.CUSTOM_MOOD_EMOJIS
import com.example.data.CUSTOM_TOUCH_EMOJIS
import com.example.data.ChatGestureOption
import com.example.data.ChatWallpaperTheme
import kotlinx.coroutines.launch

import android.media.AudioAttributes
import android.os.VibrationAttributes
import android.view.HapticFeedbackConstants
import android.view.View

fun triggerStrongHeartbeatVibration(context: Context, view: View? = null) {
    val pattern = longArrayOf(0L, 140L, 100L, 220L)
    var vibrated = false
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (vibrator != null && vibrator.hasVibrator()) {
            val effect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                VibrationEffect.createWaveform(pattern, -1)
            } else {
                null
            }
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && effect != null -> {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_ALARM)
                        .build()
                    vibrator.vibrate(effect, attrs)
                    vibrated = true
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && effect != null -> {
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(effect, audioAttrs)
                    vibrated = true
                }
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP -> {
                    val audioAttrs = AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, -1, audioAttrs)
                    vibrated = true
                }
                else -> {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(pattern, -1)
                    vibrated = true
                }
            }
        }
    }
    if (!vibrated || view != null) {
        runCatching {
            view?.performHapticFeedback(
                HapticFeedbackConstants.LONG_PRESS,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
        }
    }
}

fun triggerGentleMoodVibration(context: Context, view: View? = null) {
    runCatching {
        val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val attrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            vibrator?.vibrate(
                VibrationEffect.createOneShot(120L, VibrationEffect.DEFAULT_AMPLITUDE),
                attrs
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            vibrator?.vibrate(
                VibrationEffect.createOneShot(120L, VibrationEffect.DEFAULT_AMPLITUDE),
                audioAttrs
            )
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(120L)
        }
    }
    runCatching {
        view?.performHapticFeedback(
            HapticFeedbackConstants.LONG_PRESS,
            HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
        )
    }
}

fun triggerHeartbeatLubDubVibration(context: Context, view: View? = null) {
    triggerStrongHeartbeatVibration(context, view)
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
fun FriendMoodChangeBanner(
    bannerText: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFF0E7C61).copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color(0xFF0E7C61).copy(alpha = 0.45f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .testTag("friend_mood_change_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = bannerText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("dismiss_mood_banner_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Dismiss mood alert",
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun RelationshipGestureBar(
    onSendGesture: (ChatGestureOption) -> Unit,
    onOpenCustomEmojiPicker: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
        tonalElevation = 3.dp,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("relationship_gesture_bar")
    ) {
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 6.dp),
            contentPadding = PaddingValues(horizontal = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items(CHAT_GESTURE_OPTIONS, key = { it.id }) { option ->
                val pillTint = when (option.id) {
                    "heartbeat" -> Color(0xFFE11D48)
                    "hug" -> Color(0xFFEA580C)
                    "rose" -> Color(0xFFBE185D)
                    "miss" -> Color(0xFF7C3AED)
                    "chai" -> Color(0xFFB45309)
                    else -> Color(0xFF0E7C61)
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = pillTint.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, pillTint.copy(alpha = 0.42f)),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSendGesture(option) }
                        .testTag("chat_gesture_${option.id}")
                ) {
                    Text(
                        text = "${option.emoji} ${option.label}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp)
                    )
                }
            }
            item(key = "custom_emoji_btn") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                    border = BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onOpenCustomEmojiPicker() }
                        .testTag("chat_gesture_custom_emoji_btn")
                ) {
                    Text(
                        text = "➕ Custom Emoji",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomEmojiTouchDialog(
    onSendCustomEmoji: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var typedEmoji by remember { mutableStateOf("❤️") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "✨ Apna Favorite Emoji Touch Bhejein",
                fontWeight = FontWeight.Bold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    maxItemsInEachRow = 4
                ) {
                    CUSTOM_TOUCH_EMOJIS.forEachIndexed { idx, emoji ->
                        val isSelected = typedEmoji == emoji
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(52.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { typedEmoji = emoji }
                                .testTag("custom_touch_emoji_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 24.sp)
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = typedEmoji,
                    onValueChange = { raw ->
                        if (raw.length <= 16) typedEmoji = raw
                    },
                    label = { Text("Ya keyboard se apna koi bhi emoji likhein") },
                    placeholder = { Text("e.g. 😘 ya 💖") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_touch_emoji_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = typedEmoji.trim().take(16).ifBlank { "❤️" }
                    onSendCustomEmoji(clean)
                    onDismiss()
                },
                modifier = Modifier.testTag("send_custom_touch_emoji_btn")
            ) {
                Text("Send ${typedEmoji.trim().ifBlank { "❤️" }} Touch", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(com.example.data.LocalAppStrings.current.cancelLabel)
            }
        }
    )
}

@Composable
fun QuickIcebreakerBar(
    onSendIcebreaker: (String) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, bottom = 2.dp),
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
    emoji: String = "💓",
    modifier: Modifier = Modifier
) {
    val scale = remember { Animatable(0.4f) }
    val alpha = remember { Animatable(0f) }
    val floatProgress = remember { Animatable(0f) }

    LaunchedEffect(pulseTrigger) {
        if (pulseTrigger <= 0) return@LaunchedEffect
        scale.snapTo(0.45f)
        alpha.snapTo(0.95f)
        floatProgress.snapTo(0f)
        // Lub-Dub double bounce + full-screen floating burst animation
        launch {
            scale.animateTo(1.38f, animationSpec = tween(220, easing = FastOutSlowInEasing))
            scale.animateTo(1.02f, animationSpec = tween(130))
            scale.animateTo(1.85f, animationSpec = tween(260, easing = FastOutSlowInEasing))
            scale.animateTo(2.25f, animationSpec = tween(480))
        }
        launch {
            floatProgress.animateTo(1f, animationSpec = tween(1080, easing = FastOutSlowInEasing))
        }
        launch {
            alpha.animateTo(0.95f, animationSpec = tween(560))
            alpha.animateTo(0f, animationSpec = tween(520))
        }
    }

    AnimatedVisibility(
        visible = pulseTrigger > 0 && alpha.value > 0.02f,
        enter = fadeIn(tween(80)),
        exit = fadeOut(tween(150)),
        modifier = modifier
    ) {
        val activeEmoji = emoji.ifBlank { "💓" }
        val driftY = (-170f * floatProgress.value).dp
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(164.dp)
                    .scale(scale.value)
                    .alpha(alpha.value * 0.32f)
                    .clip(CircleShape)
                    .background(Color(0xFFE91E63))
            )
            val scatterOffsets = listOf(
                Triple((-96).dp, 64.dp, 34.sp),
                Triple(92.dp, 54.dp, 32.sp),
                Triple((-62).dp, (-48).dp, 38.sp),
                Triple(68.dp, (-56).dp, 36.sp),
                Triple((-118).dp, (-8).dp, 28.sp),
                Triple(116.dp, (-12).dp, 30.sp)
            )
            scatterOffsets.forEachIndexed { idx, (ox, oy, fontSz) ->
                val factor = 0.7f + (idx % 3) * 0.25f
                Text(
                    text = activeEmoji,
                    fontSize = fontSz,
                    modifier = Modifier
                        .offset(x = ox, y = oy + (driftY * factor))
                        .alpha((alpha.value * 0.85f).coerceIn(0f, 1f))
                )
            }
            Text(
                text = activeEmoji,
                fontSize = 78.sp,
                modifier = Modifier
                    .scale(scale.value)
                    .alpha(alpha.value)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveMoodPickerDialog(
    currentMood: String,
    onSelectMood: (emoji: String, moodText: String) -> Unit,
    onDismiss: () -> Unit
) {
    val initialEmoji = remember(currentMood) {
        val token = currentMood.trim().substringBefore(" ").trim()
        if (token.isNotEmpty() && !token[0].isLetterOrDigit()) token.take(16) else "🌿"
    }
    val initialText = remember(currentMood) {
        val rest = if (currentMood.trim().contains(" ")) currentMood.trim().substringAfter(" ").trim() else ""
        rest
    }
    var customEmoji by remember(currentMood) { mutableStateOf(initialEmoji) }
    var customText by remember(currentMood) { mutableStateOf(initialText) }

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
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CHAT_MOOD_OPTIONS.forEachIndexed { idx, mood ->
                    val selected = mood == currentMood
                    val presetEmoji = mood.substringBefore(" ").trim()
                    val presetText = mood.substringAfter(" ").trim()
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
                                onSelectMood(presetEmoji, presetText)
                                onDismiss()
                            }
                            .testTag("mood_option_$idx")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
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

                HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    text = "Ya Koi Bhi Custom Emoji & Mood Status Chunein ✨",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    maxItemsInEachRow = 6
                ) {
                    CUSTOM_MOOD_EMOJIS.forEachIndexed { idx, emoji ->
                        val picked = customEmoji == emoji
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (picked) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = if (picked) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { customEmoji = emoji }
                                .testTag("custom_mood_emoji_$idx")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(text = emoji, fontSize = 20.sp)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customEmoji,
                        onValueChange = { if (it.length <= 16) customEmoji = it },
                        label = { Text("Emoji") },
                        singleLine = true,
                        modifier = Modifier
                            .width(96.dp)
                            .testTag("custom_mood_emoji_input")
                    )
                    OutlinedTextField(
                        value = customText,
                        onValueChange = { if (it.length <= 45) customText = it },
                        label = { Text("Mood status") },
                        placeholder = { Text("e.g. Miss You") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("custom_mood_text_input")
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalEmoji = customEmoji.trim().take(16).ifBlank { "✨" }
                    val finalText = customText.trim().take(45)
                    onSelectMood(finalEmoji, finalText)
                    onDismiss()
                },
                modifier = Modifier.testTag("save_custom_mood_button")
            ) {
                Text("Update Mood ✨", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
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

fun extractLeadingEmoji(rawText: String, fallback: String = "💓"): String {
    val firstToken = rawText.trim().substringBefore(" ").trim()
    return if (firstToken.isNotBlank() && firstToken.length <= 12 && firstToken.any { !it.isLetterOrDigit() }) {
        firstToken
    } else {
        fallback
    }
}

@Composable
fun QuotedReplyPreviewBar(
    senderName: String,
    replyText: String,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("quoted_reply_preview_bar")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Replying to ${senderName.ifBlank { "Dost" }}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = replyText.ifBlank { "Message" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onCancel,
                modifier = Modifier.testTag("cancel_quote_reply_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Cancel reply",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
fun QuotedReplyBubbleHeader(
    senderName: String,
    replyText: String,
    isMe: Boolean,
    isDarkWallpaper: Boolean,
    modifier: Modifier = Modifier
) {
    val bgColor = if (isMe) {
        Color.Black.copy(alpha = 0.18f)
    } else if (isDarkWallpaper) {
        Color.White.copy(alpha = 0.08f)
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    }
    val accentColor = if (isMe) Color.White else MaterialTheme.colorScheme.primary
    val textColor = if (isMe) Color.White.copy(alpha = 0.88f) else if (isDarkWallpaper) Color(0xFFE2E8F0) else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 5.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(accentColor)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Column(modifier = Modifier.weight(1f, fill = false)) {
            Text(
                text = senderName.ifBlank { "Dost" },
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = replyText,
                fontSize = 11.sp,
                color = textColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

