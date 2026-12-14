package com.example.ui.stories

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.sin

data class StoryMusicSelection(
    val title: String,
    val artist: String,
    val streamUrl: String? = null,
    val audioBase64: String? = null,
    val startMs: Long = 0L,
    val synthPresetIndex: Int = 0
)

data class OnlineMusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val mood: String,
    val durationLabel: String,
    val streamUrl: String,
    val synthPresetIndex: Int
)

val SOOTHING_ONLINE_TRACKS = listOf(
    OnlineMusicTrack(
        id = "baarish",
        title = "Baarish Ki Boondein",
        artist = "Sukoon Monsoon",
        mood = "Calm & Rainy",
        durationLabel = "0:30",
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
        synthPresetIndex = 0
    ),
    OnlineMusicTrack(
        id = "bansuri",
        title = "Bansuri Sukoon",
        artist = "Flute Serenade",
        mood = "Peaceful Flute",
        durationLabel = "0:30",
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
        synthPresetIndex = 1
    ),
    OnlineMusicTrack(
        id = "raat_piano",
        title = "Raat Ka Piano",
        artist = "Midnight Keys",
        mood = "Soft Piano",
        durationLabel = "0:30",
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3",
        synthPresetIndex = 2
    ),
    OnlineMusicTrack(
        id = "dil_se_lofi",
        title = "Dil Se Lo-Fi",
        artist = "Chai & Chill",
        mood = "Lo-Fi Beats",
        durationLabel = "0:30",
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3",
        synthPresetIndex = 3
    ),
    OnlineMusicTrack(
        id = "sufi_shaam",
        title = "Sufi Shaam",
        artist = "Noor Ensemble",
        mood = "Soulful Acoustic",
        durationLabel = "0:30",
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-5.mp3",
        synthPresetIndex = 4
    ),
    OnlineMusicTrack(
        id = "acoustic_morning",
        title = "Acoustic Morning",
        artist = "Subah Collective",
        mood = "Fresh & Warm",
        durationLabel = "0:30",
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-6.mp3",
        synthPresetIndex = 5
    ),
    OnlineMusicTrack(
        id = "chaandni_nights",
        title = "Chaandni Nights",
        artist = "Sitar Lo-Fi",
        mood = "Dreamy",
        durationLabel = "0:30",
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-8.mp3",
        synthPresetIndex = 6
    )
)

/**
 * Plays either a streamed online music URL, a local/Base64 audio clip, or falls back smoothly to
 * a built-in soothing polyphonic ambient synth tone generator so music stories ALWAYS have audio.
 */
