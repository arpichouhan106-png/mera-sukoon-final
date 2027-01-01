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
import androidx.media3.common.PlaybackException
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
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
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
        durationLabel = "6:12",
        totalDurationMs = 372_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
        synthPresetIndex = 0
    ),
    OnlineMusicTrack(
        id = "bansuri",
        title = "Bansuri Sukoon",
        artist = "Flute Serenade",
        mood = "Peaceful Flute",
        durationLabel = "7:05",
        totalDurationMs = 425_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
        synthPresetIndex = 1
    ),
    OnlineMusicTrack(
        id = "raat_piano",
        title = "Raat Ka Piano",
        artist = "Midnight Keys",
        mood = "Soft Piano",
        durationLabel = "5:44",
        totalDurationMs = 344_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3",
        synthPresetIndex = 2
    ),
    OnlineMusicTrack(
        id = "dil_se_lofi",
        title = "Dil Se Lo-Fi",
        artist = "Chai & Chill",
        mood = "Lo-Fi Beats",
        durationLabel = "5:02",
        totalDurationMs = 302_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3",
        synthPresetIndex = 3
    ),
    OnlineMusicTrack(
        id = "sufi_shaam",
        title = "Sufi Shaam",
        artist = "Noor Ensemble",
        mood = "Soulful Acoustic",
        durationLabel = "5:53",
        totalDurationMs = 353_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-5.mp3",
        synthPresetIndex = 4
    ),
    OnlineMusicTrack(
        id = "acoustic_morning",
        title = "Acoustic Morning",
        artist = "Subah Collective",
        mood = "Fresh & Warm",
        durationLabel = "4:39",
        totalDurationMs = 279_000L,
        streamUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-6.mp3",
        synthPresetIndex = 5
    ),
    OnlineMusicTrack(
        id = "chaandni_nights",
        title = "Chaandni Nights",
        artist = "Sitar Lo-Fi",
        mood = "Dreamy",
        durationLabel = "5:25",
        totalDurationMs = 325_000L,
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
    val cachedAtMs: Long,
    val isFallbackOnly: Boolean = false
)

const val MAX_FULL_SONG_DURATION_MS = 420_000L // 7 minutes full-song support

private const val ITUNES_CACHE_TTL_MS = 10L * 60L * 1000L
private const val ITUNES_FALLBACK_CACHE_TTL_MS = 60L * 1000L
private const val ITUNES_DEFAULT_QUERY = "arijit singh hindi"
private val itunesSearchCache = ConcurrentHashMap<String, CachedItunesResult>()

fun getCachedItunesSongs(query: String): List<OnlineMusicTrack>? {
    val key = query.trim().lowercase().ifEmpty { ITUNES_DEFAULT_QUERY }
    val cached = itunesSearchCache[key] ?: return null
    val ttl = if (cached.isFallbackOnly) ITUNES_FALLBACK_CACHE_TTL_MS else ITUNES_CACHE_TTL_MS
    val isFresh = System.currentTimeMillis() - cached.cachedAtMs <= ttl
    return if (isFresh && cached.tracks.isNotEmpty()) cached.tracks else null
}

suspend fun prefetchDefaultItunesSongs() {
    if (getCachedItunesSongs("") == null) {
        searchItunesSongs("")
    }
}

private fun cleanMusicText(raw: String): String = raw
    .replace("&quot;", "\"")
    .replace("&#039;", "'")
    .replace("&apos;", "'")
    .replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .trim()

private fun parseJioSaavnDurationMs(item: JSONObject): Long {
    val raw = item.opt("duration") ?: return 240_000L
    val secs = when (raw) {
        is Number -> raw.toLong()
        is String -> {
            val s = raw.trim()
            if (":" in s) {
                val parts = s.split(":")
                val mins = parts.getOrNull(0)?.toLongOrNull() ?: 0L
                val rem = parts.getOrNull(1)?.toLongOrNull() ?: 0L
                mins * 60L + rem
            } else {
                s.toDoubleOrNull()?.toLong() ?: 240L
            }
        }
        else -> 240L
    }
    return (secs * 1000L).coerceAtLeast(30_000L)
}

private fun extractJioSaavnStreamUrl(item: JSONObject): String? {
    val arr = item.optJSONArray("downloadUrl")
    if (arr != null && arr.length() > 0) {
        var bestUrl: String? = null
        var bestScore = -1
        for (i in 0 until arr.length()) {
            val rawEntry = arr.opt(i)
            val (rawUrl, quality) = when (rawEntry) {
                is JSONObject -> rawEntry.optString("url", rawEntry.optString("link", "")).trim() to
                    rawEntry.optString("quality", "").lowercase()
                is String -> rawEntry.trim() to ""
                else -> continue
            }
            if (rawUrl.isEmpty()) continue
            val httpsUrl = if (rawUrl.startsWith("http://")) rawUrl.replaceFirst("http://", "https://") else rawUrl
            val score = when {
                "320" in quality || "_320" in httpsUrl -> 4
                "160" in quality || "_160" in httpsUrl -> 3
                "96" in quality || "_96" in httpsUrl -> 2
                "48" in quality || "_48" in httpsUrl -> 1
                else -> i
            }
            if (score >= bestScore) {
                bestScore = score
                bestUrl = httpsUrl
            }
        }
        if (!bestUrl.isNullOrBlank()) return bestUrl
    }
    val direct = item.optString("media_url", item.optString("previewUrl", "")).trim()
    return direct.takeIf { it.isNotEmpty() }?.let {
        if (it.startsWith("http://")) it.replaceFirst("http://", "https://") else it
    }
}

private fun extractJioSaavnCoverUrl(item: JSONObject): String? {
    val arr = item.optJSONArray("image")
    if (arr != null && arr.length() > 0) {
        for (i in arr.length() - 1 downTo 0) {
            val obj = arr.optJSONObject(i) ?: continue
            val rawUrl = obj.optString("url", obj.optString("link", "")).trim()
            if (rawUrl.isNotEmpty()) {
                return if (rawUrl.startsWith("http://")) rawUrl.replaceFirst("http://", "https://") else rawUrl
            }
        }
    }
    val str = item.optString("image", "").trim()
    return str.takeIf { it.startsWith("http") }?.let {
        if (it.startsWith("http://")) it.replaceFirst("http://", "https://") else it
    }
}

private fun extractJioSaavnArtist(item: JSONObject): String {
    val artistsObj = item.optJSONObject("artists")
    val primaryArr = artistsObj?.optJSONArray("primary")
    if (primaryArr != null && primaryArr.length() > 0) {
        val names = (0 until primaryArr.length())
            .mapNotNull { primaryArr.optJSONObject(it)?.optString("name", "")?.trim()?.takeIf { n -> n.isNotEmpty() } }
        if (names.isNotEmpty()) return cleanMusicText(names.take(2).joinToString(", "))
    }
    val paArr = item.optJSONArray("primaryArtists")
    if (paArr != null && paArr.length() > 0) {
        val names = (0 until paArr.length())
            .mapNotNull { paArr.optJSONObject(it)?.optString("name", "")?.trim()?.takeIf { n -> n.isNotEmpty() } }
        if (names.isNotEmpty()) return cleanMusicText(names.take(2).joinToString(", "))
    }
    val paStr = item.optString("primaryArtists", "").trim()
    if (paStr.isNotEmpty()) return cleanMusicText(paStr)
    val subtitle = item.optString("subtitle", "").trim()
    if (subtitle.isNotEmpty()) return cleanMusicText(subtitle)
    return "Artist"
}

