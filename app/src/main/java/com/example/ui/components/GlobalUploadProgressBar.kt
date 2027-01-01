package com.example.ui.components

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.UploadProgressState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Compact Instagram-style top upload bar shown while a Post, Reel, or Video is uploading.
 * Clears automatically once UploadProgressManager.completeAndClear() is called.
 */
@Composable
fun GlobalUploadProgressBar(
    state: UploadProgressState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    AnimatedVisibility(
        visible = state.isUploading,
        enter = fadeIn() + slideInVertically { -it },
        exit = fadeOut() + slideOutVertically { -it },
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        val percentText = String.format(Locale.US, "%.1f", state.progressPercent.coerceIn(0f, 100f))
        val displayFraction = (state.progressPercent / 100f).coerceIn(0f, 1f)

        val thumbModel by produceState<Any?>(initialValue = null, key1 = state.thumbnailUri) {
            val uri: Uri = state.thumbnailUri ?: run {
                value = null
                return@produceState
            }
            val isVideoUri = withContext(Dispatchers.IO) {
                val mime = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
                if (mime.startsWith("video/", ignoreCase = true)) {
                    true
                } else {
                    val lower = uri.toString().substringBefore('?').lowercase(Locale.US)
                    lower.endsWith(".mp4") || lower.endsWith(".mov") ||
                        lower.endsWith(".webm") || lower.endsWith(".mkv")
                }
            }
            value = if (isVideoUri) {
                withContext(Dispatchers.IO) {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        val frame = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                            ?: retriever.frameAtTime
                        if (frame != null && (frame.width > 160 || frame.height > 160)) {
                            val scale = 160f / maxOf(frame.width, frame.height).toFloat()
                            val targetW = (frame.width * scale).toInt().coerceAtLeast(1)
                            val targetH = (frame.height * scale).toInt().coerceAtLeast(1)
                            val scaled = Bitmap.createScaledBitmap(frame, targetW, targetH, true)
                            if (scaled !== frame) runCatching { frame.recycle() }
                            scaled
                        } else {
                            frame
                        }
                    } catch (_: Exception) {
                        null
                    } finally {
                        runCatching { retriever.release() }
                    }
                }
            } else {
                uri
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
            tonalElevation = 4.dp,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("global_upload_progress_bar")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        if (thumbModel != null) {
                            AsyncImage(
                                model = thumbModel,
                                contentDescription = state.statusLabel,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${state.statusLabel} $percentText%",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("global_upload_progress_label")
                        )
                        LinearProgressIndicator(
                            progress = { displayFraction },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .testTag("global_upload_progress_indicator"),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }
    }
}
