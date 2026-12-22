package app.shufang.reader.shufang.feature.diagnostics

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID

/** 纯 JVM 单测：尾部倒序分块流式读取、UTF-8 跨块边界、`\n`/`\r\n`、空/单行/超长行。 */
class ReverseTailLogReaderTest {

    private lateinit var dir: File

    @Before
    fun setUp() {
        dir = File(System.getProperty("java.io.tmpdir"), "shufang-tail-test-${UUID.randomUUID()}")
        dir.mkdirs()
    }

    @After
    fun tearDown() {
        dir.deleteRecursively()
    }

    private fun writeFile(name: String, text: String): File =
        File(dir, name).apply { writeText(text, Charsets.UTF_8) }

    @Test
    fun missingEmptyOrInvalidArgs_returnEmptyList() {
        assertTrue(ReverseTailLogReader.readLastLines(File(dir, "absent.txt"), 10).isEmpty())
        val empty = writeFile("empty.txt", "")
        assertTrue(ReverseTailLogReader.readLastLines(empty, 10).isEmpty())
        val normal = writeFile("normal.txt", "a\nb\n")
        assertTrue(ReverseTailLogReader.readLastLines(normal, 0).isEmpty())
        assertTrue(ReverseTailLogReader.readLastLines(normal, -3).isEmpty())
        assertTrue(ReverseTailLogReader.readLastLines(normal, 5, chunkSize = 0).isEmpty())
    }

    @Test
    fun singleLineWithAndWithoutTrailingNewline() {
        val noNewline = writeFile("one.txt", "唯一一行")
        assertEquals(listOf("唯一一行"), ReverseTailLogReader.readLastLines(noNewline, 5))
        val withNewline = writeFile("one-nl.txt", "唯一一行\n")
        assertEquals(listOf("唯一一行"), ReverseTailLogReader.readLastLines(withNewline, 5))
    }

    @Test
    fun readsLatestLinesNewestFirst() {
        val builder = StringBuilder()
        for (index in 0 until 100) builder.append("line-").append(index).append('\n')
        val file = writeFile("many.txt", builder.toString())
        val expected = listOf("line-99", "line-98", "line-97", "line-96", "line-95")
        assertEquals(expected, ReverseTailLogReader.readLastLines(file, 5))
        assertEquals(expected, ReverseTailLogReader.readLastLines(file, 5, chunkSize = 7))
        assertEquals(100, ReverseTailLogReader.readLastLines(file, 1000).size)
    }

    @Test
    fun crlf_isSupportedAndCarriageReturnStripped() {
        val file = writeFile("crlf.txt", "第一行\r\n第二行\r\n第三行\r\n")
        assertEquals(listOf("第三行", "第二行"), ReverseTailLogReader.readLastLines(file, 2))
        assertEquals(listOf("第三行", "第二行", "第一行"), ReverseTailLogReader.readLastLines(file, 10, chunkSize = 3))
        val mixed = writeFile("mixed.txt", "a\r\nb\nc\r\n")
        assertEquals(listOf("c", "b", "a"), ReverseTailLogReader.readLastLines(mixed, 10))
    }

    @Test
    fun blankLinesAndTrailingNewlinesAreSkipped() {
        assertEquals(listOf("c", "b", "a"), ReverseTailLogReader.readLastLines(
            writeFile("blank.txt", "a\n\nb\n\n\nc\n"), 10
        ))
        assertTrue(ReverseTailLogReader.readLastLines(writeFile("nl.txt", "\n\n\n"), 10).isEmpty())
        assertTrue(ReverseTailLogReader.readLastLines(writeFile("crlf-blank.txt", "\r\n\r\n"), 10).isEmpty())
    }

    @Test
    fun utf8ChineseAndEmoji_surviveEveryChunkBoundary() {
        val lines = ArrayList<String>()
        for (index in 0 until 24) {
            lines.add("第${index}行：随身书房📚汉字测试—abcXYZ$index")
        }
        val file = writeFile("utf8.txt", lines.joinToString("\n") { it } + "\n")
        val expectedAll = lines.asReversed()
        for (chunk in listOf(1, 2, 3, 4, 5, 7, 13, 32)) {
            assertEquals(
                "chunkSize=$chunk 全量倒序读取必须逐字一致",
                expectedAll,
                ReverseTailLogReader.readLastLines(file, lines.size, chunkSize = chunk, maxLineBytes = 4096)
            )
            assertEquals(
                "chunkSize=$chunk 截取最近 5 行必须逐字一致",
                expectedAll.take(5),
                ReverseTailLogReader.readLastLines(file, 5, chunkSize = chunk, maxLineBytes = 4096)
            )
        }
    }

    @Test
    fun overlongAsciiLine_keepsTailWithinMaxLineBytes() {
        val file = writeFile("long-ascii.txt", "A".repeat(5000) + "THE_END\n")
        val result = ReverseTailLogReader.readLastLines(file, 1, maxLineBytes = 32)
        assertEquals(1, result.size)
        assertEquals(32, result[0].length)
        assertTrue(result[0].endsWith("THE_END"))
    }

    @Test
    fun overlongChineseLine_truncatesOnCharacterBoundary() {
        val file = writeFile("long-cn.txt", "文".repeat(100) + "\n")
        for (limit in listOf(9, 10, 11, 12)) {
            val result = ReverseTailLogReader.readLastLines(file, 1, maxLineBytes = limit)
            assertEquals(1, result.size)
            assertTrue("截断后应是完整汉字: $result", result[0].all { it == '文' })
            assertEquals(limit / 3, result[0].length)
        }
    }

    @Test
    fun overlongSingleLineLargeFile_isBoundedByMaxLines() {
        val builder = StringBuilder()
        for (index in 0 until 5000) builder.append("bullet-").append(index).append('|').append("x".repeat(50)).append('\n')
        val file = writeFile("big.txt", builder.toString())
        val result = ReverseTailLogReader.readLastLines(file, 10, chunkSize = 64, maxLineBytes = 256)
        assertEquals(10, result.size)
        assertEquals(4999, result.first().takeWhile { it != '|' }.removePrefix("bullet-").toInt())
        assertEquals(4990, result.last().takeWhile { it != '|' }.removePrefix("bullet-").toInt())
    }
}
