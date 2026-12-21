@file:Suppress("MagicNumber", "MaxLineLength", "LongMethod", "LongParameterList", "CyclomaticComplexMethod", "TooManyFunctions")

package app.shufang.reader.shufang.feature.toolbox

import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.Note

// Created by 随身书房 (2026-12-21): M3 工具箱 —— Issue #41 一键复制 AI 上下文块（纯本地、零网络）。
// 全部文案通过 strings.xml 注入，本包内的纯逻辑类不写任何硬编码用户可见中文。

/** 组装范围：整本书 / 当前章节 / 自选笔记与高亮。 */
enum class AiContextScope {
    BOOK,
    CHAPTER,
    SELECTION
}

/** 工具箱里的书籍候选项：附带可见笔记数量与最近一条笔记时间，用于稳定排序。 */
data class AiContextBookOption(
    val book: Book,
    val noteCount: Int,
    val latestNoteAt: Long
)

/** 章节候选项：只列出带有笔记或高亮的章节。 */
data class AiContextChapterOption(
    val chapterIndex: Int,
    val title: String,
    val count: Int
)

/**
 * 生成 AI 上下文块所需的全部用户文案。
 *
 * 与 [app.shufang.reader.ui.bookshelf.BookNotesExportLabels] 同一模式：中文集中在
 * `app/src/main/res/values/strings.xml`，由 ViewModel 读取后注入，纯逻辑层只负责排版。
 */
data class AiContextBlockLabels(
    val docTitle: String,
    val fieldBook: String,
    val fieldAuthor: String,
    val fieldScope: String,
    val fieldNotice: String,
    val notice: String,
    val scopeBook: (Int) -> String,
    val scopeChapter: (String, Int) -> String,
    val scopeSelection: (Int) -> String,
    val unknownAuthor: String,
    val untitledBook: String,
    val chapterNumber: (Int) -> String,
    val pageNumber: (Int) -> String,
    val markHighlight: String,
    val markUnderline: String,
    val markNote: String,
    val markAnnotation: String,
    val labelMyNote: String,
    val labelTags: String,
    val labelCitation: String,
    val labelPhotos: String,
    val photoCount: (Int) -> String,
    val positionRange: (Int, Int) -> String,
    val progress: (Int) -> String,
    val emptyExcerpt: String,
    val endNotice: String
)

/** 工具箱列表里的一条笔记或高亮展示项。 */
data class ToolboxNoteItem(
    val note: Note,
    val chapterTitle: String,
    val kindLabel: String,
    val citationLine: String
)
