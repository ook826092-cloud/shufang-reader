package app.shufang.reader.util.markdown

import android.content.Context
import org.json.JSONObject

/** Per-book persisted checkbox state for md-engine task lists (`- [ ]` / `- [x]`). */
object MarkdownTaskStateStore {
    private const val PREFS = "shufang_md_engine_tasks"
    private const val MAX_ENTRIES = 4096

    fun load(context: Context, bookId: String): Map<Int, Boolean> {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(bookId, null) ?: return emptyMap()
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        val result = LinkedHashMap<Int, Boolean>()
        val keys = json.keys()
        while (keys.hasNext() && result.size < MAX_ENTRIES) {
            val key = keys.next()
            val id = key.toIntOrNull() ?: continue
            result[id] = json.optBoolean(key, false)
        }
        return result
    }

    fun save(context: Context, bookId: String, states: Map<Int, Boolean>) {
        val json = JSONObject()
        states.entries.take(MAX_ENTRIES).forEach { (id, checked) -> json.put(id.toString(), checked) }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(bookId, json.toString()).apply()
    }
}

/** Global md-engine safety switches (all default to the conservative value). */
object MarkdownEnginePrefs {
    private const val PREFS = "shufang_md_engine_prefs"
    private const val KEY_EXTERNAL_IMAGES = "external_images_enabled"

    /** External HTTPS images stay off until the reader explicitly turns them on. */
    fun externalImagesEnabled(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_EXTERNAL_IMAGES, false)

    fun setExternalImagesEnabled(context: Context, enabled: Boolean) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_EXTERNAL_IMAGES, enabled).apply()
    }
}
