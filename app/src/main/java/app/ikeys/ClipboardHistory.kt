package app.ikeys

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray

/** История копирований: последние текстовые фрагменты, хранится только на устройстве. */
class ClipboardHistory(context: Context) {
    private val prefs = context.getSharedPreferences("clipboard", Context.MODE_PRIVATE)

    val items = mutableStateListOf<String>()

    init {
        val raw = prefs.getString(KEY, null)
        if (raw != null) {
            runCatching {
                val array = JSONArray(raw)
                for (i in 0 until array.length()) items.add(array.getString(i))
            }
        }
    }

    fun add(text: String) {
        if (text.isBlank()) return
        items.remove(text)
        items.add(0, text)
        while (items.size > MAX_ITEMS) items.removeAt(items.lastIndex)
        save()
    }

    fun clear() {
        items.clear()
        save()
    }

    private fun save() {
        prefs.edit().putString(KEY, JSONArray(items.toList()).toString()).apply()
    }

    private companion object {
        const val KEY = "items"
        const val MAX_ITEMS = 30
    }
}