class StoryAudioPlayerController(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var synthJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var isCurrentlyPaused: Boolean = false
    private val scope = CoroutineScope(Dispatchers.Main)

    fun start(
        streamUrl: String?,
        audioBase64: String?,
        localUri: Uri? = null,
        startMs: Long = 0L,
        synthPresetIndex: Int = 0
    ) {
        stop()
        isCurrentlyPaused = false

        try {
            when {
                localUri != null -> {
                    playWithMediaPlayer(
                        setup = { setDataSource(context, localUri) },
                        seekMs = startMs.toInt().coerceAtLeast(0),
                        fallbackPreset = synthPresetIndex
                    )
                }
                !audioBase64.isNullOrBlank() -> {
                    val bytes = Base64.decode(audioBase64, Base64.DEFAULT)
                    val dir = File(context.cacheDir, "story_music_cache").apply { mkdirs() }
                    val file = File(dir, "clip_${audioBase64.hashCode()}.m4a")
                    if (!file.exists() || file.length().toInt() != bytes.size) {
                        FileOutputStream(file).use { it.write(bytes) }
                    }
                    playWithMediaPlayer(
                        setup = { setDataSource(file.absolutePath) },
                        seekMs = 0,
                        fallbackPreset = synthPresetIndex
                    )
                }
                !streamUrl.isNullOrBlank() -> {
                    playWithMediaPlayer(
                        setup = { setDataSource(streamUrl) },
                        seekMs = startMs.toInt().coerceAtLeast(0),
                        fallbackPreset = synthPresetIndex
                    )
                }
                else -> {
                    startAmbientSynth(synthPresetIndex)
                }
            }
        } catch (_: Exception) {
            startAmbientSynth(synthPresetIndex)
        }
    }

    private fun playWithMediaPlayer(
        setup: MediaPlayer.() -> Unit,
        seekMs: Int,
        fallbackPreset: Int
    ) {
        val player = MediaPlayer()
        mediaPlayer = player
        var prepared = false

        val fallbackTimer = scope.launch {
            kotlinx.coroutines.delay(2800L)
            if (!prepared && mediaPlayer === player) {
                runCatching { player.release() }
                mediaPlayer = null
                startAmbientSynth(fallbackPreset)
            }
        }

        player.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        player.isLooping = true
        player.setOnPreparedListener { mp ->
            prepared = true
            fallbackTimer.cancel()
            if (seekMs > 0 && mp.duration > seekMs + 1000) {
                runCatching { mp.seekTo(seekMs) }
            }
            if (!isCurrentlyPaused) {
                runCatching { mp.start() }
            }
        }
        player.setOnErrorListener { mp, _, _ ->
            fallbackTimer.cancel()
            runCatching { mp.release() }
            if (mediaPlayer === mp) mediaPlayer = null
            startAmbientSynth(fallbackPreset)
            true
        }
        try {
            player.setup()
            player.prepareAsync()
        } catch (_: Exception) {
            fallbackTimer.cancel()
            runCatching { player.release() }
            mediaPlayer = null
            startAmbientSynth(fallbackPreset)
        }
    }

    private fun startAmbientSynth(presetIndex: Int) {
        synthJob?.cancel()
        val sampleRate = 22050
        val chords = when (presetIndex % 4) {
            0 -> arrayOf(doubleArrayOf(261.63, 329.63, 392.00), doubleArrayOf(220.00, 261.63, 329.63))
            1 -> arrayOf(doubleArrayOf(293.66, 369.99, 440.00), doubleArrayOf(246.94, 293.66, 369.99))
            2 -> arrayOf(doubleArrayOf(246.94, 311.13, 392.00), doubleArrayOf(196.00, 246.94, 329.63))
            else -> arrayOf(doubleArrayOf(220.00, 277.18, 329.63), doubleArrayOf(174.61, 220.00, 261.63))
        }
        synthJob = scope.launch(Dispatchers.IO) {
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(2048)

            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            audioTrack = track
            runCatching { track.play() }

            val chunkSamples = 1024
            val buffer = ShortArray(chunkSamples)
            var sampleOffset = 0L
            while (isActive) {
                if (isCurrentlyPaused) {
                    kotlinx.coroutines.delay(80L)
                    continue
                }
                val chordIdx = ((sampleOffset / (sampleRate * 3L)) % chords.size).toInt()
                val freqs = chords[chordIdx]
                for (i in 0 until chunkSamples) {
                    val t = (sampleOffset + i).toDouble() / sampleRate.toDouble()
                    val env = 0.72 + 0.28 * sin(2.0 * PI * 0.25 * t)
                    var wave = 0.0
                    for (f in freqs) {
                        wave += sin(2.0 * PI * f * t)
                    }
                    val sample = (wave / freqs.size) * env * 0.28 * Short.MAX_VALUE
                    buffer[i] = sample.toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                }
                sampleOffset += chunkSamples
                runCatching { track.write(buffer, 0, chunkSamples) }
            }
            runCatching {
                track.stop()
                track.release()
            }
        }
    }

    fun setPaused(paused: Boolean) {
        isCurrentlyPaused = paused
        val mp = mediaPlayer ?: return
        runCatching {
            if (paused && mp.isPlaying) {
                mp.pause()
            } else if (!paused && !mp.isPlaying) {
                mp.start()
            }
        }
    }

    fun stop() {
        synthJob?.cancel()
        synthJob = null
        audioTrack?.let { tr ->
            runCatching {
                tr.pause()
                tr.flush()
                tr.release()
            }
        }
        audioTrack = null
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.release()
            }
        }
        mediaPlayer = null
    }
}

private data class LocalAudioMeta(
    val title: String,
    val artist: String,
    val durationMs: Long
)

private suspend fun inspectLocalAudioUri(context: Context, uri: Uri): LocalAudioMeta = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(context, uri)
        val rawTitle = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() } ?: "My Phone Song"
        val rawArtist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() } ?: "Local Audio"
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            ?.toLongOrNull()?.coerceAtLeast(3_000L) ?: 15_000L
        LocalAudioMeta(rawTitle.take(60), rawArtist.take(40), durationMs)
    } catch (_: Exception) {
        LocalAudioMeta("My Phone Song", "Local Audio", 15_000L)
    } finally {
        runCatching { retriever.release() }
    }
}

