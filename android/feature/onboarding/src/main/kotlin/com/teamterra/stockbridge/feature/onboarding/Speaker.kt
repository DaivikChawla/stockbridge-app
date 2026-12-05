package com.teamterra.stockbridge.feature.onboarding

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import java.util.Locale

/** Reads a page out loud with the phone's own text-to-speech (free, on the device). */
interface Speaker {
    /** False until the engine is ready, and for a language the phone has no voice for. */
    fun canSpeak(languageTag: String): Boolean

    fun speak(text: String, languageTag: String, queue: Boolean = false)

    fun stop()
}

private class AndroidSpeaker(context: Context, onReady: () -> Unit) : Speaker {
    private var ready = false
    private val tts: TextToSpeech =
        TextToSpeech(context.applicationContext) { status ->
            ready = status == TextToSpeech.SUCCESS
            if (ready) onReady()
        }

    override fun canSpeak(languageTag: String): Boolean =
        ready && tts.isLanguageAvailable(Locale.forLanguageTag(languageTag.indianTag())) >= TextToSpeech.LANG_AVAILABLE

    override fun speak(text: String, languageTag: String, queue: Boolean) {
        if (!canSpeak(languageTag)) return
        tts.language = Locale.forLanguageTag(languageTag.indianTag())
        tts.speak(text, if (queue) TextToSpeech.QUEUE_ADD else TextToSpeech.QUEUE_FLUSH, null, text.hashCode().toString())
    }

    override fun stop() {
        if (ready) tts.stop()
    }

    fun shutdown() = tts.shutdown()
}

/** en-IN and hi-IN voices: Indian English sounds right at a Bengaluru counter. */
private fun String.indianTag() = if (contains('-')) this else "$this-IN"

/** Previews and tests get a silent speaker. */
object SilentSpeaker : Speaker {
    override fun canSpeak(languageTag: String) = false

    override fun speak(text: String, languageTag: String, queue: Boolean) = Unit

    override fun stop() = Unit
}

/** A speaker for this screen, shut down when it leaves. [ready] turns true once the engine answers. */
@Composable
fun rememberSpeaker(): Pair<Speaker, Boolean> {
    if (LocalInspectionMode.current) return SilentSpeaker to false
    val context = LocalContext.current
    var ready by remember { mutableStateOf(false) }
    val speaker = remember { AndroidSpeaker(context) { ready = true } }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    return speaker to ready
}
