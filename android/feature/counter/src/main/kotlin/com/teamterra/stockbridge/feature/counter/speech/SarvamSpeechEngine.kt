package com.teamterra.stockbridge.feature.counter.speech

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.teamterra.stockbridge.core.model.api.HeardOut
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.StoredSession
import com.teamterra.stockbridge.core.network.auth.TokenStore
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import io.ktor.websocket.readText
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The speech socket on [session]'s own server, not whichever server the app points at now (task 24). */
internal fun speechSocketUrl(session: StoredSession, shopId: String): String =
    session.baseUrl.trimEnd('/').replaceFirst("http", "ws") + "/v1/ws/speech/$shopId"

/** 16 kHz mono PCM16 frames from the mic, in memory only. */
fun interface AudioSource {
    /**
     * The frames. [beforeStart] runs inside the source immediately before the recorder starts; false means the mic is
     * never opened (the login the mic's yes was for has changed, task 24).
     */
    fun frames(beforeStart: suspend () -> Boolean): Flow<ShortArray>
}

/** The phone's mic through AudioRecord, 20 ms frames, one reused buffer copied per frame; nothing touches disk. */
class MicAudioSource(private val context: Context) : AudioSource {
    @SuppressLint("MissingPermission") // checked just below; the service also starts only with it granted
    override fun frames(beforeStart: suspend () -> Boolean): Flow<ShortArray> = flow {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) return@flow
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record =
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(min, FRAME * BUFFER_FRAMES * 2)
            )
        val buffer = ShortArray(FRAME)
        try {
            if (record.state != AudioRecord.STATE_INITIALIZED) return@flow
            // The last check, inside the source itself: nothing suspends between it and the recorder starting.
            if (!beforeStart()) return@flow
            record.startRecording()
            if (record.recordingState != AudioRecord.RECORDSTATE_RECORDING) return@flow
            while (currentCoroutineContext().isActive) {
                val n = record.read(buffer, 0, FRAME)
                if (n <= 0) break
                emit(buffer.copyOf(n))
            }
        } finally {
            if (record.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                runCatching { record.stop() }
            }
            record.release()
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        const val RATE = 16_000
        const val FRAME = 320 // 20 ms
        private const val BUFFER_FRAMES = 10
    }
}

/**
 * Sarvam streaming through our proxy, `WS /v1/ws/speech/{shop}` (backend `app/api/speech.py`): the auth message
 * first, PCM only after `ready: sarvam`, and only the frames the [EnergyVad] calls speech, with a `flush` after each
 * phrase. The server parses each final itself and answers `items.parsed`. `ready: device` or `fallback` hands over to
 * the device engine. Audio is never stored on the phone or replayed.
 */
