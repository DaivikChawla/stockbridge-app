package com.teamterra.stockbridge.feature.counter.speech

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.teamterra.stockbridge.core.model.api.HeardOut
import com.teamterra.stockbridge.core.network.ApiEndpoint
import com.teamterra.stockbridge.core.network.StockbridgeJson
import com.teamterra.stockbridge.core.network.auth.TokenStore
import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.currentCoroutineContext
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

/** 16 kHz mono PCM16 frames from the mic, in memory only. */
fun interface AudioSource {
    fun frames(): Flow<ShortArray>
}

/** The phone's mic through AudioRecord, 20 ms frames, one reused buffer copied per frame; nothing touches disk. */
class MicAudioSource(private val context: Context) : AudioSource {
    @SuppressLint("MissingPermission") // checked just below; the service also starts only with it granted
    override fun frames(): Flow<ShortArray> = flow {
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
            record.startRecording()
            while (currentCoroutineContext().isActive) {
                val n = record.read(buffer, 0, FRAME)
                if (n <= 0) break
                emit(buffer.copyOf(n))
            }
        } finally {
            record.stop()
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
    private val endpoint: ApiEndpoint,
    private val tokens: TokenStore,
    private val shopId: String,
    private val locale: String,
    private val audio: AudioSource,
    private val vad: () -> EnergyVad = { EnergyVad() }
) : SpeechEngine {
    override fun events(): Flow<SpeechEvent> = channelFlow {
        val token = tokens.current()?.token
        if (token == null) {
            send(SpeechEvent.Stopped(StopReason.SignedOut))
            return@channelFlow
        }
        val url = endpoint.baseUrl().trimEnd('/').replaceFirst("http", "ws") + "/v1/ws/speech/$shopId"
        try {
            client.webSocket(url) {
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
                this@channelFlow.send(SpeechEvent.Ready(EngineLabel.Sarvam))
                val reader = launch { for (frame in incoming) if (frame is Frame.Text) handle(this@channelFlow, frame.readText()) }
                val gate = vad()
                var wasSpeaking = false
                audio.frames().collect { frame ->
                    val step = gate.process(frame)
                    for (f in step.send) send(Frame.Binary(true, f.toLittleEndian()))
                    if (step.ended) send(Frame.Text("""{"type":"flush"}"""))
                    if (step.speaking != wasSpeaking) {
                        wasSpeaking = step.speaking
                        this@channelFlow.send(SpeechEvent.Speaking(step.speaking))
                    }
                }
                reader.cancel()
                closeReason.await()?.let { reasonFor(it) }?.let { this@channelFlow.send(SpeechEvent.Stopped(it)) }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The socket could not open or dropped (network, server, Android 17's local-network block): the device
            // engine takes over. PCM is never replayed.
            send(SpeechEvent.Fallback("unreachable"))
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun handle(out: ProducerScope<SpeechEvent>, text: String) {
        val m = message(text) ?: return
        when (m.str("type")) {
            "transcript.partial" -> m.str("text")?.let { out.send(SpeechEvent.Partial(it)) }

            "transcript.final" -> {
                val t = m.str("text") ?: return
                out.send(SpeechEvent.SocketFinal(t, m.str("utterance_id") ?: return))
            }

            "items.parsed" ->
                runCatching { StockbridgeJson.decodeFromJsonElement(HeardOut.serializer(), m) }.getOrNull()?.let {
                    out.send(SpeechEvent.Parsed(it))
                }

            "fallback" -> out.send(SpeechEvent.Fallback(m.str("reason") ?: "fallback"))

            else -> Unit // "error": the server keeps going; the screen shows the counter as it is
        }
    }

    private fun message(text: String): JsonObject? = runCatching { StockbridgeJson.parseToJsonElement(text).jsonObject }.getOrNull()

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.jsonPrimitive?.content

    private fun reasonFor(r: CloseReason): StopReason? = when (r.code.toInt()) {
        CLOSE_TOKEN -> StopReason.SignedOut
        CLOSE_FORBIDDEN -> StopReason.NoConsent
        CLOSE_NOT_FOUND -> StopReason.NotAllowedHere
        else -> null
    }

    private companion object {
        const val CLOSE_TOKEN = 4401
        const val CLOSE_FORBIDDEN = 4403
        const val CLOSE_NOT_FOUND = 4404
    }
}

internal fun ShortArray.toLittleEndian(): ByteArray {
    val buf = ByteBuffer.allocate(size * 2).order(ByteOrder.LITTLE_ENDIAN)
    for (s in this) buf.putShort(s)
    return buf.array()
}
