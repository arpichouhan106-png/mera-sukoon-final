package com.example.ui.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Close
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

enum class MagicVoiceEffect(
    val displayName: String,
    val emoji: String,
    val pitch: Float,
    val speed: Float,
    val tagCode: String?
) {
    NORMAL("Normal", "🎙️", 1.0f, 1.0f, null),
    CHIPMUNK("Chipmunk", "🐿️", 1.55f, 1.15f, "CHIPMUNK"),
    ROBOT("Robot", "🤖", 0.78f, 0.95f, "ROBOT"),
    DEEP_RADIO("Deep Radio", "🎙️", 0.68f, 0.90f, "DEEP_RADIO");

    val shortBadgeLabel: String?
        get() = if (this == NORMAL) null else "$emoji $displayName"

    companion object {
        private val fxRegex = Regex("""\[FX:([A-Z_]+)]""")

        fun parseFromText(text: String): MagicVoiceEffect {
            val code = fxRegex.find(text)?.groupValues?.getOrNull(1) ?: return NORMAL
            return entries.firstOrNull { it.tagCode == code } ?: NORMAL
        }

        fun appendTag(baseText: String, effect: MagicVoiceEffect): String {
            val tag = effect.tagCode ?: return baseText
            return "$baseText [FX:$tag]"
        }

        fun stripTag(text: String): String = text.replace(fxRegex, "").trim()
    }
}

@Composable
fun MagicVoiceSelectorStrip(
    selectedEffect: MagicVoiceEffect,
    onSelectEffect: (MagicVoiceEffect) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.92f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .testTag("magic_voice_selector_strip")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🎭 Magic Voice Changer",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                        .testTag("magic_voice_done_button")
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MagicVoiceEffect.entries.forEach { effect ->
                    val isSelected = effect == selectedEffect
                    FilterChip(
                        selected = isSelected,
                        onClick = { onSelectEffect(effect) },
                        label = {
                            Text(
                                text = "${effect.emoji} ${effect.displayName}",
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        leadingIcon = if (isSelected) {
                            {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier.testTag("magic_voice_option_${effect.name.lowercase()}")
                    )
                }
            }
        }
    }
}

private enum class GupShupGameTab(val title: String, val emoji: String) {
    QUIZ("Live Quiz", "🧠"),
    ANTAKSHARI("अंताक्षरी", "🎤"),
    TAMBOLA("तंबोला", "🎟️")
}

@Composable
fun GupShupGamesBar(
    roomId: String = "main",
    currentUserId: String = "",
    currentUserName: String = "Dost",
    isGuestMode: Boolean = false,
    isRoomResumed: Boolean = true,
    isAnonymousMode: Boolean = false,
    onAntakshariWinnerUpdated: (winnerUserId: String, winnerName: String) -> Unit = { _, _ -> },
    onShareToRoom: (String) -> Unit,
    onSendVoiceToRoom: (audioBase64: String, durationSec: Long, effectTag: String?) -> Unit = { _, _, _ -> },
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(GupShupGameTab.QUIZ) }
    val safeRoomId = remember(roomId) { roomId.trim().ifBlank { "main" }.replace("/", "_") }
    val firestore = remember(isGuestMode) {
        if (isGuestMode) null else runCatching { FirebaseFirestore.getInstance() }.getOrNull()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(
                1.dp,
                if (isExpanded) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gupshup_live_games_bar")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(
                        role = Role.Button,
                        onClickLabel = if (isExpanded) "Collapse Live Games" else "Expand Live Games"
                    ) { isExpanded = !isExpanded }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Text(
                            text = "🎮 Live Games",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        GupShupGameTab.entries.forEach { tab ->
                            val selected = isExpanded && activeTab == tab
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        activeTab = tab
                                        isExpanded = true
                                    }
                                    .testTag("game_quick_pill_${tab.name.lowercase()}")
                            ) {
                                Text(
                                    text = "${tab.emoji} ${tab.title}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Hide games" else "Show games",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(tween(220)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .heightIn(max = 310.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp)
                ) {
                    when (activeTab) {
                        GupShupGameTab.QUIZ -> LiveQuizGameCard(
                            firestore = firestore,
                            roomId = safeRoomId,
                            currentUserId = currentUserId,
                            currentUserName = currentUserName,
                            onShareToRoom = onShareToRoom
                        )
                        GupShupGameTab.ANTAKSHARI -> AntakshariGameCard(
                            firestore = firestore,
                            roomId = safeRoomId,
                            currentUserId = currentUserId,
                            currentUserName = currentUserName,
                            isRoomResumed = isRoomResumed,
                            isAnonymousMode = isAnonymousMode,
                            onWinnerUpdated = onAntakshariWinnerUpdated,
                            onShareToRoom = onShareToRoom,
                            onSendVoiceToRoom = onSendVoiceToRoom,
                            onShowMessage = onShowMessage
                        )
                        GupShupGameTab.TAMBOLA -> TambolaGameCard(
                            firestore = firestore,
                            roomId = safeRoomId,
                            currentUserName = currentUserName,
                            onShareToRoom = onShareToRoom
                        )
                    }
                }
            }
        }
    }
}

private data class QuizQuestion(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val category: String
)

