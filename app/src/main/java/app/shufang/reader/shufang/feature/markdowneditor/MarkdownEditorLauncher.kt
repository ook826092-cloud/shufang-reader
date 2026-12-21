package app.shufang.reader.shufang.feature.markdowneditor

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.UUID

/**
 * 原生 Markdown 编辑器的统一入口契约：
 * - [newDocumentIntent]：新建空白 `.md`；
 * - [openDocumentIntent]：打开本地 SAF 文档并保存回原文件；
 * - [editBeforeImportIntent]：导入书架前先编辑一段 Markdown，保存后经 `setResult` 返回正文与 URI。
 */
object MarkdownEditorLauncher {
    const val EXTRA_DOCUMENT_URI = "md_editor_document_uri"
    const val EXTRA_INITIAL_TEXT = "md_editor_initial_text"
    const val EXTRA_TITLE = "md_editor_title"
    const val EXTRA_DRAFT_KEY = "md_editor_draft_key"
    /** 新建文稿保存后自动收进书架，返回书架即可一键打开。 */
    const val EXTRA_ADD_TO_LIBRARY = "md_editor_add_to_library"
    const val EXTRA_RETURN_RESULT = "md_editor_return_result"
    const val EXTRA_RESULT_TEXT = "md_editor_result_text"
    const val EXTRA_RESULT_URI = "md_editor_result_uri"

    /** 打开 .md 时交给系统文件选择器的 MIME 过滤（部分文件管理器将 .md 标成 text/plain 或 octet-stream）。 */
    val OPEN_DOCUMENT_MIME_TYPES: Array<String> = arrayOf(
        "text/markdown",
        "text/x-markdown",
        "text/plain",
        "application/octet-stream"
    )

    private const val PREFIX_NEW = "new:"
    private const val PREFIX_URI = "uri:"
    private const val PREFIX_IMPORT = "import:"

    fun newDocumentIntent(context: Context, title: String? = null): Intent =
        baseIntent(context)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_ADD_TO_LIBRARY, true)
            .putExtra(EXTRA_DRAFT_KEY, PREFIX_NEW + UUID.randomUUID())

    fun openDocumentIntent(context: Context, uri: Uri): Intent =
        baseIntent(context)
            .putExtra(EXTRA_DOCUMENT_URI, uri.toString())
            .putExtra(EXTRA_DRAFT_KEY, PREFIX_URI + uri)

    fun editBeforeImportIntent(context: Context, title: String, markdown: String): Intent =
        baseIntent(context)
            .putExtra(EXTRA_TITLE, title)
            .putExtra(EXTRA_INITIAL_TEXT, markdown)
            .putExtra(EXTRA_RETURN_RESULT, true)
            .putExtra(EXTRA_DRAFT_KEY, PREFIX_IMPORT + UUID.randomUUID())

    private fun baseIntent(context: Context): Intent =
        Intent(context, MarkdownEditorActivity::class.java)
}
