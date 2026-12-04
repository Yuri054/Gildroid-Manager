package com.lingwah.app

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

/**
 * Says words aloud with the phone's own text-to-speech voices. The engine is
 * started the first time something is spoken and kept for the app's lifetime.
 */
class Speaker(context: Context) {
    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Pair<String, Locale>? = null

    private val _missingVoice = MutableStateFlow<Locale?>(null)
    /** Set when the phone has no voice for a language we tried to speak. */
    val missingVoice: StateFlow<Locale?> = _missingVoice.asStateFlow()

    fun speak(text: String, locale: Locale) {
        val engine = tts
        if (engine == null) {
            pending = text to locale
            tts = TextToSpeech(appContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    tts?.setSpeechRate(0.9f) // a touch slower, for learners
                    pending?.let { (t, l) -> say(t, l) }
                }
                pending = null
            }
        } else if (ready) {
            say(text, locale)
        } else {
            pending = text to locale
        }
    }

    private fun say(text: String, locale: Locale) {
        val engine = tts ?: return
        val ok = engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE &&
            engine.setLanguage(locale) >= TextToSpeech.LANG_AVAILABLE
        if (!ok) {
            _missingVoice.value = locale
            return
        }
        engine.speak(spoken(text), TextToSpeech.QUEUE_FLUSH, null, text)
    }

    fun dismissMissingVoice() {
        _missingVoice.value = null
    }

    fun stop() {
        tts?.stop()
    }

    companion object {
        /** "ne … pas" is said "ne pas"; "Ich hätte gern …" without the ellipsis. */
        fun spoken(text: String) = text.replace("…", " ").replace(Regex("\\s+"), " ").trim()
    }
}
