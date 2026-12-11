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
 *
 * On a phone whose on-device recognizer has no pack for the language, the phone's speech service takes the same press,
 * once, as in Auto ([DeviceSpeechEngine]). A finger already lifted never opens the mic again.
 */
class HoldToTalkEngine(private val context: Context, private val languageTag: String) : OneShotEngine {
    private val handler = Handler(Looper.getMainLooper())

    /** Main thread only, as is [released]. */
    private var active: SpeechRecognizer? = null
    private var released = false

    /** The finger lifted: stop listening and deliver the final result (or nothing). */
    override fun release() {
        handler.post {
            released = true
            active?.stopListening()
        }
    }

    override fun events(): Flow<SpeechEvent> = callbackFlow {
        val onDevice = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
        if (!onDevice && !SpeechRecognizer.isRecognitionAvailable(context)) {
            trySend(SpeechEvent.Stopped(StopReason.NoRecognizer))
            close()
            return@callbackFlow
        }
        var usingOnDevice = onDevice
        var recognizer =
            if (onDevice && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            } else {
                SpeechRecognizer.createSpeechRecognizer(context)
            }
        active = recognizer
        // One engine per press: a finger lifted before the recognizer started is never undone here.
        if (released) {
            active = null
            recognizer.destroy()
            close()
            return@callbackFlow
        }
        val intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }

        // The same listener hears both recognizers.
        lateinit var listener: RecognitionListener

        fun phoneService() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                runCatching { recognizer.triggerModelDownload(intent) } // for next time
            }
            recognizer.destroy()
            usingOnDevice = false
            recognizer = SpeechRecognizer.createSpeechRecognizer(context)
            active = recognizer
            recognizer.setRecognitionListener(listener)
            recognizer.startListening(intent)
        }
        listener =
            object : RecognitionListener {
                // "Speak now" only once the recognizer is really listening, so the first words are not clipped.
                override fun onReadyForSpeech(params: Bundle?) {
                    trySend(SpeechEvent.Ready(if (usingOnDevice) EngineLabel.OnDevice else EngineLabel.PhoneService))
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
                    if (missingLanguage(error) && usingOnDevice && !released && SpeechRecognizer.isRecognitionAvailable(context)) {
                        phoneService()
                        return
                    }
                    when {
                        // Nothing heard: the one-shot simply ends.
                        error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> Unit

                        error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                            trySend(SpeechEvent.Stopped(StopReason.RecognizerPermission))

                        missingLanguage(error) -> if (!released) trySend(SpeechEvent.Stopped(StopReason.NoRecognizer))

                        else -> trySend(SpeechEvent.Stopped(StopReason.Failing))
                    }
                    close()
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            }
        recognizer.setRecognitionListener(listener)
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
