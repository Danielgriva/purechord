package com.purechord.app.signaling

import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.PeerConnection
import java.util.UUID
import java.util.concurrent.TimeUnit

data class IceConfigResult(
    val iceServers: List<PeerConnection.IceServer>,
    val turnEnabled: Boolean,
)

sealed interface SignalingEvent {
    data class Welcome(
        val peerId: String,
        val polite: Boolean,
        val roomOccupancy: Int,
        val peerPresent: Boolean,
        val remoteName: String?,
    ) : SignalingEvent

    data class PeerJoined(
        val peerId: String,
        val name: String,
        val shouldInitiate: Boolean,
    ) : SignalingEvent

    data class PeerLeft(val peerId: String, val name: String) : SignalingEvent

    data class RemoteDescription(val type: String, val sdp: String) : SignalingEvent

    data class RemoteCandidate(
        val candidate: String,
        val sdpMid: String?,
        val sdpMLineIndex: Int,
    ) : SignalingEvent

    data class RemoteMediaState(
        val micMuted: Boolean?,
        val videoEnabled: Boolean?,
    ) : SignalingEvent

    data class RoomFull(val message: String) : SignalingEvent
    data class SocketState(val connected: Boolean, val reconnecting: Boolean) : SignalingEvent
    data class Error(val message: String) : SignalingEvent
}

