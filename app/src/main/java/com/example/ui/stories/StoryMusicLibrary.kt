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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.GraphicEq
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.PI
import kotlin.math.sin

data class StoryMusicSelection(
    val title: String,
    val artist: String,
    val coverUrl: String? = null,
    val streamUrl: String? = null,
    val audioBase64: String? = null,
    val startMs: Long = 0L,
    val durationMs: Long = 15_000L,
    val synthPresetIndex: Int = 0
)

data class OnlineMusicTrack(
    val id: String,
    val title: String,
    val artist: String,
    val mood: String,
    val coverUrl: String? = null,
    val durationLabel: String = "0:30",
    val totalDurationMs: Long = 30_000L,
    val streamUrl: String,
    val synthPresetIndex: Int = 0
)

val SOOTHING_ONLINE_TRACKS = listOf(
    OnlineMusicTrack(
        id = "baarish",
        title = "Baarish Ki Boondein",
        artist = "Sukoon Monsoon",
        mood = "Calm & Rainy",
        durationLabel = "0:30",
        totalDurationMs = 30_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
        synthPresetIndex = 0
    ),
    OnlineMusicTrack(
        id = "bansuri",
        title = "Bansuri Sukoon",
        artist = "Flute Serenade",
        mood = "Peaceful Flute",
        durationLabel = "0:30",
        totalDurationMs = 30_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
        synthPresetIndex = 1
    ),
    OnlineMusicTrack(
        id = "raat_piano",
        title = "Raat Ka Piano",
        artist = "Midnight Keys",
        mood = "Soft Piano",
        durationLabel = "0:30",
        totalDurationMs = 30_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3",
        synthPresetIndex = 2
    ),
    OnlineMusicTrack(
        id = "dil_se_lofi",
        title = "Dil Se Lo-Fi",
        artist = "Chai & Chill",
        mood = "Lo-Fi Beats",
        durationLabel = "0:30",
        totalDurationMs = 30_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3",
        synthPresetIndex = 3
    ),
    OnlineMusicTrack(
        id = "sufi_shaam",
        title = "Sufi Shaam",
        artist = "Noor Ensemble",
        mood = "Soulful Acoustic",
        durationLabel = "0:30",
        totalDurationMs = 30_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-5.mp3",
        synthPresetIndex = 4
    ),
    OnlineMusicTrack(
        id = "acoustic_morning",
        title = "Acoustic Morning",
        artist = "Subah Collective",
        mood = "Fresh & Warm",
        durationLabel = "0:30",
        totalDurationMs = 30_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-6.mp3",
        synthPresetIndex = 5
    ),
    OnlineMusicTrack(
        id = "chaandni_nights",
        title = "Chaandni Nights",
        artist = "Sitar Lo-Fi",
        mood = "Dreamy",
        durationLabel = "0:30",
        totalDurationMs = 30_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-8.mp3",
        synthPresetIndex = 6
    )
)

fun formatMusicTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "$mins:${secs.toString().padStart(2, '0')}"
}

/**
 * Fetches live playable songs with album artwork & 30s previewUrl from the free public iTunes Search API.
 * Falls back gracefully to curated tracks if offline or blocked.
 */
suspend fun searchItunesSongs(query: String): List<OnlineMusicTrack> = withContext(Dispatchers.IO) {
    val effectiveQuery = query.trim().ifEmpty { "arijit singh hindi" }
    var connection: HttpURLConnection? = null
    try {
        val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
        val url = URL("https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=20&country=IN")
        connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 6000
            setRequestProperty("Accept", "application/json")
        }
        if (connection.responseCode !in 200..299) {
            return@withContext emptyList()
        }
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val results = json.optJSONArray("results") ?: return@withContext emptyList()
        val parsed = ArrayList<OnlineMusicTrack>(results.length())
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val previewUrl = item.optString("previewUrl", "").trim()
            val title = item.optString("trackName", "").trim()
            if (previewUrl.isEmpty() || title.isEmpty()) continue
            val artist = item.optString("artistName", "Artist").trim().ifEmpty { "Artist" }
            val genre = item.optString("primaryGenreName", "Music").trim().ifEmpty { "Music" }
            val rawCover = item.optString("artworkUrl100", "").trim()
            val coverUrl = rawCover.takeIf { it.isNotEmpty() }?.replace("100x100bb", "300x300bb")
            val trackId = item.optLong("trackId", i.toLong()).toString()
            // iTunes previewUrl streams are 30-second AAC previews
            parsed.add(
                OnlineMusicTrack(
                    id = "itunes_$trackId",
                    title = title,
                    artist = artist,
                    mood = genre,
                    coverUrl = coverUrl,
                    durationLabel = "0:30",
                    totalDurationMs = 30_000L,
                    streamUrl = previewUrl,
                    synthPresetIndex = i % 7
                )
            )
        }
        parsed
    } catch (_: Exception) {
        emptyList()
    } finally {
        runCatching { connection?.disconnect() }
    }
}

