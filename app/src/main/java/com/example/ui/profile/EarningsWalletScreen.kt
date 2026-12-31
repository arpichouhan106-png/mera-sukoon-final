package com.example.ui.profile

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.HeadsetMic
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.DilKiBaatPost
import com.example.data.LiveSettings
import com.example.data.RewardClaim
import com.example.data.RewardsConfig
import com.example.data.UserPublicProfile
import com.example.ui.components.GuestGoogleGateDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EarningsWalletScreen(
    profile: UserPublicProfile?,
    isGuestMode: Boolean,
    myDilKiBaatPosts: List<DilKiBaatPost>,
    likeGameCoins: Long,
    paidTalkMinutes: Long,
    estimatedRewardBalanceDouble: Double,
    rewardsConfig: RewardsConfig,
    liveSettings: LiveSettings = LiveSettings(),
    myRewardClaims: List<RewardClaim>,
    onSaveUpiId: (String) -> Unit,
    onWithdrawToUpi: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var showGuestGoogleDialog by remember { mutableStateOf(false) }
    var showHindiRulesDialog by remember { mutableStateOf(false) }

    val rating = profile?.computedListenerRating() ?: 0.0
    val ratingCount = profile?.ratingCount ?: 0L
    val likeGoal = rewardsConfig.likeGoalPerPost.coerceAtLeast(1L)
    val minWithdrawal = rewardsConfig.minWithdrawalRs.coerceAtLeast(1L)

    var upiInput by remember(profile?.upiId) { mutableStateOf(profile?.upiId.orEmpty()) }
    LaunchedEffect(profile?.upiId) {
        val saved = profile?.upiId.orEmpty()
        if (saved.isNotBlank() && upiInput.isBlank()) {
            upiInput = saved
        }
    }

    val savedUpi = profile?.upiId.orEmpty().trim()
    val effectiveUpi = upiInput.trim().ifBlank { savedUpi }
    val ratingText = if (ratingCount > 0L) {
        "${String.format(Locale.US, "%.1f", rating)} ★"
    } else {
        "New ★"
    }

    val formattedBalance = remember(estimatedRewardBalanceDouble) {
        if (estimatedRewardBalanceDouble % 1.0 < 0.005) {
            "₹${estimatedRewardBalanceDouble.toLong()}"
        } else {
            "₹${String.format(Locale.US, "%.2f", estimatedRewardBalanceDouble)}"
        }
    }

    val claimablePostCount = remember(myDilKiBaatPosts, likeGoal) {
        myDilKiBaatPosts.count { !it.rewardClaimed && it.heartUserIds.size.toLong() >= likeGoal }
    }
    val hasQualityEligibility = (ratingCount > 0L && rating >= 4.0) || claimablePostCount > 0
    val hasMinBalance = estimatedRewardBalanceDouble + 1e-6 >= minWithdrawal.toDouble()
    val hasValidUpi = effectiveUpi.contains("@") && effectiveUpi.length >= 3
    val isWithdrawalsEnabled = liveSettings.isRewardsClaimEnabled
    val canWithdraw = !isGuestMode && hasMinBalance && hasQualityEligibility && hasValidUpi && isWithdrawalsEnabled

    val balanceProgress by animateFloatAsState(
        targetValue = (estimatedRewardBalanceDouble.toFloat() / minWithdrawal.toFloat()).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 550),
        label = "balance_progress"
    )

    if (showGuestGoogleDialog) {
        GuestGoogleGateDialog(
            onDismiss = { showGuestGoogleDialog = false }
        )
    }

    if (showHindiRulesDialog) {
        HindiRulesDialog(
            liveSettings = liveSettings,
            isFoundingVip = profile?.isFoundingVip == true,
            onDismiss = { showHindiRulesDialog = false }
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("earnings_wallet_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Earnings & UPI Wallet 💰",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Listener Stats & Like Game Coins",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .testTag("earnings_wallet_screen_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Prominent top Hindi Rules button
                item(key = "hindi_rules_button") {
                    Surface(
                        onClick = { showHindiRulesDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_hindi_rules_button")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Gavel,
                                    contentDescription = "Rules",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "📜 नियम व शर्तें (कैसे और कितना पैसा मिलेगा?)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }

                // Founding 50 VIP Perk Banner (250 Likes = ₹51 easy target)
                if (profile?.isFoundingVip == true) {
                    item(key = "founding_vip_perk_banner") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFFFFF3C4),
                            border = BorderStroke(1.5.dp, Color(0xFFD4AF37)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("wallet_founding_vip_perk_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("👑", fontSize = 24.sp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Founding 50 VIP Perk Active!",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF4A3000)
                                    )
                                    Text(
                                        text = "Sirf $likeGoal Likes = ₹${rewardsConfig.postRewardRs.toLong()} (Normal: ${liveSettings.postLikeTarget} Likes) • Sunday Lucky Draw Eligible 🏆",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF6B4700)
                                    )
                                }
                            }
                        }
                    }
                }

                // 3 Clean Stat Cards (Listener Rating, Talking Minutes, Like Game Coins)
                item(key = "stats_row") {
                    val highestSinglePostLikes = remember(myDilKiBaatPosts) {
                        myDilKiBaatPosts.maxOfOrNull { it.heartUserIds.size } ?: 0
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        WalletStatCard(
                            icon = Icons.Default.Star,
                            iconTint = Color(0xFFFFB300),
                            label = "Listener Rating",
                            value = ratingText,
                            sub = if (ratingCount > 0L) "$ratingCount ratings" else "No ratings yet",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stat_listener_rating")
                        )
                        WalletStatCard(
                            icon = Icons.Default.Schedule,
                            iconTint = MaterialTheme.colorScheme.primary,
                            label = "Talking Minutes",
                            value = "$paidTalkMinutes Min",
                            sub = "",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stat_talking_minutes")
                        )
                        WalletStatCard(
                            icon = Icons.Default.EmojiEvents,
                            iconTint = Color(0xFFE65100),
                            label = "Like Game Coins",
                            value = "Top Post: $highestSinglePostLikes / $likeGoal",
                            sub = if (profile?.isFoundingVip == true) "👑 VIP Target" else "",
                            modifier = Modifier
                                .weight(1f)
                                .testTag("stat_like_game_coins")
                        )
                    }
                }

                // Live Per-Post Progress List
                item(key = "per_post_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Dil Ki Baat Post Progress",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Target: $likeGoal 🪙",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (myDilKiBaatPosts.isEmpty()) {
                    item(key = "posts_empty") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Abhi aapki koi Dil Ki Baat post nahi hai. Post daalein aur $likeGoal Likes par ₹${rewardsConfig.postRewardRs.toLong()} jeetein!",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    items(
                        items = myDilKiBaatPosts,
                        key = { "progress_${it.id}" },
                        contentType = { "post_coin_progress" }
                    ) { post ->
                        PostCoinProgressCard(post = post, likeGoal = likeGoal, rewardRs = rewardsConfig.postRewardRs.toLong())
                    }
                }

                // Reward Balance & UPI Payout Box
                item(key = "balance_and_upi_card") {
                    Card(
                        shape = RoundedCornerShape(22.dp),
                        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("wallet_hero_balance_card")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.linearGradient(
                                            listOf(
                                                MaterialTheme.colorScheme.primary,
                                                MaterialTheme.colorScheme.tertiary
                                            )
                                        )
                                    )
                                    .padding(18.dp)
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = Color.White.copy(alpha = 0.18f),
                                                modifier = Modifier.size(34.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Default.AccountBalanceWallet,
                                                        contentDescription = "Wallet",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "💰 Total Reward Balance",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (canWithdraw) Color(0xFF00E676).copy(alpha = 0.25f)
                                            else Color.White.copy(alpha = 0.18f)
                                        ) {
                                            Text(
                                                text = if (hasMinBalance && hasQualityEligibility) "Ready ✓" else "Min ₹$minWithdrawal",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color.White,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = formattedBalance,
                                        fontSize = 36.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color.White
                                    )

                                    LinearProgressIndicator(
                                        progress = { balanceProgress },
                                        color = Color(0xFFFFD54F),
                                        trackColor = Color.White.copy(alpha = 0.24f),
                                        strokeCap = StrokeCap.Round,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                    )
                                }
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "UPI Payout ID",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (savedUpi.isNotBlank()) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = "Saved",
                                                tint = Color(0xFF0E7C61),
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Saved",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF0E7C61)
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = upiInput,
                                        onValueChange = { upiInput = it },
                                        label = { Text("name@okaxis") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("upi_id_input")
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            if (isGuestMode) showGuestGoogleDialog = true
                                            else onSaveUpiId(upiInput)
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(56.dp)
                                            .testTag("save_upi_button")
                                    ) {
                                        Text("Save UPI", fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (!isWithdrawalsEnabled) {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "⚠️ UPI Withdrawals are temporarily paused by Admin. Please check back soon.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }

                                Button(
                                    onClick = {
                                        if (isGuestMode) showGuestGoogleDialog = true
                                        else onWithdrawToUpi(effectiveUpi)
                                    },
                                    enabled = canWithdraw,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                        .testTag("withdraw_upi_button")
                                ) {
                                    Text(
                                        text = when {
                                            !isWithdrawalsEnabled -> "⚠️ Withdrawals Temporarily Paused"
                                            canWithdraw -> "Withdraw $formattedBalance to UPI"
                                            else -> "Withdraw to UPI (Min ₹$minWithdrawal)"
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 15.sp
                                    )
                                }
                            }
                        }
                    }
                }

                // Recent Withdrawal Claims
                item(key = "claims_header") {
                    Text(
                        text = "Recent Withdrawal Claims",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                if (myRewardClaims.isEmpty()) {
                    item(key = "claims_empty") {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.HeadsetMic,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Text(
                                    text = "Abhi koi withdrawal request nahi hai.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = myRewardClaims,
                        key = { it.id.ifBlank { "${it.upiId}_${it.amount}_${it.timestamp?.seconds ?: 0L}" } },
                        contentType = { "reward_claim" }
                    ) { claim ->
                        val statusUpper = claim.status.uppercase(Locale.US)
                        val (badgeBg, badgeFg) = when (statusUpper) {
                            "PAID", "APPROVED" -> Color(0xFF0E7C61).copy(alpha = 0.16f) to Color(0xFF0E7C61)
                            "REJECTED" -> MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                            else -> MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                        }
                        val dateText = remember(claim.timestamp) {
                            val ts = claim.timestamp?.toDate()?.time
                            if (ts != null && ts > 0L) {
                                SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(ts))
                            } else "Recent"
                        }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "₹${claim.amount}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${claim.upiId} • $dateText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = badgeBg,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        text = statusUpper,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeFg,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PostCoinProgressCard(
    post: DilKiBaatPost,
    likeGoal: Long,
    rewardRs: Long
) {
    val likes = post.heartUserIds.size.toLong()
    val rawProgress = (likes.toFloat() / likeGoal.toFloat()).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 550),
        label = "post_coin_progress"
    )
    val openingLine = remember(post.text) {
        post.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty().ifBlank { "Dil Ki Baat" }
    }
    val isComplete = likes >= likeGoal
    val isClaimed = post.rewardClaimed

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isClaimed || isComplete) 1.5.dp else 1.dp,
            color = when {
                isClaimed -> Color(0xFFFFB300)
                isComplete -> Color(0xFF0E7C61)
                else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("post_coin_progress_${post.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = openingLine,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                when {
                    isClaimed -> Surface(
                        color = Color(0xFFFFB300).copy(alpha = 0.22f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "🏆 Featured Winner",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF8D6E00),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    isComplete -> Surface(
                        color = Color(0xFF0E7C61).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = "₹$rewardRs Ready!",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0E7C61),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    else -> Text(
                        text = "❤️ $likes / $likeGoal 🪙",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            LinearProgressIndicator(
                progress = { animatedProgress },
                color = when {
                    isClaimed -> Color(0xFFFFB300)
                    isComplete -> Color(0xFF0E7C61)
                    else -> MaterialTheme.colorScheme.primary
                },
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeCap = StrokeCap.Round,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )

            if (isClaimed || isComplete) {
                Text(
                    text = if (isClaimed) {
                        "❤️ $likes Likes • इनाम क्लेम हो चुका है (यह पोस्ट अब हमेशा लाइव रहेगी)"
                    } else {
                        "❤️ $likes / $likeGoal 🪙 • ₹$rewardRs आपके बैलेंस में जुड़ गया है!"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HindiRulesDialog(
    liveSettings: LiveSettings,
    isFoundingVip: Boolean = false,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "📜 नियम व शर्तें",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                RuleSection(
                    title = "1. Talking Minutes की कमाई:",
                    body = "पहले 3 मिनट फ्री परिचय के बाद, अलग-अलग यूज़र्स से की गई बातचीत के मिनट जुड़ते रहेंगे और हर 10 मिनट पर ₹${String.format(Locale.US, "%.2f", liveSettings.listenerRatePer10Min)} मिलेंगे (शर्त: 4.0★ या उससे ऊपर रेटिंग)।"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RuleSection(
                    title = "2. Like Game Coins की कमाई:",
                    body = if (isFoundingVip) {
                        "👑 Founding 50 VIP विशेष छूट: आपकी किसी भी नई Dil Ki Baat पोस्ट पर सिर्फ 250 असली Likes पूरे होने पर सीधा ₹${liveSettings.postRewardAmount} का इनाम मिलेगा (सामान्य यूज़र्स के लिए ${liveSettings.postLikeTarget} Likes)।"
                    } else {
                        "आपकी किसी भी नई Dil Ki Baat पोस्ट पर ${liveSettings.postLikeTarget} असली Likes (${liveSettings.postLikeTarget} Game Coins) पूरे होने पर सीधा ₹${liveSettings.postRewardAmount} का इनाम मिलेगा (👑 Founding 50 VIP यूज़र्स के लिए सिर्फ 250 Likes)।"
                    }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                RuleSection(
                    title = "3. पेमेंट निकालने का नियम:",
                    body = "वॉलेट में ₹${liveSettings.minWithdrawalAmount} पूरे होते ही आप अपनी UPI ID डालकर पेमेंट रिक्वेस्ट भेज सकते हैं (1 Gmail = 1 असली अकाउंट, फ़र्ज़ी लाइक्स या कॉपी-पेस्ट मान्य नहीं)।"
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_hindi_rules_button")
            ) {
                Text("समझ गया", fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun RuleSection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            lineHeight = 19.sp
        )
    }
}

@Composable
private fun WalletStatCard(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        tonalElevation = 1.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontSize = if (value.length > 10) 11.sp else 14.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (sub.isNotBlank()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.outline,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
