package com.candyai

import android.content.Context

/** Per-chat choice from the + menu: whether Candy may search the web (on unless switched off). */
object ChatOpts {
    private fun sp() = Store.context().getSharedPreferences("candy_chat_opts", Context.MODE_PRIVATE)
    fun search(id: String?): Boolean = id == null || !sp().getBoolean("nosearch_$id", false)
    fun save(id: String?, on: Boolean) {
        if (id == null) return
        sp().edit().apply { if (on) remove("nosearch_$id") else putBoolean("nosearch_$id", true) }.apply()
    }
}
