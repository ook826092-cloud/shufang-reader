package app.shufang.reader.shufang.feature.diagnostics

import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext

/**
 * 轨道 C 单测：保留策略（总开关 / 永久 / 仅时间 / 仅大小 FIFO / 双开 OR）、
 * 大载荷省略占位、网络拦截器脱敏、未捕获异常链式转发、协程处理器、三格式导出与敏感头脱敏。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class LogRetentionAndExportTest {

    private lateinit var tempRoots: MutableList<File>
    private var now: Long = 1_700_000_000_000L
    private var originalDefaultHandler: Thread.UncaughtExceptionHandler? = null

    @Before
    fun setUp() {
        tempRoots = ArrayList()
        now = 1_700_000_000_000L
        originalDefaultHandler = Thread.getDefaultUncaughtExceptionHandler()
    }

    @After
    fun tearDown() {
        Thread.setDefaultUncaughtExceptionHandler(originalDefaultHandler)
        for (root in tempRoots) {
            root.deleteRecursively()
        }
    }

    private fun newRootDir(): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "shufang-log-test-${UUID.randomUUID()}")
        tempRoots.add(dir)
        return dir
    }

    private fun newEngine(
        policy: LogRetentionPolicy = LogRetentionPolicy.DEFAULT,
        segmentMaxBytes: Long = LogRetentionEngine.DEFAULT_SEGMENT_MAX_BYTES
    ): Pair<LogRetentionEngine, File> {
        val root = newRootDir()
        val engine = LogRetentionEngine(
            rootDir = root,
            initialPolicy = policy,
            clock = { now },
            segmentMaxBytes = segmentMaxBytes
        )
        return engine to root
    }

    private fun requestLine(
        timestamp: Long,
        path: String = "/r/$timestamp",
        bodySummary: String? = null,
        url: String = "https://api.example.com$path",
        status: Int? = 200,
        headers: Map<String, String> = emptyMap()
    ): String = RequestLogEntry(
        id = "id-$timestamp-$path",
        timestamp = timestamp,
        method = "GET",
        url = url,
        host = "api.example.com",
        path = path,
        statusCode = status,
        durationMs = 42,
        protocol = "http/1.1",
        requestHeaders = headers,
        responseHeaders = headers,
        responseBodySummary = bodySummary
    ).toJsonLine()

    // ─── 1. 总开关关闭不记录 ───

    @Test
    fun masterSwitchOff_writesNothingToDisk_andRecordsNothing() {
        val (engine, root) = newEngine()
        assertFalse(engine.policy.enabled)
        assertFalse(engine.append(LogChannel.REQUEST, now, requestLine(now)))
        assertFalse(engine.append(LogChannel.ERROR, now, "{\"ts\":$now,\"tag\":\"x\"}"))
        assertEquals(0, engine.readAll(LogChannel.REQUEST).size)
        assertEquals(0, engine.stats().totalBytes)
        assertFalse("总开关关闭时不应创建日志目录", root.exists())

        val logger = CrashAndErrorLogger(
            engine = engine,
            deviceInfoProvider = { DeviceInfo("1.0.0", "TestDevice", "Android 15") },
            clock = { now }
        )
        assertNull(logger.recordError("sync", "boom"))
        logger.recordBreadcrumb("打开书籍")
        assertEquals(0, logger.breadcrumbs.size)
        assertFalse(root.exists())

        // 开启 → 写入 → 关闭：关闭后不再产生任何磁盘写入
        engine.updatePolicy(LogRetentionPolicy(enabled = true))
        assertTrue(engine.append(LogChannel.REQUEST, now, requestLine(now)))
        val filesAfterEnable = root.walkTopDown().filter { it.isFile }.toList()
        assertTrue(filesAfterEnable.isNotEmpty())
        val sizesBefore = filesAfterEnable.associate { it.absolutePath to it.length() }

        engine.updatePolicy(LogRetentionPolicy(enabled = false))
        assertFalse(engine.append(LogChannel.REQUEST, now + 1000, requestLine(now + 1000, path = "/after-off")))
        for ((path, sizeBefore) in sizesBefore) {
            assertEquals("关闭后文件不应再变化: $path", sizeBefore, File(path).length())
        }
        assertEquals(1, engine.readAll(LogChannel.REQUEST).size)
    }

    // ─── 2. 默认永久保留 ───

    @Test
    fun enabledPolicy_defaultsToPermanentRetention() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true))
        engine.updatePolicy(LogRetentionPolicy(enabled = true))
        val policy = engine.policy
        assertTrue(policy.enabled)
        assertNull(policy.retentionDays)
        assertNull(policy.maxSizeMb)
        assertFalse(policy.hasTimeLimit)
        assertFalse(policy.hasSizeLimit)

        val veryOld = now - TimeUnit.DAYS.toMillis(3650)
        assertTrue(engine.append(LogChannel.REQUEST, veryOld, requestLine(veryOld, path = "/old")))
        assertTrue(engine.append(LogChannel.REQUEST, now, requestLine(now, path = "/new")))

        // 时钟推进十年并触发策略检查：永久保留下仍一条不少
        now += TimeUnit.DAYS.toMillis(3650)
        engine.updatePolicy(LogRetentionPolicy(enabled = true))
        val lines = engine.readAll(LogChannel.REQUEST)
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("/old"))
        assertTrue(lines[1].contains("/new"))
    }

    // ─── 3. 仅按时间删 ───

    @Test
    fun timeOnlyRetention_purgesEntriesOlderThanDays() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true, retentionDays = 7))
        val day = TimeUnit.DAYS.toMillis(1)
        val old1 = now - 8 * day
        val old2 = now - 7 * day - 1000
        val recent = now - 60_000

        assertTrue(engine.append(LogChannel.REQUEST, old1, requestLine(old1, path = "/old1")))
        assertTrue(engine.append(LogChannel.REQUEST, old2, requestLine(old2, path = "/old2")))
        assertTrue(engine.append(LogChannel.REQUEST, recent, requestLine(recent, path = "/recent")))

        val remaining = engine.readAll(LogChannel.REQUEST)
        assertEquals(1, remaining.size)
        assertTrue(remaining[0].contains("/recent"))
        assertEquals(1, engine.stats().requestCount)

        // 再推进 8 天：剩下的 recent 也过期，策略更新/下次写入时被清掉
        now += 8 * day
        engine.updatePolicy(LogRetentionPolicy(enabled = true, retentionDays = 7))
        assertEquals(0, engine.readAll(LogChannel.REQUEST).size)
        assertEquals(0L, engine.totalBytes())
    }

    @Test
    fun timeRetention_trimsPartialSegment_keepingNewerLines() {
        val (engine, _) = newEngine(
            policy = LogRetentionPolicy(enabled = true, retentionDays = 7),
            segmentMaxBytes = 1024 * 1024
        )
        val day = TimeUnit.DAYS.toMillis(1)
        // 同一条分片里：两条过期 + 一条未过期
        assertTrue(engine.append(LogChannel.ERROR, now - 9 * day, "{\"ts\":${now - 9 * day},\"tag\":\"old-a\"}"))
        assertTrue(engine.append(LogChannel.ERROR, now - 8 * day, "{\"ts\":${now - 8 * day},\"tag\":\"old-b\"}"))
        assertTrue(engine.append(LogChannel.ERROR, now - 1000, "{\"ts\":${now - 1000},\"tag\":\"fresh\"}"))

        val remaining = engine.readAll(LogChannel.ERROR)
        assertEquals(1, remaining.size)
        assertTrue(remaining[0].contains("fresh"))
        assertEquals(1, engine.stats().segmentCount)
    }

    // ─── 4. 仅按大小 FIFO 删 ───

    @Test
    fun sizeOnlyRetention_deletesOldestEntriesFifo() {
        val (engine, _) = newEngine(
            policy = LogRetentionPolicy(enabled = true, maxSizeMb = 1),
            segmentMaxBytes = 64L * 1024L
        )
        val contentPerEntry = 50_000
        val totalEntries = 30
        val paths = ArrayList<String>()
        for (index in 0 until totalEntries) {
            val ts = now + index
            val path = "/item-$index"
            paths.add(path)
            val line = requestLine(ts, path = path, bodySummary = "x".repeat(contentPerEntry))
            assertTrue("第 $index 条应写入", engine.append(LogChannel.REQUEST, ts, line))
            assertTrue("任何时刻不得超过大小上限", engine.totalBytes() <= LogRetentionPolicy.BYTES_PER_MB)
        }

        val lines = engine.readAll(LogChannel.REQUEST)
        val keptPaths = lines.map { RequestLogEntry.fromJsonLine(it)?.path }
        assertTrue("应删除最旧条目", keptPaths.size in 1 until totalEntries)
        assertFalse("最旧条目必须已被 FIFO 删除", "/item-0" in keptPaths)
        assertEquals("最新条目必须保留", "/item-${totalEntries - 1}", keptPaths.last())
        // 保留的必须是时间上连续的尾巴（FIFO 不乱序）
        val keptIndexes = keptPaths.map { it?.removePrefix("/item-")?.toIntOrNull() ?: -1 }
        assertEquals(keptIndexes.sorted(), keptIndexes)
        assertEquals(totalEntries - 1, keptIndexes.last())
        assertTrue(engine.totalBytes() <= LogRetentionPolicy.BYTES_PER_MB)
        assertNull(engine.lastError)
    }

    // ─── 5. 双开 OR：哪个先达到就先按哪个删 ───

    @Test
    fun bothRules_timeReachedFirst_purgesByTime() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true, retentionDays = 7, maxSizeMb = 1))
        val day = TimeUnit.DAYS.toMillis(1)
        val smallBody = "a".repeat(2_000)
        for (index in 0 until 5) {
            val ts = now - 5 * day + index
            assertTrue(engine.append(LogChannel.REQUEST, ts, requestLine(ts, path = "/early-$index", bodySummary = smallBody)))
        }
        assertTrue("远未触及 1MB 上限", engine.totalBytes() < LogRetentionPolicy.BYTES_PER_MB / 4)
        assertEquals(5, engine.readAll(LogChannel.REQUEST).size)

        // 日历推进 8 天 → 旧条目触发时间规则
        now += 8 * day
        assertTrue(engine.append(LogChannel.REQUEST, now, requestLine(now, path = "/after-gap", bodySummary = smallBody)))
        val lines = engine.readAll(LogChannel.REQUEST)
        assertEquals("时间规则先到：旧条目应按时间被清除", 1, lines.size)
        assertTrue(lines[0].contains("/after-gap"))
    }

    @Test
    fun bothRules_sizeReachedFirst_purgesBySizeEvenWithinTimeWindow() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true, retentionDays = 7, maxSizeMb = 1))
        val contentPerEntry = 50_000
        val totalEntries = 30
        for (index in 0 until totalEntries) {
            val ts = now + index * 100L // 全部在 7 天窗口内，时间规则不会删任何条目
            val line = requestLine(ts, path = "/burst-$index", bodySummary = "y".repeat(contentPerEntry))
            assertTrue(engine.append(LogChannel.REQUEST, ts, line))
            assertTrue(engine.totalBytes() <= LogRetentionPolicy.BYTES_PER_MB)
        }
        val keptPaths = engine.readAll(LogChannel.REQUEST).map { RequestLogEntry.fromJsonLine(it)?.path }
        assertTrue("大小规则先到：应已删除最旧条目", keptPaths.size in 1 until totalEntries)
        assertFalse("/burst-0" in keptPaths)
        assertEquals("/burst-${totalEntries - 1}", keptPaths.last())
    }

    @Test
    fun disabledPolicy_doesNotPurgeExistingLogs_evenIfRulesConfigured() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true))
        val day = TimeUnit.DAYS.toMillis(1)
        assertTrue(engine.append(LogChannel.REQUEST, now - 30 * day, requestLine(now - 30 * day, path = "/keep")))
        engine.updatePolicy(LogRetentionPolicy(enabled = false, retentionDays = 1, maxSizeMb = 1))
        engine.updatePolicy(LogRetentionPolicy(enabled = false, retentionDays = 1, maxSizeMb = 1))
        assertEquals(1, engine.readAll(LogChannel.REQUEST).size)
    }

    @Test
    fun policyNormalization_treatsNonPositiveAsDisabled() {
        val policy = LogRetentionPolicy(enabled = true, retentionDays = 0, maxSizeMb = -5).normalized()
        assertNull(policy.retentionDays)
        assertNull(policy.maxSizeMb)
        assertNull(policy.retentionMillis)
        assertNull(policy.maxSizeBytes)
        assertEquals(LogRetentionPolicy.RETENTION_DAY_OPTIONS, listOf(7, 14, 30, 90))
        assertEquals(LogRetentionPolicy.SIZE_MB_OPTIONS, listOf(50, 100, 200))
    }

    // ─── 6. 大载荷省略占位 ───

    @Test
    fun largePayloadOmitter_replacesBase64BinaryAndLongTextWithPlaceholders() {
        val inlineImage = "data:image/png;base64," + "A".repeat(2048)
        val omittedImage = LargePayloadOmitter.processTextSummary(inlineImage, omitLargePayloads = true)
        assertTrue(omittedImage.contains("[BASE64_OMITTED"))
        assertTrue(omittedImage.contains("data:image/png;base64,"))
        assertFalse(omittedImage.contains("A".repeat(100)))

        val rawBase64 = "QUJD".repeat(200) // 800 字符
        val omittedRaw = LargePayloadOmitter.processTextSummary("{\"img\":\"$rawBase64\"}", omitLargePayloads = true)
        assertTrue(omittedRaw.contains("[BASE64_OMITTED"))
        assertFalse(omittedRaw.contains("QUJDQUJD"))

        val longText = "长".repeat(10_000)
        val omittedText = LargePayloadOmitter.processTextSummary(longText, omitLargePayloads = true, maxChars = 4096)
        assertTrue(omittedText.contains("[长文本已省略"))
        assertTrue(omittedText.length < 1000)

        // 关闭省略：base64 保留，长文本只做硬截断
        val keptImage = LargePayloadOmitter.processTextSummary(inlineImage, omitLargePayloads = false)
        assertEquals(inlineImage, keptImage)
        val keptText = LargePayloadOmitter.processTextSummary(longText, omitLargePayloads = false, maxChars = 4096)
        assertTrue(keptText.startsWith("长".repeat(4096)))
        assertTrue(keptText.contains("[已截断"))
        assertTrue(keptText.length < 4096 + 64)

        // 二进制类型
        assertTrue(LargePayloadOmitter.isBinaryContentType("image/png"))
        assertTrue(LargePayloadOmitter.isBinaryContentType("application/octet-stream"))
        assertFalse(LargePayloadOmitter.isTextualContentType("image/jpeg"))
        assertTrue(LargePayloadOmitter.isTextualContentType("application/json; charset=utf-8"))
        val binaryNote = LargePayloadOmitter.describeBinaryPayload("image/png", 2048)
        assertTrue(binaryNote.contains("二进制载荷已省略"))
        assertTrue(binaryNote.contains("image/png"))
        assertTrue(binaryNote.contains("2.0 KB"))
    }

    // ─── 7. 网络拦截器（脱敏 + 省略大载荷 + 总开关） ───

    @Test
    fun networkInterceptor_redactsHeadersAndQuery_andOmitsLargeBase64Payload() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true))
        val omitFlag = AtomicInteger(1)
        val interceptor = NetworkLogInterceptor(
            engine = engine,
            omitLargePayloads = { omitFlag.get() == 1 },
            clock = { now }
        )
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val server = MockWebServer()
        server.start()
        try {
            val bigBase64 = "A".repeat(600)
            val jsonBody = "{\"image\":\"data:image/png;base64,$bigBase64\",\"title\":\"三体\"}"
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "application/json; charset=utf-8")
                    .addHeader("Set-Cookie", "session=COOKIE_SECRET_VALUE; HttpOnly")
                    .addHeader("X-Trace-Id", "trace-123")
                    .setBody(jsonBody)
            )
            val binaryBytes = ByteArray(1024) { 7 }
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "image/png")
                    .setBody(okio.Buffer().write(binaryBytes))
            )

            val firstUrl = server.url("/v1/search").newBuilder()
                .addQueryParameter("q", "三体")
                .addQueryParameter("access_token", "SECRET_TOKEN_VALUE")
                .addQueryParameter("page", "2")
                .build()
            val request = Request.Builder()
                .url(firstUrl)
                .header("Authorization", "Bearer SUPERSECRET_JWT_VALUE")
                .header("Cookie", "sid=COOKIE_SECRET_VALUE")
                .header("X-API-Key", "KEY_SECRET_VALUE")
                .header("Accept", "application/json")
                .build()
            client.newCall(request).execute().use { response ->
                assertEquals(200, response.code)
                assertEquals("响应体应原样返回给业务层", jsonBody, response.body?.string())
            }

            // 第二次请求：二进制响应
            val binaryRequest = Request.Builder().url(server.url("/cover.png")).build()
            client.newCall(binaryRequest).execute().use { response ->
                assertEquals(200, response.code)
                assertEquals(1024, response.body?.bytes()?.size ?: -1)
            }

            val lines = engine.readAll(LogChannel.REQUEST)
            assertEquals(2, lines.size)

            val first = RequestLogEntry.fromJsonLine(lines[0])
                ?: error("请求日志行应可解析")
            assertNotNull(first)
            assertEquals("GET", first.method)
            assertEquals(200, first.statusCode)
            assertTrue(first.url.contains("access_token=[REDACTED]"))
            assertFalse(first.url.contains("SECRET_TOKEN_VALUE"))
            assertTrue(first.url.contains("page=2"))
            assertTrue(first.url.contains("q="))
            assertFalse(first.responseBodySummary.orEmpty().contains("A".repeat(100)))
            assertTrue(first.responseBodySummary.orEmpty().contains("[BASE64_OMITTED"))
            val auth = first.requestHeaders.entries.first { it.key.equals("Authorization", true) }.value
            assertEquals("Bearer [REDACTED]", auth)
            val cookie = first.requestHeaders.entries.first { it.key.equals("Cookie", true) }.value
            assertEquals("[REDACTED]", cookie)
            val apiKey = first.requestHeaders.entries.first { it.key.equals("X-API-Key", true) }.value
            assertEquals("[REDACTED]", apiKey)
            val setCookie = first.responseHeaders.entries.first { it.key.equals("Set-Cookie", true) }.value
            assertEquals("[REDACTED]", setCookie)
            val trace = first.responseHeaders.entries.first { it.key.equals("X-Trace-Id", true) }.value
            assertEquals("trace-123", trace)

            // 对外展示/默认导出的字段保持脱敏；原始敏感字段仅保存在私有 raw 中供本地查看。
            assertNotNull("开启总开关后应在私有条目中保留 raw 供本地原文视图使用", first.raw)
            val raw = first.raw ?: error("raw 应存在")
            assertTrue(raw.url.orEmpty().contains("access_token=SECRET_TOKEN_VALUE"))
            assertEquals("Bearer SUPERSECRET_JWT_VALUE", raw.requestHeaders["Authorization"])
            assertEquals("sid=COOKIE_SECRET_VALUE", raw.requestHeaders["Cookie"])
            assertEquals("KEY_SECRET_VALUE", raw.requestHeaders["X-API-Key"])
            assertTrue(raw.responseHeaders["Set-Cookie"].orEmpty().contains("COOKIE_SECRET_VALUE"))
            assertTrue(first.responseBodySummary.orEmpty().contains("[BASE64_OMITTED"))
            assertFalse(first.responseBodySummary.orEmpty().contains("SUPERSECRET_JWT_VALUE"))

            val second = RequestLogEntry.fromJsonLine(lines[1])
                ?: error("第二条请求日志行应可解析")
            assertNotNull(second)
            assertTrue(second.responseBodySummary.orEmpty().contains("二进制载荷已省略"))
            assertTrue(second.responseBodySummary.orEmpty().contains("image/png"))
            assertTrue(engine.lastError == null)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun networkInterceptor_whenOmitOff_keepsBase64_andWhenSwitchedOff_logsNothing() {
        val (engine, root) = newEngine(LogRetentionPolicy(enabled = true))
        val interceptor = NetworkLogInterceptor(
            engine = engine,
            omitLargePayloads = { false },
            clock = { now }
        )
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        val server = MockWebServer()
        server.start()
        try {
            val base64Payload = "QUJD".repeat(150) // 600 字符
            server.enqueue(
                MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Type", "application/json")
                    .setBody("{\"data\":\"$base64Payload\"}")
            )
            client.newCall(Request.Builder().url(server.url("/keep")).build()).execute().use { it.body?.string() }
            val kept = RequestLogEntry.fromJsonLine(engine.readAll(LogChannel.REQUEST).single())
                ?: error("请求日志行应可解析")
            assertNotNull(kept)
            assertTrue(kept.responseBodySummary.orEmpty().contains(base64Payload))
            assertFalse(kept.responseBodySummary.orEmpty().contains("BASE64_OMITTED"))

            // 关闭总开关后：请求正常放行，但零记录、零磁盘写入
            engine.updatePolicy(LogRetentionPolicy(enabled = false))
            val filesBefore = root.walkTopDown().filter { it.isFile }.associate { it.absolutePath to it.length() }
            server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
            client.newCall(Request.Builder().url(server.url("/not-logged")).build()).execute().use { response ->
                assertEquals(200, response.code)
                assertEquals("ok", response.body?.string())
            }
            assertEquals(1, engine.readAll(LogChannel.REQUEST).size)
            for ((path, size) in filesBefore) {
                assertEquals(size, File(path).length())
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun networkInterceptor_recordsIoFailureAndRethrows() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true))
        val interceptor = NetworkLogInterceptor(engine = engine, clock = { now })
        val client = OkHttpClient.Builder().addInterceptor(interceptor).build()
        // 127.0.0.1:1 基本必然连接失败
        val failed = try {
            client.newCall(Request.Builder().url("http://127.0.0.1:1/unreachable?token=SECRET_Q").build()).execute()
            false
        } catch (e: java.io.IOException) {
            true
        }
        assertTrue("网络异常必须原样抛出", failed)
        val lines = engine.readAll(LogChannel.REQUEST)
        assertEquals(1, lines.size)
        val entry = RequestLogEntry.fromJsonLine(lines.single())
            ?: error("失败请求日志行应可解析")
        assertNotNull(entry)
        assertNull(entry.statusCode)
        assertNotNull(entry.error)
        assertTrue(entry.url.contains("token=[REDACTED]"))
        assertFalse(entry.url.contains("SECRET_Q"))
        assertTrue("私有 raw 应保留原始失败 URL", entry.raw?.url.orEmpty().contains("SECRET_Q"))
    }

    // ─── 8. 未捕获异常链式转发 + 协程处理器 + 面包屑 ───

    @Test
    fun uncaughtHandler_recordsThenChainsToPreviousHandler() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true))
        val logger = CrashAndErrorLogger(
            engine = engine,
            deviceInfoProvider = { DeviceInfo("1.2.3", "Pixel Test", "Android 15 (API 35)") },
            clock = { now }
        )
        logger.recordBreadcrumb("打开书籍《三体》")
        now += 1000
        logger.recordBreadcrumb("点击目录")
        assertEquals(2, logger.breadcrumbs.size)

        val previousThread = AtomicReference<Thread?>()
        val previousError = AtomicReference<Throwable?>()
        val previousCalls = AtomicInteger(0)
        val previousHandler = Thread.UncaughtExceptionHandler { thread, throwable ->
            previousCalls.incrementAndGet()
            previousThread.set(thread)
            previousError.set(throwable)
        }
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        val installed = logger.install()
        try {
            assertEquals(installed, Thread.getDefaultUncaughtExceptionHandler())
            val crashThread = Thread("crash-thread-1")
            val crash = IllegalStateException("boom token=SECRET_TOKEN_VALUE")
            installed.uncaughtException(crashThread, crash)

            assertEquals("原处理器必须被链式调用（不吞崩溃）", 1, previousCalls.get())
            assertEquals(crashThread, previousThread.get())
            assertEquals(crash, previousError.get())

            val lines = engine.readAll(LogChannel.ERROR)
            assertEquals(1, lines.size)
            val entry = ErrorLogEntry.fromJsonLine(lines.single())
                ?: error("报错日志行应可解析")
            assertNotNull(entry)
            assertEquals(ErrorSource.UNCAUGHT, entry.source)
            assertEquals("crash-thread-1", entry.threadName)
            assertEquals("java.lang.IllegalStateException", entry.exceptionType)
            assertFalse("消息里的 token 必须脱敏", entry.message.contains("SECRET_TOKEN_VALUE"))
            assertTrue(entry.message.contains("[REDACTED]"))
            assertTrue(entry.stackTrace.contains("java.lang.IllegalStateException"))
            assertTrue(entry.stackTrace.contains("at app.shufang.reader.shufang.feature.diagnostics.LogRetentionAndExportTest"))
            assertTrue("完整堆栈应包含多个帧", entry.stackTrace.lines().count { it.trim().startsWith("at ") } >= 2)
            assertEquals("1.2.3", entry.appVersion)
            assertEquals("Pixel Test", entry.deviceModel)
            assertEquals("Android 15 (API 35)", entry.androidVersion)
            assertEquals(2, entry.breadcrumbs.size)
            assertEquals("打开书籍《三体》", entry.breadcrumbs[0].action)
            assertEquals("点击目录", entry.breadcrumbs[1].action)
        } finally {
            logger.uninstall()
        }
        assertEquals(previousHandler, Thread.getDefaultUncaughtExceptionHandler())
    }

    @Test
    fun uncaughtHandler_whenSwitchOff_stillChainsWithoutRecording() {
        val (engine, root) = newEngine(LogRetentionPolicy.DEFAULT)
        val logger = CrashAndErrorLogger(
            engine = engine,
            deviceInfoProvider = { DeviceInfo("1.0.0", "Test", "Android 15") },
            clock = { now }
        )
        val previousCalls = AtomicInteger(0)
        val previousHandler = Thread.UncaughtExceptionHandler { _, _ -> previousCalls.incrementAndGet() }
        Thread.setDefaultUncaughtExceptionHandler(previousHandler)
        val installed = logger.install()
        try {
            installed.uncaughtException(Thread("t"), RuntimeException("off"))
            assertEquals(1, previousCalls.get())
            assertEquals(0, engine.readAll(LogChannel.ERROR).size)
            assertFalse(root.exists())
        } finally {
            logger.uninstall()
        }
    }

    @Test
    fun businessErrorAndCoroutineHandler_recordWithSourceAndBreadcrumbs() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true))
        val logger = CrashAndErrorLogger(
            engine = engine,
            deviceInfoProvider = { DeviceInfo("2.0.0", "Device-X", "Android 14") },
            clock = { now }
        )
        logger.recordBreadcrumb("同步开始")
        val business = logger.recordError(
            tag = "webdav",
            message = "上传失败 password=hunter2",
            throwable = IllegalArgumentException("bad input"),
            extra = mapOf("url" to "https://dav.example.com/a?token=SECRET")
        ) ?: error("业务报错应写入成功")
        assertNotNull(business)
        assertFalse(business.message.contains("hunter2"))
        assertFalse(business.extra["url"].orEmpty().contains("SECRET"))

        val handler = logger.coroutineExceptionHandler("sync-scope")
        handler.handleException(EmptyCoroutineContext, RuntimeException("coroutine boom"))
        val entries = engine.readAll(LogChannel.ERROR).mapNotNull { ErrorLogEntry.fromJsonLine(it) }
        assertEquals(2, entries.size)
        assertEquals(ErrorSource.BUSINESS, entries[0].source)
        assertEquals("webdav", entries[0].tag)
        assertEquals(ErrorSource.COROUTINE, entries[1].source)
        assertEquals("sync-scope", entries[1].tag)
        assertTrue(entries[1].stackTrace.contains("RuntimeException"))
        assertEquals(1, entries[1].breadcrumbs.size)
    }

    @Test
    fun breadcrumbRingBuffer_keepsOnlyRecentCapacity() {
        val buffer = BreadcrumbRingBuffer(capacity = 3)
        for (index in 0 until 5) buffer.record(index.toLong(), "action-$index")
        val snapshot = buffer.snapshot()
        assertEquals(3, snapshot.size)
        assertEquals(listOf("action-2", "action-3", "action-4"), snapshot.map { it.action })
        buffer.clear()
        assertEquals(0, buffer.size)
    }

    // ─── 9. 三格式导出与脱敏 ───

    @Test
    fun exportThreeFormats_redactsSensitiveHeadersQueryAndText() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true, retentionDays = 14, maxSizeMb = 200))
        val requestHeaders = mapOf(
            "Authorization" to "Bearer SUPERSECRET_JWT_VALUE",
            "Cookie" to "sid=COOKIE_SECRET_VALUE",
            "X-API-Key" to "KEY_SECRET_VALUE",
            "Accept" to "application/json"
        )
        val responseHeaders = mapOf(
            "Set-Cookie" to "sid=COOKIE_SECRET_VALUE; HttpOnly",
            "Content-Type" to "application/json"
        )
        val request = RequestLogEntry(
            id = "req-1",
            timestamp = now - 2_000,
            method = "POST",
            url = "https://api.example.com/v1/books?q=三体&access_token=SECRET_TOKEN_VALUE&page=2",
            host = "api.example.com",
            path = "/v1/books",
            statusCode = 200,
            durationMs = 128,
            protocol = "h2",
            requestHeaders = requestHeaders,
            responseHeaders = responseHeaders,
            responseBodySummary = "{\"ok\":true,\"token\":\"SECRET_TOKEN_VALUE\",\"note\":\"联系 alice@example.com\"}",
            responseBytes = 2048
        )
        val stackFrames = buildString {
            append("java.lang.IllegalStateException: boom\n")
            for (index in 0 until 40) {
                append("\tat app.shufang.reader.reader.Frame$index.run(Frame$index.kt:$index)\n")
            }
            append("Caused by: java.io.IOException: disk full\n")
            append("\tat app.shufang.reader.reader.Io.kt:99\n")
        }
        val error = ErrorLogEntry(
            id = "err-1",
            timestamp = now - 1_000,
            source = ErrorSource.UNCAUGHT,
            tag = "uncaught",
            message = "Bearer SUPERSECRET_JWT_VALUE failed for alice@example.com from 192.168.1.10",
            exceptionType = "java.lang.IllegalStateException",
            threadName = "main",
            stackTrace = stackFrames,
            appVersion = "1.2.3",
            deviceModel = "Pixel Test",
            androidVersion = "Android 15 (API 35)",
            breadcrumbs = listOf(
                Breadcrumb(now - 5000, "打开书籍"),
                Breadcrumb(now - 3000, "翻页 token=SECRET_TOKEN_VALUE")
            ),
            extra = mapOf("bookUrl" to "https://cdn.example.com/book.epub?signature=KEY_SECRET_VALUE")
        )
        assertTrue(engine.append(LogChannel.REQUEST, request.timestamp, request.toJsonLine()))
        assertTrue(engine.append(LogChannel.ERROR, error.timestamp, error.toJsonLine()))
        // 一条损坏行应被容错跳过并计入元信息
        assertTrue(engine.append(LogChannel.REQUEST, now - 500, "not-a-valid-json-line"))

        val redactor = LogRedactor()
        val exporter = LogExporter(
            engine = engine,
            redactor = redactor,
            deviceInfoProvider = { DeviceInfo("1.2.3", "Pixel Test", "Android 15 (API 35)") },
            clock = { now },
            appVersion = "1.2.3"
        )

        val forbidden = listOf(
            "SUPERSECRET_JWT_VALUE",
            "COOKIE_SECRET_VALUE",
            "KEY_SECRET_VALUE",
            "SECRET_TOKEN_VALUE",
            "alice@example.com",
            "192.168.1.10"
        )

        // JSON
        val jsonReport = exporter.generate(LogExportFormat.JSON)
        assertEquals(1, jsonReport.meta.requestCount)
        assertEquals(1, jsonReport.meta.errorCount)
        assertEquals(1, jsonReport.meta.skippedCorruptLines)
        for (secret in forbidden) {
            assertFalse("JSON 不得泄露 $secret", jsonReport.content.contains(secret))
        }
        assertTrue(jsonReport.content.contains("[REDACTED]"))
        val root = JSONObject(jsonReport.content)
        assertEquals("shufang-log-report/v1", root.getString("schema"))
        assertEquals("1.2.3", root.getJSONObject("meta").getString("appVersion"))
        assertEquals("Pixel Test", root.getJSONObject("meta").getString("deviceModel"))
        assertEquals("Android 15 (API 35)", root.getJSONObject("meta").getString("androidVersion"))
        assertEquals(14, root.getJSONObject("retention").getInt("retentionDays"))
        assertEquals(200, root.getJSONObject("retention").getInt("maxSizeMb"))
        val requestJson = root.getJSONArray("requestLogs").getJSONObject(0)
        assertTrue(requestJson.getString("url").contains("access_token=[REDACTED]"))
        assertTrue(requestJson.getString("url").contains("page=2"))
        assertEquals("Bearer [REDACTED]", requestJson.getJSONObject("requestHeaders").getString("Authorization"))
        assertEquals("[REDACTED]", requestJson.getJSONObject("requestHeaders").getString("Cookie"))
        assertEquals("[REDACTED]", requestJson.getJSONObject("requestHeaders").getString("X-API-Key"))
        assertEquals("[REDACTED]", requestJson.getJSONObject("responseHeaders").getString("Set-Cookie"))
        assertEquals("application/json", requestJson.getJSONObject("requestHeaders").getString("Accept"))
        assertFalse(requestJson.getString("responseBodySummary").contains("SECRET_TOKEN_VALUE"))
        assertEquals(200, requestJson.getInt("status"))
        assertEquals(128, requestJson.getInt("durationMs"))

        val errorJson = root.getJSONArray("errorLogs").getJSONObject(0)
        assertEquals("UNCAUGHT", errorJson.getString("source"))
        assertEquals("main", errorJson.getString("thread"))
        assertEquals("1.2.3", errorJson.getString("appVersion"))
        assertEquals("Pixel Test", errorJson.getString("deviceModel"))
        assertEquals(2, errorJson.getJSONArray("breadcrumbs").length())
        val exportedStack = errorJson.getString("stackTrace")
        assertTrue("完整堆栈：40 个业务帧全部保留", exportedStack.contains("Frame0.run") && exportedStack.contains("Frame39.run"))
        assertTrue(exportedStack.contains("Caused by: java.io.IOException: disk full"))
        assertTrue(exportedStack.contains("at app.shufang.reader.reader.Io.kt:99"))
        assertFalse(exportedStack.contains("[PATH]"))

        // TXT
        val txtReport = exporter.generate(LogExportFormat.TXT)
        assertEquals(1, txtReport.meta.requestCount)
        for (secret in forbidden) {
            assertFalse("TXT 不得泄露 $secret", txtReport.content.contains(secret))
        }
        assertTrue(txtReport.content.contains("随身书房 · 日志报告（TXT）"))
        assertTrue(txtReport.content.contains("网络请求日志（1 条）"))
        assertTrue(txtReport.content.contains("应用报错日志（1 条）"))
        assertTrue(txtReport.content.contains("POST 200  128ms"))
        assertTrue(txtReport.content.contains("Authorization: Bearer [REDACTED]"))
        assertTrue(txtReport.content.contains("Frame39.run"))
        assertTrue(txtReport.content.contains("打开书籍"))
        assertTrue(txtReport.content.contains("已脱敏"))

        // Markdown
        val mdReport = exporter.generate(LogExportFormat.MARKDOWN)
        for (secret in forbidden) {
            assertFalse("Markdown 不得泄露 $secret", mdReport.content.contains(secret))
        }
        assertTrue(mdReport.content.startsWith("# 随身书房 · 日志报告"))
        assertTrue(mdReport.content.contains("## 网络请求日志（1 条）"))
        assertTrue(mdReport.content.contains("## 应用报错日志（1 条）"))
        assertTrue(mdReport.content.contains("### 1. `POST`"))
        assertTrue(mdReport.content.contains("| App 版本 | 1.2.3 |"))
        assertTrue(mdReport.content.contains("Authorization: Bearer [REDACTED]"))
        assertTrue(mdReport.content.contains("**完整堆栈**"))
        assertTrue(mdReport.content.contains("Caused by: java.io.IOException: disk full"))

        // 导出到文件
        val outFile = File(newRootDir(), "report.md")
        exporter.exportToFile(outFile, LogExportFormat.MARKDOWN)
        assertTrue(outFile.exists())
        assertEquals(mdReport.content, outFile.readText(Charsets.UTF_8))
        assertTrue(exporter.exportToFile(File(newRootDir(), "report.json"), LogExportFormat.JSON).length() > 0)
        assertTrue(exporter.exportToFile(File(newRootDir(), "report.txt"), LogExportFormat.TXT).length() > 0)
    }

    @Test
    fun exportScopeAndLimit_areRespected() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true))
        for (index in 0 until 5) {
            val ts = now + index
            engine.append(LogChannel.REQUEST, ts, requestLine(ts, path = "/only-$index"))
        }
        val exporter = LogExporter(
            engine = engine,
            deviceInfoProvider = { DeviceInfo("1.0.0", "D", "Android 15") },
            clock = { now },
            appVersion = "1.0.0"
        )
        val requestsOnly = exporter.generate(LogExportFormat.JSON, scope = LogExportScope.REQUESTS, limitPerChannel = 2)
        assertEquals(2, requestsOnly.meta.requestCount)
        assertEquals(0, requestsOnly.meta.errorCount)
        val root = JSONObject(requestsOnly.content)
        val logs = root.getJSONArray("requestLogs")
        assertEquals(2, logs.length())
        assertTrue(logs.getJSONObject(1).getString("path").contains("/only-4"))
        assertTrue(logs.getJSONObject(0).getString("path").contains("/only-3"))
    }

    @Test
    fun redactor_urlHeaderAndTextRules() {
        val redactor = LogRedactor()
        val sanitized = redactor.sanitizeUrl(
            "https://user:pass@api.example.com/v1/books?q=三体&access_token=abc123&page=2&signature=deadbeef#frag"
        )
        assertEquals(
            "https://api.example.com/v1/books?q=三体&access_token=[REDACTED]&page=2&signature=[REDACTED]",
            sanitized
        )
        assertFalse(redactor.sanitizeUrl("https://api.example.com/long?blob=${"z".repeat(200)}").contains("z".repeat(50)))
        assertTrue(redactor.sanitizeUrl("https://api.example.com/long?blob=${"z".repeat(200)}").contains("blob=[REDACTED]"))

        assertEquals("Bearer [REDACTED]", redactor.redactHeaderValue("Authorization", "Bearer abc.def.ghi"))
        assertEquals("[REDACTED]", redactor.redactHeaderValue("X-API-Key", "k-123"))
        assertEquals("[REDACTED]", redactor.redactHeaderValue("Set-Cookie", "sid=1; Path=/"))
        assertEquals("application/json", redactor.redactHeaderValue("Content-Type", "application/json"))

        val text = redactor.sanitizeText("token=abc123 email alice@example.com ip 10.0.0.8 Bearer xyz.abc")
        assertFalse(text.contains("abc123"))
        assertFalse(text.contains("alice@example.com"))
        assertFalse(text.contains("10.0.0.8"))
        assertTrue(text.contains("[REDACTED]"))
        assertTrue(text.contains("[EMAIL]"))
        assertTrue(text.contains("[IP]"))

        // 与上游同算法：同一标识产生稳定的 16 位十六进制哈希
        assertEquals(redactor.hashIdentifier("book-42"), redactor.hashIdentifier("book-42"))
        assertEquals(16, redactor.hashIdentifier("book-42").length)
        assertTrue(redactor.hashIdentifier("book-42").matches(Regex("[0-9a-f]{16}")))

        // 导出二次兜底：错过的凭据被补洗
        val dirty = RequestLogEntry(
            id = "x",
            timestamp = now,
            method = "GET",
            url = "https://h.example.com/p?token=RAW",
            host = "h.example.com",
            path = "/p",
            statusCode = 200,
            durationMs = 1,
            requestHeaders = mapOf("Authorization" to "Bearer RAW"),
            responseHeaders = mapOf("Set-Cookie" to "a=b")
        )
        val cleaned = redactor.redactRequestEntry(dirty)
        assertFalse(cleaned.url.contains("RAW"))
        assertEquals("Bearer [REDACTED]", cleaned.requestHeaders["Authorization"])
        assertEquals("[REDACTED]", cleaned.responseHeaders["Set-Cookie"])
    }

    // ─── 10. 并发写入线程安全 ───

    @Test
    fun concurrentAppends_areThreadSafe() {
        val (engine, _) = newEngine(LogRetentionPolicy(enabled = true), segmentMaxBytes = 16L * 1024L)
        val threadCount = 4
        val perThread = 40
        val executor = Executors.newFixedThreadPool(threadCount)
        val startLatch = CountDownLatch(1)
        val doneLatch = CountDownLatch(threadCount)
        val failures = AtomicInteger(0)
        try {
            for (threadIndex in 0 until threadCount) {
                executor.execute {
                    try {
                        startLatch.await(5, TimeUnit.SECONDS)
                        for (item in 0 until perThread) {
                            val ts = now + threadIndex * 1000L + item
                            val ok = engine.append(
                                LogChannel.REQUEST,
                                ts,
                                requestLine(ts, path = "/t$threadIndex/item$item", bodySummary = "b".repeat(200))
                            )
                            if (!ok) failures.incrementAndGet()
                        }
                    } catch (e: InterruptedException) {
                        Thread.currentThread().interrupt()
                        failures.incrementAndGet()
                    } finally {
                        doneLatch.countDown()
                    }
                }
            }
            startLatch.countDown()
            assertTrue(doneLatch.await(30, TimeUnit.SECONDS))
        } finally {
            executor.shutdownNow()
        }
        assertEquals(0, failures.get())
        val lines = engine.readAll(LogChannel.REQUEST)
        assertEquals(threadCount * perThread, lines.size)
        assertEquals(threadCount * perThread, engine.stats().requestCount)
        assertNull(engine.lastError)
        // 每条 JSON 行都必须完整可解析
        var parsed = 0
        for (line in lines) {
            if (RequestLogEntry.fromJsonLine(line) != null) parsed += 1
        }
        assertEquals(lines.size, parsed)
    }
}
