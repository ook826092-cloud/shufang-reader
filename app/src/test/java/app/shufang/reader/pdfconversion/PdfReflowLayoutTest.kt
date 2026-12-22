@file:Suppress(
    "MagicNumber",
    "LongMethod",
    "CyclomaticComplexMethod",
    "NestedBlockDepth",
    "LongParameterList",
    "MaxLineLength",
    "LoopWithTooManyJumpStatements"
)

package app.shufang.reader.pdfconversion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipFile

class PdfReflowLayoutTest {
    private fun glyph(text: String, x: Float, y: Float, size: Float = 12f, bold: Boolean = false): PdfGlyph =
        PdfGlyph(text, x, y, size * text.length, size, size, bold)

    private fun row(text: String, y: Float, x: Float = 40f, size: Float = 12f, bold: Boolean = false): List<PdfGlyph> =
        listOf(glyph(text, x, y, size, bold))

    private fun cellsRow(y: Float, columns: List<Pair<Float, String>>, size: Float = 11f, bold: Boolean = false): List<PdfGlyph> =
        columns.map { (x, text) -> glyph(text, x, y, size, bold) }

    private fun page(
        index: Int,
        lines: List<List<PdfGlyph>>,
        images: List<PdfImageBox> = emptyList()
    ): PdfPageInput = PdfPageInput(index, 595f, 842f, lines.flatten(), images)

    private fun blocksOf(vararg pages: PdfPageInput): List<PdfBlock> =
        PdfReflowLayout.analyzePages(pages.toList()).flatMap { it.blocks }

    private fun bookOf(vararg pages: PdfPageInput): PdfReflowBook =
        PdfReflowLayout.analyzeDocument(pages.toList(), emptyList(), PdfBookMetadata(title = "测试书", author = "作者"))

    @Test
    fun joinsSoftWrappedLinesIntoSingleParagraphAndKeepsHeadingSeparate() {
        val book = bookOf(
            page(
                0,
                listOf(
                    row("第一章 开始", 60f, 40f, 22f),
                    row("这是第一行较长的正文内容，用来看清版心右边界的位置", 100f),
                    row("接着写第二行。", 118f),
                    row("第二段开始。", 150f)
                )
            )
        )
        val blocks = blocksOf(
            page(
                0,
                listOf(
                    row("第一章 开始", 60f, 40f, 22f),
                    row("这是第一行较长的正文内容，用来看清版心右边界的位置", 100f),
                    row("接着写第二行。", 118f),
                    row("第二段开始。", 150f)
                )
            )
        )
        assertEquals(3, blocks.size)
        val heading = blocks[0] as PdfBlock.Heading
        assertEquals("第一章 开始", heading.text)
        assertEquals(1, heading.level)
        assertEquals("这是第一行较长的正文内容，用来看清版心右边界的位置接着写第二行。", (blocks[1] as PdfBlock.Paragraph).text)
        assertEquals("第二段开始。", (blocks[2] as PdfBlock.Paragraph).text)
        assertNotNull(book.chapters.firstOrNull())
    }

    @Test
    fun detectsTableGridFromColumnAlignedCells() {
        val book = bookOf(
            page(
                0,
                listOf(
                    row("上方的正文说明。", 100f),
                    row("接下来是一张表格：", 118f),
                    cellsRow(200f, listOf(40f to "姓名", 200f to "年龄", 360f to "城市"), bold = true),
                    cellsRow(220f, listOf(40f to "张三", 200f to "28", 360f to "北京")),
                    cellsRow(240f, listOf(40f to "李四", 200f to "31", 360f to "上海")),
                    row("表格下方的段落。", 300f)
                )
            )
        )
        val blocks = blocksOf(
            page(
                0,
                listOf(
                    row("上方的正文说明。", 100f),
                    row("接下来是一张表格：", 118f),
                    cellsRow(200f, listOf(40f to "姓名", 200f to "年龄", 360f to "城市"), bold = true),
                    cellsRow(220f, listOf(40f to "张三", 200f to "28", 360f to "北京")),
                    cellsRow(240f, listOf(40f to "李四", 200f to "31", 360f to "上海")),
                    row("表格下方的段落。", 300f)
                )
            )
        )
        val table = blocks.filterIsInstance<PdfBlock.Table>().single()
        assertEquals(3, table.rows.size)
        assertEquals(listOf("姓名", "年龄", "城市"), table.rows[0])
        assertEquals(listOf("张三", "28", "北京"), table.rows[1])
        assertEquals(listOf("李四", "31", "上海"), table.rows[2])
        assertTrue(table.headerRow)
        assertTrue(blocks.any { it is PdfBlock.Paragraph && it.text.contains("表格下方") })
        val body = book.chapters.first().bodyHtml
        assertTrue(body.contains("<div class=\"pdf-table-wrap\"><table>"))
        assertTrue(body.contains("<td>张三</td>"))
        assertTrue(body.contains("<th>姓名</th>"))
    }

