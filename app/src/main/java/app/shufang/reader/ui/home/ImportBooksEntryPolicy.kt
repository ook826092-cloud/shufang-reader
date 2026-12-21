package app.shufang.reader.ui.home

import androidx.annotation.StringRes
import app.shufang.reader.R

/** 「导入」中频弹层的入口标识（渲染与回调按此分发）。 */
enum class ImportSheetEntryId {
    SELECT_FILES,
    AUTHORIZE_DIRECTORY,
    FOLDER_BOOKS,
    WEBDAV,
    OPDS,
    MARKDOWN_NEW,
    MARKDOWN_OPEN
}

enum class ImportSheetSectionId { IMPORT, MARKDOWN }

data class ImportSheetEntry(
    val id: ImportSheetEntryId,
    @StringRes val labelRes: Int
)

data class ImportSheetSection(
    val id: ImportSheetSectionId,
    @StringRes val headerRes: Int?,
    val entries: List<ImportSheetEntry>
)

/**
 * 「导入」中频弹层的单一入口清单：先保留原有 5 个导入方式，再以独立分组挂出
 * 新建 Markdown 文档 / 打开并编辑 .md 文件（消灭 MarkdownEditorLauncher 零入口孤岛）。
 * 纯逻辑清单，顺序与文案资源由 JVM 单测锁定。
 */
object ImportBooksEntryPolicy {
    val sections: List<ImportSheetSection> = listOf(
        ImportSheetSection(
            id = ImportSheetSectionId.IMPORT,
            headerRes = null,
            entries = listOf(
                ImportSheetEntry(ImportSheetEntryId.SELECT_FILES, R.string.import_select_files),
                ImportSheetEntry(ImportSheetEntryId.AUTHORIZE_DIRECTORY, R.string.import_authorize_directory),
                ImportSheetEntry(ImportSheetEntryId.FOLDER_BOOKS, R.string.import_select_folder_books),
                ImportSheetEntry(ImportSheetEntryId.WEBDAV, R.string.import_webdav),
                ImportSheetEntry(ImportSheetEntryId.OPDS, R.string.import_opds)
            )
        ),
        ImportSheetSection(
            id = ImportSheetSectionId.MARKDOWN,
            headerRes = R.string.import_section_markdown,
            entries = listOf(
                ImportSheetEntry(ImportSheetEntryId.MARKDOWN_NEW, R.string.import_markdown_new),
                ImportSheetEntry(ImportSheetEntryId.MARKDOWN_OPEN, R.string.import_markdown_open)
            )
        )
    )

    val entries: List<ImportSheetEntry>
        get() = sections.flatMap { it.entries }
}
