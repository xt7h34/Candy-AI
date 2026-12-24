package com.candyai

import android.content.Context
import android.util.Log
import android.widget.Toast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * A note Candy prepared for the developer ("the capsule is broken"). It is only sent after the person pressed "do it" on the card,
 * and it carries what Candy wrote, the app version, the phone model, and the last error the app noticed (if any).
 * No chats, no names, no account. It goes to the same place as crash reports (the server's /crash, read with "node crashes.js").
 */
internal object DevReport {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** What will be sent, so the card can show it. */
    fun compose(ctx: Context, text: String): String = buildString {
        append("[candy-report]\n")
        append(CrashReporter.header(ctx.applicationContext))
        append("\nالبلاغ: ").append(text.take(600)).append('\n')
        Store.lastError.takeIf { it.isNotBlank() }?.let { append("\nآخر خطأ في التطبيق: ").append(it).append('\n') }
    }

    fun send(ctx: Context, text: String): Boolean {
        val app = ctx.applicationContext
        val body = compose(app, text)
        scope.launch {
            try {
                Api.sendCrash(body)
                kotlinx.coroutines.withContext(Dispatchers.Main) { Toast.makeText(app, R.string.agent_report_sent, Toast.LENGTH_LONG).show() }
            } catch (e: Exception) {
                Log.w("DevReport", "failed", e)
                Store.lastError = "report: " + e.javaClass.simpleName
                kotlinx.coroutines.withContext(Dispatchers.Main) { Toast.makeText(app, R.string.agent_report_failed, Toast.LENGTH_LONG).show() }
            }
        }
        return true
    }
}
