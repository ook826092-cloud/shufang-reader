@file:Suppress("MagicNumber", "MaxLineLength", "TooManyFunctions")

package app.shufang.reader.shufang.feature.diagnostics.perf

import app.shufang.reader.shufang.feature.diagnostics.DeviceInfo
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** 纯 JVM 单测：JSON/TXT 导出格式、脱敏纵深防御、书名隐私、异步落盘与有界队列。 */
class PerfExporterAndWriterTest {

    private val tempDirs = ArrayList<File>()
    private var now: Long = 1_700_000_000_000L

    @Before
    fun setUp() {
        tempDirs.clear()
        now = 1_700_000_000_000L
    }

    @After
    fun tearDown() {
        for (dir in tempDirs) dir.deleteRecursively()
    }

    private fun newTempDir(): File {
        val dir = File(System.getProperty("java.io.tmpdir"), "shufang-perf-export-${UUID.randomUUID()}")
        tempDirs.add(dir)
        return dir
    }

    private fun newExporter(): PerfExporter = PerfExporter(
        redactor = PerfRedactor(),
        deviceInfoProvider = { DeviceInfo("0.5.0-m3", "Xiaomi 15 Test", "Android 15 (API 35)") },
        clock = { now },
        appVersion = "0.5.0-m3"
    )

    private fun loadedMonitor(): PerfMonitor {
        val monitor = PerfMonitor(
            clock = { now },
            initialSettings = PerfMonitorSettings(enabled = true)
        )
        monitor.recordStartup(StartupKind.COLD, 820L, 1240L)
        now += 1000L
        monitor.recordBookOpen(
            BookOpenRecord(
                timestamp = now,
                format = BookFormat.EPUB,
                fileSizeBytes = 12_500_000L,
                wordCount = 120_000L,
                webViewState = WebViewState.COLD,
                diskReadMs = 12L,
                parseMs = 180L,
                hydrateMs = 40L,
                firstVisibleMs = 88L,
                totalMs = 320L,
                bookIdHash = "我的私密书名"
            )
        )
        monitor.recordFrame(5.0, 120f)
        monitor.recordFrame(8.4, 120f)
        monitor.recordFrame(30.0, 120f)
        monitor.recordFrame(200.0, 120f)
        monitor.recordMemory(
            PerfMemoryReading(
                javaHeapUsedBytes = 312L * 1024L * 1024L,
                javaHeapMaxBytes = 512L * 1024L * 1024L,
                nativeHeapUsedBytes = 148L * 1024L * 1024L,
                availableBytes = 150L * 1024L * 1024L,
                totalBytes = 8L * 1024L * 1024L * 1024L,
                systemLowMemory = false,
                gcCount = 12L,
                gcTimeMs = 35L
            )
        )
        monitor.recordMainThreadBlock(182L, "token=supersecret user@example.com 192.168.1.9")
        monitor.recordSlowIo(SlowIoCategory.ROOM, "query books", 75L, "slow room query")
        monitor.recordNetwork(
            NetworkTimingRecord(
                timestamp = now,
                method = "get",
                host = "api.example.com",
                path = "/v1/books?token=secret",
                protocolName = "http/1.1",
                statusCode = 200,
                dnsMs = 3L,
                connectMs = 10L,
                tlsMs = 20L,
                sendMs = 2L,
                ttfbMs = 40L,
                transferMs = 30L,
                totalMs = 105L
            )
        )
        monitor.recordThermal(2)
        return monitor
    }