private fun queryJioSaavnFullSongs(endpointTemplate: String, encodedQuery: String): List<OnlineMusicTrack> {
    var connection: HttpURLConnection? = null
    return try {
        val url = URL(endpointTemplate.replace("{query}", encodedQuery))
        connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 6500
            useCaches = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeraSukoon/1.0 (Android)")
        }
        if (connection.responseCode !in 200..299) {
            return emptyList()
        }
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val dataObj = json.optJSONObject("data")
        val results = dataObj?.optJSONArray("results") ?: json.optJSONArray("results") ?: return emptyList()
        val parsed = ArrayList<OnlineMusicTrack>(results.length())
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val streamUrl = extractJioSaavnStreamUrl(item) ?: continue
            val rawTitle = item.optString("name", item.optString("title", "")).trim()
            val title = cleanMusicText(rawTitle)
            if (title.isEmpty()) continue
            val artist = extractJioSaavnArtist(item)
            val totalMs = parseJioSaavnDurationMs(item)
            val lang = item.optString("language", "Music").trim().replaceFirstChar { it.uppercase() }.ifEmpty { "Music" }
            val coverUrl = extractJioSaavnCoverUrl(item)
            val songId = item.optString("id", i.toString()).ifBlank { i.toString() }
            parsed.add(
                OnlineMusicTrack(
                    id = "saavn_$songId",
                    title = title,
                    artist = artist,
                    mood = lang,
                    coverUrl = coverUrl,
                    durationLabel = formatMusicTime(totalMs),
                    totalDurationMs = totalMs,
                    streamUrl = streamUrl,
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

private fun queryItunesFallbackSongs(encodedQuery: String): List<OnlineMusicTrack> {
    var connection: HttpURLConnection? = null
    return try {
        val url = URL("https://itunes.apple.com/search?term=$encodedQuery&media=music&entity=song&limit=20&country=IN")
        connection = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 3500
            readTimeout = 4500
            useCaches = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeraSukoon/1.0 (Android)")
        }
        if (connection.responseCode !in 200..299) {
            return emptyList()
        }
        val body = connection.inputStream.bufferedReader().use { it.readText() }
        val json = JSONObject(body)
        val results = json.optJSONArray("results") ?: return emptyList()
        val parsed = ArrayList<OnlineMusicTrack>(results.length())
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val rawPreview = item.optString("previewUrl", "").trim()
            val previewUrl = if (rawPreview.startsWith("http://")) rawPreview.replace("http://", "https://") else rawPreview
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
        parsed
    } catch (_: Exception) {
        emptyList()
    } finally {
        runCatching { connection?.disconnect() }
    }
}

/**
 * Fetches full-length 4–5 minute playable songs with album artwork & highest-bitrate HTTPS streams
 * from public JioSaavn endpoints, cleanly falling back to iTunes preview search if unreachable.
 */
suspend fun searchItunesSongs(query: String): List<OnlineMusicTrack> {
    val effectiveQuery = query.trim().ifEmpty { ITUNES_DEFAULT_QUERY }
    val cacheKey = effectiveQuery.lowercase()
    getCachedItunesSongs(cacheKey)?.let { return it }

    return withContext(Dispatchers.IO) {
        getCachedItunesSongs(cacheKey)?.let { return@withContext it }
        val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
        val jioSaavnEndpoints = listOf(
            "https://saavn.dev/api/search/songs?query={query}&limit=20",
            "https://saavn.sumit.co/api/search/songs?query={query}&limit=20",
            "https://jiosaavn-api-privatecvc2.vercel.app/search/songs?query={query}&limit=20"
        )
        var fullResults: List<OnlineMusicTrack> = emptyList()
        for (endpoint in jioSaavnEndpoints) {
            val attempt = queryJioSaavnFullSongs(
                endpointTemplate = endpoint,
                encodedQuery = encoded
            )
            if (attempt.isNotEmpty()) {
                fullResults = attempt
                break
            }
        }
        val isFallbackOnly = fullResults.isEmpty()
        val finalResults = if (fullResults.isNotEmpty()) {
            fullResults
        } else {
            queryItunesFallbackSongs(encoded)
        }
        if (finalResults.isNotEmpty()) {
            itunesSearchCache[cacheKey] = CachedItunesResult(
                tracks = finalResults,
                cachedAtMs = System.currentTimeMillis(),
                isFallbackOnly = isFallbackOnly
            )
        }
        finalResults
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

    private val _isSongReady = MutableStateFlow(false)
    val isSongReady: StateFlow<Boolean> = _isSongReady.asStateFlow()

    private val _isSongBuffering = MutableStateFlow(false)
    val isSongBuffering: StateFlow<Boolean> = _isSongBuffering.asStateFlow()

    private val _hasSongError = MutableStateFlow(false)
    val hasSongError: StateFlow<Boolean> = _hasSongError.asStateFlow()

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
        _isSongReady.value = false
        _hasSongError.value = false
        val hasSource = localUri != null || !audioBase64.isNullOrBlank() || !streamUrl.isNullOrBlank()
        _isSongBuffering.value = hasSource

        val cleanStart = startMs.coerceAtLeast(0L)
        val cleanDur = durationMs.coerceIn(3_000L, MAX_FULL_SONG_DURATION_MS)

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
                    else -> {
                        _isSongBuffering.value = false
                        return@launch
                    }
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
                _hasSongError.value = true
            }
        }
    }

    /**
     * Seeks an already-prepared ExoPlayer smoothly without re-buffering when adjusting trimmer sliders.
     */
    fun updateTrimWindow(startMs: Long, durationMs: Long) {
        val cleanStart = startMs.coerceAtLeast(0L)
        val cleanDur = durationMs.coerceIn(3_000L, MAX_FULL_SONG_DURATION_MS)
        activeSeekMs = cleanStart
        activeLoopEndMs = cleanStart + cleanDur
        val player = exoPlayer ?: return
        runCatching {
            val rawTotal = player.duration
            val hasValidTotal = rawTotal > 1000L && rawTotal != C.TIME_UNSET
            val safeSeek = if (hasValidTotal) cleanStart.coerceIn(0L, (rawTotal - 1000L).coerceAtLeast(0L)) else cleanStart
            activeSeekMs = safeSeek
            activeLoopEndMs = if (hasValidTotal) (safeSeek + cleanDur).coerceAtMost(rawTotal) else (safeSeek + cleanDur)
            lastSeekTriggeredAtMs = System.currentTimeMillis()
            player.seekTo(safeSeek)
            isCurrentlyPaused = false
            player.playWhenReady = true
            player.play()
        }
    }

    fun getCurrentPositionMs(): Long = runCatching {
        val nowMs = System.currentTimeMillis()
        // Keep activeSeekMs briefly right after seekTo so UI lyrics never flicker back to stale position
        if (nowMs - lastSeekTriggeredAtMs < 350L) {
            return@runCatching activeSeekMs.coerceAtLeast(0L)
        }
        exoPlayer?.currentPosition?.coerceAtLeast(0L) ?: activeSeekMs
    }.getOrDefault(activeSeekMs)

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
            .setLoadControl(com.example.data.CloudinaryMediaHelper.buildFastLoadControl())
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
                if (exoPlayer !== player) return
                when (playbackState) {
                    Player.STATE_BUFFERING -> {
                        _isSongBuffering.value = true
                    }
                    Player.STATE_READY -> {
                        _isSongReady.value = true
                        _isSongBuffering.value = false
                        _hasSongError.value = false
                        if (!didSyncDuration) {
                            val rawDur = player.duration
                            if (rawDur > 3_000L && rawDur != C.TIME_UNSET) {
                                didSyncDuration = true
                                onDurationKnown?.invoke(rawDur)
                                val safeSeek = activeSeekMs.coerceIn(0L, (rawDur - 1000L).coerceAtLeast(0L))
                                activeSeekMs = safeSeek
                                activeLoopEndMs = (safeSeek + clipDurationMs).coerceAtMost(rawDur)
                                if (safeSeek > 0L && kotlin.math.abs(player.currentPosition - safeSeek) > 600L) {
                                    lastSeekTriggeredAtMs = System.currentTimeMillis()
                                    player.seekTo(safeSeek)
                                }
                            }
                        }
                    }
                    Player.STATE_ENDED, Player.STATE_IDLE -> {
                        _isSongBuffering.value = false
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (exoPlayer !== player) return
                _isSongReady.value = false
                _isSongBuffering.value = false
                _hasSongError.value = true
            }
        })

        player.setMediaItem(MediaItem.fromUri(mediaUri))
        if (seekMs > 0L) {
            lastSeekTriggeredAtMs = System.currentTimeMillis()
            player.seekTo(seekMs)
        }
        player.prepare()
        startLoopMonitor(player, clipDurationMs) { knownDur ->
            if (!didSyncDuration) {
                didSyncDuration = true
                onDurationKnown?.invoke(knownDur)
            }
        }
    }

    private fun startLoopMonitor(
        player: ExoPlayer,
        clipDurationMs: Long,
        onLateDurationKnown: (Long) -> Unit
    ) {
        loopMonitorJob?.cancel()
        loopMonitorJob = scope.launch {
            while (isActive && exoPlayer === player) {
                delay(150L)
                if (player.playbackState == Player.STATE_READY) {
                    val rawDur = player.duration
                    if (rawDur > 3_000L && rawDur != C.TIME_UNSET) {
                        onLateDurationKnown(rawDur)
                        activeLoopEndMs = (activeSeekMs + clipDurationMs).coerceAtMost(rawDur)
                    }
                }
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
            if (paused) {
                player.playWhenReady = false
                player.pause()
            } else {
                player.playWhenReady = true
                player.play()
            }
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
        _isSongReady.value = false
        _isSongBuffering.value = false
        _hasSongError.value = false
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
    val pickerLifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(pickerLifecycleOwner, player) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                player.stop()
            }
        }
        pickerLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            pickerLifecycleOwner.lifecycle.removeObserver(observer)
            player.stop()
        }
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
                                                        durationMs = track.totalDurationMs.coerceIn(3_000L, MAX_FULL_SONG_DURATION_MS),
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
                                            text = "${track.artist} • ${track.durationLabel} • ${track.mood}",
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
                initialClipSec = ((matchingPrev?.durationMs ?: 15_000L) / 1000L).toInt()
                    .coerceIn(15, (MAX_FULL_SONG_DURATION_MS / 1000L).toInt()),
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

