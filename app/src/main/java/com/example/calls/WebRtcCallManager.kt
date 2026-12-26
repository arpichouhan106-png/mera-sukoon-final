package com.example.calls

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.concurrent.atomic.AtomicBoolean

private const val TAG = "WebRtcCallManager"

enum class CallConnectionUiState {
    RINGING,
    CONNECTING,
    CONNECTED,
    FAILED,
    ENDED
}

class WebRtcCallManager(
    context: Context,
    private val firestore: FirebaseFirestore,
    private val callId: String,
    private val isCaller: Boolean,
    private val isVideoCall: Boolean,
    private val onRemoteEnded: () -> Unit,
    private val onSignalingError: (String) -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val isDisposed = AtomicBoolean(false)
    private val lock = Any()

    val eglBase: EglBase = EglBase.create()
    val eglBaseContext: EglBase.Context
        get() = eglBase.eglBaseContext

    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var remoteVideoTrack: VideoTrack? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null

    private var sessionListener: ListenerRegistration? = null
    private var remoteIceListener: ListenerRegistration? = null

    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()
    private val seenIceCandidateDocIds = mutableSetOf<String>()

    @Volatile
    private var remoteDescriptionSet = false

    @Volatile
    private var hasHandledOfferOrAnswer = false

    @Volatile
    private var hasCreatedOffer = false

    private val _connectionState = MutableStateFlow(CallConnectionUiState.RINGING)
    val connectionState: StateFlow<CallConnectionUiState> = _connectionState.asStateFlow()

    private val _statusMessage = MutableStateFlow(if (isCaller) "Ringing..." else "Connecting...")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(isVideoCall)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _isFrontCamera = MutableStateFlow(true)
    val isFrontCamera: StateFlow<Boolean> = _isFrontCamera.asStateFlow()

    private val _hasRemoteVideo = MutableStateFlow(false)
    val hasRemoteVideo: StateFlow<Boolean> = _hasRemoteVideo.asStateFlow()

    companion object {
        @Volatile
        private var factoryInitialized = false

        private val STUN_ICE_SERVERS = listOf(
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun3.l.google.com:19302").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun4.l.google.com:19302").createIceServer()
        )
    }

    fun start() {
        if (isDisposed.get()) return
        ensureFactoryInitialized()
        setupAudioRouting(speakerOn = isVideoCall)
        createFactoryAndTracks()
        createPeerConnection()
        startFirestoreSignaling()
        if (isCaller) {
            createAndSendOffer()
        }
    }

    private fun ensureFactoryInitialized() {
        if (!factoryInitialized) {
            synchronized(WebRtcCallManager::class.java) {
                if (!factoryInitialized) {
                    val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
                        .setEnableInternalTracer(false)
                        .createInitializationOptions()
                    PeerConnectionFactory.initialize(initOptions)
                    factoryInitialized = true
                }
            }
        }
    }

    private fun createFactoryAndTracks() {
        val encoderFactory = DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(eglBase.eglBaseContext)
        val factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
        peerConnectionFactory = factory

        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val aSource = factory.createAudioSource(audioConstraints)
        audioSource = aSource
        localAudioTrack = factory.createAudioTrack("merasukoon_audio_track", aSource).apply {
            setEnabled(!_isMuted.value)
        }

        if (isVideoCall) {
            runCatching {
                val capturer = createCameraCapturer() ?: return@runCatching
                videoCapturer = capturer
                val texHelper = SurfaceTextureHelper.create("WebRtcCaptureThread", eglBase.eglBaseContext)
                surfaceTextureHelper = texHelper
                val vSource = factory.createVideoSource(capturer.isScreencast)
                videoSource = vSource
                capturer.initialize(texHelper, appContext, vSource.capturerObserver)
                capturer.startCapture(720, 1280, 24)
                val vTrack = factory.createVideoTrack("merasukoon_video_track", vSource).apply {
                    setEnabled(true)
                }
                localVideoTrack = vTrack
                mainHandler.post {
                    localRenderer?.let { renderer ->
                        runCatching { vTrack.addSink(renderer) }
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Video capturer init fallback to audio only: ${err.message}")
            }
        }
    }

    private fun createCameraCapturer(): CameraVideoCapturer? {
        val enumerator = Camera2Enumerator(appContext)
        val deviceNames = enumerator.deviceNames
        val frontCamera = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
        val chosen = frontCamera ?: deviceNames.firstOrNull() ?: return null
        _isFrontCamera.value = enumerator.isFrontFacing(chosen)
        return enumerator.createCapturer(chosen, null)
    }

    private fun createPeerConnection() {
        val factory = peerConnectionFactory ?: return
        val rtcConfig = PeerConnection.RTCConfiguration(STUN_ICE_SERVERS).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = factory.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                Log.d(TAG, "ICE connection state: $newState")
                when (newState) {
                    PeerConnection.IceConnectionState.CHECKING -> {
                        if (_connectionState.value != CallConnectionUiState.CONNECTED) {
                            _connectionState.value = CallConnectionUiState.CONNECTING
                            _statusMessage.value = "Connecting..."
                        }
                    }
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> {
                        _connectionState.value = CallConnectionUiState.CONNECTED
                        _statusMessage.value = "Connected"
                    }
                    PeerConnection.IceConnectionState.DISCONNECTED -> {
                        _statusMessage.value = "Reconnecting..."
                    }
                    PeerConnection.IceConnectionState.FAILED -> {
                        _connectionState.value = CallConnectionUiState.FAILED
                        _statusMessage.value = "Connection lost"
                    }
                    PeerConnection.IceConnectionState.CLOSED -> {
                        _connectionState.value = CallConnectionUiState.ENDED
                        _statusMessage.value = "Call ended"
                    }
                    else -> Unit
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) = Unit

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null || isDisposed.get()) return
                val subCollection = if (isCaller) "offerCandidates" else "answerCandidates"
                val payload = mapOf(
                    "sdpMid" to (candidate.sdpMid ?: ""),
                    "sdpMLineIndex" to candidate.sdpMLineIndex,
                    "candidate" to candidate.sdp,
                    "sdp" to candidate.sdp,
                    "createdAtMs" to System.currentTimeMillis()
                )
                firestore.collection("calls")
                    .document(callId)
                    .collection(subCollection)
                    .add(payload)
                    .addOnFailureListener { err ->
                        Log.w(TAG, "Failed to push ICE candidate: ${err.message}")
                        mainHandler.post {
                            onSignalingError(err.localizedMessage ?: "ICE candidate upload failed.")
                        }
                    }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull() ?: return
                attachRemoteVideoTrack(track)
            }

            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dataChannel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track() as? VideoTrack ?: return
                attachRemoteVideoTrack(track)
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track() as? VideoTrack ?: return
                attachRemoteVideoTrack(track)
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTED -> {
                        _connectionState.value = CallConnectionUiState.CONNECTED
                        _statusMessage.value = "Connected"
                    }
                    PeerConnection.PeerConnectionState.CONNECTING -> {
                        if (_connectionState.value != CallConnectionUiState.CONNECTED) {
                            _connectionState.value = CallConnectionUiState.CONNECTING
                            _statusMessage.value = "Connecting..."
                        }
                    }
                    PeerConnection.PeerConnectionState.FAILED -> {
                        _connectionState.value = CallConnectionUiState.FAILED
                        _statusMessage.value = "Connection failed"
                    }
                    else -> Unit
                }
            }
        })

        peerConnection = pc
        if (pc != null) {
            val streamIds = listOf("merasukoon_stream")
            localAudioTrack?.let { pc.addTrack(it, streamIds) }
            localVideoTrack?.let { pc.addTrack(it, streamIds) }
        }
    }

    private fun attachRemoteVideoTrack(track: VideoTrack) {
        if (isDisposed.get()) return
        track.setEnabled(true)
        remoteVideoTrack = track
        _hasRemoteVideo.value = true
        mainHandler.post {
            remoteRenderer?.let { renderer ->
                runCatching { track.addSink(renderer) }
            }
        }
    }

    private fun extractSdpPair(snap: DocumentSnapshot, fieldName: String, legacySdpField: String, legacyTypeField: String, defaultType: String): Pair<String, String> {
        val nested = snap.get(fieldName) as? Map<*, *>
        val nestedSdp = (nested?.get("sdp") as? String).orEmpty()
        val nestedType = (nested?.get("type") as? String).orEmpty()
        val sdp = nestedSdp.ifBlank { snap.getString(legacySdpField).orEmpty() }
        val type = nestedType.ifBlank { snap.getString(legacyTypeField).orEmpty() }.ifBlank { defaultType }
        return type to sdp
    }

    private fun startFirestoreSignaling() {
        val docRef = firestore.collection("calls").document(callId)
        sessionListener = docRef.addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
            if (error != null) {
                mainHandler.post {
                    onSignalingError(error.localizedMessage ?: "Call session listener error.")
                }
                return@addSnapshotListener
            }
            if (isDisposed.get()) return@addSnapshotListener
            if (snap == null || !snap.exists()) {
                handleRemoteCallEnded()
                return@addSnapshotListener
            }

            val status = snap.getString("status").orEmpty()
            if (status == "ended" || status == "rejected") {
                handleRemoteCallEnded()
                return@addSnapshotListener
            }

            if (isCaller) {
                val (answerType, answerSdp) = extractSdpPair(
                    snap = snap,
                    fieldName = "answer",
                    legacySdpField = "answerSdp",
                    legacyTypeField = "answerType",
                    defaultType = "answer"
                )
                if (!hasHandledOfferOrAnswer && answerSdp.isNotBlank()) {
                    hasHandledOfferOrAnswer = true
                    _connectionState.value = CallConnectionUiState.CONNECTING
                    _statusMessage.value = "Connecting..."
                    applyRemoteDescriptionAndOptionallyAnswer(
                        sdp = SessionDescription(SessionDescription.Type.fromCanonicalForm(answerType), answerSdp),
                        shouldCreateAnswer = false
                    )
                } else if ((status == "connected" || status == "accepted") && _connectionState.value == CallConnectionUiState.RINGING) {
                    _connectionState.value = CallConnectionUiState.CONNECTING
                    _statusMessage.value = "Connecting..."
                }
            } else {
                val (offerType, offerSdp) = extractSdpPair(
                    snap = snap,
                    fieldName = "offer",
                    legacySdpField = "offerSdp",
                    legacyTypeField = "offerType",
                    defaultType = "offer"
                )
                if (!hasHandledOfferOrAnswer && offerSdp.isNotBlank()) {
                    hasHandledOfferOrAnswer = true
                    _connectionState.value = CallConnectionUiState.CONNECTING
                    _statusMessage.value = "Connecting..."
                    applyRemoteDescriptionAndOptionallyAnswer(
                        sdp = SessionDescription(SessionDescription.Type.fromCanonicalForm(offerType), offerSdp),
                        shouldCreateAnswer = true
                    )
                }
            }
        }

        val remoteCandidatesCol = if (isCaller) "answerCandidates" else "offerCandidates"
        remoteIceListener = docRef.collection(remoteCandidatesCol)
            .addSnapshotListener(MetadataChanges.EXCLUDE) { snap, error ->
                if (error != null) {
                    mainHandler.post {
                        onSignalingError(error.localizedMessage ?: "Call ICE listener error.")
                    }
                    return@addSnapshotListener
                }
                if (snap == null || isDisposed.get()) return@addSnapshotListener
                snap.documentChanges.forEach { change ->
                    if (change.type == DocumentChange.Type.ADDED) {
                        val doc = change.document
                        if (!seenIceCandidateDocIds.add(doc.id)) return@forEach
                        val sdpMid = doc.getString("sdpMid") ?: ""
                        val sdpMLineIndex = (doc.getLong("sdpMLineIndex") ?: 0L).toInt()
                        val sdp = doc.getString("candidate").orEmpty().ifBlank { doc.getString("sdp").orEmpty() }
                        if (sdp.isNotBlank()) {
                            addOrQueueRemoteCandidate(IceCandidate(sdpMid, sdpMLineIndex, sdp))
                        }
                    }
                }
            }
    }

    private fun handleRemoteCallEnded() {
        if (isDisposed.get()) return
        _connectionState.value = CallConnectionUiState.ENDED
        _statusMessage.value = "Call ended"
        mainHandler.post { onRemoteEnded() }
    }

    private fun sdpMediaConstraints(): MediaConstraints {
        return MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(
                MediaConstraints.KeyValuePair(
                    "OfferToReceiveVideo",
                    if (isVideoCall) "true" else "false"
                )
            )
        }
    }

    private fun createAndSendOffer() {
        val pc = peerConnection ?: return
        if (hasCreatedOffer || isDisposed.get()) return
        hasCreatedOffer = true
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(offer: SessionDescription?) {
                if (offer == null || isDisposed.get()) return
                pc.setLocalDescription(object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) = Unit
                    override fun onSetSuccess() {
                        if (isDisposed.get()) return
                        val offerMap = mapOf(
                            "type" to offer.type.canonicalForm(),
                            "sdp" to offer.description
                        )
                        firestore.collection("calls").document(callId)
                            .set(
                                mapOf(
                                    "offer" to offerMap,
                                    "offerSdp" to offer.description,
                                    "offerType" to offer.type.canonicalForm(),
                                    "updatedAtMs" to System.currentTimeMillis()
                                ),
                                SetOptions.merge()
                            )
                            .addOnFailureListener { err ->
                                Log.w(TAG, "Failed to write offer SDP: ${err.message}")
                                mainHandler.post {
                                    onSignalingError(err.localizedMessage ?: "Call offer write failed.")
                                }
                            }
                    }
                    override fun onCreateFailure(err: String?) = Unit
                    override fun onSetFailure(err: String?) {
                        Log.w(TAG, "setLocalDescription(offer) failed: $err")
                    }
                }, offer)
            }

            override fun onSetSuccess() = Unit
            override fun onCreateFailure(err: String?) {
                Log.w(TAG, "createOffer failed: $err")
                _statusMessage.value = "Call setup failed"
            }
            override fun onSetFailure(err: String?) = Unit
        }, sdpMediaConstraints())
    }

    private fun applyRemoteDescriptionAndOptionallyAnswer(
        sdp: SessionDescription,
        shouldCreateAnswer: Boolean
    ) {
        val pc = peerConnection ?: return
        if (isDisposed.get()) return
        pc.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(p0: SessionDescription?) = Unit

            override fun onSetSuccess() {
                if (isDisposed.get()) return
                flushPendingRemoteCandidates()
                if (shouldCreateAnswer) {
                    createAndSendAnswer()
                }
            }

            override fun onCreateFailure(err: String?) = Unit
            override fun onSetFailure(err: String?) {
                Log.w(TAG, "setRemoteDescription failed: $err")
            }
        }, sdp)
    }

    private fun createAndSendAnswer() {
        val pc = peerConnection ?: return
        if (isDisposed.get()) return
        pc.createAnswer(object : SdpObserver {
            override fun onCreateSuccess(answer: SessionDescription?) {
                if (answer == null || isDisposed.get()) return
                pc.setLocalDescription(object : SdpObserver {
                    override fun onCreateSuccess(p0: SessionDescription?) = Unit
                    override fun onSetSuccess() {
                        if (isDisposed.get()) return
                        val answerMap = mapOf(
                            "type" to answer.type.canonicalForm(),
                            "sdp" to answer.description
                        )
                        firestore.collection("calls").document(callId)
                            .set(
                                mapOf(
                                    "answer" to answerMap,
                                    "answerSdp" to answer.description,
                                    "answerType" to answer.type.canonicalForm(),
                                    "status" to "connected",
                                    "updatedAtMs" to System.currentTimeMillis()
                                ),
                                SetOptions.merge()
                            )
                            .addOnFailureListener { err ->
                                Log.w(TAG, "Failed to write answer SDP: ${err.message}")
                                mainHandler.post {
                                    onSignalingError(err.localizedMessage ?: "Call answer write failed.")
                                }
                            }
                    }
                    override fun onCreateFailure(err: String?) = Unit
                    override fun onSetFailure(err: String?) {
                        Log.w(TAG, "setLocalDescription(answer) failed: $err")
                    }
                }, answer)
            }

            override fun onSetSuccess() = Unit
            override fun onCreateFailure(err: String?) {
                Log.w(TAG, "createAnswer failed: $err")
            }
            override fun onSetFailure(err: String?) = Unit
        }, sdpMediaConstraints())
    }

    private fun addOrQueueRemoteCandidate(candidate: IceCandidate) {
        synchronized(lock) {
            if (remoteDescriptionSet && !isDisposed.get()) {
                runCatching { peerConnection?.addIceCandidate(candidate) }
            } else {
                pendingRemoteCandidates.add(candidate)
            }
        }
    }

    private fun flushPendingRemoteCandidates() {
        val toAdd: List<IceCandidate>
        synchronized(lock) {
            remoteDescriptionSet = true
            toAdd = pendingRemoteCandidates.toList()
            pendingRemoteCandidates.clear()
        }
        toAdd.forEach { candidate ->
            runCatching { peerConnection?.addIceCandidate(candidate) }
        }
    }

    fun attachLocalRenderer(renderer: SurfaceViewRenderer) {
        if (isDisposed.get()) return
        if (localRenderer === renderer) return
        localRenderer = renderer
        runCatching {
            renderer.init(eglBase.eglBaseContext, null)
            renderer.setEnableHardwareScaler(true)
            renderer.setMirror(_isFrontCamera.value)
            renderer.setZOrderMediaOverlay(true)
            localVideoTrack?.addSink(renderer)
        }
    }

    fun attachRemoteRenderer(renderer: SurfaceViewRenderer) {
        if (isDisposed.get()) return
        if (remoteRenderer === renderer) return
        remoteRenderer = renderer
        runCatching {
            renderer.init(eglBase.eglBaseContext, null)
            renderer.setEnableHardwareScaler(true)
            renderer.setMirror(false)
            remoteVideoTrack?.addSink(renderer)
        }
    }

    fun toggleMute() {
        val next = !_isMuted.value
        _isMuted.value = next
        runCatching { localAudioTrack?.setEnabled(!next) }
    }

    fun toggleSpeaker() {
        val next = !_isSpeakerOn.value
        _isSpeakerOn.value = next
        setupAudioRouting(speakerOn = next)
    }

    fun switchCamera() {
        val capturer = videoCapturer ?: return
        capturer.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFront: Boolean) {
                _isFrontCamera.value = isFront
                mainHandler.post {
                    runCatching { localRenderer?.setMirror(isFront) }
                }
            }

            override fun onCameraSwitchError(errorDescription: String?) {
                Log.w(TAG, "Camera switch failed: $errorDescription")
            }
        })
    }

    private fun setupAudioRouting(speakerOn: Boolean) {
        runCatching {
            audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val targetType = if (speakerOn) {
                    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } else {
                    AudioDeviceInfo.TYPE_BUILTIN_EARPIECE
                }
                val devices = audioManager.availableCommunicationDevices
                val targetDevice = devices.firstOrNull { it.type == targetType }
                if (targetDevice != null) {
                    audioManager.setCommunicationDevice(targetDevice)
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = speakerOn
                }
            } else {
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = speakerOn
            }
        }
    }

    fun dispose() {
        if (!isDisposed.compareAndSet(false, true)) return
        runCatching { sessionListener?.remove() }
        runCatching { remoteIceListener?.remove() }
        sessionListener = null
        remoteIceListener = null

        localRenderer?.let { renderer ->
            runCatching { localVideoTrack?.removeSink(renderer) }
            runCatching { renderer.release() }
        }
        remoteRenderer?.let { renderer ->
            runCatching { remoteVideoTrack?.removeSink(renderer) }
            runCatching { renderer.release() }
        }
        localRenderer = null
        remoteRenderer = null

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null

        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { localAudioTrack?.dispose() }
        runCatching { localVideoTrack?.dispose() }
        localAudioTrack = null
        localVideoTrack = null
        remoteVideoTrack = null

        runCatching { audioSource?.dispose() }
        runCatching { videoSource?.dispose() }
        audioSource = null
        videoSource = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null

        runCatching { peerConnectionFactory?.dispose() }
        peerConnectionFactory = null

        runCatching { eglBase.release() }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            }
            @Suppress("DEPRECATION")
            audioManager.isSpeakerphoneOn = false
            audioManager.mode = AudioManager.MODE_NORMAL
        }
    }
}
