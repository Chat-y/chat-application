package com.example.chat.data.services

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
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

/**
 * The media of one group call (owner, 2026-12-29): one microphone, at most one camera, and one peer connection to
 * each other person in the call (a mesh). Every pair can use its own call session relay through Chaty's backend,
 * exactly like a one-to-one call (see [CallSessionRelay]), so calls connect across networks without a separate
 * relay server. WebRTC keeps its end-to-end encryption, echo cancellation and jitter buffer per pair, and mixes the
 * voices of everyone in the call on playback.
 *
 * Each pair has one fixed offerer (the person who joined later, see [GroupMeshPlan]), so the two phones never offer
 * at once. Every connection carries a video lane from the start, so turning a camera on later needs no new offer.
 */
class GroupCallMesh(
    private val context: Context,
    private val sessions: CallSessionClient,
    private val iceServers: suspend () -> List<Map<String, Any?>>,
    private val events: Events,
) {
    interface Events {
        fun sendSignal(to: String, data: JSONObject)
        fun onLink(peerId: String, link: GroupPeerLink)
        fun onVideoChanged()
        fun onForegroundLost()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    @Volatile private var closed = false
    private var callId = ""
    private var myId = ""

    private var egl: EglBase? = null
    val eglContext: EglBase.Context
        @Synchronized get() = (egl ?: EglBase.create().also { egl = it }).eglBaseContext

    private var factory: PeerConnectionFactory? = null
    private var audioSource: AudioSource? = null
    private var localAudio: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var capturer: CameraVideoCapturer? = null
    private var textureHelper: SurfaceTextureHelper? = null
    @Volatile var localVideo: VideoTrack? = null
        private set
    @Volatile var frontCamera = true
        private set
    private var lease: CallMediaForegroundLease? = null
    private var focus: CallMediaAudioFocus? = null
    private var previousAudioMode = AudioManager.MODE_NORMAL
    @Volatile private var muted = false
    @Volatile private var mayPlay = true

    private val peers = ConcurrentHashMap<String, Peer>()

    private inner class Peer(val id: String, val iOffer: Boolean) {
        val ready = CompletableDeferred<PeerConnection?>()
        val lock = Mutex()
        var pc: PeerConnection? = null
        var remoteSet = false
        val waitingCandidates = mutableListOf<IceCandidate>()
        @Volatile var remoteVideo: VideoTrack? = null
        var restarts = 0
        @Volatile var closed = false
    }

    // --- setup -------------------------------------------------------------------------------------------------

    /** Microphone (and camera for a video call), call foreground and sound. Throws with a plain message. */
    suspend fun prepare(callId: String, myId: String, video: Boolean) {
        this.callId = callId
        this.myId = myId
        atCallStage(CallFailureStage.PERMISSION) { CallPermissionGate.ensure(context, video) }
        val readyLease = CallForegroundService.ensureCallMediaForeground(context, video) { !closed }
            ?: throw IllegalStateException(CallForegroundService.lastStartProblemText() ?: "Android did not let the call start.")
        lease = readyLease
        holdsMedia = true
        readyLease.onLoss { if (!closed) events.onForegroundLost() }
        val audioFocus = CallMediaAudioFocus(audioManager) { allowed -> mayPlay = allowed; applyMicrophone() }
        focus = audioFocus
        if (!audioFocus.acquire()) audioFocus.retryUntilGranted()
        previousAudioMode = audioManager.mode
        runCatching { audioManager.mode = AudioManager.MODE_IN_COMMUNICATION }

        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).setEnableInternalTracer(false).createInitializationOptions())
        val audioModule = org.webrtc.audio.JavaAudioDeviceModule.builder(context).setEnableVolumeLogger(false).createAudioDeviceModule()
        val made = try {
            PeerConnectionFactory.builder()
                .setAudioDeviceModule(audioModule)
                .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglContext, true, true))
                .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglContext))
                .createPeerConnectionFactory()
        } finally { runCatching { audioModule.release() } }
        factory = made
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
        }
        audioSource = made.createAudioSource(constraints)
        localAudio = made.createAudioTrack("chaty_group_audio", audioSource).also { it.setEnabled(!muted && mayPlay) }
        if (video) startCamera()
        // A connected headset keeps the sound; otherwise video calls start on the speaker and voice on the earpiece.
        val headset = CallHeadsetProbe.connected(context)
        setRoute(headset ?: if (video) AudioRouteType.speaker else AudioRouteType.earpiece)
    }

    private fun startCamera(): VideoTrack? {
        localVideo?.let { track ->
            capturer?.let { runCatching { it.startCapture(640, 480, 24) } }
            track.setEnabled(true)
            return track
        }
        val made = factory ?: return null
        val enumerator = Camera2Enumerator(context)
        val names = enumerator.deviceNames.sortedByDescending { enumerator.isFrontFacing(it) }
        val cam = names.firstNotNullOfOrNull { name ->
            enumerator.createCapturer(name, null)?.also { frontCamera = enumerator.isFrontFacing(name) }
        } ?: return null
        val helper = SurfaceTextureHelper.create("chaty_group_capture", eglContext)
        val source = made.createVideoSource(false)
        cam.initialize(helper, context, source.capturerObserver)
        // A mesh sends one copy per person, so the camera stays at a size every phone can send several times.
        cam.startCapture(640, 480, 24)
        capturer = cam
        textureHelper = helper
        videoSource = source
        val track = made.createVideoTrack("chaty_group_video", source)
        localVideo = track
        return track
    }

    // --- peers -------------------------------------------------------------------------------------------------

    val peerIds: Set<String> get() = peers.keys.toSet()

    fun remoteVideo(peerId: String): VideoTrack? = peers[peerId]?.remoteVideo

    /** Starts a connection to [peerId]. When [iOffer] is false this phone waits for that person's offer. */
    fun connect(peerId: String, iOffer: Boolean) {
        if (closed || peers.containsKey(peerId)) return
        val peer = Peer(peerId, iOffer)
        peers[peerId] = peer
        events.onLink(peerId, GroupPeerLink.connecting)
        scope.launch {
            val pc = runCatching { createPeer(peer) }.getOrNull()
            peer.pc = pc
            peer.ready.complete(pc)
            if (pc == null) { events.onLink(peerId, GroupPeerLink.failed); return@launch }
            if (iOffer) peer.lock.withLock { runCatching { offer(peer, restart = false) } }
        }
    }

    fun drop(peerId: String) {
        val peer = peers.remove(peerId) ?: return
        peer.closed = true
        scope.launch {
            val pc = withTimeoutOrNull(5_000) { peer.ready.await() }
            runCatching { pc?.close() }
            runCatching { pc?.dispose() }
            sessions.close(pairId(peerId))
            events.onVideoChanged()
        }
    }

    private fun pairId(peerId: String): String {
        val (low, high) = listOf(myId, peerId).sorted()
        return "gc.$callId.$low.$high"
    }

    private suspend fun createPeer(peer: Peer): PeerConnection? {
        val made = factory ?: return null
        val servers = mutableListOf<Map<String, Any?>>()
        runCatching { sessions.open(pairId(peer.id), peer.id, GroupMeshPlan.relayIsCaller(myId, peer.id)) }.getOrNull()?.let(servers::add)
        servers += runCatching { iceServers() }.getOrDefault(emptyList())
        val config = PeerConnection.RTCConfiguration(parseIceServers(servers)).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        val pc = made.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate?) {
                val c = candidate ?: return
                if (peer.closed) return
                events.sendSignal(peer.id, JSONObject().put("signal_type", "ice").put("candidate", c.sdp)
                    .put("sdpMid", c.sdpMid).put("sdpMLineIndex", c.sdpMLineIndex))
            }
            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                if (peer.closed) return
                when (newState) {
                    PeerConnection.PeerConnectionState.CONNECTED -> { peer.restarts = 0; events.onLink(peer.id, GroupPeerLink.connected); applyBitrates() }
                    PeerConnection.PeerConnectionState.DISCONNECTED -> events.onLink(peer.id, GroupPeerLink.reconnecting)
                    PeerConnection.PeerConnectionState.FAILED -> recover(peer)
                    else -> {}
                }
            }
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) { peer.remoteVideo = track; events.onVideoChanged() }
                if (track is AudioTrack) track.setEnabled(true)
            }
            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {}
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {}
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: org.webrtc.DataChannel?) {}
            override fun onRenegotiationNeeded() {}
        }) ?: return null
        val streamIds = listOf("chaty_group_$myId")
        localAudio?.let { pc.addTrack(it, streamIds) }
        val lane = pc.addTransceiver(MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV, streamIds))
        localVideo?.let { lane.sender.setTrack(it, false) }
        return pc
    }

    private fun recover(peer: Peer) {
        events.onLink(peer.id, GroupPeerLink.reconnecting)
        if (peer.restarts >= 3) { events.onLink(peer.id, GroupPeerLink.failed); return }
        peer.restarts++
        scope.launch {
            delay(600)
            if (peer.closed || closed) return@launch
            // Only the pair's offerer offers; the other side asks it to.
            if (peer.iOffer) peer.lock.withLock { runCatching { offer(peer, restart = true) } }
            else events.sendSignal(peer.id, JSONObject().put("signal_type", "restart"))
        }
    }

    private suspend fun offer(peer: Peer, restart: Boolean) {
        val pc = peer.pc ?: return
        if (restart) runCatching { pc.restartIce() }
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
        }
        val description = createSdp(pc, constraints, offer = true)
        setLocal(pc, description)
        val sdp = gathered(pc, description.description)
        events.sendSignal(peer.id, JSONObject().put("signal_type", "offer").put("sdp", sdp).put("restart", restart))
    }

    /** One call message from another person in the call. */
    suspend fun onSignal(from: String, data: JSONObject) {
        if (closed) return
        val type = data.optString("signal_type")
        var peer = peers[from]
        if (peer == null) {
            // Their offer reached this phone before the roster did: they joined later, so they offer.
            if (type != "offer") return
            connect(from, iOffer = false)
            peer = peers[from] ?: return
        }
        val pc = withTimeoutOrNull(15_000) { peer.ready.await() } ?: return
        peer.lock.withLock {
            when (type) {
                "offer" -> {
                    setRemote(pc, SessionDescription(SessionDescription.Type.OFFER, data.optString("sdp")))
                    peer.remoteSet = true
                    flushCandidates(peer, pc)
                    val answer = createSdp(pc, MediaConstraints(), offer = false)
                    setLocal(pc, answer)
                    events.sendSignal(from, JSONObject().put("signal_type", "answer").put("sdp", gathered(pc, answer.description)))
                }
                "answer" -> {
                    if (pc.signalingState() != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) return@withLock
                    setRemote(pc, SessionDescription(SessionDescription.Type.ANSWER, data.optString("sdp")))
                    peer.remoteSet = true
                    flushCandidates(peer, pc)
                }
                "ice" -> {
                    val candidate = IceCandidate(data.optString("sdpMid").takeIf { it.isNotBlank() && it != "null" },
                        data.optInt("sdpMLineIndex"), data.optString("candidate"))
                    if (candidate.sdp.isBlank()) return@withLock
                    if (peer.remoteSet) pc.addIceCandidate(candidate) else peer.waitingCandidates.add(candidate)
                }
                "restart" -> { if (peer.iOffer) runCatching { offer(peer, restart = true) } }
                else -> {}
            }
            Unit
        }
    }

    private fun flushCandidates(peer: Peer, pc: PeerConnection) {
        peer.waitingCandidates.forEach { pc.addIceCandidate(it) }
        peer.waitingCandidates.clear()
    }

    // --- controls ----------------------------------------------------------------------------------------------

    fun setMuted(value: Boolean) { muted = value; applyMicrophone() }

    private fun applyMicrophone() { localAudio?.setEnabled(!muted && mayPlay) }

    /** Camera on or off. Turning it on may ask for the camera permission. Returns whether it is on now. */
    suspend fun setCamera(on: Boolean): Boolean {
        if (!on) {
            capturer?.let { runCatching { it.stopCapture() } }
            localVideo?.setEnabled(false)
            return false
        }
        CallPermissionGate.ensure(context, true)
        // The call service must also cover the camera before it is used.
        CallForegroundService.ensureCallMediaForeground(context, true) { !closed }?.let { upgraded ->
            val old = lease
            lease = upgraded
            upgraded.onLoss { if (!closed) events.onForegroundLost() }
            runCatching { old?.close() }
        }
        val track = startCamera() ?: return false
        peers.values.forEach { peer ->
            val pc = peer.pc ?: return@forEach
            pc.transceivers.firstOrNull { it.mediaType == MediaStreamTrack.MediaType.MEDIA_TYPE_VIDEO }?.sender?.setTrack(track, false)
        }
        applyBitrates()
        return true
    }

    fun switchCamera() {
        capturer?.switchCamera(object : CameraVideoCapturer.CameraSwitchHandler {
            override fun onCameraSwitchDone(isFrontCamera: Boolean) { frontCamera = isFrontCamera; events.onVideoChanged() }
            override fun onCameraSwitchError(error: String?) {}
        })
    }

    /** Keeps each video copy small enough that the phone can send one to everyone. */
    private fun applyBitrates() {
        val count = peers.size.coerceAtLeast(1)
        val videoBps = (1_200_000 / count).coerceIn(250_000, 900_000)
        peers.values.forEach { peer ->
            peer.pc?.senders?.forEach { sender ->
                if (sender.track()?.kind() != "video") return@forEach
                runCatching {
                    val parameters = sender.parameters
                    parameters.encodings.forEach { it.maxBitrateBps = videoBps; it.maxFramerate = 24 }
                    sender.setParameters(parameters)
                }
            }
        }
    }

    @Volatile var route: AudioRouteType = AudioRouteType.earpiece
        private set

    fun setRoute(next: AudioRouteType) {
        route = next
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val wanted = when (next) {
                    AudioRouteType.speaker -> listOf(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
                    AudioRouteType.bluetooth -> listOf(AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLE_HEADSET)
                    AudioRouteType.wiredHeadset -> listOf(AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET)
                    AudioRouteType.earpiece -> listOf(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE)
                }
                val device = audioManager.availableCommunicationDevices.firstOrNull { it.type in wanted }
                if (device != null) audioManager.setCommunicationDevice(device) else audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                when (next) {
                    AudioRouteType.bluetooth -> { audioManager.isSpeakerphoneOn = false; audioManager.startBluetoothSco(); audioManager.isBluetoothScoOn = true }
                    AudioRouteType.speaker -> { audioManager.stopBluetoothSco(); audioManager.isBluetoothScoOn = false; audioManager.isSpeakerphoneOn = true }
                    else -> { audioManager.stopBluetoothSco(); audioManager.isBluetoothScoOn = false; audioManager.isSpeakerphoneOn = false }
                }
            }
        }
    }

    // --- renderers ---------------------------------------------------------------------------------------------

    fun attach(renderer: SurfaceViewRenderer, track: VideoTrack?, mirror: Boolean) {
        runCatching { renderer.init(eglContext, null) }
        renderer.setMirror(mirror)
        renderer.setEnableHardwareScaler(true)
        runCatching { track?.addSink(renderer) }
    }

    fun detach(renderer: SurfaceViewRenderer, track: VideoTrack?) {
        runCatching { track?.removeSink(renderer) }
        runCatching { renderer.release() }
    }

    // --- teardown ----------------------------------------------------------------------------------------------

    fun close() {
        if (closed) return
        closed = true
        holdsMedia = false
        peers.keys.toList().forEach { id ->
            val peer = peers.remove(id) ?: return@forEach
            peer.closed = true
            runCatching { peer.pc?.close() }
            runCatching { peer.pc?.dispose() }
            sessions.close(pairId(id))
        }
        runCatching { capturer?.stopCapture() }
        runCatching { capturer?.dispose() }
        runCatching { localVideo?.dispose() }
        runCatching { videoSource?.dispose() }
        runCatching { textureHelper?.dispose() }
        runCatching { localAudio?.dispose() }
        runCatching { audioSource?.dispose() }
        runCatching { factory?.dispose() }
        capturer = null; localVideo = null; videoSource = null; textureHelper = null; localAudio = null; audioSource = null; factory = null
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) audioManager.clearCommunicationDevice()
            else {
                @Suppress("DEPRECATION")
                audioManager.stopBluetoothSco()
                @Suppress("DEPRECATION")
                audioManager.isSpeakerphoneOn = false
            }
        }
        runCatching { audioManager.mode = previousAudioMode }
        runCatching { focus?.close() }
        focus = null
        runCatching { lease?.close() }
        lease = null
        synchronized(this) { runCatching { egl?.release() }; egl = null }
        scope.cancel()
    }

    // --- WebRTC helpers ----------------------------------------------------------------------------------------

    private suspend fun createSdp(pc: PeerConnection, constraints: MediaConstraints, offer: Boolean): SessionDescription =
        awaitCallNativeCallback { complete ->
            val observer = object : SdpObserver {
                override fun onCreateSuccess(description: SessionDescription?) {
                    complete(if (description == null) Result.failure(IllegalStateException("No description."))
                        else Result.success(SessionDescription(description.type, OpusResilience.apply(description.description))))
                }
                override fun onCreateFailure(error: String?) { complete(Result.failure(IllegalStateException("Description failed."))) }
                override fun onSetSuccess() {}
                override fun onSetFailure(error: String?) {}
            }
            if (offer) pc.createOffer(observer, constraints) else pc.createAnswer(observer, constraints)
        }

    private suspend fun setLocal(pc: PeerConnection, description: SessionDescription) =
        awaitCallNativeCallback<Unit> { complete ->
            pc.setLocalDescription(object : SdpObserver {
                override fun onSetSuccess() { complete(Result.success(Unit)) }
                override fun onSetFailure(error: String?) { complete(Result.failure(IllegalStateException("Local description failed."))) }
                override fun onCreateSuccess(description: SessionDescription?) {}
                override fun onCreateFailure(error: String?) {}
            }, description)
        }

    private suspend fun setRemote(pc: PeerConnection, description: SessionDescription) =
        awaitCallNativeCallback<Unit> { complete ->
            pc.setRemoteDescription(object : SdpObserver {
                override fun onSetSuccess() { complete(Result.success(Unit)) }
                override fun onSetFailure(error: String?) { complete(Result.failure(IllegalStateException("Remote description failed."))) }
                override fun onCreateSuccess(description: SessionDescription?) {}
                override fun onCreateFailure(error: String?) {}
            }, description)
        }

    /** Waits briefly for addresses (the relay's first) so one message is enough, as one-to-one calls do. */
    private suspend fun gathered(pc: PeerConnection, fallback: String): String {
        val started = android.os.SystemClock.elapsedRealtime()
        var latest = fallback
        while (true) {
            latest = runCatching { pc.localDescription?.description }.getOrNull()?.takeIf { it.isNotEmpty() } ?: latest
            val waited = android.os.SystemClock.elapsedRealtime() - started
            val done = runCatching { pc.iceGatheringState() == PeerConnection.IceGatheringState.COMPLETE }.getOrDefault(false)
            if (done || latest.contains(" typ relay") || (waited >= 900 && latest.contains(" typ srflx")) || waited >= 2200) return latest
            delay(100)
        }
    }

    private fun parseIceServers(raw: List<Map<String, Any?>>): List<PeerConnection.IceServer> = raw.mapNotNull { entry ->
        val urls = when (val value = entry["urls"]) {
            is List<*> -> value.mapNotNull { it?.toString() }
            is String -> listOf(value)
            else -> emptyList()
        }
        if (urls.isEmpty()) return@mapNotNull null
        val builder = PeerConnection.IceServer.builder(urls)
        val user = entry["username"]?.toString()
        val credential = entry["credential"]?.toString()
        if (user != null && credential != null) { builder.setUsername(user); builder.setPassword(credential) }
        builder.createIceServer()
    }

    companion object {
        /** True while a group call holds the call service, so one-to-one bookkeeping leaves the service running. */
        @Volatile var holdsMedia: Boolean = false
            internal set
    }
}
