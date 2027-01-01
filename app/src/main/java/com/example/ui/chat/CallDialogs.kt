package com.example.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.calls.CallConnectionUiState
import com.example.calls.WebRtcCallManager
import com.example.data.CallSession
import com.example.ui.components.AvatarBadge
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import org.webrtc.SurfaceViewRenderer
import java.util.Locale

@Composable
fun IncomingCallDialog(
    callSession: CallSession,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onPermissionDenied: (String) -> Unit
) {
    val context = LocalContext.current
    val isVideoCall = callSession.effectiveCallType() == "video"
    val requiredPermissions = remember(isVideoCall) {
        if (isVideoCall) {
            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CAMERA)
        } else {
            arrayOf(Manifest.permission.RECORD_AUDIO)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = requiredPermissions.all { perm ->
            results[perm] == true ||
                ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
        if (allGranted) {
            onAccept()
        } else {
            onPermissionDenied(
                if (isVideoCall) {
                    "Video call ke liye Microphone aur Camera permission zaroori hai."
                } else {
                    "Audio call ke liye Microphone permission zaroori hai."
                }
            )
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "incoming_call_pulse")
    val pulseScale by infiniteTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.09f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    DisposableEffect(callSession.id) {
        val ringtone = runCatching {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            RingtoneManager.getRingtone(context, uri)?.apply {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    isLooping = true
                }
                play()
            }
        }.getOrNull()
        onDispose {
            runCatching { ringtone?.stop() }
        }
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0E1B24), Color(0xFF0A0E14), Color(0xFF131B26))
                    )
                )
                .safeDrawingPadding()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(top = 24.dp)
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(999.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isVideoCall) Icons.Default.Videocam else Icons.Default.Call,
                                contentDescription = null,
                                tint = Color(0xFF8EF5C7),
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isVideoCall) "Incoming Video Call" else "Incoming Audio Call",
                                color = Color(0xFF8EF5C7),
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(134.dp)
                                .scale(pulseScale)
                                .clip(CircleShape)
                                .background(Color(0xFF10B981).copy(alpha = 0.22f))
                        )
                        AvatarBadge(
                            avatarIndex = callSession.callerAvatarIndex,
                            size = 112.dp
                        )
                    }

                    Text(
                        text = callSession.callerName.ifBlank { "Dost" },
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "Aapko call aa rahi hai...",
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(bottom = 48.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onDecline,
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFE53935)),
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("decline_incoming_call_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CallEnd,
                                contentDescription = "Decline Call",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = "Decline",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val allGranted = requiredPermissions.all { perm ->
                                    ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
                                }
                                if (allGranted) {
                                    onAccept()
                                } else {
                                    permissionLauncher.launch(requiredPermissions)
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            modifier = Modifier
                                .size(68.dp)
                                .testTag("accept_incoming_call_btn")
                        ) {
                            Icon(
                                imageVector = if (isVideoCall) Icons.Default.Videocam else Icons.Default.Call,
                                contentDescription = "Accept Call",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = "Accept",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun LiveCallScreenDialog(
    callSession: CallSession,
    currentUserId: String,
    firestore: FirebaseFirestore,
    onEndCall: (remoteTriggered: Boolean) -> Unit,
    onSignalingError: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val isCaller = callSession.callerId == currentUserId
    val isVideoCall = callSession.effectiveCallType() == "video"
    val peerName = if (isCaller) {
        callSession.receiverName.ifBlank { "Dost" }
    } else {
        callSession.callerName.ifBlank { "Dost" }
    }
    val peerAvatarIndex = if (isCaller) callSession.receiverAvatarIndex else callSession.callerAvatarIndex

    val callManager = remember(callSession.id) {
        WebRtcCallManager(
            context = context,
            firestore = firestore,
            callId = callSession.id,
            isCaller = isCaller,
            isVideoCall = isVideoCall,
            onRemoteEnded = { onEndCall(true) },
            onSignalingError = onSignalingError
        )
    }

    DisposableEffect(callManager) {
        callManager.start()
        onDispose {
            callManager.dispose()
        }
    }

    val connectionState by callManager.connectionState.collectAsState()
    val statusMessage by callManager.statusMessage.collectAsState()
    val isMuted by callManager.isMuted.collectAsState()
    val isSpeakerOn by callManager.isSpeakerOn.collectAsState()
    val hasRemoteVideo by callManager.hasRemoteVideo.collectAsState()

    var connectedSeconds by remember(callSession.id) { mutableLongStateOf(0L) }
    LaunchedEffect(connectionState) {
        if (connectionState == CallConnectionUiState.CONNECTED) {
            while (true) {
                delay(1000L)
                connectedSeconds += 1L
            }
        }
    }

    val isOutgoingRinging = isCaller &&
        callSession.status == "ringing" &&
        connectionState == CallConnectionUiState.RINGING

    // 1. Caller Outgoing Ringback Sound ("Tring-Tring") when status == "ringing"
    DisposableEffect(isOutgoingRinging, callSession.status, connectionState) {
        var toneGen: android.media.ToneGenerator? = null
        if (isOutgoingRinging) {
            toneGen = runCatching {
                android.media.ToneGenerator(android.media.AudioManager.STREAM_VOICE_CALL, 70).apply {
                    startTone(android.media.ToneGenerator.TONE_SUP_RINGTONE)
                }
            }.getOrNull()
        }
        onDispose {
            runCatching {
                toneGen?.stopTone()
                toneGen?.release()
            }
        }
    }

    val statusText = remember(connectionState, statusMessage, connectedSeconds, isOutgoingRinging, peerName) {
        when {
            connectionState == CallConnectionUiState.CONNECTED && connectedSeconds > 0L -> {
                val mins = connectedSeconds / 60L
                val secs = connectedSeconds % 60L
                String.format(Locale.getDefault(), "%02d:%02d", mins, secs)
            }
            isOutgoingRinging -> "Calling $peerName..."
            else -> statusMessage
        }
    }

    Dialog(
        onDismissRequest = {
            callManager.dispose()
            onEndCall(false)
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xFF0A0D12), Color(0xFF0F172A), Color(0xFF070A0F))
                    )
                )
        ) {
            if (isVideoCall) {
                AndroidView(
                    factory = { ctx ->
                        SurfaceViewRenderer(ctx).also { renderer ->
                            callManager.attachRemoteRenderer(renderer)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (!isVideoCall || !hasRemoteVideo) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    AvatarBadge(
                        avatarIndex = peerAvatarIndex,
                        size = 116.dp
                    )
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = peerName,
                        color = Color.White,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = statusText,
                        color = Color(0xFF8EF5C7),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(64.dp))
                }
            }

            // Top overlay bar + local PiP preview on video calls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .safeDrawingPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Surface(
                    color = Color.Black.copy(alpha = 0.45f),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = if (isVideoCall) "📹 Video Call" else "📞 Audio Call",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (isVideoCall && hasRemoteVideo) {
                            Text(
                                text = "$peerName • $statusText",
                                color = Color(0xFF8EF5C7),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (isVideoCall) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.45f)),
                        shadowElevation = 6.dp,
                        color = Color.Black,
                        modifier = Modifier
                            .width(106.dp)
                            .height(148.dp)
                    ) {
                        AndroidView(
                            factory = { ctx ->
                                SurfaceViewRenderer(ctx).also { renderer ->
                                    callManager.attachLocalRenderer(renderer)
                                }
                            },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Bottom call controls bar
            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(32.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 48.dp)
                    .padding(horizontal = 20.dp, vertical = 10.dp)
                    .fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { callManager.toggleMute() },
                        modifier = Modifier
                            .size(56.dp)
                            .background(
                                if (isMuted) Color(0xFFE53935) else Color.White.copy(alpha = 0.2f),
                                CircleShape
                            )
                            .testTag("call_mute_button")
                    ) {
                        Icon(
                            imageVector = if (isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = { callManager.toggleSpeaker() },
                        modifier = Modifier
                            .size(56.dp)
                            .background(
                                if (isSpeakerOn) Color(0xFF0E7C61) else Color.White.copy(alpha = 0.2f),
                                CircleShape
                            )
                            .testTag("call_speaker_button")
                    ) {
                        Icon(
                            imageVector = if (isSpeakerOn) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                            contentDescription = if (isSpeakerOn) "Speaker Off" else "Speaker On",
                            tint = Color.White
                        )
                    }

                    if (isVideoCall) {
                        IconButton(
                            onClick = { callManager.switchCamera() },
                            modifier = Modifier
                                .size(56.dp)
                                .background(Color.White.copy(alpha = 0.2f), CircleShape)
                                .testTag("call_flip_camera_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Cameraswitch,
                                contentDescription = "Camera Flip",
                                tint = Color.White
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.widthIn(min = 66.dp)
                    ) {
                        IconButton(
                            onClick = {
                                callManager.dispose()
                                onEndCall(false)
                            },
                            modifier = Modifier
                                .size(62.dp)
                                .background(Color(0xFFE53935), CircleShape)
                                .testTag("end_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CallEnd,
                                contentDescription = if (isOutgoingRinging) "Cancel Call" else "End Call",
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        if (isOutgoingRinging) {
                            Text(
                                text = com.example.data.LocalAppStrings.current.cancelLabel,
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }
}
