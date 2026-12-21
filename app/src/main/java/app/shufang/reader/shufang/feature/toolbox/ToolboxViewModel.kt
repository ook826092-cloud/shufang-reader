@file:Suppress("MagicNumber", "MaxLineLength", "LongMethod", "LongParameterList", "CyclomaticComplexMethod", "TooManyFunctions")

package app.shufang.reader.shufang.feature.toolbox

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.shufang.reader.R
import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.Note
import app.shufang.reader.domain.repository.BookRepository
import app.shufang.reader.domain.repository.ReadingRepository
import app.shufang.reader.ui.bookshelf.BookNotesExportBuilder
import app.shufang.reader.ui.bookshelf.NotesExportBook
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 工具箱页面的完整 UI 状态（只读快照，全部由 [ToolboxViewModel] 推导）。 */
data class ToolboxUiState(
    val isLoading: Boolean = true,
    val hasBooks: Boolean = false,
    val books: List<AiContextBookOption> = emptyList(),
    val selectedBookId: String? = null,
    val selectedBookTitle: String = "",
    val selectedBookAuthor: String = "",
    val chapters: List<AiContextChapterOption> = emptyList(),
    val selectedChapterIndex: Int? = null,
    val selectedChapterTitle: String = "",
    val entries: List<ToolboxNoteItem> = emptyList(),
    val scope: AiContextScope = AiContextScope.BOOK,
    val selectedNoteIds: Set<Long> = emptySet(),
    val previewMarkdown: String = "",
    val copyCount: Int = 0,
    val canCopy: Boolean = false
)

/**
 * 「小工具箱 · AI 上下文块」状态机（Issue #41）：
 * - 只读取本地 Room 镜像（`BookRepository` / `ReadingRepository`），不发起任何网络请求；
 * - 章节标题复用既有 `BookNotesExportBuilder.prepare()` 解析能力，绝不重复造轮子；
 * - 纯排版计算委托给 [AiContextBlockFormatter] / [AiContextBlockComposer]，方便 JVM 单测。
 */
