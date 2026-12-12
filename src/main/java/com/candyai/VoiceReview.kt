package com.candyai

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Reads the review out loud with the phone's own speech engine (no network, no cost): the teacher's question, then her reply and the model answer.
 * [speak] returns when the sentence is finished, and stops reading if the caller is cancelled (next card, voice turned off).
 */
class VoiceReader(context: Context) {
    private var tts: TextToSpeech? = null
    private val ready = CompletableDeferred<Boolean>()

    init {
        tts = TextToSpeech(context.applicationContext) { status -> ready.complete(status == TextToSpeech.SUCCESS) }
    }

    /** Takes out what sounds odd aloud: markdown marks, emoji and long runs of symbols. */
    private fun clean(s: String) = s.replace(Regex("[*_`#>|~]"), " ").replace(Regex("[\\p{So}\\p{Cs}]"), " ").replace(Regex("\\s+"), " ").trim()

    suspend fun speak(text: String, arabic: Boolean) {
        if (!ready.await()) return
        val t = tts ?: return
        val say = clean(text)
        if (say.isEmpty()) return
        try { t.language = Locale(if (arabic) "ar" else "en") } catch (_: Exception) { }
        suspendCancellableCoroutine<Unit> { cont ->
            val id = UUID.randomUUID().toString()
            t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { if (utteranceId == id && cont.isActive) cont.resume(Unit) }
            })
            cont.invokeOnCancellation { try { t.stop() } catch (_: Exception) { } }
            if (t.speak(say, TextToSpeech.QUEUE_FLUSH, null, id) != TextToSpeech.SUCCESS && cont.isActive) cont.resume(Unit)
        }
    }

    fun stop() { try { tts?.stop() } catch (_: Exception) { } }

    fun shutdown() {
        try { tts?.stop(); tts?.shutdown() } catch (_: Exception) { }
        tts = null
    }
}
