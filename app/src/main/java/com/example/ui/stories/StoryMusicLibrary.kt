package com.example.ui.stories

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import android.util.Base64
import androidx.media3.common.AudioAttributes as Media3AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
import java.util.concurrent.ConcurrentHashMap

data class StoryMusicSelection(
    val title: String,
    val artist: String,
    val coverUrl: String? = null,
    val streamUrl: String? = null,
    val audioBase64: String? = null,
    val startMs: Long = 0L,
    val durationMs: Long = 15_000L,
    val synthPresetIndex: Int = 0,
    val showLyrics: Boolean = false,
    val lyricsText: String? = null,
    val fontStyle: String = "POETIC_ITALIC"
)

enum class MusicLyricFontStyle(
    val id: String,
    val shortLabel: String,
    val fontFamily: FontFamily,
    val fontStyle: FontStyle,
    val fontWeight: FontWeight
) {
    POETIC_ITALIC("POETIC_ITALIC", "Poetic", FontFamily.Serif, FontStyle.Italic, FontWeight.Medium),
    MODERN_BOLD("MODERN_BOLD", "Bold", FontFamily.SansSerif, FontStyle.Normal, FontWeight.Bold),
    CLASSIC_SERIF("CLASSIC_SERIF", "Serif", FontFamily.Serif, FontStyle.Normal, FontWeight.Normal),
    CURSIVE("CURSIVE", "Cursive", FontFamily.Cursive, FontStyle.Normal, FontWeight.Medium);

    fun toTextStyle(sizeSp: Float = 18f): TextStyle = TextStyle(
        fontFamily = fontFamily,
        fontStyle = fontStyle,
        fontWeight = fontWeight,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * 1.4f).sp
    )

    companion object {
        fun fromId(rawId: String?): MusicLyricFontStyle =
            entries.firstOrNull { it.id == rawId } ?: POETIC_ITALIC
    }
}

fun buildSyncedMusicLyricLine(
    title: String,
    artist: String,
    startMs: Long,
    totalDurationMs: Long
): String {
    val cleanTitle = title.trim().ifBlank { "Sukoon Melody" }
    val cleanArtist = artist.trim().ifBlank { "Artist" }
    val safeTotal = totalDurationMs.coerceAtLeast(15_000L)
    val frac = (startMs.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    return when {
        frac < 0.25f -> "“Hawaon mein ghul rahi hai $cleanTitle ki pehli dhun…”\n— $cleanArtist (${formatMusicTime(startMs)})"
        frac < 0.50f -> "“Dil ke sabse kareeb hai yeh antar-dhun, $cleanTitle…”\n♪ ${formatMusicTime(startMs)}"
        frac < 0.75f -> "“Khamoshiyan bhi gungunane lagi hain $cleanTitle ke saath…”\n— $cleanArtist"
        else -> "“Har lamhe mein sukoon chhod jaati hai $cleanTitle…”\n♪ ${formatMusicTime(startMs)}"
    }
}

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

private data class CachedItunesResult(
    val tracks: List<OnlineMusicTrack>,
    val cachedAtMs: Long
)

private const val ITUNES_CACHE_TTL_MS = 10L * 60L * 1000L
private const val ITUNES_DEFAULT_QUERY = "arijit singh hindi"
private val itunesSearchCache = ConcurrentHashMap<String, CachedItunesResult>()

fun getCachedItunesSongs(query: String): List<OnlineMusicTrack>? {
    val key = query.trim().lowercase().ifEmpty { ITUNES_DEFAULT_QUERY }
    val cached = itunesSearchCache[key] ?: return null
    val isFresh = System.currentTimeMillis() - cached.cachedAtMs <= ITUNES_CACHE_TTL_MS
    return if (isFresh && cached.tracks.isNotEmpty()) cached.tracks else null
}

suspend fun prefetchDefaultItunesSongs() {
    if (getCachedItunesSongs("") == null) {
        searchItunesSongs("")
    }
}

/**
 * Fetches live playable songs with album artwork & 30s previewUrl from the free public iTunes Search API.
 * Uses fast in-memory caching and aggressive HTTP timeouts for instant loading.
 */
suspend fun searchItunesSongs(query: String): List<OnlineMusicTrack> {
    val effectiveQuery = query.trim().ifEmpty { ITUNES_DEFAULT_QUERY }
    val cacheKey = effectiveQuery.lowercase()
    getCachedItunesSongs(cacheKey)?.let { return it }

    return withContext(Dispatchers.IO) {
        getCachedItunesSongs(cacheKey)?.let { return@withContext it }
        var connection: HttpURLConnection? = null
        try {
            val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
            val url = URL("https://itunes.apple.com/search?term=$encoded&media=music&entity=song&limit=20&country=IN")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 4500
                useCaches = true
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "MeraSukoon/1.0 (Android)")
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
            if (parsed.isNotEmpty()) {
                itunesSearchCache[cacheKey] = CachedItunesResult(
                    tracks = parsed,
                    cachedAtMs = System.currentTimeMillis()
                )
            }
            parsed
        } catch (_: Exception) {
            emptyList()
        } finally {
            runCatching { connection?.disconnect() }
        }
    }
}