enum class ReelsLyricStyle(
    val id: String,
    val label: String,
    val iconSymbol: String
) {
    NONE("NONE", "Off", "🚫"),
    BOLD_STACK("BOLD_STACK", "Classic", "Aa"),
    POETIC_SERIF("POETIC_SERIF", "Bold", "A⚡"),
    TYPEWRITER("TYPEWRITER", "Typewriter", "⌨"),
    HIGHLIGHT_BOX("HIGHLIGHT_BOX", "Neon", "✨");

    companion object {
        fun fromId(id: String?): ReelsLyricStyle =
            entries.firstOrNull { it.id == id } ?: BOLD_STACK
    }
}

const val MAX_DYNAMIC_LYRICS_DURATION_MS = 420_000L // 7 minutes
private const val DYNAMIC_LYRICS_LINE_STEP_MS = 3_800L // ~111 timed lines across 7 minutes

data class TimedLyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String
) {
    val timeMs: Long get() = startMs
}

private val syncedLyricsCache = ConcurrentHashMap<String, List<TimedLyricLine>>()
private val LRC_TIMESTAMP_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")

private fun cleanTrackQueryText(raw: String): String =
    raw
        .replace(Regex("""\s*[\(\[](?:from|official|feat\.?|ft\.?|remix|version|lyric|audio|video)[^\)\]]*[\)\]]""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s+-\s+.*$"""), "")
        .trim()

fun parseLrcSyncedLyrics(
    lrcRaw: String,
    fallbackDurationMs: Long = MAX_DYNAMIC_LYRICS_DURATION_MS
): List<TimedLyricLine> {
    if (lrcRaw.isBlank()) return emptyList()
    val parsed = mutableListOf<Pair<Long, String>>()
    lrcRaw.lineSequence().forEach { line ->
        val matches = LRC_TIMESTAMP_REGEX.findAll(line).toList()
        if (matches.isEmpty()) return@forEach
        val lyricText = cleanMusicText(line.replace(LRC_TIMESTAMP_REGEX, ""))
        if (lyricText.isBlank()) return@forEach
        matches.forEach { m ->
            val mins = m.groupValues[1].toLongOrNull() ?: return@forEach
            val secs = m.groupValues[2].toLongOrNull() ?: return@forEach
            val fracRaw = m.groupValues[3]
            val millis = when (fracRaw.length) {
                0 -> 0L
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                else -> fracRaw.take(3).toLongOrNull() ?: 0L
            }
            val startMs = (mins * 60_000L) + (secs * 1_000L) + millis
            parsed.add(startMs to lyricText)
        }
    }
    if (parsed.isEmpty()) return emptyList()
    val sorted = parsed
        .distinctBy { it.first to it.second }
        .sortedBy { it.first }
    return sorted.mapIndexed { idx, (startMs, text) ->
        val nextStartMs = sorted.getOrNull(idx + 1)?.first
        val endMs = if (nextStartMs != null && nextStartMs > startMs) {
            nextStartMs
        } else {
            maxOf(startMs + 4_000L, fallbackDurationMs.coerceAtLeast(startMs + 4_000L))
        }
        TimedLyricLine(startMs = startMs, endMs = endMs, text = text)
    }
}

private fun distributePlainLyrics(
    plainRaw: String,
    totalDurationMs: Long
): List<TimedLyricLine> {
    val lines = plainRaw.lineSequence().map { it.trim() }.filter { it.isNotBlank() }.toList()
    if (lines.isEmpty()) return emptyList()
    val safeSpan = totalDurationMs.coerceIn(30_000L, MAX_DYNAMIC_LYRICS_DURATION_MS)
    val stepMs = (safeSpan / lines.size.toLong()).coerceIn(2_500L, 6_000L)
    return lines.mapIndexed { idx, text ->
        val startMs = idx * stepMs
        TimedLyricLine(startMs = startMs, endMs = startMs + stepMs, text = text)
    }
}

private fun httpGetLrcLib(urlStr: String): String? {
    var conn: HttpURLConnection? = null
    return try {
        conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5_000
            readTimeout = 6_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "MeraSukoon/1.0 (https://merasukoon.app)")
        }
        if (conn.responseCode in 200..299) {
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } else {
            null
        }
    } catch (_: Exception) {
        null
    } finally {
        conn?.disconnect()
    }
}

/**
 * Fetches real time-synced LRC lyrics from the free no-key LRCLIB API.
 * Uses /api/get first, then falls back to /api/search, returning null if unavailable.
 */
suspend fun fetchSyncedLyricsFromLrcLib(
    title: String,
    artist: String,
    totalDurationMs: Long = MAX_DYNAMIC_LYRICS_DURATION_MS
): List<TimedLyricLine>? = withContext(Dispatchers.IO) {
    val cleanTitle = cleanTrackQueryText(title)
    val cleanArtist = cleanTrackQueryText(artist).substringBefore(",").substringBefore("&").trim()
    if (cleanTitle.isBlank()) return@withContext null

    val cacheKey = "${cleanTitle.lowercase()}|${cleanArtist.lowercase()}"
    syncedLyricsCache[cacheKey]?.let { if (it.isNotEmpty()) return@withContext it }

    val encTrack = URLEncoder.encode(cleanTitle, "UTF-8")
    val encArtist = URLEncoder.encode(cleanArtist, "UTF-8")

    // 1. Direct exact lookup via LRCLIB /api/get
    if (cleanArtist.isNotBlank()) {
        val getUrl = "https://lrclib.net/api/get?track_name=$encTrack&artist_name=$encArtist"
        val body = httpGetLrcLib(getUrl)
        if (!body.isNullOrBlank()) {
            val parsed = runCatching {
                val obj = JSONObject(body)
                val synced = obj.optString("syncedLyrics", "").trim()
                if (synced.isNotBlank()) {
                    parseLrcSyncedLyrics(synced, totalDurationMs)
                } else {
                    emptyList()
                }
            }.getOrDefault(emptyList())
            if (parsed.isNotEmpty()) {
                syncedLyricsCache[cacheKey] = parsed
                return@withContext parsed
            }
        }
    }

    // 2. Fallback fuzzy search via LRCLIB /api/search
    val queryRaw = listOf(cleanTitle, cleanArtist).filter { it.isNotBlank() }.joinToString(" ")
    val encQuery = URLEncoder.encode(queryRaw, "UTF-8")
    val searchUrl = "https://lrclib.net/api/search?q=$encQuery"
    val searchBody = httpGetLrcLib(searchUrl)
    if (!searchBody.isNullOrBlank()) {
        val results = runCatching {
            val arr = JSONArray(searchBody)
            var bestSynced: List<TimedLyricLine> = emptyList()
            var bestPlain: List<TimedLyricLine> = emptyList()
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val synced = item.optString("syncedLyrics", "").trim()
                if (synced.isNotBlank()) {
                    val candidate = parseLrcSyncedLyrics(synced, totalDurationMs)
                    if (candidate.isNotEmpty()) {
                        bestSynced = candidate
                        break
                    }
                }
                if (bestPlain.isEmpty()) {
                    val plain = item.optString("plainLyrics", "").trim()
                    if (plain.isNotBlank()) {
                        bestPlain = distributePlainLyrics(plain, totalDurationMs)
                    }
                }
            }
            if (bestSynced.isNotEmpty()) bestSynced else bestPlain
        }.getOrDefault(emptyList())
        if (results.isNotEmpty()) {
            syncedLyricsCache[cacheKey] = results
            return@withContext results
        }
    }

    null
}

private enum class SongLyricMood {
    ROMANTIC,
    SAD_HEALING,
    SUFI_DEVOTIONAL,
    ENERGETIC_FUN,
    SUKOON_DEFAULT
}

private fun inferSongLyricMood(title: String, artist: String): SongLyricMood {
    val haystack = "$title $artist".lowercase()
    return when {
        listOf("maula", "khuda", "rab", "dua", "sajda", "sufi", "allah", "krishna", "radha", "ram", "shiv", "bhajan", "aarti", "qawwali", "ibadat", "noor", "fakeer", "kun").any { it in haystack } ->
            SongLyricMood.SUFI_DEVOTIONAL
        listOf("dard", "judai", "yaad", "aansu", "tanha", "khamosh", "alvida", "bhool", "toot", "zakhm", "akela", "bekhudi", "gila", "sad", "bewafa", "rooh", "intezaar", "khona", "adhoore").any { it in haystack } ->
            SongLyricMood.SAD_HEALING
        listOf("party", "dance", "nach", "dhoom", "beat", "masti", "jashn", "rock", "disco", "dj", "bum", "swag", "groove", "bhangra", "pataka", "chamak", "josh", "celebrat").any { it in haystack } ->
            SongLyricMood.ENERGETIC_FUN
        listOf("pyar", "pyaar", "ishq", "dil", "mohabbat", "tum", "jaan", "tere", "mere", "saath", "chahat", "naina", "aashiqui", "sanam", "chaand", "chand", "love", "romantic", "mil", "humsafar", "mehboob", "sajni", "kesariya", "raanjhan").any { it in haystack } ->
            SongLyricMood.ROMANTIC
        else -> SongLyricMood.SUKOON_DEFAULT
    }
}

