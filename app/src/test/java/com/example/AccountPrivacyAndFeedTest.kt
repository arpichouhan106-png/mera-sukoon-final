package com.example

import com.example.data.DilKiBaatPost
import com.example.data.UserPublicProfile
import com.example.data.canViewDilKiBaatFeedPost
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountPrivacyAndFeedTest {

    @Test
    fun userPublicProfileDefaultsToPublicAccount() {
        val profile = UserPublicProfile(userId = "u1", nickname = "Aarav")
        assertFalse(profile.isPrivateAccount)
    }

    @Test
    fun writtenDilKiBaatAlwaysVisibleRegardlessOfPrivacyOrFollowerStatus() {
        val written = DilKiBaatPost(
            id = "p1",
            authorId = "author_private",
            postType = "dil_ki_baat",
            visibility = "private",
            text = "Dil ki baat hamesha Anjaan Dost ke roop me visible hai."
        )
        assertTrue(written.isWrittenDilKiBaat())
        assertFalse(written.isMediaPost())
        assertTrue(canViewDilKiBaatFeedPost(written, currentUserId = "stranger", acceptedFollowerIds = emptySet()))
    }

    @Test
    fun legacyPostWithoutPostTypeDefaultsToWrittenPublicDilKiBaat() {
        val legacy = DilKiBaatPost(id = "legacy1", authorId = "a1", text = "Old post")
        assertTrue(legacy.isWrittenDilKiBaat())
        assertFalse(legacy.isPrivateVisibility())
        assertTrue(canViewDilKiBaatFeedPost(legacy, currentUserId = "other", acceptedFollowerIds = emptySet()))
    }

    @Test
    fun publicMediaPostVisibleToAllSignedInUsers() {
        val pubMedia = DilKiBaatPost(
            id = "m_pub",
            authorId = "creator",
            postType = "media_post",
            visibility = "public",
            mediaType = "PHOTO",
            text = "Public snapshot"
        )
        assertTrue(pubMedia.isMediaPost())
        assertFalse(pubMedia.isPrivateVisibility())
        assertTrue(canViewDilKiBaatFeedPost(pubMedia, currentUserId = "stranger", acceptedFollowerIds = emptySet()))
    }

    @Test
    fun privateMediaPostVisibleOnlyToOwnerAndAcceptedFollowers() {
        val privMedia = DilKiBaatPost(
            id = "m_priv",
            authorId = "creator",
            postType = "media_post",
            visibility = "private",
            mediaType = "PHOTO",
            text = "Private snapshot"
        )
        assertTrue(privMedia.isMediaPost())
        assertTrue(privMedia.isPrivateVisibility())

        // Owner sees it
        assertTrue(canViewDilKiBaatFeedPost(privMedia, currentUserId = "creator", acceptedFollowerIds = emptySet()))
        // Accepted follower sees it
        assertTrue(canViewDilKiBaatFeedPost(privMedia, currentUserId = "follower_1", acceptedFollowerIds = setOf("creator")))
        // Stranger does NOT see it
        assertFalse(canViewDilKiBaatFeedPost(privMedia, currentUserId = "stranger", acceptedFollowerIds = emptySet()))
        // Blank user does NOT see it
        assertFalse(canViewDilKiBaatFeedPost(privMedia, currentUserId = "", acceptedFollowerIds = setOf("creator")))
    }
}
