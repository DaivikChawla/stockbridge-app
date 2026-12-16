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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn

/**
 * Android's SpeechRecognizer, on the device when the phone has an on-device recognizer (Android 12+), else the
 * phone's speech service (the screen says which). It owns the mic and finds the end of each phrase itself, so the
 * energy VAD is not in this path. It listens again after each phrase; errors back off and give up after a while.
 * Created and called on the main thread only.
 */
class DeviceSpeechEngine(
    private val context: Context,
    private val languageTag: String,
    /**
     * Asked before every start and restart (task 24): false when the login the mic was authorised for is no longer
     * the one signed in, or the gate was closed (a withdrawal, the 30 s re-check, Pause). Main thread, no I/O.
     */
    private val mayListen: () -> Boolean = { true }
) : SpeechEngine {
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
        fun newIntent(offline: Boolean) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            if (offline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        var intent = newIntent(offline = onDevice)
        val handler = Handler(Looper.getMainLooper())
        var failures = 0
        // Every start goes through the guard: a refusal stops capture instead of listening again.
        val guarded =
            GuardedStart(mayListen, start = { recognizer.startListening(intent) }, refuse = {
                trySend(SpeechEvent.Stopped(StopReason.SignedOut))
                close()
            })
        val listen = Runnable { guarded.run() }

        fun again(delayMs: Long) {
            handler.removeCallbacks(listen)
            handler.postDelayed(listen, delayMs)
        }

        lateinit var listener: RecognitionListener
        listener =
            object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) = Unit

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
                    failures = 0
                    results.first()?.let { trySend(SpeechEvent.Final(it)) }
                    again(RESTART_MS)
                }

                override fun onError(error: Int) {
                    trySend(SpeechEvent.Speaking(false))
                    when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                            // The speech service was refused the mic: a restart would hit the same wall.
                            trySend(SpeechEvent.Stopped(StopReason.RecognizerPermission))
                            close()
                        }

                        LANGUAGE_NOT_SUPPORTED, LANGUAGE_UNAVAILABLE ->
                            if (usingOnDevice) {
                                // No on-device pack for this language: the phone's speech service takes over, and
                                // the screen says so. The download is asked for, for next time.
                                if (Build.VERSION.SDK_INT >=
                                    Build.VERSION_CODES.TIRAMISU
                                ) {
                                    runCatching { recognizer.triggerModelDownload(intent) }
                                }
                                recognizer.destroy()
                                usingOnDevice = false
                                intent = newIntent(offline = false)
                                recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                                recognizer.setRecognitionListener(listener)
                                trySend(SpeechEvent.Ready(EngineLabel.PhoneService))
                                again(RESTART_MS)
                            } else {
                                trySend(SpeechEvent.Stopped(StopReason.NoRecognizer))
                                close()
                            }

                        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> again(RESTART_MS)

                        else -> {
                            failures++
                            if (failures > MAX_FAILURES) {
                                trySend(SpeechEvent.Stopped(StopReason.Failing))
                                close()
                            } else {
                                again((BACKOFF_MS shl (failures - 1).coerceAtMost(MAX_SHIFT)).coerceAtMost(MAX_BACKOFF_MS))
                            }
                        }
                    }
                }

                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            }
        recognizer.setRecognitionListener(listener)
        trySend(SpeechEvent.Ready(if (onDevice) EngineLabel.OnDevice else EngineLabel.PhoneService))
        guarded.run()
        awaitClose {
            handler.removeCallbacksAndMessages(null)
            recognizer.cancel()
            recognizer.destroy()
        }
    }.flowOn(Dispatchers.Main)

    private fun Bundle?.first(): String? =
        this?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private companion object {
        const val RESTART_MS = 250L
        const val BACKOFF_MS = 500L
        const val MAX_BACKOFF_MS = 10_000L
        const val MAX_SHIFT = 5
        const val MAX_FAILURES = 8
    }
}

// SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED and ERROR_LANGUAGE_UNAVAILABLE (Android 12+).
private const val LANGUAGE_NOT_SUPPORTED = 12
private const val LANGUAGE_UNAVAILABLE = 13

/** The on-device recognizer has no pack for this language. */
internal fun missingLanguage(error: Int) = error == LANGUAGE_NOT_SUPPORTED || error == LANGUAGE_UNAVAILABLE

/** Starts the recognizer only while [mayListen] says so; otherwise [refuse] (stop capture). Unit-tested. */
class GuardedStart(private val mayListen: () -> Boolean, private val start: () -> Unit, private val refuse: () -> Unit) {
    fun run() = if (mayListen()) start() else refuse()
}