private fun moodLyricPool(mood: SongLyricMood, cleanTitle: String, cleanArtist: String): List<String> = when (mood) {
    SongLyricMood.ROMANTIC -> listOf(
        "Hawaon mein ghul rahi hai ek meethi si dhun...",
        "“$cleanTitle” — $cleanArtist",
        "Jab se tu mila, har subah roshan hui hai",
        "Teri muskaan pe dil yeh haara hai baar baar",
        "Aankhon ke darpe tera hi aks utar aaya",
        "Saanson mein khushboo ki tarah bas gaya hai tu",
        "Duniya ki bheed mein bas tera hi haath thaama",
        "Chaandni si bikhri hai yeh pyaari si raat",
        "Tere bina har khushi adhoori si lagti hai",
        "Dil ki dhadkan mein sirf tera hi naam goonje",
        "Baarish ki boondon jaisi hai teri hansi",
        "Lamhe tham jaayein jab tu paas baithe",
        "Khwabon ke shehar mein apna ek aashiyana ho",
        "Chupke se kaanon mein kuch pyaara keh do na",
        "Har mod pe tere saath chalne ka vaada hai",
        "Tu hi meri manzil, tu hi mera sukoon hai",
        "Dil ke kone mein teri chahat mehfooz hai",
        "Waqt ki raftaar bhi tere aage ruk si gayi",
        "Sitaron ne bhi aaj hamari kahani sun li",
        "Shaam ki laali mein tera chehra dikhta hai",
        "Na koi shart, na koi doori ab darmiyaan",
        "Ishq ki iss dastaan ka har panna khaas hai",
        "Tere sang guzre har pal ko sambhaal rakha hai",
        "Halki si hawa mein tera ehsaas aata hai",
        "Meri har dua mein sabse pehle tera zikr hai",
        "Door hoke bhi dil ke bilkul kareeb ho tum",
        "Jheel si gehri aankhon mein kho jaane do mujhe",
        "Pyaar ke sur mein saara jahaan gaane laga",
        "Ek halki si muskaan sab kuch keh jaati hai",
        "Tujhse milna jaise kismat ka sabse bada tohfa",
        "Raaton ke sannate mein teri awaaz sunai de",
        "Har dard bhula de bas ek tera aagosh",
        "Mohabbat ke rang mein range hain yeh din",
        "Phoolon ki mehfil mein sabse pyaara tera saath",
        "Kal ki fikar chhodo, aaj ko jee lein saath",
        "Dhadkanein tez hain jab naam tera liya jaaye",
        "Bas yahi tamanna hai, tu sadaa khush rahe",
        "Zindagi ke safar mein tu mera humsafar hai",
        "Aasmaan ke neeche tere sang chalna hai",
        "Suna hai sacha pyaar waqt se pare hota hai",
        "Tere bina adhoora sa lagta hai yeh geet",
        "Chalo dono milkar naye khwaab bun lein",
        "Yeh raat aur teri baatein kabhi khatam na hon",
        "Har sardi ki dhoop jaisi narm hai teri baatein",
        "Dil ne chuna hai tujhko bina kuch soche",
        "Khamoshi bhi tere saath bolti si lagti hai",
        "Tere pyaar ne mujhe jeene ka hunar diya",
        "Jahaan bhi dekhoon, sirf tera chehra muskuraye"
    )
    SongLyricMood.SAD_HEALING -> listOf(
        "Khamoshiyon mein bhi ek kahaani chhupi hai...",
        "“$cleanTitle” — $cleanArtist",
        "Yaadon ka saavan phir se barasne laga hai",
        "Toote hue lamhon ko bhi sukoon mil jaayega",
        "Aaj dil thoda bhaari hai, par kal halka hoga",
        "Purani tasveerein dekh kar palkein bheeg gayin",
        "Kuch baatein ankahi hi khoobsurat reh jaati hain",
        "Tanhai mein chaand bhi humse baat karta hai",
        "Waqt ka marham har zakhm ko bhar dega",
        "Chalte chalte raaste kabhi judaa ho jaate hain",
        "Phir bhi dil mein teri achhi yaadein zinda hain",
        "Raat kitni bhi gehri ho, savera zaroor aayega",
        "Aansuon ne aaj dil ka bojh halka kar diya",
        "Khud ko sambhaalna bhi ek gehri mohabbat hai",
        "Jo chala gaya, usse duaon mein vida kiya",
        "Hawaon ne kaha — ab aage badhne ka waqt hai",
        "Har dard ne mujhe thoda aur mazboot banaya",
        "Dil ke shor mein apni hi dhadkan sun raha hoon",
        "Kabhi kabhi door rehna bhi zaroori hota hai",
        "Bheegi hui shaam mein purana gana baj raha hai",
        "Khaali kamre mein teri mehek ab bhi baki hai",
        "Maine shikwe chhod kar sukoon chun liya hai",
        "Har girne ke baad nayi udaan milti hai",
        "Aaj ki khamoshi kal ka naya geet banegi",
        "Apne hi saaye se milkar baat kar li maine",
        "Palkon ke kinaare ek halki si aas abhi hai",
        "Beete hue dinon ko shukriya keh kar aage badhein",
        "Toot kar bhi chaand aasmaan mein chamakta hai",
        "Muskurane ki wajah phir se dhoondh lenge hum",
        "Thoda thehar jaao, apni saanson ko mehsoos karo",
        "Har dastak pe darwaza kholna zaroori nahi",
        "Kuch khwaab sirf samajh aane ke liye aate hain",
        "Chalte raho, naye savere tumhara intezaar karte hain",
        "Dil ki gehraiyon mein shanti ki ek kiran hai",
        "Jo apna hoga, woh bina bulaaye laut aayega",
        "Halki si baarish dho degi saari thakaan",
        "Aaj khud se pyaar karne ka pehla din hai",
        "Khoya hua chain ab dheere dheere laut raha hai",
        "Har patjhad ke baad naya bahaar aata hai",
        "Teri yaad ek halki dhun ki tarah reh jaayegi",
        "Dard ko likh kar hawaon mein uda diya hai",
        "Apne aap pe bharosa rakh, yeh daur guzar jaayega",
        "Khule aasmaan ne kaha — tu akela nahi hai",
        "Har tooti hui dor se nayi kahaani judti hai",
        "Aaj bas sukoon ki ek lambi saans le lein",
        "Andhere ke us paar roshni khadi hai",
        "Dil halka hua jab sach ko apna liya",
        "Phir milenge kisi naye mod pe muskurate hue"
    )
    SongLyricMood.SUFI_DEVOTIONAL -> listOf(
        "Rooh ke aangan mein noor ki baarish hai...",
        "“$cleanTitle” — $cleanArtist",
        "Har zarre mein bas usi ki mehar dikhti hai",
        "Sajde mein jhuka sar toh dil ko sukoon mila",
        "Duaon ke pankh laga kar khwaab udne lage",
        "Jo maanga tha, usse kahin behtar mila hai",
        "Shukr ke sur mein aaj saari kaaynaat gaaye",
        "Man ke andhere mein bhakti ka deep jala",
        "Sabr ka meetha phal hamesha samay pe aata hai",
        "Hawaon mein ik ilaahi si khushboo beh rahi hai",
        "Dil saaf ho toh raaste khud bante chale jaate hain",
        "Har mushkil ke saath aasani bhi judi hai",
        "Na koi gham, na koi dar jab bharosa pakka ho",
        "Chupke se nikli hui dua aasmaan tak jaati hai",
        "Uski rehmat ke saaye mein hum sab mehfooz hain",
        "Khud ko bhool kar jab usko yaad kiya",
        "Har saans mein shukriya ka geet gunj raha hai",
        "Duniya ki daud se door ek shaant sa kinaara",
        "Noorani si subah ne rooh ko jagaya hai",
        "Sabke bhale ki dua se man halka hota hai",
        "Prem aur daya hi sabse badi ibaadat hai",
        "Jo toot jaata hai, wahi sabse gehra judta hai",
        "Bharose ki lau kabhi tez hawa se nahi bujhti",
        "Sufi suron mein dil behak kar shaant ho jaaye",
        "Har kankar mein uski kala ka rang bhara hai",
        "Aaj ka din bhi uski khoobsurat naimat hai",
        "Maaf kar do sabko, dil mein jagah banaao",
        "Roohani si shanti chaaro taraf fail gayi hai",
        "Jab raasta na dikhe, bas vishwas thaam lo",
        "Aakash aur dharti dono usi ki dhun mein hain",
        "Har aarti, har azaan mein ek hi pyaar hai",
        "Chaand sitare sab uske ishaare pe chalte hain",
        "Dil ki mehfil mein roshni hi roshni hai",
        "Chhoti si khushi mein bhi bada shukr chhupa hai",
        "Bina kahe jo samajh le, wahi saccha saathi hai",
        "Har pal uske naam ka ujala phail raha hai",
        "Apne kirdaar mein sadgi aur sachchai rakho",
        "Mohabbat hi duniya ka sabse ooncha dharam hai",
        "Mann ko sukoon mila jab ahankaar chhod diya",
        "Sangeet ke har sur mein bhakti ghuli hui hai",
        "Subah ki pehli kiran ek nayi umeed laayi",
        "Sab theek ho jaayega, bas dil shaant rakho",
        "Rehmat ki chhaon mein har thakaan mit gayi",
        "Har dil mein sukoon ka samandar behta rahe",
        "Sacche man se ki gayi pukaar zaroor suni jaati hai",
        "Zindagi ek khubsurat amanat hai — muskurate raho",
        "Har mod pe uska haath hamare kandhe pe hai",
        "Alvida chintaon ko, swagat hai shanti ka"
    )
    SongLyricMood.ENERGETIC_FUN -> listOf(
        "Beat drops! Chalo sab milke jhoom uthein!",
        "“$cleanTitle” — $cleanArtist",
        "Aaj ki raat bas masti aur muskaan ke naam!",
        "Doston ki mehfil aur full volume pe yeh gaana",
        "Tension ko maaro goli, chalo dance floor pe aao",
        "Har dhadkan mein rhythm hai, har kadam mein Josh!",
        "Shehar ki lights aur apni yaari ka jashn",
        "Haath uthao hawa mein, gungunaao yeh dhun!",
        "Zindagi chhoti hai yaaron, khul ke jee lo aaj",
        "Road trip ki vibe aur hawaon mein shor",
        "Rukna mana hai jab tak bass baj raha hai!",
        "Har muskaan double ho jaaye jab saath ho team",
        "Naya din, nayi energy, naye goals ready!",
        "Thodi si shararat aur dher saari hansi",
        "Camera ready rakho — yeh moment epic hai!",
        "Sapne bade hain aur iraade rocket jaise tez",
        "Khul ke naacho jaise koi dekh nahi raha",
        "Chai ke cup se lekar party ke top tak!",
        "Beat pe thumka aur dil mein poori azaadi",
        "Chamak rahi hai shaam, abhi toh party shuru hui hai",
        "Good vibes only — no stress allowed tonight!",
        "Yaaron ke saath har boring din festival ban jaaye",
        "Aasmaan chhoone ka josh har rag mein daud raha hai",
        "Taaliyon ki goonj aur hansi ka fawara",
        "Ek aur baar rewind karo yeh zabardast hook!",
        "High energy, bright smiles, full confidence!",
        "Galiyon mein swag, chehre pe unstoppable glow",
        "Khushiyan baantne se aur badh jaati hain yaara",
        "Sur aur taal ka yeh dhamaka sabko pasand aayega",
        "Apni kahaani ke hero hum khud hi hain!",
        "Aaj ka din history mein likha jaayega",
        "Dil khol ke gao, aawaaz door tak jaaye",
        "Speed badhao sapnon ki, manzil ab paas hai",
        "Har pal ko festival bana do apni muskaan se",
        "Chalte raho, duniya tumhari beat pe nachegi",
        "Full power vibe, zero tension zone!",
        "Yaariyan zindabad — har safar lajawab!",
        "Lights, music, laughter — perfect combo!",
        "Aaj har sapna sach hone ko tayar hai",
        "Ek shot khushi ka, do shot positivity ka!",
        "Rangon se bhari hai apni duniya aaj",
        "Bajaao dhol, nacho dil khol!",
        "Udaan bharo bina kisi darr ke dost!",
        "Shining bright like city lights tonight!",
        "Every beat feels like pure freedom!",
        "Smile wide, sing loud, live free!",
        "Kamaal ki shaam aur bemisaal log!",
        "Encore! Yeh vibe kabhi rukni nahi chahiye!"
    )
    SongLyricMood.SUKOON_DEFAULT -> listOf(
        "Hawaon mein ghul rahi hai ek sukoon bhari dhun...",
        "“$cleanTitle” — $cleanArtist",
        "Dil ke sabse kareeb yeh khubsurat lamha hai",
        "Khamoshiyan bhi aaj gungunane lagi hain",
        "Har saans mein bas halka sa sukoon hai",
        "Chaandni si bikhri hai yeh shaant si raat",
        "Yaadon ke darmiyaan ek halki si muskaan",
        "Bas yahi pal tham jaaye yahin thodi der",
        "Khidki ke bahar hawa ne paigham diya",
        "Dhoop aur chhaon ka yeh pyaara sa sangam",
        "Chhoti chhoti khushiyon mein poori duniya basti hai",
        "Safar kitna hi lamba ho, dhun saath chalti hai",
        "Shaam ki chai aur mann ko chhoone wala sangeet",
        "Aaj ke din ko bina jaldi ke mehsoos karo",
        "Neela aasmaan aur befikr udte hue baadal",
        "Dil ki baatein kabhi kabhi suron mein milti hain",
        "Thodi si shaanti, thoda sa pyaar — kaafi hai",
        "Har naye mod pe ek pyaari umeed khadi hai",
        "Raat ki hawa mein purane kisse yaad aaye",
        "Man ko halka kar de bas ek achha sa gaana",
        "Khud ke saath waqt bitana bhi zaroori hai",
        "Bahaaron ki tarah mehke har subah tumhari",
        "Sitare jaag rahe hain, duniya so rahi hai",
        "Ek halki si roshni poore dil ko bhar deti hai",
        "Na koi shor, na koi bhaag-daud — sirf aaram",
        "Lamhon ki kitab mein yeh pal sunehra hoga",
        "Nadi ki lehron sa beh raha hai yeh waqt",
        "Hothon pe halki si hansi aur aankhon mein chamak",
        "Sapnon ko khule aasmaan mein saans lene do",
        "Geet ki har line dil ke taar chhoo rahi hai",
        "Aaj sab kuch bilkul sahi lag raha hai",
        "Apnon ki yaad aur ek sukoon bhara ehsaas",
        "Jheel ke paani sa theher gaya hai mann",
        "Chalte raho dheere dheere apni hi raftaar se",
        "Har sur mein apnapan aur meethas ghuli hai",
        "Waqt ka yeh tohfa khul kar swikar karo",
        "Subah ki taazgi aur raat ka gehra sukoon",
        "Gungunate raho, zindagi aur khoobsurat lagti hai",
        "Har kahani ka ek haseen hissa zaroor aata hai",
        "Dil ne kaha — bas yahin kho jaaun is dhun mein",
        "Meethi hawa, halki baarish aur pyari si yaad",
        "Duniya ko thoda mute karke apna dil suno",
        "Sukoon milta hai jab sab kuch dil se hota hai",
        "Kisi ke saath hansi baantna sabse bada sukoon hai",
        "Aasmaan ke neeche ek pyaara sa ehsaas",
        "Har mod pe roshni, har pal mein geet",
        "Chhota sa break, lamba sa smile!",
        "Bas yahi pal yaadgar ban jaane do..."
    )
}

