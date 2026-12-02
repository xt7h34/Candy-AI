package com.candyai

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The words appear while she speaks: the phone's own speech recogniser (not the server).
 * It stops by itself after every pause, so it is started again at once until the person sends or deletes.
 * Everything runs on the main thread. If the phone has no usable recogniser, [available] is false and the caller records the old way.
 */
class LiveSpeech(private val context: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var running = false
    private var paused = false
    private var active = false
    private var failures = 0
    private var fatalSent = false
    private var onFatal: (() -> Unit)? = null
    private var waiting: CompletableDeferred<Unit>? = null

    private val done = StringBuilder()
    private var partial = ""

    /** Everything heard so far: the finished parts and the part still being said. */
    var text by mutableStateOf("")
        private set

    private var startedAt = 0L
    private var accumulated = 0L

    @Volatile
    private var rms = 0f

    val elapsedMs: Long
        get() = accumulated + (if (running && !paused) System.currentTimeMillis() - startedAt else 0L)

    /** The loudness, in the same 0..32767 scale the recorder uses. */
    val amplitude: Int get() = (rms * 32767f).toInt()

    private class Cand(val label: String, val make: () -> SpeechRecognizer?)

    /** The recognisers on the phone, never Candy's own (it is only a placeholder that lets her be the assistant app). Google's comes first, then the others, then the one that works inside the phone. */
    @Suppress("DEPRECATION")
    private fun candidates(): List<Cand> {
        val found = try {
            context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
                .mapNotNull { it.serviceInfo }
                .filter { it.packageName != context.packageName }
        } catch (e: Exception) {
            emptyList()
        }
        val ordered = found.sortedBy {
            when {
                it.packageName == "com.google.android.googlequicksearchbox" -> 0
                it.packageName.startsWith("com.google") -> 1
                else -> 2
            }
        }
        val list = mutableListOf<Cand>()
        for (si in ordered) {
            val comp = ComponentName(si.packageName, si.name)
            list += Cand(si.packageName) { SpeechRecognizer.createSpeechRecognizer(context, comp) }
        }
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                if (SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
                    list += Cand("on-device") { SpeechRecognizer.createOnDeviceSpeechRecognizer(context) }
                }
            } catch (_: Exception) {
            }
        }
        return list
    }

    private var cands: List<Cand> = emptyList()
    private var candIndex = 0

    /** What went wrong, for the person to read when the words cannot be shown live (it is only shown then). */
    var diag: String = ""
        private set

    fun available(): Boolean = Store.voiceLive && candidates().isNotEmpty()

    // the wake word listens on the same microphone: it waits while the words are being heard
    private var wakePaused = false
    private fun pauseWake() {
        if (Store.wakeOn && WakeService.alive) {
            WakeService.pause(context)
            wakePaused = true
        }
    }
    private fun resumeWake() {
        if (wakePaused) {
            wakePaused = false
            WakeService.idle(context)
        }
    }

    private fun languageTag(): String = if (Lang.code(context) == "ar") "ar-EG" else "en-US"

    private fun intent(): Intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag())
        putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, context.packageName)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 3500L)
        putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 3500L)
    }

    private fun best(b: Bundle?): String? =
        b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

    private fun publish() {
        val p = partial.trim()
        text = (done.toString() + (if (p.isNotEmpty()) (if (done.isNotEmpty()) " " else "") + p else "")).trim()
    }

    private fun append(s: String) {
        if (done.isNotEmpty()) done.append(' ')
        done.append(s)
    }

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) { rms = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f) }
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
        override fun onError(error: Int) { ended(null, error) }
        override fun onResults(results: Bundle?) { ended(best(results), 0) }
        override fun onPartialResults(partialResults: Bundle?) {
            val p = best(partialResults) ?: return
            partial = p
            publish()
        }
    }

    /** One listening round ended (the final words came, or the recogniser gave up). Keep what was heard, and go on listening unless stopped. */
    private fun ended(finalText: String?, error: Int) {
        active = false
        rms = 0f
        val got = finalText ?: partial.takeIf { it.isNotBlank() }
        if (got != null) {
            append(got)
            failures = 0
        }
        partial = ""
        publish()
        waiting?.complete(Unit)
        if (!running || paused) return
        when (error) {
            0, SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                // only silence, or the normal end of a sentence
                if (got == null && ++failures > 8) fatal(error) else again(150)
            }
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> {
                if (++failures > 3) fatal(error) else recreateAndListen(350)
            }
            else -> fatal(error)
        }
    }

    private fun listen(): Boolean {
        val r = recognizer ?: return false
        return try {
            r.startListening(intent())
            active = true
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun again(delayMs: Long) {
        main.postDelayed({ if (running && !paused && !listen()) fatal(-1) }, delayMs)
    }

    private fun recreateAndListen(delayMs: Long) {
        main.postDelayed({
            if (!running || paused) return@postDelayed
            try { recognizer?.destroy() } catch (_: Exception) { }
            recognizer = null
            if (!openCandidate()) fatal(-2)
        }, delayMs)
    }

    /** Opens the current recogniser and starts listening. When it cannot, moves to the next one. False when none is left. */
    private fun openCandidate(): Boolean {
        while (candIndex < cands.size) {
            val c = cands[candIndex]
            val r = try { c.make() } catch (e: Exception) { null }
            if (r != null) {
                r.setRecognitionListener(listener)
                recognizer = r
                if (listen()) return true
                try { r.destroy() } catch (_: Exception) { }
                recognizer = null
            }
            diag += "${c.label}: could not start. "
            candIndex++
        }
        return false
    }

    private fun fatal(error: Int) {
        if (fatalSent) return
        val heard = done.isNotEmpty() || partial.isNotBlank()
        diag += "${cands.getOrNull(candIndex)?.label ?: "?"}: error $error. "
        // nothing heard yet and another recogniser is left: try it before giving up
        if (!heard && candIndex + 1 < cands.size) {
            candIndex++
            failures = 0
            try { recognizer?.cancel() } catch (_: Exception) { }
            try { recognizer?.destroy() } catch (_: Exception) { }
            recognizer = null
            active = false
            if (openCandidate()) return
        }
        fatalSent = true
        running = false
        active = false
        try { recognizer?.cancel() } catch (_: Exception) { }
        resumeWake()
        onFatal?.invoke()
    }

    private fun release() {
        try { recognizer?.cancel() } catch (_: Exception) { }
        try { recognizer?.destroy() } catch (_: Exception) { }
        recognizer = null
        active = false
        rms = 0f
    }

    /** Starts listening. False when it could not (then nothing is left running). [onFatal] is called later if the recogniser breaks while listening. */
    fun start(onFatal: () -> Unit): Boolean {
        release()
        if (!Store.voiceLive) { diag = ""; return false }
        cands = candidates()
        candIndex = 0
        diag = if (cands.isEmpty()) "no speech recogniser found on this phone. " else ""
        if (cands.isEmpty()) return false
        this.onFatal = onFatal
        done.setLength(0)
        partial = ""
        text = ""
        failures = 0
        fatalSent = false
        accumulated = 0L
        startedAt = System.currentTimeMillis()
        running = true
        paused = false
        pauseWake()
        if (!openCandidate()) {
            running = false
            release()
            resumeWake()
            return false
        }
        return true
    }

    fun pause() {
        if (!running || paused) return
        accumulated += System.currentTimeMillis() - startedAt
        paused = true
        try { recognizer?.stopListening() } catch (_: Exception) { }
    }

    fun resume() {
        if (!running || !paused) return
        paused = false
        failures = 0
        startedAt = System.currentTimeMillis()
        again(0)
    }

    /** Stops and gives the whole text. Waits a moment for the last words of a sentence that is still being finished. */
    suspend fun finish(): String {
        val r = recognizer
        if (running && !paused && active && r != null) {
            val w = CompletableDeferred<Unit>()
            waiting = w
            running = false
            try { r.stopListening() } catch (_: Exception) { }
            withTimeoutOrNull(900) { w.await() }
        }
        running = false
        waiting = null
        if (partial.isNotBlank()) {
            append(partial.trim())
            partial = ""
        }
        val out = done.toString().trim()
        release()
        resumeWake()
        return out
    }

    fun cancel() {
        running = false
        paused = false
        waiting?.complete(Unit)
        waiting = null
        release()
        resumeWake()
        done.setLength(0)
        partial = ""
        text = ""
    }
}

/** The words as she speaks them, above the recording bar. Only the last part is shown when it gets long. */
@Composable
fun LiveCaption(text: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(20.dp)
    val shown = if (text.length > 220) "…" + text.takeLast(220) else text
    Box(modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 8.dp)) {
        Box(Modifier.fillMaxWidth().clip(shape).glassBg(shape, cs.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Text(
                if (shown.isBlank()) stringResource(R.string.live_hint) else shown,
                style = MaterialTheme.typography.bodyLarge,
                color = if (shown.isBlank()) cs.onSurfaceVariant else cs.onSurface,
                maxLines = 5,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
