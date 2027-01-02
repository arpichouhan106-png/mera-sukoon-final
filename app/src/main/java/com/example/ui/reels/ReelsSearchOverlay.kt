package com.example.ui.reels

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DilKiBaatPost
import com.example.data.ReelItem
import com.example.data.UserPublicProfile
import com.example.ui.components.AvatarBadge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val MAX_SEARCH_RESULTS_PER_SECTION = 15
private val HASHTAG_EXTRACT_REGEX = Regex("""#[A-Za-z0-9_\u0900-\u097F]+""")

/**
 * Formats strictly a public `@username` handle without ever exposing a Gmail address
 * or flashing a user's private display name.
 */
private fun formatHandleOnly(profile: UserPublicProfile): String {
    val rawUnique = profile.uniqueId.trim()
    val rawUsername = profile.username.trim()
    val raw = when {
        rawUnique.startsWith("@") -> rawUnique
        rawUsername.isNotBlank() -> "@${rawUsername.removePrefix("@")}"
        rawUnique.isNotBlank() && !rawUnique.contains("@") -> rawUnique
        else -> ""
    }
    return if (raw.isBlank() || raw.contains("gmail", ignoreCase = true) || raw.contains(".com", ignoreCase = true)) {
        "@sukoon_user"
    } else {
        if (raw.startsWith("@") || raw.startsWith("#")) raw else "@$raw"
    }
}

private data class FilteredSearchState(
    val users: List<UserPublicProfile> = emptyList(),
    val hashtags: List<String> = emptyList(),
    val mediaEntries: List<ProfileGridEntry> = emptyList()
)