private suspend fun extractTrimmedPhoneAudioBase64(
    context: Context,
    uri: Uri,
    startMs: Long,
    clipDurationMs: Long = 15_000L
): String? = withContext(Dispatchers.IO) {
    val outFile = File(context.cacheDir, "trimmed_audio_${System.currentTimeMillis()}.m4a")
    val extractor = MediaExtractor()
    var muxer: MediaMuxer? = null
    try {
        extractor.setDataSource(context, uri, null)
        var audioTrackIndex = -1
        var format: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            val mime = f.getString(MediaFormat.KEY_MIME) ?: ""
            if (mime.startsWith("audio/")) {
                audioTrackIndex = i
                format = f
                break
            }
        }
        if (audioTrackIndex < 0 || format == null) {
            return@withContext readRawAudioFallback(context, uri)
        }
        val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
        // Fast MediaMuxer trim works cleanly for AAC / MP4 audio
        if (mime == MediaFormat.MIMETYPE_AUDIO_AAC || mime.contains("mp4")) {
            extractor.selectTrack(audioTrackIndex)
            muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            val muxTrack = muxer.addTrack(format)
            muxer.start()

            val startUs = startMs.coerceAtLeast(0L) * 1000L
            val endUs = startUs + clipDurationMs.coerceIn(5_000L, 30_000L) * 1000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val buffer = java.nio.ByteBuffer.allocate(128 * 1024)
            val bufferInfo = android.media.MediaCodec.BufferInfo()
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val pts = extractor.sampleTime
                if (pts > endUs) break
                if (pts >= startUs) {
                    bufferInfo.offset = 0
                    bufferInfo.size = sampleSize
                    bufferInfo.presentationTimeUs = (pts - startUs).coerceAtLeast(0L)
                    bufferInfo.flags = extractor.sampleFlags
                    muxer.writeSampleData(muxTrack, buffer, bufferInfo)
                }
                extractor.advance()
            }
            muxer.stop()
            muxer.release()
            muxer = null

            val bytes = outFile.readBytes()
            if (bytes.isNotEmpty() && bytes.size <= 350_000) {
                return@withContext Base64.encodeToString(bytes, Base64.NO_WRAP)
            }
        }
        readRawAudioFallback(context, uri)
    } catch (_: Exception) {
        readRawAudioFallback(context, uri)
    } finally {
        runCatching { extractor.release() }
        runCatching { muxer?.release() }
        runCatching { outFile.delete() }
    }
}

