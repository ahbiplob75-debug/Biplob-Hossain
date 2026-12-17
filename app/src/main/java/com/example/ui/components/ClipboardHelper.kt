package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

object StudioClipboardHelper {
    fun copyText(context: Context, label: String, text: String): Boolean {
        if (text.isBlank()) return false
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return false
            cm.setPrimaryClip(ClipData.newPlainText(label, text))
            true
        }.getOrDefault(false)
    }

    fun pasteText(context: Context): String? {
        return runCatching {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
            val clip = cm.primaryClip ?: return null
            if (clip.itemCount == 0) return null
            clip.getItemAt(0).coerceToText(context)?.toString()?.takeIf { it.isNotEmpty() }
        }.getOrNull()
    }
}
