package app.shufang.reader.ui.navigation

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.result.contract.ActivityResultContract

/**
 * 日常「导入单本 / 多本电子书」选择器：
 * 优先使用 [Intent.ACTION_GET_CONTENT] 并携带电子书 MIME 类型与多选标记，
 * 让小米 HyperOS 自动唤起清爽的「安全访问」文件选择器。
 *
 * 若设备没有可响应 ACTION_GET_CONTENT 的选择器，调用方会回退到
 * `ActivityResultContracts.OpenMultipleDocuments()`（ACTION_OPEN_DOCUMENT）作为兼容兜底。
 */
internal class EbookContentPickerContract : ActivityResultContract<Unit, List<Uri>>() {

    override fun createIntent(context: Context, input: Unit): Intent =
        Intent(Intent.ACTION_GET_CONTENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, EBOOK_MIME_TYPES)
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }

    override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> {
        if (resultCode != Activity.RESULT_OK || intent == null) return emptyList()
        val results = LinkedHashSet<Uri>()
        val clip = intent.clipData
        if (clip != null) {
            for (index in 0 until clip.itemCount) {
                clip.getItemAt(index).uri?.let(results::add)
            }
        }
        intent.data?.let(results::add)
        return results.toList()
    }

    companion object {
        /**
         * 电子书与文档常见 MIME 类型；TYPE 保持 "*" 斜杠 "*" 以兼容仅按扩展名识别的电子书文件。
         * 网页应用 / HTML 已改由「网页」Tab 的 + 弹层导入，不再在书架选择器里提供 text/html。
         */
        private val EBOOK_MIME_TYPES = arrayOf(
            "application/epub+zip",
            "application/pdf",
            "text/plain",
            "text/markdown",
            "application/x-fictionbook+xml",
            "application/vnd.comicbook+zip",
            "application/x-mobipocket-ebook",
            "application/vnd.amazon.ebook",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/msword",
            "application/zip",
            "application/octet-stream"
        )
    }
}