/**
 * Plays streamed iTunes AAC preview URLs or local/Base64 audio clips via Media3 ExoPlayer.
 * Supports Instagram-style `[startMs, startMs + durationMs]` segment seeking & looping + mute control.
 */
class StoryAudioPlayerController(private val context: Context) {
    private var exoPlayer: ExoPlayer? = null
    private var loadJob: Job? = null
    private var loopMonitorJob: Job? = null
    private var isCurrentlyPaused: Boolean = false
    private var isMuted: Boolean = false
    private var activeSeekMs: Long = 0L
    private var activeLoopEndMs: Long = Long.MAX_VALUE
    private var lastSeekTriggeredAtMs: Long = 0L
    private val scope = CoroutineScope(Dispatchers.Main)

    fun start(
        streamUrl: String?,
        audioBase64: String?,
        localUri: Uri? = null,
        startMs: Long = 0L,
        durationMs: Long = 15_000L,
        @Suppress("UNUSED_PARAMETER") synthPresetIndex: Int = 0,
        muted: Boolean = isMuted,
        onDurationKnown: ((Long) -> Unit)? = null
    ) {
        stop()
        isCurrentlyPaused = false
        isMuted = muted

        val cleanStart = startMs.coerceAtLeast(0L)
        val cleanDur = durationMs.coerceIn(3_000L, 30_000L)

        loadJob = scope.launch {
            try {
                val (mediaUri, initialSeek) = when {
                    localUri != null -> localUri to cleanStart
                    !audioBase64.isNullOrBlank() -> {
                        val file = withContext(Dispatchers.IO) {
                            val bytes = Base64.decode(audioBase64, Base64.DEFAULT)
                            val dir = File(context.cacheDir, "story_music_cache").apply { mkdirs() }
                            val f = File(dir, "clip_${audioBase64.hashCode()}.m4a")
                            if (!f.exists() || f.length().toInt() != bytes.size) {
                                FileOutputStream(f).use { it.write(bytes) }
                            }
                            f
                        }
                        Uri.fromFile(file) to 0L
                    }
                    !streamUrl.isNullOrBlank() -> Uri.parse(streamUrl) to cleanStart
                    else -> return@launch
                }
                if (!isActive) return@launch
                playWithExoPlayer(
                    mediaUri = mediaUri,
                    seekMs = initialSeek,
                    clipDurationMs = cleanDur,
                    onDurationKnown = onDurationKnown
                )
            } catch (_: Exception) {
                stop()
            }
        }
    }

    /**
     * Seeks an already-prepared ExoPlayer smoothly without re-buffering when adjusting trimmer sliders.
     */
    fun updateTrimWindow(startMs: Long, durationMs: Long) {
        val cleanStart = startMs.coerceAtLeast(0L)
        val cleanDur = durationMs.coerceIn(3_000L, 30_000L)
        activeSeekMs = cleanStart
        val player = exoPlayer ?: return
        runCatching {
            val rawTotal = player.duration
            val total = if (rawTotal > 0L && rawTotal != C.TIME_UNSET) rawTotal else (cleanStart + cleanDur)
            val safeSeek = if (total > 1000L) cleanStart.coerceIn(0L, (total - 1000L).coerceAtLeast(0L)) else cleanStart
            activeSeekMs = safeSeek
            activeLoopEndMs = (safeSeek + cleanDur).coerceAtMost(total)
            lastSeekTriggeredAtMs = System.currentTimeMillis()
            player.seekTo(safeSeek)
            if (isCurrentlyPaused) {
                isCurrentlyPaused = false
                player.playWhenReady = true
            }
        }
    }