class SarvamSpeechEngine(
    private val client: HttpClient,
    private val tokens: TokenStore,
    private val shopId: String,
    internal val locale: String,
    private val audio: AudioSource,
    private val vad: () -> EnergyVad = { EnergyVad() },
    /** The login the mic's consent was confirmed for; any other session is never used to open the mic. */
    private val bound: (StoredSession) -> Boolean = { true }
) : SpeechEngine {
    override fun events(): Flow<SpeechEvent> = channelFlow {
        val signedIn = tokens.current()
        if (signedIn == null || !bound(signedIn)) {
            send(SpeechEvent.Stopped(StopReason.SignedOut))
            return@channelFlow
        }
        val token = signedIn.token
        val url = speechSocketUrl(signedIn, shopId)
        var session: DefaultClientWebSocketSession? = null
        try {
            client.webSocket(url) {
                session = this
                send(
                    Frame.Text(
                        buildJsonObject {
                            put("type", "auth")
                            put("token", token)
                            put("locale", locale)
                        }.toString()
                    )
                )
                val ready = (incoming.receive() as? Frame.Text)?.let { message(it.readText()) }
                if (ready?.str("type") != "ready" || ready.str("stt") != "sarvam") {
                    this@channelFlow.send(SpeechEvent.Fallback(ready?.str("stt") ?: "not_ready"))
                    return@webSocket
                }
                // Immediately before audio capture: still the same login. Otherwise stop, with the mic never opened.
                if (!stillBound(token)) {
                    this@channelFlow.send(SpeechEvent.Stopped(StopReason.SignedOut))
                    return@webSocket
                }
                this@channelFlow.send(SpeechEvent.Ready(EngineLabel.Sarvam))
                // The mic runs only as long as the socket: when the server closes it, the audio stops too.
                val audioJob =
                    launch {
                        val gate = vad()
                        var wasSpeaking = false
                        // Again inside the audio job itself, right before the recorder starts.
                        if (!stillBound(token)) {
                            this@channelFlow.send(SpeechEvent.Stopped(StopReason.SignedOut))
                            return@launch
                        }
                        try {
                            audio.frames { stillBound(token) }.collect { frame ->
                                val step = gate.process(frame)
                                for (f in step.send) send(Frame.Binary(true, f.toLittleEndian()))
                                if (step.ended) send(Frame.Text("""{"type":"flush"}"""))
                                if (step.speaking != wasSpeaking) {
                                    wasSpeaking = step.speaking
                                    this@channelFlow.send(SpeechEvent.Speaking(step.speaking))
                                }
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // The socket broke under a frame, or the mic failed. This job belongs to the socket, so
                            // an exception left here would end the app, not the engine (issue #56).
                        }
                        // No more audio: close the socket, so the reader below ends and the counter hands over. A socket
                        // that is already broken can't be closed politely: that is fine, the reader ends either way.
                        runCatching { this@webSocket.close() }
                    }
                var lastFinal: String? = null
                for (frame in incoming) {
                    if (frame !is Frame.Text) continue
                    val m = message(frame.readText()) ?: continue
                    when (m.str("type")) {
                        "transcript.partial" -> m.str("text")?.let { this@channelFlow.send(SpeechEvent.Partial(it)) }

                        "transcript.final" -> {
                            val t = m.str("text") ?: continue
                            lastFinal = m.str("utterance_id") ?: continue
                            this@channelFlow.send(SpeechEvent.SocketFinal(t, lastFinal))
                        }

                        "items.parsed" ->
                            runCatching { StockbridgeJson.decodeFromJsonElement(HeardOut.serializer(), m) }.getOrNull()?.let {
                                this@channelFlow.send(SpeechEvent.Parsed(lastFinal, it))
                            }

                        "fallback" -> {
                            audioJob.cancel()
                            this@channelFlow.send(SpeechEvent.Fallback(m.str("reason") ?: "fallback"))
                            return@webSocket
                        }

                        else -> Unit // "error": the server keeps going; the screen shows the counter as it is
                    }
                }
                audioJob.cancel()
                // A clean close hands over too: otherwise the counter would stop as "Speech keeps failing".
                this@channelFlow.send(closedAs(closeReason))
            }
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
            // Not ours: the socket was cancelled under us, which is the network going away.
            send(closedAs(session?.closeReason))
        } catch (_: Exception) {
            // A 4401/4403/4404 close (token, consent or shop) stops listening; anything else (network, server,
            // Android 17's local-network block) hands over to the device engine. PCM is never replayed.
            send(closedAs(session?.closeReason))
        }
    }.flowOn(Dispatchers.IO)

    /** The login that got the mic's yes ([token]) is still the one signed in. */
    internal suspend fun stillBound(token: String): Boolean = tokens.current()?.let { it.token == token && bound(it) } == true

    private fun message(text: String): JsonObject? = runCatching { StockbridgeJson.parseToJsonElement(text).jsonObject }.getOrNull()

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.jsonPrimitive?.content
}

internal fun ShortArray.toLittleEndian(): ByteArray {
    val buf = ByteBuffer.allocate(size * 2).order(ByteOrder.LITTLE_ENDIAN)
    for (s in this) buf.putShort(s)
    return buf.array()
}
