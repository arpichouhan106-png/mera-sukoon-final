package com.example.ui.ads

import android.content.Context
import android.util.Log
import com.google.android.gms.ads.MobileAds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Centralized Google AdMob configuration for Mera Sukoon.
 * Currently configured with Google's official Android Test Ad IDs for safe pre-release testing.
 * To switch to live production ads later, replace the 4 constant IDs below.
 */
object AdMobConfig {
    const val APP_ID = "ca-app-pub-3940256099942544~3347511713"
    const val BANNER_AD_UNIT_ID = "ca-app-pub-3940256099942544/6300978111"
    const val INTERSTITIAL_AD_UNIT_ID = "ca-app-pub-3940256099942544/1033173712"
    const val REWARDED_AD_UNIT_ID = "ca-app-pub-3940256099942544/5224354917"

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

    /**
     * Returns true if no interstitial has been shown yet or >= 5 minutes (300,000 ms) have elapsed.
     */
    @Synchronized
    fun canShowInterstitial(nowMs: Long = System.currentTimeMillis()): Boolean {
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
