package com.example.ui.ads

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.SoftCoral
import com.example.ui.theme.TealDark
import com.example.ui.theme.TealPrimary
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object AdMobConfig {
    const val APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
    const val REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

    @Volatile
    private var initialized = false
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var exitNavigationCounter = 0

    fun initializeSafely(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        initScope.launch {
            try {
                MobileAds.initialize(appContext) {
                    initialized = true
                }
            } catch (t: Throwable) {
                Log.w("AdMobConfig", "AdMob initialization fallback active: ${t.message}")
            }
        }
    }

    @Synchronized
    fun shouldShowExitInterstitial(): Boolean {
        exitNavigationCounter++
        return exitNavigationCounter % 4 == 0
    }
}

@Composable
fun BannerAdView(modifier: Modifier = Modifier) {
    var adLoaded by remember { mutableStateOf(false) }
    var adFailed by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("banner_ad_view")
    ) {
        if (!adFailed) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (adLoaded) 60.dp else 0.dp),
                contentAlignment = Alignment.Center
            ) {
                val widthDp = maxWidth.value.toInt().coerceAtLeast(320)
                AndroidView(
                    factory = { ctx ->
                        AdView(ctx).apply {
                            try {
                                val adaptiveSize = AdSize.getCurrentOrientationAnchoredAdaptiveBannerAdSize(ctx, widthDp)
                                setAdSize(adaptiveSize)
                                adUnitId = AdMobConfig.BANNER_AD_UNIT_ID
                                adListener = object : AdListener() {
                                    override fun onAdLoaded() {
                                        adLoaded = true
                                        adFailed = false
                                    }

                                    override fun onAdFailedToLoad(error: LoadAdError) {
                                        adFailed = true
                                    }
                                }
                                loadAd(AdRequest.Builder().build())
                            } catch (t: Throwable) {
                                adFailed = true
                            }
                        }
                    },
                    onRelease = { adView ->
                        runCatching { adView.destroy() }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (!adLoaded) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Campaign,
                            contentDescription = "Ad",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Sponsored · AdMob Banner",
                                fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Chai, Baatein aur Sukoon — Share with #SUK friends!",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(4.dp)
                    ) {
                        Text(
                            text = "AD",
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            fontSize = 10.sp,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InterstitialAdDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    var showFallbackUi by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(3) }

    LaunchedEffect(Unit) {
        val activity = context as? Activity
        if (activity == null) {
            showFallbackUi = true
            return@LaunchedEffect
        }
        try {
            var adShown = false
            InterstitialAd.load(
                context,
                AdMobConfig.INTERSTITIAL_AD_UNIT_ID,
                AdRequest.Builder().build(),
                object : InterstitialAdLoadCallback() {
                    override fun onAdLoaded(interstitialAd: InterstitialAd) {
                        adShown = true
                        interstitialAd.fullScreenContentCallback = object : FullScreenContentCallback() {
                            override fun onAdDismissedFullScreenContent() {
                                onDismiss()
                            }

                            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                                showFallbackUi = true
                            }
                        }
                        try {
                            interstitialAd.show(activity)
                        } catch (_: Throwable) {
                            showFallbackUi = true
                        }
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        showFallbackUi = true
                    }
                }
            )
            // Fallback automatically if AdMob hasn't responded quickly
            delay(1800)
            if (!adShown) {
                showFallbackUi = true
            }
        } catch (_: Throwable) {
            showFallbackUi = true
        }
    }

    LaunchedEffect(showFallbackUi) {
        if (showFallbackUi) {
            while (secondsLeft > 0) {
                delay(1000)
                secondsLeft--
            }
        }
    }

    if (!showFallbackUi) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }

    Dialog(
        onDismissRequest = { if (secondsLeft == 0) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .testTag("interstitial_ad_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "INTERSTITIAL AD",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    if (secondsLeft > 0) {
                        Text(
                            text = "Skip in ${secondsLeft}s",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.outline
                        )
                    } else {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("interstitial_close_button")
                        ) {
                            Text("Continue ✕", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(vertical = 24.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            Brush.linearGradient(listOf(TealPrimary, TealDark, SoftCoral))
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayCircle,
                            contentDescription = "Sponsored ad preview",
                            tint = Color.White,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Mera Sukoon Partner Spotlight",
                            style = MaterialTheme.typography.headlineSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "AdMob Interstitial Placement (Shown on room switch or new private chat)",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.9f),
                            textAlign = TextAlign.Center
                        )
                    }
                }

                Button(
                    onClick = onDismiss,
                    enabled = secondsLeft == 0,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = if (secondsLeft > 0) "Please wait (${secondsLeft}s)..." else "Enter Chat Now",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun RewardedVideoAdDialog(
    rewardTitle: String = "Unlock Dil Se / Sukoon Mode & Unlimited Free Messages",
    autoCompleteFallback: Boolean = false,
    onRewardEarned: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var showFallbackUi by remember { mutableStateOf(false) }
    var secondsLeft by remember { mutableIntStateOf(5) }
    var rewardDispatched by remember { mutableStateOf(false) }
    val isComplete = secondsLeft <= 0

    fun dispatchRewardAndClose() {
        if (!rewardDispatched) {
            rewardDispatched = true
            onRewardEarned()
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        val activity = context as? Activity
        if (activity == null) {
            showFallbackUi = true
            return@LaunchedEffect
        }
        try {
            var adStarted = false
            RewardedAd.load(
                context,
                AdMobConfig.REWARDED_AD_UNIT_ID,
                AdRequest.Builder().build(),
                object : RewardedAdLoadCallback() {
                    override fun onAdLoaded(rewardedAd: RewardedAd) {
                        adStarted = true
                        var earned = false
                        rewardedAd.fullScreenContentCallback = object : FullScreenContentCallback() {
                            override fun onAdDismissedFullScreenContent() {
                                if (earned) {
                                    dispatchRewardAndClose()
                                } else {
                                    onDismiss()
                                }
                            }

                            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                                showFallbackUi = true
                            }
                        }
                        try {
                            rewardedAd.show(activity) {
                                earned = true
                            }
                        } catch (_: Throwable) {
                            showFallbackUi = true
                        }
                    }

                    override fun onAdFailedToLoad(error: LoadAdError) {
                        showFallbackUi = true
                    }
                }
            )
            delay(1800)
            if (!adStarted) {
                showFallbackUi = true
            }
        } catch (_: Throwable) {
            showFallbackUi = true
        }
    }

    LaunchedEffect(showFallbackUi) {
        if (showFallbackUi) {
            while (secondsLeft > 0) {
                delay(1000)
                secondsLeft--
            }
            if (autoCompleteFallback) {
                dispatchRewardAndClose()
            }
        }
    }

    if (!showFallbackUi) {
        Dialog(onDismissRequest = {}) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier.padding(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(14.dp))
                    Text("Loading Rewarded Ad...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        return
    }

    Dialog(onDismissRequest = {}) {
        Surface(
            modifier = Modifier.testTag("rewarded_ad_dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = "REWARDED VIDEO AD",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = rewardTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surfaceVariant,
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                )
                            )
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!isComplete) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(
                                progress = { (5 - secondsLeft) / 5f },
                                color = MaterialTheme.colorScheme.secondary,
                                strokeWidth = 5.dp,
                                modifier = Modifier.size(56.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Playing Rewarded Video... ${secondsLeft}s",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Reward unlocks after 5 seconds",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                        }
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "Reward unlocked",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Sukoon Reward Ready!",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Dil Se / Sukoon Mode & extra daily messages unlocked.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))
                if (isComplete) {
                    Button(
                        onClick = { dispatchRewardAndClose() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("claim_reward_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Claim Free Reward & Continue ✨", fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("skip_reward_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Cancel (No Reward)")
                    }
                }
            }
        }
    }
}
