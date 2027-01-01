package com.example.ui.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import com.example.ui.components.AvatarBadge
import com.example.ui.components.decodeBase64Bitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

private fun readExifRotationDegrees(context: Context, uri: Uri): Int {
    return try {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    } catch (_: Exception) {
        0
    }
}

private suspend fun loadOrientedFullHdBitmap(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    try {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val maxDim = max(boundsOpts.outWidth, boundsOpts.outHeight).coerceAtLeast(1)
        var sampleSize = 1
        while (maxDim / sampleSize > 2400) {
            sampleSize *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return@withContext null

        val exifDeg = readExifRotationDegrees(context, uri)
        if (exifDeg != 0) {
            val matrix = Matrix().apply { postRotate(exifDeg.toFloat()) }
            val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            if (rotated != decoded) decoded.recycle()
            rotated
        } else {
            decoded
        }
    } catch (_: Exception) {
        null
    }
}

private suspend fun exportCroppedFullHdDpBase64(
    bitmap: Bitmap,
    scale: Float,
    offsetX: Float,
    offsetY: Float,
    rotationDeg: Int,
    cropDiameterPx: Float
): String? = withContext(Dispatchers.IO) {
    try {
        val outSize = 1080
        val outBitmap = Bitmap.createBitmap(outSize, outSize, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(outBitmap)
        canvas.drawColor(android.graphics.Color.BLACK)

        val srcW = bitmap.width.toFloat()
        val srcH = bitmap.height.toFloat()
        if (srcW <= 0f || srcH <= 0f || cropDiameterPx <= 0f) return@withContext null

        // Match Compose Box Fit/Fill ratio inside the circular crop viewport:
        // When scale = 1f and rotation = 0/180, shortest side fits cropDiameterPx.
        val isSwapped = (rotationDeg % 180) != 0
        val effW = if (isSwapped) srcH else srcW
        val effH = if (isSwapped) srcW else srcH
        val baseFitScale = max(cropDiameterPx / effW, cropDiameterPx / effH)
        val outputPerUiPx = outSize.toFloat() / cropDiameterPx

        val matrix = Matrix().apply {
            // Move image center to origin
            postTranslate(-srcW / 2f, -srcH / 2f)
            // Apply rotation around origin
            if (rotationDeg != 0) {
                postRotate(rotationDeg.toFloat())
            }
            // Scale to crop-circle pixels * user zoom, then convert UI px -> 1080 output px
            val totalScale = baseFitScale * scale * outputPerUiPx
            postScale(totalScale, totalScale)
            // Apply user drag pan + center in 1080x1080 canvas
            postTranslate(
                outSize / 2f + offsetX * outputPerUiPx,
                outSize / 2f + offsetY * outputPerUiPx
            )
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        canvas.drawBitmap(bitmap, matrix, paint)

        val baos = ByteArrayOutputStream()
        val webpFormat = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }

        // Full HD 1080x1080 crisp quality targeting <= ~195 KB raw (~260 KB Base64)
        var quality = 88
        outBitmap.compress(webpFormat, quality, baos)
        while (baos.size() > 195_000 && quality > 64) {
            baos.reset()
            quality -= 6
            outBitmap.compress(webpFormat, quality, baos)
        }
        if (baos.size() > 240_000) {
            baos.reset()
            outBitmap.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        }
        outBitmap.recycle()
        Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)
    } catch (_: Exception) {
        null
    }
}

@Composable
fun DpCropEditorDialog(
    sourceUri: Uri,
    onCancel: () -> Unit,
    onSaveDp: (base64: String) -> Unit,
    onError: (String) -> Unit
) {
    BackHandler { onCancel() }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var loadedBitmap by remember(sourceUri) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(sourceUri) { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }

    var scale by remember(sourceUri) { mutableFloatStateOf(1f) }
    var offsetX by remember(sourceUri) { mutableFloatStateOf(0f) }
    var offsetY by remember(sourceUri) { mutableFloatStateOf(0f) }
    var rotationDeg by remember(sourceUri) { mutableIntStateOf(0) }

    LaunchedEffect(sourceUri) {
        isLoading = true
        val bmp = loadOrientedFullHdBitmap(context, sourceUri)
        loadedBitmap = bmp
        isLoading = false
        if (bmp == null) {
            onError("Selected photo load nahi ho saki. Kripya doosri photo chunein.")
            onCancel()
        }
    }

    var activeCropDiameterPx by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = { if (!isExporting) onCancel() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = false
        )
    ) {
        val dialogView = LocalView.current
        SideEffect {
            val window = (dialogView.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
                window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
                ViewCompat.requestApplyInsets(dialogView)
            }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0A0F12))
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("dp_crop_editor_screen")
        ) {
            // Top Toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { if (!isExporting) onCancel() },
                    modifier = Modifier.testTag("dp_editor_cancel")
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Cancel", tint = Color.White)
                }
                Text(
                    text = "Crop & Adjust DP",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )
                IconButton(
                    onClick = {
                        rotationDeg = (rotationDeg + 90) % 360
                        offsetX = 0f
                        offsetY = 0f
                    },
                    enabled = !isLoading && !isExporting,
                    modifier = Modifier.testTag("dp_editor_rotate")
                ) {
                    Icon(Icons.Default.RotateRight, contentDescription = "Rotate 90 degrees", tint = Color.White)
                }
            }

            // Interactive Circular Crop Area
            val bmp = loadedBitmap
            val isSwapped = (rotationDeg % 180) != 0
            val effW = if (bmp != null) (if (isSwapped) bmp.height.toFloat() else bmp.width.toFloat()) else 1f
            val effH = if (bmp != null) (if (isSwapped) bmp.width.toFloat() else bmp.height.toFloat()) else 1f
            val baseFitScale = if (activeCropDiameterPx > 0f && bmp != null) {
                max(activeCropDiameterPx / effW, activeCropDiameterPx / effH)
            } else {
                1f
            }
            val renderedW = effW * baseFitScale * scale
            val renderedH = effH * baseFitScale * scale
            val maxPanX = if (activeCropDiameterPx > 0f) ((renderedW - activeCropDiameterPx) / 2f).coerceAtLeast(0f) else 0f
            val maxPanY = if (activeCropDiameterPx > 0f) ((renderedH - activeCropDiameterPx) / 2f).coerceAtLeast(0f) else 0f

            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val cropDiameterDp = minOf(maxWidth, maxHeight) * 0.84f
                val cropDiameterPx = with(density) { cropDiameterDp.toPx() }
                SideEffect {
                    activeCropDiameterPx = cropDiameterPx
                }

                if (isLoading || bmp == null) {
                    CircularProgressIndicator(color = Color(0xFF26A69A))
                } else {
                    val localBaseFitScale = max(cropDiameterPx / effW, cropDiameterPx / effH)

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(bmp, rotationDeg, cropDiameterPx) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val newScale = (scale * zoom).coerceIn(1f, 5f)
                                    val newRenderedW = effW * localBaseFitScale * newScale
                                    val newRenderedH = effH * localBaseFitScale * newScale
                                    val newMaxX = ((newRenderedW - cropDiameterPx) / 2f).coerceAtLeast(0f)
                                    val newMaxY = ((newRenderedH - cropDiameterPx) / 2f).coerceAtLeast(0f)
                                    scale = newScale
                                    offsetX = (offsetX + pan.x).coerceIn(-newMaxX, newMaxX)
                                    offsetY = (offsetY + pan.y).coerceIn(-newMaxY, newMaxY)
                                }
                            }
                            .pointerInput(bmp, rotationDeg) {
                                detectTapGestures(
                                    onDoubleTap = {
                                        if (scale > 1.2f) {
                                            scale = 1f
                                            offsetX = 0f
                                            offsetY = 0f
                                        } else {
                                            scale = 2.2f
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val imgW = with(density) { (bmp.width * localBaseFitScale).toDp() }
                        val imgH = with(density) { (bmp.height * localBaseFitScale).toDp() }

                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "DP crop preview",
                            contentScale = ContentScale.FillBounds,
                            modifier = Modifier
                                .size(imgW, imgH)
                                .graphicsLayer {
                                    translationX = offsetX.coerceIn(-maxPanX, maxPanX)
                                    translationY = offsetY.coerceIn(-maxPanY, maxPanY)
                                    scaleX = scale
                                    scaleY = scale
                                    rotationZ = rotationDeg.toFloat()
                                }
                        )

                        // Circular Vignette Cutout + Guide Ring
                        Canvas(
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        ) {
                            drawRect(color = Color.Black.copy(alpha = 0.68f))
                            val radius = cropDiameterPx / 2f
                            drawCircle(
                                color = Color.Transparent,
                                radius = radius,
                                center = center,
                                blendMode = BlendMode.Clear
                            )
                            drawCircle(
                                color = Color(0xFF26A69A),
                                radius = radius,
                                center = center,
                                style = Stroke(width = 3.dp.toPx())
                            )
                            val circleRect = Rect(
                                left = center.x - radius,
                                top = center.y - radius,
                                right = center.x + radius,
                                bottom = center.y + radius
                            )
                            val third = (radius * 2f) / 3f
                            for (i in 1..2) {
                                val x = circleRect.left + third * i
                                val y = circleRect.top + third * i
                                drawLine(
                                    color = Color.White.copy(alpha = 0.22f),
                                    start = Offset(x, circleRect.top + radius * 0.2f),
                                    end = Offset(x, circleRect.bottom - radius * 0.2f),
                                    strokeWidth = 1.dp.toPx()
                                )
                                drawLine(
                                    color = Color.White.copy(alpha = 0.22f),
                                    start = Offset(circleRect.left + radius * 0.2f, y),
                                    end = Offset(circleRect.right - radius * 0.2f, y),
                                    strokeWidth = 1.dp.toPx()
                                )
                            }
                        }
                    }
                }
            }

            // Dedicated Non-Overlapping Bottom Control Bar (Zero cut-off on any screen)
            if (!isLoading && bmp != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0E161A))
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            Icons.Default.ZoomIn,
                            contentDescription = null,
                            tint = Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Slider(
                            value = scale,
                            onValueChange = { newVal ->
                                scale = newVal
                                val d = activeCropDiameterPx.coerceAtLeast(1f)
                                val fit = max(d / effW, d / effH)
                                val rw = effW * fit * newVal
                                val rh = effH * fit * newVal
                                val mx = ((rw - d) / 2f).coerceAtLeast(0f)
                                val my = ((rh - d) / 2f).coerceAtLeast(0f)
                                offsetX = offsetX.coerceIn(-mx, mx)
                                offsetY = offsetY.coerceIn(-my, my)
                            },
                            valueRange = 1f..5f,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${String.format("%.1f", scale)}x",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 32.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { if (!isExporting) onCancel() },
                            enabled = !isExporting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Text(com.example.data.LocalAppStrings.current.cancelLabel, color = Color.White, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                val cropDiam = activeCropDiameterPx
                                if (isExporting || cropDiam <= 0f) return@Button
                                isExporting = true
                                scope.launch {
                                    val encoded = exportCroppedFullHdDpBase64(
                                        bitmap = bmp,
                                        scale = scale,
                                        offsetX = offsetX.coerceIn(-maxPanX, maxPanX),
                                        offsetY = offsetY.coerceIn(-maxPanY, maxPanY),
                                        rotationDeg = rotationDeg,
                                        cropDiameterPx = cropDiam
                                    )
                                    isExporting = false
                                    if (encoded != null) {
                                        onSaveDp(encoded)
                                    } else {
                                        onError("Full HD DP save nahi ho saki. Dobara koshish karein.")
                                    }
                                }
                            },
                            enabled = !isExporting && activeCropDiameterPx > 0f,
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF008069),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .weight(1.3f)
                                .height(48.dp)
                                .testTag("dp_editor_save")
                        ) {
                            if (isExporting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Saving...", fontWeight = FontWeight.Bold, maxLines = 1)
                            } else {
                                Text("✓ Save DP", fontWeight = FontWeight.Bold, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FullHdDpViewerDialog(
    nickname: String,
    uniqueId: String,
    avatarIndex: Long,
    avatarBase64: String?,
    isVip: Boolean = false,
    onDismiss: () -> Unit
) {
    BackHandler { onDismiss() }
    val bitmap = produceState<Bitmap?>(initialValue = null, avatarBase64) {
        value = if (!avatarBase64.isNullOrBlank()) {
            withContext(Dispatchers.Default) { decodeBase64Bitmap(avatarBase64) }
        } else null
    }.value
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .statusBarsPadding()
                .navigationBarsPadding()
                .testTag("full_hd_dp_viewer")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoomChange, _ ->
                            val newZoom = (zoom * zoomChange).coerceIn(1f, 4f)
                            zoom = newZoom
                            if (newZoom <= 1.02f) {
                                panX = 0f
                                panY = 0f
                            } else {
                                panX += pan.x
                                panY += pan.y
                            }
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                if (zoom > 1.2f) {
                                    zoom = 1f
                                    panX = 0f
                                    panY = 0f
                                } else {
                                    zoom = 2.5f
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "$nickname Full HD DP",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .graphicsLayer {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = panX
                                translationY = panY
                            }
                    )
                } else {
                    AvatarBadge(
                        avatarIndex = avatarIndex,
                        avatarBase64 = null,
                        size = 220.dp,
                        isVip = isVip
                    )
                }
            }

            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = nickname,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "$uniqueId • Full HD Profile Photo",
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_full_hd_dp_viewer")) {
                    Icon(Icons.Default.Close, contentDescription = "Close Full HD DP", tint = Color.White)
                }
            }
        }
    }
}