    @Test
    fun doesNotTreatWrappedParagraphAsTable() {
        val blocks = blocksOf(
            page(
                0,
                listOf(
                    row("这是一段没有任何表格的普通正文内容，", 100f, 40f, 12f),
                    row("它会在行末自然折行并被合并成同一个段落", 118f),
                    row("最后一行结束。", 136f)
                )
            )
        )
        assertTrue(blocks.none { it is PdfBlock.Table })
        val paragraph = blocks.filterIsInstance<PdfBlock.Paragraph>().single()
        assertTrue(paragraph.text.startsWith("这是一段没有任何表格"))
        assertTrue(paragraph.text.endsWith("最后一行结束。"))
    }

    @Test
    fun headingLevelsFollowFontSizeHierarchyAndBuildNestedToc() {
        val pages = arrayOf(
            page(
                0,
                listOf(
                    row("第一章 总论", 60f, 40f, 24f),
                    row("正文开头的一句话。", 100f),
                    row("1.1 背景", 140f, 40f, 16f),
                    row("背景部分的正文。", 170f)
                )
            ),
            page(
                1,
                listOf(
                    row("第二章 方法", 60f, 40f, 24f),
                    row("方法部分的正文。", 100f)
                )
            )
        )
        val book = PdfReflowLayout.analyzeDocument(pages.toList(), emptyList(), PdfBookMetadata("测试书", "作者"))
        assertEquals(2, book.chapters.size)
        val firstChapter = book.chapters[0]
        assertTrue(firstChapter.bodyHtml.contains("<h1 id=\"h-1\">第一章 总论</h1>"))
        assertTrue(firstChapter.bodyHtml.contains("<h2 id=\"h-2\">1.1 背景</h2>"))
        assertEquals(3, book.toc.size)
        assertEquals("第一章 总论", book.toc[0].title)
        assertEquals(0, book.toc[0].depth)
        assertEquals("1.1 背景", book.toc[1].title)
        assertEquals(1, book.toc[1].depth)
        assertEquals("第二章 方法", book.toc[2].title)
        assertEquals(0, book.toc[2].depth)
        assertTrue(book.toc[2].href.startsWith("text/chapter_002.xhtml#"))
        assertEquals(3, book.tocEntryCount)
    }

    @Test
    fun outlineBuildsNestedTocAndMatchesHeadings() {
        val pages = listOf(
            page(0, listOf(row("前言", 60f, 40f, 18f), row("这是前言正文。", 100f))),
            page(1, listOf(row("第一章 起点", 60f, 40f, 22f), row("第一章正文。", 100f))),
            page(2, listOf(row("第一节 细节", 60f, 40f, 15f), row("细节目正文。", 100f))),
            page(3, listOf(row("没有标题的附录内容。", 100f)))
        )
        val outline = listOf(
            PdfOutlineEntry("前言", 0, 0),
            PdfOutlineEntry("第一章 起点", 0, 1),
            PdfOutlineEntry("第一节 细节", 1, 2),
            PdfOutlineEntry("附录", 0, 3)
        )
        val book = PdfReflowLayout.analyzeDocument(pages, outline, PdfBookMetadata("测试书", "作者"))
        assertEquals(3, book.chapters.size)
        assertEquals(4, book.toc.size)
        val toc = book.toc
        assertEquals(listOf("前言", "第一章 起点", "第一节 细节", "附录"), toc.map { it.title })
        assertEquals(listOf(0, 0, 1, 0), toc.map { it.depth })
        assertTrue(book.chapters[0].bodyHtml.contains("<h1 id=\"sec-1\">前言</h1>"))
        assertTrue(book.chapters[1].bodyHtml.contains("<h1 id=\"sec-2\">第一章 起点</h1>"))
        assertTrue(book.chapters[1].bodyHtml.contains("<h2 id=\"sec-3\">第一节 细节</h2>"))
        assertTrue(book.chapters[2].bodyHtml.startsWith("<span id=\"sec-4\"></span>"))
        assertEquals("text/chapter_003.xhtml#sec-4", toc[3].href)
    }

