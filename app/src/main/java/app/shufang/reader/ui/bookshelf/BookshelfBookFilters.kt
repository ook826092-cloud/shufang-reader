package app.shufang.reader.ui.bookshelf

import app.shufang.reader.domain.model.Book
import app.shufang.reader.domain.model.BookFormat
import app.shufang.reader.domain.model.BookTagLink
import app.shufang.reader.domain.model.LibraryTag

internal fun Book.isEpubMobi(): Boolean =
    format == BookFormat.EPUB || format.isKindle

/** Bitmap page formats (PDF/CBZ) share the raster reader. */
internal fun Book.isRasterPageFormat(): Boolean = format.isRasterPageFormat

/** A secondary-tag assignment also matches its primary tag. */
internal fun BookTagLink.effectiveTagIds(tagsById: Map<String, LibraryTag>): Set<String> = buildSet {
    add(tagId)
    tagsById[tagId]?.parentId?.let(::add)
}
