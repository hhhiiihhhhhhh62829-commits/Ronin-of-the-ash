package com.example.game.multiplayer

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import org.webrtc.DataChannel
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.random.Random

data class MultiplayerSessionUiState(
    val connectionState: MultiplayerConnectionState = MultiplayerConnectionState.IDLE,
    val roomCode: String = "",
    val isHost: Boolean = false,
    val mode: MultiplayerMode = MultiplayerMode.HONOR_DUEL_1V1,
    val coopBossChapter: Int = 1,
    val statusMessage: String = "",
    val remotePlayerName: String = "Friend Ronin",
    val remoteLoadout: PlayerLoadoutPacket? = null
) {
    val shareLink: String
        get() = if (roomCode.isNotBlank()) {
            "roninoftheash://join/$roomCode?mode=${mode.name}&ch=$coopBossChapter"
        } else ""
}

/**
 * WebRTC + PeerJS signaling manager configured with Google STUN servers for
 * reliable cross-network (Wi-Fi & mobile data) P2P combat DataChannels.
 */
class WebRtcPeerManager(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val httpClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val _sessionState = MutableStateFlow(MultiplayerSessionUiState())
    val sessionState: StateFlow<MultiplayerSessionUiState> = _sessionState.asStateFlow()

    private val _incomingEvents = MutableSharedFlow<NetCombatEvent>(extraBufferCapacity = 64)
    val incomingEvents: SharedFlow<NetCombatEvent> = _incomingEvents.asSharedFlow()

    @Volatile var latestRemotePlayer: PlayerNetSnapshot? = null
        private set
    @Volatile var latestRemoteBoss: BossNetSnapshot? = null
        private set
    @Volatile var hasFreshRemoteSnapshot = false

    private var peerFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var stateChannel: DataChannel? = null
    private var eventChannel: DataChannel? = null
    private var signalingSocket: WebSocket? = null
    private var heartbeatJob: Job? = null

    private var myPeerId: String = ""
    private var targetPeerId: String = ""
    private var pendingLocalLoadout: PlayerLoadoutPacket? = null
    private val pendingIceCandidates = mutableListOf<IceCandidate>()
    private var remoteDescriptionSet = false

    private val stunIceServers = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun1.l.google.com:19302").createIceServer(),
        PeerConnection.IceServer.builder("stun:stun2.l.google.com:19302").createIceServer()
    )

    companion object {
        private const val TAG = "WebRtcPeerManager"
        private const val PEERJS_HOST = "0.peerjs.com"
        private const val PEER_PREFIX = "ronin-ash-"
        private const val ROOM_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

        fun generateRoomCode(): String = buildString(4) {
            repeat(4) { append(ROOM_CHARS[Random.nextInt(ROOM_CHARS.length)]) }
        }
    }

    private fun ensureFactory() {
        if (peerFactory != null) return
        val initOptions = PeerConnectionFactory.InitializationOptions.builder(appContext)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(initOptions)
        peerFactory = PeerConnectionFactory.builder().createPeerConnectionFactory()
    }

    fun hostRoom(
        mode: MultiplayerMode,
        coopChapter: Int,
        localLoadout: PlayerLoadoutPacket,
        preferredCode: String = generateRoomCode()
    ) {
        disconnect()
        val code = preferredCode.uppercase().filter { it.isLetterOrDigit() }.take(4)
            .padEnd(4, '7')
        pendingLocalLoadout = localLoadout
        myPeerId = "$PEER_PREFIX$code"
        targetPeerId = ""
        _sessionState.value = MultiplayerSessionUiState(
            connectionState = MultiplayerConnectionState.CREATING_ROOM,
            roomCode = code,
            isHost = true,
            mode = mode,
            coopBossChapter = coopChapter.coerceIn(1, 4),
            statusMessage = "Opening PeerJS relay & STUN tunnel..."
        )
        openPeerJsSocket(isHost = true, roomCode = code)
    }

    fun joinRoom(
        roomCodeInput: String,
        localLoadout: PlayerLoadoutPacket
    ) {
        val code = roomCodeInput.trim().uppercase().filter { it.isLetterOrDigit() }
        if (code.length != 4) {
            _sessionState.value = _sessionState.value.copy(
                connectionState = MultiplayerConnectionState.ERROR,
                statusMessage = "Enter a valid 4-character Room Code."
            )
            return
        }
        disconnect()
        pendingLocalLoadout = localLoadout
        val guestSuffix = UUID.randomUUID().toString().replace("-", "").take(8)
        myPeerId = "${PEER_PREFIX}guest-$guestSuffix"
        targetPeerId = "$PEER_PREFIX$code"
        _sessionState.value = MultiplayerSessionUiState(
            connectionState = MultiplayerConnectionState.JOINING_ROOM,
            roomCode = code,
            isHost = false,
            statusMessage = "Connecting to Room $code via PeerJS & Google STUN..."
        )
        openPeerJsSocket(isHost = false, roomCode = code)
    }

    private fun openPeerJsSocket(isHost: Boolean, roomCode: String) {
        val token = UUID.randomUUID().toString().replace("-", "").take(10)
        val url = "wss://$PEERJS_HOST/peerjs?key=peerjs&id=$myPeerId&token=$token&version=1.5.4"
        val req = Request.Builder().url(url).build()

        signalingSocket = httpClient.newWebSocket(req, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                heartbeatJob?.cancel()
                heartbeatJob = scope.launch {
                    while (true) {
                        delay(15_000)
                        signalingSocket?.send("""{"type":"HEARTBEAT"}""")
                    }
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleSignalingMessage(text, isHost, roomCode)
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "PeerJS socket error: ${t.message}")
                if (_sessionState.value.connectionState != MultiplayerConnectionState.CONNECTED) {
                    _sessionState.value = _sessionState.value.copy(
                        connectionState = MultiplayerConnectionState.ERROR,
                        statusMessage = "Network signaling failed: ${t.message ?: "Check connection"}"
                    )
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                heartbeatJob?.cancel()
            }
        })
    }

    private fun handleSignalingMessage(raw: String, isHost: Boolean, roomCode: String) {
        try {
            val json = JSONObject(raw)
            when (json.optString("type")) {
                "OPEN" -> {
                    if (isHost) {
                        _sessionState.value = _sessionState.value.copy(
                            connectionState = MultiplayerConnectionState.WAITING_FOR_FRIEND,
                            statusMessage = "Room $roomCode live — share code or invite link!"
                        )
                    } else {
                        scope.launch { createOfferToHost() }
                    }
                }
                "ID-TAKEN" -> {
                    if (isHost) {
                        val freshCode = generateRoomCode()
                        myPeerId = "$PEER_PREFIX$freshCode"
                        _sessionState.value = _sessionState.value.copy(roomCode = freshCode)
                        signalingSocket?.close(1000, "Retry code")
                        openPeerJsSocket(isHost = true, roomCode = freshCode)
                    }
                }
                "PEER-UNAVAILABLE" -> {
                    _sessionState.value = _sessionState.value.copy(
                        connectionState = MultiplayerConnectionState.ERROR,
                        statusMessage = "Room $roomCode not found. Confirm host is waiting in lobby."
                    )
                }
                "OFFER" -> {
                    val src = json.optString("src")
                    val payload = json.optJSONObject("payload") ?: return
                    val sdpObj = payload.optJSONObject("sdp") ?: return
                    val sdpStr = sdpObj.optString("sdp")
                    if (src.isNotBlank() && sdpStr.isNotBlank()) {
                        targetPeerId = src
                        scope.launch { handleRemoteOffer(sdpStr) }
                    }
                }
                "ANSWER" -> {
                    val payload = json.optJSONObject("payload") ?: return
                    val sdpObj = payload.optJSONObject("sdp") ?: return
                    val sdpStr = sdpObj.optString("sdp")
                    if (sdpStr.isNotBlank()) {
                        scope.launch { handleRemoteAnswer(sdpStr) }
                    }
                }
                "CANDIDATE" -> {
                    val payload = json.optJSONObject("payload") ?: return
                    val candObj = payload.optJSONObject("candidate") ?: return
                    val candidate = IceCandidate(
                        candObj.optString("sdpMid"),
                        candObj.optInt("sdpMLineIndex", 0),
                        candObj.optString("candidate")
                    )
                    val pc = peerConnection
                    if (pc != null && remoteDescriptionSet) {
                        pc.addIceCandidate(candidate)
                    } else {
                        synchronized(pendingIceCandidates) {
                            pendingIceCandidates.add(candidate)
                        }
                    }
                }
                "LEAVE" -> {
                    _sessionState.value = _sessionState.value.copy(
                        connectionState = MultiplayerConnectionState.DISCONNECTED,
                        statusMessage = "Your friend left the arena."
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Malformed signaling packet: ${e.message}")
        }
    }

    private fun createPeerConnection(): PeerConnection? {
        ensureFactory()
        remoteDescriptionSet = false
        synchronized(pendingIceCandidates) { pendingIceCandidates.clear() }

        val config = PeerConnection.RTCConfiguration(stunIceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }

        val pc = peerFactory?.createPeerConnection(config, object : PeerConnection.Observer {
            override fun onIceCandidate(candidate: IceCandidate) {
                val payload = JSONObject().apply {
                    put("type", "data")
                    put("connectionId", "ronin_dc")
                    put("candidate", JSONObject().apply {
                        put("candidate", candidate.sdp)
                        put("sdpMid", candidate.sdpMid)
                        put("sdpMLineIndex", candidate.sdpMLineIndex)
                    })
                }
                sendSignaling("CANDIDATE", targetPeerId, payload)
            }

            override fun onDataChannel(dc: DataChannel) {
                attachDataChannel(dc)
            }

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState) {
                Log.d(TAG, "ICE state -> $state")
                when (state) {
                    PeerConnection.IceConnectionState.DISCONNECTED,
                    PeerConnection.IceConnectionState.FAILED,
                    PeerConnection.IceConnectionState.CLOSED -> {
                        if (_sessionState.value.connectionState == MultiplayerConnectionState.CONNECTED) {
                            _sessionState.value = _sessionState.value.copy(
                                connectionState = MultiplayerConnectionState.DISCONNECTED,
                                statusMessage = "Connection lost."
                            )
                        }
                    }
                    else -> {}
                }
            }

            override fun onSignalingChange(s: PeerConnection.SignalingState) {}
            override fun onIceConnectionReceivingChange(b: Boolean) {}
            override fun onIceGatheringChange(g: PeerConnection.IceGatheringState) {}
            override fun onIceCandidatesRemoved(c: Array<out IceCandidate>) {}
            override fun onAddStream(stream: MediaStream) {}
            override fun onRemoveStream(stream: MediaStream) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver, mediaStreams: Array<out MediaStream>) {}
        })
        peerConnection = pc
        return pc
    }

    private fun createOfferToHost() {
        val pc = createPeerConnection() ?: return

        val stateInit = DataChannel.Init().apply {
            ordered = false
            maxRetransmits = 0
        }
        val eventInit = DataChannel.Init().apply {
            ordered = true
        }
        stateChannel = pc.createDataChannel("ronin-state", stateInit)?.also { attachDataChannel(it) }
        eventChannel = pc.createDataChannel("ronin-events", eventInit)?.also { attachDataChannel(it) }

        pc.createOffer(object : SimpleSdpObserver() {
            override fun onCreateSuccess(sdp: SessionDescription) {
                pc.setLocalDescription(SimpleSdpObserver(), sdp)
                val payload = JSONObject().apply {
                    put("type", "data")
                    put("connectionId", "ronin_dc")
                    put("serialization", "json")
                    put("reliable", false)
                    put("sdp", JSONObject().apply {
                        put("type", "offer")
                        put("sdp", sdp.description)
                    })
                }
                sendSignaling("OFFER", targetPeerId, payload)
            }
        }, MediaConstraints())
    }

    private fun handleRemoteOffer(remoteSdp: String) {
        val pc = createPeerConnection() ?: return
        val desc = SessionDescription(SessionDescription.Type.OFFER, remoteSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushIceCandidates(pc)
                pc.createAnswer(object : SimpleSdpObserver() {
                    override fun onCreateSuccess(answer: SessionDescription) {
                        pc.setLocalDescription(SimpleSdpObserver(), answer)
                        val payload = JSONObject().apply {
                            put("type", "data")
                            put("connectionId", "ronin_dc")
                            put("sdp", JSONObject().apply {
                                put("type", "answer")
                                put("sdp", answer.description)
                            })
                        }
                        sendSignaling("ANSWER", targetPeerId, payload)
                    }
                }, MediaConstraints())
            }
        }, desc)
    }

    private fun handleRemoteAnswer(remoteSdp: String) {
        val pc = peerConnection ?: return
        val desc = SessionDescription(SessionDescription.Type.ANSWER, remoteSdp)
        pc.setRemoteDescription(object : SimpleSdpObserver() {
            override fun onSetSuccess() {
                remoteDescriptionSet = true
                flushIceCandidates(pc)
            }
        }, desc)
    }

    private fun flushIceCandidates(pc: PeerConnection) {
        synchronized(pendingIceCandidates) {
            for (c in pendingIceCandidates) {
                pc.addIceCandidate(c)
            }
            pendingIceCandidates.clear()
        }
    }

    private fun attachDataChannel(dc: DataChannel) {
        if (dc.label() == "ronin-state") stateChannel = dc
        if (dc.label() == "ronin-events") eventChannel = dc

        dc.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(prev: Long) {}
            override fun onStateChange() {
                if (dc.state() == DataChannel.State.OPEN) {
                    val bothOrEventOpen = eventChannel?.state() == DataChannel.State.OPEN
                    if (bothOrEventOpen || dc.label() == "ronin-events") {
                        _sessionState.value = _sessionState.value.copy(
                            connectionState = MultiplayerConnectionState.CONNECTED,
                            statusMessage = "WebRTC P2P Connected — Syncing loadouts..."
                        )
                        pendingLocalLoadout?.let { sendEvent(NetCombatEvent.Loadout(it)) }
                    }
                }
            }

            override fun onMessage(buffer: DataChannel.Buffer) {
                val bytes = ByteArray(buffer.data.remaining())
                buffer.data.get(bytes)
                val msg = String(bytes, StandardCharsets.UTF_8)
                if (dc.label() == "ronin-state" || msg.startsWith("S|")) {
                    NetSyncCodec.decodeStateFrame(msg)?.let { (p, b) ->
                        latestRemotePlayer = p
                        if (b != null) latestRemoteBoss = b
                        hasFreshRemoteSnapshot = true
                    }
                } else {
                    NetSyncCodec.decodeEvent(msg)?.let { ev ->
                        if (ev is NetCombatEvent.Loadout) {
                            val cur = _sessionState.value
                            _sessionState.value = cur.copy(
                                remotePlayerName = ev.packet.playerName,
                                remoteLoadout = ev.packet,
                                mode = if (!cur.isHost) ev.packet.mode else cur.mode,
                                coopBossChapter = if (!cur.isHost) ev.packet.coopChapter else cur.coopBossChapter,
                                statusMessage = "Duel Ready with ${ev.packet.playerName}!"
                            )
                        }
                        _incomingEvents.tryEmit(ev)
                    }
                }
            }
        })
    }

    private fun sendSignaling(type: String, dst: String, payload: JSONObject) {
        if (dst.isBlank()) return
        val msg = JSONObject().apply {
            put("type", type)
            put("dst", dst)
            put("src", myPeerId)
            put("payload", payload)
        }.toString()
        signalingSocket?.send(msg)
    }

    fun sendStateFrame(player: PlayerNetSnapshot, boss: BossNetSnapshot?) {
        val dc = stateChannel ?: return
        if (dc.state() != DataChannel.State.OPEN) return
        val encoded = NetSyncCodec.encodeStateFrame(player, boss)
        val buf = ByteBuffer.wrap(encoded.toByteArray(StandardCharsets.UTF_8))
        dc.send(DataChannel.Buffer(buf, false))
    }

    fun sendEvent(event: NetCombatEvent) {
        val dc = eventChannel ?: return
        if (dc.state() != DataChannel.State.OPEN) return
        val encoded = NetSyncCodec.encodeEvent(event)
        val buf = ByteBuffer.wrap(encoded.toByteArray(StandardCharsets.UTF_8))
        dc.send(DataChannel.Buffer(buf, false))
    }

    fun disconnect() {
        heartbeatJob?.cancel()
        heartbeatJob = null
        try {
            stateChannel?.close()
            eventChannel?.close()
            peerConnection?.close()
            peerConnection?.dispose()
            signalingSocket?.close(1000, "Disconnect")
        } catch (_: Exception) {
        }
        stateChannel = null
        eventChannel = null
        peerConnection = null
        signalingSocket = null
        latestRemotePlayer = null
        latestRemoteBoss = null
        hasFreshRemoteSnapshot = false
        remoteDescriptionSet = false
        _sessionState.value = MultiplayerSessionUiState()
    }

    private open class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(sdp: SessionDescription) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(err: String?) {
            Log.w("WebRtcSdp", "Create failure: $err")
        }
        override fun onSetFailure(err: String?) {
            Log.w("WebRtcSdp", "Set failure: $err")
        }
    }
}
