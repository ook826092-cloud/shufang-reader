package app.shufang.reader.util.markdown

import android.content.Context
import androidx.core.content.edit
import org.json.JSONObject

/**
 * Per-book persisted checkbox state for md-engine task lists (`- [ ]` / `- [x]`).
 *
 * Keys are content-derived task keys emitted by the engine (`t:<normalized text>#<occurrence>`)
 * rather than numeric positions, so inserting or removing a task when the Markdown source is
 * updated never moves a checkmark onto a different task.
 */
object MarkdownTaskStateStore {
    private const val PREFS = "shufang_md_engine_tasks"
    private const val MAX_ENTRIES = 4096
    private const val MAX_BOOKS = 512
    private const val KEY_PREFIX = "t:"

    fun load(context: Context, bookId: String): Map<String, Boolean> {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(bookId, null) ?: return emptyMap()
        return decode(raw)
    }

    fun save(context: Context, bookId: String, states: Map<String, Boolean>) {
        val json = JSONObject()
        states.entries.filter { (key, _) -> key.startsWith(KEY_PREFIX) }
            .take(MAX_ENTRIES)
            .forEach { (key, checked) -> json.put(key, checked) }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { putString(bookId, json.toString()) }
    }

    /** Removes persisted checkbox state when a book is deleted. */
    fun clear(context: Context, bookId: String) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit { remove(bookId) }
    }

    /** Snapshot of every persisted book's states, used by portable backup/restore. */
    fun exportAll(context: Context): Map<String, Map<String, Boolean>> {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val result = LinkedHashMap<String, Map<String, Boolean>>()
        prefs.all.forEach { (bookId, value) ->
            if (result.size < MAX_BOOKS && value is String) {
                val decoded = decode(value)
                if (decoded.isNotEmpty()) result[bookId] = decoded
            }
        }
        return result
    }

    /** Replaces all persisted task states (full restore / replace sync). */
    fun replaceAll(context: Context, states: Map<String, Map<String, Boolean>>) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit {
            clear()
            states.entries.take(MAX_BOOKS).forEach { (bookId, bookStates) ->
                val json = JSONObject()
                bookStates.entries.filter { (key, _) -> key.startsWith(KEY_PREFIX) }
                    .take(MAX_ENTRIES)
                    .forEach { (key, checked) -> json.put(key, checked) }
                putString(bookId, json.toString())
            }
        }
    }

    /** Merges remote task states into local ones without dropping local-only books or keys. */
    fun mergeAll(context: Context, states: Map<String, Map<String, Boolean>>) {
        states.entries.take(MAX_BOOKS).forEach { (bookId, remote) ->
            val merged = LinkedHashMap(load(context, bookId))
            remote.filterKeys { it.startsWith(KEY_PREFIX) }.forEach { (key, checked) -> merged[key] = checked }
            if (merged.isNotEmpty()) save(context, bookId, merged)
        }
    }

    private fun decode(raw: String): Map<String, Boolean> {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
        val result = LinkedHashMap<String, Boolean>()
        val keys = json.keys()
        while (keys.hasNext() && result.size < MAX_ENTRIES) {
            val key = keys.next()
            if (!key.startsWith(KEY_PREFIX)) continue
            result[key] = json.optBoolean(key, false)
        }
        return result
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
