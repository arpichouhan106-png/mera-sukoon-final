package com.example.ui.chat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.media.PlaybackParams
import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import com.example.data.VOICE_MAX_BASE64_LEN
import com.example.data.VOICE_MAX_SECONDS
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.formatAudioDuration
import kotlinx.coroutines.delay
import java.io.File

private const val VOICE_TAG = "VoiceMessageUI"
private const val MAX_RECORD_SECONDS = VOICE_MAX_SECONDS
private const val MAX_AUDIO_BASE64_LEN = VOICE_MAX_BASE64_LEN
private const val PREVIEW_PLAYBACK_ID = "__voice_preview__"

sealed interface VoiceComposerState {
    data object Idle : VoiceComposerState
    data class Recording(val elapsedSec: Int) : VoiceComposerState
    data class Preview(
        val audioBase64: String,
        val durationSec: Int,
        val filePath: String
    ) : VoiceComposerState
}

@Stable
class VoicePlaybackController(
    private val context: Context,
    private val onError: (String) -> Unit
) {
    var activeItemId by mutableStateOf<String?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var currentPosSec by mutableLongStateOf(0L)
        private set
    var totalDurationSec by mutableLongStateOf(0L)
        private set

    private var mediaPlayer: MediaPlayer? = null
    private var activePitch: Float = 1.0f
    private var activeSpeed: Float = 1.0f
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pendingDecodeToken: Long = 0L

    fun togglePlayBase64(
        itemId: String,
        audioBase64: String,
        fallbackDurationSec: Long,
        pitch: Float = 1.0f,
        speed: Float = 1.0f
    ) {
        if (activeItemId == itemId && mediaPlayer != null && activePitch == pitch && activeSpeed == speed) {
            toggleCurrentPlayer()
            return
        }
        val token = ++pendingDecodeToken
        ioScope.launch {
            val cacheFile = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(context.cacheDir, "voice_cache").apply { mkdirs() }
                    val file = File(dir, "voice_${itemId.hashCode()}_${audioBase64.length}.m4a")
                    if (!file.exists() || file.length() == 0L) {
                        val decoded = Base64.decode(audioBase64, Base64.DEFAULT)
                        file.writeBytes(decoded)
                    }
                    file
                }.getOrNull()
            }
            if (token != pendingDecodeToken) return@launch
            if (cacheFile == null) {
                Log.e(VOICE_TAG, "Failed to decode voice note")
                onError("Voice message load nahi ho paaya.")
                return@launch
            }
            startFilePlayback(itemId, cacheFile.absolutePath, fallbackDurationSec, pitch, speed)
        }
    }

    fun togglePlayFile(
        itemId: String,
        filePath: String,
        fallbackDurationSec: Long,
        pitch: Float = 1.0f,
        speed: Float = 1.0f
    ) {
        if (activeItemId == itemId && mediaPlayer != null && activePitch == pitch && activeSpeed == speed) {
            toggleCurrentPlayer()
            return
        }
        startFilePlayback(itemId, filePath, fallbackDurationSec, pitch, speed)
    }

    private fun toggleCurrentPlayer() {
        val mp = mediaPlayer ?: return
        try {
            if (mp.isPlaying) {
                mp.pause()
                isPlaying = false
            } else {
                mp.start()
                isPlaying = true
            }
        } catch (e: Exception) {
            Log.e(VOICE_TAG, "Error toggling playback", e)
            stopAndReset()
            onError("Audio play karne mein samasya aayi.")
        }
    }

    private fun startFilePlayback(
        itemId: String,
        filePath: String,
        fallbackDurationSec: Long,
        pitch: Float = 1.0f,
        speed: Float = 1.0f
    ) {
        stopAndReset()
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) {
            onError("Voice recording file uplabdh nahi hai.")
            return
        }
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setDataSource(filePath)
                setOnCompletionListener {
                    stopAndReset()
                }
                setOnErrorListener { _, _, _ ->
                    stopAndReset()
                    onError("Voice message play nahi ho paaya.")
                    true
                }
                prepare()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && (pitch != 1.0f || speed != 1.0f)) {
                    runCatching {
                        playbackParams = PlaybackParams()
                            .setPitch(pitch.coerceIn(0.5f, 2.0f))
                            .setSpeed(speed.coerceIn(0.5f, 2.0f))
                    }.onFailure { err ->
                        Log.w(VOICE_TAG, "PlaybackParams unsupported on device: ${err.message}")
                    }
                }
                start()
            }
            mediaPlayer = mp
            activeItemId = itemId
            activePitch = pitch
            activeSpeed = speed
            isPlaying = true
            val durationMs = mp.duration.takeIf { it > 0 } ?: (fallbackDurationSec * 1000L).toInt()
            totalDurationSec = ((durationMs + 499L) / 1000L).coerceAtLeast(1L)
            currentPosSec = 0L
            progress = 0f
        } catch (e: Exception) {
            Log.e(VOICE_TAG, "MediaPlayer start failed", e)
            stopAndReset()
            onError("Audio play nahi ho paaya.")
        }
    }

    fun updatePlaybackProgress() {
        val mp = mediaPlayer ?: return
        if (!isPlaying) return
        try {
            val dur = mp.duration.coerceAtLeast(1)
            val pos = mp.currentPosition.coerceIn(0, dur)
            progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            currentPosSec = (pos / 1000L).toLong()
            totalDurationSec = ((dur + 499) / 1000).toLong().coerceAtLeast(1L)
        } catch (_: Exception) {
            // Ignore transient state errors while stopping
        }
    }

    fun stopIfItem(itemId: String) {
        if (activeItemId == itemId) {
            stopAndReset()
        }
    }

    fun stopAndReset() {
        try {
            mediaPlayer?.let { mp ->
                if (mp.isPlaying) {
                    mp.stop()
                }
                mp.release()
            }
        } catch (_: Exception) {
        }
        mediaPlayer = null
        activeItemId = null
        activePitch = 1.0f
        activeSpeed = 1.0f
        isPlaying = false
        progress = 0f
        currentPosSec = 0L
        totalDurationSec = 0L
    }

    fun release() {
        pendingDecodeToken++
        ioScope.cancel()
        stopAndReset()
    }
}

