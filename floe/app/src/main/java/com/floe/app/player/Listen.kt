package com.floe.app.player

import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.floe.app.FloeApp
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Floe listening for what to play, with the phone's own speech recognition: from the microphone in
 * Search, or by itself when Google opens Floe ("Hey Google, open Floe"), as Gemini can open apps
 * but doesn't hand them music requests. [com.floe.app.ui.components.ListenCard] shows it. Main thread only.
 */
class Listen(private val app: FloeApp) {
    enum class Phase { STARTING, LISTENING, FINDING, FAILED }

    data class State(
        val phase: Phase = Phase.STARTING,
        /** What's been heard so far. */
        val heard: String = "",
        /** What went wrong, when [Phase.FAILED]. */
        val problem: String = "",
        val byGoogle: Boolean = false,
        /** Counts up with each go, so the card starts each one. */
        val go: Int = 0,
    )

    private val _state = MutableStateFlow<State?>(null)
    /** Null when it isn't listening. */
    val state: StateFlow<State?> = _state.asStateFlow()

    private val _level = MutableStateFlow(0f)
    /** How loud the voice is, 0 to 1. */
    val level: StateFlow<Float> = _level.asStateFlow()

    /** Which apps opened Floe since it started, latest first, for Developer options. */
    val openedBy = MutableStateFlow<List<String>>(emptyList())

    private var recognizer: SpeechRecognizer? = null
    private var job: Job? = null
    private var tries = 0
    private var spoke = false
    /** The music was playing, and was paused to hear you. */
    private var paused = false

    /** Listens if it was Google that opened Floe with [intent]; [referrer] is who opened it. */
    fun opened(intent: Intent?, referrer: String?) {
        if (intent == null || intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        openedBy.update { (listOf(referrer ?: "unknown") + it).take(5) }
        if (intent.action != Intent.ACTION_MAIN || !isGoogle(referrer)) return
        if (app.settings.listenForGoogle.value && app.settings.server.value != null) open(byGoogle = true)
    }

    /** Shows the card, which asks for the microphone if need be and then calls [start]. */
    fun open(byGoogle: Boolean = false) {
        stop()
        tries = 0
        _state.value = State(byGoogle = byGoogle, go = (_state.value?.go ?: 0) + 1)
    }

    fun start() {
        if (_state.value == null) return
        if (!SpeechRecognizer.isRecognitionAvailable(app)) return fail("This phone has no speech recognition")
        if (app.player.state.value.playing) { paused = true; app.player.toggle() }
        spoke = false
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(app).also {
            it.setRecognitionListener(listener)
            it.startListening(
                Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5),
            )
        }
    }

    fun noMicrophone() = fail("Floe needs the microphone to hear you. You can allow it in Android's settings for Floe")

    fun close() {
        stop()
        _state.value = null
        resume()
    }

    private fun stop() {
        job?.cancel()
        job = null
        recognizer?.destroy()
        recognizer = null
        _level.value = 0f
    }

    private fun resume() {
        if (paused && !app.player.state.value.playing) app.player.toggle()
        paused = false
    }

    private fun fail(problem: String) {
        stop()
        _state.update { it?.copy(phase = Phase.FAILED, problem = problem) }
        resume()
        // Opened by Google but nothing asked for: out of the way by itself.
        if (_state.value?.byGoogle == true && _state.value?.heard.isNullOrEmpty()) job = app.scope.launch { delay(8_000); close() }
    }

    private fun heard(said: List<String>) {
        recognizer?.destroy()
        recognizer = null
        _level.value = 0f
        _state.update { it?.copy(phase = Phase.FINDING, heard = said.first()) }
        job = app.scope.launch {
            if (Voice.play(app, said.map { VoiceAsk.of(it) })) {
                paused = false
                job = null
                close()
            } else {
                fail("Couldn't find that")
            }
        }
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) { _state.update { it?.copy(phase = Phase.LISTENING) } }
        override fun onBeginningOfSpeech() { spoke = true }
        override fun onRmsChanged(rmsdB: Float) { _level.value = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() { _level.value = 0f }
        override fun onEvent(eventType: Int, params: Bundle?) {}

        override fun onPartialResults(results: Bundle?) {
            val said = words(results).firstOrNull() ?: return
            _state.update { it?.copy(heard = said) }
        }

        override fun onResults(results: Bundle?) {
            if (_state.value == null) return
            val said = words(results)
            if (said.isEmpty()) onError(SpeechRecognizer.ERROR_NO_MATCH) else heard(said)
        }

        override fun onError(error: Int) {
            val s = _state.value ?: return
            if (shouldRetry(error, tries, s.byGoogle, spoke)) {
                tries++
                recognizer?.destroy()
                recognizer = null
                job = app.scope.launch { delay(600); start() }
            } else {
                fail(problem(error))
            }
        }
    }

    private fun words(results: Bundle?): List<String> =
        results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() }

    companion object {
        private val GOOGLE = setOf("com.google.android.googlequicksearchbox", "com.google.android.apps.bard")

        /** Whether [referrer] ("android-app://<package>") is Google's app or Gemini. */
        fun isGoogle(referrer: String?): Boolean =
            referrer?.removePrefix("android-app://")?.substringBefore('/') in GOOGLE

        /**
         * Whether to have another go by itself. Google can hold the microphone for a moment after
         * opening Floe: the recogniser is then busy, or hears only silence.
         */
        fun shouldRetry(error: Int, tries: Int, byGoogle: Boolean, spoke: Boolean): Boolean = when (error) {
            SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_RECOGNIZER_BUSY, 11 /* disconnected */ -> tries < 5
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH -> byGoogle && !spoke && tries < 1
            else -> false
        }

        private fun problem(error: Int) = when (error) {
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT, SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that"
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> "The phone's speech recognition needs a connection"
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "The phone's speech recognition isn't allowed to use the microphone"
            12, 13 -> "The phone's speech recognition doesn't have your language"
            else -> "The microphone is busy"
        }
    }
}
