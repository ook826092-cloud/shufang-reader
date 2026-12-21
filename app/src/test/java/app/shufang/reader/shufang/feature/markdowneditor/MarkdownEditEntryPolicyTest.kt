@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.shufang.feature.markdowneditor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 锁定 .md 编辑入口的判定逻辑：仅本地已下载的 Markdown 书可编辑；可写源就地保存，否则另存。 */
class MarkdownEditEntryPolicyTest {

    @Test
    fun markdownFormatIsRecognizedCaseInsensitively() {
        assertTrue(MarkdownEditEntryPolicy.isMarkdownFormat("MARKDOWN"))
        assertTrue(MarkdownEditEntryPolicy.isMarkdownFormat("markdown"))
        assertFalse(MarkdownEditEntryPolicy.isMarkdownFormat("EPUB"))
        assertFalse(MarkdownEditEntryPolicy.isMarkdownFormat("TXT"))
        assertFalse(MarkdownEditEntryPolicy.isMarkdownFormat(""))
        assertFalse(MarkdownEditEntryPolicy.isMarkdownFormat(null))
    }

    @Test
    fun entryIsOfferedOnlyForLocalMarkdownBooks() {
        assertTrue(MarkdownEditEntryPolicy.canEdit("MARKDOWN", isCloudOnly = false))
        assertFalse(MarkdownEditEntryPolicy.canEdit("MARKDOWN", isCloudOnly = true))
        assertFalse(MarkdownEditEntryPolicy.canEdit("EPUB", isCloudOnly = false))
        assertFalse(MarkdownEditEntryPolicy.canEdit("TXT", isCloudOnly = false))
        assertFalse(MarkdownEditEntryPolicy.canEdit(null, isCloudOnly = false))
    }

    @Test
    fun writableSourceEditsInPlaceBeforeAnyCopyFallback() {
        assertEquals(
            MarkdownEditMode.IN_PLACE,
            MarkdownEditEntryPolicy.resolveMode(sourceWritable = true, snapshotReadable = true)
        )
        assertEquals(
            MarkdownEditMode.IN_PLACE,
            MarkdownEditEntryPolicy.resolveMode(sourceWritable = true, snapshotReadable = false)
        )
    }

    @Test
    fun readOnlyOrMissingSourceFallsBackToSaveAsCopy() {
        assertEquals(
            MarkdownEditMode.SAVE_AS_COPY,
            MarkdownEditEntryPolicy.resolveMode(sourceWritable = false, snapshotReadable = true)
        )
    }

    @Test
    fun unavailableWhenNeitherSourceNorSnapshotCanBeEdited() {
        assertEquals(
            MarkdownEditMode.UNAVAILABLE,
            MarkdownEditEntryPolicy.resolveMode(sourceWritable = false, snapshotReadable = false)
        )
    }
}
