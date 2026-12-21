@file:Suppress("MagicNumber", "MaxLineLength", "ReturnCount")

package app.shufang.reader.shufang.feature.markdowneditor

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.repository.BookRepository
import app.shufang.reader.util.markdown.MarkdownSnapshotStore
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 供阅读器（只有 bookId）查询书籍来源 URI 的轻量 Hilt 入口，与 WidgetDataEntryPoint 同款。 */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface MarkdownEditEntryPoint {
    fun bookRepository(): BookRepository
}

/** 一次「编辑 Markdown」点击的落地方案：模式 + 待启动的编辑器 Intent（不可用时为 null）。 */
internal data class MarkdownEditPlan(
    val mode: MarkdownEditMode,
    val intent: Intent?
)

/** 把阅读器 / 书架长按菜单接到 [MarkdownEditorLauncher] 的共用桥接（判定逻辑在 MarkdownEditEntryPolicy）。 */
internal object MarkdownEditEntry {

    suspend fun loadBook(context: Context, bookId: String): Book? = withContext(Dispatchers.IO) {
        runCatching {
            EntryPointAccessors.fromApplication(
                context.applicationContext,
                MarkdownEditEntryPoint::class.java
            ).bookRepository().getBookById(bookId)
        }.getOrNull()
    }

    /** 快照 manifest 里的原始文件名优先，其次标题，最后回退调用方给的默认值。 */
    fun displayTitle(documentPath: String, fallback: String): String {
        val manifest = runCatching { MarkdownSnapshotStore.manifest(File(documentPath)) }.getOrNull()
        return manifest?.optString("originalName")?.takeIf { it.isNotBlank() }
            ?: manifest?.optString("title")?.takeIf { it.isNotBlank() }
            ?: fallback
    }

    fun buildPlan(context: Context, title: String, sourceUri: String?, snapshotPath: String): MarkdownEditPlan {
        val writableSource = sourceUri?.takeIf { isPersistedWritable(context, it) }
        val snapshotText = if (writableSource != null) null else readSnapshot(snapshotPath)
        val mode = MarkdownEditEntryPolicy.resolveMode(
            sourceWritable = writableSource != null,
            snapshotReadable = snapshotText != null
        )
        val intent = when {
            writableSource != null && mode == MarkdownEditMode.IN_PLACE ->
                MarkdownEditorLauncher.openDocumentIntent(context, writableSource.toUri())
            mode == MarkdownEditMode.SAVE_AS_COPY ->
                MarkdownEditorLauncher.editBeforeImportIntent(context, title, snapshotText.orEmpty())
            else -> null
        }
        return MarkdownEditPlan(mode = mode, intent = intent)
    }

    /** 只有拿到持久化「读 + 写」授权的 SAF 源（或可写的本地文件）才允许就地保存。 */
    fun isPersistedWritable(context: Context, rawUri: String): Boolean {
        val uri = runCatching { rawUri.toUri() }.getOrNull() ?: return false
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val path = uri.path ?: return false
            return runCatching { File(path).let { it.isFile && it.canWrite() } }.getOrDefault(false)
        }
        return runCatching {
            context.contentResolver.persistedUriPermissions.any { permission ->
                permission.uri == uri && permission.isReadPermission && permission.isWritePermission
            }
        }.getOrDefault(false)
    }

    private fun readSnapshot(path: String): String? {
        val file = File(path)
        if (!file.isFile) return null
        if (file.length() > MarkdownDocumentIo.MAX_DOCUMENT_BYTES) return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }
}
