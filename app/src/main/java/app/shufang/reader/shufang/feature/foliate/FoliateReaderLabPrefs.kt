package app.shufang.reader.shufang.feature.foliate

import android.content.Context
import androidx.core.content.edit
import app.shufang.reader.domain.model.BookFormat

/**
 * M3 #50：阅读内核实验室开关持久化（独立 SharedPreferences，不侵入 DataStore 主偏好）。
 *
 * 只保存一个全局开关；关闭即回退默认原生阅读内核（冷回退，零迁移成本）。
 * 支持格式与 foliate-js 薄桥接的 [FoliateBookFormat] 保持一致（PDF / DOCX / TXT / Markdown 不在范围内）。
 */
object FoliateReaderLabPrefs {
    const val PREFS_NAME = "shufang_foliate_lab"
    const val KEY_ENABLED = "use_foliate_engine"

    private val SUPPORTED_APP_FORMATS = setOf(
        BookFormat.EPUB,
        BookFormat.MOBI,
        BookFormat.AZW,
        BookFormat.AZW3,
        BookFormat.FB2
    )

    private val REQUIRED_ASSETS = listOf(
        "foliate_fallback/index.html",
        "foliate_fallback/foliate-bridge.js",
        "foliate_fallback/vendor/foliate-js/view.js"
    )

    fun isSupported(format: BookFormat?): Boolean = format != null && format in SUPPORTED_APP_FORMATS

    /** 资源包是否真的随 APK 打包（三个关键入口都存在才算内置）。 */
    fun isBundled(context: Context): Boolean = REQUIRED_ASSETS.all { assetExists(context, it) }

    private fun assetExists(context: Context, path: String): Boolean = runCatching {
        context.applicationContext.assets.open(path).use { true }
    }.getOrDefault(false)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit { putBoolean(KEY_ENABLED, enabled) }
    }

    /** 传给网页桥接 openBook 的 format 提示。 */
    fun formatHint(format: BookFormat?): String = when (format) {
        BookFormat.MOBI, BookFormat.AZW -> "mobi"
        BookFormat.AZW3 -> "azw3"
        BookFormat.FB2 -> "fb2"
        else -> "epub"
    }

    fun extensionFor(format: BookFormat?): String = when (format) {
        BookFormat.MOBI -> "mobi"
        BookFormat.AZW -> "azw"
        BookFormat.AZW3 -> "azw3"
        BookFormat.FB2 -> "fb2"
        else -> "epub"
    }

    fun mimeTypeFor(format: BookFormat?): String = when (format) {
        BookFormat.MOBI, BookFormat.AZW -> "application/x-mobipocket-ebook"
        BookFormat.AZW3 -> "application/vnd.amazon.mobi8-ebook"
        BookFormat.FB2 -> "application/x-fictionbook+xml"
        else -> "application/epub+zip"
    }

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
