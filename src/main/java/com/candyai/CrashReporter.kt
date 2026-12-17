package com.candyai

import android.app.Application
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/** The app's own class: it only exists to get the crash catcher in place before anything else runs. */
class CandyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashReporter.install(this)
    }
}

/**
 * When the app crashes, the reason is written to a small file. The next time it opens, the person is asked whether to send it
 * (or it is sent / dropped by itself, as chosen in the settings). It has the app version, the phone model, the Android version
 * and the error with its stack; nothing from the chats is added on purpose.
 */
object CrashReporter {
    private const val FILE = "last_crash.txt"

    /** The first lines of every report: app version, phone and Android. No name, no account, no chat. */
    fun header(app: Context): String = try {
        @Suppress("DEPRECATION")
        val pkg = app.packageManager.getPackageInfo(app.packageName, 0)
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= 28) pkg.longVersionCode else pkg.versionCode.toLong()
        "version: ${pkg.versionName} ($code)\ndevice: ${Build.MANUFACTURER} ${Build.MODEL}\nandroid: ${Build.VERSION.RELEASE} (sdk ${Build.VERSION.SDK_INT})\n"
    } catch (_: Throwable) { "version: ?\n" }

    fun install(app: Application) {
        val header = header(app)
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                val sw = StringWriter()
                error.printStackTrace(PrintWriter(sw))
                val text = (header + "thread: ${thread.name}\n\n" + sw.toString()).take(8000)
                File(app.filesDir, FILE).writeText(text)
            } catch (_: Throwable) { }
            previous?.uncaughtException(thread, error)
        }
    }

    fun pending(ctx: Context): String? =
        try { File(ctx.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() } } catch (_: Throwable) { null }

    fun clear(ctx: Context) {
        try { File(ctx.filesDir, FILE).delete() } catch (_: Throwable) { }
    }
}

/** Shown once after a crash. Mode (settings): 0 ask, 1 send by itself, 2 never send (just drop it). */
@Composable
fun CrashPrompt() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var report by remember { mutableStateOf(CrashReporter.pending(ctx)) }
    var hidden by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    val mode = remember { Store.crashMode }
    val r = report ?: return
    LaunchedEffect(r) {
        when (mode) {
            1 -> {
                try { Api.sendCrash(r); CrashReporter.clear(ctx); report = null } catch (_: Exception) { }
            }
            2 -> { CrashReporter.clear(ctx); report = null }
        }
    }
    if (mode != 0 || hidden) return
    AlertDialog(
        onDismissRequest = { hidden = true },
        title = { Text(stringResource(R.string.crash_title)) },
        text = {
            Column {
                Text(stringResource(R.string.crash_body))
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { details = !details }) { Text(stringResource(if (details) R.string.crash_hide else R.string.crash_show)) }
                if (details) {
                    Text(r, fontFamily = FontFamily.Monospace, fontSize = 10.sp, maxLines = 14, overflow = TextOverflow.Ellipsis)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    try {
                        Api.sendCrash(r)
                        CrashReporter.clear(ctx)
                        report = null
                    } catch (_: Exception) {
                        Toast.makeText(ctx, ctx.getString(R.string.crash_failed), Toast.LENGTH_LONG).show()
                        hidden = true
                    }
                }
            }) { Text(stringResource(R.string.crash_send)) }
        },
        dismissButton = {
            TextButton(onClick = { CrashReporter.clear(ctx); report = null }) { Text(stringResource(R.string.crash_drop)) }
        },
    )
}