private fun readRawAudioFallback(context: Context, uri: Uri): String? {
    return try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(350_000)
            val read = stream.read(buf)
            if (read > 0) buf.copyOf(read) else null
        }
        bytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) }
    } catch (_: Exception) {
        null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryMusicPickerSheet(
    currentSelection: StoryMusicSelection?,
    onSelectMusic: (StoryMusicSelection?) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { StoryAudioPlayerController(context) }

    DisposableEffect(Unit) {
        onDispose { player.stop() }
    }

    var searchQuery by remember { mutableStateOf("") }
    var playingTrackId by remember { mutableStateOf<String?>(null) }

    // Local phone audio state
    var localUri by remember { mutableStateOf<Uri?>(null) }
    var localMeta by remember { mutableStateOf<LocalAudioMeta?>(null) }
    var localStartMs by remember { mutableLongStateOf(0L) }
    var localClipSec by remember { mutableIntStateOf(15) }
    var isProcessingLocal by remember { mutableStateOf(false) }

    // Zero-permission OpenDocument picker per Google Play Policy
    val phoneAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            localUri = uri
            localStartMs = 0L
            scope.launch {
                val meta = inspectLocalAudioUri(context, uri)
                localMeta = meta
                localClipSec = ((meta.durationMs / 1000L).toInt()).coerceIn(5, 30).coerceAtMost(15)
                playingTrackId = "local_preview"
                player.start(streamUrl = null, audioBase64 = null, localUri = uri, startMs = 0L)
            }
        }
    }

    val filteredTracks = remember(searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) SOOTHING_ONLINE_TRACKS
        else SOOTHING_ONLINE_TRACKS.filter {
            it.title.lowercase().contains(q) ||
                it.artist.lowercase().contains(q) ||
                it.mood.lowercase().contains(q)
        }
    }

    ModalBottomSheet(
        onDismissRequest = {
            player.stop()
            onDismiss()
        },
        containerColor = Color(0xFF131A1E),
        contentColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.MusicNote, contentDescription = null, tint = Color(0xFF26A69A))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Add Story Music 🎵",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                if (currentSelection != null) {
                    TextButton(
                        onClick = {
                            player.stop()
                            onSelectMusic(null)
                            onDismiss()
                        }
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = Color(0xFFFF8A80), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Remove", color = Color(0xFFFF8A80))
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search mood, song, bansuri, lo-fi...", color = Color.White.copy(alpha = 0.55f)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.7f)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", tint = Color.White)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF26A69A),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("music_search_input")
            )

            // Pick Song from Phone 📁 (Zero-permission OpenDocument)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF1F2C34),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { phoneAudioLauncher.launch(arrayOf("audio/*")) }
                    .testTag("pick_phone_music_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Brush.linearGradient(listOf(Color(0xFF008069), Color(0xFF26C6DA)))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.FolderOpen, contentDescription = null, tint = Color.White)
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pick Song from Phone 📁",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            text = "Apne phone ki koi bhi MP3 / M4A audio (max 30s trim) chunein",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            // Local Audio Segment Trimmer when user picks a phone song
            if (localUri != null && localMeta != null) {
                val meta = localMeta!!
                val maxStart = (meta.durationMs - (localClipSec * 1000L)).coerceAtLeast(0L)
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF1A3130),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.AudioFile, contentDescription = null, tint = Color(0xFF80CBC4))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(meta.title, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "Start: ${localStartMs / 1000}s • Clip: ${localClipSec}s / ${meta.durationMs / 1000}s",
                                    color = Color(0xFF80CBC4),
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (playingTrackId == "local_preview") {
                                        player.stop()
                                        playingTrackId = null
                                    } else {
                                        playingTrackId = "local_preview"
                                        player.start(null, null, localUri = localUri, startMs = localStartMs)
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (playingTrackId == "local_preview") Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "Preview Phone Audio",
                                    tint = Color.White
                                )
                            }
                        }

                        if (maxStart > 0L) {
                            Slider(
                                value = localStartMs.toFloat(),
                                onValueChange = { localStartMs = it.toLong().coerceIn(0L, maxStart) },
                                valueRange = 0f..maxStart.toFloat(),
                                onValueChangeFinished = {
                                    playingTrackId = "local_preview"
                                    player.start(null, null, localUri = localUri, startMs = localStartMs)
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Clip length: ${localClipSec}s (max 30s)", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
                            Button(
                                onClick = {
                                    if (isProcessingLocal) return@Button
                                    isProcessingLocal = true
                                    scope.launch {
                                        val b64 = extractTrimmedPhoneAudioBase64(
                                            context = context,
                                            uri = localUri!!,
                                            startMs = localStartMs,
                                            clipDurationMs = localClipSec * 1000L
                                        )
                                        isProcessingLocal = false
                                        player.stop()
                                        onSelectMusic(
                                            StoryMusicSelection(
                                                title = meta.title,
                                                artist = meta.artist,
                                                audioBase64 = b64,
                                                startMs = localStartMs,
                                                synthPresetIndex = 0
                                            )
                                        )
                                        onDismiss()
                                    }
                                },
                                enabled = !isProcessingLocal,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF008069))
                            ) {
                                if (isProcessingLocal) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                } else {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Use Clip")
                                }
                            }
                        }
                    }
                }
            }

            Text(
                text = "Online Sukoon Music Library ✨",
                style = MaterialTheme.typography.labelLarge,
                color = Color(0xFF80CBC4),
                fontWeight = FontWeight.Bold
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 310.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filteredTracks, key = { it.id }) { track ->
                    val isPlaying = playingTrackId == track.id
                    val isSelected = currentSelection?.title == track.title
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) Color(0xFF005C4B) else Color(0xFF1F2C34),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("music_track_${track.id}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    if (isPlaying) {
                                        player.stop()
                                        playingTrackId = null
                                    } else {
                                        playingTrackId = track.id
                                        player.start(
                                            streamUrl = track.streamUrl,
                                            audioBase64 = null,
                                            synthPresetIndex = track.synthPresetIndex
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause ${track.title}" else "Play ${track.title}",
                                    tint = Color.White
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${track.artist} • ${track.mood}",
                                    color = Color.White.copy(alpha = 0.72f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            FilledTonalButton(
                                onClick = {
                                    player.stop()
                                    onSelectMusic(
                                        StoryMusicSelection(
                                            title = track.title,
                                            artist = track.artist,
                                            streamUrl = track.streamUrl,
                                            synthPresetIndex = track.synthPresetIndex
                                        )
                                    )
                                    onDismiss()
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = if (isSelected) Color.White else Color(0xFF26A69A),
                                    contentColor = if (isSelected) Color(0xFF005C4B) else Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text(if (isSelected) "Selected ✓" else "Select", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}
