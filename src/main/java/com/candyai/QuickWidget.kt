package com.candyai

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Home screen: ask, take a photo, or record, in one tap. */
class QuickWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.quick_widget)
        val buttons = listOf(R.id.quick_ask to "ask", R.id.quick_snap to "snap", R.id.quick_record to "record")
        buttons.forEachIndexed { n, (id, what) ->
            val open = Intent(context, MainActivity::class.java)
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra("quick", what).putExtra("quick_key", Quick.key(context))
            views.setOnClickPendingIntent(id, PendingIntent.getActivity(context, 7100 + n, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        for (id in ids) manager.updateAppWidget(id, views)
    }
}

/** What a widget button asked for, waiting for the chat screen. */
object Quick {
    var waiting by mutableStateOf("")

    /** Only our own widget knows this, so no other app can start the camera or the microphone through us. */
    fun key(context: Context): String {
        val prefs = context.getSharedPreferences("quick", Context.MODE_PRIVATE)
        return prefs.getString("key", null) ?: java.util.UUID.randomUUID().toString().also { prefs.edit().putString("key", it).apply() }
    }

    fun fromIntent(context: Context, intent: Intent?) {
        val what = intent?.getStringExtra("quick") ?: return
        if (intent.getStringExtra("quick_key") == key(context)) waiting = what
    }
}
