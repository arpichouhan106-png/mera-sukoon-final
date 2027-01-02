package com.example.ui.reels

import android.content.Intent
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.ModeComment
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PersonAddAlt1
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.example.data.CloudinaryMediaHelper
import com.example.data.ConnectionStatus
import com.example.data.DilKiBaatPost
import com.example.data.FriendProfileCache
import com.example.data.MediaActionsHelper
import com.example.data.REEL_STATUS_LIVE
import com.example.data.ReelItem
import com.example.data.SavedBookmarksStore
import com.example.data.UserPublicProfile
import com.example.data.formatFriendUsernameHandle
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.example.ui.components.AvatarBadge
import com.example.ui.components.SundayVipWinnerBadge

private const val PROFILE_IMAGE_TRANSFORM = "f_auto,q_auto:eco,w_540"
private const val CLOUDINARY_IMAGE_MARKER = "/image/upload/"
private val PROFILE_GRID_SPACING = 1.5.dp

/**
 * Rewrites a Cloudinary image URL to lightweight auto-format eco quality at 540px width
 * for crisp, fast-loading 3-column profile thumbnails.
 */
fun optimizeProfileImageUrl(rawUrl: String?): String {
    val url = rawUrl?.trim().orEmpty()
    if (url.isBlank()) return ""
    if (!url.contains("res.cloudinary.com", ignoreCase = true)) return url
    val idx = url.indexOf(CLOUDINARY_IMAGE_MARKER, ignoreCase = true)
    if (idx < 0) return url
    val prefix = url.substring(0, idx + CLOUDINARY_IMAGE_MARKER.length)
    val remainder = url.substring(idx + CLOUDINARY_IMAGE_MARKER.length)
    if (remainder.startsWith("$PROFILE_IMAGE_TRANSFORM/", ignoreCase = true)) return url
    return "$prefix$PROFILE_IMAGE_TRANSFORM/$remainder"
}

private val VIDEO_EXT_REGEX = Regex("""\.(mp4|mov|webm|m3u8)$""", RegexOption.IGNORE_CASE)
private val IMAGE_EXT_REGEX = Regex("""\.(jpg|jpeg|png|webp|gif)$""", RegexOption.IGNORE_CASE)
private val CLOUDINARY_VERSION_OR_TRANSFORM_REGEX = Regex("""^(v\d+|[^/]*,[^/]*|[a-z]{1,3}_[^/]+)$""", RegexOption.IGNORE_CASE)

private fun isVideoMediaUrl(url: String): Boolean {
    val clean = url.substringBefore('?').substringBefore('#').lowercase()
    return clean.contains("/video/upload/") ||
        clean.endsWith(".mp4") ||
        clean.endsWith(".mov") ||
        clean.endsWith(".webm") ||
        clean.endsWith(".m3u8")
}

private fun isImageMediaUrl(url: String): Boolean {
    val clean = url.substringBefore('?').substringBefore('#').lowercase()
    if (clean.contains("/video/upload/")) {
        return IMAGE_EXT_REGEX.containsMatchIn(clean)
    }
    return clean.contains("/image/upload/") || IMAGE_EXT_REGEX.containsMatchIn(clean)
}

/**
 * True when a DilKiBaatPost is actually a video/reel item (must live on Reels tab, not Posts tab).
 */
fun isVideoMediaPost(post: DilKiBaatPost): Boolean {
    if (post.mediaType.equals("video", ignoreCase = true)) return true
    if (!post.videoBase64.isNullOrBlank()) return true
    val rawUrl = post.mediaUrl?.trim().orEmpty()
    if (rawUrl.isNotBlank() && isVideoMediaUrl(rawUrl)) return true
    return false
}

/**
 * Derives an instant first-frame JPG poster from a video URL (`mediaUrl` / `videoUrl` / `url`):
 * rewrites `/video/upload/...` to `/video/upload/so_0,w_540,f_jpg,q_70/<public_id>.jpg`
 * (stripping transform/version segments while preserving folder prefixes so Cloudinary never 404s)
 * and replaces trailing `.mp4`, `.mov`, `.webm`, `.m3u8` with `.jpg`.
 */
fun deriveProfileReelPosterUrl(rawMediaUrl: String?): String {
    val raw = rawMediaUrl?.trim().orEmpty()
    if (raw.isBlank()) return ""
    val cleanNoQuery = raw.substringBefore('?').substringBefore('#')
    val marker = "/video/upload/"
    val markerIdx = cleanNoQuery.indexOf(marker, ignoreCase = true)
    if (markerIdx >= 0) {
        val prefix = cleanNoQuery.substring(0, markerIdx + marker.length)
        val remainder = cleanNoQuery.substring(markerIdx + marker.length)
        val segments = remainder.split('/').filter { it.isNotBlank() }.toMutableList()
        while (segments.size > 1 && CLOUDINARY_VERSION_OR_TRANSFORM_REGEX.matches(segments.first())) {
            segments.removeAt(0)
        }
        if (segments.isEmpty()) return ""
        val joined = segments.joinToString("/")
        val withJpgExt = when {
            VIDEO_EXT_REGEX.containsMatchIn(joined) -> VIDEO_EXT_REGEX.replace(joined, ".jpg")
            IMAGE_EXT_REGEX.containsMatchIn(joined) -> joined
            else -> "$joined.jpg"
        }
        return "$prefix${CloudinaryMediaHelper.INSTANT_POSTER_TRANSFORM}/$withJpgExt"
    }
    if (IMAGE_EXT_REGEX.containsMatchIn(cleanNoQuery)) {
        return optimizeProfileImageUrl(raw)
    }
    return ""
}

