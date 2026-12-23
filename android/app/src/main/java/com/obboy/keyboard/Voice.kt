package com.obboy.keyboard

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/**
 * Speech, turned into words by the phone's own speech service. This app has no way to the network
 * and keeps nothing it hears. If the phone can do a language by itself, it does; if not, the
 * service (Google's on most phones) may ask its servers. See [VoiceActivity], which says so first.
 */
class Voice(private val context: Context, private val host: Host) {
    interface Host {
        /** [done] when the service will not change these words any more. */
        fun heard(words: String, done: Boolean)
        fun voice(state: State, level: Float)
    }

    enum class State { OFF, STARTING, LISTENING, SILENT, OFFLINE, NO_LANGUAGE, NOT_ALLOWED, FAILED }

    var on = false
        private set
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var language = ""
    /** The services still to try for this language, best first. */
    private var ways: List<Way> = emptyList()
    private var turn = 0
    private var busy = 0
    private var words = ""

    private sealed interface Way
    private data object OnPhone : Way
    private data object Usual : Way
    private data class Other(val name: ComponentName) : Way

    fun start(tag: String) {
        cancel()
        on = true
        language = tag
        busy = 0
        host.voice(State.STARTING, 0f)
        val known = chosen[tag]
        if (known != null) return begin(listOf(known) + services().filter { it != known })
        ask { onPhone -> begin((if (onPhone) listOf(OnPhone) else emptyList()) + services()) }
    }

    /** What was heard so far stays. */
    fun stop() {
        if (!on) return
        val last = words
        cancel()
        if (last.isNotEmpty()) host.heard(last, true)
        host.voice(State.OFF, 0f)
    }

    private fun cancel() {
        on = false
        turn++
        words = ""
        main.removeCallbacksAndMessages(null)
        recognizer?.run {
            cancel()
            destroy()
        }
        recognizer = null
    }

    private fun end(state: State) {
        // Next time every service gets its chance again.
        if (state == State.FAILED || state == State.NOT_ALLOWED) chosen.remove(language)
        cancel()
        host.voice(state, 0f)
    }

    private fun begin(all: List<Way>) {
        ways = all
        val way = all.firstOrNull() ?: return end(State.NO_LANGUAGE)
        recognizer?.destroy()
        recognizer = runCatching {
            when (way) {
                OnPhone -> if (Build.VERSION.SDK_INT >= 31) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else null
                Usual -> SpeechRecognizer.createSpeechRecognizer(context)
                is Other -> SpeechRecognizer.createSpeechRecognizer(context, way.name)
            }
        }.getOrNull() ?: return begin(all.drop(1))
        listen()
    }

    private fun listen() {
        val r = recognizer ?: return
        words = ""
        r.setRecognitionListener(Ear(++turn))
        r.startListening(request(language))
    }

    /** Is the language on the phone already? */
    private fun ask(answer: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) return answer(false)
        val now = ++turn
        var open = true
        lateinit var asked: SpeechRecognizer
        fun tell(yes: Boolean) {
            if (!open) return
            open = false
            asked.destroy()
            if (on && now == turn) answer(yes)
        }
        asked = runCatching { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }.getOrNull() ?: return answer(false)
        asked.checkRecognitionSupport(
            request(language), context.mainExecutor,
            object : RecognitionSupportCallback {
                override fun onSupportResult(s: RecognitionSupport) = tell(s.installedOnDeviceLanguages.any { same(it, language) })
                override fun onError(error: Int) = tell(false)
            },
        )
        // Some phones never answer.
        main.postDelayed({ tell(false) }, PATIENCE)
    }

    private fun services(): List<Way> {
        val all = context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
            .map { ComponentName(it.serviceInfo.packageName, it.serviceInfo.name) }
        if (all.isEmpty()) return emptyList()
        // A phone's usual service may not know Bangla while Google's, also there, does.
        return listOf(Usual) + all.filter { it.packageName.startsWith("com.google.") }.map(::Other)
    }

    private fun request(tag: String) = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        if (Build.VERSION.SDK_INT >= 33) {
            putExtra(RecognizerIntent.EXTRA_ENABLE_FORMATTING, RecognizerIntent.FORMATTING_OPTIMIZE_QUALITY)
            putExtra(RecognizerIntent.EXTRA_HIDE_PARTIAL_TRAILING_PUNCTUATION, true)
        }
    }

    private inner class Ear(private val mine: Int) : RecognitionListener {
        private val live get() = on && mine == turn

        private fun first(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()

        override fun onReadyForSpeech(params: Bundle?) {
            if (!live) return
            chosen[language] = ways.first()
            host.voice(State.LISTENING, 0f)
        }

        override fun onRmsChanged(db: Float) {
            // From about -2 in silence to 10 for a loud voice.
            if (live) host.voice(State.LISTENING, ((db + 2) / 12).coerceIn(0f, 1f))
        }

        override fun onPartialResults(partial: Bundle?) {
            val now = first(partial)
            if (!live || now.isEmpty()) return
            words = now
            host.heard(now, false)
        }

        override fun onResults(results: Bundle?) {
            if (!live) return
            val last = first(results).ifEmpty { words }
            words = ""
            if (last.isEmpty()) return end(State.SILENT)
            host.heard(last, true)
            // A pause is not the end: go on until nothing more is said.
            busy = 0
            if (on && mine == turn) listen()
        }

        override fun onError(error: Int) {
            if (!live) return
            val last = words
            words = ""
            if (last.isNotEmpty()) host.heard(last, true)
            when (error) {
                SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> end(State.SILENT)
                SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> {
                    chosen.remove(language)
                    begin(ways.drop(1))
                }
                SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> end(State.OFFLINE)
                SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> other(State.NOT_ALLOWED)
                // The turn before may not be over yet.
                SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT ->
                    if (busy++ < 2) main.postDelayed({ if (live) listen() }, 250L) else other(State.FAILED)
                else -> other(State.FAILED)
            }
        }

        /** A service that never even listened is broken here, so the next one gets its chance. */
        private fun other(state: State) {
            if (chosen[language] == ways.first() || ways.size < 2) return end(state)
            busy = 0
            begin(ways.drop(1))
        }

        override fun onBeginningOfSpeech() = Unit
        override fun onBufferReceived(buffer: ByteArray?) = Unit
        override fun onEndOfSpeech() = Unit
        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    companion object {
        private const val PATIENCE = 600L

        /** What worked for each language, for as long as the app runs. */
        private val chosen = HashMap<String, Way>()

        /** For tests. */
        fun forget() = chosen.clear()

        fun available(context: Context) = SpeechRecognizer.isRecognitionAvailable(context)

        fun allowed(context: Context) =
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        fun language(layout: Int) = if (layout == Core.ENGLISH) "en-US" else "bn-BD"

        /** bn, bn-BD and bn_IN are all Bangla. */
        private fun same(a: String, b: String) = a.take(2).equals(b.take(2), ignoreCase = true)
    }
}
