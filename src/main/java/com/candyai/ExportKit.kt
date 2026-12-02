package com.candyai

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Turning a conversation into a text file or a PDF and handing it to the share sheet. */
object ExportKit {
    private fun stamp(at: Long): String =
        java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT).format(java.util.Date(at))

    private fun who(ctx: Context, m: AiMsg) = when {
        m.author != null -> m.author.name.ifBlank { m.author.username.ifBlank { ctx.getString(R.string.export_you) } }
        m.mine -> ctx.getString(R.string.export_you)
        else -> ctx.getString(R.string.ai_name)
    }

    private fun keep(msgs: List<AiMsg>) = msgs.filter { (it.mine || it.n > 0) && (it.text.isNotBlank() || it.atts.isNotEmpty()) }

    private fun body(ctx: Context, m: AiMsg): String {
        val t = aiPlain(m.text)
        val pics = m.atts.count { it.kind == "image" }
        return if (pics > 0) (t + "\n[" + ctx.getString(R.string.export_pictures, pics) + "]").trim() else t
    }

    fun toText(ctx: Context, title: String, msgs: List<AiMsg>): String {
        val sb = StringBuilder()
        sb.append(title).append("\n").append("=".repeat(minOf(title.length, 40).coerceAtLeast(8))).append("\n\n")
        for (m in keep(msgs)) {
            sb.append(who(ctx, m)).append(" · ").append(stamp(m.at)).append("\n").append(body(ctx, m)).append("\n\n")
        }
        return sb.toString().trimEnd() + "\n"
    }

    private fun fileName(title: String, ext: String): String {
        val base = title.replace(Regex("[\\\\/:*?\"<>|\\n]"), " ").trim().take(40).ifBlank { "candy" }
        return "$base.$ext"
    }

    private fun toPdfFile(ctx: Context, title: String, msgs: List<AiMsg>, out: File) {
        val pageW = 595
        val pageH = 842
        val margin = 40
        val width = pageW - margin * 2
        val doc = PdfDocument()
        var pageNo = 0
        var page: PdfDocument.Page? = null
        var y = margin.toFloat()

        fun newPage() {
            page?.let { doc.finishPage(it) }
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
            y = margin.toFloat()
        }

        fun paint(size: Float, bold: Boolean, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }

        fun draw(text: String, p: TextPaint, gap: Float) {
            if (text.isEmpty()) return
            if (page == null) newPage()
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, p, width)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_LTR)
                .setLineSpacing(3f, 1f)
                .build()
            var first = 0
            while (first < layout.lineCount) {
                val room = pageH - margin - y
                var last = first - 1
                while (last + 1 < layout.lineCount && layout.getLineBottom(last + 1) - layout.getLineTop(first) <= room) last++
                if (last < first) {
                    newPage()
                    continue
                }
                val top = layout.getLineTop(first)
                val bottom = layout.getLineBottom(last)
                val canvas = page!!.canvas
                canvas.save()
                canvas.translate(margin.toFloat(), y - top)
                canvas.clipRect(0f, top.toFloat(), width.toFloat(), bottom.toFloat())
                layout.draw(canvas)
                canvas.restore()
                y += (bottom - top)
                first = last + 1
                if (first < layout.lineCount) newPage()
            }
            y += gap
        }

        newPage()
        draw(title, paint(20f, true, Color.BLACK), 14f)
        for (m in keep(msgs)) {
            val headColor = if (m.mine) Color.rgb(201, 58, 94) else Color.rgb(90, 53, 115)
            draw(who(ctx, m) + " · " + stamp(m.at), paint(11f, true, headColor), 3f)
            draw(body(ctx, m), paint(13f, false, Color.rgb(30, 20, 25)), 16f)
        }
        page?.let { doc.finishPage(it) }
        out.outputStream().use { doc.writeTo(it) }
        doc.close()
    }

    /** Builds the file and opens the share sheet. False when something went wrong. */
    suspend fun run(ctx: Context, title: String, msgs: List<AiMsg>, pdf: Boolean): Boolean {
        val shown = title.ifBlank { ctx.getString(R.string.export_default_title) }
        val file = withContext(Dispatchers.IO) {
            try {
                val dir = File(ctx.cacheDir, "share").apply {
                    mkdirs()
                    listFiles()?.forEach { it.delete() }
                }
                val f = File(dir, fileName(shown, if (pdf) "pdf" else "txt"))
                if (pdf) toPdfFile(ctx, shown, msgs, f) else f.writeText(toText(ctx, shown, msgs), Charsets.UTF_8)
                f
            } catch (_: Exception) {
                null
            } catch (_: OutOfMemoryError) {
                null
            }
        } ?: return false
        return try {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.updates", file)
            val send = Intent(Intent.ACTION_SEND).apply {
                type = if (pdf) "application/pdf" else "text/plain"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, shown)
                clipData = ClipData.newRawUri("", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION))
            true
        } catch (_: Exception) {
            false
        }
    }
}

/** "Export the conversation as...": a text file or a PDF. */
@Composable
fun ExportChoiceDialog(onText: () -> Unit, onPdf: () -> Unit, onDismiss: () -> Unit) {
    val c = LocalCandy.current
    AlertDialog(
        modifier = Modifier.glassDialog(AlertDialogDefaults.shape),
        onDismissRequest = onDismiss,
        containerColor = glassContainer(c.surface),
        titleContentColor = c.text,
        title = { Text(stringResource(R.string.export_title)) },
        text = {
            Column {
                for ((label, action) in listOf(stringResource(R.string.export_pdf) to onPdf, stringResource(R.string.export_text) to onText)) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = c.text,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = action).padding(horizontal = 8.dp, vertical = 14.dp),
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = c.subtext) } },
    )
}
