package app.shufang.reader.ui.bookshelf

import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFolderLink
import app.shufang.reader.domain.model.BookTagLink
import app.shufang.reader.domain.model.FolderPreviewPlanner
import app.shufang.reader.domain.model.LibraryFolder
import app.shufang.reader.domain.model.LibraryFolderAncestry
import app.shufang.reader.domain.model.LibraryTag
import app.shufang.reader.ui.home.HomeUiState

internal data class BookshelfSelection(val folderId: String?)

internal fun HomeUiState.savedBookshelfSelection(): BookshelfSelection =
    BookshelfSelection(folderId = bookshelfLastFolderId?.takeIf { id -> folders.any { it.id == id } })

internal data class PreparedBookshelf(
    val selection: BookshelfSelection,
    val hiddenBooks: List<Book>,
    val listing: BookshelfListing
)

internal data class BookshelfListingInput(
    val books: List<Book>,
    val folders: List<LibraryFolder>,
    val folderLinks: List<BookFolderLink>,
    val tags: List<LibraryTag>,
    val tagLinks: List<BookTagLink>,
    val folderId: String?
)

internal data class BookshelfListing(
    val books: List<Book> = emptyList(),
    val folders: List<LibraryFolder> = emptyList(),
    val path: List<LibraryFolder> = emptyList(),
    val totalFolderCounts: Map<String, Int> = emptyMap(),
    val folderCounts: Map<String, Int> = emptyMap(),
    val finishedFolderCounts: Map<String, Int> = emptyMap(),
    val finishedBookCount: Int = 0,
    val folderPreviews: Map<String, List<Book?>> = emptyMap(),
    val tagIdsByBook: Map<String, Set<String>> = emptyMap(),
    val tagNamesByBook: Map<String, List<String>> = emptyMap()
)

internal fun BookshelfListingInput.prepare(): BookshelfListing {
    val tagsById = tags.associateBy { it.id }
    val linksByBook = tagLinks.groupBy { it.bookId }
    val tagIdsByBook = linksByBook.mapValues { (_, links) ->
        links.flatMapTo(mutableSetOf()) { it.effectiveTagIds(tagsById) }
    }
    val tagNamesByBook = linksByBook.mapValues { (_, links) ->
        links.mapNotNull { tagsById[it.tagId]?.name }
    }
    val booksById = books.associateBy { it.id }
    // Home supplies only visible books. Exclude any stale links to hidden or archived books.
    val visibleLinks = folderLinks.filter { it.bookId in booksById }
    val folderByBook = visibleLinks.associate { it.bookId to it.folderId }
    val ancestry = LibraryFolderAncestry(folders)
    val matchingIds = booksById.keys
    val totalCounts = folders.associate { it.id to 0 }.toMutableMap()
    val counts = totalCounts.toMutableMap()
    val finishedCounts = totalCounts.toMutableMap()
    for (link in visibleLinks) {
        val matches = link.bookId in matchingIds
        val finished = matches && booksById.getValue(link.bookId).isReadingFinished
        for (ancestor in ancestry.of(link.folderId)) {
            totalCounts[ancestor] = totalCounts.getValue(ancestor) + 1
            if (matches) counts[ancestor] = counts.getValue(ancestor) + 1
            if (finished) finishedCounts[ancestor] = finishedCounts.getValue(ancestor) + 1
        }
    }
    val visibleFolders = foldersWithMatchingBooks(folders, folderId, counts, filterActive = false)
    val livePreviews = FolderPreviewPlanner.selectBookIdsByFolder(books, visibleFolders, visibleLinks, ancestry)
    val folderPreviews = visibleFolders.associate { folder ->
        val preview = livePreviews.getValue(folder.id).ifEmpty { folder.previewBookIds.orEmpty() }
        val present = preview.filterTo(HashSet()) { id ->
            folderByBook[id]?.let { folder.id in ancestry.of(it) } == true
        }
        folder.id to FolderPreviewPlanner.slots(preview, booksById, present)
    }
    return BookshelfListing(
        books = books.filter { it.id in matchingIds && folderByBook[it.id] == folderId },
        folders = visibleFolders,
        path = folderPath(folders, folderId),
        totalFolderCounts = totalCounts,
        folderCounts = counts,
        finishedFolderCounts = finishedCounts,
        finishedBookCount = books.count { it.isReadingFinished },
        folderPreviews = folderPreviews,
        tagIdsByBook = tagIdsByBook,
        tagNamesByBook = tagNamesByBook
    )
}
