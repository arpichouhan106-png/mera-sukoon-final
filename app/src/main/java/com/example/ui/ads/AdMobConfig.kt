package com.example.ui.ads

import android.content.Context
import android.util.Log
import com.example.data.OWNER_EMAIL
import com.google.android.gms.ads.MobileAds
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Centralized Google AdMob configuration for Mera Sukoon.
 * Configured with LIVE production AdMob App ID & Ad Unit IDs.
 * Owner account (arpichouhan106@gmail.com) is automatically excluded from loading/showing ads
 * to prevent accidental self-clicks during admin management.
 */
object AdMobConfig {
    const val APP_ID = "ca-app-pub-3864474052773685~7236698355"
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3864474052773685/7615525193"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3864474052773685/9487457178"
    const val REWARDED_AD_UNIT_ID = "ca-app-pub-3864474052773685/8234260263"

    const val INTERSTITIAL_COOLDOWN_MS = 300_000L // Strict 5-minute global cooldown
    const val STORIES_INTERSTITIAL_THRESHOLD = 8
    const val DIL_KI_BAAT_SWIPE_THRESHOLD = 6

    @Volatile
    private var initialized = false
    private val initScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var lastInterstitialShownAt: Long = 0L
        private set

    @Volatile
    var storiesViewedCount: Int = 0
        private set

    @Volatile
    var postsSwipedCount: Int = 0
        private set

    private var exitNavigationCounter = 0

    fun isOwnerAccountActive(): Boolean {
        val email = runCatching { FirebaseAuth.getInstance().currentUser?.email }
            .getOrNull()
            ?.trim()
            .orEmpty()
        return email.equals(OWNER_EMAIL, ignoreCase = true)
    }

    fun cleanCorruptedWebViewVariationsSeed(context: Context) {
        try {
            val appContext = context.applicationContext
            val dataDir = appContext.dataDir ?: return
            val webviewDir = java.io.File(dataDir, "app_webview")
            if (webviewDir.exists() && webviewDir.isDirectory) {
                val seedFiles = listOf(
                    java.io.File(webviewDir, "variations_seed"),
                    java.io.File(webviewDir, "variations_seed_new"),
                    java.io.File(webviewDir, "variations_seed_stamp")
                )
                for (file in seedFiles) {
                    if (file.exists() && file.length() <= 16L) {
                        file.delete()
                    }
                }
            }
        } catch (_: Throwable) {
            // Safe fallback
        }
    }

    fun initializeSafely(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        cleanCorruptedWebViewVariationsSeed(appContext)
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

    /**
     * Returns true if no interstitial has been shown yet or >= 5 minutes (300,000 ms) have elapsed,
     * and the current user is not the Owner account.
     */
    @Synchronized
    fun canShowInterstitial(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isOwnerAccountActive()) return false
        return lastInterstitialShownAt == 0L || (nowMs - lastInterstitialShownAt) >= INTERSTITIAL_COOLDOWN_MS
    }

    @Synchronized
    fun markInterstitialShown(nowMs: Long = System.currentTimeMillis()) {
        lastInterstitialShownAt = nowMs
    }

    /**
     * Rule 2 — Stories Viewer Interstitial:
     * Tracks storiesViewedCount; triggers once after viewing 8 stories (or once 5 minutes have elapsed
     * since the last interstitial), then resets counter and cooldown timestamp.
     */
    @Synchronized
    fun recordStoryViewedAndShouldShowInterstitial(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isOwnerAccountActive()) return false
        storiesViewedCount++
        val cooldownReady = canShowInterstitial(nowMs)
        val shouldShow = if (lastInterstitialShownAt == 0L) {
            storiesViewedCount >= STORIES_INTERSTITIAL_THRESHOLD
        } else {
            cooldownReady
        }
        if (shouldShow) {
            storiesViewedCount = 0
            lastInterstitialShownAt = nowMs
        }
        return shouldShow
    }

    /**
     * Rule 3a — Dil Ki Baat Feed Interstitial on Swipe:
     * Tracks postsSwipedCount; triggers after swiping 6 posts ONLY if the 5-minute cooldown has passed.
     */
    @Synchronized
    fun recordDilKiBaatSwipeAndShouldShowInterstitial(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isOwnerAccountActive()) return false
        postsSwipedCount++
        val shouldShow = postsSwipedCount >= DIL_KI_BAAT_SWIPE_THRESHOLD && canShowInterstitial(nowMs)
        if (shouldShow) {
            postsSwipedCount = 0
            lastInterstitialShownAt = nowMs
        }
        return shouldShow
    }

    /**
     * Rule 3b — Dil Ki Baat Feed Interstitial after Publishing:
     * Shows immediately after publishing ONLY if the 5-minute cooldown has passed.
     */
    @Synchronized
    fun onDilKiBaatPublishedShouldShowInterstitial(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isOwnerAccountActive()) return false
        if (!canShowInterstitial(nowMs)) return false
        postsSwipedCount = 0
        lastInterstitialShownAt = nowMs
        return true
    }

    /**
     * Frequency-capped exit navigation helper respecting the 5-minute global interstitial cooldown.
     */
    @Synchronized
    fun shouldShowExitInterstitial(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (isOwnerAccountActive()) return false
        exitNavigationCounter++
        if (exitNavigationCounter % 4 != 0) return false
        if (!canShowInterstitial(nowMs)) return false
        lastInterstitialShownAt = nowMs
        return true
    }

    @Synchronized
    fun resetForTest() {
        lastInterstitialShownAt = 0L
        storiesViewedCount = 0
        postsSwipedCount = 0
        exitNavigationCounter = 0
    }
}