fun buildTimedLyricLines(
    title: String,
    artist: String,
    totalDurationMs: Long = MAX_DYNAMIC_LYRICS_DURATION_MS
): List<TimedLyricLine> {
    val cleanTitle = title.trim().ifBlank { "Sukoon Melody" }
    val cleanArtist = artist.trim().ifBlank { "Artist" }
    val mood = inferSongLyricMood(cleanTitle, cleanArtist)
    val pool = moodLyricPool(mood, cleanTitle, cleanArtist)
    val seed = (cleanTitle.lowercase() + "|" + cleanArtist.lowercase()).hashCode().and(0x7fffffff)
    val rotationOffset = if (pool.size > 4) (seed % (pool.size - 2)) else 0

    // Always generate at least full 7 minutes (420s) so scrubbing anywhere 0:00..7:00 has live lines
    val targetSpanMs = maxOf(totalDurationMs.coerceAtLeast(MAX_DYNAMIC_LYRICS_DURATION_MS), MAX_DYNAMIC_LYRICS_DURATION_MS)
        .coerceAtMost(600_000L) // cap safely at 10 min

    val chorusHooks = listOf(
        "♪ “$cleanTitle” — $cleanArtist ♪",
        "Har sur mein “$cleanTitle” ka jaadu ghula hai",
        "Goonj raha hai dil mein bas “$cleanTitle”...",
        "Yeh lamha, yeh dhun, aur $cleanArtist ki aawaaz"
    )
    val sectionBridges = listOf(
        "~ Instrumental Interlude • Mehsoos karo ~",
        "~ Halka sa sangeet aur gehra sukoon ~",
        "~ Aankhein band karke dhun mein kho jaao ~",
        "~ Beat ke saath dhadkan mil rahi hai ~"
    )

    val lineCount = ((targetSpanMs + DYNAMIC_LYRICS_LINE_STEP_MS - 1L) / DYNAMIC_LYRICS_LINE_STEP_MS).toInt()
        .coerceAtLeast(105)

    val result = ArrayList<TimedLyricLine>(lineCount)
    var poolCursor = rotationOffset
    for (i in 0 until lineCount) {
        val startMs = i * DYNAMIC_LYRICS_LINE_STEP_MS
        val endMs = startMs + DYNAMIC_LYRICS_LINE_STEP_MS
        val lineText = when {
            i == 0 -> pool[0]
            i == 1 -> "“$cleanTitle” — $cleanArtist"
            i == lineCount - 1 -> "♪ “$cleanTitle” — sukoon sadaa rahe... ♪"
            i % 16 == 8 -> chorusHooks[(i / 16) % chorusHooks.size]
            i % 24 == 15 -> sectionBridges[(i / 24) % sectionBridges.size]
            else -> {
                val idx = 2 + (poolCursor % (pool.size - 2).coerceAtLeast(1))
                poolCursor++
                pool[idx]
            }
        }
        result.add(TimedLyricLine(startMs = startMs, endMs = endMs, text = lineText))
    }
    return result
}

