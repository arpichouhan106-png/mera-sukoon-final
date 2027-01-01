package com.example.ui.language

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class PostLoginLanguageOption(
    val code: String,
    val displayLabel: String,
    val regionTag: String
)

/**
 * Exact 15 languages & Madhya Pradesh / Indian regional dialects shown after Login / Sign-Up.
 * Intentionally excludes "Hinglish".
 */
val POST_LOGIN_LANGUAGES: List<PostLoginLanguageOption> = listOf(
    PostLoginLanguageOption(code = "Hindi", displayLabel = "हिंदी (Hindi)", regionTag = "भारत"),
    PostLoginLanguageOption(code = "English", displayLabel = "English", regionTag = "Global"),
    PostLoginLanguageOption(code = "Malvi", displayLabel = "मालवी (Malvi)", regionTag = "MP Regional"),
    PostLoginLanguageOption(code = "Nimadi", displayLabel = "निमाड़ी (Nimadi)", regionTag = "MP Regional"),
    PostLoginLanguageOption(code = "Bundeli", displayLabel = "बुंदेली (Bundeli)", regionTag = "MP Regional"),
    PostLoginLanguageOption(code = "Bagheli", displayLabel = "बघेली (Bagheli)", regionTag = "MP Regional"),
    PostLoginLanguageOption(code = "Bhili", displayLabel = "भीली (Bhili)", regionTag = "MP Regional"),
    PostLoginLanguageOption(code = "Gondi", displayLabel = "गोंडी (Gondi)", regionTag = "MP Regional"),
    PostLoginLanguageOption(code = "Marathi", displayLabel = "मराठी (Marathi)", regionTag = "महाराष्ट्र"),
    PostLoginLanguageOption(code = "Gujarati", displayLabel = "ગુજરાતી (Gujarati)", regionTag = "ગુજરાત"),
    PostLoginLanguageOption(code = "Rajasthani", displayLabel = "राजस्थानी (Rajasthani)", regionTag = "राजस्थान"),
    PostLoginLanguageOption(code = "Bhojpuri", displayLabel = "भोजपुरी (Bhojpuri)", regionTag = "पूर्वांचल"),
    PostLoginLanguageOption(code = "Punjabi", displayLabel = "ਪੰਜਾਬੀ (Punjabi)", regionTag = "ਪੰਜਾਬ"),
    PostLoginLanguageOption(code = "Bengali", displayLabel = "বাংলা (Bengali)", regionTag = "বাংলা"),
    PostLoginLanguageOption(code = "Urdu", displayLabel = "اردو (Urdu)", regionTag = "اردو")
)

private data class StarlightPoint(
    val xFraction: Float,
    val yFraction: Float,
    val radiusDp: Float,
    val baseAlpha: Float,
    val group: Int
)

private val AURORA_STARLIGHT_POINTS = listOf(
    StarlightPoint(0.11f, 0.09f, 1.5f, 0.55f, 0),
    StarlightPoint(0.27f, 0.14f, 1.1f, 0.40f, 1),
    StarlightPoint(0.46f, 0.07f, 1.8f, 0.65f, 0),
    StarlightPoint(0.68f, 0.12f, 1.2f, 0.48f, 1),
    StarlightPoint(0.84f, 0.08f, 1.6f, 0.60f, 0),
    StarlightPoint(0.92f, 0.21f, 1.2f, 0.45f, 1),
    StarlightPoint(0.16f, 0.28f, 1.3f, 0.50f, 1),
    StarlightPoint(0.35f, 0.25f, 1.0f, 0.35f, 0),
    StarlightPoint(0.61f, 0.23f, 1.6f, 0.55f, 0),
    StarlightPoint(0.79f, 0.31f, 1.2f, 0.42f, 1),
    StarlightPoint(0.08f, 0.44f, 1.4f, 0.46f, 0),
    StarlightPoint(0.24f, 0.49f, 1.1f, 0.38f, 1),
    StarlightPoint(0.54f, 0.39f, 1.7f, 0.62f, 1),
    StarlightPoint(0.89f, 0.46f, 1.3f, 0.44f, 0),
    StarlightPoint(0.14f, 0.66f, 1.2f, 0.40f, 1),
    StarlightPoint(0.42f, 0.62f, 1.0f, 0.35f, 0),
    StarlightPoint(0.74f, 0.58f, 1.5f, 0.52f, 1),
    StarlightPoint(0.90f, 0.72f, 1.1f, 0.40f, 0),
    StarlightPoint(0.21f, 0.81f, 1.4f, 0.44f, 0),
    StarlightPoint(0.64f, 0.84f, 1.2f, 0.36f, 1),
    StarlightPoint(0.82f, 0.88f, 1.0f, 0.32f, 0),
    StarlightPoint(0.31f, 0.19f, 2.1f, 0.55f, 0),
    StarlightPoint(0.72f, 0.17f, 2.0f, 0.50f, 1),
    StarlightPoint(0.50f, 0.53f, 1.2f, 0.36f, 0)
)

/**
 * Serene deep-emerald & soft-aurora starlight gradient backdrop with subtle glowing light orbs.
 */
