package com.example.ui.chat

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.formatAudioDuration
import kotlinx.coroutines.delay
import java.io.File

private const val VOICE_TAG = "VoiceMessageUI"
private const val MAX_RECORD_SECONDS = 15
private const val MAX_AUDIO_BASE64_LEN = 120_000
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

    fun togglePlayBase64(itemId: String, audioBase64: String, fallbackDurationSec: Long) {
        if (activeItemId == itemId && mediaPlayer != null) {
            toggleCurrentPlayer()
            return
        }
        val cacheFile = try {
            val dir = File(context.cacheDir, "voice_cache").apply { mkdirs() }
            val file = File(dir, "voice_${itemId.hashCode()}_${audioBase64.length}.m4a")
            if (!file.exists() || file.length() == 0L) {
                val decoded = Base64.decode(audioBase64, Base64.DEFAULT)
                file.writeBytes(decoded)
            }
            file
        } catch (e: Exception) {
            Log.e(VOICE_TAG, "Failed to decode voice note", e)
            onError("Voice message load nahi ho paaya.")
            return
        }
        startFilePlayback(itemId, cacheFile.absolutePath, fallbackDurationSec)
    }

    fun togglePlayFile(itemId: String, filePath: String, fallbackDurationSec: Long) {
        if (activeItemId == itemId && mediaPlayer != null) {
            toggleCurrentPlayer()
            return
        }
        startFilePlayback(itemId, filePath, fallbackDurationSec)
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

    private fun startFilePlayback(itemId: String, filePath: String, fallbackDurationSec: Long) {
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
                start()
            }
            mediaPlayer = mp
            activeItemId = itemId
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
        isPlaying = false
        progress = 0f
        currentPosSec = 0L
        totalDurationSec = 0L
    }

    fun release() {
        stopAndReset()
    }
}

@Composable
fun rememberVoicePlaybackController(
    onError: (String) -> Unit
): VoicePlaybackController {
    val context = LocalContext.current
    val controller = remember(context) {
        VoicePlaybackController(context.applicationContext, onError)
    }
    LaunchedEffect(controller.activeItemId, controller.isPlaying) {
        while (controller.activeItemId != null && controller.isPlaying) {
            controller.updatePlaybackProgress()
            delay(100L)
        }
    }
    DisposableEffect(controller) {
        onDispose {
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
    private var currentOutputFile: File? = null
    private var isStopping = false

    fun startRecording() {
        if (state is VoiceComposerState.Recording) return
        cleanupTempFile()
        val file = File(context.cacheDir, "voice_rec_${System.currentTimeMillis()}.m4a")
        currentOutputFile = file
        isStopping = false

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
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(16000)
                setAudioEncodingBitRate(24000)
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

        val file = currentOutputFile
        if (!stopSucceeded || file == null || !file.exists() || file.length() <= 128L || elapsedMs < 600L) {
            cleanupTempFile()
            state = VoiceComposerState.Idle
            isStopping = false
            onShowMessage("Kam se kam 1 second record karein.")
            return
        }

        val encoded = try {
            val bytes = file.readBytes()
            Base64.encodeToString(bytes, Base64.NO_WRAP)
        } catch (e: Exception) {
            Log.e(VOICE_TAG, "Audio encoding failed", e)
            cleanupTempFile()
            state = VoiceComposerState.Idle
            isStopping = false
            onShowMessage("Voice recording process nahi ho saki.")
            return
        }

        if (encoded.isBlank() || encoded.length > MAX_AUDIO_BASE64_LEN) {
            cleanupTempFile()
            state = VoiceComposerState.Idle
            isStopping = false
            onShowMessage("Voice note 15 seconds / size limit se zyada hai.")
            return
        }

        val durationSec = ((elapsedMs + 499L) / 1000L).toInt().coerceIn(1, MAX_RECORD_SECONDS)
        state = VoiceComposerState.Preview(
            audioBase64 = encoded,
            durationSec = durationSec,
            filePath = file.absolutePath
        )
        isStopping = false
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
    enabled: Boolean = true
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
            Row(
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = onInputTextChange,
                    placeholder = { Text(placeholder) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag(inputTestTag),
                    shape = RoundedCornerShape(24.dp),
                    maxLines = 3,
                    enabled = enabled,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (enabled && inputText.isNotBlank()) {
                                onSendText(inputText)
                            }
                        }
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
                val hasText = inputText.isNotBlank()
                IconButton(
                    onClick = {
                        if (!enabled) return@IconButton
                        if (hasText) {
                            onSendText(inputText)
                        } else {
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
                    },
                    enabled = enabled,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .testTag(if (hasText) sendButtonTestTag else micButtonTestTag)
                ) {
                    Icon(
                        imageVector = if (hasText) Icons.AutoMirrored.Filled.Send else Icons.Default.Mic,
                        contentDescription = if (hasText) "Send" else "Record Voice Message",
                        tint = Color.White
                    )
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
                            text = "Recording ${formatAudioDuration(composerState.elapsedSec.toLong())} / 0:15",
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
                                fallbackDurationSec = composerState.durationSec.toLong()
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
                                text = "Preview suniye",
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
    modifier: Modifier = Modifier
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
                    fallbackDurationSec = safeDuration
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
                color = if (isMe) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isPlaying) "Playing..." else "🎙️ Voice note",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                )
                Text(
                    text = timeLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}