/**
 * Plays either a streamed online music URL (such as iTunes previewUrl), a local/Base64 audio clip,
 * or falls back smoothly to a built-in soothing ambient synth tone generator.
 * Supports Instagram-style `[startMs, startMs + durationMs]` segment seeking & looping + mute control.
 */
class StoryAudioPlayerController(private val context: Context) {
    private var mediaPlayer: MediaPlayer? = null
    private var synthJob: Job? = null
    private var loopMonitorJob: Job? = null
    private var audioTrack: AudioTrack? = null
    private var isCurrentlyPaused: Boolean = false
    private var isMuted: Boolean = false
    private var activeSeekMs: Int = 0
    private var activeLoopEndMs: Int = Int.MAX_VALUE
    private val scope = CoroutineScope(Dispatchers.Main)

    fun start(
        streamUrl: String?,
        audioBase64: String?,
        localUri: Uri? = null,
        startMs: Long = 0L,
        durationMs: Long = 15_000L,
        synthPresetIndex: Int = 0,
        onDurationKnown: ((Long) -> Unit)? = null
    ) {
        stop()
        isCurrentlyPaused = false

        val cleanStart = startMs.toInt().coerceAtLeast(0)
        val cleanDur = durationMs.toInt().coerceIn(3_000, 30_000)

        try {
            when {
                localUri != null -> {
                    playWithMediaPlayer(
                        setup = { setDataSource(context, localUri) },
                        seekMs = cleanStart,
                        clipDurationMs = cleanDur,
                        fallbackPreset = synthPresetIndex,
                        onDurationKnown = onDurationKnown
                    )
                }
                !audioBase64.isNullOrBlank() -> {
                    val bytes = Base64.decode(audioBase64, Base64.DEFAULT)
                    val dir = File(context.cacheDir, "story_music_cache").apply { mkdirs() }
                    val file = File(dir, "clip_${audioBase64.hashCode()}.m4a")
                    if (!file.exists() || file.length().toInt() != bytes.size) {
                        FileOutputStream(file).use { it.write(bytes) }
                    }
                    // Pre-trimmed phone clip starts at 0 internally
                    playWithMediaPlayer(
                        setup = { setDataSource(file.absolutePath) },
                        seekMs = 0,
                        clipDurationMs = cleanDur,
                        fallbackPreset = synthPresetIndex,
                        onDurationKnown = onDurationKnown
                    )
                }
                !streamUrl.isNullOrBlank() -> {
                    playWithMediaPlayer(
                        setup = { setDataSource(streamUrl) },
                        seekMs = cleanStart,
                        clipDurationMs = cleanDur,
                        fallbackPreset = synthPresetIndex,
                        onDurationKnown = onDurationKnown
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

    /**
     * Seeks an already-prepared MediaPlayer smoothly without re-buffering when adjusting trimmer sliders.
     */
    fun updateTrimWindow(startMs: Long, durationMs: Long) {
        val cleanStart = startMs.toInt().coerceAtLeast(0)
        val cleanDur = durationMs.toInt().coerceIn(3_000, 30_000)
        activeSeekMs = cleanStart
        val mp = mediaPlayer ?: return
        runCatching {
            val total = mp.duration
            val safeSeek = if (total > 1000) cleanStart.coerceIn(0, (total - 1000).coerceAtLeast(0)) else cleanStart
            activeSeekMs = safeSeek
            activeLoopEndMs = if (total > 0) (safeSeek + cleanDur).coerceAtMost(total) else (safeSeek + cleanDur)
            mp.seekTo(safeSeek)
            if (isCurrentlyPaused) {
                isCurrentlyPaused = false
                if (!mp.isPlaying) mp.start()
            }
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        val vol = if (muted) 0f else 1f
        runCatching { mediaPlayer?.setVolume(vol, vol) }
        runCatching { audioTrack?.setVolume(vol) }
    }

    private fun playWithMediaPlayer(
        setup: MediaPlayer.() -> Unit,
        seekMs: Int,
        clipDurationMs: Int,
        fallbackPreset: Int,
        onDurationKnown: ((Long) -> Unit)?
    ) {
        val player = MediaPlayer()
        mediaPlayer = player
        activeSeekMs = seekMs
        activeLoopEndMs = seekMs + clipDurationMs
        var prepared = false

        val fallbackTimer = scope.launch {
            delay(3600L)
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
        val initialVol = if (isMuted) 0f else 1f
        player.setVolume(initialVol, initialVol)
        player.setOnPreparedListener { mp ->
            prepared = true
            fallbackTimer.cancel()
            val totalDur = mp.duration.takeIf { it > 0 } ?: (seekMs + clipDurationMs)
            onDurationKnown?.invoke(totalDur.toLong())
            val safeSeek = seekMs.coerceIn(0, (totalDur - 1000).coerceAtLeast(0))
            activeSeekMs = safeSeek
            activeLoopEndMs = (safeSeek + clipDurationMs).coerceAtMost(totalDur)
            if (safeSeek > 0) {
                runCatching { mp.seekTo(safeSeek) }
            }
            if (!isCurrentlyPaused) {
                runCatching { mp.start() }
            }
            startLoopMonitor(mp)
        }
        player.setOnErrorListener { mp, _, _ ->
            fallbackTimer.cancel()
            loopMonitorJob?.cancel()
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

    private fun startLoopMonitor(mp: MediaPlayer) {
        loopMonitorJob?.cancel()
        loopMonitorJob = scope.launch {
            while (isActive && mediaPlayer === mp) {
                delay(120L)
                if (!isCurrentlyPaused) {
                    runCatching {
                        if (mp.isPlaying) {
                            val pos = mp.currentPosition
                            if (pos >= activeLoopEndMs || (activeSeekMs > 500 && pos < activeSeekMs - 500)) {
                                mp.seekTo(activeSeekMs)
                            }
                        }
                    }
                }
            }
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
            runCatching {
                track.setVolume(if (isMuted) 0f else 1f)
                track.play()
            }

            val chunkSamples = 1024
            val buffer = ShortArray(chunkSamples)
            var sampleOffset = 0L
            while (isActive) {
                if (isCurrentlyPaused || isMuted) {
                    delay(80L)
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
        loopMonitorJob?.cancel()
        loopMonitorJob = null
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

data class ActiveTrimTarget(
    val id: String,
    val title: String,
    val artist: String,
    val coverUrl: String?,
    val streamUrl: String?,
    val localUri: Uri?,
    val totalDurationMs: Long,
    val synthPresetIndex: Int
)

private val WAVEFORM_HEIGHTS = listOf(
    0.35f, 0.72f, 0.55f, 0.90f, 0.48f, 0.80f, 0.62f, 0.95f,
    0.40f, 0.76f, 0.68f, 0.88f, 0.50f, 0.92f, 0.44f, 0.78f,
    0.60f, 0.85f, 0.52f, 0.70f, 0.42f, 0.82f, 0.65f, 0.45f
)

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
    var onlineTracks by remember { mutableStateOf(SOOTHING_ONLINE_TRACKS) }
    var isSearchingOnline by remember { mutableStateOf(false) }
    var playingTrackId by remember { mutableStateOf<String?>(null) }
    var isPausedPreview by remember { mutableStateOf(false) }

    // Unified Instagram-style Trimmer Target (Online OR Local Phone Track)
    var trimTarget by remember { mutableStateOf<ActiveTrimTarget?>(null) }
    var trimStartMs by remember { mutableLongStateOf(currentSelection?.startMs ?: 0L) }
    var trimClipSec by remember {
        mutableIntStateOf(((currentSelection?.durationMs ?: 15_000L) / 1000L).toInt().coerceIn(5, 30))
    }
    var isConfirmingTrim by remember { mutableStateOf(false) }

    // Live debounced iTunes Search API call
    LaunchedEffect(searchQuery) {
        isSearchingOnline = true
        delay(350L)
        val liveResults = searchItunesSongs(searchQuery)
        if (liveResults.isNotEmpty()) {
            onlineTracks = liveResults
        } else {
            val q = searchQuery.trim().lowercase()
            onlineTracks = if (q.isEmpty()) {
                SOOTHING_ONLINE_TRACKS
            } else {
                SOOTHING_ONLINE_TRACKS.filter {
                    it.title.lowercase().contains(q) ||
                        it.artist.lowercase().contains(q) ||
                        it.mood.lowercase().contains(q)
                }
            }
        }
        isSearchingOnline = false
    }

    fun startTrimmingTarget(target: ActiveTrimTarget, initialStartMs: Long = 0L, initialClipSec: Int = 15) {
        val cappedClipSec = initialClipSec.coerceIn(5, ((target.totalDurationMs / 1000L).toInt()).coerceIn(5, 30))
        val maxStart = (target.totalDurationMs - cappedClipSec * 1000L).coerceAtLeast(0L)
        val safeStart = initialStartMs.coerceIn(0L, maxStart)

        trimTarget = target
        trimClipSec = cappedClipSec
        trimStartMs = safeStart
        playingTrackId = target.id
        isPausedPreview = false

        player.start(
            streamUrl = target.streamUrl,
            audioBase64 = null,
            localUri = target.localUri,
            startMs = safeStart,
            durationMs = cappedClipSec * 1000L,
            synthPresetIndex = target.synthPresetIndex,
            onDurationKnown = { realDur ->
                if (trimTarget?.id == target.id && realDur > 3_000L && realDur != target.totalDurationMs) {
                    trimTarget = trimTarget?.copy(totalDurationMs = realDur)
                }
            }
        )
    }

    // Zero-permission OpenDocument picker per Google Play Policy
    val phoneAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val meta = inspectLocalAudioUri(context, uri)
                val defaultClipSec = ((meta.durationMs / 1000L).toInt()).coerceIn(5, 30).coerceAtMost(15)
                startTrimmingTarget(
                    target = ActiveTrimTarget(
                        id = "local_${uri.hashCode()}",
                        title = meta.title,
                        artist = meta.artist,
                        coverUrl = null,
                        streamUrl = null,
                        localUri = uri,
                        totalDurationMs = meta.durationMs,
                        synthPresetIndex = 0
                    ),
                    initialStartMs = 0L,
                    initialClipSec = defaultClipSec
                )
            }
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
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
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

            // Live Online Song Search Bar (iTunes Search API)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search songs, artists, or mood...", color = Color.White.copy(alpha = 0.55f)) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.7f)) },
                trailingIcon = {
                    if (isSearchingOnline) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color(0xFF26A69A))
                    } else if (searchQuery.isNotEmpty()) {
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

            // Instagram-Style Audio Trim & Preview Scrubber Card (shown whenever any song is selected to trim)
            trimTarget?.let { target ->
                val clipMs = (trimClipSec * 1000L).coerceIn(5_000L, target.totalDurationMs.coerceAtLeast(5_000L))
                val maxStartMs = (target.totalDurationMs - clipMs).coerceAtLeast(0L)
                val safeStartMs = trimStartMs.coerceIn(0L, maxStartMs)
                val endMs = (safeStartMs + clipMs).coerceAtMost(target.totalDurationMs)
                val isPlayingThis = playingTrackId == target.id && !isPausedPreview

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = Color(0xFF1A302E),
                    border = androidx.compose.foundation.BorderStroke(1.2.dp, Color(0xFF26A69A)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("music_trimmer_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            AlbumCoverArt(coverUrl = target.coverUrl, size = 46.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.title,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${target.artist} • ${formatMusicTime(safeStartMs)} – ${formatMusicTime(endMs)}",
                                    color = Color(0xFF80CBC4),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    if (playingTrackId != target.id) {
                                        playingTrackId = target.id
                                        isPausedPreview = false
                                        player.start(
                                            streamUrl = target.streamUrl,
                                            audioBase64 = null,
                                            localUri = target.localUri,
                                            startMs = safeStartMs,
                                            durationMs = clipMs,
                                            synthPresetIndex = target.synthPresetIndex
                                        )
                                    } else {
                                        val nextPaused = !isPausedPreview
                                        isPausedPreview = nextPaused
                                        player.setPaused(nextPaused)
                                    }
                                },
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF26A69A))
                            ) {
                                Icon(
                                    imageVector = if (isPlayingThis) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlayingThis) "Pause Preview" else "Play Preview",
                                    tint = Color.White
                                )
                            }
                        }

                        // Waveform Scrubber Highlight Indicator
                        val startFraction = if (target.totalDurationMs > 0L) safeStartMs.toFloat() / target.totalDurationMs.toFloat() else 0f
                        val endFraction = if (target.totalDurationMs > 0L) endMs.toFloat() / target.totalDurationMs.toFloat() else 1f
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.Black.copy(alpha = 0.35f))
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WAVEFORM_HEIGHTS.forEachIndexed { idx, ratio ->
                                val barPos = idx.toFloat() / (WAVEFORM_HEIGHTS.size - 1).coerceAtLeast(1)
                                val inWindow = barPos in startFraction..endFraction
                                Box(
                                    modifier = Modifier
                                        .width(4.dp)
                                        .fillMaxHeight(ratio)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (inWindow) Color(0xFF26A69A) else Color.White.copy(alpha = 0.25f))
                                )
                            }
                        }

                        // Draggable Start-Time Slider
                        if (maxStartMs > 0L) {
                            Column {
                                Slider(
                                    value = safeStartMs.toFloat(),
                                    onValueChange = { nextVal ->
                                        trimStartMs = nextVal.toLong().coerceIn(0L, maxStartMs)
                                    },
                                    valueRange = 0f..maxStartMs.toFloat(),
                                    onValueChangeFinished = {
                                        isPausedPreview = false
                                        if (playingTrackId == target.id) {
                                            player.updateTrimWindow(trimStartMs, clipMs)
                                        } else {
                                            playingTrackId = target.id
                                            player.start(
                                                streamUrl = target.streamUrl,
                                                audioBase64 = null,
                                                localUri = target.localUri,
                                                startMs = trimStartMs,
                                                durationMs = clipMs,
                                                synthPresetIndex = target.synthPresetIndex
                                            )
                                        }
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = Color(0xFF80CBC4),
                                        activeTrackColor = Color(0xFF26A69A),
                                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("music_trim_slider")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Start: ${formatMusicTime(safeStartMs)}",
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = "End: ${formatMusicTime(endMs)} / ${formatMusicTime(target.totalDurationMs)}",
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }

                        // Clip Duration Selector (10s / 15s / 20s / 30s) + Done Button
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val maxPossibleSec = (target.totalDurationMs / 1000L).toInt().coerceIn(5, 30)
                            listOf(10, 15, 20, 30).filter { it <= maxPossibleSec || it == 15 }.forEach { sec ->
                                val actualSec = sec.coerceAtMost(maxPossibleSec)
                                val selected = trimClipSec == actualSec
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) Color(0xFF26A69A) else Color.White.copy(alpha = 0.12f),
                                    modifier = Modifier.clickable {
                                        trimClipSec = actualSec
                                        val nextMaxStart = (target.totalDurationMs - actualSec * 1000L).coerceAtLeast(0L)
                                        trimStartMs = trimStartMs.coerceIn(0L, nextMaxStart)
                                        isPausedPreview = false
                                        player.updateTrimWindow(trimStartMs, actualSec * 1000L)
                                    }
                                ) {
                                    Text(
                                        text = "${actualSec}s",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.weight(1f))
                            Button(
                                onClick = {
                                    if (isConfirmingTrim) return@Button
                                    if (target.localUri != null) {
                                        isConfirmingTrim = true
                                        scope.launch {
                                            val b64 = extractTrimmedPhoneAudioBase64(
                                                context = context,
                                                uri = target.localUri,
                                                startMs = safeStartMs,
                                                clipDurationMs = clipMs
                                            )
                                            isConfirmingTrim = false
                                            player.stop()
                                            onSelectMusic(
                                                StoryMusicSelection(
                                                    title = target.title,
                                                    artist = target.artist,
                                                    coverUrl = null,
                                                    audioBase64 = b64,
                                                    startMs = safeStartMs,
                                                    durationMs = clipMs,
                                                    synthPresetIndex = 0
                                                )
                                            )
                                            onDismiss()
                                        }
                                    } else {
                                        player.stop()
                                        onSelectMusic(
                                            StoryMusicSelection(
                                                title = target.title,
                                                artist = target.artist,
                                                coverUrl = target.coverUrl,
                                                streamUrl = target.streamUrl,
                                                startMs = safeStartMs,
                                                durationMs = clipMs,
                                                synthPresetIndex = target.synthPresetIndex
                                            )
                                        )
                                        onDismiss()
                                    }
                                },
                                enabled = !isConfirmingTrim,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF008069)),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("music_trim_done_button")
                            ) {
                                if (isConfirmingTrim) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                } else {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Done", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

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
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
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
                            text = "Phone ki koi bhi audio chunein",
                            color = Color.White.copy(alpha = 0.7f),
                            style = MaterialTheme.typography.labelSmall
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (searchQuery.isBlank()) "Trending Songs & Moods ✨" else "Search Results 🎵",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFF80CBC4),
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tap song to Open Trimmer",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }

            if (onlineTracks.isEmpty() && !isSearchingOnline) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Koi gaana nahi mila. Doosra naam ya artist search karein.",
                        color = Color.White.copy(alpha = 0.7f),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(onlineTracks, key = { it.id }) { track ->
                        val isPlaying = playingTrackId == track.id && !isPausedPreview
                        val isPreviouslySelected = currentSelection?.title == track.title
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isPreviouslySelected) Color(0xFF004D40) else Color(0xFF1F2C34),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    player.stop()
                                    trimTarget = ActiveTrimTarget(
                                        id = track.id,
                                        title = track.title,
                                        artist = track.artist,
                                        coverUrl = track.coverUrl,
                                        streamUrl = track.streamUrl,
                                        localUri = null,
                                        totalDurationMs = track.totalDurationMs,
                                        synthPresetIndex = track.synthPresetIndex
                                    )
                                }
                                .testTag("music_track_${track.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    AlbumCoverArt(coverUrl = track.coverUrl, size = 44.dp)
                                    IconButton(
                                        onClick = {
                                            if (playingTrackId == track.id) {
                                                val nextPaused = !isPausedPreview
                                                isPausedPreview = nextPaused
                                                player.setPaused(nextPaused)
                                            } else {
                                                playingTrackId = track.id
                                                isPausedPreview = false
                                                player.start(
                                                    streamUrl = track.streamUrl,
                                                    audioBase64 = null,
                                                    startMs = 0L,
                                                    durationMs = 30_000L,
                                                    synthPresetIndex = track.synthPresetIndex
                                                )
                                            }
                                        },
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(Color.Black.copy(alpha = if (isPlaying) 0.55f else 0.30f))
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaying) "Pause ${track.title}" else "Play ${track.title}",
                                            tint = Color.White,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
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
                                        trimTarget = ActiveTrimTarget(
                                            id = track.id,
                                            title = track.title,
                                            artist = track.artist,
                                            coverUrl = track.coverUrl,
                                            streamUrl = track.streamUrl,
                                            localUri = null,
                                            totalDurationMs = track.totalDurationMs,
                                            synthPresetIndex = track.synthPresetIndex
                                        )
                                    },
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = Color(0xFF26A69A),
                                        contentColor = Color.White
                                    ),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Select", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Full-Screen Instagram-Style Music Trimmer Overlay
    trimTarget?.let { target ->
        InstagramFullTrimmerOverlay(
            target = target,
            initialStartMs = currentSelection?.startMs ?: 0L,
            initialClipSec = ((currentSelection?.durationMs ?: 15_000L) / 1000L).toInt().coerceIn(5, 30),
            onCancel = {
                player.stop()
                trimTarget = null
            },
            onDone = { finalStartMs, finalClipMs, extractedAudioBase64 ->
                player.stop()
                onSelectMusic(
                    StoryMusicSelection(
                        title = target.title,
                        artist = target.artist,
                        coverUrl = target.coverUrl,
                        streamUrl = target.streamUrl,
                        audioBase64 = extractedAudioBase64,
                        startMs = finalStartMs,
                        durationMs = finalClipMs,
                        synthPresetIndex = target.synthPresetIndex
                    )
                )
                trimTarget = null
                onDismiss()
            }
        )
    }
}

@Composable
fun InstagramFullTrimmerOverlay(
    target: ActiveTrimTarget,
    initialStartMs: Long,
    initialClipSec: Int,
    onCancel: () -> Unit,
    onDone: (Long, Long, String?) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player = remember { StoryAudioPlayerController(context) }

    var trimStartMs by remember { mutableLongStateOf(initialStartMs) }
    var trimClipSec by remember { mutableIntStateOf(initialClipSec.coerceIn(5, 30)) }
    var isPlaying by remember { mutableStateOf(true) }
    var isConfirming by remember { mutableStateOf(false) }
    var musicOnlyMode by remember { mutableStateOf(true) }

    val clipMs = (trimClipSec * 1000L).coerceIn(5_000L, target.totalDurationMs.coerceAtLeast(5_000L))
    val maxStartMs = (target.totalDurationMs - clipMs).coerceAtLeast(0L)
    val safeStartMs = trimStartMs.coerceIn(0L, maxStartMs)
    val endMs = (safeStartMs + clipMs).coerceAtMost(target.totalDurationMs)

    DisposableEffect(target.id) {
        player.start(
            streamUrl = target.streamUrl,
            audioBase64 = null,
            localUri = target.localUri,
            startMs = safeStartMs,
            durationMs = clipMs,
            synthPresetIndex = target.synthPresetIndex
        )
        onDispose { player.stop() }
    }

    BackHandler { onCancel() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E12))
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("instagram_full_trimmer_overlay")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Bar: Cancel, Song Title + Lyric Style, Done
            Surface(
                color = Color(0xFF0F151A),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            player.stop()
                            onCancel()
                        },
                        modifier = Modifier.testTag("trimmer_top_cancel")
                    ) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AlbumCoverArt(coverUrl = target.coverUrl, size = 30.dp)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = target.title,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (musicOnlyMode) "Music Only 🎵" else "Lyrics View ✨",
                                color = Color(0xFF80CBC4),
                                fontSize = 10.sp
                            )
                        }
                    }

