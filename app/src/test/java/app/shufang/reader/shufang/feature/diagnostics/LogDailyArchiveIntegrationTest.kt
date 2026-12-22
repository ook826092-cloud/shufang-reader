package app.shufang.reader.shufang.feature.diagnostics

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.TimeUnit

/** 集成单测：引擎接线按天 `.txt` 归档 + 尾部倒序读取，且不破坏既有脱敏/开关/读取约定。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LogDailyArchiveIntegrationTest {

    private val tempRoots = ArrayList<File>()
    private var now: Long = 1_700_000_000_000L

    @Before
    fun setUp() {
        now = 1_700_000_000_000L
    }

    @After
    fun tearDown() {
        for (root in tempRoots) root.deleteRecursively()
    }

    private fun newRootDir(): File =
        File(System.getProperty("java.io.tmpdir"), "shufang-daily-integration-${UUID.randomUUID()}").also {
            tempRoots.add(it)
        }

    private fun newEngine(
        policy: LogRetentionPolicy = LogRetentionPolicy(enabled = true, retentionDays = 7)
    ): Pair<LogRetentionEngine, File> {
        val root = newRootDir()
        return LogRetentionEngine(
            rootDir = root,
            initialPolicy = policy,
            clock = { now }
        ) to root
    }

    private fun requestEntry(
        timestamp: Long,
        path: String = "/v1/books",
        body: String? = "三体原文段落绝不应写入按天日志",
        rawToken: String = "SECRET_TOKEN_VALUE"
    ): RequestLogEntry = RequestLogEntry(
        id = "req-$timestamp",
        timestamp = timestamp,
        method = "GET",
        url = "https://api.example.com$path?access_token=$rawToken&page=2",
        host = "api.example.com",
        path = path,
        statusCode = 200,
        durationMs = 42,
        protocol = "h2",
        requestHeaders = mapOf("Authorization" to "Bearer $rawToken"),
        responseHeaders = mapOf("Set-Cookie" to "sid=$rawToken"),
        responseBodySummary = body,
        raw = RequestLogRaw(
            url = "https://api.example.com$path?access_token=$rawToken&page=2",
            requestHeaders = mapOf("Authorization" to "Bearer $rawToken"),
            responseBodySummary = body
        )
    )

    private fun expectedDailyName(timestamp: Long): String {
        val date = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
        return "shufang-$date.txt"
    }

    @Test
    fun appendWritesSanitizedDailyTxtSummary_withoutSecretsOrBookBody() {
        val (engine, root) = newEngine()
        val request = requestEntry(now)
        assertTrue(engine.append(LogChannel.REQUEST, now, request.toJsonLine()))
        val error = ErrorLogEntry(
            id = "err-1",
            timestamp = now + 1000L,
            source = ErrorSource.BUSINESS,
            tag = "webdav",
            message = "上传失败 password=hunter2 token=abc123",
            exceptionType = "java.io.IOException",
            threadName = "worker-1",
            stackTrace = "java.io.IOException: disk full",
            appVersion = "1.0.0",
            deviceModel = "Test",
            androidVersion = "Android 15"
        )
        assertTrue(engine.append(LogChannel.ERROR, error.timestamp, error.toJsonLine()))

        val dailyFiles = engine.dailyFiles()
        assertEquals(1, dailyFiles.size)
        assertEquals(expectedDailyName(now), dailyFiles.single().name)
        assertEquals(File(root, LogRetentionEngine.DAILY_DIR_NAME).absolutePath, dailyFiles.single().file.parentFile?.absolutePath)

        val stored = dailyFiles.single().file.readText(Charsets.UTF_8)
        assertTrue(stored.contains("[请求] GET api.example.com/v1/books 200 42ms"))
        assertTrue(stored.contains("[报错] 业务报错 webdav:"))
        assertTrue(stored.contains("[REDACTED]"))
        val forbidden = listOf(
            "SECRET_TOKEN_VALUE", "三体原文段落", "hunter2", "abc123",
            "Authorization", "Set-Cookie", "stackTrace"
        )
        for (secret in forbidden) {
            assertFalse("按天日志不得包含 $secret => $stored", stored.contains(secret))
        }

        // 既有通道存储与倒序读取契约不变：readAll 仍返回最旧→最新且可完整解析（含私有 raw 契约）。
        val lines = engine.readAll(LogChannel.REQUEST)
        assertEquals(1, lines.size)
        val parsed = RequestLogEntry.fromJsonLine(lines.single()) ?: error("通道日志应可解析")
        assertEquals("/v1/books", parsed.path)
        assertTrue(parsed.raw?.url.orEmpty().contains("SECRET_TOKEN_VALUE"))

        // 尾部倒序预览：最新记录在最前。
        val tail = engine.readDailyTail(expectedDailyName(now), 1)
        assertEquals(1, tail.size)
        assertTrue(tail.single().contains("[报错]"))
        assertTrue(engine.readDailyTail("shufang-1999-01-01.txt", 5).isEmpty())
    }

    @Test
    fun readAllKeepsOldestToNewestOrder_forLatestLimit() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true))
        for (index in 0 until 5) {
            val ts = now + index
            assertTrue(engine.append(LogChannel.REQUEST, ts, requestEntry(ts, path = "/only-$index", body = null).toJsonLine()))
        }
        val latestTwo = engine.readAll(LogChannel.REQUEST, 2)
            .mapNotNull { RequestLogEntry.fromJsonLine(it)?.path }
        assertEquals(listOf("/only-3", "/only-4"), latestTwo)
    }

    @Test
    fun cleanupExpiredDailyLogs_deletesFilesOlderThanRetention() {
        val (engine, root) = newEngine()
        assertTrue(engine.append(LogChannel.REQUEST, now, requestEntry(now).toJsonLine()))
        val dailyDir = File(root, LogRetentionEngine.DAILY_DIR_NAME)
        val oldFile = File(dailyDir, "shufang-1990-01-01.txt").apply { writeText("old\n", Charsets.UTF_8) }
        assertEquals(2, engine.dailyFiles().size)
        assertEquals(1, engine.cleanupExpiredDailyLogs())
        assertFalse(oldFile.exists())
        assertEquals(1, engine.dailyFiles().size)
    }

    @Test
    fun updatePolicyAndClockAdvance_trimExpiredDailyFile() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true, retentionDays = 7))
        assertTrue(engine.append(LogChannel.REQUEST, now, requestEntry(now).toJsonLine()))
        assertEquals(1, engine.dailyFiles().size)
        now += TimeUnit.DAYS.toMillis(8)
        engine.updatePolicy(LogRetentionPolicy(enabled = true, retentionDays = 7))
        assertTrue("超过 7 天的按天文件应随策略清理", engine.dailyFiles().isEmpty())
    }

    @Test
    fun masterSwitchOff_neverCreatesDailyDirectoryOrWritesDisk() {
        val (engine, root) = newEngine(LogRetentionPolicy.DEFAULT)
        assertFalse(engine.append(LogChannel.REQUEST, now, requestEntry(now).toJsonLine()))
        assertFalse(engine.append(LogChannel.ERROR, now, "{\"ts\":$now,\"tag\":\"x\"}"))
        assertFalse(root.exists())
        assertTrue(engine.dailyFiles().isEmpty())
        assertTrue(engine.readDailyTail("shufang-2026-12-22.txt", 10).isEmpty())
    }

    @Test
    fun clearAll_removesDailyFilesToo() {
        val (engine, _) = newEngine()
        assertTrue(engine.append(LogChannel.REQUEST, now, requestEntry(now).toJsonLine()))
        assertEquals(1, engine.dailyFiles().size)
        engine.clearAll()
        assertTrue(engine.dailyFiles().isEmpty())
        assertEquals(0, engine.readAll(LogChannel.REQUEST).size)
    }
}
