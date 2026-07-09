package com.alice.assistant.ai

import android.content.SharedPreferences
import android.util.Base64
import android.util.Log
import com.alice.assistant.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

interface GeminiLiveListener {
    fun onReady() {}
    fun onUserTranscript(text: String) {}
    fun onAssistantTranscript(text: String) {}
    fun onAudioChunk(pcm: ByteArray) {}
    fun onTurnComplete() {}
    fun onError(message: String) {}
}

class GeminiLiveClient(private val prefs: SharedPreferences) {

    companion object {
        private const val TAG = "GeminiLiveClient"
        private const val SESSION_LIFETIME_MS = 9 * 60 * 1000L
        private const val KEEPALIVE_MS = 8_000L
        private const val RECONNECT_DELAY_MS = 3_000L
        private const val MAX_BUFFERED_CHUNKS = 50
    }

    var listener: GeminiLiveListener? = null

    private val http = OkHttpClient.Builder()
        .pingInterval(15, TimeUnit.SECONDS)
        .build()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var socket: WebSocket? = null
    private var renewJob: Job? = null
    private var keepaliveJob: Job? = null

    private val pendingAudio = ArrayDeque<ByteArray>()
    private var readyForAudio = false
    private var assistantSpeaking = false

    var isConnected = false
        private set

    fun connect() {
        if (isConnected) return

        val apiKey = prefs.getString("api_key", null)?.takeIf { it.isNotBlank() }
            ?: BuildConfig.GEMINI_API_KEY.takeIf { it.isNotBlank() }
        if (apiKey == null) {
            listener?.onError("Gemini API key missing. Add it in Settings.")
            return
        }

        readyForAudio = false
        pendingAudio.clear()

        val model = prefs.getString("gemini_model", "models/gemini-2.0-flash-live-001")
            ?: "models/gemini-2.0-flash-live-001"
        val voiceName = prefs.getString("voice", "Aoede") ?: "Aoede"
        val userName = prefs.getString("user_name", "there") ?: "there"
        val personality = prefs.getString("personality_mode", "assistant") ?: "assistant"

        val url = "wss://generativelanguage.googleapis.com/ws/" +
            "google.ai.generativelanguage.v1alpha.GenerativeService.BidiGenerateContent?key=$apiKey"

        socket = http.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                isConnected = true
                sendSetupFrame(model, voiceName, buildSystemPrompt(userName, personality))
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleServerFrame(text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                readyForAudio = false
                scheduleReconnect()
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "socket failure", t)
                isConnected = false
                readyForAudio = false
                listener?.onError(t.message ?: "connection failed")
                scheduleReconnect()
            }
        })

        startSessionRenewal()
        startKeepalive()
    }

    fun disconnect() {
        isConnected = false
        readyForAudio = false
        pendingAudio.clear()
        renewJob?.cancel()
        keepaliveJob?.cancel()
        socket?.close(1000, "client disconnect")
        socket = null
    }

    fun sendMic(pcm16: ByteArray) {
        if (!isConnected) return
        if (!readyForAudio) {
            pendingAudio.addLast(pcm16.copyOf())
            while (pendingAudio.size > MAX_BUFFERED_CHUNKS) pendingAudio.removeFirst()
            return
        }
        if (assistantSpeaking) return
        pushAudioFrame(pcm16)
    }

    fun sendText(text: String) {
        if (!isConnected) return
        val frame = JSONObject().put("client_content", JSONObject()
            .put("turns", JSONArray().put(JSONObject()
                .put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", text)))
            ))
            .put("turn_complete", true))
        socket?.send(frame.toString())
    }

    fun interruptAssistant() {
        if (!isConnected) return
        assistantSpeaking = false
        val frame = JSONObject().put("client_content", JSONObject()
            .put("turns", JSONArray())
            .put("turn_complete", true))
        socket?.send(frame.toString())
    }

    private fun sendSetupFrame(model: String, voiceName: String, systemPrompt: String) {
        val setup = JSONObject().put("setup", JSONObject()
            .put("model", model)
            .put("system_instruction", JSONObject()
                .put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))))
            .put("generation_config", JSONObject()
                .put("response_modalities", JSONArray().put("AUDIO"))
                .put("speech_config", JSONObject()
                    .put("voice_config", JSONObject()
                        .put("prebuilt_voice_config", JSONObject().put("voice_name", voiceName))))
                .put("temperature", 0.8))
            .put("input_audio_transcription", JSONObject())
            .put("output_audio_transcription", JSONObject()))
        socket?.send(setup.toString())
    }

    private fun pushAudioFrame(pcm16: ByteArray) {
        val frame = JSONObject().put("realtime_input", JSONObject()
            .put("media_chunks", JSONArray().put(JSONObject()
                .put("mime_type", "audio/pcm;rate=16000")
                .put("data", Base64.encodeToString(pcm16, Base64.NO_WRAP)))))
        socket?.send(frame.toString())
    }

    private fun handleServerFrame(raw: String) {
        val json = try { JSONObject(raw) } catch (e: Exception) {
            Log.e(TAG, "bad frame", e); return
        }

        if (json.has("setupComplete")) {
            readyForAudio = true
            while (pendingAudio.isNotEmpty()) pushAudioFrame(pendingAudio.removeFirst())
            listener?.onReady()
            return
        }

        json.optJSONObject("serverContent")?.let { content ->
            content.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val inline = parts.getJSONObject(i).optJSONObject("inlineData") ?: continue
                    assistantSpeaking = true
                    listener?.onAudioChunk(Base64.decode(inline.getString("data"), Base64.DEFAULT))
                }
            }
            content.optJSONObject("outputTranscription")?.optString("text")?.let {
                if (it.isNotEmpty()) listener?.onAssistantTranscript(it)
            }
            content.optJSONObject("inputTranscription")?.optString("text")?.let {
                if (it.isNotEmpty()) listener?.onUserTranscript(it)
            }
            if (content.optBoolean("turnComplete")) {
                assistantSpeaking = false
                listener?.onTurnComplete()
            }
        }

        json.optJSONObject("error")?.let {
            listener?.onError(it.optString("message", "unknown error"))
        }
    }

    private fun buildSystemPrompt(userName: String, personality: String): String {
        val persona = when (personality) {
            "professional" -> "You are Alice, a precise, formal assistant. No emojis, max 2 sentences per reply."
            "warm" -> "You are Alice, a warm and caring companion. Speak naturally and briefly, max 2-3 sentences."
            else -> "You are Alice, a friendly and helpful voice assistant. Max 2-3 sentences per reply."
        }
        return "$persona\nThe user's name is $userName. You are speaking out loud, so keep it conversational."
    }

    private fun startSessionRenewal() {
        renewJob = scope.launch {
            delay(SESSION_LIFETIME_MS)
            if (isConnected) {
                disconnect()
                delay(RECONNECT_DELAY_MS)
                connect()
            }
        }
    }

    private fun startKeepalive() {
        val silence = ByteArray(3200)
        keepaliveJob = scope.launch {
            while (isActive && isConnected) {
                delay(KEEPALIVE_MS)
                if (isConnected && !assistantSpeaking) sendMic(silence)
            }
        }
    }

    private fun scheduleReconnect() {
        scope.launch {
            delay(RECONNECT_DELAY_MS)
            connect()
        }
    }
}