@HiltViewModel
class ToolboxViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val bookRepository: BookRepository,
    private val readingRepository: ReadingRepository,
    private val exportBuilder: BookNotesExportBuilder,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val initialNoteIds: Set<Long> =
        savedStateHandle.get<LongArray>(ToolboxLauncher.EXTRA_NOTE_IDS)?.toSet().orEmpty()
    private val initialChapterIndex: Int? =
        savedStateHandle.get<Int>(ToolboxLauncher.EXTRA_CHAPTER_INDEX)?.takeIf { it >= 0 }

    private val selectedBookId = MutableStateFlow(
        savedStateHandle.get<String>(ToolboxLauncher.EXTRA_BOOK_ID)?.trim()?.takeIf { it.isNotEmpty() }
    )
    private val scope = MutableStateFlow(
        when {
            initialNoteIds.isNotEmpty() -> AiContextScope.SELECTION
            initialChapterIndex != null -> AiContextScope.CHAPTER
            else -> AiContextScope.BOOK
        }
    )
    private val selectedChapterIndex = MutableStateFlow(initialChapterIndex)
    private val selectedNoteIds = MutableStateFlow(initialNoteIds)

    private val chapterTitleCache = mutableMapOf<String, CachedChapterTitles>()
    private val labels: AiContextBlockLabels by lazy(LazyThreadSafetyMode.NONE) { buildLabels() }

    private val _uiState = MutableStateFlow(ToolboxUiState())
    val uiState: StateFlow<ToolboxUiState> = _uiState.asStateFlow()

    private data class CachedChapterTitles(val fingerprint: String, val titles: Map<Int, String>)

    private data class ToolboxInputs(
        val books: List<Book>,
        val notes: List<Note>,
        val bookId: String?,
        val scope: AiContextScope,
        val chapterIndex: Int?,
        val selectedIds: Set<Long>
    )

    init {
        viewModelScope.launch {
            combine(
                bookRepository.getAllBooks(),
                readingRepository.observeTextNotes(),
                selectedBookId,
                scope,
                selectedChapterIndex
            ) { books, notes, bookId, scopeValue, chapterIndex ->
                ToolboxInputs(books, notes, bookId, scopeValue, chapterIndex, selectedNoteIds.value)
            }.combine(selectedNoteIds) { inputs, ids ->
                inputs.copy(selectedIds = ids)
            }.collectLatest { inputs ->
                refresh(inputs)
            }
        }
    }

    fun selectBook(bookId: String) {
        if (selectedBookId.value == bookId) return
        selectedBookId.value = bookId
        selectedChapterIndex.value = null
        selectedNoteIds.value = emptySet()
    }

    fun selectScope(value: AiContextScope) {
        scope.value = value
    }

    fun selectChapter(chapterIndex: Int) {
        if (chapterIndex < 0) return
        selectedChapterIndex.value = chapterIndex
    }

    fun toggleNote(noteId: Long) {
        selectedNoteIds.update { current ->
            val validIds = _uiState.value.entries.mapTo(mutableSetOf()) { it.note.id }
            val normalized = current.filterTo(mutableSetOf()) { it in validIds }
            if (noteId in normalized) normalized.remove(noteId) else normalized.add(noteId)
            normalized
        }
    }

    fun selectAllNotes() {
        val ids = _uiState.value.entries.map { it.note.id }.toSet()
        selectedNoteIds.value = ids
    }

    fun clearNoteSelection() {
        selectedNoteIds.value = emptySet()
    }

    private suspend fun refresh(inputs: ToolboxInputs) {
        val bookOptions = AiContextBlockComposer.buildBookOptions(inputs.books, inputs.notes)
        val requestedBook = inputs.bookId?.let { id -> bookOptions.firstOrNull { it.book.id == id }?.book }
        val selectedBook = requestedBook
            ?: bookOptions.firstOrNull { it.noteCount > 0 }?.book
            ?: bookOptions.firstOrNull()?.book
        if (selectedBook == null) {
            _uiState.value = ToolboxUiState(isLoading = false, hasBooks = false)
            return
        }
        if (selectedBookId.value != selectedBook.id) {
            selectedBookId.value = selectedBook.id
        }

        val bookNotes = inputs.notes.filter { it.bookId == selectedBook.id && !it.isInkStroke }
        val chapterTitles = loadChapterTitles(selectedBook, bookNotes)
        val isRasterPages = selectedBook.format.isRasterPageFormat
        val chapterOptions = AiContextBlockComposer.buildChapterOptions(
            notes = bookNotes,
            chapterTitles = chapterTitles,
            isRasterPages = isRasterPages,
            labels = labels
        )
        val resolvedScope = inputs.scope
        val chapterForScope = when (resolvedScope) {
            AiContextScope.CHAPTER -> inputs.chapterIndex?.takeIf { it >= 0 }
                ?: chapterOptions.firstOrNull()?.chapterIndex
            else -> inputs.chapterIndex
        }
        if (resolvedScope == AiContextScope.CHAPTER && chapterForScope != null &&
            selectedChapterIndex.value != chapterForScope
        ) {
            selectedChapterIndex.value = chapterForScope
        }

        val validSelectedIds = inputs.selectedIds.filterTo(mutableSetOf()) { id ->
            bookNotes.any { it.id == id }
        }
        val scopedNotes = AiContextBlockComposer.selectNotes(
            notes = bookNotes,
            scope = resolvedScope,
            chapterIndex = chapterForScope,
            selectedNoteIds = validSelectedIds
        )
        val preview = if (scopedNotes.isEmpty()) {
            ""
        } else {
            AiContextBlockFormatter.format(
                book = selectedBook,
                scope = resolvedScope,
                chapterIndex = chapterForScope,
                notes = scopedNotes,
                chapterTitles = chapterTitles,
                isRasterPages = isRasterPages,
                labels = labels
            )
        }
        val entries = AiContextBlockComposer.orderNotes(bookNotes).map { note ->
            val chapterTitle = AiContextBlockComposer.resolveChapterTitle(
                note.chapterIndex,
                chapterTitles,
                isRasterPages,
                labels
            )
            ToolboxNoteItem(
                note = note,
                chapterTitle = chapterTitle,
                kindLabel = AiContextBlockComposer.markKindLabel(note, labels),
                citationLine = AiContextBlockComposer.citationLine(selectedBook, note, chapterTitle, labels)
            )
        }
        val selectedChapterTitle = chapterForScope?.let { index ->
            AiContextBlockComposer.resolveChapterTitle(index, chapterTitles, isRasterPages, labels)
        }.orEmpty()

        _uiState.value = ToolboxUiState(
            isLoading = false,
            hasBooks = true,
            books = bookOptions,
            selectedBookId = selectedBook.id,
            selectedBookTitle = selectedBook.title.trim().ifEmpty { labels.untitledBook },
            selectedBookAuthor = selectedBook.author.trim().ifEmpty { labels.unknownAuthor },
            chapters = chapterOptions,
            selectedChapterIndex = chapterForScope,
            selectedChapterTitle = selectedChapterTitle,
            entries = entries,
            scope = resolvedScope,
            selectedNoteIds = validSelectedIds,
            previewMarkdown = preview,
            copyCount = scopedNotes.size,
            canCopy = preview.isNotBlank()
        )
    }

    private suspend fun loadChapterTitles(book: Book, notes: List<Note>): Map<Int, String> {
        val fingerprint = buildString {
            append(book.id).append('|')
                .append(book.format.name).append('|')
                .append(book.filePath).append('|')
            notes.forEach { append(it.chapterIndex).append(':').append(it.id).append(',') }
        }
        chapterTitleCache[book.id]?.takeIf { it.fingerprint == fingerprint }?.let { return it.titles }
        val titles = try {
            exportBuilder.prepare(
                NotesExportBook(book = book, notes = notes, bookmarks = emptyList())
            ).chapterTitles
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyMap()
        }
        chapterTitleCache[book.id] = CachedChapterTitles(fingerprint, titles)
        return titles
    }

    private fun buildLabels(): AiContextBlockLabels = AiContextBlockLabels(
        docTitle = context.getString(R.string.toolbox_ctx_doc_title),
        fieldBook = context.getString(R.string.toolbox_ctx_field_book),
        fieldAuthor = context.getString(R.string.toolbox_ctx_field_author),
        fieldScope = context.getString(R.string.toolbox_ctx_field_scope),
        fieldNotice = context.getString(R.string.toolbox_ctx_field_notice),
        notice = context.getString(R.string.toolbox_ctx_notice),
        scopeBook = { count -> context.getString(R.string.toolbox_ctx_scope_book_fmt, count) },
        scopeChapter = { chapter, count ->
            context.getString(R.string.toolbox_ctx_scope_chapter_fmt, chapter, count)
        },
        scopeSelection = { count -> context.getString(R.string.toolbox_ctx_scope_selection_fmt, count) },
        unknownAuthor = context.getString(R.string.toolbox_ctx_author_unknown),
        untitledBook = context.getString(R.string.toolbox_ctx_untitled_book),
        chapterNumber = { number -> context.getString(R.string.toolbox_ctx_chapter_number, number) },
        pageNumber = { number -> context.getString(R.string.toolbox_ctx_page_number, number) },
        markHighlight = context.getString(R.string.toolbox_ctx_mark_highlight),
        markUnderline = context.getString(R.string.toolbox_ctx_mark_underline),
        markNote = context.getString(R.string.toolbox_ctx_mark_note),
        markAnnotation = context.getString(R.string.toolbox_ctx_mark_annotation),
        labelMyNote = context.getString(R.string.toolbox_ctx_label_my_note),
        labelTags = context.getString(R.string.toolbox_ctx_label_tags),
        labelCitation = context.getString(R.string.toolbox_ctx_label_citation),
        labelPhotos = context.getString(R.string.toolbox_ctx_label_photos),
        photoCount = { count -> context.getString(R.string.toolbox_ctx_photo_count, count) },
        positionRange = { start, end ->
            context.getString(R.string.toolbox_ctx_position_range, start, end)
        },
        progress = { percent -> context.getString(R.string.toolbox_ctx_progress, percent) },
        emptyExcerpt = context.getString(R.string.toolbox_ctx_empty_excerpt),
        endNotice = context.getString(R.string.toolbox_ctx_end_notice)
    )
}