@Composable
fun rememberVoicePlaybackController(
    onError: (String) -> Unit
): VoicePlaybackController {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val controller = remember(context) {
        VoicePlaybackController(context.applicationContext, onError)
    }
    LaunchedEffect(controller.activeItemId, controller.isPlaying) {
        while (controller.activeItemId != null && controller.isPlaying) {
            controller.updatePlaybackProgress()
            delay(100L)
        }
    }
    DisposableEffect(lifecycleOwner, controller) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                controller.stopAndReset()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            controller.release()
        }
    }
    return controller
}

@Stable
class VoiceRecorderController(
    private val context: Context,
    private val onShowMessage: (String) -> Unit
) {
    var state by mutableStateOf<VoiceComposerState>(VoiceComposerState.Idle)
        private set

    var startedAtMs by mutableLongStateOf(0L)
        private set

    private var mediaRecorder: MediaRecorder? = null
    private var audioRecord: AudioRecord? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var autoGainControl: AutomaticGainControl? = null
    private var pcmRecordingThread: Thread? = null
    private val isPcmRecording = AtomicBoolean(false)
    private var currentOutputFile: File? = null
    private var isStopping = false

    fun startRecording() {
        if (state is VoiceComposerState.Recording) return
        cleanupTempFile()
        val file = File(context.cacheDir, "voice_rec_${System.currentTimeMillis()}.m4a")
        currentOutputFile = file
        isStopping = false

        if (tryStartNoiseSuppressedRecording(file)) {
            startedAtMs = SystemClock.elapsedRealtime()
            state = VoiceComposerState.Recording(elapsedSec = 0)
            return
        }

        // Fallback to MediaRecorder with VOICE_COMMUNICATION & 32kbps 16kHz AAC
        val recorder = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
        } catch (e: Exception) {
            Log.e(VOICE_TAG, "Failed to create MediaRecorder", e)
            cleanupRecorderAndFile()
            onShowMessage("Mic start nahi ho paaya.")
            return
        }

        try {
            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.VOICE_COMMUNICATION)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(32000)
                setMaxDuration(MAX_RECORD_SECONDS * 1000)
                setOutputFile(file.absolutePath)
                setOnInfoListener { _, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                        stopRecordingToPreview()
                    }
                }
                prepare()
                start()
            }
            mediaRecorder = recorder
            startedAtMs = SystemClock.elapsedRealtime()
            state = VoiceComposerState.Recording(elapsedSec = 0)
        } catch (e: Exception) {
            Log.e(VOICE_TAG, "MediaRecorder start failed", e)
            try {
                recorder.release()
            } catch (_: Exception) {
            }
            mediaRecorder = null
            cleanupTempFile()
            state = VoiceComposerState.Idle
            onShowMessage("Voice recording shuru nahi ho saki. Mic check karein.")
        }
    }

    private fun tryStartNoiseSuppressedRecording(outputFile: File): Boolean {
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return false
        val bufferSize = (minBuf * 2).coerceAtLeast(4096)
        var rec: AudioRecord? = null
        var codec: MediaCodec? = null
        var muxer: MediaMuxer? = null
        return try {
            rec = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
            if (rec.state != AudioRecord.STATE_INITIALIZED) {
                rec.release()
                return false
            }
            val sessionId = rec.audioSessionId
            if (NoiseSuppressor.isAvailable()) {
                noiseSuppressor = runCatching {
                    NoiseSuppressor.create(sessionId)?.apply { enabled = true }
                }.getOrNull()
            }
            if (AutomaticGainControl.isAvailable()) {
                autoGainControl = runCatching {
                    AutomaticGainControl.create(sessionId)?.apply { enabled = true }
                }.getOrNull()
            }

            val format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 32000)
                setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
            }
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            muxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            audioRecord = rec
            isPcmRecording.set(true)
            rec.startRecording()

            val activeRec = rec
            val activeCodec = codec
            val activeMuxer = muxer
            pcmRecordingThread = Thread {
                val pcmBuf = ByteArray(2048)
                val bufferInfo = MediaCodec.BufferInfo()
                var trackIndex = -1
                var muxerStarted = false
                var presentationTimeUs = 0L
                var eosSent = false
                try {
                    while (!eosSent) {
                        val recording = isPcmRecording.get()
                        val inputIndex = activeCodec.dequeueInputBuffer(10_000L)
                        if (inputIndex >= 0) {
                            val inputBuffer: ByteBuffer? = activeCodec.getInputBuffer(inputIndex)
                            inputBuffer?.clear()
                            if (recording) {
                                val readBytes = activeRec.read(pcmBuf, 0, pcmBuf.size)
                                if (readBytes > 0) {
                                    inputBuffer?.put(pcmBuf, 0, readBytes)
                                    activeCodec.queueInputBuffer(inputIndex, 0, readBytes, presentationTimeUs, 0)
                                    val samples = readBytes / 2
                                    presentationTimeUs += (samples * 1_000_000L) / sampleRate
                                } else {
                                    activeCodec.queueInputBuffer(inputIndex, 0, 0, presentationTimeUs, 0)
                                }
                            } else {
                                activeCodec.queueInputBuffer(
                                    inputIndex,
                                    0,
                                    0,
                                    presentationTimeUs,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                eosSent = true
                            }
                        }

                        while (true) {
                            val outIndex = activeCodec.dequeueOutputBuffer(bufferInfo, 5_000L)
                            when {
                                outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                                    if (!muxerStarted) {
                                        trackIndex = activeMuxer.addTrack(activeCodec.outputFormat)
                                        activeMuxer.start()
                                        muxerStarted = true
                                    }
                                }
                                outIndex >= 0 -> {
                                    val outBuf = activeCodec.getOutputBuffer(outIndex)
                                    if (outBuf != null && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && bufferInfo.size > 0 && muxerStarted) {
                                        outBuf.position(bufferInfo.offset)
                                        outBuf.limit(bufferInfo.offset + bufferInfo.size)
                                        activeMuxer.writeSampleData(trackIndex, outBuf, bufferInfo)
                                    }
                                    activeCodec.releaseOutputBuffer(outIndex, false)
                                    if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                        eosSent = true
                                        break
                                    }
                                }
                                else -> break
                            }
                        }
                    }
                } catch (e: Exception) {
                    Log.w(VOICE_TAG, "PCM/AAC encode loop ended: ${e.message}")
                } finally {
                    runCatching { if (activeRec.recordingState == AudioRecord.RECORDSTATE_RECORDING) activeRec.stop() }
                    runCatching { activeRec.release() }
                    runCatching { activeCodec.stop() }
                    runCatching { activeCodec.release() }
                    runCatching { if (muxerStarted) activeMuxer.stop() }
                    runCatching { activeMuxer.release() }
                    releaseAudioEffects()
                    audioRecord = null
                }
            }.apply {
                name = "SukoonNoiseFreeVoiceThread"
                start()
            }
            true
        } catch (t: Throwable) {
            Log.w(VOICE_TAG, "AudioRecord+NoiseSuppressor unavailable, falling back to MediaRecorder: ${t.message}")
            isPcmRecording.set(false)
            runCatching { rec?.release() }
            runCatching { codec?.release() }
            runCatching { muxer?.release() }
            releaseAudioEffects()
            audioRecord = null
            false
        }
    }

    private fun releaseAudioEffects() {
        runCatching { noiseSuppressor?.release() }
        runCatching { autoGainControl?.release() }
        noiseSuppressor = null
        autoGainControl = null
    }

    fun updateElapsedTick() {
        if (state !is VoiceComposerState.Recording) return
        val elapsedMs = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)
        val elapsedSec = (elapsedMs / 1000L).toInt().coerceAtMost(MAX_RECORD_SECONDS)
        state = VoiceComposerState.Recording(elapsedSec = elapsedSec)
        if (elapsedMs >= MAX_RECORD_SECONDS * 1000L) {
            stopRecordingToPreview()
        }
    }

    fun stopRecordingToPreview() {
        if (state !is VoiceComposerState.Recording || isStopping) return
        isStopping = true
        val elapsedMs = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)
        val recorder = mediaRecorder
        mediaRecorder = null

        var stopSucceeded = true
        if (pcmRecordingThread != null) {
            isPcmRecording.set(false)
            runCatching { pcmRecordingThread?.join(1500L) }
            pcmRecordingThread = null
        } else {
            try {
                recorder?.stop()
            } catch (e: RuntimeException) {
                Log.w(VOICE_TAG, "MediaRecorder stop runtime warning: ${e.message}")
                stopSucceeded = false
            } finally {
                try {
                    recorder?.release()
                } catch (_: Exception) {
                }
            }
        }

        val file = currentOutputFile
        if (!stopSucceeded || file == null || !file.exists() || file.length() <= 128L || elapsedMs < 600L) {
            cleanupTempFile()
            state = VoiceComposerState.Idle
            isStopping = false
            onShowMessage("Kam se kam 1 second record karein.")
            return
        }

        val encodeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        encodeScope.launch {
            val encoded = withContext(Dispatchers.IO) {
                runCatching {
                    val bytes = file.readBytes()
                    Base64.encodeToString(bytes, Base64.NO_WRAP)
                }.onFailure { e ->
                    Log.e(VOICE_TAG, "Audio encoding failed", e)
                }.getOrNull()
            }
            if (encoded == null) {
                cleanupTempFile()
                state = VoiceComposerState.Idle
                isStopping = false
                onShowMessage("Voice recording process nahi ho saki.")
                encodeScope.cancel()
                return@launch
            }
            if (encoded.isBlank() || encoded.length > MAX_AUDIO_BASE64_LEN) {
                cleanupTempFile()
                state = VoiceComposerState.Idle
                isStopping = false
                onShowMessage("Voice note $MAX_RECORD_SECONDS seconds / size limit se zyada hai.")
                encodeScope.cancel()
                return@launch
            }

            val durationSec = ((elapsedMs + 499L) / 1000L).toInt().coerceIn(1, MAX_RECORD_SECONDS)
            state = VoiceComposerState.Preview(
                audioBase64 = encoded,
                durationSec = durationSec,
                filePath = file.absolutePath
            )
            isStopping = false
            encodeScope.cancel()
        }
    }

    fun cancel(playbackController: VoicePlaybackController) {
        playbackController.stopIfItem(PREVIEW_PLAYBACK_ID)
        cleanupRecorderAndFile()
        state = VoiceComposerState.Idle
    }

    fun consumePreviewAndReset(playbackController: VoicePlaybackController): Pair<String, Long>? {
        val current = state as? VoiceComposerState.Preview ?: return null
        playbackController.stopIfItem(PREVIEW_PLAYBACK_ID)
        val result = current.audioBase64 to current.durationSec.toLong()
        cleanupTempFile()
        state = VoiceComposerState.Idle
        return result
    }

    fun release() {
        cleanupRecorderAndFile()
        state = VoiceComposerState.Idle
    }

    private fun cleanupRecorderAndFile() {
        isPcmRecording.set(false)
        runCatching { pcmRecordingThread?.join(500L) }
        pcmRecordingThread = null
        runCatching { audioRecord?.stop() }
        runCatching { audioRecord?.release() }
        audioRecord = null
        releaseAudioEffects()
        try {
            mediaRecorder?.let { mr ->
                try {
                    mr.stop()
                } catch (_: Exception) {
                }
                mr.release()
            }
        } catch (_: Exception) {
        }
        mediaRecorder = null
        cleanupTempFile()
    }

    private fun cleanupTempFile() {
        try {
            currentOutputFile?.let { file ->
                if (file.exists()) {
                    file.delete()
                }
            }
        } catch (_: Exception) {
        }
        currentOutputFile = null
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun VoiceChatInputBar(
    inputText: String,
    onInputTextChange: (String) -> Unit,
    placeholder: String,
    inputTestTag: String,
    sendButtonTestTag: String,
    micButtonTestTag: String,
    playbackController: VoicePlaybackController,
    onSendText: (String) -> Unit,
    onSendVoice: (audioBase64: String, durationSec: Long) -> Unit,
    onShowMessage: (String) -> Unit,
    enabled: Boolean = true,
    showHeartbeatButton: Boolean = false,
    onSendHeartbeat: () -> Unit = {},
    isTouchTrayOpen: Boolean = false,
    onOpenTouchTray: (() -> Unit)? = null,
    previewPitch: Float = 1.0f,
    previewSpeed: Float = 1.0f,
    voiceEffectLabel: String? = null,
    magicVoiceAccessory: (@Composable () -> Unit)? = null,
    onOpenCamera: (() -> Unit)? = null,
    onSendMedia: ((String, Boolean) -> Unit)? = null,
    onSendMediaUri: ((android.net.Uri, Boolean) -> Unit)? = null
) {
    val context = LocalContext.current
    val recorder = remember(context) {
        VoiceRecorderController(context.applicationContext, onShowMessage)
    }

    LaunchedEffect(recorder.state) {
        while (recorder.state is VoiceComposerState.Recording) {
            recorder.updateElapsedTick()
            delay(200L)
        }
    }

    DisposableEffect(recorder) {
        onDispose {
            recorder.release()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            recorder.startRecording()
        } else {
            onShowMessage("Voice message record karne ke liye Microphone permission zaroori hai.")
        }
    }

    when (val composerState = recorder.state) {
        is VoiceComposerState.Idle -> {
            var isInputFocused by remember { mutableStateOf(false) }
            var showCameraChooser by remember { mutableStateOf(false) }
            val inputBarScope = rememberCoroutineScope()
            val galleryLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.PickVisualMedia()
            ) { uri ->
                if (uri != null) {
                    val cr = context.contentResolver
                    val isVid = cr.getType(uri)?.startsWith("video") == true
                    if (onSendMediaUri != null) {
                        onSendMediaUri(uri, isVid)
                    } else {
                        inputBarScope.launch {
                            val b64 = withContext(Dispatchers.IO) {
                                runCatching {
                                    cr.openInputStream(uri)?.use { stream ->
                                        val bytes = stream.readBytes()
                                        android.util.Base64.encodeToString(bytes, android.util.Base64.DEFAULT)
                                    }
                                }.getOrNull()
                            }
                            if (b64 != null) {
                                onSendMedia?.invoke(b64, isVid)
                            } else {
                                onShowMessage("Media load error")
                            }
                        }
                    }
                }
            }

            if (showCameraChooser) {
                AlertDialog(
                    onDismissRequest = { showCameraChooser = false },
                    title = { Text("Camera Capture") },
                    text = { Text("Take a photo or record a video for this private chat:") },
                    confirmButton = {
                        Button(onClick = {
                            showCameraChooser = false
                            onOpenCamera?.invoke()
                        }) {
                            Text("Take Photo / Record Video")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showCameraChooser = false }) {
                            Text(com.example.data.LocalAppStrings.current.cancelLabel)
                        }
                    }
                )
            }

            Surface(
                shape = RoundedCornerShape(26.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = if (isInputFocused) 1.5.dp else 1.dp,
                    color = if (isInputFocused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 48.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    BasicTextField(
                        value = inputText,
                        onValueChange = onInputTextChange,
                        singleLine = false,
                        minLines = 1,
                        maxLines = 4,
                        enabled = enabled,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (enabled && inputText.isNotBlank()) {
                                    onSendText(inputText)
                                }
                            }
                        ),
                        decorationBox = { innerTextField ->
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            ) {
                                if (inputText.isEmpty()) {
                                    Text(
                                        text = placeholder,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                innerTextField()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .onFocusChanged { isInputFocused = it.isFocused }
                            .testTag(inputTestTag)
                    )

                    if (onOpenCamera != null && enabled && com.example.data.AppFeatureFlags.ENABLE_CHAT_CAMERA_AND_GALLERY) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clickable { showCameraChooser = true }
                                .testTag("chat_camera_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = "Camera",
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (enabled) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clickable {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        recorder.startRecording()
                                    } else {
                                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                    }
                                }
                                .testTag(micButtonTestTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Record Voice",
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (enabled && com.example.data.AppFeatureFlags.ENABLE_CHAT_CAMERA_AND_GALLERY) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clickable {
                                    galleryLauncher.launch(
                                        androidx.activity.result.PickVisualMediaRequest(
                                            ActivityResultContracts.PickVisualMedia.ImageAndVideo
                                        )
                                    )
                                }
                                .testTag("chat_gallery_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Gallery",
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (showHeartbeatButton && enabled) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .combinedClickable(
                                    role = Role.Button,
                                    onClick = onSendHeartbeat,
                                    onLongClick = { onOpenTouchTray?.invoke() ?: onSendHeartbeat() }
                                )
                                .testTag("private_heartbeat_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "💓", fontSize = 15.sp)
                        }
                    }

                    if (onOpenTouchTray != null && enabled) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clickable(
                                    role = Role.Button,
                                    onClick = onOpenTouchTray
                                )
                                .testTag("private_touch_tray_trigger"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = "✨", fontSize = 14.sp)
                        }
                    }

                    if (inputText.isNotBlank() && enabled) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clickable {
                                    onSendText(inputText)
                                }
                                .testTag(sendButtonTestTag),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Send",
                                modifier = Modifier.size(19.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }

        is VoiceComposerState.Recording -> {
            val pulseTransition = rememberInfiniteTransition(label = "micPulse")
            val dotAlpha by pulseTransition.animateFloat(
                initialValue = 1f,
                targetValue = 0.25f,
                animationSpec = infiniteRepeatable(
                    animation = tween(550),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dotAlpha"
            )
            Surface(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 48.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { recorder.cancel(playbackController) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Cancel Recording",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .alpha(dotAlpha)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Recording ${formatAudioDuration(composerState.elapsedSec.toLong())} / ${formatAudioDuration(MAX_RECORD_SECONDS.toLong())} • 🎙️ Noise-Free",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (composerState.elapsedSec.toFloat() / MAX_RECORD_SECONDS.toFloat()).coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = MaterialTheme.colorScheme.error,
                            trackColor = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.2f)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { recorder.stopRecordingToPreview() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.error)
                            .testTag("voice_stop_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop Recording",
                            tint = Color.White
                        )
                    }
                }
            }
        }

        is VoiceComposerState.Preview -> {
            val isPreviewActive = playbackController.activeItemId == PREVIEW_PLAYBACK_ID
            val isPreviewPlaying = isPreviewActive && playbackController.isPlaying
            val previewProgress = if (isPreviewActive) playbackController.progress else 0f
            val displaySec = if (isPreviewActive && isPreviewPlaying) {
                playbackController.currentPosSec
            } else {
                composerState.durationSec.toLong()
            }

            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(26.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { recorder.cancel(playbackController) },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("voice_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Discard Voice Note",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                    IconButton(
                        onClick = {
                            playbackController.togglePlayFile(
                                itemId = PREVIEW_PLAYBACK_ID,
                                filePath = composerState.filePath,
                                fallbackDurationSec = composerState.durationSec.toLong(),
                                pitch = previewPitch,
                                speed = previewSpeed
                            )
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondary)
                            .testTag("voice_preview_play_button")
                    ) {
                        Icon(
                            imageVector = if (isPreviewPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPreviewPlaying) "Pause Preview" else "Play Preview",
                            tint = Color.White
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        LinearProgressIndicator(
                            progress = { previewProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.2f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (!voiceEffectLabel.isNullOrBlank()) {
                                    "Preview • $voiceEffectLabel"
                                } else {
                                    "Preview suniye"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                            )
                            Text(
                                text = "${formatAudioDuration(displaySec)} / ${formatAudioDuration(composerState.durationSec.toLong())}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = {
                            recorder.consumePreviewAndReset(playbackController)?.let { (b64, dur) ->
                                onSendVoice(b64, dur)
                            }
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary)
                            .testTag("voice_preview_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send Voice Note",
                            tint = Color.White
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceMessageBubble(
    messageId: String,
    audioBase64: String,
    durationSec: Long,
    isMe: Boolean,
    playbackController: VoicePlaybackController,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    voicePitch: Float = 1.0f,
    voiceSpeed: Float = 1.0f,
    voiceEffectLabel: String? = null
) {
    val safeDuration = durationSec.coerceAtLeast(1L)
    val isActive = playbackController.activeItemId == messageId
    val isPlaying = isActive && playbackController.isPlaying
    val progress = if (isActive) playbackController.progress else 0f
    val buttonBg by animateColorAsState(
        targetValue = if (isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
        label = "voiceBtnColor"
    )
    val timeLabel = if (isActive) {
        "${formatAudioDuration(playbackController.currentPosSec)} / ${formatAudioDuration(safeDuration)}"
    } else {
        formatAudioDuration(safeDuration)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = {
                playbackController.togglePlayBase64(
                    itemId = messageId,
                    audioBase64 = audioBase64,
                    fallbackDurationSec = safeDuration,
                    pitch = voicePitch,
                    speed = voiceSpeed
                )
            },
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(buttonBg)
                .testTag("voice_play_button_$messageId")
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                contentDescription = if (isPlaying) "Pause voice message" else "Play voice message",
                tint = Color.White
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = if (isMe) Color.White else MaterialTheme.colorScheme.secondary,
                trackColor = contentColor.copy(alpha = 0.22f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        isPlaying && !voiceEffectLabel.isNullOrBlank() -> "Playing ($voiceEffectLabel)"
                        isPlaying -> "Playing..."
                        !voiceEffectLabel.isNullOrBlank() -> voiceEffectLabel
                        else -> "🎙️ Voice note"
                    },
                    fontSize = 11.sp,
                    color = contentColor.copy(alpha = 0.82f)
                )
                Text(
                    text = timeLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
            }
        }
    }
}