    fun setMuted(muted: Boolean) {
        isMuted = muted
        val vol = if (muted) 0f else 1f
        runCatching { exoPlayer?.volume = vol }
    }

    private fun playWithExoPlayer(
        mediaUri: Uri,
        seekMs: Long,
        clipDurationMs: Long,
        onDurationKnown: ((Long) -> Unit)?
    ) {
        val audioAttrs = Media3AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val player = ExoPlayer.Builder(context)
            .setAudioAttributes(audioAttrs, true)
            .build()
        exoPlayer = player
        activeSeekMs = seekMs
        activeLoopEndMs = seekMs + clipDurationMs
        var didSyncDuration = false

        player.repeatMode = Player.REPEAT_MODE_ONE
        player.volume = if (isMuted) 0f else 1f
        player.playWhenReady = !isCurrentlyPaused

        player.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && !didSyncDuration && exoPlayer === player) {
                    didSyncDuration = true
                    val rawDur = player.duration
                    val totalDur = if (rawDur > 0L && rawDur != C.TIME_UNSET) rawDur else (seekMs + clipDurationMs)
                    onDurationKnown?.invoke(totalDur)
                    val safeSeek = seekMs.coerceIn(0L, (totalDur - 1000L).coerceAtLeast(0L))
                    activeSeekMs = safeSeek
                    activeLoopEndMs = (safeSeek + clipDurationMs).coerceAtMost(totalDur)
                    if (safeSeek > 0L && kotlin.math.abs(player.currentPosition - safeSeek) > 600L) {
                        lastSeekTriggeredAtMs = System.currentTimeMillis()
                        player.seekTo(safeSeek)
                    }
                }
            }
        })

        player.setMediaItem(MediaItem.fromUri(mediaUri))
        if (seekMs > 0L) {
            lastSeekTriggeredAtMs = System.currentTimeMillis()
            player.seekTo(seekMs)
        }
        player.prepare()
        startLoopMonitor(player)
    }

    private fun startLoopMonitor(player: ExoPlayer) {
        loopMonitorJob?.cancel()
        loopMonitorJob = scope.launch {
            while (isActive && exoPlayer === player) {
                delay(150L)
                if (!isCurrentlyPaused && player.playbackState == Player.STATE_READY) {
                    runCatching {
                        val pos = player.currentPosition
                        val nowMs = System.currentTimeMillis()
                        val pastEnd = pos >= activeLoopEndMs
                        val beforeStart = activeSeekMs > 800L && pos < activeSeekMs - 800L && (nowMs - lastSeekTriggeredAtMs > 900L)
                        if (pastEnd || beforeStart) {
                            lastSeekTriggeredAtMs = nowMs
                            player.seekTo(activeSeekMs)
                        }
                    }
                }
            }
        }
    }

    fun setPaused(paused: Boolean) {
        isCurrentlyPaused = paused
        val player = exoPlayer ?: return
        runCatching {
            player.playWhenReady = !paused
        }
    }

    fun stop() {
        loadJob?.cancel()
        loadJob = null
        loopMonitorJob?.cancel()
        loopMonitorJob = null
        exoPlayer?.let { player ->
            runCatching {
                player.stop()
                player.release()
            }
        }
        exoPlayer = null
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
    var onlineTracks by remember {
        mutableStateOf(getCachedItunesSongs("") ?: SOOTHING_ONLINE_TRACKS)
    }
    var isSearchingOnline by remember { mutableStateOf(false) }
    var playingTrackId by remember { mutableStateOf<String?>(null) }
    var isPausedPreview by remember { mutableStateOf(false) }

    // Unified Instagram-style Full-Screen Trimmer Target (Online OR Local Phone Track)
    var trimTarget by remember { mutableStateOf<ActiveTrimTarget?>(null) }

    // Live fast debounced + cached iTunes Search API call
    LaunchedEffect(searchQuery) {
        val cached = getCachedItunesSongs(searchQuery)
        if (cached != null) {
            onlineTracks = cached
            isSearchingOnline = false
            return@LaunchedEffect
        }
        isSearchingOnline = true
        if (searchQuery.isNotBlank()) {
            delay(180L)
        }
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

    // Zero-permission OpenDocument picker per Google Play Policy
    val phoneAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            player.stop()
            playingTrackId = null
            scope.launch {
                val meta = inspectLocalAudioUri(context, uri)
                trimTarget = ActiveTrimTarget(
                    id = "local_${uri.hashCode()}",
                    title = meta.title,
                    artist = meta.artist,
                    coverUrl = null,
                    streamUrl = null,
                    localUri = uri,
                    totalDurationMs = meta.durationMs,
                    synthPresetIndex = 0
                )
            }
        }
    }

    if (trimTarget == null) {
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
                        text = "Tap song to trim",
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
                                        playingTrackId = null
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
                                            playingTrackId = null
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
    }

    // Full-Screen Instagram-Style Music Trimmer Overlay
    trimTarget?.let { target ->
        val matchingPrev = currentSelection?.takeIf { it.title == target.title }
        Dialog(
            onDismissRequest = {
                player.stop()
                trimTarget = null
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
            InstagramFullTrimmerOverlay(
                target = target,
                initialStartMs = matchingPrev?.startMs ?: 0L,
                initialClipSec = if ((matchingPrev?.durationMs ?: 15_000L) >= 23_000L) 30 else 15,
                initialShowLyrics = matchingPrev?.showLyrics ?: false,
                initialLyricsText = matchingPrev?.lyricsText,
                initialFontStyle = matchingPrev?.fontStyle ?: "POETIC_ITALIC",
                onCancel = {
                    player.stop()
                    trimTarget = null
                },
                onDone = { finalStartMs, finalClipMs, extractedAudioBase64, showLyrics, lyricsText, fontStyle ->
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
                            synthPresetIndex = target.synthPresetIndex,
                            showLyrics = showLyrics,
                            lyricsText = if (showLyrics) lyricsText?.takeIf { it.isNotBlank() } else null,
                            fontStyle = fontStyle
                        )
                    )
                    trimTarget = null
                    onDismiss()
                }
            )
        }
    }
}