@Composable
fun EmeraldAuroraStarlightBackground(
    modifier: Modifier = Modifier
) {
    val infiniteTransition = rememberInfiniteTransition(label = "auroraStarlight")
    val orbDrift by infiniteTransition.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 7500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "orbDrift"
    )
    val twinkleA by infiniteTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkleA"
    )
    val twinkleB by infiniteTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "twinkleB"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF031411),
                        Color(0xFF062C25),
                        Color(0xFF0B4138),
                        Color(0xFF062621),
                        Color(0xFF03110F)
                    )
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val minDim = minOf(w, h)

            // Upper-left soft aurora emerald orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF2DD4BF).copy(alpha = 0.24f),
                        Color(0xFF10B981).copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.18f + 0.03f * orbDrift), h * (0.20f - 0.02f * orbDrift)),
                    radius = minDim * 0.72f
                ),
                center = Offset(w * (0.18f + 0.03f * orbDrift), h * (0.20f - 0.02f * orbDrift)),
                radius = minDim * 0.72f
            )

            // Center-right soft mint/cyan aurora orb
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF34D399).copy(alpha = 0.19f),
                        Color(0xFF0D9488).copy(alpha = 0.07f),
                        Color.Transparent
                    ),
                    center = Offset(w * (0.82f - 0.03f * orbDrift), h * (0.34f + 0.02f * orbDrift)),
                    radius = minDim * 0.68f
                ),
                center = Offset(w * (0.82f - 0.03f * orbDrift), h * (0.34f + 0.02f * orbDrift)),
                radius = minDim * 0.68f
            )

            // Warm starlight whisper orb behind center title
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF99F6E4).copy(alpha = 0.13f),
                        Color(0xFFFDE68A).copy(alpha = 0.04f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.50f, h * (0.48f + 0.015f * orbDrift)),
                    radius = minDim * 0.58f
                ),
                center = Offset(w * 0.50f, h * (0.48f + 0.015f * orbDrift)),
                radius = minDim * 0.58f
            )

            // Lower ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF14B8A6).copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.35f, h * 0.86f),
                    radius = minDim * 0.60f
                ),
                center = Offset(w * 0.35f, h * 0.86f),
                radius = minDim * 0.60f
            )

            // Delicate twinkling starlight dots
            val starColor = Color(0xFFECFDF5)
            AURORA_STARLIGHT_POINTS.forEach { star ->
                val pulse = if (star.group == 0) twinkleA else twinkleB
                val alpha = (star.baseAlpha * pulse).coerceIn(0f, 1f)
                drawCircle(
                    color = starColor.copy(alpha = alpha),
                    radius = star.radiusDp * density,
                    center = Offset(w * star.xFraction, h * star.yFraction)
                )
            }
        }
    }
}

@Composable
fun LanguageSelectionScreen(
    initialSelectedCode: String = "Hindi",
    onContinue: (PostLoginLanguageOption) -> Unit
) {
    val defaultOption = remember(initialSelectedCode) {
        POST_LOGIN_LANGUAGES.firstOrNull {
            it.code.equals(initialSelectedCode.trim(), ignoreCase = true)
        } ?: POST_LOGIN_LANGUAGES.first()
    }
    var selectedOption by remember { mutableStateOf(defaultOption) }
    val previewStrings = remember(selectedOption.code) {
        com.example.data.appStringsFor(selectedOption.code)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .testTag("post_login_language_screen")
    ) {
        EmeraldAuroraStarlightBackground()

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(22.dp))

                Text(
                    text = previewStrings.languageSelectorTitle,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = previewStrings.languageSelectorSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFA7F3D0).copy(alpha = 0.88f),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(18.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .testTag("language_selection_grid"),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(POST_LOGIN_LANGUAGES, key = { it.code }) { option ->
                        LanguageOptionTile(
                            option = option,
                            isSelected = option.code == selectedOption.code,
                            onClick = { selectedOption = option }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Button(
                    onClick = { onContinue(selectedOption) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF10B981),
                        contentColor = Color(0xFF022019)
                    ),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 18.dp)
                        .height(54.dp)
                        .testTag("language_continue_button")
                ) {
                    Text(
                        text = previewStrings.continueLabel,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun LanguageOptionTile(
    option: PostLoginLanguageOption,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val containerColor by animateColorAsState(
        targetValue = if (isSelected) {
            Color(0xFF0E7C61).copy(alpha = 0.65f)
        } else {
            Color.White.copy(alpha = 0.08f)
        },
        animationSpec = tween(180),
        label = "langTileBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) {
            Color(0xFF6EE7B7)
        } else {
            Color.White.copy(alpha = 0.16f)
        },
        animationSpec = tween(180),
        label = "langTileBorder"
    )

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = containerColor,
        border = BorderStroke(if (isSelected) 1.8.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                role = Role.RadioButton,
                onClickLabel = "Select ${option.displayLabel}",
                onClick = onClick
            )
            .testTag("language_option_${option.code.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = option.displayLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = option.regionTag,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) Color(0xFFD1FAE5) else Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isSelected) {
                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF34D399)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = "Selected",
                        tint = Color(0xFF022019),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