                    Button(
                        onClick = {
                            if (isConfirming) return@Button
                            isConfirming = true
                            scope.launch {
                                var audioB64: String? = null
                                if (target.localUri != null) {
                                    audioB64 = extractTrimmedPhoneAudioBase64(
                                        context = context,
                                        uri = target.localUri,
                                        startMs = safeStartMs,
                                        clipDurationMs = clipMs
                                    )
                                }
                                isConfirming = false
                                player.stop()
                                onDone(safeStartMs, clipMs, audioB64)
                            }
                        },
                        enabled = !isConfirming,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF008069)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("trimmer_top_done")
                    ) {
                        if (isConfirming) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Text("Done", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 2. Center Preview: Full Screen Music Artwork / Lyrics Card
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF131A1E),
                    border = BorderStroke(1.5.dp, Brush.linearGradient(listOf(Color(0xFFFFB300), Color(0xFFFF7043), Color(0xFF26C6DA)))),
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .size(280.dp)
                        .clickable { musicOnlyMode = !musicOnlyMode }
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            if (musicOnlyMode) {
                                AlbumCoverArt(coverUrl = target.coverUrl, size = 110.dp)
                                Text(
                                    text = target.title,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = target.targetArtistIfLocalOrOnline(),
                                    color = Color(0xFF80CBC4),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Brush.verticalGradient(listOf(Color(0xFF4A148C), Color(0xFFAD1457))), RoundedCornerShape(16.dp))
                                        .padding(16.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "♪ ${target.title} • ${formatMusicTime(safeStartMs)} – ${formatMusicTime(endMs)} ✨",
                                        color = Color.White,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Bottom Controls & Draggable Timeline (Max 30s Waveform Scrubber)
            Surface(
                color = Color(0xFF0F151A),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Style & Toggle Buttons (🚫, Aa, AI, Aa)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(
                                onClick = { musicOnlyMode = !musicOnlyMode },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Text("Aa", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            IconButton(
                                onClick = { musicOnlyMode = true },
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f))
                            ) {
                                Text("🎵", fontSize = 14.sp)
                            }
                        }

                        // Clip Duration Selector Pills (10s, 15s, 20s, 30s)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val maxPossibleSec = (target.totalDurationMs / 1000L).toInt().coerceIn(5, 30)
                            listOf(10, 15, 20, 30).filter { it <= maxPossibleSec || it == 15 }.forEach { sec ->
                                val actualSec = sec.coerceAtMost(maxPossibleSec)
                                val selected = trimClipSec == actualSec
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) Color(0xFF26A69A) else Color.White.copy(alpha = 0.12f),
                                    modifier = Modifier.clickable {
                                        trimClipSec = actualSec
                                        val nextMaxStart = (target.totalDurationMs - actualSec * 1000L).coerceAtLeast(0L)
                                        trimStartMs = trimStartMs.coerceIn(0L, nextMaxStart)
                                        player.updateTrimWindow(trimStartMs, actualSec * 1000L)
                                    }
                                ) {
                                    Text(
                                        text = "${actualSec}s",
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Waveform with colorful gradient border window & interactive Slider
                    val startFraction = if (target.totalDurationMs > 0L) safeStartMs.toFloat() / target.totalDurationMs.toFloat() else 0f
                    val endFraction = if (target.totalDurationMs > 0L) endMs.toFloat() / target.totalDurationMs.toFloat() else 1f

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF1F2C34))
                            .border(1.5.dp, Brush.linearGradient(listOf(Color(0xFFFFD54F), Color(0xFFFF2D55), Color(0xFF26C6DA))), RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            WAVEFORM_HEIGHTS.forEachIndexed { idx, ratio ->
                                val barPos = idx.toFloat() / (WAVEFORM_HEIGHTS.size - 1).coerceAtLeast(1)
                                val inWindow = barPos in startFraction..endFraction
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .fillMaxHeight(ratio)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(if (inWindow) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.28f))
                                )
                            }
                        }
                    }

                    if (maxStartMs > 0L) {
                        Slider(
                            value = safeStartMs.toFloat(),
                            onValueChange = { nextVal ->
                                trimStartMs = nextVal.toLong().coerceIn(0L, maxStartMs)
                            },
                            valueRange = 0f..maxStartMs.toFloat(),
                            onValueChangeFinished = {
                                player.updateTrimWindow(trimStartMs, clipMs)
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = Color(0xFFFFD54F),
                                activeTrackColor = Color(0xFFFF7043),
                                inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier.fillMaxWidth().testTag("instagram_trimmer_slider")
                        )
                    }

                    // Bottom info: Time Range + Play/Pause Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${formatMusicTime(safeStartMs)} — ${formatMusicTime(endMs)} (${trimClipSec}s)",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        IconButton(
                            onClick = {
                                val nextPlaying = !isPlaying
                                isPlaying = nextPlaying
                                player.setPaused(!nextPlaying)
                            },
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF008069))
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun ActiveTrimTarget.targetArtistIfLocalOrOnline(): String = artist.ifBlank { "Artist" }

@Composable
fun AlbumCoverArt(
    coverUrl: String?,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier
) {
    if (!coverUrl.isNullOrBlank()) {
        AsyncImage(
            model = coverUrl,
            contentDescription = "Album Cover",
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF263238))
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp))
                .background(Brush.linearGradient(listOf(Color(0xFF00695C), Color(0xFF26A69A)))),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(size * 0.52f)
            )
        }
    }
}