    @Test
    fun exportJson_isStructuredRedactedAndNeverContainsBookTitle() {
        val snapshot = loadedMonitor().snapshot()
        val report = newExporter().generate(snapshot, PerfExportFormat.JSON)
        assertEquals(PerfExportFormat.JSON, report.format)
        assertTrue(report.meta.redacted)
        assertEquals("0.5.0-m3", report.meta.appVersion)
        assertEquals("Xiaomi 15 Test", report.meta.deviceModel)
        assertEquals(snapshot.totalBufferedRecords, report.meta.recordCount)

        val root = JSONObject(report.content)
        assertEquals("shufang-perf-report/v1", root.getString("schema"))
        assertEquals("json", root.getString("format"))
        assertEquals(now, root.getLong("exportedAt"))
        val meta = root.getJSONObject("meta")
        assertTrue(meta.getBoolean("redacted"))
        assertTrue(meta.getBoolean("enabled"))
        assertFalse(meta.getJSONObject("privacy").getBoolean("bookTitlesCollected"))
        assertTrue(meta.getJSONObject("privacy").getBoolean("bookIdsHashed"))

        val summary = root.getJSONObject("summary")
        assertEquals(1, summary.getJSONObject("startup").getInt("count"))
        assertEquals(820L, summary.getJSONObject("startup").getJSONObject("latest").getLong("ttidMs"))
        assertEquals(1, summary.getJSONObject("bookOpen").getInt("count"))
        val frames = summary.getJSONObject("frames")
        assertEquals(4, frames.getInt("sampleCount"))
        assertEquals(4L, frames.getLong("totalFrames"))
        assertEquals(3L, frames.getLong("jankFrames"))
        assertEquals(120.0, frames.getDouble("refreshHz"), 0.001)
        assertEquals(1, summary.getJSONObject("memory").getInt("count"))
        assertTrue(summary.getJSONObject("memory").getJSONObject("latest").getBoolean("lowMemory"))
        assertEquals(1L, summary.getJSONObject("stalls").getLong("mainThreadBlockCount"))
        assertEquals(1L, summary.getJSONObject("stalls").getLong("slowIoCount"))
        assertEquals(1L, summary.getJSONObject("stalls").getLong("slowFrameCount"))
        assertEquals(1, summary.getJSONObject("network").getInt("count"))
        assertEquals("中度降频", summary.getJSONObject("thermal").getJSONObject("latest").getString("label"))

        val records = root.getJSONObject("records")
        assertEquals(1, records.getJSONArray("startups").length())
        assertEquals(1, records.getJSONArray("bookOpens").length())
        assertEquals(4, records.getJSONArray("frameSamples").length())
        assertEquals(1, records.getJSONArray("memories").length())
        assertTrue(records.getJSONArray("stalls").length() >= 2)
        assertEquals(1, records.getJSONArray("network").length())
        assertEquals(1, records.getJSONArray("thermal").length())

        val bookHash = records.getJSONArray("bookOpens").getJSONObject(0).getString("bookIdHash")
        assertTrue(Regex("^[0-9a-f]{16}$").matches(bookHash))
        assertTrue(records.getJSONArray("bookOpens").getJSONObject(0).isNull("bookTitle"))

        assertFalse(report.content.contains("我的私密书名"))
        assertFalse(report.content.contains("supersecret"))
        assertFalse(report.content.contains("user@example.com"))
        assertFalse(report.content.contains("192.168.1.9"))
        assertFalse(report.content.contains("token=secret"))
    }

    @Test
    fun exportTxt_containsAllSixDimensionSectionsAndRedactsSecrets() {
        val snapshot = loadedMonitor().snapshot()
        val report = newExporter().generate(snapshot, PerfExportFormat.TXT)
        val text = report.content
        assertTrue(text.startsWith("随身书房 · 性能监测报告（TXT）"))
        assertTrue(text.contains("一、启动耗时"))
        assertTrue(text.contains("二、开书与解析耗时"))
        assertTrue(text.contains("三、渲染掉帧"))
        assertTrue(text.contains("四、内存与 GC"))
        assertTrue(text.contains("五、主线程卡顿与慢 I/O"))
        assertTrue(text.contains("六、网络与发热"))
        assertTrue(text.contains("脱敏说明:"))
        assertTrue(text.contains("冷启动"))
        assertTrue(text.contains("TTID 820 ms"))
        assertTrue(text.contains("TTFD 1240 ms"))
        assertTrue(text.contains("EPUB"))
        assertTrue(text.contains("冷 WebView"))
        assertTrue(text.contains("P50:"))
        assertTrue(text.contains("P95:"))
        assertTrue(text.contains("P99:"))
        assertTrue(text.contains("120 Hz"))
        assertTrue(text.contains("主线程阻塞: 1 次"))
        assertTrue(text.contains("慢 I/O: 1 次"))
        assertTrue(text.contains("中度降频"))
        assertTrue(text.contains("可用内存低水位警戒: 是"))
        assertFalse(text.contains("我的私密书名"))
        assertFalse(text.contains("supersecret"))
        assertFalse(text.contains("user@example.com"))
        assertFalse(text.contains("192.168.1.9"))
        assertFalse(text.contains("token=secret"))
    }

