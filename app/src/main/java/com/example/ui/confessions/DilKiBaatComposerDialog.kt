package com.example.ui.confessions

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import com.example.ui.stories.AlbumCoverArt
import com.example.ui.stories.MusicLyricFontStyle
import com.example.ui.stories.StoryMusicPickerSheet
import com.example.ui.stories.StoryMusicSelection
import com.example.ui.stories.prefetchDefaultItunesSongs
import kotlinx.coroutines.launch

@Composable
fun DilKiBaatComposerDialog(
    onDismiss: () -> Unit,
    onPublish: (
        text: String,
        moodTag: String,
        theme: SukoonBackgroundTheme,
        customImageBase64: String?,
        effect: SukoonParticleEffect,
        fontStyle: SukoonFontStyle,
        music: StoryMusicSelection?,
        onSuccess: () -> Unit
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var confessionText by remember { mutableStateOf("") }
    var selectedMood by remember { mutableStateOf(SUKOON_MOOD_TAGS.first()) }
    var selectedTheme by remember { mutableStateOf(SukoonBackgroundTheme.SHAAM_CHAI_MOON) }
    var customImageBase64 by remember { mutableStateOf<String?>(null) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var selectedEffect by remember { mutableStateOf(SukoonParticleEffect.FIREFLIES) }
    var selectedFont by remember { mutableStateOf(SukoonFontStyle.POETIC_ITALIC) }
    var selectedMusic by remember { mutableStateOf<StoryMusicSelection?>(null) }
    var showMusicPicker by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        prefetchDefaultItunesSongs()
    }

    // Zero-permission Photo Picker per Google Play Policy
    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isProcessingPhoto = true
                val encoded = compressConfessionGalleryPhotoToBase64(context, uri)
                if (encoded != null) {
                    customImageBase64 = encoded
                    selectedTheme = SukoonBackgroundTheme.CUSTOM_GALLERY
                }
                isProcessingPhoto = false
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                @Suppress("DEPRECATION")
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
                ViewCompat.requestApplyInsets(dialogView)
            }
        }
        BackHandler { onDismiss() }

        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag("confession_composer_fullscreen"),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 2.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(start = 8.dp)) {
                            Text("Dil Ki Baat Studio ✨", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                text = "Aapka naam hamesha 'Ek Anjaan Saathi' dikhega",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.88f)
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("confession_composer_close_button")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close")
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Live Animated Card Studio Preview
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 170.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.dp, selectedTheme.accentColor.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                ) {
                    SukoonCardBackgroundLayer(
                        theme = selectedTheme,
                        customImageBase64 = customImageBase64,
                        modifier = Modifier.matchParentSize()
                    )
                    SukoonLiveParticleCanvas(
                        effect = selectedEffect,
                        modifier = Modifier.matchParentSize()
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "🕊️ Ek Anjaan Saathi",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                            Surface(
                                color = Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = selectedMood,
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }

                        Text(
                            text = confessionText.ifBlank { "Yahan apne dil ki baat likhein..." },
                            style = selectedFont.toTextStyle(16f),
                            color = if (confessionText.isBlank()) Color.White.copy(alpha = 0.65f) else Color.White,
                            modifier = Modifier.padding(vertical = 6.dp)
                        )

                        selectedMusic?.let { music ->
                            if (music.showLyrics && !music.lyricsText.isNullOrBlank()) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.36f),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = music.lyricsText,
                                        style = MusicLyricFontStyle.fromId(music.fontStyle).toTextStyle(13f),
                                        color = Color.White.copy(alpha = 0.94f),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    )
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color.Black.copy(alpha = 0.35f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                AlbumCoverArt(coverUrl = music.coverUrl, size = 24.dp)
                                Text(
                                    text = "${music.title} • ${music.artist}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Confession Text Input
                OutlinedTextField(
                    value = confessionText,
                    onValueChange = { if (it.length <= 600) confessionText = it },
                    placeholder = { Text("Yahan apne dil ki baat likhein...") },
                    minLines = 3,
                    maxLines = 7,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("confession_input")
                )

                Text(
                    text = "${confessionText.length}/600",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.outline
                )

                // Mood Tags Selector
                StudioSectionLabel("Mood Tag")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SUKOON_MOOD_TAGS) { mood ->
                        FilterChip(
                            selected = selectedMood == mood,
                            onClick = { selectedMood = mood },
                            label = { Text(mood, fontSize = 12.sp) }
                        )
                    }
                }

                // 8+ Aesthetic Thumbnails + Custom Gallery Photo
                StudioSectionLabel("Aesthetic Thumbnail")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(SukoonBackgroundTheme.BUILTIN_THEMES) { theme ->
                        val isSelected = selectedTheme == theme
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(84.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { selectedTheme = theme }
                                .padding(vertical = 4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp, 46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Brush.linearGradient(theme.colors))
                                    .border(
                                        width = if (isSelected) 2.5.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.25f),
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(theme.emoji, fontSize = 18.sp)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = theme.label,
                                fontSize = 10.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                lineHeight = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    item {
                        val isCustom = selectedTheme == SukoonBackgroundTheme.CUSTOM_GALLERY && customImageBase64 != null
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(84.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    galleryPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .padding(vertical = 4.dp)
                                .testTag("confession_gallery_photo_button")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp, 46.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .border(
                                        width = if (isCustom) 2.5.dp else 1.dp,
                                        color = if (isCustom) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                        shape = RoundedCornerShape(12.dp)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (isProcessingPhoto) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Default.Image, contentDescription = "Custom Gallery Photo")
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Gallery Photo 🖼️",
                                fontSize = 10.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                lineHeight = 12.sp,
                                fontWeight = if (isCustom) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                // Live Canvas Particle Effects Selector
                StudioSectionLabel("Live Animation Effect")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SukoonParticleEffect.entries) { effect ->
                        FilterChip(
                            selected = selectedEffect == effect,
                            onClick = { selectedEffect = effect },
                            leadingIcon = if (selectedEffect == effect) {
                                { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            label = { Text(effect.label, fontSize = 12.sp) }
                        )
                    }
                }

                // 4 Stylish Font Selectors
                StudioSectionLabel("Font Style")
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(SukoonFontStyle.entries) { font ->
                        FilterChip(
                            selected = selectedFont == font,
                            onClick = { selectedFont = font },
                            label = {
                                Text(
                                    text = font.label,
                                    style = font.toTextStyle(13f)
                                )
                            }
                        )
                    }
                }

                // 🎵 Add Background Music (Fast iTunes Search & Trimmer)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showMusicPicker = true }
                        .testTag("confession_add_music_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (selectedMusic != null) {
                            AlbumCoverArt(coverUrl = selectedMusic?.coverUrl, size = 38.dp)
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color.White)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedMusic?.title ?: "🎵 Add Background Music",
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = selectedMusic?.let { "${it.artist} • ${(it.durationMs / 1000)}s clip" }
                                    ?: "Search any song or pick from phone",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (selectedMusic != null) {
                            IconButton(onClick = { selectedMusic = null }) {
                                Icon(Icons.Default.Close, contentDescription = "Remove Music")
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        onPublish(
                            confessionText,
                            selectedMood,
                            selectedTheme,
                            customImageBase64,
                            selectedEffect,
                            selectedFont,
                            selectedMusic
                        ) {
                            confessionText = ""
                            onDismiss()
                        }
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("publish_confession_button")
                ) {
                    Text("Anonymously Share Karein ✨", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showMusicPicker) {
        StoryMusicPickerSheet(
            currentSelection = selectedMusic,
            onSelectMusic = { music ->
                selectedMusic = music
                showMusicPicker = false
            },
            onDismiss = { showMusicPicker = false }
        )
    }
}

@Composable
private fun StudioSectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary
    )
}
