package com.example.ui.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.example.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val SPLASH_DURATION_MS = 1800L

@Composable
fun AnimatedSplashScreen(
    onSplashFinished: () -> Unit
) {
    val context = LocalContext.current
    val logoResId = remember(context) {
        val customLogoId = context.resources.getIdentifier("app_logo", "drawable", context.packageName)
        if (customLogoId != 0) customLogoId else R.mipmap.ic_launcher
    }
    val logoBitmap = remember(context, logoResId) {
        runCatching {
            ContextCompat.getDrawable(context, logoResId)
                ?.toBitmap(width = 360, height = 360)
                ?.asImageBitmap()
        }.getOrNull()
    }

    val logoScale = remember { Animatable(0.7f) }
    val fadeAlpha = remember { Animatable(0.15f) }
    val latestOnSplashFinished by rememberUpdatedState(onSplashFinished)

    LaunchedEffect(Unit) {
        launch {
            logoScale.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing)
            )
        }
        launch {
            fadeAlpha.animateTo(
                targetValue = 1.0f,
                animationSpec = tween(durationMillis = 750, easing = FastOutSlowInEasing)
            )
        }
        delay(SPLASH_DURATION_MS)
        latestOnSplashFinished()
    }

    val pastelGradient = Brush.verticalGradient(
        colors = listOf(
            Color(0xFFCDEEE8), // Soft pastel teal
            Color(0xFFE0EDF7), // Gentle mist
            Color(0xFFE9E1F8)  // Soft pastel lavender
        )
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pastelGradient)
            .testTag("animated_splash_screen"),
        contentAlignment = Alignment.Center
    ) {
        // Subtle ambient glow circles for depth without clutter
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = Color.White.copy(alpha = 0.28f),
                radius = size.minDimension * 0.42f,
                center = Offset(size.width * 0.2f, size.height * 0.22f)
            )
            drawCircle(
                color = Color(0xFFD6C8F2).copy(alpha = 0.28f),
                radius = size.minDimension * 0.48f,
                center = Offset(size.width * 0.85f, size.height * 0.8f)
            )
        }

        Column(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 32.dp)
                .graphicsLayer {
                    alpha = fadeAlpha.value
                },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier
                    .size(120.dp)
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                    }
                    .testTag("splash_logo_card"),
                shape = RoundedCornerShape(28.dp),
                color = Color.White,
                tonalElevation = 4.dp,
                shadowElevation = 10.dp
            ) {
                if (logoBitmap != null) {
                    Image(
                        bitmap = logoBitmap,
                        contentDescription = "Mera Sukoon logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Text(
                text = "Mera Sukoon",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                ),
                color = Color(0xFF0E4D45),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "Dil Se Sukoon Ki Baat",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.3.sp
                ),
                color = Color(0xFF4A4668),
                textAlign = TextAlign.Center
            )
        }
    }
}