    @Test
    fun exportEmptySnapshot_isValidInBothFormats() {
        val monitor = PerfMonitor(clock = { now })
        val snapshot = monitor.snapshot()
        val exporter = newExporter()
        val json = JSONObject(exporter.generate(snapshot, PerfExportFormat.JSON).content)
        assertFalse(json.getJSONObject("meta").getBoolean("enabled"))
        assertEquals(0, json.getJSONObject("summary").getJSONObject("startup").getInt("count"))
        assertTrue(json.getJSONObject("summary").getJSONObject("startup").isNull("latest"))
        assertEquals(0, json.getJSONObject("summary").getJSONObject("frames").getInt("sampleCount"))
        assertEquals(0, json.getJSONObject("records").getJSONArray("stalls").length())

        val txt = exporter.generate(snapshot, PerfExportFormat.TXT).content
        assertTrue(txt.contains("性能监测总开关: 关闭"))
        assertTrue(txt.contains("（无记录）"))
        assertTrue(txt.contains("（暂无帧样本）"))
        assertTrue(txt.contains("发热状态: 暂无记录（正常）"))
    }

    @Test
    fun exportToFile_writesUtf8ContentAndCreatesParentDirectory() {
        val snapshot = loadedMonitor().snapshot()
        val exporter = newExporter()
        val file = File(File(newTempDir(), "nested"), "perf-report.json")
        exporter.exportToFile(file, snapshot, PerfExportFormat.JSON)
        assertTrue(file.exists())
        val expected = exporter.generate(snapshot, PerfExportFormat.JSON).content
        assertEquals(expected, file.readText(Charsets.UTF_8))
        assertTrue(JSONObject(file.readText(Charsets.UTF_8)).has("schema"))
    }

    @Test
    fun exporter_defenseInDepthReRedactsHandBuiltSnapshot() {
        val rawSummary = "token=leakme email=tester@example.com ip=10.2.3.4"
        val stalls = listOf(
            StallRecord(
                timestamp = now,
                kind = StallKind.MAIN_THREAD_BLOCK,
                category = null,
                operation = "open token=ophidden",
                durationMs = 150L,
                thresholdMs = 100L,
                summary = rawSummary
            )
        )
        val bookOpens = listOf(
            BookOpenRecord(
                timestamp = now,
                format = BookFormat.EPUB,
                fileSizeBytes = 1L,
                wordCount = 2L,
                webViewState = WebViewState.COLD,
                diskReadMs = 1L,
                parseMs = 1L,
                hydrateMs = 1L,
                firstVisibleMs = 1L,
                totalMs = 4L,
                bookIdHash = "未哈希的原始书名"
            )
        )
        val network = listOf(
            NetworkTimingRecord(
                timestamp = now,
                method = "GET",
                host = "10.9.8.7",
                path = "/secret/path?token=urlleak",
                failed = true,
                errorSummary = "failed for tester@example.com",
                totalMs = 10L
            )
        )
        val snapshot = PerfMonitorSnapshot(
            enabled = true,
            recording = true,
            gateOpen = true,
            timestamp = now,
            startups = emptyList(),
            bookOpens = bookOpens,
            frameSamples = emptyList(),
            memories = emptyList(),
            stalls = stalls,
            network = network,
            thermal = emptyList(),
            frameStats = PerfStatistics.computeFrameStats(emptyList(), 0L, 0L, 0, 60f),
            slowFrameCount = 0L,
            mainThreadBlockCount = 1L,
            slowIoCount = 0L
        )
        val exporter = newExporter()
        val json = exporter.generate(snapshot, PerfExportFormat.JSON).content
        assertFalse(json.contains("leakme"))
        assertFalse(json.contains("tester@example.com"))
        assertFalse(json.contains("10.2.3.4"))
        assertFalse(json.contains("ophidden"))
        assertFalse(json.contains("未哈希的原始书名"))
        assertFalse(json.contains("10.9.8.7"))
        assertFalse(json.contains("urlleak"))
        val parsed = JSONObject(json)
        val storedHash = parsed.getJSONObject("records").getJSONArray("bookOpens").getJSONObject(0).getString("bookIdHash")
        assertEquals(16, storedHash.length)
        assertTrue(Regex("^[0-9a-f]{16}$").matches(storedHash))

        val txt = exporter.generate(snapshot, PerfExportFormat.TXT).content
        assertFalse(txt.contains("leakme"))
        assertFalse(txt.contains("tester@example.com"))
        assertFalse(txt.contains("未哈希的原始书名"))
        assertFalse(txt.contains("urlleak"))
    }