@Composable
fun ReelsSearchOverlay(
    reels: List<ReelItem>,
    posts: List<DilKiBaatPost>,
    currentUserId: String,
    followingIds: Set<String>,
    pendingFollowIds: Set<String>,
    cachedProfiles: Map<String, UserPublicProfile?>,
    remoteUserResults: List<UserPublicProfile>,
    isGuestMode: Boolean,
    onSearchUsersQuery: (String) -> Unit,
    onToggleFollowUser: (UserPublicProfile) -> Unit,
    onOpenCreatorProfile: (String) -> Unit,
    onSelectReel: (ReelItem) -> Unit,
    onRequireGoogleLogin: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onDismiss() }

    val strings = com.example.data.LocalAppStrings.current
    var query by remember { mutableStateOf("") }
    var selectedPostForViewer by remember { mutableStateOf<DilKiBaatPost?>(null) }
    var filteredState by remember { mutableStateOf(FilteredSearchState()) }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    // Build creator fallback pool from already-loaded reels & cached friend profiles
    val localUserPool = remember(cachedProfiles, reels, remoteUserResults) {
        val merged = LinkedHashMap<String, UserPublicProfile>()
        remoteUserResults.forEach { profile ->
            val uid = profile.userId.ifBlank { profile.id }
            if (uid.isNotBlank() && !profile.isOwnerAccount()) {
                merged[uid] = if (profile.userId.isBlank()) profile.copy(userId = uid) else profile
            }
        }
        cachedProfiles.forEach { (uid, profile) ->
            if (uid.isNotBlank() && profile != null && !profile.isOwnerAccount() && !merged.containsKey(uid)) {
                merged[uid] = if (profile.userId.isBlank()) profile.copy(userId = uid) else profile
            }
        }
        reels.forEach { reel ->
            val uid = reel.creatorId.trim()
            if (!reel.hideId && uid.isNotBlank() && !merged.containsKey(uid) && reel.creatorUniqueId.isNotBlank()) {
                merged[uid] = UserPublicProfile(
                    id = uid,
                    userId = uid,
                    uniqueId = reel.creatorUniqueId,
                    username = reel.creatorUniqueId.removePrefix("@"),
                    avatarIndex = reel.creatorAvatarIndex,
                    avatarBase64 = reel.creatorAvatarBase64
                )
            }
        }
        merged.values.toList()
    }

    // Request remote user search with 250ms debounce when query changes
    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            onSearchUsersQuery("")
            return@LaunchedEffect
        }
        delay(250L)
        onSearchUsersQuery(trimmed)
    }

    // Debounced off-main-thread filtering (Dispatchers.Default) capped at 15 per section
    LaunchedEffect(query, reels, posts, localUserPool, currentUserId, followingIds) {
        if (query.isNotBlank()) {
            delay(250L)
        }
        val snapshotQuery = query.trim()
        val computed = withContext(Dispatchers.Default) {
            val qLower = snapshotQuery.lowercase()
            val qClean = qLower.removePrefix("@").removePrefix("#").trim()

            // Filter users strictly by @username/handle (never match/expose Gmail)
            val matchedUsers = localUserPool
                .asSequence()
                .filter { user ->
                    val uid = user.userId.ifBlank { user.id }
                    uid.isNotBlank() && uid != currentUserId
                }
                .filter { user ->
                    if (qClean.isEmpty()) {
                        true
                    } else {
                        val handle = formatHandleOnly(user).lowercase()
                        handle.contains(qClean) ||
                            user.usernameLower.contains(qClean) ||
                            user.uniqueId.lowercase().contains(qClean)
                    }
                }
                .take(MAX_SEARCH_RESULTS_PER_SECTION)
                .toList()

            // Filter reels & posts preserving owner / follower-only private visibility rule
            val visibleReels = reels.filter { reel ->
                val isOwner = currentUserId.isNotBlank() && reel.creatorId == currentUserId
                val isFollowing = reel.creatorId in followingIds
                isReelVisibleOnProfile(reel, isOwner = isOwner, isFollowing = isFollowing)
            }
            val visiblePosts = posts.filter { post ->
                val isOwner = currentUserId.isNotBlank() && post.authorId == currentUserId
                val isFollowing = post.authorId in followingIds
                isPostVisibleOnProfile(post, isOwner = isOwner, isFollowing = isFollowing)
            }

            // Collect matching/trending hashtags from visible captions & reel hashtags
            val tagCounts = HashMap<String, Int>()
            visibleReels.forEach { reel ->
                reel.hashtags.forEach { rawTag ->
                    val norm = rawTag.trim().lowercase().let { if (it.startsWith("#")) it else "#$it" }
                    if (norm.length > 1) tagCounts[norm] = (tagCounts[norm] ?: 0) + 1
                }
                HASHTAG_EXTRACT_REGEX.findAll(reel.caption).forEach { m ->
                    val norm = m.value.lowercase()
                    if (norm.length > 1) tagCounts[norm] = (tagCounts[norm] ?: 0) + 1
                }
            }
            visiblePosts.forEach { post ->
                HASHTAG_EXTRACT_REGEX.findAll(post.caption).forEach { m ->
                    val norm = m.value.lowercase()
                    if (norm.length > 1) tagCounts[norm] = (tagCounts[norm] ?: 0) + 1
                }
            }
            val matchedTags = tagCounts.entries
                .asSequence()
                .filter { (tag, _) ->
                    qClean.isEmpty() || tag.contains(qClean)
                }
                .sortedByDescending { it.value }
                .map { it.key }
                .take(10)
                .toList()

            // Match media entries by hashtag or caption
            val matchingReels = visibleReels.filter { reel ->
                if (qClean.isEmpty()) {
                    true
                } else {
                    reel.caption.contains(qClean, ignoreCase = true) ||
                        reel.caption.contains(snapshotQuery, ignoreCase = true) ||
                        reel.hashtags.any { it.contains(qClean, ignoreCase = true) } ||
                        (!reel.hideId && reel.creatorUniqueId.contains(qClean, ignoreCase = true))
                }
            }
            val matchingPosts = visiblePosts.filter { post ->
                if (qClean.isEmpty()) {
                    true
                } else {
                    post.caption.contains(qClean, ignoreCase = true) ||
                        post.caption.contains(snapshotQuery, ignoreCase = true) ||
                        post.authorUsername.contains(qClean, ignoreCase = true)
                }
            }

            val combinedMedia = (
                matchingReels.map { ProfileGridEntry.ReelEntry(it) } +
                    matchingPosts.map { ProfileGridEntry.PostEntry(it) }
                )
                .sortedByDescending { it.createdAtMs }
                .take(MAX_SEARCH_RESULTS_PER_SECTION)

            FilteredSearchState(
                users = matchedUsers,
                hashtags = matchedTags,
                mediaEntries = combinedMedia
            )
        }
        filteredState = computed
    }

    selectedPostForViewer?.let { post ->
        ProfilePostViewerDialog(
            post = post,
            onDismiss = { selectedPostForViewer = null }
        )
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        modifier = modifier
            .fillMaxSize()
            .testTag("reels_search_overlay")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Single rounded search bar at the top with back arrow & auto-clear X button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = {
                        keyboardController?.hide()
                        onDismiss()
                    },
                    modifier = Modifier.testTag("reels_search_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Close search",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .padding(end = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 14.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = strings.searchPlaceholderFull,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onSurface
                                ),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        keyboardController?.hide()
                                        if (query.isNotBlank()) onSearchUsersQuery(query.trim())
                                    }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester)
                                    .testTag("reels_search_input")
                            )
                        }
                        if (query.isNotEmpty()) {
                            IconButton(
                                onClick = { query = "" },
                                modifier = Modifier.testTag("reels_search_clear_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                verticalArrangement = Arrangement.spacedBy(1.5.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("reels_search_results_list")
            ) {
                // Hashtag chips row
                if (filteredState.hashtags.isNotEmpty()) {
                    item(key = "search_hashtags_row", span = { GridItemSpan(3) }) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp, bottom = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = strings.hashtagsSectionLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                filteredState.hashtags.forEach { tag ->
                                    Surface(
                                        onClick = { query = tag },
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                        border = BorderStroke(
                                            1.dp,
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
                                        ),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("search_hashtag_chip_$tag")
                                    ) {
                                        Text(
                                            text = tag,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Users (@username ONLY — never flash Gmail displayName)
                if (filteredState.users.isNotEmpty()) {
                    item(key = "search_users_header", span = { GridItemSpan(3) }) {
                        Text(
                            text = strings.usersSectionLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)
                        )
                    }
                    items(
                        items = filteredState.users,
                        key = { "search_user_${it.userId.ifBlank { it.id }}" },
                        span = { GridItemSpan(3) },
                        contentType = { "search_user" }
                    ) { user ->
                        val uid = user.userId.ifBlank { user.id }
                        val handleText = formatHandleOnly(user)
                        val isFollowing = uid in followingIds
                        val isPending = uid in pendingFollowIds
                        val pillLabel = when {
                            isFollowing -> strings.followingLabel
                            isPending -> strings.requestedLabel
                            else -> strings.followLabel
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    keyboardController?.hide()
                                    onDismiss()
                                    onOpenCreatorProfile(uid)
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .testTag("search_user_row_$uid"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AvatarBadge(
                                avatarIndex = user.avatarIndex,
                                avatarBase64 = user.avatarBase64,
                                size = 44.dp,
                                showOnlineDot = false,
                                isVip = user.hasActiveVipFrame()
                            )
                            Text(
                                text = handleText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isFollowing || isPending) {
                                    MaterialTheme.colorScheme.surfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .height(34.dp)
                                    .clickable {
                                        if (isGuestMode) onRequireGoogleLogin()
                                        else onToggleFollowUser(user)
                                    }
                                    .testTag("search_user_follow_$uid")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = pillLabel,
                                        color = if (isFollowing || isPending) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onPrimary
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                    }
                }

                // Posts & Reels section header
                if (filteredState.mediaEntries.isNotEmpty()) {
                    item(key = "search_media_header", span = { GridItemSpan(3) }) {
                        Text(
                            text = strings.postsAndReelsLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp)
                        )
                    }
                    items(
                        items = filteredState.mediaEntries,
                        key = { "search_${it.key}" },
                        contentType = { entry -> if (entry is ProfileGridEntry.ReelEntry) "search_reel" else "search_post" }
                    ) { entry ->
                        when (entry) {
                            is ProfileGridEntry.ReelEntry -> ProfileReelGridTile(
                                reel = entry.reel,
                                isTallAspect = false,
                                onClick = {
                                    keyboardController?.hide()
                                    onDismiss()
                                    onSelectReel(entry.reel)
                                }
                            )
                            is ProfileGridEntry.PostEntry -> ProfilePostGridTile(
                                post = entry.post,
                                onClick = {
                                    keyboardController?.hide()
                                    selectedPostForViewer = entry.post
                                }
                            )
                        }
                    }
                }

                // Empty state when query yields no matches
                if (filteredState.users.isEmpty() && filteredState.hashtags.isEmpty() && filteredState.mediaEntries.isEmpty()) {
                    item(key = "search_empty_state", span = { GridItemSpan(3) }) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 48.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (query.isBlank()) {
                                    strings.emptySearchHint
                                } else {
                                    strings.noSearchResultsLabel
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}
