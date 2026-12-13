package com.example.ui.confessions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.DilKiBaatPost
import com.example.data.UiState
import com.example.ui.MeraSukoonViewModel
import com.example.ui.ads.BannerAdView
import com.example.ui.ads.RewardedVideoAdDialog

private val CONFESSION_CATEGORIES = listOf("Dil Ki Baat", "Shayari", "Sukoon", "Pyar", "Dost")

@Composable
fun DilKiBaatTab(
    viewModel: MeraSukoonViewModel,
    modifier: Modifier = Modifier
) {
    val confessionsState by viewModel.confessions.collectAsState()
    val privateInfoState by viewModel.myPrivateInfo.collectAsState()
    // Observe privateInfo so remainingDailyPostsAndStories recomposes immediately
    @Suppress("UNUSED_VARIABLE")
    val privData = (privateInfoState as? UiState.Success)?.data
    val remainingToday = viewModel.remainingDailyPostsAndStories()

    var showComposer by remember { mutableStateOf(false) }
    var confessionText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(CONFESSION_CATEGORIES.first()) }
    var rewardAdTitle by remember { mutableStateOf("") }
    var pendingRewardAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    if (pendingRewardAction != null) {
        RewardedVideoAdDialog(
            rewardTitle = rewardAdTitle,
            onRewardEarned = { pendingRewardAction?.invoke() },
            onDismiss = { pendingRewardAction = null }
        )
    }

    if (showComposer) {
        Dialog(onDismissRequest = { showComposer = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Dil Ki Baat Likhein ✨",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Aapka naam hamesha 'Ek Anjaan Saathi' dikhega",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        IconButton(onClick = { showComposer = false }) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CONFESSION_CATEGORIES.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat, fontSize = 12.sp) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = confessionText,
                        onValueChange = { if (it.length <= 600) confessionText = it },
                        placeholder = { Text("Bina kisi jhijhak ke apne dil ki baat yahan likhein...") },
                        minLines = 4,
                        maxLines = 7,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("confession_input")
                    )

                    Text(
                        text = "${confessionText.length}/600 • Aaj $remainingToday free post/story baaki hai",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline
                    )

                    Button(
                        onClick = {
                            viewModel.postConfession(
                                text = confessionText,
                                category = selectedCategory,
                                onNeedRewardAd = {
                                    rewardAdTitle = "Watch 1 Ad to Unlock +3 Extra Daily Posts / Stories"
                                    pendingRewardAction = { viewModel.unlockExtraDailyPostsReward() }
                                },
                                onPosted = {
                                    confessionText = ""
                                    showComposer = false
                                }
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("publish_confession_button")
                    ) {
                        Text("Anonymously Share Karein ✨", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Dil Ki Baat ✨",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "100% Anonymous Wall • Har post 'Ek Anjaan Saathi' ke naam se",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    if (remainingToday <= 0) {
                                        rewardAdTitle = "Watch 1 Ad to Unlock +3 Extra Daily Posts / Stories"
                                        pendingRewardAction = { viewModel.unlockExtraDailyPostsReward() }
                                    } else {
                                        showComposer = true
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_confession_composer_button")
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (remainingToday > 0) "Dil Ki Baat Likhein ($remainingToday left)" else "Unlock +3 Posts Free",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    rewardAdTitle = "Watch 1 Ad to Unlock +3 Extra Daily Posts / Stories"
                                    pendingRewardAction = { viewModel.unlockExtraDailyPostsReward() }
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("confession_bonus_ad_button")
                            ) {
                                Icon(Icons.Default.PlayCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("+3 Ad", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            when (val state = confessionsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        Text(
                            text = state.message,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(16.dp)
                        )
                    }
                }
                is UiState.Success -> {
                    if (state.data.isEmpty()) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("🕊️", fontSize = 34.sp)
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "Abhi koi Dil Ki Baat post nahi hai. Pehli anonymous baat share karke shuruwat karein!",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.outline,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    } else {
                        items(state.data, key = { it.id }) { post ->
                            ConfessionCard(
                                post = post,
                                currentUserId = viewModel.currentUserId,
                                isOwner = viewModel.isOwner,
                                onToggleReaction = { type -> viewModel.toggleConfessionReaction(post, type) },
                                onGoldHighlightClick = {
                                    rewardAdTitle = "Watch 1 Ad to Highlight Your Post in Gold for 2 Hours"
                                    pendingRewardAction = { viewModel.highlightConfessionGold(post.id) }
                                },
                                onDeleteClick = { viewModel.deleteConfession(post.id) }
                            )
                        }
                    }
                }
            }
        }

        BannerAdView()
    }
}

@Composable
private fun ConfessionCard(
    post: DilKiBaatPost,
    currentUserId: String,
    isOwner: Boolean,
    onToggleReaction: (String) -> Unit,
    onGoldHighlightClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val isGold = post.isGoldHighlighted()
    val isAuthor = post.authorId == currentUserId
    val canDelete = isAuthor || isOwner

    val goldBorder = if (isGold) {
        BorderStroke(
            width = 2.dp,
            brush = Brush.linearGradient(
                listOf(Color(0xFFFFD54F), Color(0xFFFFA000), Color(0xFFFFE082))
            )
        )
    } else {
        null
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        border = goldBorder,
        colors = CardDefaults.cardColors(
            containerColor = if (isGold) Color(0xFFFFF8E1).copy(alpha = 0.22f).let {
                MaterialTheme.colorScheme.surface
            } else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isGold) 4.dp else 1.5.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("confession_card_${post.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (isGold) {
                        Modifier.background(
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFFFFD54F).copy(alpha = 0.16f),
                                    Color(0xFFFFA000).copy(alpha = 0.08f)
                                )
                            )
                        )
                    } else Modifier
                )
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(
                                if (isGold) Color(0xFFFFB300).copy(alpha = 0.22f)
                                else MaterialTheme.colorScheme.secondaryContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(if (isGold) "🌟" else "🕊️", fontSize = 16.sp)
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = post.displayAlias.ifBlank { "Ek Anjaan Saathi" },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isGold) Color(0xFFD48806) else MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = post.category,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                    }
                }

                if (isGold) {
                    Surface(
                        color = Color(0xFFFFB300),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "✨ Gold Pin",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.Black
                        )
                    }
                }

                if (canDelete) {
                    IconButton(onClick = onDeleteClick) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete Confession",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = post.text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                lineHeight = 21.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReactionPill(
                        emoji = "❤️",
                        count = post.heartUserIds.size,
                        selected = currentUserId in post.heartUserIds,
                        onClick = { onToggleReaction("HEART") }
                    )
                    ReactionPill(
                        emoji = "🫂",
                        count = post.hugUserIds.size,
                        selected = currentUserId in post.hugUserIds,
                        onClick = { onToggleReaction("HUG") }
                    )
                    ReactionPill(
                        emoji = "✨",
                        count = post.sparkleUserIds.size,
                        selected = currentUserId in post.sparkleUserIds,
                        onClick = { onToggleReaction("SPARKLE") }
                    )
                }

                if (isAuthor && !isGold) {
                    TextButton(
                        onClick = onGoldHighlightClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("gold_highlight_button_${post.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Star,
                            contentDescription = null,
                            tint = Color(0xFFFFA000),
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Gold Pin (2h)",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFD48806)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReactionPill(
    emoji: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = emoji, fontSize = 13.sp)
            if (count > 0) {
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