    @Test
    fun asyncWriter_writesLinesAndCountsPending() {
        val dir = newTempDir()
        val writer = PerfAsyncWriter(dir)
        assertFalse(dir.exists())
        assertTrue(writer.submit("{\"ts\":1,\"kind\":\"COLD\"}"))
        assertTrue(writer.submit("{\"ts\":2,\"kind\":\"HOT\"}\n"))
        assertTrue(writer.flush())
        assertTrue(writer.file.exists())
        val lines = writer.file.readLines()
        assertEquals(2, lines.size)
        assertEquals("{\"ts\":1,\"kind\":\"COLD\"}", lines[0])
        assertEquals("{\"ts\":2,\"kind\":\"HOT\"}", lines[1])
        assertEquals(2L, writer.writtenCount())
        assertEquals(0, writer.pendingCount())
        writer.close()
        assertFalse("关闭后不再接受写入", writer.submit("{\"ts\":3}"))
    }

    @Test
    fun asyncWriter_boundedQueueDropsOverflowWithoutBlocking() {
        val dir = newTempDir()
        val executor = Executors.newSingleThreadExecutor()
        val blocker = CountDownLatch(1)
        executor.execute { blocker.await(5, TimeUnit.SECONDS) }
        val writer = PerfAsyncWriter(dir, maxPending = 2, ioDispatcher = executor)
        assertTrue(writer.submit("line-1"))
        assertTrue(writer.submit("line-2"))
        assertFalse(writer.submit("line-3"))
        assertEquals(1L, writer.droppedCount())
        assertEquals(2, writer.pendingCount())
        blocker.countDown()
        assertTrue(writer.flush(5000L))
        assertEquals(2, writer.file.readLines().size)
        assertEquals(0, writer.pendingCount())
        writer.close()
    }

    @Test
    fun asyncWriter_clearDeletesSessionFile() {
        val dir = newTempDir()
        val writer = PerfAsyncWriter(dir)
        writer.submit("{\"ts\":1}")
        writer.flush()
        assertTrue(writer.file.exists())
        writer.clear()
        assertFalse(writer.file.exists())
        assertEquals(0L, writer.writtenCount())
        writer.close()
    }

    @Test
    fun enabledMonitor_writesSessionLinesAsynchronously() {
        val dir = newTempDir()
        val writer = PerfAsyncWriter(dir)
        val monitor = PerfMonitor(
            clock = { now },
            initialSettings = PerfMonitorSettings(enabled = true),
            asyncWriter = writer
        )
        assertTrue(monitor.recordStartup(StartupKind.COLD, 700L, 1000L))
        assertTrue(monitor.recordThermal(2))
        writer.flush()
        assertTrue(writer.file.exists())
        val content = writer.file.readText(Charsets.UTF_8)
        assertTrue(content.contains("\"kind\":\"COLD\""))
        assertTrue(content.contains("\"status\":2"))
        assertEquals(2, writer.file.readLines().size)
        monitor.close()
    }

    @Test
    fun disabledMonitor_withWriterProducesNoFile() {
        val dir = newTempDir()
        val writer = PerfAsyncWriter(dir)
        val monitor = PerfMonitor(clock = { now }, asyncWriter = writer)
        monitor.recordStartup(StartupKind.COLD, 700L, 1000L)
        monitor.recordThermal(2)
        assertTrue(writer.flush())
        assertFalse(dir.exists())
        assertEquals(0L, writer.writtenCount())
        writer.close()
    }

    @Test
    fun redactor_ensureBookIdHash_keepsValidHashAndHashesRaw() {
        val redactor = PerfRedactor()
        val existing = redactor.hashBookId("book-a")
        assertEquals(existing, redactor.ensureBookIdHash(existing))
        assertEquals(redactor.hashBookId("书名"), redactor.ensureBookIdHash("书名"))
    }

    @Test
    fun formatting_helpersAreStable() {
        assertEquals("0 B", PerfExportFormatting.formatBytes(-1L))
        assertEquals("512 B", PerfExportFormatting.formatBytes(512L))
        assertEquals("1.5 KB", PerfExportFormatting.formatBytes(1536L))
        assertEquals("2.0 MB", PerfExportFormatting.formatBytes(2L * 1024L * 1024L))
        assertEquals("120", PerfExportFormatting.formatRefreshHz(120f))
        assertEquals("90", PerfExportFormatting.formatRefreshHz(90f))
        assertEquals("1.25", PerfExportFormatting.formatTwoDecimals(1.25))
        assertNotNull(PerfExportFormatting.formatIso(now))
    }
}
