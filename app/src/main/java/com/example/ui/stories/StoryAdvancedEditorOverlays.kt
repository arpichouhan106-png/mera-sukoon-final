package com.example.ui.stories

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.StoryItem
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

private val STORY_DRAW_COLORS = listOf(
    0xFFFFFFFFL, 0xFF000000L, 0xFFFF3B30L, 0xFFFF9500L,
    0xFFFFD60AL, 0xFF34C759L, 0xFF00C7BEL, 0xFF007AFFL,
    0xFFAF52DEL, 0xFFFF2D55L, 0xFF8EF5C7L
)

private val CREATE_CARD_GRADIENTS = listOf(
    listOf(Color(0xFF0E7C61), Color(0xFF144D53)),
    listOf(Color(0xFFFF5F6D), Color(0xFFFFC371)),
    listOf(Color(0xFF667EEA), Color(0xFF764BA2)),
    listOf(Color(0xFF11998E), Color(0xFF38EF7D)),
    listOf(Color(0xFF232526), Color(0xFF414345)),
    listOf(Color(0xFFEC008C), Color(0xFFFC6767))
)

/**
 * Renders persisted freehand Story strokes (`Pen`, `Marker`, `Neon`, `Eraser`).
 */
@Composable
fun StoryDrawingCanvasLayer(
    strokes: List<StoryDrawStroke>,
    activeStroke: StoryDrawStroke? = null,
    isDrawingEnabled: Boolean = false,
    activeTool: StoryDrawTool = StoryDrawTool.PEN,
    activeColorArgb: Long = 0xFFFFFFFFL,
    activeStrokeWidth: Float = 10f,
    onStrokeCompleted: (StoryDrawStroke) -> Unit = {},
    modifier: Modifier = Modifier
) {
    var currentPoints by remember { mutableStateOf<List<StoryDrawPoint>>(emptyList()) }
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .then(
                if (isDrawingEnabled) {
                    Modifier.pointerInput(activeTool, activeColorArgb, activeStrokeWidth) {
                        detectDragGestures(
                            onDragStart = { start ->
                                if (size.width > 0 && size.height > 0) {
                                    currentPoints = listOf(
                                        StoryDrawPoint(
                                            (start.x / size.width).coerceIn(0f, 1f),
                                            (start.y / size.height).coerceIn(0f, 1f)
                                        )
                                    )
                                }
                            },
                            onDrag = { change, _ ->
                                change.consume()
                                if (size.width > 0 && size.height > 0) {
                                    val pt = StoryDrawPoint(
                                        (change.position.x / size.width).coerceIn(0f, 1f),
                                        (change.position.y / size.height).coerceIn(0f, 1f)
                                    )
                                    currentPoints = currentPoints + pt
                                }
                            },
                            onDragEnd = {
                                if (currentPoints.size >= 2) {
                                    onStrokeCompleted(
                                        StoryDrawStroke(
                                            tool = activeTool.name,
                                            colorArgb = activeColorArgb,
                                            strokeWidth = activeStrokeWidth,
                                            points = currentPoints
                                        )
                                    )
                                }
                                currentPoints = emptyList()
                            },
                            onDragCancel = { currentPoints = emptyList() }
                        )
                    }
                } else Modifier
            )
    ) {
        val all = buildList {
            addAll(strokes)
            activeStroke?.let(::add)
            if (currentPoints.size >= 2) {
                add(
                    StoryDrawStroke(
                        tool = activeTool.name,
                        colorArgb = activeColorArgb,
                        strokeWidth = activeStrokeWidth,
                        points = currentPoints
                    )
                )
            }
        }
        all.forEach { stroke ->
            if (stroke.points.size < 2) return@forEach
            val path = Path().apply {
                moveTo(stroke.points.first().x * size.width, stroke.points.first().y * size.height)
                for (i in 1 until stroke.points.size) {
                    lineTo(stroke.points[i].x * size.width, stroke.points[i].y * size.height)
                }
            }
            val color = Color(stroke.colorArgb)
            val widthPx = stroke.strokeWidth.dp.toPx().coerceAtLeast(3f)
            when (stroke.tool) {
                StoryDrawTool.MARKER.name -> {
                    drawPath(
                        path = path,
                        color = color.copy(alpha = 0.45f),
                        style = Stroke(width = widthPx * 1.9f, cap = StrokeCap.Butt, join = StrokeJoin.Round)
                    )
                }
                StoryDrawTool.NEON.name -> {
                    drawPath(
                        path = path,
                        color = color.copy(alpha = 0.35f),
                        style = Stroke(width = widthPx * 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = path,
                        color = Color.White,
                        style = Stroke(width = widthPx * 0.72f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                StoryDrawTool.ERASER.name -> {
                    drawPath(
                        path = path,
                        color = Color.Black.copy(alpha = 0.01f),
                        blendMode = BlendMode.Clear,
                        style = Stroke(width = widthPx * 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                else -> {
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }
        }
    }
}

/**
 * Floating drawing toolbar (`Pen`, `Marker`, `Neon`, `Eraser` + size slider + color swatches + Undo/Clear).
 */
@Composable
fun StoryDrawingToolbar(
    activeTool: StoryDrawTool,
    activeColorArgb: Long,
    activeStrokeWidth: Float,
    canUndo: Boolean,
    onToolChange: (StoryDrawTool) -> Unit,
    onColorChange: (Long) -> Unit,
    onWidthChange: (Float) -> Unit,
    onUndo: () -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color.Black.copy(alpha = 0.84f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .testTag("story_drawing_toolbar")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StoryDrawTool.entries.forEach { tool ->
                        val selected = activeTool == tool
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) Color(0xFF0E7C61) else Color.White.copy(alpha = 0.12f),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clickable { onToolChange(tool) }
                                .testTag("story_draw_tool_${tool.name.lowercase()}")
                        ) {
                            Text(
                                text = tool.label,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onUndo, enabled = canUndo) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo",
                            tint = if (canUndo) Color.White else Color.White.copy(alpha = 0.35f)
                        )
                    }
                    TextButton(onClick = onDone) {
                        Text("Done", color = Color(0xFF8EF5C7), fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Size", color = Color.White.copy(alpha = 0.75f), fontSize = 11.sp)
                Slider(
                    value = activeStrokeWidth,
                    onValueChange = onWidthChange,
                    valueRange = 3f..28f,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = onClear) {
                    Text("Clear", color = Color(0xFFFF8A80), fontSize = 11.sp)
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                STORY_DRAW_COLORS.forEach { argb ->
                    val selected = activeColorArgb == argb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (selected) 3.dp else 1.dp,
                                color = if (selected) Color(0xFF8EF5C7) else Color.White.copy(alpha = 0.5f),
                                shape = CircleShape
                            )
                            .clickable { onColorChange(argb) }
                    )
                }
            }
        }
    }
}

/**
 * Interactive Sticker Picker Bottom Sheet supporting all 14 Story sticker types,
 * including zero-permission Photo Picker Cutout sticker.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryInteractiveStickerPickerSheet(
    onAddSticker: (StoryInteractiveSticker) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var pendingType by remember { mutableStateOf<StoryStickerType?>(null) }
    var fieldA by remember { mutableStateOf("") }
    var fieldB by remember { mutableStateOf("") }
    var optionA by remember { mutableStateOf("Yes") }
    var optionB by remember { mutableStateOf("No") }
    var quizOpts by remember { mutableStateOf(listOf("Option 1", "Option 2", "Option 3")) }
    var correctIdx by remember { mutableIntStateOf(0) }
    var sliderEmoji by remember { mutableStateOf("🔥") }

    val cutoutPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val b64 = runCatching { encodeUriToCutoutBase64(context, uri) }.getOrNull()
            if (!b64.isNullOrBlank()) {
                onAddSticker(
                    StoryInteractiveSticker(
                        type = StoryStickerType.CUTOUT.name,
                        title = "Cutout",
                        imageBase64 = b64,
                        yNorm = 0.45f
                    )
                )
                onDismiss()
            } else {
                Toast.makeText(context, "Image load nahi ho saki.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF141B20),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Text(
                text = pendingType?.label ?: "Add Interactive Sticker",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )
            Spacer(Modifier.height(10.dp))

            if (pendingType == null) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.heightIn(max = 380.dp)
                ) {
                    items(StoryStickerType.entries) { type ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                            modifier = Modifier
                                .height(68.dp)
                                .clickable {
                                    when (type) {
                                        StoryStickerType.CUTOUT -> {
                                            cutoutPicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        }
                                        StoryStickerType.FRAME_POLAROID -> {
                                            onAddSticker(
                                                StoryInteractiveSticker(
                                                    type = StoryStickerType.FRAME_POLAROID.name,
                                                    title = "Mera Sukoon",
                                                    yNorm = 0.5f
                                                )
                                            )
                                            onDismiss()
                                        }
                                        else -> {
                                            pendingType = type
                                            fieldA = ""
                                            fieldB = ""
                                        }
                                    }
                                }
                                .testTag("sticker_pick_${type.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(6.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(type.badge, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color(0xFF8EF5C7))
                                Spacer(Modifier.height(2.dp))
                                Text(type.label, fontSize = 11.sp, color = Color.White, textAlign = TextAlign.Center, maxLines = 1)
                            }
                        }
                    }
                }
            } else {
                val pType = pendingType!!
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    OutlinedTextField(
                        value = fieldA,
                        onValueChange = { fieldA = it.take(100) },
                        label = {
                            Text(
                                when (pType) {
                                    StoryStickerType.LOCATION -> "City / Place name"
                                    StoryStickerType.MENTION -> "@username"
                                    StoryStickerType.HASHTAG -> "#hashtag"
                                    StoryStickerType.MUSIC -> "Song title"
                                    StoryStickerType.POLL -> "Ask a poll question"
                                    StoryStickerType.QUESTION -> "Ask me a question"
                                    StoryStickerType.QUIZ -> "Quiz question"
                                    StoryStickerType.EMOJI_SLIDER -> "Slider prompt"
                                    StoryStickerType.COUNTDOWN -> "Event name"
                                    StoryStickerType.LINK -> "Button label"
                                    StoryStickerType.ADD_YOURS -> "Add Yours prompt"
                                    StoryStickerType.REVEAL -> "Hint before reply reveals"
                                    else -> "Label"
                                }
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (pType in setOf(StoryStickerType.MUSIC, StoryStickerType.LINK, StoryStickerType.LOCATION)) {
                        OutlinedTextField(
                            value = fieldB,
                            onValueChange = { fieldB = it.take(200) },
                            label = {
                                Text(
                                    when (pType) {
                                        StoryStickerType.LINK -> "https:// link URL"
                                        StoryStickerType.MUSIC -> "Artist name"
                                        else -> "Short subtitle (optional)"
                                    }
                                )
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (pType == StoryStickerType.POLL) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = optionA, onValueChange = { optionA = it.take(30) }, label = { Text("Option A") }, modifier = Modifier.weight(1f), singleLine = true)
                            OutlinedTextField(value = optionB, onValueChange = { optionB = it.take(30) }, label = { Text("Option B") }, modifier = Modifier.weight(1f), singleLine = true)
                        }
                    }
                    if (pType == StoryStickerType.QUIZ) {
                        quizOpts.forEachIndexed { idx, txt ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                RadioButton(selected = correctIdx == idx, onClick = { correctIdx = idx })
                                OutlinedTextField(
                                    value = txt,
                                    onValueChange = { next ->
                                        quizOpts = quizOpts.toMutableList().also { it[idx] = next.take(40) }
                                    },
                                    label = { Text("Choice ${idx + 1}") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    if (pType == StoryStickerType.EMOJI_SLIDER) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("🔥", "❤️", "😍", "😂", "✨", "🌿").forEach { em ->
                                Surface(
                                    shape = CircleShape,
                                    color = if (sliderEmoji == em) Color(0xFF0E7C61) else Color.White.copy(alpha = 0.12f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clickable { sliderEmoji = em }
                                ) {
                                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                        Text(em, fontSize = 18.sp)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { pendingType = null }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Text("Back")
                        }
                        Button(
                            onClick = {
                                val title = fieldA.trim().ifBlank { pType.label }
                                onAddSticker(
                                    StoryInteractiveSticker(
                                        type = pType.name,
                                        title = title,
                                        subtitle = fieldB.trim(),
                                        optionA = optionA.ifBlank { "Yes" },
                                        optionB = optionB.ifBlank { "No" },
                                        options = if (pType == StoryStickerType.QUIZ) quizOpts else emptyList(),
                                        correctIndex = correctIdx,
                                        emoji = sliderEmoji,
                                        targetMs = if (pType == StoryStickerType.COUNTDOWN) System.currentTimeMillis() + 86_400_000L else 0L,
                                        url = if (pType == StoryStickerType.LINK) fieldB.trim() else "",
                                        yNorm = 0.48f
                                    )
                                )
                                onDismiss()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7C61)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Add", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

/**
 * Renders all 14 interactive Story stickers on both the Editor canvas (draggable/transformable)
 * and the Viewer screen (interactive Poll, Question, Quiz, Slider, Countdown, Link, Reveal, etc.).
 */
@Composable
fun StoryInteractiveStickerOverlay(
    stickers: List<StoryInteractiveSticker>,
    storyId: String,
    currentUserId: String,
    isEditable: Boolean,
    isOwnStory: Boolean,
    firestore: FirebaseFirestore? = null,
    onUpdateSticker: (StoryInteractiveSticker) -> Unit = {},
    onRemoveSticker: (String) -> Unit = {},
    onQuickReplyPrompt: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val interactionVersion by StoryInteractionsStore.version.collectAsState()
    var hasUnlockedReveal by remember(storyId) { mutableStateOf(isOwnStory) }

    // Polaroid frame overlay if present
    val hasPolaroid = stickers.any { it.type == StoryStickerType.FRAME_POLAROID.name }
    if (hasPolaroid) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp, vertical = 72.dp)
                .border(16.dp, Color(0xFFFAF8F5), RoundedCornerShape(8.dp))
                .padding(bottom = 28.dp)
        )
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        stickers.filterNot { it.type == StoryStickerType.FRAME_POLAROID.name }.forEach { sticker ->
            val savedValue = remember(storyId, sticker.id, currentUserId, interactionVersion) {
                StoryInteractionsStore.getSelection(context, storyId, sticker.id, currentUserId)
            }
            val posX = (sticker.xNorm * maxW) - (maxW * 0.34f)
            val posY = (sticker.yNorm * maxH) - 48f
            val baseMod = Modifier
                .offset { androidx.compose.ui.unit.IntOffset(posX.toInt(), posY.toInt()) }
                .graphicsLayer {
                    scaleX = sticker.scale.coerceIn(0.6f, 2.2f)
                    scaleY = sticker.scale.coerceIn(0.6f, 2.2f)
                    rotationZ = sticker.rotationDeg
                }
                .then(
                    if (isEditable) {
                        Modifier.pointerInput(sticker.id) {
                            detectTransformGestures { _, pan, zoom, rot ->
                                onUpdateSticker(
                                    sticker.copy(
                                        xNorm = (sticker.xNorm + pan.x / maxW).coerceIn(0.12f, 0.88f),
                                        yNorm = (sticker.yNorm + pan.y / maxH).coerceIn(0.12f, 0.88f),
                                        scale = (sticker.scale * zoom).coerceIn(0.6f, 2.2f),
                                        rotationDeg = sticker.rotationDeg + rot
                                    )
                                )
                            }
                        }
                    } else Modifier
                )

            Box(modifier = baseMod.widthIn(min = 120.dp, max = 260.dp)) {
                when (sticker.type) {
                    StoryStickerType.POLL.name -> {
                        Surface(shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 4.dp) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(sticker.title.ifBlank { "Poll" }, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    listOf("A" to sticker.optionA, "B" to sticker.optionB).forEach { (key, label) ->
                                        val picked = savedValue == key
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (picked) Color(0xFF0E7C61) else Color(0xFFF0F2F5),
                                            modifier = Modifier
                                                .weight(1f)
                                                .minimumInteractiveComponentSize()
                                                .clickable(enabled = !isEditable) {
                                                    StoryInteractionsStore.saveSelection(context, storyId, sticker.id, currentUserId, key, firestore)
                                                    Toast.makeText(context, "Voted: $label", Toast.LENGTH_SHORT).show()
                                                }
                                        ) {
                                            Text(
                                                text = if (savedValue != null) "$label ${if (picked) "✓" else ""}" else label,
                                                color = if (picked) Color.White else Color.Black,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    StoryStickerType.QUIZ.name -> {
                        Surface(shape = RoundedCornerShape(16.dp), color = Color(0xFF1A1F24), shadowElevation = 4.dp) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Text(sticker.title.ifBlank { "Quiz" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                sticker.options.forEachIndexed { idx, opt ->
                                    val picked = savedValue == idx.toString()
                                    val isCorrect = idx == sticker.correctIndex
                                    val bg = when {
                                        savedValue != null && isCorrect -> Color(0xFF2E7D32)
                                        picked && !isCorrect -> Color(0xFFC62828)
                                        else -> Color.White.copy(alpha = 0.14f)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = bg,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable(enabled = !isEditable) {
                                                StoryInteractionsStore.saveSelection(context, storyId, sticker.id, currentUserId, idx.toString(), firestore)
                                            }
                                    ) {
                                        Text(opt, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp))
                                    }
                                }
                            }
                        }
                    }
                    StoryStickerType.EMOJI_SLIDER.name -> {
                        var sliderVal by remember(savedValue) { mutableFloatStateOf(savedValue?.toFloatOrNull() ?: 0.5f) }
                        Surface(shape = RoundedCornerShape(18.dp), color = Color.White, shadowElevation = 4.dp) {
                            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(sticker.title.ifBlank { "React" }, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(sticker.emoji, fontSize = 18.sp)
                                    Slider(
                                        value = sliderVal,
                                        enabled = !isEditable,
                                        onValueChange = { sliderVal = it },
                                        onValueChangeFinished = {
                                            StoryInteractionsStore.saveSelection(context, storyId, sticker.id, currentUserId, sliderVal.toString(), firestore)
                                        },
                                        modifier = Modifier.width(150.dp)
                                    )
                                }
                            }
                        }
                    }
                    StoryStickerType.QUESTION.name -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            shadowElevation = 4.dp,
                            modifier = Modifier.clickable(enabled = !isEditable) {
                                onQuickReplyPrompt("Q: ${sticker.title} → ")
                            }
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text("QUESTION", color = Color(0xFF0E7C61), fontSize = 10.sp, fontWeight = FontWeight.ExtraBold)
                                Text(sticker.title.ifBlank { "Ask me anything" }, color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text("Tap to reply...", color = Color.Gray, fontSize = 11.sp)
                            }
                        }
                    }
                    StoryStickerType.COUNTDOWN.name -> {
                        val remHrs = ((sticker.targetMs - System.currentTimeMillis()).coerceAtLeast(0L) / 3_600_000L)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF2B1055),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f))
                        ) {
                            Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(sticker.title.ifBlank { "Countdown" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                Text("${remHrs}h left", color = Color(0xFF8EF5C7), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            }
                        }
                    }
                    StoryStickerType.LINK.name -> {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = Color.White,
                            modifier = Modifier.clickable(enabled = !isEditable && sticker.url.startsWith("https://")) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sticker.url)))
                                }
                            }
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Link, contentDescription = null, tint = Color(0xFF007AFF), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(sticker.title.ifBlank { "Open link" }, color = Color(0xFF007AFF), fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
                            }
                        }
                    }
                    StoryStickerType.REVEAL.name -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.Black.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                            modifier = Modifier.clickable(enabled = !isEditable) {
                                hasUnlockedReveal = true
                                onQuickReplyPrompt("Reveal reply: ")
                            }
                        ) {
                            Column(
                                Modifier
                                    .padding(12.dp)
                                    .then(if (!hasUnlockedReveal && !isEditable) Modifier.blur(6.dp) else Modifier),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Rounded.VisibilityOff, contentDescription = null, tint = Color(0xFF8EF5C7), modifier = Modifier.size(18.dp))
                                Text(sticker.title.ifBlank { "Reply to reveal" }, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                    StoryStickerType.CUTOUT.name -> {
                        val bmp = remember(sticker.imageBase64) {
                            sticker.imageBase64?.let { raw ->
                                runCatching {
                                    val bytes = Base64.decode(raw, Base64.DEFAULT)
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                }.getOrNull()
                            }
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Cutout sticker",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .size(120.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(2.dp, Color.White, RoundedCornerShape(14.dp))
                            )
                        }
                    }
                    StoryStickerType.ADD_YOURS.name -> {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White,
                            modifier = Modifier.clickable(enabled = !isEditable) {
                                onQuickReplyPrompt("Add Yours: ${sticker.title}")
                            }
                        ) {
                            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = Color(0xFFFF2D55), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Add yours · ${sticker.title}", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                    else -> {
                        // LOCATION, MENTION, HASHTAG, MUSIC
                        val prefix = when (sticker.type) {
                            StoryStickerType.LOCATION.name -> "📍 "
                            StoryStickerType.MENTION.name -> "@"
                            StoryStickerType.HASHTAG.name -> "#"
                            StoryStickerType.MUSIC.name -> "🎵 "
                            else -> ""
                        }
                        Surface(shape = RoundedCornerShape(14.dp), color = Color.White.copy(alpha = 0.94f), shadowElevation = 3.dp) {
                            Text(
                                text = "$prefix${sticker.title.removePrefix("@").removePrefix("#")}",
                                color = Color(0xFF0E7C61),
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
                if (isEditable) {
                    IconButton(
                        onClick = { onRemoveSticker(sticker.id) },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .offset(x = 12.dp, y = (-12).dp)
                    ) {
                        Box(
                            Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.78f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove sticker", tint = Color.White, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Create mode gradient text-card composer that renders a crisp bitmap URI straight into the Story editor.
 */
@Composable
fun StoryCreateCardDialog(
    onCreated: (Uri, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var gradientIdx by remember { mutableIntStateOf(0) }
    var align by remember { mutableStateOf(StoryTextAlign.CENTER) }
    var bgBox by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(CREATE_CARD_GRADIENTS[gradientIdx]))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color.White)
                }
                Row {
                    IconButton(onClick = { bgBox = !bgBox }) {
                        Icon(Icons.Rounded.Highlight, contentDescription = "Toggle text box", tint = if (bgBox) Color(0xFF8EF5C7) else Color.White)
                    }
                    IconButton(onClick = {
                        align = when (align) {
                            StoryTextAlign.LEFT -> StoryTextAlign.CENTER
                            StoryTextAlign.CENTER -> StoryTextAlign.RIGHT
                            StoryTextAlign.RIGHT -> StoryTextAlign.LEFT
                        }
                    }) {
                        Icon(
                            when (align) {
                                StoryTextAlign.LEFT -> Icons.AutoMirrored.Rounded.FormatAlignLeft
                                StoryTextAlign.RIGHT -> Icons.AutoMirrored.Rounded.FormatAlignRight
                                StoryTextAlign.CENTER -> Icons.Rounded.FormatAlignCenter
                            },
                            contentDescription = "Alignment",
                            tint = Color.White
                        )
                    }
                }
                Button(
                    onClick = {
                        val content = text.trim().ifBlank { "Mera Sukoon ✨" }
                        val uri = renderGradientCardToUri(context, content, CREATE_CARD_GRADIENTS[gradientIdx], bgBox)
                        if (uri != null) {
                            onCreated(uri, content)
                        } else {
                            Toast.makeText(context, "Card create nahi ho saka.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black)
                ) {
                    Text("Next", fontWeight = FontWeight.Bold)
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(220) },
                placeholder = { Text("Tap to type...", color = Color.White.copy(alpha = 0.7f), fontSize = 24.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth()) },
                textStyle = LocalTextStyle.current.copy(
                    color = Color.White,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    textAlign = when (align) {
                        StoryTextAlign.LEFT -> TextAlign.Start
                        StoryTextAlign.RIGHT -> TextAlign.End
                        StoryTextAlign.CENTER -> TextAlign.Center
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = Color.Transparent,
                    unfocusedBorderColor = Color.Transparent,
                    focusedContainerColor = if (bgBox) Color.Black.copy(alpha = 0.45f) else Color.Transparent,
                    unfocusedContainerColor = if (bgBox) Color.Black.copy(alpha = 0.38f) else Color.Transparent,
                    cursorColor = Color.White
                ),
                modifier = Modifier.align(Alignment.Center).fillMaxWidth()
            )

            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CREATE_CARD_GRADIENTS.forEachIndexed { idx, colors ->
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(colors))
                            .border(
                                if (gradientIdx == idx) 3.dp else 1.dp,
                                Color.White,
                                CircleShape
                            )
                            .clickable { gradientIdx = idx }
                    )
                }
            }
        }
    }
}

/**
 * Story Privacy & Audience Settings Bottom Sheet:
 * Your Story / Close Friends, Hide story from, Save story to archive (ON/OFF),
 * Allow message replies (Everyone / Followers you follow back / Off),
 * Allow sharing to Story, Allow sharing as message.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryPrivacySettingsSheet(
    currentSettings: StoryPrivacySettings,
    availableFriends: List<Pair<String, String>>,
    onSave: (StoryPrivacySettings) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember { mutableStateOf(currentSettings) }
    var editingListMode by remember { mutableStateOf<String?>(null) } // "CLOSE" | "HIDE"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF131A1F),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Story Privacy & Archive", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            if (editingListMode != null) {
                val isClose = editingListMode == "CLOSE"
                val selectedSet = if (isClose) draft.closeFriendsIds.toSet() else draft.hideStoryFromIds.toSet()
                Text(if (isClose) "Close Friends list" else "Hide story from", color = Color(0xFF8EF5C7), fontWeight = FontWeight.Bold)
                if (availableFriends.isEmpty()) {
                    Text("No followers/friends cached yet.", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                } else {
                    availableFriends.forEach { (uid, label) ->
                        val checked = uid in selectedSet
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val next = if (checked) selectedSet - uid else selectedSet + uid
                                    draft = if (isClose) draft.copy(closeFriendsIds = next.toList())
                                    else draft.copy(hideStoryFromIds = next.toList())
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Spacer(Modifier.width(8.dp))
                            Text(label, color = Color.White, maxLines = 1)
                        }
                    }
                }
                Button(onClick = { editingListMode = null }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Done")
                }
            } else {
                Text("Audience", fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("YOUR_STORY" to "Your Story", "CLOSE_FRIENDS" to "Close Friends").forEach { (key, label) ->
                        FilterChip(
                            selected = draft.audience == key,
                            onClick = { draft = draft.copy(audience = key) },
                            label = { Text(label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { editingListMode = "CLOSE" }, modifier = Modifier.weight(1f)) {
                        Text("Close Friends (${draft.closeFriendsIds.size})", maxLines = 1, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { editingListMode = "HIDE" }, modifier = Modifier.weight(1f)) {
                        Text("Hide from (${draft.hideStoryFromIds.size})", maxLines = 1, fontSize = 12.sp)
                    }
                }

                HorizontalDivider(color = Color.White.copy(alpha = 0.12f))

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("Save story to archive", fontWeight = FontWeight.SemiBold, color = Color.White)
                        Text(
                            if (draft.saveToArchive) "ON · Saved privately after 24h" else "OFF · Expires & deletes after 24h",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.65f)
                        )
                    }
                    Switch(checked = draft.saveToArchive, onCheckedChange = { draft = draft.copy(saveToArchive = it) })
                }

                Text("Allow message replies", fontWeight = FontWeight.SemiBold, color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    listOf(
                        "EVERYONE" to "Everyone",
                        "FOLLOWING_BACK" to "Followers you follow back",
                        "OFF" to "Off"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = draft.allowReplies == key,
                            onClick = { draft = draft.copy(allowReplies = key) },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Allow sharing to Story", color = Color.White)
                    Switch(checked = draft.allowShareToStory, onCheckedChange = { draft = draft.copy(allowShareToStory = it) })
                }
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Allow sharing as message", color = Color.White)
                    Switch(checked = draft.allowShareAsMessage, onCheckedChange = { draft = draft.copy(allowShareAsMessage = it) })
                }

                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { onSave(draft); onDismiss() },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7C61)),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Save Privacy Settings", fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/**
 * 15-minute post-publish overlay editor (never resets views, likes, replies, or shares).
 */
@Composable
fun StoryEditOverlaysDialog(
    story: StoryItem,
    onSave: (caption: String, overlayText: String?, align: String, bgBox: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var caption by remember { mutableStateOf(story.caption) }
    var overlayText by remember { mutableStateOf(story.overlayText.orEmpty()) }
    var align by remember { mutableStateOf(story.overlayTextAlign.ifBlank { "CENTER" }) }
    var bgBox by remember { mutableStateOf(story.overlayTextBgBox) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Overlays (${story.remainingEditMinutes()}m left)", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Updates text overlays without resetting views (${story.viewerIds.size}) or likes (${story.likes.size}).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = overlayText,
                    onValueChange = { overlayText = it.take(200) },
                    label = { Text("Overlay text") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it.take(300) },
                    label = { Text("Caption") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = bgBox, onClick = { bgBox = !bgBox }, label = { Text("Text Box") })
                    FilterChip(
                        selected = false,
                        onClick = {
                            align = when (align) {
                                "LEFT" -> "CENTER"
                                "CENTER" -> "RIGHT"
                                else -> "LEFT"
                            }
                        },
                        label = { Text("Align: $align") }
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(caption.trim(), overlayText.trim().takeIf { it.isNotBlank() }, align, bgBox)
                onDismiss()
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Stitches 2–4 gallery photos into a clean vertical/2x2 Layout collage bitmap saved to cache URI.
 */
suspend fun buildLayoutCollageUri(context: Context, uris: List<Uri>): Uri? = withContext(Dispatchers.IO) {
    if (uris.isEmpty()) return@withContext null
    runCatching {
        val w = 720
        val h = 1280
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(out)
        canvas.drawColor(android.graphics.Color.BLACK)
        val paint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG or AndroidPaint.FILTER_BITMAP_FLAG)
        val rects = when (uris.size) {
            1 -> listOf(RectF(0f, 0f, w.toFloat(), h.toFloat()))
            2 -> listOf(RectF(0f, 0f, w.toFloat(), h / 2f - 3f), RectF(0f, h / 2f + 3f, w.toFloat(), h.toFloat()))
            3 -> listOf(
                RectF(0f, 0f, w / 2f - 3f, h / 2f - 3f),
                RectF(w / 2f + 3f, 0f, w.toFloat(), h / 2f - 3f),
                RectF(0f, h / 2f + 3f, w.toFloat(), h.toFloat())
            )
            else -> listOf(
                RectF(0f, 0f, w / 2f - 3f, h / 2f - 3f),
                RectF(w / 2f + 3f, 0f, w.toFloat(), h / 2f - 3f),
                RectF(0f, h / 2f + 3f, w / 2f - 3f, h.toFloat()),
                RectF(w / 2f + 3f, h / 2f + 3f, w.toFloat(), h.toFloat())
            )
        }
        uris.take(4).forEachIndexed { idx, uri ->
            val src = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return@forEachIndexed
            val dst = rects[idx]
            canvas.drawBitmap(src, Rect(0, 0, src.width, src.height), dst, paint)
            src.recycle()
        }
        val file = File(context.cacheDir, "story_layout_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { out.compress(Bitmap.CompressFormat.JPEG, 88, it) }
        out.recycle()
        Uri.fromFile(file)
    }.getOrNull()
}

private fun renderGradientCardToUri(
    context: Context,
    text: String,
    colors: List<Color>,
    bgBox: Boolean
): Uri? = runCatching {
    val w = 720
    val h = 1280
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bmp)
    val shader = android.graphics.LinearGradient(
        0f, 0f, 0f, h.toFloat(),
        colors.first().toArgb(), colors.last().toArgb(),
        android.graphics.Shader.TileMode.CLAMP
    )
    val bgPaint = AndroidPaint().apply { this.shader = shader }
    canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bgPaint)
    val textPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 54f
        textAlign = AndroidPaint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    val lines = text.chunked(24).take(6)
    val startY = (h / 2f) - ((lines.size - 1) * 38f)
    if (bgBox) {
        val boxPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.argb(120, 0, 0, 0)
        }
        canvas.drawRoundRect(
            RectF(72f, startY - 70f, w - 72f, startY + (lines.size - 1) * 76f + 36f),
            32f, 32f, boxPaint
        )
    }
    lines.forEachIndexed { i, line ->
        canvas.drawText(line, w / 2f, startY + i * 76f, textPaint)
    }
    val file = File(context.cacheDir, "story_card_${System.currentTimeMillis()}.jpg")
    FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    bmp.recycle()
    Uri.fromFile(file)
}.getOrNull()

private fun encodeUriToCutoutBase64(context: Context, uri: Uri): String? = runCatching {
    val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: return null
    val scale = (320f / maxOf(bmp.width, bmp.height).coerceAtLeast(1)).coerceAtMost(1f)
    val resized = Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true)
    if (resized !== bmp) bmp.recycle()
    val out = ByteArrayOutputStream()
    resized.compress(Bitmap.CompressFormat.PNG, 85, out)
    resized.recycle()
    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()
