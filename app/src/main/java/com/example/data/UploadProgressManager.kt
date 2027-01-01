package com.example.data

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class UploadProgressState(
    val isUploading: Boolean = false,
    val progressPercent: Float = 0f,
    val thumbnailUri: Uri? = null,
    val statusLabel: String = "Posting..."
)

/**
 * Global upload state updated from actual multipart/stream bytes written during
 * Cloudinary uploads for Posts, Reels, and Videos.
 */
object UploadProgressManager {
    private val _state = MutableStateFlow(UploadProgressState())
    val state: StateFlow<UploadProgressState> = _state.asStateFlow()

    @Volatile
    private var lastEmitTimeMs: Long = 0L

    @Volatile
    private var lastEmittedPercent: Float = -1f

    fun start(
        thumbnailUri: Uri?,
        statusLabel: String = "Posting..."
    ) {
        lastEmitTimeMs = 0L
        lastEmittedPercent = 0f
        _state.value = UploadProgressState(
            isUploading = true,
            progressPercent = 0f,
            thumbnailUri = thumbnailUri,
            statusLabel = statusLabel
        )
    }

    fun updateProgress(
        bytesWritten: Long,
        totalBytes: Long,
        statusLabel: String? = null
    ) {
        if (totalBytes <= 0L) return
        val rawPercent = ((bytesWritten.toDouble() / totalBytes.toDouble()) * 100.0)
            .toFloat()
            .coerceIn(0f, 99.9f)
        val now = System.currentTimeMillis()
        val isFinalChunk = bytesWritten >= totalBytes
        if (!isFinalChunk && now - lastEmitTimeMs < 50L && kotlin.math.abs(rawPercent - lastEmittedPercent) < 0.2f) {
            return
        }
        lastEmitTimeMs = now
        lastEmittedPercent = rawPercent
        val current = _state.value
        _state.value = current.copy(
            isUploading = true,
            progressPercent = rawPercent,
            statusLabel = statusLabel ?: current.statusLabel
        )
    }

    fun updateLabel(
        statusLabel: String,
        progressPercent: Float? = null
    ) {
        val current = _state.value
        if (!current.isUploading) return
        _state.value = current.copy(
            statusLabel = statusLabel,
            progressPercent = progressPercent?.coerceIn(0f, 100f) ?: current.progressPercent
        )
    }

    fun completeAndClear() {
        lastEmitTimeMs = 0L
        lastEmittedPercent = -1f
        _state.value = UploadProgressState()
    }
}
