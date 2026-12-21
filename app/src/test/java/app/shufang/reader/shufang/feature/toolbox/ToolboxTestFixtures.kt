@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.toolbox

import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.domain.model.Note

/** 与 `app/src/main/res/values/strings.xml` 中 `toolbox_ctx_*` 文案保持一致的测试标签。 */
internal val testLabels: AiContextBlockLabels = AiContextBlockLabels(
    docTitle = "AI 上下文块",
    fieldBook = "书名",
    fieldAuthor = "作者",
    fieldScope = "范围",
    fieldNotice = "说明",
    notice = "以下内容由「随身书房」在本地整理，仅为读者保存的原文摘录与个人笔记。",
    scopeBook = { count -> "整本书 · 共 $count 条" },
    scopeChapter = { chapter, count -> "当前章节 $chapter · 共 $count 条" },
    scopeSelection = { count -> "所选笔记与高亮 · 共 $count 条" },
    unknownAuthor = "未知作者",
    untitledBook = "未命名书籍",
    chapterNumber = { number -> "第 $number 章" },
    pageNumber = { number -> "第 $number 页" },
    markHighlight = "高亮",
    markUnderline = "划线",
    markNote = "笔记",
    markAnnotation = "标注",
    labelMyNote = "我的笔记",
    labelTags = "标签",
    labelCitation = "出处",
    labelPhotos = "照片",
    photoCount = { count -> "$count 张" },
    positionRange = { start, end -> "位置 $start–$end" },
    progress = { percent -> "全书进度 $percent%" },
    emptyExcerpt = "（无摘录文字）",
    endNotice = "以上为 AI 上下文块的全部内容，纯本地生成。"
)

internal fun testBook(
    id: String = "book-1",
    title: String = "朝闻道",
    author: String = "刘慈欣",
    format: BookFormat = BookFormat.EPUB,
    hidden: Boolean = false,
    createdAt: Long = 1L
): Book = Book(
    id = id,
    title = title,
    author = author,
    filePath = "/tmp/$id.epub",
    coverPath = null,
    format = format,
    lastReadTime = 100L,
    readingProgress = 0.24f,
    createdAt = createdAt,
    isHidden = hidden
)

internal fun testNote(
    id: Long,
    bookId: String = "book-1",
    chapterIndex: Int = 0,
    start: Int = 0,
    end: Int = 4,
    selectedText: String = "摘录",
    noteText: String = "",
    tags: List<String> = emptyList(),
    type: String = "highlight",
    progress: Float? = null,
    photos: List<String> = emptyList(),
    createdAt: Long = id
): Note = Note(
    id = id,
    bookId = bookId,
    chapterIndex = chapterIndex,
    startPosition = start,
    endPosition = end,
    selectedText = selectedText,
    note = noteText,
    color = "#FFEB3B",
    createdAt = createdAt,
    type = type,
    tags = tags,
    bookProgress = progress,
    photos = photos
)
