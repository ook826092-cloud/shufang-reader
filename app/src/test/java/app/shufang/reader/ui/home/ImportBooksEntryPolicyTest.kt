@file:Suppress("MagicNumber", "MaxLineLength")

package app.shufang.reader.ui.home

import app.shufang.reader.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 锁定「导入」弹层的入口顺序 / 分组 / 文案资源：Markdown 新建/打开提到第一组，5 项书籍导入紧随其后（PWA 已搬到「网页」Tab）。 */
class ImportBooksEntryPolicyTest {

    @Test
    fun markdownEntriesComeFirstBeforeImportRows() {
        assertEquals(
            listOf(
                ImportSheetEntryId.MARKDOWN_NEW,
                ImportSheetEntryId.MARKDOWN_OPEN,
                ImportSheetEntryId.SELECT_FILES,
                ImportSheetEntryId.AUTHORIZE_DIRECTORY,
                ImportSheetEntryId.FOLDER_BOOKS,
                ImportSheetEntryId.WEBDAV,
                ImportSheetEntryId.OPDS
            ),
            ImportBooksEntryPolicy.entries.map { it.id }
        )
    }

    @Test
    fun labelsBindToTheExpectedStringResources() {
        assertEquals(
            listOf(
                R.string.import_markdown_new,
                R.string.import_markdown_open,
                R.string.import_select_files,
                R.string.import_authorize_directory,
                R.string.import_select_folder_books,
                R.string.import_webdav,
                R.string.import_opds
            ),
            ImportBooksEntryPolicy.entries.map { it.labelRes }
        )
    }

    @Test
    fun markdownEntriesAreGroupedFirstUnderTheirOwnSectionHeader() {
        val markdownSection = ImportBooksEntryPolicy.sections.first()
        assertEquals(ImportSheetSectionId.MARKDOWN, markdownSection.id)
        assertEquals(R.string.import_section_markdown, markdownSection.headerRes)
        assertEquals(
            listOf(ImportSheetEntryId.MARKDOWN_NEW, ImportSheetEntryId.MARKDOWN_OPEN),
            markdownSection.entries.map { it.id }
        )

        val importSection = ImportBooksEntryPolicy.sections.last()
        assertEquals(ImportSheetSectionId.IMPORT, importSection.id)
        assertNull(importSection.headerRes)
        assertEquals(5, importSection.entries.size)
    }

    @Test
    fun pwaPackagesEntryNoLongerLivesInTheBookshelfImportSheet() {
        assertTrue(ImportBooksEntryPolicy.entries.none { it.id.name == "PWA_PACKAGES" })
        assertTrue(
            ImportBooksEntryPolicy.entries.any {
                it.id == ImportSheetEntryId.SELECT_FILES && it.labelRes == R.string.import_select_files
            }
        )
    }

    @Test
    fun everyEntryIsUniqueAndCarriesALabel() {
        val ids = ImportBooksEntryPolicy.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ImportBooksEntryPolicy.entries.all { it.labelRes != 0 })
        assertNotNull(ImportBooksEntryPolicy.sections.firstOrNull { it.id == ImportSheetSectionId.MARKDOWN })
        assertTrue(ImportBooksEntryPolicy.sections.all { it.entries.isNotEmpty() })
    }
}
