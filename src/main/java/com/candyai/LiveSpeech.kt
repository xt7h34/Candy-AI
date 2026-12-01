package com.candyai

import android.content.ComponentName
import android.content.Context
import android.content.Intent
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

    /** The phone's recogniser, but never Candy's own (it is only a placeholder that lets her be the assistant app). Google's one comes first. */
    @Suppress("DEPRECATION")
    private fun pickService(): ComponentName? {
        val found = try {
            context.packageManager.queryIntentServices(Intent(RecognitionService.SERVICE_INTERFACE), 0)
                .mapNotNull { it.serviceInfo }
                .filter { it.packageName != context.packageName }
        } catch (e: Exception) {
            emptyList()
        }
        val best = found.firstOrNull { it.packageName == "com.google.android.googlequicksearchbox" }
            ?: found.firstOrNull { it.packageName.startsWith("com.google") }
            ?: found.firstOrNull()
        return best?.let { ComponentName(it.packageName, it.name) }
    }

    fun available(): Boolean = pickService() != null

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
                if (got == null && ++failures > 8) fatal() else again(150)
            }
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> {
                if (++failures > 3) fatal() else recreateAndListen(350)
            }
            else -> fatal()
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
        main.postDelayed({ if (running && !paused && !listen()) fatal() }, delayMs)
    }

    private fun recreateAndListen(delayMs: Long) {
        main.postDelayed({
            if (!running || paused) return@postDelayed
            try { recognizer?.destroy() } catch (_: Exception) { }
            recognizer = null
            val comp = pickService()
            val r = try { if (comp == null) null else SpeechRecognizer.createSpeechRecognizer(context, comp) } catch (e: Exception) { null }
            if (r == null) {
                fatal()
            } else {
                r.setRecognitionListener(listener)
                recognizer = r
                if (!listen()) fatal()
            }
        }, delayMs)
    }

    private fun fatal() {
        if (fatalSent) return
        fatalSent = true
        running = false
        active = false
        try { recognizer?.cancel() } catch (_: Exception) { }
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
        val comp = pickService() ?: return false
        val r = try { SpeechRecognizer.createSpeechRecognizer(context, comp) } catch (e: Exception) { return false }
        r.setRecognitionListener(listener)
        recognizer = r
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
        if (!listen()) {
            running = false
            release()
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
        return out
    }

    fun cancel() {
        running = false
        paused = false
        waiting?.complete(Unit)
        waiting = null
        release()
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