/**
 * Enforces the follower-based private visibility rule for posts on a profile:
 * - Public posts are visible to everyone.
 * - Private posts are visible only to the owner and approved/connected followers.
 */
fun isPostVisibleOnProfile(
    post: DilKiBaatPost,
    isOwner: Boolean,
    isFollowing: Boolean
): Boolean {
    if (!post.isMediaPost() || !post.isLive()) return false
    if (!post.isPrivateVisibility()) return true
    return isOwner || isFollowing
}

/**
 * Enforces the follower-based private visibility rule for reels on a profile.
 */
fun isReelVisibleOnProfile(
    reel: ReelItem,
    isOwner: Boolean,
    isFollowing: Boolean
): Boolean {
    if (reel.status != REEL_STATUS_LIVE) return false
    val isPrivate = reel.audience.equals("private", ignoreCase = true)
    if (!isPrivate) return true
    return isOwner || isFollowing
}

/**
 * Unified grid entry used by both the own Profile and other Creator Profile screens.
 */
sealed interface ProfileGridEntry {
    val key: String
    val createdAtMs: Long

    data class PostEntry(val post: DilKiBaatPost) : ProfileGridEntry {
        override val key: String get() = "post_${post.id}"
        override val createdAtMs: Long get() = post.createdAtMs
    }

    data class ReelEntry(val reel: ReelItem) : ProfileGridEntry {
        override val key: String get() = "reel_${reel.id}"
        override val createdAtMs: Long get() = reel.createdAtMs
    }
}

/**
 * Instagram-style top profile header:
 * - Left: 80.dp circular DP (optional bottom-right `+` badge for own profile DP update)
 * - Right: Display name above a clean 3-column horizontal stats row (`posts`, `followers`, `following`)
 * - Below: existing bio / handle / mood lines
 */