    @Test
    fun scannedPdfIsDetectedAcrossTextlessPages() {
        assertTrue(PdfReflowLayout.isLikelyScanned(emptyList()))
        assertTrue(PdfReflowLayout.isLikelyScanned(List(10) { index -> PdfPageStats(index, 5, 5) }))
        assertTrue(
            PdfReflowLayout.isLikelyScanned(
                List(10) { index -> PdfPageStats(index, if (index == 0) 100 else 0, if (index == 0) 30 else 0) }
            )
        )
        assertFalse(PdfReflowLayout.isLikelyScanned(List(10) { index -> PdfPageStats(index, 500, 400) }))
        assertFalse(
            PdfReflowLayout.isLikelyScanned(
                List(6) { index -> PdfPageStats(index, if (index < 2) 300 else 0, if (index < 2) 200 else 0) }
            )
        )
    }

    @Test
    fun imagesAreOrderedIntoReadingFlow() {
        val pages = listOf(
            page(
                0,
                listOf(
                    row("插图上方的一段文字。", 100f),
                    row("这一行仍在插图上方。", 118f),
                    row("插图下方的一段文字。", 320f),
                    row("这一行仍是插图的下面。", 338f)
                ),
                images = listOf(PdfImageBox(60f, 150f, 400f, 280f, "img_0001.jpg"))
            )
        )
        val blocks = PdfReflowLayout.analyzePages(pages).single().blocks
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is PdfBlock.Paragraph)
        assertTrue(blocks[1] is PdfBlock.Image)
        assertTrue(blocks[2] is PdfBlock.Paragraph)
        assertEquals("img_0001.jpg", (blocks[1] as PdfBlock.Image).assetName)
        val body = PdfReflowLayout.analyzeDocument(pages, emptyList(), PdfBookMetadata("测试书", "作者"))
            .chapters.first().bodyHtml
        assertTrue(body.contains("<figure class=\"pdf-figure\"><img src=\"../images/img_0001.jpg\" alt=\"\"/></figure>"))
    }

    @Test
    fun fallbackChaptersAreCreatedWhenPdfHasNoHeadingsOrOutline() {
        val pages = (0 until 12).map { index ->
            page(index, listOf(row("第 $index 页的普通正文内容，没有任何标题样式。", 100f)))
        }
        val book = PdfReflowLayout.analyzeDocument(pages, emptyList(), PdfBookMetadata("测试书", "作者"))
        assertEquals(2, book.chapters.size)
        assertEquals(2, book.toc.size)
        assertEquals(0, book.toc[0].depth)
        assertTrue(book.chapters.first().bodyHtml.contains("第 0 页的普通正文内容"))
    }

    @Test
    fun epubArchiveCarriesMimetypeNavStylesheetTableAndImages() {
        val pages = listOf(
            page(
                0,
                listOf(
                    row("第一章 表格与插图", 60f, 40f, 22f),
                    row("先看一段正文说明，正文一共有二十多个字。", 100f),
                    cellsRow(150f, listOf(40f to "项目", 220f to "数值"), bold = true),
                    cellsRow(170f, listOf(40f to "延迟", 220f to "12ms")),
                    cellsRow(190f, listOf(40f to "帧率", 220f to "60")),
                    row("正文结尾。", 300f)
                ),
                images = listOf(PdfImageBox(60f, 220f, 360f, 290f, "img_0001.jpg"))
            )
        )
        val book = PdfReflowLayout.analyzeDocument(pages, emptyList(), PdfBookMetadata("测试书", "作者"))
        val images = listOf(PdfEpubImage("img_0001.jpg", "image/jpeg", byteArrayOf(1, 2, 3)))
        val temp = Files.createTempFile("shufang-pdf-reflow", ".epub").toFile()
        try {
            PdfReflowEpubWriter.write(book, images, "abc123", temp)
            ZipFile(temp).use { zip ->
                val names = zip.entries().asSequence().map { it.name }.toList()
                assertEquals("mimetype", names.first())
                val mimeEntry = zip.getEntry("mimetype")
                assertEquals(ZipEntry.STORED, mimeEntry.method)
                assertEquals("application/epub+zip", zip.getInputStream(mimeEntry).bufferedReader().readText())
                assertTrue(
                    names.containsAll(
                        listOf(
                            "META-INF/container.xml", "OEBPS/content.opf", "OEBPS/nav.xhtml", "OEBPS/toc.ncx",
                            "OEBPS/style.css", "OEBPS/text/chapter_001.xhtml", "OEBPS/images/img_0001.jpg"
                        )
                    )
                )
                val opf = zip.getInputStream(zip.getEntry("OEBPS/content.opf")).bufferedReader().readText()
                assertTrue(opf.contains("properties=\"nav\""))
                assertTrue(opf.contains("href=\"images/img_0001.jpg\""))
                val css = zip.getInputStream(zip.getEntry("OEBPS/style.css")).bufferedReader().readText()
                assertTrue(css.contains("overflow-x: auto"))
                assertTrue(css.contains("border-bottom: 0.5px solid"))
                assertTrue(css.contains("safe-area-inset-top"))
                val chapter = zip.getInputStream(zip.getEntry("OEBPS/text/chapter_001.xhtml")).bufferedReader().readText()
                assertTrue(chapter.contains("<h1 id=\"h-1\">第一章 表格与插图</h1>"))
                assertTrue(chapter.contains("<div class=\"pdf-table-wrap\"><table>"))
                assertTrue(chapter.contains("<th>项目</th><th>数值</th>"))
                assertTrue(chapter.contains("<td>延迟</td><td>12ms</td>"))
                assertTrue(chapter.contains("<img src=\"../images/img_0001.jpg\" alt=\"\"/>"))
                val nav = zip.getInputStream(zip.getEntry("OEBPS/nav.xhtml")).bufferedReader().readText()
                assertTrue(nav.contains("epub:type=\"toc\""))
                assertTrue(nav.contains("text/chapter_001.xhtml#h-1"))
                val ncx = zip.getInputStream(zip.getEntry("OEBPS/toc.ncx")).bufferedReader().readText()
                assertTrue(ncx.contains("<navPoint"))
            }
        } finally {
            temp.delete()
        }
    }

    @Test
    fun dropsRepeatedRunningHeadersPageNumbersAndPrepressMarks() {
        val pages = (0 until 4).map { index ->
            page(
                index,
                listOf(
                    row("语文 必修上册", 40f, 60f, 10f),
                    row("这是第 $index 页的正文内容，用来测试页眉过滤。", 200f),
                    row("${index + 2} 语文 必修上册", 815f, 290f, 10f),
                    row("*.indd 1 2022/7/13 上午10:22", 830f, 40f, 8f)
                )
            )
        }
        val analyzed = PdfReflowLayout.analyzePages(pages)
        assertEquals(4, analyzed.size)
        for (pageLayout in analyzed) {
            val paragraphs = pageLayout.blocks.filterIsInstance<PdfBlock.Paragraph>()
            assertEquals(1, paragraphs.size)
            assertTrue(paragraphs[0].text.contains("用来测试页眉过滤"))
            assertFalse(paragraphs[0].text.contains("语文"))
            assertFalse(paragraphs[0].text.contains("indd"))
        }
    }

    @Test
    fun keepsPoemVerseLinesAsSeparateLines() {
        val pages = listOf(
            page(
                0,
                listOf(
                    row("朗读下面这首诗，注意节奏与停顿。在课堂上先听一遍范读录音。", 100f),
                    row("床前明月光，", 160f, 120f),
                    row("疑是地上霜。", 178f, 120f),
                    row("举头望明月，", 196f, 120f),
                    row("低头思故乡。", 214f, 120f),
                    row("这首诗描写了诗人在寂静月夜里思念故乡的心情，语言朴素而意境深远。", 260f)
                )
            )
        )
        val blocks = PdfReflowLayout.analyzePages(pages).single().blocks
        assertEquals(6, blocks.size)
        val paragraphs = blocks.filterIsInstance<PdfBlock.Paragraph>()
        assertEquals(6, paragraphs.size)
        assertEquals(listOf(null, "pdf-verse", "pdf-verse", "pdf-verse", "pdf-verse", null), paragraphs.map { it.className })
        assertEquals("床前明月光，", paragraphs[1].text)
        assertEquals("低头思故乡。", paragraphs[4].text)
        val book = PdfReflowLayout.analyzeDocument(pages, emptyList(), PdfBookMetadata("测试书", "作者"))
        assertTrue(book.chapters.first().bodyHtml.contains("<p class=\"pdf-verse\">床前明月光，</p>"))
    }

    @Test
    fun keepsCenteredShortLineAsCenteredBlockAndTocEntriesSeparate() {
        val centeredPages = listOf(
            page(
                0,
                listOf(
                    row("这是两行用来撑起版心宽度的普通正文内容，方便判断居中位置。", 100f),
                    row("第二行同样是撑满版心的普通正文内容，用来固定右边界的位置。", 118f),
                    row("静夜思 · 李白", 150f, 178f),
                    row("这是居中标语下方的普通正文内容，继续撑起版心右边界的位置。", 190f)
                )
            )
        )
        val centeredBlocks = PdfReflowLayout.analyzePages(centeredPages).single().blocks
        val centered = centeredBlocks.filterIsInstance<PdfBlock.Paragraph>().first { it.text == "静夜思 · 李白" }
        assertEquals("pdf-center", centered.className)
        val centeredBook = PdfReflowLayout.analyzeDocument(centeredPages, emptyList(), PdfBookMetadata("测试书", "作者"))
        assertTrue(centeredBook.chapters.first().bodyHtml.contains("<p class=\"pdf-center\">静夜思 · 李白</p>"))

        val tocPages = listOf(
            page(
                0,
                listOf(
                    row("1 沁园春·长沙 2", 120f),
                    row("2 立在地球边上放号 4", 138f),
                    row("3 红烛 6", 156f)
                )
            )
        )
        val tocBlocks = PdfReflowLayout.analyzePages(tocPages).single().blocks
        val tocParagraphs = tocBlocks.filterIsInstance<PdfBlock.Paragraph>()
        assertEquals(3, tocParagraphs.size)
        assertTrue(tocParagraphs.all { it.className == "pdf-toc" })
        assertEquals(listOf("1 沁园春·长沙 2", "2 立在地球边上放号 4", "3 红烛 6"), tocParagraphs.map { it.text })
    }

    @Test
    fun readsTwoColumnPageColumnByColumn() {
        val rows = (0 until 3).map { index ->
            val label = "零一二"[index]
            cellsRow(
                110f + index * 18f,
                listOf(40f to "左栏第${label}行的正文内容文字", 340f to "右栏第${label}行的正文内容文字")
            )
        }
        val pages = listOf(page(0, listOf(row("文章标题", 60f, 200f, 24f)) + rows))
        val blocks = PdfReflowLayout.analyzePages(pages).single().blocks
        assertEquals(3, blocks.size)
        assertTrue(blocks[0] is PdfBlock.Heading)
        assertEquals(
            "左栏第零行的正文内容文字左栏第一行的正文内容文字左栏第二行的正文内容文字",
            (blocks[1] as PdfBlock.Paragraph).text
        )
        assertEquals(
            "右栏第零行的正文内容文字右栏第一行的正文内容文字右栏第二行的正文内容文字",
            (blocks[2] as PdfBlock.Paragraph).text
        )
    }

    @Test
    fun placesSideNotesAfterMainLaneWithoutInterleaving() {
        val pages = listOf(
            page(
                0,
                listOf(
                    row("正文第一行的内容，写得很充实。", 100f),
                    row("正文第二行的内容，写得很充实。", 118f),
                    row("正文第三行的内容，写得很充实。", 136f),
                    row("旁批：注意这里", 105f, 430f, 9f),
                    row("旁批：再看这里", 140f, 430f, 9f),
                    row("旁批：最后这里", 175f, 430f, 9f)
                )
            )
        )
        val blocks = PdfReflowLayout.analyzePages(pages).single().blocks
        assertEquals(4, blocks.size)
        val main = blocks[0] as PdfBlock.Paragraph
        assertTrue(main.text.startsWith("正文第一行的内容"))
        assertEquals(3, main.text.split("正文").size - 1)
        for (index in 1..3) {
            val note = blocks[index] as PdfBlock.Paragraph
            assertEquals("pdf-note", note.className)
            assertTrue(note.text.startsWith("旁批"))
            assertFalse(note.text.contains("正文"))
        }
    }

    @Test
    fun mergesParagraphAcrossPageBoundaryWhenSentenceIsUnfinished() {
        val pages = listOf(
            page(0, listOf(row("这是第一页的一段正文内容，句子写到一半还没有结束", 700f))),
            page(1, listOf(row("就在第二页继续写完这句话，然后开启新的段落。", 100f)))
        )
        val book = PdfReflowLayout.analyzeDocument(pages, emptyList(), PdfBookMetadata("测试书", "作者"))
        assertEquals(1, book.chapters.size)
        assertTrue(
            book.chapters[0].bodyHtml.contains(
                "这是第一页的一段正文内容，句子写到一半还没有结束就在第二页继续写完这句话，然后开启新的段落。"
            )
        )
        assertFalse(book.chapters[0].bodyHtml.contains("<p>这是第一页的一段正文内容，句子写到一半还没有结束</p>"))
    }

    @Test
    fun turnsSuperscriptGlyphsIntoMarkersAndExtractsFootnotesAsides() {
        val bodyGlyphs = ArrayList<PdfGlyph>()
        bodyGlyphs.add(glyph("中流", 40f, 100f, 12f))
        bodyGlyphs.add(glyph("g", 64f, 96f, 7f))
        bodyGlyphs.add(glyph("击水", 71f, 100f, 12f))
        bodyGlyphs.add(glyph("浪遏飞舟，问苍茫大地谁主沉浮。", 95f, 100f, 12f))
        val pages = listOf(
            PdfPageInput(
                pageIndex = 0,
                pageWidth = 595f,
                pageHeight = 842f,
                glyphs = bodyGlyphs + row("a 选自《毛泽东诗词选》。", 760f, 40f, 9f)
            )
        )
        val blocks = PdfReflowLayout.analyzePages(pages).single().blocks
        assertEquals(2, blocks.size)
        val paragraph = blocks[0] as PdfBlock.Paragraph
        assertEquals("中流${PDF_SUP_OPEN}g${PDF_SUP_CLOSE}击水浪遏飞舟，问苍茫大地谁主沉浮。", paragraph.text)
        val footnote = blocks[1] as PdfBlock.Footnote
        assertTrue(footnote.text.startsWith("a 选自"))
        val book = PdfReflowLayout.analyzeDocument(pages, emptyList(), PdfBookMetadata("测试书", "作者"))
        val body = book.chapters.first().bodyHtml
        assertTrue(body.contains("中流<sup>g</sup>击水"))
        assertTrue(body.contains("<aside class=\"footnote\"><p>a 选自《毛泽东诗词选》。</p></aside>"))
    }

    @Test
    fun bindsFigureCaptionToImage() {
        val pages = listOf(
            page(
                0,
                listOf(
                    row("上方正文内容说明文字。", 100f),
                    row("图 1-2 古诗词意境插图", 275f, 120f)
                ),
                images = listOf(PdfImageBox(60f, 150f, 360f, 260f, "img_0001.jpg"))
            )
        )
        val blocks = PdfReflowLayout.analyzePages(pages).single().blocks
        val image = blocks.filterIsInstance<PdfBlock.Image>().single()
        assertEquals("图 1-2 古诗词意境插图", image.caption)
        assertTrue(blocks.none { it is PdfBlock.Paragraph && it.text.startsWith("图") })
        val book = PdfReflowLayout.analyzeDocument(pages, emptyList(), PdfBookMetadata("测试书", "作者"))
        val body = book.chapters.first().bodyHtml
        assertTrue(body.contains("<img src=\"../images/img_0001.jpg\" alt=\"\"/><figcaption>图 1-2 古诗词意境插图</figcaption>"))
    }

    @Test
    fun flagsComplexLayoutAsLowConfidence() {
        val twoColumnPages = (0 until 4).map { index ->
            val rows = (0 until 3).map { rowIndex ->
                cellsRow(
                    110f + rowIndex * 18f,
                    listOf(40f to "左栏第零行的正文内容文字", 340f to "右栏第零行的正文内容文字")
                )
            }
            page(index, rows)
        }
        assertTrue(PdfReflowLayout.analyze(twoColumnPages).lowConfidence)
        val normalPages = (0 until 4).map { index ->
            page(
                index,
                listOf(
                    row("这是普通的单栏正文内容，用来测试置信度判断逻辑。", 100f),
                    row("第二行继续写，保持单栏版心宽度不变。", 118f)
                )
            )
        }
        assertFalse(PdfReflowLayout.analyze(normalPages).lowConfidence)
    }
}
