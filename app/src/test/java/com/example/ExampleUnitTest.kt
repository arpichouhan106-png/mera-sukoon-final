package com.example

import com.example.data.CHAT_ICEBREAKERS
import com.example.data.CHAT_MOOD_OPTIONS
import com.example.data.CHAT_REACTION_EMOJIS
import com.example.data.ChatWallpaperTheme
import com.example.data.LISTENER_MOOD_TOPICS
import com.example.data.MIN_REWARD_WITHDRAWAL_RS
import com.example.data.OWNER_EMAIL
import com.example.data.PrivateMessage
import com.example.data.UserPublicProfile
import com.example.data.VOICE_MAX_BASE64_LEN
import com.example.data.VOICE_MAX_SECONDS
import com.example.data.formatChatClockTime
import com.example.data.formatChatDateLabel
import com.example.ui.ads.AdMobConfig
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class ExampleUnitTest {
    @Test
    fun listener_models_and_limits_are_valid() {
        assertEquals(25, VOICE_MAX_SECONDS)
        assertEquals(MIN_REWARD_WITHDRAWAL_RS, 51L)
        assertEquals(MIN_REWARD_WITHDRAWAL_RS, MIN_REWARD_WITHDRAWAL_RS)
        assertEquals(6, LISTENER_MOOD_TOPICS.size)

        val rated = UserPublicProfile(
            userId = "u1",
            ratingSum = 19L,
            ratingCount = 4L
        )
        assertEquals(4.75, rated.computedListenerRating(), 0.01)

        val owner = UserPublicProfile(userId = "o1", email = OWNER_EMAIL)
        assertTrue(owner.isOwnerAccount())
    }

    @Test
    fun private_chat_timestamps_dates_and_presets_are_valid() {
        assertEquals(6, CHAT_MOOD_OPTIONS.size)
        assertEquals(5, CHAT_ICEBREAKERS.size)
        assertEquals(5, CHAT_REACTION_EMOJIS.size)
        assertEquals(5, ChatWallpaperTheme.entries.size)
        assertEquals(ChatWallpaperTheme.STARRY_NIGHT, ChatWallpaperTheme.fromName("STARRY_NIGHT"))
        assertEquals(ChatWallpaperTheme.SUKOON_MINT, ChatWallpaperTheme.fromName("UNKNOWN_THEME"))

        val nowCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 18, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayMsgCal = Calendar.getInstance().apply {
            timeInMillis = nowCal.timeInMillis
            set(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.MINUTE, 15)
        }
        val yesterdayCal = Calendar.getInstance().apply {
            timeInMillis = nowCal.timeInMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }
        val olderCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 10, 9, 5, 0)
        }

        assertEquals("Today", formatChatDateLabel(todayMsgCal.timeInMillis, nowCal.timeInMillis))
        assertEquals("Yesterday", formatChatDateLabel(yesterdayCal.timeInMillis, nowCal.timeInMillis))
        assertEquals("10 Dec 2026", formatChatDateLabel(olderCal.timeInMillis, nowCal.timeInMillis))
        assertEquals("01:15 AM", formatChatClockTime(todayMsgCal.timeInMillis))

        val msg = PrivateMessage(
            id = "m1",
            timestamp = todayMsgCal.timeInMillis,
            isSeen = true,
            seenAt = nowCal.timeInMillis,
            reaction = "💓",
            messageType = "heartbeat"
        )
        assertEquals(todayMsgCal.timeInMillis, msg.effectiveTimestampMs())
        assertTrue(msg.isSeen)
    }

    @Test
    fun admob_test_ids_and_frequency_rules_are_valid() {
        AdMobConfig.resetForTest()
        assertEquals("ca-app-pub-3864474052773685~7236698355", AdMobConfig.APP_ID)
        assertEquals("ca-app-pub-3864474052773685/7615525193", AdMobConfig.BANNER_AD_UNIT_ID)
        assertEquals("ca-app-pub-3864474052773685/9487457178", AdMobConfig.INTERSTITIAL_AD_UNIT_ID)
        assertEquals("ca-app-pub-3864474052773685/8234260263", AdMobConfig.REWARDED_AD_UNIT_ID)
        assertEquals(300_000L, AdMobConfig.INTERSTITIAL_COOLDOWN_MS)

        val t0 = 1_000_000L
        // Story Rule 2: triggers on 8th viewed story, then enforces 5-min cooldown
        for (i in 1..7) {
            assertFalse(AdMobConfig.recordStoryViewedAndShouldShowInterstitial(t0 + i * 1_000L))
        }
        assertTrue(AdMobConfig.recordStoryViewedAndShouldShowInterstitial(t0 + 8_000L))
        assertEquals(0, AdMobConfig.storiesViewedCount)

        // Immediately blocked within 5-minute cooldown
        assertFalse(AdMobConfig.canShowInterstitial(t0 + 60_000L))
        assertFalse(AdMobConfig.onDilKiBaatPublishedShouldShowInterstitial(t0 + 60_000L))
        for (i in 1..6) {
            assertFalse(AdMobConfig.recordDilKiBaatSwipeAndShouldShowInterstitial(t0 + 60_000L + i))
        }

        // After 5 minutes (300,000 ms), 6th post swipe (or next swipe once >= 6) allows interstitial
        val afterCooldown = t0 + 8_000L + AdMobConfig.INTERSTITIAL_COOLDOWN_MS
        assertTrue(AdMobConfig.canShowInterstitial(afterCooldown))
        assertTrue(AdMobConfig.recordDilKiBaatSwipeAndShouldShowInterstitial(afterCooldown))

        // Post publish respects cooldown too
        assertFalse(AdMobConfig.onDilKiBaatPublishedShouldShowInterstitial(afterCooldown + 10_000L))
        assertTrue(
            AdMobConfig.onDilKiBaatPublishedShouldShowInterstitial(
                afterCooldown + AdMobConfig.INTERSTITIAL_COOLDOWN_MS
            )
        )
    }
}