private val GUPSHUP_QUIZ_QUESTIONS = listOf(
    QuizQuestion(
        category = "Bollywood",
        question = "'Tum Hi Ho' gana kis superhit film ka hai?",
        options = listOf("Aashiqui 2", "Yeh Jawaani Hai Deewani", "Rockstar", "Ae Dil Hai Mushkil"),
        correctIndex = 0
    ),
    QuizQuestion(
        category = "GK India",
        question = "Bharat ka rashtriya pakshi kaun sa hai?",
        options = listOf("Hans", "Mor (Peacock)", "Koyal", "Baaz"),
        correctIndex = 1
    ),
    QuizQuestion(
        category = "Bollywood",
        question = "'3 Idiots' mein Rancho ka poora naam kya tha?",
        options = listOf("Ranchhoddas Shamaldas", "Phunsukh Wangdu", "Raju Rastogi", "Farhan Qureshi"),
        correctIndex = 1
    ),
    QuizQuestion(
        category = "General",
        question = "Duniya ka sabse bada mahasagar (ocean) kaun sa hai?",
        options = listOf("Atlantic", "Indian", "Pacific (Prashant)", "Arctic"),
        correctIndex = 2
    ),
    QuizQuestion(
        category = "Hindi",
        question = "'गुलाबी नगरी' (Pink City) kis shehar ko kaha jata hai?",
        options = listOf("Udaipur", "Jodhpur", "Jaipur", "Bikaner"),
        correctIndex = 2
    ),
    QuizQuestion(
        category = "Bollywood",
        question = "Shah Rukh Khan aur Kajol ki 'DDLJ' kis saal release hui thi?",
        options = listOf("1992", "1995", "1998", "2001"),
        correctIndex = 1
    ),
    QuizQuestion(
        category = "Science",
        question = "Surya ke sabse kareeb kaun sa grah (planet) hai?",
        options = listOf("Shukra (Venus)", "Budh (Mercury)", "Mangal (Mars)", "Prithvi (Earth)"),
        correctIndex = 1
    ),
    QuizQuestion(
        category = "Music",
        question = "A.R. Rahman ko kis film ke liye Oscar award mila tha?",
        options = listOf("Lagaan", "Taal", "Slumdog Millionaire", "Dil Se"),
        correctIndex = 2
    ),
    QuizQuestion(
        category = "Cricket",
        question = "Bharat ne apna pehla Cricket World Cup kis saal jeeta tha?",
        options = listOf("1983", "1987", "2007", "2011"),
        correctIndex = 0
    ),
    QuizQuestion(
        category = "GK India",
        question = "Taj Mahal kis nadi ke kinare sthit hai?",
        options = listOf("Ganga", "Yamuna", "Narmada", "Godavari"),
        correctIndex = 1
    ),
    QuizQuestion(
        category = "Bollywood",
        question = "'Kitne aadmi the?' yeh iconic dialogue kis film ka hai?",
        options = listOf("Deewaar", "Sholay", "Zanjeer", "Don"),
        correctIndex = 1
    ),
    QuizQuestion(
        category = "Culture",
        question = "Garba lok nritya kis rajya se juda hai?",
        options = listOf("Punjab", "Maharashtra", "Gujarat", "Rajasthan"),
        correctIndex = 2
    ),
    QuizQuestion(
        category = "General",
        question = "Indradhanush (rainbow) mein kitne rang hote hain?",
        options = listOf("5", "6", "7", "8"),
        correctIndex = 2
    ),
    QuizQuestion(
        category = "Bollywood",
        question = "'Jab We Met' mein Geet ka kirdaar kisne nibhaya tha?",
        options = listOf("Priyanka Chopra", "Kareena Kapoor", "Deepika Padukone", "Alia Bhatt"),
        correctIndex = 1
    ),
    QuizQuestion(
        category = "GK India",
        question = "Bharat ka sabse chhota rajya (area ke hisab se) kaun sa hai?",
        options = listOf("Sikkim", "Tripura", "Goa", "Manipur"),
        correctIndex = 2
    )
)

