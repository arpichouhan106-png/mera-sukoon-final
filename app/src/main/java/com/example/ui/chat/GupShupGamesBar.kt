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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
    onShareToRoom: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var isExpanded by remember { mutableStateOf(false) }
    var activeTab by remember { mutableStateOf(GupShupGameTab.QUIZ) }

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
                        GupShupGameTab.QUIZ -> LiveQuizGameCard(onShareToRoom = onShareToRoom)
                        GupShupGameTab.ANTAKSHARI -> AntakshariGameCard(onShareToRoom = onShareToRoom)
                        GupShupGameTab.TAMBOLA -> TambolaGameCard(onShareToRoom = onShareToRoom)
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
private fun LiveQuizGameCard(onShareToRoom: (String) -> Unit) {
    val optionLabels = remember { listOf("A", "B", "C", "D") }
    var currentIndex by remember { mutableIntStateOf(0) }
    var selectedOption by remember { mutableStateOf<Int?>(null) }
    var score by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var answeredCount by remember { mutableIntStateOf(0) }

    val question = GUPSHUP_QUIZ_QUESTIONS[currentIndex % GUPSHUP_QUIZ_QUESTIONS.size]

    Column(modifier = Modifier.fillMaxWidth()) {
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
                            selectedOption = null
                            currentIndex = (currentIndex + 1) % GUPSHUP_QUIZ_QUESTIONS.size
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

@Composable
private fun AntakshariGameCard(onShareToRoom: (String) -> Unit) {
    var targetLetter by remember { mutableStateOf(ANTAKSHARI_POOL.first()) }
    var songInput by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var streak by remember { mutableIntStateOf(0) }
    var lastAcceptedSong by remember { mutableStateOf<String?>(null) }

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
        val next = nextAntakshariLetterFrom(trimmed)
        lastAcceptedSong = trimmed
        streak++
        targetLetter = next
        songInput = ""
        feedback = true to "Wah! Ab agla akshar '${next.hindi}' (${next.latin})!"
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
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
            ) {
                Text(
                    text = "अक्षर '${targetLetter.hindi}' (${targetLetter.latin}) से गाना लिखें!",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Text(
                text = "🎵 $streak",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.primary
            )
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
                text = if (ok) "✅ $msg" else "⚠️ $msg",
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
                    targetLetter = others.random()
                    feedback = null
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
private fun TambolaGameCard(onShareToRoom: (String) -> Unit) {
    var ticket by remember { mutableStateOf(generateTambolaTicket()) }
    var remainingPool by remember { mutableStateOf((1..90).shuffled()) }
    val calledNumbers = remember { mutableStateListOf<Int>() }
    val markedNumbers = remember { mutableStateListOf<Int>() }
    var isAutoCalling by remember { mutableStateOf(false) }
    var hintMessage by remember { mutableStateOf<String?>(null) }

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
        calledNumbers.add(next)
        hintMessage = null
    }

    fun resetGame() {
        isAutoCalling = false
        ticket = generateTambolaTicket()
        remainingPool = (1..90).shuffled()
        calledNumbers.clear()
        markedNumbers.clear()
        hintMessage = null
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
                        text = "Share",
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