fun findTimedLyricIndex(lines: List<TimedLyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return 0
    val safePos = positionMs.coerceAtLeast(0L)
    val idx = lines.indexOfLast { safePos >= it.startMs }
    return idx.coerceIn(0, lines.lastIndex)
}

fun getReelsLyricLines(
    title: String,
    artist: String,
    @Suppress("UNUSED_PARAMETER") startMs: Long,
    totalDurationMs: Long
): List<String> = buildTimedLyricLines(title, artist, totalDurationMs).map { it.text }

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
    val audioController = remember { StoryAudioPlayerController(context) }

    var resolvedTotalDurationMs by remember(target.id) {
        mutableLongStateOf(target.totalDurationMs.coerceAtLeast(15_000L))
    }
    var trimStartMs by remember(target.id) { mutableLongStateOf(initialStartMs.coerceAtLeast(0L)) }
    var currentPlaybackMs by remember(target.id) { mutableLongStateOf(initialStartMs.coerceAtLeast(0L)) }
    val maxClipSec = ((maxOf(resolvedTotalDurationMs, MAX_FULL_SONG_DURATION_MS)) / 1000L).toInt()
    var trimClipSec by remember(target.id) { mutableIntStateOf(initialClipSec.coerceIn(15, (MAX_FULL_SONG_DURATION_MS / 1000L).toInt())) }
    var showLyrics by remember(target.id) { mutableStateOf(initialShowLyrics) }
    var selectedStyle by remember(target.id) {
        mutableStateOf(
            if (initialShowLyrics) ReelsLyricStyle.fromId(initialFontStyle) else ReelsLyricStyle.NONE
        )
    }
    var isPlaying by remember(target.id) { mutableStateOf(true) }
    var isConfirming by remember(target.id) { mutableStateOf(false) }
    val waveformListState = rememberLazyListState()
    val lyricListState = rememberLazyListState()
    val isAudioReady by audioController.isSongReady.collectAsState()

    val selectedClipMs = (trimClipSec * 1000L).coerceIn(15_000L, MAX_FULL_SONG_DURATION_MS)
    val effectivePlaybackClipMs = selectedClipMs.coerceAtMost(resolvedTotalDurationMs.coerceAtLeast(5_000L))
    val maxStartMs = (resolvedTotalDurationMs - effectivePlaybackClipMs).coerceAtLeast(0L)
    val safeStartMs = trimStartMs.coerceIn(0L, maxStartMs)
    val endMs = (safeStartMs + effectivePlaybackClipMs).coerceAtMost(resolvedTotalDurationMs)

    val displayPlaybackMs = if (waveformListState.isScrollInProgress) {
        safeStartMs
    } else {
        currentPlaybackMs.coerceIn(safeStartMs, endMs.coerceAtLeast(safeStartMs))
    }

    var realSyncedLyrics by remember(target.id, target.title, target.artist) {
        mutableStateOf<List<TimedLyricLine>?>(null)
    }
    var isLoadingRealLyrics by remember(target.id, target.title, target.artist) {
        mutableStateOf(false)
    }
    var waveformSeekRequestMs by remember(target.id) {
        mutableStateOf<Long?>(null)
    }

    LaunchedEffect(target.id, target.title, target.artist) {
        isLoadingRealLyrics = true
        val fetched = fetchSyncedLyricsFromLrcLib(
            title = target.title,
            artist = target.artist,
            totalDurationMs = resolvedTotalDurationMs
        )
        if (!fetched.isNullOrEmpty()) {
            realSyncedLyrics = fetched
        }
        isLoadingRealLyrics = false
    }

    val timedLyrics = remember(realSyncedLyrics, target.title, target.artist, resolvedTotalDurationMs) {
        realSyncedLyrics ?: buildTimedLyricLines(
            title = target.title,
            artist = target.artist,
            totalDurationMs = maxOf(resolvedTotalDurationMs, MAX_DYNAMIC_LYRICS_DURATION_MS)
        )
    }
    val isUsingRealLrc = !realSyncedLyrics.isNullOrEmpty()
    val lyricLines = remember(timedLyrics) { timedLyrics.map { it.text } }

    var lastUserLyricScrollMs by remember(target.id) { mutableLongStateOf(0L) }
    var synthClockMs by remember(target.id) { mutableLongStateOf(0L) }
    var lastTapLockedLineIdx by remember(target.id) { mutableStateOf<Int?>(null) }

    val activeClipSpanMs = (endMs - safeStartMs).coerceAtLeast(5_000L)
    val effectivePlayheadInClip = (displayPlaybackMs - safeStartMs).coerceIn(0L, activeClipSpanMs)
    val absoluteLyricPositionMs = when {
        waveformListState.isScrollInProgress -> safeStartMs
        isPlaying && isAudioReady -> displayPlaybackMs
        isPlaying && effectivePlayheadInClip > 0L -> displayPlaybackMs
        isPlaying -> safeStartMs + (synthClockMs % activeClipSpanMs)
        else -> displayPlaybackMs
    }.coerceIn(0L, maxOf(resolvedTotalDurationMs, MAX_DYNAMIC_LYRICS_DURATION_MS))

    // Strict two-way sync: always highlight the exact lyric whose timeMs <= currentPositionMs
    val karaokeLyricIdx = findTimedLyricIndex(timedLyrics, absoluteLyricPositionMs)
    val activeLyricIdx = if (lastTapLockedLineIdx != null && waveformListState.isScrollInProgress.not() &&
        (System.currentTimeMillis() - lastUserLyricScrollMs) < 900L
    ) {
        lastTapLockedLineIdx!!.coerceIn(0, (lyricLines.lastIndex).coerceAtLeast(0))
    } else {
        karaokeLyricIdx
    }

    // Track manual finger scrolling on the lyrics card so user can browse freely to tap a line
    LaunchedEffect(lyricListState.isScrollInProgress) {
        if (lyricListState.isScrollInProgress) {
            lastUserLyricScrollMs = System.currentTimeMillis()
            lastTapLockedLineIdx = null
        }
    }

    // Resume live lyric lock immediately when user scrubs the waveform
    LaunchedEffect(waveformListState.isScrollInProgress) {
        if (waveformListState.isScrollInProgress) {
            lastUserLyricScrollMs = 0L
            lastTapLockedLineIdx = null
        }
    }

    // Auto-scroll lyrics smoothly in real time during playback or waveform scrubbing
    LaunchedEffect(karaokeLyricIdx, showLyrics, selectedStyle, waveformListState.isScrollInProgress) {
        if (!showLyrics || selectedStyle == ReelsLyricStyle.NONE) return@LaunchedEffect
        if (lyricListState.isScrollInProgress) return@LaunchedEffect
        val userRecentlyBrowsed = lastUserLyricScrollMs > 0L &&
            (System.currentTimeMillis() - lastUserLyricScrollMs) < 2_500L &&
            !waveformListState.isScrollInProgress &&
            lastTapLockedLineIdx == null
        if (!userRecentlyBrowsed) {
            runCatching { lyricListState.animateScrollToItem(karaokeLyricIdx) }
        }
    }

    LaunchedEffect(target.id, isPlaying, waveformListState.isScrollInProgress, safeStartMs, endMs, isAudioReady) {
        if (waveformListState.isScrollInProgress) {
            currentPlaybackMs = safeStartMs
            synthClockMs = 0L
        } else if (isPlaying) {
            val startedAtMs = System.currentTimeMillis()
            val baseSynthMs = synthClockMs
            val maxTrackBound = maxOf(MAX_FULL_SONG_DURATION_MS, resolvedTotalDurationMs)
            while (isActive) {
                val pos = audioController.getCurrentPositionMs()
                currentPlaybackMs = if (pos in 0L..maxTrackBound && pos >= safeStartMs) {
                    pos.coerceAtMost(endMs.coerceAtLeast(safeStartMs))
                } else {
                    safeStartMs
                }
                if (!isAudioReady) {
                    synthClockMs = baseSynthMs + (System.currentTimeMillis() - startedAtMs)
                }
                delay(150L)
            }
        }
    }

    val trimmerLifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(trimmerLifecycleOwner, audioController) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                isPlaying = false
                audioController.stop()
            }
        }
        trimmerLifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            trimmerLifecycleOwner.lifecycle.removeObserver(observer)
        }
    }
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0A0E12))
            .statusBarsPadding()
            .testTag("instagram_full_trimmer_overlay")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. Top Bar: Cancel on left, 💬 (Show/Hide Lyrics) + Color Wheel in center, Done on right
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
                        Text(com.example.data.LocalAppStrings.current.cancelLabel, color = Color.White.copy(alpha = 0.85f), fontWeight = FontWeight.SemiBold)
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 💬 Show/Hide Lyrics Toggle
                        IconButton(
                            onClick = {
                                showLyrics = !showLyrics
                                if (!showLyrics) selectedStyle = ReelsLyricStyle.NONE
                                else if (selectedStyle == ReelsLyricStyle.NONE) selectedStyle = ReelsLyricStyle.BOLD_STACK
                            },
                            modifier = Modifier.testTag("reels_lyrics_toggle_btn")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (showLyrics) Color(0xFF008069) else Color.White.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("💬", fontSize = 16.sp)
                            }
                        }
                        // Color Wheel / Style cycle button
                        IconButton(
                            onClick = {
                                selectedStyle = when (selectedStyle) {
                                    ReelsLyricStyle.NONE -> ReelsLyricStyle.BOLD_STACK
                                    ReelsLyricStyle.BOLD_STACK -> ReelsLyricStyle.POETIC_SERIF
                                    ReelsLyricStyle.POETIC_SERIF -> ReelsLyricStyle.TYPEWRITER
                                    ReelsLyricStyle.TYPEWRITER -> ReelsLyricStyle.HIGHLIGHT_BOX
                                    ReelsLyricStyle.HIGHLIGHT_BOX -> ReelsLyricStyle.BOLD_STACK
                                }
                                showLyrics = true
                            },
                            modifier = Modifier.testTag("reels_color_wheel_btn")
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text("🎨", fontSize = 16.sp)
                            }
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
                                val isOptedLyrics = showLyrics && selectedStyle != ReelsLyricStyle.NONE
                                onDone(
                                    safeStartMs,
                                    selectedClipMs,
                                    audioB64,
                                    isOptedLyrics,
                                    lyricLines.getOrNull(activeLyricIdx) ?: target.title,
                                    selectedStyle.id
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

            // 2. Center Preview: Synced Vertical Scrolling Lyrics or Album Art
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color(0xFF131A1E),
                    border = BorderStroke(
                        1.5.dp,
                        Brush.linearGradient(listOf(Color(0xFFFFD54F), Color(0xFFFF2D7A), Color(0xFF9C27B0)))
                    ),
                    tonalElevation = 8.dp,
                    modifier = Modifier.size(300.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    if (showLyrics && selectedStyle != ReelsLyricStyle.NONE)
                                        listOf(Color(0xFF28114D), Color(0xFF880E4F))
                                    else
                                        listOf(Color(0xFF131A1E), Color(0xFF1B2A32))
                                )
                            )
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!showLyrics || selectedStyle == ReelsLyricStyle.NONE) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                AlbumCoverArt(coverUrl = target.coverUrl, size = 104.dp)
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
                                    text = target.artist.ifBlank { "Artist" },
                                    color = Color(0xFF80CBC4),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.08f)
                                ) {
                                    Text(
                                        text = "Clean Music (${trimClipSec}s) • ${formatMusicTime(safeStartMs)} / ${formatMusicTime(resolvedTotalDurationMs)}",
                                        color = Color.White.copy(alpha = 0.85f),
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                LazyColumn(
                                    state = lyricListState,
                                    userScrollEnabled = true,
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                    contentPadding = PaddingValues(vertical = 72.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .testTag("reels_karaoke_lyrics_list")
                                ) {
                                    items(count = timedLyrics.size) { idx ->
                                        val line = timedLyrics[idx]
                                        val isCurrentLine = idx == activeLyricIdx
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (isCurrentLine && selectedStyle == ReelsLyricStyle.HIGHLIGHT_BOX) {
                                                Color.White.copy(alpha = 0.22f)
                                            } else {
                                                Color.Transparent
                                            },
                                            modifier = Modifier
                                                .padding(horizontal = 6.dp)
                                                .clip(RoundedCornerShape(14.dp))
                                                .clickable {
                                                    val targetSeekMs = line.startMs.coerceIn(0L, maxStartMs)
                                                    lastTapLockedLineIdx = idx
                                                    lastUserLyricScrollMs = System.currentTimeMillis()
                                                    trimStartMs = targetSeekMs
                                                    currentPlaybackMs = targetSeekMs
                                                    synthClockMs = 0L
                                                    isPlaying = true
                                                    audioController.updateTrimWindow(targetSeekMs, effectivePlaybackClipMs)
                                                    waveformSeekRequestMs = targetSeekMs
                                                    scope.launch {
                                                        runCatching { lyricListState.animateScrollToItem(idx) }
                                                    }
                                                }
                                                .testTag("reels_lyric_line_$idx")
                                        ) {
                                            Text(
                                                text = line.text,
                                                style = if (isCurrentLine) {
                                                    when (selectedStyle) {
                                                        ReelsLyricStyle.POETIC_SERIF -> TextStyle(
                                                            fontFamily = FontFamily.Serif,
                                                            fontStyle = FontStyle.Italic,
                                                            fontSize = 19.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        ReelsLyricStyle.TYPEWRITER -> TextStyle(
                                                            fontFamily = FontFamily.Monospace,
                                                            fontSize = 17.sp,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                        else -> TextStyle(
                                                            fontFamily = FontFamily.SansSerif,
                                                            fontSize = 19.sp,
                                                            fontWeight = FontWeight.ExtraBold
                                                        )
                                                    }
                                                } else {
                                                    TextStyle(
                                                        fontFamily = FontFamily.SansSerif,
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Normal
                                                    )
                                                },
                                                color = if (isCurrentLine) Color.White else Color.White.copy(alpha = 0.45f),
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }

                                val syncBadge = when {
                                    isLoadingRealLyrics -> " • Syncing..."
                                    isUsingRealLrc -> " • ✓ LRC"
                                    else -> ""
                                }
                                val footerTotalMs = if (isUsingRealLrc) {
                                    maxOf(resolvedTotalDurationMs, timedLyrics.lastOrNull()?.endMs ?: resolvedTotalDurationMs)
                                } else {
                                    maxOf(resolvedTotalDurationMs, MAX_DYNAMIC_LYRICS_DURATION_MS)
                                }
                                Text(
                                    text = "♪ ${target.title} • ${formatMusicTime(absoluteLyricPositionMs)} / ${formatMusicTime(footerTotalMs)}$syncBadge",
                                    color = Color(0xFFFFD54F),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 3. Bottom Controls & Scrolling Waveform Bar under Fixed Centered White Frame
            Surface(
                color = Color(0xFF0F151A),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 36.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Instagram-Style Font Style Pills Row (Off, Classic, Bold, Typewriter, Neon)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        ReelsLyricStyle.entries.forEach { styleOpt ->
                            val isSelected = selectedStyle == styleOpt
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) Color(0xFF008069) else Color.White.copy(alpha = 0.12f),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.2f)
                                ),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        selectedStyle = styleOpt
                                        showLyrics = styleOpt != ReelsLyricStyle.NONE
                                    }
                                    .testTag("reels_font_pill_${styleOpt.id}")
                            ) {
                                Text(
                                    text = styleOpt.label,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }

                    // Bottom Row right above waveform: Duration Pill on left, Live Timestamp Pill in center, Play/Pause on right
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val totalSongSec = (resolvedTotalDurationMs / 1000L).toInt().coerceAtLeast(15)
                        val maxSelectableSec = maxOf(totalSongSec, 15).coerceAtMost(maxClipSec)
                        val durationOptions = remember(maxSelectableSec) {
                            buildList {
                                add(15)
                                if (maxSelectableSec >= 30) add(30)
                                if (maxSelectableSec >= 60) add(60)
                                if (maxSelectableSec >= 120) add(120)
                                if (maxSelectableSec > 30 && !contains(maxSelectableSec)) add(maxSelectableSec)
                            }.distinct().sorted()
                        }
                        val isFullSelected = maxSelectableSec > 30 && trimClipSec >= maxSelectableSec
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF008069),
                            modifier = Modifier
                                .clickable {
                                    val curIdx = durationOptions.indexOfFirst { it >= trimClipSec }
                                    trimClipSec = if (curIdx >= 0 && curIdx < durationOptions.lastIndex) {
                                        durationOptions[curIdx + 1]
                                    } else {
                                        durationOptions.first()
                                    }
                                    val nextClipMs = (trimClipSec * 1000L).coerceAtMost(resolvedTotalDurationMs)
                                    val nextMaxStart = (resolvedTotalDurationMs - nextClipMs).coerceAtLeast(0L)
                                    val clampedStart = trimStartMs.coerceIn(0L, nextMaxStart)
                                    trimStartMs = clampedStart
                                    currentPlaybackMs = clampedStart
                                    isPlaying = true
                                    audioController.updateTrimWindow(clampedStart, nextClipMs)
                                }
                                .testTag("reels_duration_pill")
                        ) {
                            Text(
                                text = if (isFullSelected) "Full (${formatMusicTime(resolvedTotalDurationMs)})" else "${trimClipSec}s",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        // Floating White Timestamp Pill right above the centered white box
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White,
                            modifier = Modifier.testTag("trimmer_floating_timestamp")
                        ) {
                            Text(
                                text = formatMusicTime(safeStartMs),
                                color = Color.Black,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }

                        IconButton(
                            onClick = {
                                val nextPlaying = !isPlaying
                                isPlaying = nextPlaying
                                audioController.setPaused(!nextPlaying)
                            }
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF008069)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }

                    // Scrollable Waveform LazyRow Underneath Fixed Centered White Frame
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(58.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color(0xFF1A242B))
                    ) {
                        val density = LocalDensity.current
                        val windowWidthDp = 110.dp
                        val windowHeightDp = 54.dp
                        val halfSidePaddingDp = ((maxWidth - windowWidthDp) / 2f).coerceAtLeast(0.dp)

                        val slotWidthPx = with(density) { 8.dp.roundToPx() }.coerceAtLeast(6)
                        val slotWidthDp = with(density) { slotWidthPx.toDp() }
                        val windowWidthPx = with(density) { windowWidthDp.toPx() }.coerceAtLeast(1f)

                        // Dynamically generate proportional waveform bars across the ENTIRE song duration (1 bar per ~1.5 seconds)
                        val barCount = ((resolvedTotalDurationMs / 1500L).toInt()).coerceAtLeast(20)
                        val totalWaveformWidthPx = (barCount * slotWidthPx).toFloat()
                        val maxScrollPx = (totalWaveformWidthPx - windowWidthPx).coerceAtLeast(0f)

                        val latestMaxStartMs by rememberUpdatedState(maxStartMs)
                        val latestMaxScrollPx by rememberUpdatedState(maxScrollPx)
                        val latestClipMs by rememberUpdatedState(effectivePlaybackClipMs)

                        // Sync scroll position on initial load or when clip duration / total duration changes
                        LaunchedEffect(target.id, barCount, maxStartMs) {
                            if (!waveformListState.isScrollInProgress) {
                                val targetFraction = if (maxStartMs > 0L) {
                                    (trimStartMs.coerceIn(0L, maxStartMs).toFloat() / maxStartMs.toFloat()).coerceIn(0f, 1f)
                                } else 0f
                                val targetScrollPx = (targetFraction * maxScrollPx).toInt().coerceIn(0, maxScrollPx.toInt())
                                val targetIndex = (targetScrollPx / slotWidthPx).coerceIn(0, (barCount - 1).coerceAtLeast(0))
                                val targetOffset = targetScrollPx % slotWidthPx
                                waveformListState.scrollToItem(targetIndex, targetOffset)
                            }
                        }

                        // Move the waveform scrubber to the exact tapped lyric line timestamp
                        LaunchedEffect(waveformSeekRequestMs, barCount, maxStartMs, maxScrollPx, slotWidthPx) {
                            val reqMs = waveformSeekRequestMs ?: return@LaunchedEffect
                            val targetFraction = if (maxStartMs > 0L) {
                                (reqMs.coerceIn(0L, maxStartMs).toFloat() / maxStartMs.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            val targetScrollPx = (targetFraction * maxScrollPx).toInt().coerceIn(0, maxScrollPx.toInt())
                            val targetIndex = (targetScrollPx / slotWidthPx).coerceIn(0, (barCount - 1).coerceAtLeast(0))
                            val targetOffset = targetScrollPx % slotWidthPx
                            runCatching { waveformListState.animateScrollToItem(targetIndex, targetOffset) }
                            waveformSeekRequestMs = null
                        }

                        // Continuously calculate startMs while the user drags the waveform horizontally
                        LaunchedEffect(waveformListState, barCount, maxStartMs, maxScrollPx, slotWidthPx) {
                            snapshotFlow {
                                val firstVisible = waveformListState.layoutInfo.visibleItemsInfo.firstOrNull()
                                val scrollPx = if (firstVisible != null) {
                                    (firstVisible.index * slotWidthPx - firstVisible.offset).toFloat().coerceIn(0f, maxScrollPx)
                                } else 0f
                                val fraction = if (maxScrollPx > 0f) (scrollPx / maxScrollPx).coerceIn(0f, 1f) else 0f
                                val computedStartMs = (fraction * maxStartMs).toLong().coerceIn(0L, maxStartMs)
                                computedStartMs to waveformListState.isScrollInProgress
                            }.collect { (computedStartMs, isScrolling) ->
                                if (isScrolling) {
                                    trimStartMs = computedStartMs
                                    currentPlaybackMs = computedStartMs
                                }
                            }
                        }

                        // Seek and play from the chosen second immediately when scrolling settles
                        var wasScrolling by remember(target.id) { mutableStateOf(false) }
                        LaunchedEffect(waveformListState.isScrollInProgress) {
                            if (waveformListState.isScrollInProgress) {
                                wasScrolling = true
                            } else if (wasScrolling) {
                                wasScrolling = false
                                val curMaxScroll = latestMaxScrollPx
                                val curMaxStart = latestMaxStartMs
                                val firstVisible = waveformListState.layoutInfo.visibleItemsInfo.firstOrNull()
                                val scrollPx = if (firstVisible != null) {
                                    (firstVisible.index * slotWidthPx - firstVisible.offset).toFloat().coerceIn(0f, curMaxScroll)
                                } else 0f
                                val fraction = if (curMaxScroll > 0f) (scrollPx / curMaxScroll).coerceIn(0f, 1f) else 0f
                                val finalStartMs = (fraction * curMaxStart).toLong().coerceIn(0L, curMaxStart)
                                trimStartMs = finalStartMs
                                currentPlaybackMs = finalStartMs
                                isPlaying = true
                                audioController.updateTrimWindow(finalStartMs, latestClipMs)
                            }
                        }

                        LazyRow(
                            state = waveformListState,
                            contentPadding = PaddingValues(horizontal = halfSidePaddingDp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("instagram_sliding_waveform")
                        ) {
                            items(count = barCount) { idx ->
                                val ratio = WAVEFORM_HEIGHTS[idx % WAVEFORM_HEIGHTS.size]
                                val hasDot = idx % 6 == 0
                                val barTimeMs = if (barCount > 1) {
                                    ((idx.toFloat() / (barCount - 1).toFloat()) * resolvedTotalDurationMs).toLong()
                                } else 0L
                                val isInWindow = barTimeMs in safeStartMs..endMs
                                val isPlayed = isInWindow && barTimeMs <= displayPlaybackMs
                                Column(
                                    modifier = Modifier
                                        .width(slotWidthDp)
                                        .fillMaxHeight()
                                        .padding(vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    if (hasDot) {
                                        Box(
                                            modifier = Modifier
                                                .size(4.dp)
                                                .clip(CircleShape)
                                                .background(if (idx % 12 == 0) Color(0xFFFF5252) else Color(0xFFFFD54F))
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.size(4.dp))
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .weight(1f),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .width(3.dp)
                                                .fillMaxHeight(ratio)
                                                .clip(RoundedCornerShape(2.dp))
                                                .background(
                                                    when {
                                                        isPlayed -> Color(0xFF80CBC4)
                                                        isInWindow -> Color.White
                                                        else -> Color.White.copy(alpha = 0.35f)
                                                    }
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        // Fixed Centered White Selection Frame (stays fixed in center while waveform scrolls underneath)
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .width(windowWidthDp)
                                .height(windowHeightDp)
                                .border(2.dp, Color.White, RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                .testTag("fixed_waveform_selection_box")
                        )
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