@Composable
private fun LiveQuizGameCard(
    firestore: FirebaseFirestore?,
    roomId: String,
    currentUserId: String,
    currentUserName: String,
    onShareToRoom: (String) -> Unit
) {
    val optionLabels = remember { listOf("A", "B", "C", "D") }
    var currentIndex by remember { mutableIntStateOf(0) }
    var selectedOption by remember { mutableStateOf<Int?>(null) }
    var score by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var answeredCount by remember { mutableIntStateOf(0) }
    var roomWinnerName by remember { mutableStateOf("") }
    var roomScores by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }

    val quizDocRef = remember(firestore, roomId) {
        firestore?.collection("gupshup_rooms")?.document(roomId)?.collection("game_state")?.document("quiz")
    }
    DisposableEffect(quizDocRef) {
        val reg = quizDocRef?.addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                val remoteIdx = (snap.getLong("quizQuestionIndex") ?: 0L).toInt().coerceAtLeast(0)
                if (remoteIdx != currentIndex) {
                    currentIndex = remoteIdx
                    selectedOption = null
                }
                roomWinnerName = snap.getString("lastWinnerName").orEmpty()
                val scoresRaw = snap.get("scores") as? Map<*, *>
                if (scoresRaw != null) {
                    roomScores = scoresRaw.mapNotNull { (k, v) ->
                        val name = k as? String
                        val pts = (v as? Number)?.toLong()
                        if (!name.isNullOrBlank() && pts != null) name to pts else null
                    }.toMap()
                    val myKey = currentUserName.take(28)
                    roomScores[myKey]?.toInt()?.let { if (it > score) score = it }
                }
            }
        }
        onDispose { reg?.remove() }
    }

    val question = GUPSHUP_QUIZ_QUESTIONS[currentIndex % GUPSHUP_QUIZ_QUESTIONS.size]

    Column(modifier = Modifier.fillMaxWidth()) {
        if (roomWinnerName.isNotBlank() || roomScores.isNotEmpty()) {
            val topLeader = roomScores.entries.maxByOrNull { it.value }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (roomWinnerName.isNotBlank()) "Live • Sahi jawab: $roomWinnerName" else "Live Multiplayer Quiz",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (topLeader != null) {
                        Text(
                            text = "👑 ${topLeader.key}: ${topLeader.value}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = question.category,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "Q${answeredCount + if (selectedOption == null) 1 else 0}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.outline
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "⭐ $score pts",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                if (streak >= 2) {
                    Text(
                        text = "🔥 x$streak",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFE65100)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = question.question,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(8.dp))

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            question.options.chunked(2).forEachIndexed { rowIdx, pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pair.forEachIndexed { colIdx, optText ->
                        val optIndex = rowIdx * 2 + colIdx
                        val isAnswered = selectedOption != null
                        val isCorrect = optIndex == question.correctIndex
                        val isPicked = optIndex == selectedOption
                        val bgColor by animateColorAsState(
                            targetValue = when {
                                !isAnswered -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                isCorrect -> Color(0xFF2E7D32).copy(alpha = 0.18f)
                                isPicked -> Color(0xFFC62828).copy(alpha = 0.18f)
                                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            label = "quizOptBg"
                        )
                        val borderColor = when {
                            !isAnswered -> MaterialTheme.colorScheme.outlineVariant
                            isCorrect -> Color(0xFF2E7D32)
                            isPicked -> Color(0xFFC62828)
                            else -> Color.Transparent
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = bgColor,
                            border = BorderStroke(1.dp, borderColor),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !isAnswered) {
                                    selectedOption = optIndex
                                    answeredCount++
                                    if (optIndex == question.correctIndex) {
                                        score += 10
                                        streak++
                                        val playerKey = currentUserName.ifBlank { "Dost" }.take(28)
                                        val updatedScores = roomScores.toMutableMap()
                                        updatedScores[playerKey] = score.toLong()
                                        roomScores = updatedScores
                                        roomWinnerName = playerKey
                                        quizDocRef?.set(
                                            mapOf(
                                                "quizQuestionIndex" to currentIndex.toLong(),
                                                "lastWinnerName" to playerKey,
                                                "lastWinnerUid" to currentUserId,
                                                "scores" to updatedScores,
                                                "updatedAtMs" to System.currentTimeMillis()
                                            ),
                                            SetOptions.merge()
                                        )
                                    } else {
                                        streak = 0
                                    }
                                }
                                .testTag("quiz_option_${optionLabels[optIndex]}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${optionLabels[optIndex]}.",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.sp,
                                    color = when {
                                        isAnswered && isCorrect -> Color(0xFF2E7D32)
                                        isAnswered && isPicked -> Color(0xFFC62828)
                                        else -> MaterialTheme.colorScheme.primary
                                    }
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = optText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedOption != null) {
            val gotRight = selectedOption == question.correctIndex
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (gotRight) "✅ Sahi jawab! +10 pts" else "❌ Sahi jawab: ${optionLabels[question.correctIndex]}. ${question.options[question.correctIndex]}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (gotRight) Color(0xFF2E7D32) else Color(0xFFC62828),
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(
                        onClick = {
                            onShareToRoom("🧠 Live Quiz Score: $score pts ($answeredCount sawal, 🔥 streak $streak)! Tum bhi khelo 🎮")
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("quiz_share_score_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share quiz score in chat",
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Button(
                        onClick = {
                            val nextIdx = (currentIndex + 1) % GUPSHUP_QUIZ_QUESTIONS.size
                            selectedOption = null
                            currentIndex = nextIdx
                            roomWinnerName = ""
                            quizDocRef?.set(
                                mapOf(
                                    "quizQuestionIndex" to nextIdx.toLong(),
                                    "lastWinnerName" to "",
                                    "updatedAtMs" to System.currentTimeMillis()
                                ),
                                SetOptions.merge()
                            )
                        },
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("quiz_next_button")
                    ) {
                        Text("Next →", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = "Share score",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            onShareToRoom("🧠 Live Quiz khel raha hoon! Score: $score pts — aa jao mukabla karein! 🎮")
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private data class AntakshariLetter(val hindi: String, val latin: String)

private val ANTAKSHARI_POOL = listOf(
    AntakshariLetter("म", "M"),
    AntakshariLetter("क", "K"),
    AntakshariLetter("स", "S"),
    AntakshariLetter("प", "P"),
    AntakshariLetter("द", "D"),
    AntakshariLetter("त", "T"),
    AntakshariLetter("न", "N"),
    AntakshariLetter("र", "R"),
    AntakshariLetter("ल", "L"),
    AntakshariLetter("ज", "J"),
    AntakshariLetter("ब", "B"),
    AntakshariLetter("ह", "H"),
    AntakshariLetter("च", "C"),
    AntakshariLetter("ग", "G"),
    AntakshariLetter("य", "Y")
)

private val HINDI_CONSONANTS_TO_LATIN = mapOf(
    'क' to "K", 'ख' to "K", 'ग' to "G", 'घ' to "G",
    'च' to "C", 'छ' to "C", 'ज' to "J", 'झ' to "J",
    'ट' to "T", 'ठ' to "T", 'ड' to "D", 'ढ' to "D",
    'त' to "T", 'थ' to "T", 'द' to "D", 'ध' to "D", 'न' to "N",
    'प' to "P", 'फ' to "P", 'ब' to "B", 'भ' to "B", 'म' to "M",
    'य' to "Y", 'र' to "R", 'ल' to "L", 'व' to "V",
    'श' to "S", 'ष' to "S", 'स' to "S", 'ह' to "H"
)

private val LATIN_TO_HINDI = mapOf(
    'A' to "अ", 'B' to "ब", 'C' to "च", 'D' to "द", 'E' to "ए",
    'F' to "फ", 'G' to "ग", 'H' to "ह", 'I' to "इ", 'J' to "ज",
    'K' to "क", 'L' to "ल", 'M' to "म", 'N' to "न", 'O' to "ओ",
    'P' to "प", 'Q' to "क", 'R' to "र", 'S' to "स", 'T' to "त",
    'U' to "उ", 'V' to "व", 'W' to "व", 'X' to "क", 'Y' to "य", 'Z' to "ज"
)

private fun isValidAntakshariStart(song: String, target: AntakshariLetter): Boolean {
    val clean = song.trim()
    if (clean.length < 3) return false
    val firstChar = clean.first()
    return if (firstChar in '\u0900'..'\u097F') {
        firstChar == target.hindi.first() ||
            HINDI_CONSONANTS_TO_LATIN[firstChar]?.equals(target.latin, ignoreCase = true) == true
    } else {
        val firstAscii = clean.firstOrNull { it.isLetter() }?.uppercaseChar() ?: return false
        firstAscii.toString().equals(target.latin, ignoreCase = true)
    }
}

private fun nextAntakshariLetterFrom(song: String): AntakshariLetter {
    val clean = song.trim()
    val hindiEnd = clean.lastOrNull { it in HINDI_CONSONANTS_TO_LATIN.keys }
    if (hindiEnd != null && clean.any { it in '\u0900'..'\u097F' }) {
        val latin = HINDI_CONSONANTS_TO_LATIN[hindiEnd] ?: "M"
        return AntakshariLetter(hindiEnd.toString(), latin)
    }
    val latinEnd = clean.lastOrNull { it.isLetter() }?.uppercaseChar() ?: 'M'
    val hindi = LATIN_TO_HINDI[latinEnd] ?: "म"
    return AntakshariLetter(hindi, latinEnd.toString())
}

private const val ANTAKSHARI_TURN_DURATION_SEC = 10
private const val ANTAKSHARI_TURN_DURATION_MS = ANTAKSHARI_TURN_DURATION_SEC * 1000L

@Composable
private fun AntakshariGameCard(
    firestore: FirebaseFirestore?,
    roomId: String,
    currentUserId: String,
    currentUserName: String,
    isRoomResumed: Boolean,
    isAnonymousMode: Boolean,
    onWinnerUpdated: (winnerUserId: String, winnerName: String) -> Unit,
    onShareToRoom: (String) -> Unit,
    onSendVoiceToRoom: (audioBase64: String, durationSec: Long, effectTag: String?) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var targetLetter by remember { mutableStateOf(ANTAKSHARI_POOL.first()) }
    var songInput by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var streak by remember { mutableIntStateOf(0) }
    var lastAcceptedSong by remember { mutableStateOf<String?>(null) }
    var lastSingerName by remember { mutableStateOf("") }
    var liveWinnerName by remember { mutableStateOf("") }
    var liveWinnerUserId by remember { mutableStateOf("") }

    var roundNumber by remember { mutableLongStateOf(1L) }
    var roundEndsAtMs by remember {
        mutableLongStateOf(System.currentTimeMillis() + ANTAKSHARI_TURN_DURATION_MS)
    }
    var secondsLeft by remember { mutableIntStateOf(ANTAKSHARI_TURN_DURATION_SEC) }
    var lastTimeoutRoundHandled by remember { mutableLongStateOf(-1L) }

    val antakshariDocRef = remember(firestore, roomId) {
        firestore?.collection("gupshup_rooms")?.document(roomId)?.collection("game_state")?.document("antakshari")
    }
    DisposableEffect(antakshariDocRef) {
        val reg = antakshariDocRef?.addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                val h = snap.getString("letterHindi").orEmpty()
                val l = snap.getString("letterLatin").orEmpty()
                if (h.isNotBlank() && l.isNotBlank()) {
                    targetLetter = AntakshariLetter(h, l)
                }
                val s = snap.getString("lastSong").orEmpty()
                if (s.isNotBlank()) lastAcceptedSong = s
                lastSingerName = snap.getString("lastSinger").orEmpty()
                streak = (snap.getLong("streak") ?: streak.toLong()).toInt()
                val docRound = snap.getLong("roundNumber") ?: roundNumber
                roundNumber = docRound
                val docEndsAt = snap.getLong("roundEndsAtMs") ?: 0L
                if (docEndsAt > System.currentTimeMillis()) {
                    roundEndsAtMs = docEndsAt
                }
                val wName = snap.getString("lastWinnerName").orEmpty()
                val wId = snap.getString("lastWinnerId").orEmpty()
                if (wName.isNotBlank()) {
                    liveWinnerName = wName
                    liveWinnerUserId = wId
                    onWinnerUpdated(wId, wName)
                }
            }
        }
        onDispose { reg?.remove() }
    }

    fun effectiveDisplayName(): String {
        return if (isAnonymousMode) {
            com.example.data.ANONYMOUS_ROOM_DISPLAY_NAME
        } else {
            currentUserName.ifBlank { "Dost" }
        }
    }

    fun effectiveWinnerUid(): String {
        return if (isAnonymousMode) "" else currentUserId
    }

    fun advanceAfterTimeout() {
        val timedOutRound = roundNumber
        if (lastTimeoutRoundHandled == timedOutRound) return
        lastTimeoutRoundHandled = timedOutRound

        val others = ANTAKSHARI_POOL.filter { it != targetLetter }
        val picked = others.random()
        val nextRound = timedOutRound + 1L
        val nextEndsAt = System.currentTimeMillis() + ANTAKSHARI_TURN_DURATION_MS

        if (antakshariDocRef != null && firestore != null) {
            firestore.runTransaction { tx ->
                val snap = tx.get(antakshariDocRef)
                val currentDocRound = snap.getLong("roundNumber") ?: 1L
                val docEndsAt = snap.getLong("roundEndsAtMs") ?: 0L
                if (snap.exists() && currentDocRound > timedOutRound && docEndsAt > System.currentTimeMillis()) {
                    return@runTransaction false
                }
                tx.set(
                    antakshariDocRef,
                    mapOf(
                        "letterHindi" to picked.hindi,
                        "letterLatin" to picked.latin,
                        "roundNumber" to nextRound,
                        "roundEndsAtMs" to nextEndsAt,
                        "updatedAtMs" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                )
                true
            }.addOnSuccessListener { shouldAnnounce ->
                if (shouldAnnounce) {
                    targetLetter = picked
                    roundNumber = nextRound
                    roundEndsAtMs = nextEndsAt
                    secondsLeft = ANTAKSHARI_TURN_DURATION_SEC
                    feedback = false to "⏱️ Time Up! Haar gaye — Next Letter: '${picked.hindi}' (${picked.latin})"
                    onShareToRoom("⏱️ Time Up! Haar gaye — Next Letter: '${picked.hindi}' (${picked.latin}) 🎶")
                }
            }.addOnFailureListener {
                targetLetter = picked
                roundNumber = nextRound
                roundEndsAtMs = nextEndsAt
                secondsLeft = ANTAKSHARI_TURN_DURATION_SEC
                feedback = false to "⏱️ Time Up! Haar gaye — Next Letter: '${picked.hindi}' (${picked.latin})"
                onShareToRoom("⏱️ Time Up! Haar gaye — Next Letter: '${picked.hindi}' (${picked.latin}) 🎶")
            }
        } else {
            targetLetter = picked
            roundNumber = nextRound
            roundEndsAtMs = nextEndsAt
            secondsLeft = ANTAKSHARI_TURN_DURATION_SEC
            feedback = false to "⏱️ Time Up! Haar gaye — Next Letter: '${picked.hindi}' (${picked.latin})"
            onShareToRoom("⏱️ Time Up! Haar gaye — Next Letter: '${picked.hindi}' (${picked.latin}) 🎶")
        }
    }

    // Live 10-second countdown loop while Antakshari card is visible and resumed
    LaunchedEffect(roomId, isRoomResumed, roundNumber, roundEndsAtMs) {
        if (!isRoomResumed) return@LaunchedEffect
        val nowStart = System.currentTimeMillis()
        if (roundEndsAtMs <= nowStart) {
            roundEndsAtMs = nowStart + ANTAKSHARI_TURN_DURATION_MS
        }
        while (isRoomResumed) {
            val remainingMs = roundEndsAtMs - System.currentTimeMillis()
            if (remainingMs <= 0L) {
                secondsLeft = 0
                advanceAfterTimeout()
                break
            } else {
                val secs = ((remainingMs + 999L) / 1000L).toInt()
                    .coerceIn(1, ANTAKSHARI_TURN_DURATION_SEC)
                secondsLeft = secs
            }
            delay(250L)
        }
    }

    val recorder = remember(context) { VoiceRecorderController(context, onShowMessage) }
    val playbackController = rememberVoicePlaybackController(onShowMessage)
    val recState = recorder.state
    DisposableEffect(Unit) {
        onDispose {
            recorder.release()
            playbackController.stopAndReset()
        }
    }
    LaunchedEffect(recState is VoiceComposerState.Recording) {
        while (recorder.state is VoiceComposerState.Recording) {
            recorder.updateElapsedTick()
            delay(250L)
        }
    }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            recorder.startRecording()
        } else {
            onShowMessage("Gaana gaane ke liye mic permission allow karein.")
        }
    }

    fun startSingingMic() {
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            recorder.startRecording()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun submitSong() {
        val trimmed = songInput.trim()
        if (trimmed.length < 3) {
            feedback = false to "Kam se kam ek chhoti song line likhein!"
            return
        }
        if (!isValidAntakshariStart(trimmed, targetLetter)) {
            feedback = false to "Gaana '${targetLetter.hindi}' ya '${targetLetter.latin}' se shuru hona chahiye!"
            return
        }
        val prevLetter = targetLetter
        val next = nextAntakshariLetterFrom(trimmed)
        val newStreak = streak + 1
        val nextRound = roundNumber + 1L
        val nextEndsAt = System.currentTimeMillis() + ANTAKSHARI_TURN_DURATION_MS
        val winnerName = effectiveDisplayName()
        val winnerUid = effectiveWinnerUid()

        lastAcceptedSong = trimmed
        lastSingerName = winnerName
        liveWinnerName = winnerName
        liveWinnerUserId = winnerUid
        streak = newStreak
        targetLetter = next
        roundNumber = nextRound
        roundEndsAtMs = nextEndsAt
        secondsLeft = ANTAKSHARI_TURN_DURATION_SEC
        songInput = ""
        feedback = true to "🏆 Live Winner: $winnerName! Ab agla akshar '${next.hindi}' (${next.latin})!"
        onWinnerUpdated(winnerUid, winnerName)
        onShareToRoom(
            "🏆 Live Winner: $winnerName! Antakshari ('${prevLetter.hindi}'): \"$trimmed\" • Agla akshar '${next.hindi}' (${next.latin}) 🎶"
        )
        antakshariDocRef?.set(
            mapOf(
                "letterHindi" to next.hindi,
                "letterLatin" to next.latin,
                "lastSong" to trimmed.take(180),
                "lastSinger" to winnerName.take(40),
                "lastWinnerName" to winnerName.take(40),
                "lastWinnerId" to winnerUid,
                "streak" to newStreak.toLong(),
                "roundNumber" to nextRound,
                "roundEndsAtMs" to nextEndsAt,
                "updatedAtMs" to System.currentTimeMillis()
            ),
            SetOptions.merge()
        )
    }

    val timerBadgeColor = when {
        secondsLeft <= 3 -> Color(0xFFD32F2F)
        secondsLeft <= 6 -> Color(0xFFEF6C00)
        else -> Color(0xFF0E7C61)
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "अक्षर '${targetLetter.hindi}' (${targetLetter.latin}) से गाना लिखें या गायें!",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = timerBadgeColor,
                shadowElevation = 2.dp,
                modifier = Modifier.testTag("antakshari_countdown_timer")
            ) {
                Text(
                    text = "⏱️ ${secondsLeft}s",
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "🎵 $streak",
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { (secondsLeft.toFloat() / ANTAKSHARI_TURN_DURATION_SEC.toFloat()).coerceIn(0f, 1f) },
            color = timerBadgeColor,
            trackColor = timerBadgeColor.copy(alpha = 0.2f),
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )

        if (liveWinnerName.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFFFFF8E1),
                border = BorderStroke(1.dp, Color(0xFFFFB300)),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("antakshari_live_winner_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "🏆 Live Winner: $liveWinnerName",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color(0xFF795500),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!lastAcceptedSong.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Last: \"${lastAcceptedSong.orEmpty()}\" ${if (lastSingerName.isNotBlank()) "— $lastSingerName" else ""}",
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Prominent Live Voice Singing Mic Button directly inside Antakshari card
        when (recState) {
            is VoiceComposerState.Idle -> {
                Button(
                    onClick = { startSingingMic() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7C61)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("antakshari_live_voice_mic_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Sing live voice clip",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "🎤 Gaana Gaakar Sunayein (Live Voice Mic)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
            is VoiceComposerState.Recording -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFEBEE),
                    border = BorderStroke(1.dp, Color(0xFFE53935)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "🔴 Recording... ${recState.elapsedSec}s",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFC62828)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { recorder.cancel(playbackController) },
                                modifier = Modifier.testTag("antakshari_cancel_voice_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel recording", tint = Color(0xFFC62828))
                            }
                            Button(
                                onClick = { recorder.stopRecordingToPreview() },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFC62828)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("antakshari_stop_voice_button")
                            ) {
                                Icon(Icons.Default.Stop, contentDescription = "Stop recording", modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Stop", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            is VoiceComposerState.Preview -> {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "🎶 Sung clip ready (${recState.durationSec}s)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { recorder.cancel(playbackController) },
                                modifier = Modifier.testTag("antakshari_discard_voice_button")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Discard clip")
                            }
                            Button(
                                onClick = {
                                    val clip = recorder.consumePreviewAndReset(playbackController)
                                    if (clip != null) {
                                        val winnerName = effectiveDisplayName()
                                        val winnerUid = effectiveWinnerUid()
                                        val prevLetter = targetLetter
                                        val picked = ANTAKSHARI_POOL.filter { it != targetLetter }.random()
                                        val nextRound = roundNumber + 1L
                                        val nextEndsAt = System.currentTimeMillis() + ANTAKSHARI_TURN_DURATION_MS

                                        onSendVoiceToRoom(clip.first, clip.second, null)
                                        onShareToRoom("🏆 Live Winner: $winnerName! 🎤 Live Voice Song ('${prevLetter.hindi}') — Agla akshar '${picked.hindi}' (${picked.latin}) 🎶")
                                        lastSingerName = winnerName
                                        liveWinnerName = winnerName
                                        liveWinnerUserId = winnerUid
                                        lastAcceptedSong = "🎤 Live Voice Song"
                                        targetLetter = picked
                                        roundNumber = nextRound
                                        roundEndsAtMs = nextEndsAt
                                        secondsLeft = ANTAKSHARI_TURN_DURATION_SEC
                                        streak++
                                        onWinnerUpdated(winnerUid, winnerName)
                                        antakshariDocRef?.set(
                                            mapOf(
                                                "letterHindi" to picked.hindi,
                                                "letterLatin" to picked.latin,
                                                "lastSong" to "🎤 Live Voice Song",
                                                "lastSinger" to winnerName.take(40),
                                                "lastWinnerName" to winnerName.take(40),
                                                "lastWinnerId" to winnerUid,
                                                "streak" to streak.toLong(),
                                                "roundNumber" to nextRound,
                                                "roundEndsAtMs" to nextEndsAt,
                                                "updatedAtMs" to System.currentTimeMillis()
                                            ),
                                            SetOptions.merge()
                                        )
                                        feedback = true to "🏆 Live Winner: $winnerName! Gaana Room mein bhej diya gaya! 🎶"
                                    }
                                },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("antakshari_send_voice_button")
                            ) {
                                Text("Send Song 🎵", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = songInput,
                onValueChange = { songInput = it },
                placeholder = { Text("Jaise: Mere sapno ki rani...") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submitSong() }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("antakshari_song_input"),
                shape = RoundedCornerShape(14.dp)
            )
            Button(
                onClick = { submitSong() },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("antakshari_submit_button")
            ) {
                Text("Go", fontWeight = FontWeight.Bold)
            }
        }

        feedback?.let { (ok, msg) ->
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (ok) "✅ $msg" else msg,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (ok) Color(0xFF2E7D32) else Color(0xFFC62828)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    val others = ANTAKSHARI_POOL.filter { it != targetLetter }
                    val picked = others.random()
                    val nextRound = roundNumber + 1L
                    val nextEndsAt = System.currentTimeMillis() + ANTAKSHARI_TURN_DURATION_MS
                    targetLetter = picked
                    roundNumber = nextRound
                    roundEndsAtMs = nextEndsAt
                    secondsLeft = ANTAKSHARI_TURN_DURATION_SEC
                    feedback = null
                    antakshariDocRef?.set(
                        mapOf(
                            "letterHindi" to picked.hindi,
                            "letterLatin" to picked.latin,
                            "roundNumber" to nextRound,
                            "roundEndsAtMs" to nextEndsAt,
                            "updatedAtMs" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    )
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("antakshari_skip_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Skip Letter", fontSize = 12.sp)
            }

            if (lastAcceptedSong != null) {
                Button(
                    onClick = {
                        onShareToRoom("🎤 अंताक्षरी: \"$lastAcceptedSong\" — Agla akshar '${targetLetter.hindi}' (${targetLetter.latin})! Kaun gayega? 🎶")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("antakshari_share_button")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Post Song", fontSize = 12.sp)
                }
            }
        }
    }
}

private fun generateTambolaTicket(): List<List<Int>> {
    // 3 rows x 5 columns, 15 unique sorted numbers across ranges 1..90
    val ranges = listOf(1..18, 19..36, 37..54, 55..72, 73..90)
    val columns = ranges.map { range ->
        range.shuffled().take(3).sorted()
    }
    return List(3) { row ->
        List(5) { col -> columns[col][row] }
    }
}

@Composable
private fun TambolaGameCard(
    firestore: FirebaseFirestore?,
    roomId: String,
    currentUserName: String,
    onShareToRoom: (String) -> Unit
) {
    var ticket by remember { mutableStateOf(generateTambolaTicket()) }
    var remainingPool by remember { mutableStateOf((1..90).shuffled()) }
    val calledNumbers = remember { mutableStateListOf<Int>() }
    val markedNumbers = remember { mutableStateListOf<Int>() }
    var isAutoCalling by remember { mutableStateOf(false) }
    var hintMessage by remember { mutableStateOf<String?>(null) }
    var lastCallerName by remember { mutableStateOf("") }
    var remoteWinnerBanner by remember { mutableStateOf("") }

    val tambolaDocRef = remember(firestore, roomId) {
        firestore?.collection("gupshup_rooms")?.document(roomId)?.collection("game_state")?.document("tambola")
    }
    DisposableEffect(tambolaDocRef) {
        val reg = tambolaDocRef?.addSnapshotListener { snap, _ ->
            if (snap != null && snap.exists()) {
                val remoteCalled = (snap.get("calledNumbers") as? List<*>)
                    ?.mapNotNull { (it as? Number)?.toInt() }
                    ?.filter { it in 1..90 }
                    ?.distinct()
                    .orEmpty()
                if (remoteCalled.isNotEmpty() || calledNumbers.isNotEmpty()) {
                    if (remoteCalled != calledNumbers.toList()) {
                        calledNumbers.clear()
                        calledNumbers.addAll(remoteCalled)
                        val calledSet = remoteCalled.toSet()
                        remainingPool = (1..90).filter { it !in calledSet }.shuffled()
                    }
                }
                lastCallerName = snap.getString("lastCallerName").orEmpty()
                remoteWinnerBanner = snap.getString("winnerBanner").orEmpty()
            }
        }
        onDispose { reg?.remove() }
    }

    val latestCalled = calledNumbers.lastOrNull()
    val hasJaldi5 = markedNumbers.size >= 5
    val hasFullHouse = markedNumbers.size >= 15

    fun callNextNumber() {
        if (remainingPool.isEmpty()) {
            isAutoCalling = false
            hintMessage = "Saare 90 numbers nikal chuke hain!"
            return
        }
        val next = remainingPool.first()
        remainingPool = remainingPool.drop(1)
        if (next !in calledNumbers) {
            calledNumbers.add(next)
        }
        lastCallerName = currentUserName.ifBlank { "Dost" }
        hintMessage = null
        tambolaDocRef?.set(
            mapOf(
                "calledNumbers" to calledNumbers.map { it.toLong() },
                "lastCallerName" to lastCallerName.take(40),
                "winnerBanner" to remoteWinnerBanner.take(120),
                "updatedAtMs" to System.currentTimeMillis()
            ),
            SetOptions.merge()
        )
    }

    fun resetGame() {
        isAutoCalling = false
        ticket = generateTambolaTicket()
        remainingPool = (1..90).shuffled()
        calledNumbers.clear()
        markedNumbers.clear()
        hintMessage = null
        lastCallerName = currentUserName.ifBlank { "Dost" }
        remoteWinnerBanner = ""
        tambolaDocRef?.set(
            mapOf(
                "calledNumbers" to emptyList<Long>(),
                "lastCallerName" to lastCallerName.take(40),
                "winnerBanner" to "",
                "updatedAtMs" to System.currentTimeMillis()
            ),
            SetOptions.merge()
        )
    }

    LaunchedEffect(isAutoCalling, remainingPool.size) {
        while (isAutoCalling && remainingPool.isNotEmpty() && !hasFullHouse) {
            callNextNumber()
            delay(3500L)
        }
        if (remainingPool.isEmpty() || hasFullHouse) {
            isAutoCalling = false
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Celebration Badges
        AnimatedVisibility(visible = hasJaldi5 || hasFullHouse) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .background(
                        Brush.horizontalGradient(
                            if (hasFullHouse) listOf(Color(0xFFFFB300), Color(0xFFFF6F00))
                            else listOf(Color(0xFF0E7C61), Color(0xFF00BFA5))
                        ),
                        RoundedCornerShape(12.dp)
                    ),
                color = Color.Transparent
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (hasFullHouse) "🏆 Full House! Badhai ho!" else "🎉 Jaldi 5! Shandaar!",
                        color = Color.White,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 13.sp
                    )
                    Text(
                        text = com.example.data.LocalAppStrings.current.shareLabel,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.22f))
                            .clickable {
                                val badge = if (hasFullHouse) "🏆 Full House" else "🎉 Jaldi 5"
                                onShareToRoom("🎟️ तंबोला Winner! Maine $badge jeet liya (${calledNumbers.size} calls mein)! Tumhari ticket kaisi hai? 🎉")
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .testTag("tambola_share_win_button")
                    )
                }
            }
        }

        // Caller Header Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = latestCalled?.toString() ?: "--",
                        color = MaterialTheme.colorScheme.onPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 17.sp
                    )
                }
                Column {
                    Text(
                        text = if (latestCalled == null) "Tap Next to Call" else "Called #${calledNumbers.size}/90",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Marked: ${markedNumbers.size}/15",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.outline
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = isAutoCalling,
                    onClick = { isAutoCalling = !isAutoCalling },
                    label = { Text(if (isAutoCalling) "Auto ON" else "Auto", fontSize = 11.sp) },
                    modifier = Modifier.testTag("tambola_auto_toggle")
                )
                Button(
                    onClick = { callNextNumber() },
                    enabled = remainingPool.isNotEmpty() && !hasFullHouse,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("tambola_call_next_button")
                ) {
                    Text("Call", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Recent called numbers strip
        if (calledNumbers.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                calledNumbers.asReversed().take(12).forEachIndexed { idx, num ->
                    Surface(
                        shape = CircleShape,
                        color = if (idx == 0) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = num.toString(),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (idx == 0) MaterialTheme.colorScheme.onSecondary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 3x5 Ticket Grid
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                .padding(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            ticket.forEachIndexed { rowIdx, rowNums ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    rowNums.forEach { num ->
                        val isCalled = num in calledNumbers
                        val isMarked = num in markedNumbers
                        val cellBg by animateColorAsState(
                            targetValue = when {
                                isMarked -> Color(0xFF0E7C61)
                                isCalled -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surface
                            },
                            label = "tambolaCellBg"
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(cellBg)
                                .border(
                                    width = if (isCalled && !isMarked) 1.5.dp else 0.5.dp,
                                    color = if (isCalled && !isMarked) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    if (!isCalled) {
                                        hintMessage = "Abhi #$num call nahi hua hai!"
                                    } else if (isMarked) {
                                        markedNumbers.remove(num)
                                        hintMessage = null
                                    } else {
                                        markedNumbers.add(num)
                                        hintMessage = null
                                    }
                                }
                                .semantics { contentDescription = "Ticket number $num" }
                                .testTag("tambola_cell_${rowIdx}_$num"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (isMarked) "✓ $num" else num.toString(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = when {
                                    isMarked -> Color.White
                                    isCalled -> MaterialTheme.colorScheme.onPrimaryContainer
                                    else -> MaterialTheme.colorScheme.onSurface
                                }
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = hintMessage ?: "Highlight hue numbers par tap karein!",
                fontSize = 11.sp,
                color = if (hintMessage != null) Color(0xFFC62828) else MaterialTheme.colorScheme.outline,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = { resetGame() },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("tambola_new_ticket_button")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("New Ticket", fontSize = 11.sp)
            }
        }
    }
}