class SignalingClient(
    private val baseUrl: String,
    private val scope: CoroutineScope,
    private val onEvent: (SignalingEvent) -> Unit,
) {
    private val restClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .writeTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()

    private val wsClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .pingInterval(20, TimeUnit.SECONDS)
        .build()

    private val peerId: String = UUID.randomUUID().toString()
    private var webSocket: WebSocket? = null
    private var pingJob: Job? = null
    private var reconnectJob: Job? = null

    @Volatile
    private var intentionallyClosed = false

    private var currentRoomHash: String = ""
    private var currentDisplayName: String = "Musician"
    private var reconnectAttempt = 0

    suspend fun fetchIceServers(roomHash: String): IceConfigResult = withContext(Dispatchers.IO) {
        val fallback = listOf(
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:3478").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.cloudflare.com:443").createIceServer(),
            PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer(),
        )
        try {
            val payload = JSONObject().put("roomHash", roomHash).toString()
            val req = Request.Builder()
                .url("$baseUrl/api/ice-servers")
                .post(payload.toRequestBody("application/json".toMediaType()))
                .build()

            restClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return@withContext IceConfigResult(fallback, false)
                }
                val raw = res.body?.string() ?: return@withContext IceConfigResult(fallback, false)
                val json = JSONObject(raw)
                val turnEnabled = json.optBoolean("turnEnabled", false)
                val arr = json.optJSONArray("iceServers") ?: return@withContext IceConfigResult(fallback, false)
                val parsed = parseIceServers(arr)
                if (parsed.isEmpty()) {
                    IceConfigResult(fallback, false)
                } else {
                    IceConfigResult(parsed, turnEnabled)
                }
            }
        } catch (_: Throwable) {
            IceConfigResult(fallback, false)
        }
    }

    private fun parseIceServers(array: JSONArray): List<PeerConnection.IceServer> {
        val out = mutableListOf<PeerConnection.IceServer>()
        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i) ?: continue
            val urls = mutableListOf<String>()
            val urlsField = entry.opt("urls")
            when (urlsField) {
                is String -> urls.add(urlsField)
                is JSONArray -> {
                    for (j in 0 until urlsField.length()) {
                        urlsField.optString(j).takeIf { it.isNotBlank() }?.let { urls.add(it) }
                    }
                }
            }
            if (urls.isEmpty()) continue
            val builder = PeerConnection.IceServer.builder(urls)
            entry.optString("username").takeIf { it.isNotBlank() }?.let { builder.setUsername(it) }
            entry.optString("credential").takeIf { it.isNotBlank() }?.let { builder.setPassword(it) }
            out.add(builder.createIceServer())
        }
        return out
    }

    fun connect(roomHash: String, displayName: String) {
        intentionallyClosed = false
        currentRoomHash = roomHash
        currentDisplayName = displayName.ifBlank { "Musician" }
        reconnectAttempt = 0
        openSocket()
    }

    private fun openSocket() {
        reconnectJob?.cancel()
        pingJob?.cancel()
        webSocket?.close(1000, "Reopening")

        val wsBase = baseUrl
            .replaceFirst("https://", "wss://")
            .replaceFirst("http://", "ws://")
        val encodedName = Uri.encode(currentDisplayName)
        val url = "$wsBase/ws/room/$currentRoomHash?peerId=$peerId&name=$encodedName"

        val request = Request.Builder().url(url).build()
        webSocket = wsClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempt = 0
                onEvent(SignalingEvent.SocketState(connected = true, reconnecting = false))
                startHeartbeat(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text == "pong") return
                handleMessage(text)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                pingJob?.cancel()
                if (!intentionallyClosed && code != 4003) {
                    scheduleReconnect()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                pingJob?.cancel()
                if (!intentionallyClosed) {
                    scheduleReconnect()
                }
            }
        })
    }

    private fun startHeartbeat(socket: WebSocket) {
        pingJob?.cancel()
        pingJob = scope.launch(Dispatchers.IO) {
            while (isActive && !intentionallyClosed) {
                delay(20_000)
                socket.send("ping")
            }
        }
    }

    private fun scheduleReconnect() {
        reconnectJob?.cancel()
        reconnectAttempt = (reconnectAttempt + 1).coerceAtMost(6)
        val delayMs = (1000L * (1 shl (reconnectAttempt - 1))).coerceAtMost(15_000L)
        onEvent(SignalingEvent.SocketState(connected = false, reconnecting = true))
        reconnectJob = scope.launch(Dispatchers.IO) {
            delay(delayMs)
            if (!intentionallyClosed) {
                openSocket()
            }
        }
    }

    private fun handleMessage(raw: String) {
        try {
            val msg = JSONObject(raw)
            when (msg.optString("type")) {
                "welcome" -> {
                    val remoteName = msg.optString("remoteName").takeIf {
                        it.isNotBlank() && it != "null"
                    }
                    onEvent(
                        SignalingEvent.Welcome(
                            peerId = msg.optString("peerId"),
                            polite = msg.optBoolean("polite", false),
                            roomOccupancy = msg.optInt("roomOccupancy", 1),
                            peerPresent = msg.optBoolean("peerPresent", false),
                            remoteName = remoteName,
                        )
                    )
                }

                "peer-joined" -> {
                    onEvent(
                        SignalingEvent.PeerJoined(
                            peerId = msg.optString("peerId"),
                            name = msg.optString("name", "Partner"),
                            shouldInitiate = msg.optBoolean("shouldInitiate", false),
                        )
                    )
                }

                "peer-left" -> {
                    onEvent(
                        SignalingEvent.PeerLeft(
                            peerId = msg.optString("peerId"),
                            name = msg.optString("name", "Partner"),
                        )
                    )
                }

                "room-full" -> {
                    intentionallyClosed = true
                    onEvent(
                        SignalingEvent.RoomFull(
                            msg.optString("message", "This private studio already has 2 people connected.")
                        )
                    )
                }

                "error" -> {
                    onEvent(SignalingEvent.Error(msg.optString("message", "Signaling error")))
                }

                "signal" -> {
                    val payload = msg.optJSONObject("payload") ?: return
                    when (payload.optString("kind")) {
                        "description" -> {
                            val desc = payload.optJSONObject("description") ?: return
                            val type = desc.optString("type")
                            val sdp = desc.optString("sdp")
                            if (type.isNotBlank() && sdp.isNotBlank()) {
                                onEvent(SignalingEvent.RemoteDescription(type, sdp))
                            }
                        }

                        "candidate" -> {
                            val cand = payload.optJSONObject("candidate") ?: return
                            val candidateStr = cand.optString("candidate")
                            if (candidateStr.isNotBlank()) {
                                val mid = cand.optString("sdpMid").takeIf { it.isNotBlank() && it != "null" }
                                val mLineIndex = cand.optInt("sdpMLineIndex", 0)
                                onEvent(SignalingEvent.RemoteCandidate(candidateStr, mid, mLineIndex))
                            }
                        }

                        "media-state" -> {
                            onEvent(
                                SignalingEvent.RemoteMediaState(
                                    micMuted = if (payload.has("micMuted")) payload.optBoolean("micMuted") else null,
                                    videoEnabled = if (payload.has("videoEnabled")) payload.optBoolean("videoEnabled") else null,
                                )
                            )
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // ignore malformed JSON
        }
    }

    fun sendDescription(type: String, sdp: String) {
        val desc = JSONObject()
            .put("type", type)
            .put("sdp", sdp)
        sendPayload(
            JSONObject()
                .put("kind", "description")
                .put("description", desc)
        )
    }

    fun sendCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int) {
        val cand = JSONObject()
            .put("candidate", candidate)
            .put("sdpMid", sdpMid ?: JSONObject.NULL)
            .put("sdpMLineIndex", sdpMLineIndex)
        sendPayload(
            JSONObject()
                .put("kind", "candidate")
                .put("candidate", cand)
        )
    }

    fun sendMediaState(micMuted: Boolean, videoEnabled: Boolean, audioPreset: String, bitrateKbps: Int) {
        sendPayload(
            JSONObject()
                .put("kind", "media-state")
                .put("micMuted", micMuted)
                .put("videoEnabled", videoEnabled)
                .put("audioPreset", audioPreset)
                .put("bitrateKbps", bitrateKbps)
        )
    }

    private fun sendPayload(payload: JSONObject) {
        val envelope = JSONObject()
            .put("type", "signal")
            .put("payload", payload)
        webSocket?.send(envelope.toString())
    }

    fun disconnect() {
        intentionallyClosed = true
        reconnectJob?.cancel()
        pingJob?.cancel()
        webSocket?.close(1000, "Call ended")
        webSocket = null
    }
}