@Composable
fun ProfileInstagramHeader(
    displayName: String,
    handle: String,
    avatarIndex: Long,
    avatarBase64: String?,
    isVip: Boolean,
    isSundayVipWinner: Boolean = false,
    postsCount: Int,
    followersCount: Int,
    followingCount: Int,
    bioLines: List<String> = emptyList(),
    showDpAddBadge: Boolean = false,
    onDpClick: () -> Unit = {},
    onDpAddBadgeClick: () -> Unit = {},
    onFollowersClick: (() -> Unit)? = null,
    onFollowingClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Left: 80.dp circular DP with optional bottom-right '+' badge
            Box(
                modifier = Modifier.size(if (showDpAddBadge) 88.dp else 80.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .clickable(
                            role = Role.Image,
                            onClickLabel = "View profile photo",
                            onClick = onDpClick
                        )
                        .testTag("profile_dp_fullhd_button"),
                    contentAlignment = Alignment.Center
                ) {
                    AvatarBadge(
                        avatarIndex = avatarIndex,
                        avatarBase64 = avatarBase64,
                        size = 80.dp,
                        showOnlineDot = false,
                        isVip = isVip
                    )
                }

                if (showDpAddBadge) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .minimumInteractiveComponentSize()
                            .clickable(
                                role = Role.Button,
                                onClickLabel = "Update profile photo",
                                onClick = onDpAddBadgeClick
                            )
                            .testTag("profile_dp_update_badge"),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary)
                                .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Update profile photo",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }

            // Right: Display name above 3-column stats row
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = displayName.ifBlank { "Dost" },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("profile_display_name")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val headerStrings = com.example.data.LocalAppStrings.current
                    ProfileStatColumn(
                        count = postsCount,
                        label = headerStrings.postsCountLabel,
                        onClick = null,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("profile_stat_posts")
                    )
                    ProfileStatColumn(
                        count = followersCount,
                        label = headerStrings.followersCountLabel,
                        onClick = onFollowersClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_followers_card")
                    )
                    ProfileStatColumn(
                        count = followingCount,
                        label = headerStrings.followingCountLabel,
                        onClick = onFollowingClick,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("settings_following_card")
                    )
                }
            }
        }

        // Below header: existing bio / metadata lines
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            if (isSundayVipWinner) {
                SundayVipWinnerBadge(compact = true)
            }
            if (handle.isNotBlank()) {
                Text(
                    text = handle,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            bioLines.filter { it.isNotBlank() }.forEach { line ->
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ProfileStatColumn(
    count: Int,
    label: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val clickableMod = if (onClick != null) {
        modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = onClick)
    } else {
        modifier
    }
    Column(
        modifier = clickableMod.padding(vertical = 4.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Text(
            text = formatCompactReelCount(count.toLong()),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Action buttons row below bio:
 * - Own profile: [Edit profile] [Share profile] [+]
 * - Other user: [Follow / Following] [Message] [+]
 */
@Composable
fun ProfileActionButtonsRow(
    primaryLabel: String,
    secondaryLabel: String,
    isPrimaryFilled: Boolean,
    onPrimaryClick: () -> Unit,
    onSecondaryClick: () -> Unit,
    onTrailingIconClick: () -> Unit,
    primaryTestTag: String,
    secondaryTestTag: String,
    trailingTestTag: String,
    trailingContentDescription: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (isPrimaryFilled) {
            Button(
                onClick = onPrimaryClick,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag(primaryTestTag)
            ) {
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            FilledTonalButton(
                onClick = onPrimaryClick,
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurface
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag(primaryTestTag)
            ) {
                Text(
                    text = primaryLabel,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        FilledTonalButton(
            onClick = onSecondaryClick,
            shape = RoundedCornerShape(10.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag(secondaryTestTag)
        ) {
            Text(
                text = secondaryLabel,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }

        FilledTonalIconButton(
            onClick = onTrailingIconClick,
            shape = RoundedCornerShape(10.dp),
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .size(48.dp)
                .testTag(trailingTestTag)
        ) {
            Icon(
                imageVector = Icons.Rounded.PersonAddAlt1,
                contentDescription = trailingContentDescription,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Full-width icon-only tab bar switching between Grid (posts + reels) and Reels (reels only)
 * with an active bottom underline indicator.
 */
@Composable
fun ProfileIconTabBar(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
        Row(modifier = Modifier.fillMaxWidth()) {
            // Tab 0: Grid (posts + reels)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clickable(
                        role = Role.Tab,
                        onClickLabel = "Posts and Reels grid"
                    ) { onSelectTab(0) }
                    .testTag("profile_subtab_grid"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (selectedTab == 0) Icons.Rounded.GridOn else Icons.Outlined.GridOn,
                        contentDescription = "Posts and Reels",
                        tint = if (selectedTab == 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(
                            if (selectedTab == 0) MaterialTheme.colorScheme.onSurface else Color.Transparent
                        )
                )
            }

            // Tab 1: Reels only
            Column(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clickable(
                        role = Role.Tab,
                        onClickLabel = "Reels"
                    ) { onSelectTab(1) }
                    .testTag("profile_subtab_reels"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (selectedTab == 1) Icons.Rounded.Movie else Icons.Outlined.Movie,
                        contentDescription = "Reels",
                        tint = if (selectedTab == 1) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .background(
                            if (selectedTab == 1) MaterialTheme.colorScheme.onSurface else Color.Transparent
                        )
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f))
    }
}

/**
 * Full-bleed thumbnail tile used inside the 1.5.dp-spaced 3-column grid.
 * - Images: Coil AsyncImage with Cloudinary `f_auto,q_auto:eco,w_540` transform.
 * - Videos/Reels: instant Cloudinary JPG poster frame (`so_0,w_540,f_jpg,q_70/<public_id>.jpg`).
 * - Reels tab uses tall `3:4` cells; Grid tab uses clean `1:1` cells.
 * - Caption fallback is used ONLY when genuinely no media URL or Base64 exists.
 */
@Composable
fun ProfileReelGridTile(
    reel: ReelItem,
    isTallAspect: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryPoster = remember(reel.videoUrl, reel.thumbnailUrl) {
        deriveProfileReelPosterUrl(reel.videoUrl)
            .ifBlank { deriveProfileReelPosterUrl(reel.thumbnailUrl) }
            .ifBlank {
                if (reel.thumbnailUrl.isNotBlank() && isImageMediaUrl(reel.thumbnailUrl)) {
                    optimizeProfileImageUrl(reel.thumbnailUrl)
                } else {
                    ""
                }
            }
    }
    val fallbackPoster = remember(reel.thumbnailUrl, primaryPoster) {
        val rawThumb = reel.thumbnailUrl.trim()
        when {
            rawThumb.isBlank() -> ""
            !isImageMediaUrl(rawThumb) -> ""
            else -> {
                val normalized = optimizeProfileImageUrl(rawThumb)
                if (normalized != primaryPoster) normalized else ""
            }
        }
    }
    var activePosterModel by remember(reel.id, primaryPoster, fallbackPoster) {
        mutableStateOf(primaryPoster.ifBlank { fallbackPoster })
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(if (isTallAspect) 3f / 4f else 1f)
            .background(
                Brush.verticalGradient(listOf(Color(0xFF1A2A2F), Color(0xFF0B1418)))
            )
            .clickable(onClick = onClick)
            .testTag("reel_grid_thumb_${reel.id}")
    ) {
        if (activePosterModel.isNotBlank()) {
            AsyncImage(
                model = activePosterModel,
                contentDescription = reel.caption.ifBlank { "Reel thumbnail" },
                contentScale = ContentScale.Crop,
                onError = {
                    if (fallbackPoster.isNotBlank() && activePosterModel != fallbackPoster) {
                        activePosterModel = fallbackPoster
                    } else {
                        activePosterModel = ""
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
        } else if (reel.caption.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = reel.caption,
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.PlayCircleOutline,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.72f),
                modifier = Modifier
                    .size(32.dp)
                    .align(Alignment.Center)
            )
        }

        // Subtle reel play indicator at top-right on the unified Grid tab
        if (!isTallAspect) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Reel",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(18.dp)
            )
        } else if (reel.isAiGenerated) {
            Surface(
                shape = RoundedCornerShape(4.dp),
                color = Color(0xFF4A148C).copy(alpha = 0.9f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
            ) {
                Text(
                    text = "AI",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }

        // Bottom dark scrim + compact like/view badge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                )
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = formatCompactReelCount(reel.likesCount),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
fun ProfilePostGridTile(
    post: DilKiBaatPost,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isTallAspect: Boolean = false
) {
    val resolvedMediaUrl = remember(post.mediaUrl, post.mediaType) {
        val raw = post.mediaUrl?.trim().orEmpty()
        when {
            raw.isBlank() -> ""
            post.mediaType.equals("video", ignoreCase = true) || isVideoMediaUrl(raw) -> {
                deriveProfileReelPosterUrl(raw)
            }
            else -> optimizeProfileImageUrl(raw)
        }
    }
    val hasBase64Image = !post.imageBase64.isNullOrBlank()
    val isVideoPost = isVideoMediaPost(post)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(if (isTallAspect) 3f / 4f else 1f)
            .background(
                Brush.verticalGradient(listOf(Color(0xFF202A35), Color(0xFF101418)))
            )
            .clickable(onClick = onClick)
            .testTag("post_grid_thumb_${post.id}")
    ) {
        when {
            resolvedMediaUrl.isNotBlank() -> {
                AsyncImage(
                    model = resolvedMediaUrl,
                    contentDescription = post.caption.ifBlank { "Media Post" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            hasBase64Image -> {
                AsyncImage(
                    model = "data:image/jpeg;base64,${post.imageBase64}",
                    contentDescription = post.caption.ifBlank { "Media Post" },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = post.caption.ifBlank { "Media Post" },
                        color = Color.White,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        if (isVideoPost) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Video post",
                tint = Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(18.dp)
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .align(Alignment.BottomCenter)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
                )
        )
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Favorite,
                contentDescription = null,
                tint = Color(0xFFFF5E7E),
                modifier = Modifier.size(11.dp)
            )
            Text(
                text = formatCompactReelCount(post.likesCount),
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

/**
 * Full-screen post viewer dialog opened when tapping a post cell in a profile grid.
 */
@Composable
fun ProfilePostViewerDialog(
    post: DilKiBaatPost,
    currentUid: String = "",
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val effectiveUid = remember(currentUid) {
        currentUid.ifBlank { runCatching { FirebaseAuth.getInstance().currentUser?.uid }.getOrNull().orEmpty() }
    }
    val rawMediaUrl = post.mediaUrl?.trim().orEmpty()
    val isVideo = isVideoMediaPost(post)
    val isPrivate = remember(post.visibility) {
        MediaActionsHelper.isMediaItemPrivate(visibility = post.visibility, isPrivate = post.isPrivateVisibility())
    }

    val optimizedImageUrl = remember(rawMediaUrl, isVideo) {
        if (!isVideo && rawMediaUrl.isNotBlank()) MediaActionsHelper.optimizePostImageUrl1080(rawMediaUrl) else ""
    }
    val posterUrl = remember(rawMediaUrl, isVideo) {
        if (isVideo && rawMediaUrl.isNotBlank()) MediaActionsHelper.deriveVideoPosterUrl720(rawMediaUrl) else ""
    }
    val optimizedVideoUrl = remember(rawMediaUrl, isVideo) {
        if (isVideo && rawMediaUrl.isNotBlank()) CloudinaryMediaHelper.optimizeVideoUrl(rawMediaUrl) else ""
    }

    val cachedAuthor = remember(context, post.authorId) {
        FriendProfileCache.get(context, post.authorId)
    }
    val strictHandle = remember(post.authorUsername, cachedAuthor) {
        formatFriendUsernameHandle(post.authorUsername).takeIf { it.isNotBlank() }
            ?: formatFriendUsernameHandle(cachedAuthor?.username).takeIf { it.isNotBlank() }
            ?: "@user"
    }
    val rawAuthorDp = post.authorAvatarBase64?.takeIf { it.isNotBlank() }
        ?: cachedAuthor?.avatarBase64?.takeIf { it.isNotBlank() }
    val authorDpModel by produceState<Any?>(initialValue = null, key1 = rawAuthorDp) {
        val clean = rawAuthorDp?.trim().orEmpty()
        value = when {
            clean.isBlank() -> null
            clean.startsWith("http://", true) || clean.startsWith("https://", true) -> clean
            else -> withContext(Dispatchers.Default) {
                val payload = if (clean.contains(",")) clean.substringAfter(",") else clean
                runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull()?.takeIf { it.isNotEmpty() }
            }
        }
    }
    val base64ImageModel by produceState<ByteArray?>(initialValue = null, key1 = post.imageBase64) {
        val clean = post.imageBase64?.trim().orEmpty()
        value = if (clean.isBlank()) null else withContext(Dispatchers.Default) {
            val payload = if (clean.contains(",")) clean.substringAfter(",") else clean
            runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull()?.takeIf { it.isNotEmpty() }
        }
    }

    val bookmarkVersion by SavedBookmarksStore.version.collectAsState()
    val isSaved = remember(bookmarkVersion, effectiveUid, post.id) {
        SavedBookmarksStore.isSaved(context, effectiveUid, post.id)
    }
    var isLiked by remember(post.id, effectiveUid) {
        mutableStateOf(effectiveUid.isNotBlank() && effectiveUid in post.heartUserIds)
    }
    var likesCount by remember(post.id, post.heartUserIds) {
        mutableStateOf(post.likesCount)
    }
    var showMenu by remember { mutableStateOf(false) }
    var isDownloading by remember { mutableStateOf(false) }

    val triggerShare: () -> Unit = {
        MediaActionsHelper.shareMediaText(
            context = context,
            chooserTitle = "Share Post",
            caption = post.caption,
            mediaUrl = rawMediaUrl
        )
    }
    val triggerDownload: () -> Unit = {
        if (!isPrivate && !isDownloading) {
            isDownloading = true
            scope.launch {
                val res = MediaActionsHelper.downloadPublicMediaToGallery(
                    context = context,
                    mediaUrl = if (isVideo) optimizedVideoUrl.ifBlank { rawMediaUrl } else optimizedImageUrl.ifBlank { rawMediaUrl },
                    imageBase64 = if (isVideo) null else post.imageBase64,
                    isVideo = isVideo,
                    isPrivate = isPrivate,
                    filePrefix = if (isVideo) "MeraSukoon_Video" else "MeraSukoon_Post"
                )
                isDownloading = false
                res.onSuccess {
                    Toast.makeText(context, "Gallery mein save ho gaya!", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "Download failed.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    val triggerToggleLike: () -> Unit = {
        if (effectiveUid.isNotBlank()) {
            val nextLiked = !isLiked
            isLiked = nextLiked
            likesCount = (likesCount + if (nextLiked) 1L else -1L).coerceAtLeast(0L)
            runCatching {
                FirebaseFirestore.getInstance()
                    .collection("dil_ki_baat")
                    .document(post.id)
                    .update(
                        "heartUserIds",
                        if (nextLiked) FieldValue.arrayUnion(effectiveUid) else FieldValue.arrayRemove(effectiveUid)
                    )
            }
        }
    }
    val triggerToggleSave: () -> Unit = {
        val nowSaved = SavedBookmarksStore.toggleSaved(
            context = context,
            uid = effectiveUid,
            itemId = post.id,
            itemType = "post",
            mediaUrl = rawMediaUrl,
            caption = post.caption
        )
        Toast.makeText(
            context,
            if (nowSaved) "Saved!" else "Removed from saved.",
            Toast.LENGTH_SHORT
        ).show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("profile_posts_viewer")
        ) {
            // Top Bar: <- Posts
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("profile_post_viewer_close")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Posts",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                // Header Row: DP + @username ONLY + More (⋮)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
                    ) {
                        if (authorDpModel != null) {
                            AsyncImage(
                                model = authorDpModel,
                                contentDescription = strictHandle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = strictHandle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        IconButton(
                            onClick = { showMenu = true },
                            modifier = Modifier.testTag("post_viewer_more_menu")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Share") },
                                onClick = {
                                    showMenu = false
                                    triggerShare()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(if (isSaved) "Unsave" else "Save") },
                                onClick = {
                                    showMenu = false
                                    triggerToggleSave()
                                }
                            )
                            if (!isPrivate) {
                                DropdownMenuItem(
                                    text = { Text("Download") },
                                    onClick = {
                                        showMenu = false
                                        triggerDownload()
                                    }
                                )
                            }
                        }
                    }
                }

                // Full-width Media
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 560.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)),
                    contentAlignment = Alignment.Center
                ) {
                    if (isVideo && optimizedVideoUrl.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(4f / 5f)
                                .background(Color.Black)
                        ) {
                            if (posterUrl.isNotBlank()) {
                                AsyncImage(
                                    model = posterUrl,
                                    contentDescription = post.caption.ifBlank { "Video poster" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            val exoPlayer = remember(optimizedVideoUrl) {
                                ExoPlayer.Builder(context)
                                    .setLoadControl(CloudinaryMediaHelper.buildFastLoadControl())
                                    .build()
                                    .apply {
                                        repeatMode = Player.REPEAT_MODE_ONE
                                        setMediaItem(MediaItem.fromUri(optimizedVideoUrl))
                                        playWhenReady = true
                                        prepare()
                                    }
                            }
                            DisposableEffect(exoPlayer) {
                                onDispose { exoPlayer.release() }
                            }
                            AndroidView(
                                factory = { ctx ->
                                    PlayerView(ctx).apply {
                                        player = exoPlayer
                                        useController = true
                                    }
                                },
                                update = { view -> view.player = exoPlayer },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    } else if (optimizedImageUrl.isNotBlank()) {
                        AsyncImage(
                            model = optimizedImageUrl,
                            contentDescription = post.caption.ifBlank { "Post image" },
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 240.dp, max = 560.dp)
                        )
                    } else if (base64ImageModel != null) {
                        AsyncImage(
                            model = base64ImageModel,
                            contentDescription = post.caption.ifBlank { "Post image" },
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 240.dp, max = 560.dp)
                        )
                    } else {
                        Text(
                            text = post.caption.ifBlank { "Media Post" },
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(28.dp)
                        )
                    }
                }

                // Action Row: Like, Comment, Share, Download (public only), Save bookmark
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = triggerToggleLike,
                        modifier = Modifier.testTag("post_viewer_like_button")
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isLiked) "Unlike" else "Like",
                            tint = if (isLiked) Color(0xFFFF4068) else MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(
                        onClick = {
                            Toast.makeText(context, "Comments coming soon.", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("post_viewer_comment_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ModeComment,
                            contentDescription = "Comment",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(
                        onClick = triggerShare,
                        modifier = Modifier.testTag("post_viewer_share_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Share,
                            contentDescription = "Share",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    if (!isPrivate) {
                        IconButton(
                            onClick = triggerDownload,
                            enabled = !isDownloading,
                            modifier = Modifier.testTag("post_viewer_download_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileDownload,
                                contentDescription = "Download",
                                tint = if (isDownloading) MaterialTheme.colorScheme.outline
                                else MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    IconButton(
                        onClick = triggerToggleSave,
                        modifier = Modifier.testTag("post_viewer_save_button")
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Rounded.Bookmark else Icons.Outlined.BookmarkBorder,
                            contentDescription = if (isSaved) "Remove bookmark" else "Save",
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }

                // Likes, Caption, Relative Timestamp
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (likesCount == 1L) "1 like" else "$likesCount likes",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        softWrap = false
                    )
                    if (post.caption.isNotBlank()) {
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                                    append(strictHandle)
                                }
                                append("  ")
                                append(post.caption)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = MediaActionsHelper.formatRelativeTimestamp(post.createdAtMs),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

/**
 * Reusable Creator Reels Profile section kept for standalone callers.
 * Uses the unified icon-only Grid/Reels tabs and 1.5.dp 3-column thumbnail layout.
 */
@Composable
fun CreatorReelsProfileSection(
    reels: List<ReelItem>,
    mediaPosts: List<DilKiBaatPost> = emptyList(),
    showUploadCta: Boolean = false,
    isOwner: Boolean = showUploadCta,
    isFollowing: Boolean = false,
    onOpenUpload: () -> Unit = {},
    onReelClick: (ReelItem) -> Unit,
    onPostClick: (DilKiBaatPost) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Posts only, 1: Reels/Videos only

    val visibleReels = remember(reels, isOwner, isFollowing) {
        reels.filter { isReelVisibleOnProfile(it, isOwner, isFollowing) }
            .sortedByDescending { it.createdAtMs }
    }
    val visiblePosts = remember(mediaPosts, isOwner, isFollowing) {
        mediaPosts.filter { isPostVisibleOnProfile(it, isOwner, isFollowing) }
            .sortedByDescending { it.createdAtMs }
    }
    val nonReelPosts = remember(visiblePosts) {
        visiblePosts.filterNot { isVideoMediaPost(it) }
    }
    val videoReelEntries = remember(visiblePosts, visibleReels) {
        (visibleReels.map { ProfileGridEntry.ReelEntry(it) } +
            visiblePosts.filter { isVideoMediaPost(it) }.map { ProfileGridEntry.PostEntry(it) })
            .sortedByDescending { it.createdAtMs }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("creator_reels_profile_section")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (showUploadCta) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VideoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = com.example.data.LocalAppStrings.current.postsAndReelsLabel,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    FilledTonalButton(
                        onClick = onOpenUpload,
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("profile_upload_reel_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Upload", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            ProfileIconTabBar(selectedTab = selectedTab, onSelectTab = { selectedTab = it })

            if (selectedTab == 0) {
                if (nonReelPosts.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Abhi koi post nahi hai.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    val rows = remember(nonReelPosts) { nonReelPosts.chunked(3) }
                    Column(verticalArrangement = Arrangement.spacedBy(PROFILE_GRID_SPACING)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(PROFILE_GRID_SPACING)
                            ) {
                                rowItems.forEach { post ->
                                    ProfilePostGridTile(
                                        post = post,
                                        onClick = { onPostClick(post) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            } else {
                if (videoReelEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "Abhi koi live Reel nahi hai.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    val rows = remember(videoReelEntries) { videoReelEntries.chunked(3) }
                    Column(verticalArrangement = Arrangement.spacedBy(PROFILE_GRID_SPACING)) {
                        rows.forEach { rowItems ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(PROFILE_GRID_SPACING)
                            ) {
                                rowItems.forEach { entry ->
                                    when (entry) {
                                        is ProfileGridEntry.ReelEntry -> ProfileReelGridTile(
                                            reel = entry.reel,
                                            isTallAspect = true,
                                            onClick = { onReelClick(entry.reel) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        is ProfileGridEntry.PostEntry -> ProfilePostGridTile(
                                            post = entry.post,
                                            onClick = { onPostClick(entry.post) },
                                            isTallAspect = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                repeat(3 - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Other user's Instagram-style Profile Screen:
 * - Top header (`80.dp` DP, display name, `posts / followers / following`, bio)
 * - Action row (`Follow` / `Following`, `Message`, compact share icon)
 * - NO Listener Mode & Earnings card
 * - Icon-only tabs + `1.5.dp` 3-column `LazyVerticalGrid` respecting follower-only private visibility
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatorProfileScreen(
    creatorId: String,
    creatorProfile: UserPublicProfile?,
    creatorLiveReels: List<ReelItem>,
    creatorMediaPosts: List<DilKiBaatPost> = emptyList(),
    isSelf: Boolean,
    connectionStatus: ConnectionStatus = ConnectionStatus.NONE,
    followersCount: Int = 0,
    followingCount: Int = 0,
    onToggleFollow: () -> Unit = {},
    onMessageUser: () -> Unit = {},
    onEditProfile: () -> Unit = {},
    onOpenReelPlayer: (ReelItem) -> Unit,
    onOpenUpload: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0: Posts only, 1: Reels/Videos only
    var selectedPostForViewer by remember { mutableStateOf<DilKiBaatPost?>(null) }

    val isFollowing = connectionStatus == ConnectionStatus.ACCEPTED

    val publicNonAnonReel = creatorLiveReels.firstOrNull { !it.hideId }
    val fallbackName = creatorProfile?.publicDisplayName()
        ?: publicNonAnonReel?.creatorName?.ifBlank { "Creator" }
        ?: "Creator"
    val fallbackHandle = creatorProfile?.uniqueId
        ?: publicNonAnonReel?.creatorUniqueId.orEmpty()
    val fallbackAvatarIdx = creatorProfile?.avatarIndex
        ?: publicNonAnonReel?.creatorAvatarIndex
        ?: 0L
    val fallbackAvatarB64 = creatorProfile?.avatarBase64
        ?: publicNonAnonReel?.creatorAvatarBase64

    val visibleReels = remember(creatorLiveReels, isSelf, isFollowing) {
        creatorLiveReels
            .filter {
                (isSelf || !it.hideId) &&
                    isReelVisibleOnProfile(it, isOwner = isSelf, isFollowing = isFollowing)
            }
            .sortedByDescending { it.createdAtMs }
    }
    val visiblePosts = remember(creatorMediaPosts, isSelf, isFollowing) {
        creatorMediaPosts
            .filter { isPostVisibleOnProfile(it, isOwner = isSelf, isFollowing = isFollowing) }
            .sortedByDescending { it.createdAtMs }
    }
    val nonReelPosts = remember(visiblePosts) {
        visiblePosts.filterNot { isVideoMediaPost(it) }
    }
    val videoReelEntries = remember(visiblePosts, visibleReels) {
        (visibleReels.map { ProfileGridEntry.ReelEntry(it) } +
            visiblePosts.filter { isVideoMediaPost(it) }.map { ProfileGridEntry.PostEntry(it) })
            .sortedByDescending { it.createdAtMs }
    }
    val totalVisiblePostsCount = visiblePosts.size + visibleReels.size

    val bioLines = remember(creatorProfile?.liveMood) {
        listOfNotNull(creatorProfile?.liveMood?.takeIf { it.isNotBlank() })
    }

    val shareProfile: () -> Unit = {
        val handleText = fallbackHandle.ifBlank { fallbackName }
        val shareText = "Mera Sukoon par $fallbackName ($handleText) ki profile dekhein! ✨"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        context.startActivity(Intent.createChooser(intent, "Share profile"))
    }

    selectedPostForViewer?.let { post ->
        ProfilePostViewerDialog(
            post = post,
            onDismiss = { selectedPostForViewer = null }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = fallbackHandle.ifBlank { fallbackName },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("creator_profile_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = shareProfile,
                        modifier = Modifier.testTag("creator_profile_share_action")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share profile")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(PROFILE_GRID_SPACING),
                verticalArrangement = Arrangement.spacedBy(PROFILE_GRID_SPACING),
                contentPadding = PaddingValues(bottom = 28.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .navigationBarsPadding()
                    .testTag("creator_profile_grid")
            ) {
                // Header
                item(key = "creator_header", span = { GridItemSpan(3) }) {
                    ProfileInstagramHeader(
                        displayName = fallbackName,
                        handle = fallbackHandle,
                        avatarIndex = fallbackAvatarIdx,
                        avatarBase64 = fallbackAvatarB64,
                        isVip = creatorProfile?.hasActiveVipFrame() == true,
                        isSundayVipWinner = creatorProfile?.isSundayVipWinner == true,
                        postsCount = totalVisiblePostsCount,
                        followersCount = followersCount,
                        followingCount = followingCount,
                        bioLines = bioLines,
                        showDpAddBadge = isSelf,
                        onDpAddBadgeClick = onEditProfile
                    )
                }

                // Action buttons row
                item(key = "creator_actions", span = { GridItemSpan(3) }) {
                    Spacer(modifier = Modifier.height(2.dp))
                    val actionStrings = com.example.data.LocalAppStrings.current
                    if (isSelf) {
                        ProfileActionButtonsRow(
                            primaryLabel = actionStrings.editProfileLabel,
                            secondaryLabel = actionStrings.shareProfileLabel,
                            isPrimaryFilled = false,
                            onPrimaryClick = onEditProfile,
                            onSecondaryClick = shareProfile,
                            onTrailingIconClick = shareProfile,
                            primaryTestTag = "creator_edit_profile_button",
                            secondaryTestTag = "creator_share_profile_button",
                            trailingTestTag = "creator_add_friend_button",
                            trailingContentDescription = actionStrings.shareProfileLabel
                        )
                    } else {
                        val followLabel = when (connectionStatus) {
                            ConnectionStatus.ACCEPTED -> actionStrings.followingLabel
                            ConnectionStatus.PENDING_SENT -> actionStrings.requestedLabel
                            ConnectionStatus.PENDING_RECEIVED -> "Accept"
                            ConnectionStatus.NONE -> actionStrings.followLabel
                        }
                        ProfileActionButtonsRow(
                            primaryLabel = followLabel,
                            secondaryLabel = actionStrings.messageLabel,
                            isPrimaryFilled = connectionStatus == ConnectionStatus.NONE || connectionStatus == ConnectionStatus.PENDING_RECEIVED,
                            onPrimaryClick = onToggleFollow,
                            onSecondaryClick = onMessageUser,
                            onTrailingIconClick = shareProfile,
                            primaryTestTag = "creator_follow_button",
                            secondaryTestTag = "creator_message_button",
                            trailingTestTag = "creator_add_friend_button",
                            trailingContentDescription = "Share profile"
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Icon-only tab bar
                item(key = "creator_tabs", span = { GridItemSpan(3) }) {
                    ProfileIconTabBar(
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it }
                    )
                }

                // Grid items: Tab 0 = Posts only, Tab 1 = Reels/Videos only
                if (selectedTab == 0) {
                    if (nonReelPosts.isEmpty()) {
                        item(key = "creator_empty_grid", span = { GridItemSpan(3) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp, horizontal = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = com.example.data.LocalAppStrings.current.emptyPostsAndReelsLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    } else {
                        items(
                            items = nonReelPosts,
                            key = { "creator_post_${it.id}" },
                            contentType = { "post" }
                        ) { post ->
                            ProfilePostGridTile(
                                post = post,
                                onClick = { selectedPostForViewer = post }
                            )
                        }
                    }
                } else {
                    if (videoReelEntries.isEmpty()) {
                        item(key = "creator_empty_reels", span = { GridItemSpan(3) }) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp, horizontal = 24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    val emptyStrings = com.example.data.LocalAppStrings.current
                                    Text(
                                        text = emptyStrings.emptyReelsLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    if (isSelf) {
                                        FilledTonalButton(
                                            onClick = onOpenUpload,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(emptyStrings.uploadReelLabel, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(
                            items = videoReelEntries,
                            key = { "reels_tab_${it.key}" },
                            contentType = { entry -> if (entry is ProfileGridEntry.ReelEntry) "reel_tall" else "video_post" }
                        ) { entry ->
                            when (entry) {
                                is ProfileGridEntry.ReelEntry -> ProfileReelGridTile(
                                    reel = entry.reel,
                                    isTallAspect = true,
                                    onClick = { onOpenReelPlayer(entry.reel) }
                                )
                                is ProfileGridEntry.PostEntry -> ProfilePostGridTile(
                                    post = entry.post,
                                    isTallAspect = true,
                                    onClick = { selectedPostForViewer = entry.post }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
