package app.shufang.reader.shufang.feature.diagnostics

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

/** 纯 JVM 单测：按天 `.txt` 命名、过期清理、单文件上限分片与脱敏落盘红线。 */
class DailyLogRotatorTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private lateinit var root: File
    private var now: Long = epoch(2026, 12, 22, 12, 0)

    @Before
    fun setUp() {
        root = File(System.getProperty("java.io.tmpdir"), "shufang-daily-test-${UUID.randomUUID()}")
        now = epoch(2026, 12, 22, 12, 0)
    }

    @After
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun epoch(year: Int, month: Int, day: Int, hour: Int, minute: Int): Long =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun newRotator(
        retentionDays: Int = DailyLogRotator.DEFAULT_RETENTION_DAYS,
        maxFileBytes: Long = DailyLogRotator.DEFAULT_MAX_FILE_BYTES,
        maxShardsPerDay: Int = DailyLogRotator.DEFAULT_MAX_SHARDS_PER_DAY,
        maxLineChars: Int = DailyLogRotator.DEFAULT_MAX_LINE_CHARS
    ): DailyLogRotator = DailyLogRotator(
        rootDir = root,
        initialRetentionDays = retentionDays,
        maxFileBytes = maxFileBytes,
        maxShardsPerDay = maxShardsPerDay,
        maxLineChars = maxLineChars,
        clock = { now },
        zoneId = zone
    )

    @Test
    fun dailyNaming_usesLocalDate_andKeepsOneLinePerRecord() {
        val rotator = newRotator()
        assertTrue(rotator.append("第一行 token", epoch(2026, 12, 22, 15, 30)))
        assertTrue(rotator.append("second\nline\r\nend", epoch(2026, 12, 22, 16, 0)))
        val files = rotator.listDailyFiles()
        assertEquals(1, files.size)
        assertEquals("shufang-2026-12-22.txt", files[0].name)
        assertEquals(LocalDate.of(2026, 12, 22), files[0].date)
        assertEquals(1, files[0].part)
        assertEquals("第一行 token\nsecond line  end\n", files[0].file.readText(Charsets.UTF_8))
    }

    @Test
    fun dailyNaming_usesConfiguredLocalTimezoneBoundary() {
        val rotator = newRotator()
        // 上海时间 2026-12-23 01:00 = UTC 2026-12-22 17:00，按本地日期必须落到 23 日文件。
        assertTrue(rotator.append("跨午夜", epoch(2026, 12, 23, 1, 0)))
        val files = rotator.listDailyFiles()
        assertEquals(1, files.size)
        assertEquals("shufang-2026-12-23.txt", files[0].name)
        assertEquals(LocalDate.of(2026, 12, 23), files[0].date)
    }

    @Test
    fun retention_keepsLastSevenCalendarDays_andAutoCleansOnAppend() {
        root.mkdirs()
        val dates = listOf(15, 16, 21, 22)
        for (day in dates) {
            File(root, "shufang-2026-12-$day.txt").writeText("old-$day\n", Charsets.UTF_8)
        }
        val rotator = newRotator(retentionDays = 7)
        // 今天 12-22：保留 12-16 ~ 12-22 共 7 天，12-15 必须被自动清理。
        assertTrue(rotator.append("today", now))
        val names = rotator.listDailyFiles().map { it.name }
        assertEquals(
            listOf("shufang-2026-12-16.txt", "shufang-2026-12-21.txt", "shufang-2026-12-22.txt"),
            names
        )
        assertFalse(File(root, "shufang-2026-12-15.txt").exists())

        File(root, "shufang-2026-12-10.txt").writeText("stale\n", Charsets.UTF_8)
        assertEquals(1, rotator.cleanupExpired())
        assertFalse(File(root, "shufang-2026-12-10.txt").exists())
        assertEquals(3, rotator.listDailyFiles().size)
    }

    @Test
    fun sharding_splitsOversizedFile_andCapsShardsPerDay() {
        val rotator = newRotator(maxFileBytes = 80, maxShardsPerDay = 3, maxLineChars = 64)
        for (index in 0 until 30) {
            assertTrue(rotator.append("line-$index-1234567890", now))
        }
        val files = rotator.listDailyFiles()
        assertTrue("超过单文件上限应分片", files.size in 2..3)
        assertEquals(3, files.size)
        assertTrue("同一天分片号应递增", files.any { it.part > 1 })
        for (item in files) {
            assertTrue("单个分片不得超过上限", item.sizeBytes <= 80L)
        }
        val newestFile = files.maxByOrNull { it.part } ?: error("must have newest shard")
        assertTrue(newestFile.file.readText(Charsets.UTF_8).contains("line-29-1234567890"))
        assertFalse("超出单日分片上限的最旧分片应被删除", rotator.totalBytes() > 240L)
    }

    @Test
    fun sharding_keepsAllLinesWhenUnderShardCap() {
        val rotator = newRotator(maxFileBytes = 60, maxShardsPerDay = 10, maxLineChars = 64)
        for (index in 0 until 6) {
            assertTrue(rotator.append("entry-abcdefgh-$index", now))
        }
        val content = rotator.listDailyFiles().joinToString("") { it.file.readText(Charsets.UTF_8) }
        for (index in 0 until 6) {
            assertTrue(content.contains("entry-abcdefgh-$index"))
        }
    }

    @Test
    fun redaction_neverWritesSecretsCredentialsOrTokensToDisk() {
        val rotator = newRotator()
        val githubToken = "ghp_" + "A".repeat(24)
        val jwt = "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.c2lnbmF0dXJl"
        val samples = listOf(
            "login password=hunter2 token=abc123 user alice@example.com ip 10.0.0.8 $githubToken",
            "Authorization: Bearer SUPERSECRET_BEARER_VALUE",
            "webdav https://alice:s3cr3t@dav.example.com/books?access_token=WEBDAV_KEY&page=2",
            "{\"password\":\"p@ss-value\",\"webdav_token\":\"tok-999\",\"url\":\"https://h.example.com/p?signature=SIGKEY\"}",
            "jwt $jwt"
        )
        for (sample in samples) assertTrue(rotator.append(sample, now))
        val stored = rotator.listDailyFiles().single().file.readText(Charsets.UTF_8)
        val forbidden = listOf(
            "hunter2", "abc123", "alice@example.com", "10.0.0.8", githubToken,
            "SUPERSECRET_BEARER_VALUE", "s3cr3t", "WEBDAV_KEY", "p@ss-value", "tok-999", "SIGKEY", jwt
        )
        for (secret in forbidden) {
            assertFalse("磁盘按天日志不得写入敏感值: $secret", stored.contains(secret))
        }
        assertTrue(stored.contains("[REDACTED]"))
        assertTrue("保留可读域名与路径便于排查", stored.contains("dav.example.com/books"))
        assertTrue("非敏感 query 参数保留", stored.contains("page=2"))
        assertEquals("每条记录只占一行", samples.size, stored.trimEnd('\n').lines().size)
    }

    @Test
    fun longLine_isTruncatedToMaxLineChars_toProtectDisk() {
        val rotator = newRotator(maxLineChars = 80)
        assertTrue(rotator.append("长".repeat(200) + "END", now))
        val line = rotator.listDailyFiles().single().file.readText(Charsets.UTF_8).trimEnd('\n')
        assertEquals(80, line.length)
        assertFalse(line.contains("END"))
    }

    @Test
    fun blankLines_doNotCreateDirectoryOrFile() {
        val rotator = newRotator()
        assertFalse(rotator.append("   \n\r  ", now))
        assertFalse(root.exists())
        assertTrue(rotator.append("ok", now))
        assertTrue(root.isDirectory)
        assertEquals(listOf("shufang-2026-12-22.txt"), rotator.listDailyFiles().map { it.name })
    }

    @Test
    fun readTail_returnsNewestFirst_andUnknownFileIsEmpty() {
        val rotator = newRotator()
        for (index in 0 until 10) assertTrue(rotator.append("line-$index", now))
        val name = rotator.listDailyFiles().single().name
        assertEquals(listOf("line-9", "line-8", "line-7"), rotator.readTail(name, 3))
        assertTrue(rotator.readTail("shufang-1999-01-01.txt", 3).isEmpty())
    }

    @Test
    fun clearAll_removesAllDailyFiles() {
        val rotator = newRotator()
        assertTrue(rotator.append("a", now))
        assertTrue(rotator.append("b", epoch(2026, 12, 23, 1, 0)))
        assertEquals(2, rotator.listDailyFiles().size)
        rotator.clearAll()
        assertTrue(rotator.listDailyFiles().isEmpty())
        assertEquals(0L, rotator.totalBytes())
    }
}
