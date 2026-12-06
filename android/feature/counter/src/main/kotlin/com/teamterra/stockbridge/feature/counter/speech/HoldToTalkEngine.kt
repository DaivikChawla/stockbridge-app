package com.teamterra.stockbridge.feature.counter.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.teamterra.stockbridge.feature.counter.OneShotEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

/**
 * Manual mode's "Say items" (task 21): one phrase while the owner holds the tile. Android's recognizer (on the
 * device when the phone has one), the same as Auto's device engine, but one-shot: it never listens again by itself.
 * [release] asks it to stop and hand over what it heard, so the last words are not lost when the finger lifts. It is
 * started only by Manual's [com.teamterra.stockbridge.feature.counter.MicGate] after the server's yes.
 * Words are passed on, never logged or stored.
 */
class HoldToTalkEngine(private val context: Context, private val languageTag: String) : OneShotEngine {
    private val handler = Handler(Looper.getMainLooper())

    @Volatile private var active: SpeechRecognizer? = null

    /** The finger lifted: stop listening and deliver the final result (or nothing). */
    override fun release() {
        handler.post { active?.stopListening() }
    }

    override fun events(): Flow<SpeechEvent> = callbackFlow {
        val onDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        if (!onDevice && !SpeechRecognizer.isRecognitionAvailable(context)) {
            trySend(SpeechEvent.Stopped(StopReason.NoRecognizer))
            close()
            return@callbackFlow
        }
        val recognizer =
            if (onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        active = recognizer
        val intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
        recognizer.setRecognitionListener(
            object : RecognitionListener {
                // "Speak now" only once the recognizer is really listening, so the first words are not clipped.
                override fun onReadyForSpeech(params: Bundle?) {
                    trySend(SpeechEvent.Ready(if (onDevice) EngineLabel.OnDevice else EngineLabel.PhoneService))
                }

                override fun onBeginningOfSpeech() {
                    trySend(SpeechEvent.Speaking(true))
                }

                override fun onRmsChanged(rmsdB: Float) = Unit

                override fun onBufferReceived(buffer: ByteArray?) = Unit

                override fun onEndOfSpeech() {
                    trySend(SpeechEvent.Speaking(false))
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    partialResults.first()?.let { trySend(SpeechEvent.Partial(it)) }
                }

                override fun onResults(results: Bundle?) {
                    results.first()?.let { trySend(SpeechEvent.Final(it)) }
                    close()
                }

                override fun onError(error: Int) {
                    when (error) {
                        // Nothing heard: the one-shot simply ends.
                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Unit

                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> trySend(SpeechEvent.Stopped(StopReason.RecognizerPermission))

                        else -> trySend(SpeechEvent.Stopped(StopReason.Failing))
                    }
                    close()
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            }
        )
        recognizer.startListening(intent)
        awaitClose {
            active = null
            recognizer.cancel()
            recognizer.destroy()
        }
    }.flowOn(Dispatchers.Main)

    private fun Bundle?.first(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }
}