@Composable
fun InstagramFullTrimmerOverlay(
    target: ActiveTrimTarget,
    initialStartMs: Long,
    initialClipSec: Int,
    initialShowLyrics: Boolean = false,
    initialLyricsText: String? = null,
    initialFontStyle: String = "POETIC_ITALIC",
    onCancel: () -> Unit,
    onDone: (
        startMs: Long,
        durationMs: Long,
        audioBase64: String?,
        showLyrics: Boolean,
        lyricsText: String?,
        fontStyle: String
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val audioController = remember { StoryAudioPlayerController(context) }
    val waveformScrollState = rememberScrollState()

    var resolvedTotalDurationMs by remember(target.id) {
        mutableLongStateOf(target.totalDurationMs.coerceAtLeast(15_000L))
    }
    var trimStartMs by remember(target.id) { mutableLongStateOf(initialStartMs.coerceAtLeast(0L)) }
    var trimClipSec by remember(target.id) { mutableIntStateOf(if (initialClipSec >= 23) 30 else 15) }
    var showLyrics by remember(target.id) { mutableStateOf(initialShowLyrics) }
    var customLyricsText by remember(target.id) { mutableStateOf(initialLyricsText ?: "") }
    var selectedFontStyle by remember(target.id) { mutableStateOf(MusicLyricFontStyle.fromId(initialFontStyle)) }
    var showEditLyricDialog by remember(target.id) { mutableStateOf(false) }
    var draftLyricInput by remember(target.id) { mutableStateOf("") }
    var isPlaying by remember(target.id) { mutableStateOf(true) }
    var isConfirming by remember(target.id) { mutableStateOf(false) }

    val selectedClipMs = (trimClipSec * 1000L).coerceIn(15_000L, 30_000L)
    val effectivePlaybackClipMs = selectedClipMs.coerceAtMost(resolvedTotalDurationMs.coerceAtLeast(5_000L))
    val maxStartMs = (resolvedTotalDurationMs - effectivePlaybackClipMs).coerceAtLeast(0L)
    val safeStartMs = trimStartMs.coerceIn(0L, maxStartMs)
    val endMs = (safeStartMs + effectivePlaybackClipMs).coerceAtMost(resolvedTotalDurationMs)

    val displayedLyricsText = remember(
        customLyricsText,
        target.title,
        target.artist,
        safeStartMs,
        resolvedTotalDurationMs
    ) {
        customLyricsText.trim().ifBlank {
            buildSyncedMusicLyricLine(
                title = target.title,
                artist = target.artist,
                startMs = safeStartMs,
                totalDurationMs = resolvedTotalDurationMs
            )
        }
    }

    val currentTrimStartMs by rememberUpdatedState(safeStartMs)
    val currentMaxStartMs by rememberUpdatedState(maxStartMs)
    val currentEffectiveClipMs by rememberUpdatedState(effectivePlaybackClipMs)

    DisposableEffect(target.id, target.streamUrl, target.localUri) {
        audioController.start(
            streamUrl = target.streamUrl,
            audioBase64 = null,
            localUri = target.localUri,
            startMs = safeStartMs,
            durationMs = effectivePlaybackClipMs,
            synthPresetIndex = target.synthPresetIndex,
            onDurationKnown = { realDur ->
                if (realDur > 3_000L) {
                    resolvedTotalDurationMs = realDur
                }
            }
        )
        onDispose { audioController.stop() }
    }

    BackHandler {
        audioController.stop()
        onCancel()
    }

    if (showEditLyricDialog) {
        AlertDialog(
            onDismissRequest = { showEditLyricDialog = false },
            title = { Text("Customize Lyric Line ✨") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draftLyricInput,
                        onValueChange = { if (it.length <= 200) draftLyricInput = it },
                        placeholder = { Text("Apni pasandida line likhein...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Khali chhodne par auto-synced line dikhegi.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        customLyricsText = draftLyricInput.trim()
                        showEditLyricDialog = false
                    }
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        customLyricsText = ""
                        showEditLyricDialog = false
                    }
                ) {
                    Text("Reset Auto")
                }
            }
        )
    }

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
            // 1. Top Bar: Cancel, Song Title + Mode Status, Done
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
                            audioController.stop()
                            onCancel()
                        },
                        modifier = Modifier.testTag("trimmer_top_cancel")
                    ) {
                        Text("Cancel", color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                    ) {
                        AlbumCoverArt(coverUrl = target.coverUrl, size = 32.dp)
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = target.title,
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (showLyrics) {
                                    "Lyrics: On (${selectedFontStyle.shortLabel}) ✨"
                                } else {
                                    "Lyrics: Off (Clean Music) 🎵"
                                },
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
                                        clipDurationMs = effectivePlaybackClipMs
                                    )
                                }
                                isConfirming = false
                                audioController.stop()
                                onDone(
                                    safeStartMs,
                                    selectedClipMs,
                                    audioB64,
                                    showLyrics,
                                    if (showLyrics) displayedLyricsText else null,
                                    selectedFontStyle.id
                                )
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

            // 2. Center Preview: Clean Music Artwork OR Synced/Custom Lyrics Preview
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF131A1E),
                    border = BorderStroke(
                        1.5.dp,
                        Brush.linearGradient(listOf(Color(0xFFFFD54F), Color(0xFFFF2D7A), Color(0xFF9C27B0)))
                    ),
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .size(286.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!showLyrics) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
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
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.08f)
                                ) {
                                    Text(
                                        text = "Background Music Only (${trimClipSec}s)",
                                        color = Color.White.copy(alpha = 0.78f),
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(listOf(Color(0xFF28114D), Color(0xFF880E4F))),
                                        RoundedCornerShape(18.dp)
                                    )
                                    .padding(16.dp)
                            ) {
                                Column(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalArrangement = Arrangement.SpaceBetween,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            AlbumCoverArt(coverUrl = target.coverUrl, size = 24.dp)
                                            Text(
                                                text = target.title,
                                                color = Color.White.copy(alpha = 0.85f),
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color.White.copy(alpha = 0.16f),
                                            modifier = Modifier
                                                .minimumInteractiveComponentSize()
                                                .clickable {
                                                    draftLyricInput = customLyricsText
                                                    showEditLyricDialog = true
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = "Edit Lyric Line",
                                                    tint = Color.White,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = "Edit",
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = displayedLyricsText,
                                        style = selectedFontStyle.toTextStyle(18f),
                                        color = Color.White,
                                        textAlign = TextAlign.Center,
                                        maxLines = 5,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 4.dp)
                                    )

                                    Text(
                                        text = "${formatMusicTime(safeStartMs)} – ${formatMusicTime(endMs)} • ${selectedFontStyle.shortLabel}",
                                        color = Color(0xFFFFD54F),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 3. Bottom Controls: Optional Lyrics Toggle + Aa Font Pills + Wide Scrollable Waveform + 15s/30s Toggle
            Surface(
                color = Color(0xFF0F151A),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Optional Lyrics On/Off Pill + Circular Aa Font-Style Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (showLyrics) Color(0xFF008069) else Color.White.copy(alpha = 0.12f),
                            border = BorderStroke(
                                1.dp,
                                if (showLyrics) Color(0xFF80CBC4) else Color.White.copy(alpha = 0.2f)
                            ),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { showLyrics = !showLyrics }
                                .testTag("music_picker_lyrics_toggle")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (showLyrics) "Show Lyrics: On" else "Show Lyrics: Off",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        if (showLyrics) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MusicLyricFontStyle.entries.forEach { fontOpt ->
                                    val isSelectedFont = selectedFontStyle == fontOpt
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable { selectedFontStyle = fontOpt }
                                            .testTag("lyric_font_${fontOpt.id}")
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelectedFont) Color(0xFF26A69A)
                                                    else Color.White.copy(alpha = 0.12f)
                                                )
                                                .border(
                                                    width = if (isSelectedFont) 1.5.dp else 1.dp,
                                                    color = if (isSelectedFont) Color.White else Color.White.copy(alpha = 0.25f),
                                                    shape = CircleShape
                                                )
                                        ) {
                                            Text(
                                                text = "Aa",
                                                style = fontOpt.toTextStyle(13f),
                                                color = Color.White,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Clean audio only",
                                color = Color.White.copy(alpha = 0.58f),
                                fontSize = 11.sp
                            )
                        }
                    }

                    // Wide Scrollable Full-Track Waveform + 15s / 30s Duration Toggle Pill right next to it
                    val selectionBrush = Brush.linearGradient(
                        listOf(Color(0xFFFFD54F), Color(0xFFFF2D7A), Color(0xFF9C27B0))
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .height(62.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xFF1A242B))
                                .testTag("instagram_trimmer_slider")
                        ) {
                            val viewportWidthDp = maxWidth
                            val trackDurationSec = (resolvedTotalDurationMs / 1000f).coerceAtLeast(15f)
                            val desiredTrackWidthDp = (trackDurationSec * 14f).dp.coerceIn(viewportWidthDp, 2200.dp)
                            val trackWidthPx = with(density) { desiredTrackWidthDp.toPx() }.coerceAtLeast(1f)
                            val barCount = (desiredTrackWidthDp.value / 7f).toInt().coerceIn(34, 240)

                            val windowFraction = (effectivePlaybackClipMs.toFloat() / resolvedTotalDurationMs.toFloat()).coerceIn(0.06f, 1f)
                            val windowWidthPx = (trackWidthPx * windowFraction).coerceAtLeast(with(density) { 40.dp.toPx() })
                            val draggableSpanPx = (trackWidthPx - windowWidthPx).coerceAtLeast(0f)
                            val startFraction = if (maxStartMs > 0L) {
                                (safeStartMs.toFloat() / resolvedTotalDurationMs.toFloat()).coerceIn(0f, (1f - windowFraction).coerceAtLeast(0f))
                            } else 0f
                            val endFraction = (startFraction + windowFraction).coerceAtMost(1f)

                            // Auto-scroll gently if active window is scrolled past on initial track load / duration toggle
                            LaunchedEffect(target.id, trimClipSec, resolvedTotalDurationMs) {
                                if (maxStartMs > 0L && desiredTrackWidthDp > viewportWidthDp) {
                                    val viewportPx = with(density) { viewportWidthDp.toPx() }
                                    val desiredScroll = ((safeStartMs.toFloat() / maxStartMs.toFloat()) * (trackWidthPx - viewportPx))
                                        .toInt()
                                        .coerceAtLeast(0)
                                    waveformScrollState.animateScrollTo(desiredScroll)
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .horizontalScroll(waveformScrollState)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(desiredTrackWidthDp)
                                        .fillMaxHeight()
                                        .pointerInput(target.id, draggableSpanPx, maxStartMs) {
                                            detectTapGestures { offset ->
                                                if (currentMaxStartMs <= 0L || draggableSpanPx <= 0f) return@detectTapGestures
                                                val targetLeftPx = (offset.x - windowWidthPx / 2f).coerceIn(0f, draggableSpanPx)
                                                val newStartMs = ((targetLeftPx / draggableSpanPx) * currentMaxStartMs.toFloat())
                                                    .toLong()
                                                    .coerceIn(0L, currentMaxStartMs)
                                                trimStartMs = newStartMs
                                                isPlaying = true
                                                audioController.updateTrimWindow(newStartMs, currentEffectiveClipMs)
                                            }
                                        }
                                        .pointerInput(target.id, draggableSpanPx, maxStartMs, windowWidthPx) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                if (currentMaxStartMs <= 0L || draggableSpanPx <= 0f) return@awaitEachGesture
                                                val curLeftPx = (currentTrimStartMs.toFloat() / currentMaxStartMs.toFloat()) * draggableSpanPx
                                                val curRightPx = curLeftPx + windowWidthPx
                                                val hitMarginPx = 28f
                                                val isWholeTrackFits = desiredTrackWidthDp <= viewportWidthDp
                                                if (!isWholeTrackFits && down.position.x !in (curLeftPx - hitMarginPx)..(curRightPx + hitMarginPx)) {
                                                    return@awaitEachGesture
                                                }
                                                var dragLeftPx = curLeftPx
                                                horizontalDrag(down.id) { change ->
                                                    val dx = change.position.x - change.previousPosition.x
                                                    change.consume()
                                                    dragLeftPx = (dragLeftPx + dx).coerceIn(0f, draggableSpanPx)
                                                    val newStartMs = ((dragLeftPx / draggableSpanPx) * currentMaxStartMs.toFloat())
                                                        .toLong()
                                                        .coerceIn(0L, currentMaxStartMs)
                                                    if (newStartMs != trimStartMs) {
                                                        trimStartMs = newStartMs
                                                        isPlaying = true
                                                        audioController.updateTrimWindow(newStartMs, currentEffectiveClipMs)
                                                    }
                                                }
                                            }
                                        },
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    // Full-track dense waveform bars
                                    Row(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        for (idx in 0 until barCount) {
                                            val ratio = WAVEFORM_HEIGHTS[idx % WAVEFORM_HEIGHTS.size]
                                            val barPos = idx.toFloat() / (barCount - 1).coerceAtLeast(1)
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

                                    // Draggable Yellow-Pink-Purple Gradient Selection Box
                                    val windowOffsetDp = desiredTrackWidthDp * startFraction
                                    val windowWidthDp = (desiredTrackWidthDp * windowFraction).coerceAtLeast(40.dp)
                                    Box(
                                        modifier = Modifier
                                            .offset(x = windowOffsetDp)
                                            .width(windowWidthDp)
                                            .fillMaxHeight()
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(Color.White.copy(alpha = 0.09f))
                                            .border(2.5.dp, selectionBrush, RoundedCornerShape(14.dp))
                                            .padding(horizontal = 4.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(22.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(Color(0xFFFFD54F))
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .width(3.dp)
                                                    .height(22.dp)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(Color(0xFF9C27B0))
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Duration Limit Toggle Pill (15s / 30s, max 30s) placed directly next to the waveform
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF008069),
                            border = BorderStroke(1.5.dp, Color(0xFF80CBC4)),
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .heightIn(min = 56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    val nextSec = if (trimClipSec == 15) 30 else 15
                                    trimClipSec = nextSec
                                    val nextClipMs = (nextSec * 1000L).coerceAtMost(resolvedTotalDurationMs.coerceAtLeast(5_000L))
                                    val nextMaxStart = (resolvedTotalDurationMs - nextClipMs).coerceAtLeast(0L)
                                    val nextStart = trimStartMs.coerceIn(0L, nextMaxStart)
                                    trimStartMs = nextStart
                                    isPlaying = true
                                    audioController.updateTrimWindow(nextStart, nextClipMs)
                                }
                                .testTag("music_picker_duration_toggle")
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "${trimClipSec}s",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Text(
                                    text = if (trimClipSec == 15) "15s/30s" else "Max 30s",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }

                    // Bottom info: Live Start/End Timestamps + Play/Pause Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${formatMusicTime(safeStartMs)} – ${formatMusicTime(endMs)} (${trimClipSec}s clip)",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (maxStartMs > 0L) {
                                    "Slide or scroll full waveform (${formatMusicTime(resolvedTotalDurationMs)})"
                                } else {
                                    "Full available track selected (${formatMusicTime(resolvedTotalDurationMs)})"
                                },
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 11.sp
                            )
                        }

                        IconButton(
                            onClick = {
                                val nextPlaying = !isPlaying
                                isPlaying = nextPlaying
                                audioController.setPaused(!nextPlaying)
                            },
                            modifier = Modifier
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
