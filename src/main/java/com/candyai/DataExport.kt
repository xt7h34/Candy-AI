package com.candyai

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.time.LocalDate

/** Saves the exported data as a file and opens the share sheet (save to Files, Drive, send...). */
object DataExport {
    fun share(ctx: Context, json: String) {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles()?.filter { it.name.startsWith("candy-data-") }?.forEach { it.delete() }
        val file = File(dir, "candy-data-${LocalDate.now()}.json")
        file.writeText(json)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".updates", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
